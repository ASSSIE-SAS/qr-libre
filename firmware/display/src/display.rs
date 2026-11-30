//! Drawing on the ST7735S 128x128 panel.
//!
//! Idle: the device name, the Bre-B key and the pairing code while unpaired.
//! After a payment: the amount, big, for a few seconds.

use embedded_graphics::mono_font::ascii::{FONT_10X20, FONT_6X10};
use embedded_graphics::mono_font::{iso_8859_1, MonoTextStyle, MonoTextStyleBuilder};
use embedded_graphics::pixelcolor::Rgb565;
use embedded_graphics::prelude::*;
use embedded_graphics::text::{Alignment, Text};
use esp_idf_hal::delay::FreeRtos;
use esp_idf_hal::gpio::{Gpio0, Gpio5, Output, PinDriver};
use esp_idf_hal::spi::SpiDeviceDriver;
use mipidsi::models::ST7735s;
use mipidsi::options::{ColorInversion, ColorOrder, Orientation, Rotation};
use mipidsi::Builder;

use crate::protocol::{format_cop, DisplayState};

pub struct Screen {
    display: mipidsi::Display<
        SpiDeviceDriver<'static, esp_idf_hal::spi::SpiDriver<'static>>,
        mipidsi::interface::SpiInterface<
            'static,
            SpiDeviceDriver<'static, esp_idf_hal::spi::SpiDriver<'static>>,
            PinDriver<'static, Gpio0, Output>,
        >,
        ST7735s,
    >,
    _rst: PinDriver<'static, Gpio5, Output>,
}

impl Screen {
    pub fn new(
        spi: SpiDeviceDriver<'static, esp_idf_hal::spi::SpiDriver<'static>>,
        dc: PinDriver<'static, Gpio0, Output>,
        rst: PinDriver<'static, Gpio5, Output>,
    ) -> anyhow::Result<Self> {
        let interface = mipidsi::interface::SpiInterface::new(spi, dc);
        let mut delay = FreeRtos;

        // Spotpear's own demo inverts the panel; without it the image is a
        // negative. Offsets: the 1.44" 128x128 ST7735 module has no visible
        // offset, but if the first pixel column is missing, change this to
        // (2, 1).
        let display = Builder::new(ST7735s, interface)
            .display_size(128, 128)
            .display_offset(0, 0)
            .color_order(ColorOrder::Rgb565)
            .invert_colors(ColorInversion::Inverted)
            .orientation(Orientation::new().rotate(Rotation::Deg0))
            .init(&mut delay)?;

        Ok(Self { display, _rst: rst })
    }

    pub fn draw(
        &mut self,
        state: &DisplayState,
    ) -> anyhow::Result<()> {
        let black = MonoTextStyleBuilder::new()
            .font(&FONT_10X20)
            .text_color(Rgb565::BLACK)
            .background_color(Rgb565::WHITE)
            .build();

        // The panel is cleared white: a shop screen reads better lit than dark,
        // and the amount stays legible in daylight.
        self.display.clear(Rgb565::WHITE)?;

        if let Some(amount) = state.amount {
            let text = format_cop(amount);
            Text::with_alignment(
                &text,
                Point::new(64, 54),
                black,
                Alignment::Center,
            )
            .draw(&mut self.display)?;

            let label = MonoTextStyleBuilder::new()
                .font(&FONT_6X10)
                .text_color(Rgb565::BLACK)
                .background_color(Rgb565::WHITE)
                .build();
            Text::with_alignment("PAGO RECIBIDO", Point::new(64, 84), label, Alignment::Center)
                .draw(&mut self.display)?;
            return Ok(());
        }

        let line = MonoTextStyleBuilder::new()
            .font(&FONT_6X10)
            .text_color(Rgb565::BLACK)
            .background_color(Rgb565::WHITE)
            .build();
        Text::with_alignment("QR Libre", Point::new(64, 18), line, Alignment::Center)
            .draw(&mut self.display)?;

        if state.paired() {
            Text::with_alignment("Bre-B", Point::new(64, 46), line, Alignment::Center)
                .draw(&mut self.display)?;

            let key_style = MonoTextStyleBuilder::new()
                .font(&FONT_10X20)
                .text_color(Rgb565::BLACK)
                .background_color(Rgb565::WHITE)
                .build();
            Text::with_alignment(
                state.key.as_deref().unwrap_or("sin llave"),
                Point::new(64, 72),
                key_style,
                Alignment::Center,
            )
            .draw(&mut self.display)?;
        } else {
            Text::with_alignment(
                "Empareja desde la app",
                Point::new(64, 44),
                line,
                Alignment::Center,
            )
            .draw(&mut self.display)?;

            let code = heapless::String::<8>::from(
                format!("{:06}", state.passkey).as_str(),
            );
            let code_style = MonoTextStyleBuilder::new()
                .font(&FONT_10X20)
                .text_color(Rgb565::BLACK)
                .background_color(Rgb565::WHITE)
                .build();
            Text::with_alignment(&code, Point::new(64, 74), code_style, Alignment::Center)
                .draw(&mut self.display)?;
        }

        Ok(())
    }
}

// Keep the compiler honest about the font types we actually use.
#[allow(dead_code)]
fn _fonts() {
    let _ = iso_8859_1::FONT_10X20;
    let _: MonoTextStyle<'_, Rgb565> = MonoTextStyle::new(&FONT_10X20, Rgb565::BLACK);
}
