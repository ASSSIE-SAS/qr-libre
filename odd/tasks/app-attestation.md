# Feature: atestación de la app en QR Libre (fase 2)

## Objetivo

Enviar al backend una llave EC P-256 del Android Keystore atestada por el
sistema, registrarla por dispositivo y firmar las peticiones sensibles
(`verify-receipt`, `from-receipt`) para que solo la app oficial firmada por
ASSSIE SAS pueda usarlas cuando el backend esté en modo `enforce`.

## Specs

- **S1.** `DeviceAttestation` (paquete `co.asssie.qrlibre.attest`):
  - genera/regenera una llave EC P-256 en `AndroidKeyStore` (alias
    `qr-libre-attestation`) con `setAttestationChallenge(nonce)`;
  - obtiene la cadena de certificados en DER base64 y la envía;
  - firma el mensaje canónico exacto del backend
    `"{METHOD}\n{PATH_AND_QUERY}\n{TIMESTAMP}\n{SHA256_HEX_BODY}"` con
    `SHA256withECDSA` (DER) en base64;
  - guarda en prefs privadas el `device_id` atestado para no repetir el
    registro en cada arranque; al desemparejar/limpiar token borra la llave,
    el flag y las preferencias de atestación.
- **S2.** Flujo de registro:
  - `POST /v1/attest/challenge` (sin token) → challenge base64url;
  - `POST /v1/attest/register` (Bearer del dispositivo) con
    `{"challenge":"...","certificates":[...]}`;
  - 204 marca atestado; 400 (reto vencido/usado) se reintenta pidiendo otro
    reto; 403 token no dispositivo / atestación rechazada; 426 actualización;
    errores de red no bloquean el emparejamiento ni la app.
  - Se ejecuta después de emparejar (email OTP o código de operador) y al
    arrancar/entrar a la app para migrar dispositivos ya emparejados.
- **S3.** `BackendClient` agrega `attestChallenge()` y
  `registerAttestation(token, challenge, certificates)` con resultados
  sellados y parseo robusto. Las llamadas `verifyReceipt` y `registerReceipt`
  adjuntan `X-Attest-Timestamp` y `X-Attest-Signature` si hay firmador/llave
  disponible; el resto de llamadas no se firman en esta fase.
- **S4.** `ReceiptScreen`/`validateReceipt` garantiza la atestación antes de
  llamar a `verifyReceipt`/`registerReceipt` si el teléfono está emparejado
  y todavía no se registró (reintento una vez ante 400/403 de atestación si
  aplica). No loguea challenge, cadena, firma ni token.
- **S5.** Tests JVM: `canonicalAttestationMessage`, `BackendClient` con
  MockWebServer (challenge, register 204/400/403/401/426, headers de firma con
  firmador falso en verify/register), `DeviceAttestation`/prefs puras sin
  Android si se extraen; compilación de ambas ediciones. La generación de
  llave real se verifica en el POCO contra el backend.
- **S6.** Privacidad: la llave pública atestada es un dato técnico del
  dispositivo emparejado; no se agregaron textos legales nuevos en esta fase.

## Tasks

- **T1.** `DeviceAttestation` + par de llaves/Keystore y firmador canónico. — done
- **T2.** `BackendClient`: challenge/register y headers de firma. — done
- **T3.** Emparejamiento + arranque: `ensureAttestation`; limpieza al
  desemparejar; integración en `ValidationScreen`/`MainActivity`/`QrLibreApp`. — done
- **T4.** Strings/privacidad si aplica y tests JVM. — done
- **T5.** Verificación con `./gradlew --offline test assembleDebug` y prueba
  en POCO. — done (JVM y compilación full/lite; la llave real se prueba contra
  el backend desplegado).

## Log

- **L1.** Plan de fase 2 de #248; el usuario pidió proceder con fase 1 y luego
  fase 2.
- **L2.** Implementado T1–T5: `attest/DeviceAttestation.kt` (Keystore EC P-256
  con `setAttestationChallenge`, cadena DER base64, firma ECDSA canónica,
  prefs de dispositivo atestado, limpieza al desemparejar), `BackendClient`
  (`attestChallenge`, `registerAttestation`, headers `X-Attest-Timestamp`/
  `X-Attest-Signature` solo en comprobantes y solo si hay firmador),
  `ensureDeviceAttestation` tras emparejar, al abrir la app y antes de validar
  comprobantes. Tests JVM nuevos y `./gradlew --offline test assembleDebug`
  verde (full/lite).
