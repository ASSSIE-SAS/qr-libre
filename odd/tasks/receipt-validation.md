# Feature: validación física de comprobantes Nequi (app)

## Objetivo

Agregar a QR Libre una pantalla “Validar comprobante” que escanea con la cámara
el QR del comprobante de Nequi, lo valida en el backend (flujo Nequi),
detecta si el pago ya está registrado por correo, notificación o escaneo
previo, y registra como pago nuevo los que no estaban.

## Specs

- **S1.** Nueva pantalla `ReceiptScreen` (“Validar comprobante”) accesible
  desde el tab QR y desde Ajustes. Si no hay teléfono vinculado
  (`DeviceTokenStore`), muestra explicación y un botón para ir a Validación.
  Si no se aceptaron los términos vigentes, pasa por el gate legal y continúa
  a la pantalla. `Dest.RECEIPT` con back al padre (QR/Ajustes).
- **S2.** Escanea con el lector existente (ZXing `ScanContract`/`ScanOptions`,
  formato QR) y envía el texto a `POST /v1/observations/verify-receipt` con el
  bearer del dispositivo. Nunca loguea el token ni el QR.
- **S3.** Resultados visibles:
  - válido y nuevo → registra y muestra “Pago validado y registrado” con el
    monto.
  - duplicado (backend o local) → “Pago duplicado”, indicando el canal
    (correo, notificación o escaneo previo) cuando se conoce.
  - inválido/vencido/reversado/fallido → “Transferencia no exitosa” +
    “Revisa la app de Nequi.”
  - error de red/servidor → “No se pudo validar el comprobante. Revisa
    internet e intenta de nuevo.”
  - 401 → mensaje de teléfono no vinculado; 426 → mensaje de actualización
    existente (`validation_upgrade_required`).
- **S4.** Antes de registrar, cruce local contra `CapturesDb` (notificaciones,
  filas de correo y comprobantes previos) y `EmailObservationsDb` (caché de
  observaciones): mismo proveedor Nequi, crédito, mismo `amount_minor`, tiempo
  dentro de ±120 s del `occurred_at` del comprobante. Si hay coincidencia no se
  llama a `from-receipt` y se muestra “Pago duplicado”.
- **S5.** Si es nuevo: `POST /v1/observations/from-receipt`; con `201` inserta
  fila local con `CaptureSource.RECEIPT` (`wire="receipt"`), `verified=true`,
  `observation_seq = seq` de la observación devuelta, misma forma Nequi
  (“Bre-B”, “Te enviaron $X.”) para clasificarse como crédito y sumar en
  Inicio/Historial. Con `200` (duplicado) muestra pago duplicado. La
  observación sincronizada por el vigilante de correo con el mismo `seq` no
  crea otra fila (`hasObservation(seq)`). El promedio/dedupe de totales trata
  `RECEIPT` como `NOTIFICATION` al cruzar contra `EMAIL`.
- **S6.** `BackendClient` agrega `verifyReceipt(token, signature)` y
  `registerReceipt(token, signature)` con tipos sellados y parseo robusto
  (`EmailObservation` añade `source: String? = null`). Códigos: verify
  `200/401/403?/426/503`; register `201/200/422/401/426/503`. Cuerpo
  `{"detail_signature": "..."}`, header Bearer, sin redirecciones.
- **S7.** Strings es/en/zh con placeholders equivalentes
  (`ResourceStringsTest`); etiqueta de historial “Comprobante” para filas
  `RECEIPT`; `CaptureSource.fromWire("receipt")` y export/import estables.
- **S8.** Privacidad: actualizar `docs/legal/aviso-de-privacidad.md`,
  `docs/legal/politica-de-tratamiento.md`, sus copias en `res/raw` y
  `PrivacyScreen`/strings: al validar un comprobante el QR escaneado se envía
  al backend de ASSSIE SAS, que consulta la API de Nequi; no se guarda el QR
  crudo ni el nombre del pagador. Subir `LegalGate.LEGAL_VERSION` a 3.
- **S9.** Tests: `BackendClientTest` (verify/register válidos, duplicado,
  inválido, 401, 426, 503, JSON roto), tests puros de cruce local (captura
  notificación/correo/comprobante, proveedor distinto, débito, fuera de
  ventana, mismo monto), fila de historial/clasificación, dedupe de totales
  receipt+email, strings, import/export de `CaptureSource.RECEIPT`. Correr
  `./gradlew --offline :app:testFullDebugUnitTest`, `:app:testLiteDebugUnitTest`
  y `:app:assembleDebug` (full y lite si el entorno lo permite).

## Tasks

- **T1.** `BackendClient`: datos/tipos, endpoints, parseo y tests. — done
- **T2.** `CaptureSource.RECEIPT`, dedupe de totales, sync identity y label de historial + tests. — done
- **T3.** Paquete `receipt`: cruce local puro y registro en historial + tests. — done
- **T4.** `ReceiptScreen` + navegación (`Dest.RECEIPT`, gate legal, entrada desde QR y Ajustes) + strings. — done
- **T5.** Privacidad/legal (docs, raw, PrivacyScreen, `LEGAL_VERSION=3`) + tests. — done
- **T6.** Tests completos y builds full/lite. — done

## Log

- **L1.** "asi es se debe registrar como pago nuevo validar que no llego al
  correo o notificacion de ese pago para validar que es el mismo pago en cado
  caso"
- **L2.** "adicionalmente si ese pago ya fue escaneado se debe validar como
  pago duplicado y me gusta la A"
- **L3.** "procede" (aprueba el diseño híbrido A y el plan de implementación).
- **L4.** Implementado T1–T5 en `feat/receipt-validation`: cliente HTTP y
  parseo, cruce local ±120 s, fila de historial verificada con
  `observation_seq`, pantalla `ReceiptScreen` con entrada desde QR/Ajustes y
  gate legal, strings es/en/zh, privacidad/legal y `LEGAL_VERSION=3`. Con
  `ANDROID_HOME=/Users/erik/Library/Android/sdk ./gradlew --offline test
  assembleDebug`: BUILD SUCCESSFUL; 693 tests por variante, 0 fallos; APKs
  full y lite debug construidas.
- **L5.** Código y plan en el commit `9ac2856` de `feat/receipt-validation`.
