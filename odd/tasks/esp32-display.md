# Pantalla ESP32-C3: monto y llave Bre-B

Hardware objetivo: Spotpear ESP32-C3 1.44" (ST7735S, SPI, 128x128), 5 V, LiPo
de 3.7 V opcional. Firmware en C++ con PlatformIO (Arduino + NimBLE-Arduino).
Transporte: BLE. La pantalla es un central que se suscribe al servicio de
captura y recibe los mismos frames firmados que el parlante.

El código del firmware vive en el repositorio privado
`ASSSIE-SAS/qr-libre-firmware`; este repositorio guarda solo el lado de la app y
el contrato de cable descrito abajo, porque el firmware no es público.

Decisión: la pantalla mide 128 px de ancho y el QR Bre-B necesita 85 módulos
(3 px cada uno = 255 px), así que **el QR no se dibuja en este dispositivo**.
Muestra el monto cuando llega un pago y la llave Bre-B del comerciante cuando
está en reposo.

## Lado de la app (este repositorio)

1. **Frame cifrado `v2:`**: AES-128-GCM con una llave derivada del `secret`
   por HKDF-SHA256 (el viejo frame `v1:` en texto plano se rechaza). Incluye `amount_minor` (null cuando el aviso no se reconoce como
   abono) para que la pantalla muestre "$ 35.000" en vez del texto crudo. No
   incluye `title` ni `body`; la pantalla nunca recibe el texto de la
   notificación. El `counter` persistente permite rechazar un frame repetido.
2. **Envío a cada suscriptor**: el emisor notifica a todo central suscrito al
   servicio de captura, sea el parlante o la pantalla. La pantalla es un
   consumidor adicional, no un reemplazo. El emisor sigue anunciándose mientras
   haya cupo, hasta tres dispositivos conectados a la vez.
3. **Extracción de la llave del payload Bre-B**: `CO.COM.RBM.LLA` → la etiqueta
   01 guarda la llave (`3229201506`). Puro y probado.
4. **Provisionamiento**: la pantalla "Pantalla externa" escribe
   `{v, secret, svc, key}` al dispositivo por BLE para que el ESP32 pueda
   verificar los frames y dibujar la llave sin teclado. La app guarda la
   dirección BLE y la etiqueta de la pantalla por separado, porque todas las
   placas se anuncian con el mismo nombre.

La app no escribe frames de pago en la pantalla. Solo escribe el objeto de
provisionamiento. Después de eso, la pantalla se conecta como central y se
suscribe a las notificaciones del servicio de captura; el teléfono nunca le
envía pagos por escritura.

## Contrato de provisionamiento (lo implementa el firmware)

- Device name `QR Libre`; service `6f2a0001-9c3b-4d1e-8a55-7b0d6c1e2f10`, advertised
  only while in provisioning mode (button held at boot).
- Characteristic `6f2a0002-...`, write, accepts one UTF-8 JSON with the keys in
  this order: `{"v":2,"secret":"<base64url>","svc":"<uuid>","key":"<llave>"}`.
  `key` is omitted, not null, when the phone has no Bre-B payload.
- LE bonding with a 6-digit passkey shown on the device screen; the system
  dialog on the phone handles the code.
- After the write the device leaves provisioning mode and reconnects as a
  subscriber to the capture service.

## Firmware (siguiente ola)

- C++ con PlatformIO, Arduino y NimBLE-Arduino para BLE.
- Al arrancar en modo normal: escanea y se conecta al servicio de captura
  provisionado, se suscribe a la característica y descifra/verifica cada frame
  con la llave derivada del `secret` guardado (HKDF-SHA256 + AES-128-GCM).
  Guarda el último `counter` aceptado en NVS y descarta cualquier frame que no
  sea estrictamente mayor, incluso después de un reinicio. No recibe pagos por
  escritura desde el teléfono.
- En reposo: "Bre-B" y la llave en texto grande. Con un frame verificado que
  traiga `amount_minor`: el monto grande durante 8 s y luego vuelve al reposo.
- Sin internet ni Wi-Fi.

## Aceptación

- App: el frame lleva el monto para Nequi Bre-B y null en los demás casos; un
  suscriptor conectado recibe frames aunque no haya parlante emparejado; la
  llave se extrae del payload guardado; las pruebas existentes siguen verdes.
- Firmware: no se puede verificar hasta flashear la placa; el lado de la app no
  debe depender de él.
