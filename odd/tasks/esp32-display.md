# Pantalla externa QR Libre: contrato app ↔ firmware

Producto oficial: **ESP32-32E de 2,8"** (240×320, táctil, batería, parlante y
RGB). La C3 de 1,44" (128×128, sin parlante) queda como **kit de validación**
del protocolo, no se vende.

El firmware vive en el repositorio privado `ASSSIE-SAS/qr-libre-firmware`.
Este documento es el lado de la app; la decisión de producto y el contrato v2
están en `qr-libre-firmware#49`.

## Lado de la app

1. **Frame `v2:` con AES-128-GCM** y llave derivada del `secret` por
   HKDF-SHA256. El `v1:` en texto plano se rechaza. Payload mínimo:
   `id`, `app`, `pkg`, `provider_verified`, `epoch_ms`, `verdict`,
   `amount_minor`, `counter`. Nunca `title` ni `body`.
2. **Solo cruzan créditos.** El frame lleva `amount_minor` solo cuando la app
   verificó el proveedor y reconoció un abono. Débitos, promociones y avisos
   desconocidos se quedan en el teléfono.
3. **Proveedor verificado.** `pkg` es el package de origen y
   `provider_verified` solo es `true` si la app comprobó la firma del APK
   contra las huellas SHA-256 fijadas del proveedor en `ProviderVerifier`. El
   firmware exige `provider_verified` cuando está presente; un frame 0.6.0 sin
   esos campos se acepta por compatibilidad usando `amount_minor`.
4. **QR completo en el provisioning.** La app envía
   `{"v":2,"secret":"…","svc":"…","key":"…","qr":"<payload Bre-B>"}`. `key` y
   `qr` son opcionales; la 2,8" dibuja el QR, la C3 solo la llave. La app
   valida el payload Bre-B y no lo edita en la pantalla.
5. **Allowlist.** Con una pantalla provisionada, la app solo notifica la
   dirección BLE guardada; las demás conexiones se cancelan. El parlante de
   dos teléfonos queda como beta y usa la dirección registrada en su primer
   emparejamiento. El secreto rota al desemparejar; el contador va atado al
   secreto.
6. **Administración desde la app.** Emparejar/desemparejar, rol, voz/tono,
   volumen, mute, brillo, batería/estado, firmware y diagnóstico se manejan
   por BLE autenticado. BOOT queda para emparejar/recuperar; la consola USB es
   solo de desarrollo.
7. **Firmware en la app, no en un servidor.** La app lleva las imágenes
   firmadas y el manifiesto por modelo/protocolo; la placa verifica firma y
   versión. Solo se actualiza hacia adelante; nunca se baja de versión. La
   vuelta atrás A/B solo aplica si la versión nueva no arranca. En 0.8+ el
   permiso `INTERNET` existe únicamente para la sincronización opcional de
   observaciones por correo (`api.asssie.co`); las notificaciones locales y el
   enlace BLE siguen funcionando sin red.

## Provisionamiento (lo implementa el firmware)

- Device name `QR Libre`; service `6f2a0001-9c3b-4d1e-8a55-7b0d6c1e2f10`,
  anunciado solo en modo emparejar (primer arranque sin par o BOOT 3 s).
- `6f2a0002-…`: WRITE con cifrado y autenticación; bond LE Secure Connections
  + MITM con passkey de 6 dígitos.
- `6f2a0003-…`: READ/NOTIFY con `esperando`, `ok` o `err <motivo>`.
- JSON UTF-8: `v=2`, `secret` base64url de 16 bytes, `svc` UUID, `key`
  opcional, `qr` opcional. La app debe confirmar `ok` antes de darse por
  emparejada.
- La placa usa una dirección pública estable, la misma como periférico y como
  central; la app la guarda para la allowlist.

## Pantalla oficial (2,8")

- **Reposo:** QR Bre-B completo con nombre del comercio; la C3 muestra solo la
  llave. Sin total del día visible.
- **Pago:** monto grande durante **8 s** (configurable 5–15), etiqueta
  “Aviso de pago”, luego vuelve al reposo. Nunca “Pago recibido”.
- **Voz grabada + tono de respaldo**, volumen/mute desde la app. Si la
  pantalla emparejada recibe el aviso, el celular calla. Si está apagada, lejos
  o la rechaza, lo anuncia el celular: la pantalla es un accesorio opcional y
  la app debe funcionar igual sin ella.
- **Batería:** uso principal enchufado; 1200 mAh como respaldo. Batería baja:
  icono + estado por BLE a la app.
- **Actualización:** cable USB-C para el flash inicial; BLE OTA firmada, A/B y
  anti-rollback; sin Wi-Fi en la base.

## Aceptación

- La C3 valida protocolo, pairing, replay y allowlist con un pago real.
- La 2,8" valida QR escaneable, voz/volumen, batería y OTA antes de entregar.
- Un suscriptor no emparejado no recibe frames; replay y re-pair se prueban.
- La app mantiene la red opcional solo para el backend propio y el firmware no habilita Wi-Fi en la base.
