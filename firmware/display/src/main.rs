//! QR Libre display firmware — ESP32-C3 + ST7735S 128x128.
//!
//! What it does:
//!   1. Advertises a BLE service so the QR Libre app can find it.
//!   2. Shows a 6-digit passkey; the app bonds with it and writes the secret.
//!   3. From then on the app writes signed amounts and the screen draws them.
//!
//! What it never does: no Wi-Fi, no internet, no bank access. The amount shown
//! is an announcement, not a confirmation.

mod display;
mod protocol;

use std::sync::{Arc, Mutex};

use esp_idf_hal::delay::FreeRtos;
use esp_idf_hal::gpio::{AnyIOPin, Gpio0, Gpio2, Gpio3, Gpio4, Gpio5, Output, PinDriver};
use esp_idf_hal::peripherals::Peripherals;
use esp_idf_hal::spi::{config::Config as SpiConfig, SpiDeviceDriver, SpiDriver, SpiDriverConfig};
use esp_idf_hal::units::FromValueType;

use esp32_nimble::{BLEAdvertisementData, BLEDevice, BLECharacteristic, BLEServer, NimbleProperties};

use protocol::{DisplayState, Frame};

/// The service the app filters by. Changing it breaks every paired phone.
const SERVICE_UUID: &str = "6f2a0001-9c3b-4d1e-8a55-7b0d6c1e2f10";
const WRITE_CHAR_UUID: &str = "6f2a0002-9c3b-4d1e-8a55-7b0d6c1e2f10";
const DEVICE_NAME: &str = "QR Libre";

fn main() -> anyhow::Result<()> {
    esp_idf_svc::sys::link_patches();
    esp_idf_svc::log::EspLogger::initialize_default();

    let peripherals = Peripherals::take()?;

    // --- Display -----------------------------------------------------------
    // Pins taken from Spotpear's own demo for this board (ESP32C3-1.44inch):
    // MOSI 4, SCLK 3, CS 2, DC 0, RST 5, 128x128, ST7735S with inversion on.
    let spi = SpiDriver::new(
        peripherals.spi2,
        peripherals.pins.gpio3, // SCLK
        peripherals.pins.gpio4, // MOSI
        None::<AnyIOPin>,
        &SpiDriverConfig::new(),
    )?;
    let spi_device = SpiDeviceDriver::new(
        spi,
        Some(peripherals.pins.gpio2), // CS
        &SpiConfig::new().baudrate(26.MHz().into()),
    )?;
    let dc = PinDriver::output(peripherals.pins.gpio0)?;
    let rst = PinDriver::output(peripherals.pins.gpio5)?;

    let mut screen = display::Screen::new(spi_device, dc, rst)?;

    // --- Shared state ------------------------------------------------------
    // The BLE callbacks only mutate this; the loop below is the only writer to
    // the panel, so SPI is never touched from two tasks.
    let state = Arc::new(Mutex::new(DisplayState::booting()));

    // --- BLE ---------------------------------------------------------------
    let device = BLEDevice::take();
    device
        .security()
        .set_auth(esp32_nimble::enums::AuthReq::all())
        .set_io_cap(esp32_nimble::enums::SecurityIOCap::DisplayOnly)
        .set_passkey(state.lock().unwrap().passkey)
        .set_mitm(true);

    let server = BLEServer::init_server();
    let service = server.create_service(esp32_nimble::uuid::Uuid128::from_str(SERVICE_UUID));

    let write_char = service.lock().create_characteristic(
        esp32_nimble::uuid::Uuid128::from_str(WRITE_CHAR_UUID),
        NimbleProperties::WRITE | NimbleProperties::WRITE_AUTHEN,
    );

    {
        let state = state.clone();
        write_char.lock().on_write(move |args| {
            let Ok(text) = std::str::from_utf8(args.recv_data()) else {
                return;
            };
            let mut state = state.lock().unwrap();
            match Frame::parse(text) {
                Frame::Pair { secret, key } => {
                    state.apply_pairing(secret, key);
                    log::info!("paired");
                }
                Frame::Pay { id, amount_minor, epoch_ms, sig } => {
                    // Verification happens inside apply_pay; a bad signature
                    // must never reach the screen.
                    if state.apply_pay(id, amount_minor, epoch_ms, &sig) {
                        log::info!("payment drawn");
                    } else {
                        log::warn!("payment rejected");
                    }
                }
            }
        });
    }

    let advertising = BLEAdvertisementData::new()
        .name(DEVICE_NAME)
        .add_service_uuid(esp32_nimble::uuid::Uuid128::from_str(SERVICE_UUID));
    server
        .lock()
        .advertise(&advertising)
        .expect("advertising");

    log::info!("advertising as {DEVICE_NAME}");

    // --- Redraw loop -------------------------------------------------------
    // 4 Hz is plenty for a screen that changes on a payment and otherwise only
    // needs the clock of "how long since the last amount".
    loop {
        {
            let mut state = state.lock().unwrap();
            state.tick();
            screen.draw(&state)?;
        }
        FreeRtos::delay_ms(250);
    }
}
