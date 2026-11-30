# ESP32-C3 display: amount and Bre-B key

Target hardware: Spotpear ESP32-C3 1.44" (ST7735S, SPI, 128x128), 5V, optional
3.7V LiPo. Rust firmware. Transport: BLE, same signed frames as the speaker.

The firmware source lives in the private repository `ASSSIE-SAS/qr-libre-firmware`;
this repository keeps only the app side and the wire contract described below,
because the firmware itself is not public.

Decision: the screen is 128 px wide and the Bre-B QR needs 85 modules (3 px
each = 255 px), so **the QR is not drawn on this device**. It shows the amount
when a payment arrives and the merchant's Bre-B key when idle.

## App side (this wave)

1. **Frame v2**: add `amount_minor` (null when the notice is not recognised as
   a credit) so the display can render "$ 35.000" instead of the raw text.
2. **Send to every subscriber**: today sending requires a stored peer, which
   also silences local announcing. The display must be an extra consumer, not a
   replacement: send whenever at least one subscriber is connected.
3. **Extract the key from the Bre-B payload**: `CO.COM.RBM.LLA` → tag 01 holds
   the key (`3229201506`). Pure, tested.
4. **Provisioning**: a screen "Pantalla externa" writes `{v, secret, svc, key}`
   to the device over BLE so the ESP32 can verify frames and draw the key
   without any keyboard.

## Provisioning contract (firmware must implement)

- Device name `QR Libre`; service `6f2a0001-9c3b-4d1e-8a55-7b0d6c1e2f10`, advertised
  only while in provisioning mode (button held at boot).
- Characteristic `6f2a0002-...`, write, accepts one UTF-8 JSON with the keys in
  this order: `{"v":1,"secret":"<base64url>","svc":"<uuid>","key":"<llave>"}`.
  `key` is omitted, not null, when the phone has no Bre-B payload.
- LE bonding with a 6-digit passkey shown on the device screen; the system
  dialog on the phone handles the code.
- After the write the device leaves provisioning mode and reconnects as a
  subscriber to the capture service.

## Firmware (next wave)

- `esp-idf-svc` + `esp32-nimble` (BLE), `hmac` + `sha2` (verify), `embedded-graphics`
  + an ST7735 driver on SPI.
- Idle: "Bre-B" + key in large text. On a verified frame with `amount_minor`:
  amount big for 8 s, then back to idle.
- No internet, no Wi-Fi.

## Acceptance

- App: frame carries the amount for Nequi Bre-B, null otherwise; a connected
  subscriber receives frames even with no speaker peer; the key is extracted
  from the stored payload; 275 existing tests stay green.
- Firmware: cannot be verified until the board is flashed; the app side must not
  depend on it.
