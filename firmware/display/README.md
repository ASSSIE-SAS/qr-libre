# QR Libre — pantalla ESP32-C3

Firmware de la pantalla que se queda en el mostrador. Muestra el monto cuando
entra un pago y, en reposo, tu llave de Bre-B.

> **Estado: sin compilar ni flashear todavía.** El código está escrito contra
> las versiones de crate de `Cargo.toml`, pero nadie lo ha ejecutado en una placa.
> Espera ajustes en la API de BLE y en el offset de la pantalla.

## Hardware

Spotpear ESP32C3-1.44 (ST7735S, SPI, 128×128). Pines tomados del demo oficial
de Spotpear para esta placa:

| Señal | GPIO |
|---|---|
| SCLK | 3 |
| MOSI | 4 |
| CS   | 2 |
| DC   | 0 |
| RST  | 5 |

Pantalla invertida (`TFT_INVERSION_ON` en el demo). Si la primera columna o fila
no se dibuja, cambia `display_offset` en `src/display.rs` a `(2, 1)`.

## Qué hace

1. Se anuncia por BLE como **QR Libre** con el servicio
   `6f2a0001-9c3b-4d1e-8a55-7b0d6c1e2f10`.
2. Mientras no está emparejada muestra un **código de 6 dígitos**.
3. La app se conecta, empareja con ese código y le escribe el secreto.
4. Desde ahí acepta montos firmados y los dibuja 8 segundos.

No usa Wi-Fi ni internet. Nunca dice que un pago esté confirmado: muestra un
aviso, igual que el teléfono.

## Compilar y flashear

Requiere el toolchain de Espressif para Rust (una sola vez):

```bash
cargo install espup
espup install
source ~/export-esp.sh

cargo install cargo-espflash
```

Después, con la placa conectada por USB:

```bash
cd firmware/display
cargo build --release
cargo espflash flash --release --monitor
```

La C3 entra sola en modo descarga; si no, mantén pulsado el botón BOOT al
conectar el cable.

## Emparejar

1. Enciende la placa: muestra `QR Libre`, `Empareja desde la app` y seis dígitos.
2. En la app: Ajustes → Pantalla externa → Buscar pantallas → elige **QR Libre**.
3. Android pide el código: escribe el de la pantalla.
4. La placa pasa a mostrar `Bre-B` y tu llave.

## Protocolo

Escritura sobre `6f2a0002-…`, JSON en UTF-8:

```json
{"v":1,"secret":"<base64url>","svc":"<uuid>","key":"3229201506"}
{"v":1,"id":7,"amount_minor":3500000,"epoch_ms":1700000000000,"sig":"<hmac>"}
```

La firma es HMAC-SHA256 sobre `pay|<id>|<amount_minor>|<epoch_ms>` con el secreto
como clave. Sin firma válida no se dibuja nada.

## Límites conocidos

- **El secreto vive en RAM.** Al reiniciar hay que emparejar otra vez. Falta
  guardarlo en NVS (el `sdkconfig.defaults` ya deja NVS persistente listo).
- El monto se borra a los 8 segundos; no hay historial en pantalla.
- Falta que la app escriba el monto en cada pago: hoy solo escribe el
  emparejamiento.
