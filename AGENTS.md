# Instrucciones para agentes de código (Codex, Claude Code y otros)

Cada regla vive en un solo documento:

- **Flujo de trabajo** (issues, ramas, pull requests, aprobación, commits, qué nunca se sube): [`CONTRIBUTING.md`](CONTRIBUTING.md). Es para personas y agentes por igual, y este archivo no lo repite: **léelo antes de empezar**.
- **Instrucciones técnicas para agentes** (arquitectura, frontera full/lite, permisos, secretos, privacidad): este archivo. Codex lo lee directamente; Claude Code lo carga desde `CLAUDE.md`.

Si una regla técnica cambia, cámbiala aquí. Si cambia el flujo, cámbialo en `CONTRIBUTING.md`.

> **Este repositorio es público.** Nunca publiques aquí detalles de repositorios privados de la organización, vulnerabilidades explotables sin parchear ni datos reales de comercios (llaves Bre-B reales, capturas, correos o seriales de teléfonos de prueba).

## Mapa del código

| Ruta | Qué hay |
|---|---|
| `android/app/src/main/java/co/asssie/qrlibre/data/` | Almacenamiento (`CapturesDb`, `EmailObservationsDb`, `RadarStore`, `PairingStore`, `SpeakerCreditStore`, `DeviceTokenStore`, `AccountTokenStore`, `KeystoreSecrets`), parser (`PaymentNotice`, `BreBPayload`), cliente HTTPS (`BackendClient`) |
| `android/app/src/main/java/co/asssie/qrlibre/notifications/` | `QrLibreNotificationListener` (solo `full`), `ProviderVerifier` (pinning SHA-256) |
| `android/app/src/main/java/co/asssie/qrlibre/bluetooth/` | `CaptureBroadcaster`, `CaptureReceiver` |
| `android/app/src/main/java/co/asssie/qrlibre/pairing/` | Formato de tramas `v2:` (`FrameCrypto`, `CapturePayloadParser`) |
| `android/app/src/main/java/co/asssie/qrlibre/email/` | `EmailWatchService`, `EmailWatchBootReceiver`, cursor y polling |
| `android/app/src/main/java/co/asssie/qrlibre/speaker/` | `SpeakerService`, `LocalAnnouncer`, `AnnouncementGate` |
| `android/core/domain/src/main/java/co/asssie/qrlibre/domain/` | Módulo `:core:domain`, Kotlin puro sin Android: parser (`PaymentNotice`), selección de créditos, Radar/GMF 4×1000, ventanas de día y semana, `EmailObservation` |
| `android/app/src/main/java/co/asssie/qrlibre/ui/` | Pantallas Compose (`HistoryScreen` para Inicio/Historial, `PortafolioScreen`, `QrScreen`, `SettingsScreen`, `AccountScreen`, `AccountRegistrationScreen`, `PairingScreen`, `ValidationScreen`, `PrivacyScreen`, `LegalScreen`, `OnboardingScreen`, `LiteOnboardingScreen`) |
| `android/app/src/lite/` | Overrides de la edición `lite` (sin `NotificationListenerService`) |
| `.github/release-permissions.txt` | Lista exacta de permisos de la full, auditada en cada release (`release-audit.yml`); la lite usa `release-permissions-lite.txt` |
| `odd/tasks/` | Especificaciones de tareas |

## Reglas técnicas

### Frontera `full` vs `lite` y permisos
- La edición `lite` **nunca** declara `QrLibreNotificationListener` ni su intent-filter en el manifiesto compilado; el job `android` de CI lo valida en cada PR.
- La edición `lite` tampoco declara Bluetooth, `FOREGROUND_SERVICE_CONNECTED_DEVICE` ni `SpeakerService`: el segundo teléfono solo existe en la `full`. CI lo valida en cada PR.
- No agregues permisos nuevos ni dependencias que los inyecten sin justificarlo en la issue y actualizar `.github/release-permissions.txt` y `README.md` en el mismo PR.
- La app habla únicamente con `https://api.asssie.co` (`network_security_config.xml` prohíbe cleartext y `BackendClient` desactiva redirecciones). La actualización también baja de `/v1/app/apk` en `api.asssie.co`; la app nunca descarga el APK desde GitHub (el navegador solo se abre como alternativa si el dueño la elige).
- Un aviso es siempre una **observación del celular o del correo, nunca un pago confirmado por el banco**.
- La cuenta personal es opcional y separada del comercio: el correo personal, el nombre y la sesión de cuenta (`qru_`) no reemplazan al correo de validación ni al token de dispositivo (`qrd_`). El nombre, la foto (reducida y sin EXIF) y las preferencias visuales (tema, horas del turno y ocultar saldo) siguen a la cuenta (`data/sync/`), solo con la versión legal vigente aceptada. Los avisos leídos de notificaciones, el parlante emparejado y la clave Bre-B nunca se suben.

### Secretos, firma y privacidad
- **Nunca leas, imprimas ni subas:** `keystore.properties`, `*.jks`, `*.apk`, `*.aab`, secretos de emparejamiento reales ni llaves Bre-B reales.
- Nunca registres en `Log.*` montos, textos de notificaciones, llaves Bre-B, tokens Bearer ni direcciones MAC/secretos.
- Los reportes de seguridad se envían en privado al equipo de ASSSIE SAS, nunca en las issues públicas de este repositorio.
- Este repositorio mantiene las funciones actuales de la app. No agregues funciones de administración ni de manejo de hardware.

### Calidad de código (#290)
- Capas y fronteras: [`docs/architecture.md`](docs/architecture.md) (ui → domain ← data; `:core:domain` no lleva el plugin de Android, así que `import android.*` no compila).
- Límites: archivo nuevo ≤ 300 líneas (nunca > 600), función ≤ 30 (Detekt 60), Composable ≤ 80, parámetros ≤ 6; archivos grandes congelados en `android/config/quality/line-baseline.txt`.
- Desde `android/`: `./gradlew --no-daemon detekt ktlintCheck`, `python3 scripts/check_file_sizes.py` y `python3 scripts/check_boundaries.py`. Los baselines de Detekt/ktlint están en `config/` de cada módulo (`android/app/config/`, `android/core/domain/config/`); los de tamaño y fronteras, en `android/config/quality/`.

### Verificación antes de abrir un PR
1. Desde `android/`: `./gradlew test assembleDebug detekt ktlintCheck` en verde para `full` y `lite` (si no hay JDK/Android SDK en el entorno local, indícalo en el PR y verifica el check de CI), y `python3 scripts/check_file_sizes.py` y `python3 scripts/check_boundaries.py` desde `android/`.
2. No dejes archivos temporales (`.kotlin/`, `build/`, `.gradle/`) rastreados en Git.
