# Validación física de comprobantes Nequi (app) — plan de implementación

**Spec:** `odd/tasks/receipt-validation.md` (S1–S9)

**Tech:** Kotlin, Jetpack Compose, ZXing embedded (ya presente), JUnit 4,
MockWebServer (ya presente en tests), SQLite (`CapturesDb`,
`EmailObservationsDb`). Sin dependencias nuevas.

**Contrato HTTP del backend**

- `POST /v1/observations/verify-receipt` (Bearer token del dispositivo)
  - body `{"detail_signature":"<qr>"}`
  - `200 {"status":"valid","tran_id":"M...","provider":"Nequi","amount_minor":15000,"currency":"COP","occurred_at":"2026-12-18T08:25:16-05:00"}`
  - `200 {"status":"duplicate", ...campos de valid..., "duplicate_source":"email","duplicate_matched_by":"reference","duplicate_occurred_at":"..."}`
  - `200 {"status":"invalid"}`
  - `401`, `426`, `503`
- `POST /v1/observations/from-receipt` (mismo body/Bearer)
  - `201` JSON observación creada; `200` JSON observación existente/duplicada
  - `422 {"status":"invalid"}`, `401`, `426`, `503`

## Global constraints

- Nunca loguear QR, token ni datos del pagador.
- Código/identificadores/comentarios en inglés; strings visibles en es/en/zh
  con los mismos placeholders; docs Markdown en español y sin voseo.
- No agregar permisos ni dependencias.
- No tocar `main`; commits locales en `feat/receipt-validation`.

---

### Task 1 — `BackendClient` y tests

**Files:** Modify
`android/app/src/main/java/co/asssie/qrlibre/data/network/BackendClient.kt`;
Test:
`android/app/src/test/java/co/asssie/qrlibre/data/BackendClientTest.kt`.

**Interfaces:**

```kotlin
internal data class ReceiptPayment(
    val tranId: String,
    val amountMinor: Long,
    val currency: String,
    val occurredAt: String,
    val duplicateSource: String? = null,
)

internal sealed interface ReceiptVerifyResult {
    data class Valid(val payment: ReceiptPayment) : ReceiptVerifyResult
    data class Duplicate(val payment: ReceiptPayment) : ReceiptVerifyResult
    object Invalid : ReceiptVerifyResult
    object Unauthorized : ReceiptVerifyResult
    object UpgradeRequired : ReceiptVerifyResult
    object Unavailable : ReceiptVerifyResult
}

internal sealed interface ReceiptRegisterResult {
    data class Created(val observation: EmailObservation) : ReceiptRegisterResult
    data class Duplicate(val observation: EmailObservation) : ReceiptRegisterResult
    object Invalid : ReceiptRegisterResult
    object Unauthorized : ReceiptRegisterResult
    object UpgradeRequired : ReceiptRegisterResult
    object Unavailable : ReceiptRegisterResult
}

internal fun receiptRequestBody(signature: String): String? // null if blank/too long
```

- `EmailObservation` añade `val source: String? = null` al final; parsearlo en
  la lista (`item.optString("source").takeIf { it.isNotBlank() }`) y en el
  parser de observación única (refactorizar helper).
- `BackendClient.verifyReceipt(token: String, signature: String): ReceiptVerifyResult`:
  body vía `receiptRequestBody` (trim; 1..1024 bytes; sin caracteres de
  control; si no → `Invalid` sin red), `POST
  /v1/observations/verify-receipt`, `request("POST", path, token = token, body = body)`.
  `200` parsea JSON:
  - `status == "valid"` → `Valid(payment)`
  - `status == "duplicate"` → `Duplicate(payment con duplicate_source)`
  - `status == "invalid"` → `Invalid`
  - otro/malformado → `Unavailable`
  Campos requeridos: `tran_id` no vacío, `amount_minor > 0`, `currency == "COP"`,
  `occurred_at` no vacío.
  `401` → Unauthorized, `426` → UpgradeRequired, `400/422` → Invalid,
  resto → Unavailable.
- `BackendClient.registerReceipt(token: String, signature: String): ReceiptRegisterResult`:
  `POST /v1/observations/from-receipt`. `201` → `Created(parseObservation)`,
  `200` → `Duplicate(parseObservation)`, `422/400` → Invalid, `401` →
  Unauthorized, `426` → UpgradeRequired, resto → Unavailable. Parsear la
  observación con `seq > 0`, `provider` no vacío, `amount_minor > 0`,
  `currency == "COP"`; si no → Unavailable.
- Tests en `BackendClientTest` (MockWebServer): verify valid, duplicate con
  `duplicate_source`, invalid, malformed, 401/426/503; verify body/header/path;
  register 201/200/422/401/426/503 y bitácora de campos; `receiptRequestBody`
  rechaza vacío/largo/control.

---

### Task 2 — `CaptureSource.RECEIPT`, dedupe y label

**Files:** Modify
`android/app/src/main/java/co/asssie/qrlibre/domain/CaptureSource.kt`,
`.../domain/CreditSelection.kt`,
`.../ui/HistoryPresentation.kt`,
`.../ui/HistoryScreen.kt`,
`android/app/src/main/res/values*/strings.xml`;
Tests:
`.../ui/HistoryTotalsTest.kt`,
`.../ui/VerifiedCreditTest.kt`,
`.../domain/SyncCreditsTest.kt`,
`.../data/CaptureExportTest.kt` / `CaptureImportTest.kt` si aplica.

- `CaptureSource.RECEIPT("receipt")`. `fromWire("receipt")` lo devuelve.
- `CaptureLabel.RECEIPT`; `captureLabel`: `source == RECEIPT` (aunque
  verified=true) → `CaptureLabel.RECEIPT` (revisar orden: antes de `!verified`
  o después; una fila receipt es verified; colocarlo antes o después del
  chequeo EMAIL de forma consistente); `HistoryScreen` mapea a
  `R.string.history_label_receipt`.
- `dedupeCrossChannelCredits`: procesar también `CaptureSource.RECEIPT` como
  no-email que empareja y descarta el `EMAIL` coincidente (misma lógica que
  `NOTIFICATION`). Mantener comportamiento existente.
- `syncUid`/`syncFrameId`: para `(EMAIL o RECEIPT)` con `observationSeq != null`
  usar `"e:$seq"` / `seq`.
- `syncUid` fallback RECEIPT sin seq: `"n:$id"` (igual que antes).
- Tests: dos filas receipt+email misma ventana/monto cuentan una vez; receipt
  verificada suma; label receipt; sync uid de receipt con seq; export/import
  roundtrip de source receipt (si los tests existentes recorren sources).

---

### Task 3 — Paquete `receipt`: cruce local y registro en historial

**Files:** Create
`android/app/src/main/java/co/asssie/qrlibre/receipt/ReceiptLocalMatch.kt`
(y/o `ReceiptHistory.kt`);
Tests:
`android/app/src/test/java/co/asssie/qrlibre/receipt/ReceiptLocalMatchTest.kt`.

**Interfaces:**

```kotlin
internal const val RECEIPT_MATCH_WINDOW_MS = 120_000L

internal enum class ReceiptChannel { NOTIFICATION, EMAIL, RECEIPT }

internal data class ReceiptLocalMatch(val channel: ReceiptChannel)

internal fun findLocalReceiptDuplicate(
    amountMinor: Long,
    occurredAtMs: Long,
    captures: List<Capture>,
    observations: List<EmailObservation>,
    windowMs: Long = RECEIPT_MATCH_WINDOW_MS,
): ReceiptLocalMatch?

internal fun receiptChannelFromSource(source: String?): ReceiptChannel?

internal fun receiptHistoryEpochMs(occurredAt: String?, fallbackMs: Long): Long

internal fun recordReceiptInHistory(
    context: Context,
    observation: EmailObservation,
): Boolean
```

- Cruce capturas: por cada `Capture`, saltar si `epochMs` fuera de
  `occurredAtMs ± windowMs`; exigir `classifyNotice(packageName, title, body) ==
  NoticeKind.CREDIT`; `parsePaymentNotice(...)` con `provider.equals("Nequi",
  ignoreCase = true)` y `amountMinor` igual; canal según `capture.source`
  (`EMAIL` → EMAIL, `RECEIPT` → RECEIPT, si no NOTIFICATION).
- Cruce observaciones: `emailBankLabel(provider)` == "Nequi";
  `isCreditObservation(observation)`; `amountMinor` igual; `occurredAt` no
  vacío y `observationEpochMillis(occurredAt, Long.MIN_VALUE)` distinto de
  `Long.MIN_VALUE` y dentro de la ventana → `EMAIL`.
- `receiptChannelFromSource`: `"email"`→EMAIL, `"receipt_validation"`→RECEIPT,
  `"android_notification"`→NOTIFICATION, otro/null→null.
- `recordReceiptInHistory`: usa `emailHistoryRow(observation)` (forma Nequi
  “Bre-B”/“Te enviaron $X.”); si `!isCreditObservation` o no hay fila →
  false; si `CapturesDb.hasObservation(observation.seq)` → false; inserta con
  `source = CaptureSource.RECEIPT`, `verified = true`,
  `observationSeq = observation.seq`, `epochMs = observationEpochMillis(...)`;
  notifica `CaptureEvents.notifyChanged()` si insertó (id > 0).
- Tests puros: match notification, email cache, receipt previa, mismo monto
  pero fuera de ventana, otro proveedor, débito no coincide, ventana exacta
  ±120 s, `receiptChannelFromSource`.

---

### Task 4 — `ReceiptScreen`, navegación y strings

**Files:** Create
`android/app/src/main/java/co/asssie/qrlibre/ui/ReceiptScreen.kt`;
Modify `.../ui/Dest.kt`, `.../ui/QrLibreApp.kt`, `.../ui/SettingsScreen.kt`,
`.../ui/QrScreen.kt`, `android/app/src/main/res/values*/strings.xml`;
Tests: `.../ui/DestTest.kt`, `.../res/ResourceStringsTest.kt` (si hace falta),
`.../ui/ReceiptOutcomeTest.kt` (opcional para mapeo puro).

- `Dest.RECEIPT`: `backDestination(RECEIPT) = SETTINGS`; `gearDestination`
  incluye `RECEIPT -> SETTINGS`.
- En `QrLibreApp`:
  - `var receiptParent by rememberSaveable { mutableStateOf(Dest.SETTINGS) }`
  - `var pendingReceipt by rememberSaveable { mutableStateOf(false) }`
  - `requestReceipt(parent)`: si `LegalGate.canUseDataFeatures(...)` →
    `receiptParent = parent; dest = Dest.RECEIPT`; si no → `pendingReceipt =
    true; pendingValidation = false; receiptParent = parent; dest = Dest.LEGAL`.
  - `LegalScreen`: `onAccept` si `pendingReceipt` → limpiar y
    `dest = Dest.RECEIPT` (en vez de `Dest.VALIDATION`); `onDecline` y `onBack`
    del gate → `dest = receiptParent`; `BackHandler` para `Dest.LEGAL` con
    `pendingReceipt` limpia y vuelve a `receiptParent`; `Dest.RECEIPT` back →
    `receiptParent`.
  - `SettingsScreen` nueva prop `onOpenReceipt` y fila “Validar comprobante”
    (en la sección de dispositivos/validación, y en la diaria de lite junto a
    Validation).
  - `QrScreen` nueva prop `onOpenReceipt` y tarjeta/botón “Validar comprobante”
    debajo del QR guardado o vacío, para abrir `requestReceipt(RootTab.QR)` o
    `dest = RECEIPT` con padre correcto (desde QR, el padre debe volver al tab
    QR: usar `receiptParent` y BackHandler; para el back físico desde RECEIPT
    volver a `Dest.HISTORY` con `rootTab = RootTab.QR` si se abrió allí).
- `ReceiptScreen(onBack, onOpenValidation)`:
  - Header con `BackHeader`/`QrHeader` existente y título
    `R.string.receipt_validation_title`.
  - Si no hay token: explicación `receipt_validation_unpaired_*` y botón
    “Ir a Validación”.
  - Si hay token: texto de ayuda, botón “Escanear comprobante” con
    `rememberLauncherForActivityResult(ScanContract())` y `ScanOptions`
    (QR_CODE, prompt `receipt_validation_scan_prompt`, sin beep, orientación
    libre); botón “Escanear otro” tras un resultado.
  - Al recibir el texto: `scope.launch`, estado busy; en `Dispatchers.IO`:
    1. `client.verifyReceipt(token, contents)`.
    2. `Invalid` → outcome failed; `Unavailable` → unavailable;
       `Unauthorized` → unauthorized; `UpgradeRequired` → upgrade.
    3. `Duplicate(payment)` → outcome duplicate con canal
       `receiptChannelFromSource(payment.duplicateSource)`.
    4. `Valid(payment)`:
       - `occurredAtMs = observationEpochMillis(payment.occurredAt, now)`;
       - `captures = CapturesDb.get(context).recentCaptures(1000)`;
       - `observations = EmailObservationsDb.get(context).recent(500)`;
       - `local = findLocalReceiptDuplicate(payment.amountMinor, occurredAtMs, captures, observations)`;
       - si `local != null` → duplicate(local.channel) sin llamar register;
       - si no: `client.registerReceipt(token, contents)`:
         - `Created(obs)` → `recordReceiptInHistory(context, obs)` y outcome
           registered con monto `obs.amountMinor`;
         - `Duplicate(obs)` → duplicate(
           `receiptChannelFromSource(obs.source)`);
         - `Invalid` → failed; `Unauthorized` / `UpgradeRequired` /
           `Unavailable` → sus outcomes.
  - Mostrar tarjeta de resultado con título/cuerpo según outcome; para
    duplicado mostrar canal cuando no sea null:
    “Ya estaba registrado por correo/notificación/escaneo previo.”
    (strings separados por canal para traducir). Monto con `formatCop`.
  - Strings es/en/zh (mismos placeholders):
    - `receipt_validation_title`: "Validar comprobante" / "Validate receipt" / "验证凭证"
    - `receipt_validation_intro`: explica escanear QR del comprobante Nequi; si es válido y nuevo se registra; si ya estaba, avisa.
    - `receipt_validation_scan`: "Escanear comprobante"
    - `receipt_validation_scan_prompt`: "Escanea el QR del comprobante de Nequi"
    - `receipt_validation_validating`: "Validando comprobante…"
    - `receipt_validation_scan_again`: "Escanear otro"
    - `receipt_validation_unpaired_title`: "Primero vincula este teléfono"
    - `receipt_validation_unpaired_body`: "La validación del comprobante usa el backend. Ve a Validación y vincula tu teléfono."
    - `receipt_validation_open_validation`: "Ir a Validación"
    - `receipt_validation_result_registered_title`: "Pago validado y registrado"
    - `receipt_validation_result_registered_body`: "Se registró el pago de %1$s."
    - `receipt_validation_result_duplicate_title`: "Pago duplicado"
    - `receipt_validation_result_duplicate_body`: "Este pago ya estaba registrado."
    - `receipt_validation_result_duplicate_channel`: "Ya estaba registrado por %1$s."
    - `receipt_validation_channel_email`: "correo"
    - `receipt_validation_channel_notification`: "notificación"
    - `receipt_validation_channel_receipt`: "escaneo previo"
    - `receipt_validation_result_failed_title`: "Transferencia no exitosa"
    - `receipt_validation_result_failed_body`: "Revisa la app de Nequi."
    - `receipt_validation_unavailable`: "No se pudo validar el comprobante. Revisa internet e intenta de nuevo."
    - `receipt_validation_unauthorized`: "Este teléfono no está vinculado. Ve a Validación para conectarlo."
    - `receipt_validation_settings_detail`: "Escanea el QR del comprobante de Nequi."
    - `history_label_receipt`: "Comprobante" / "Receipt" / "凭证"
    - `privacy_receipt_title`: "Validar comprobantes (opcional)"
    - `privacy_receipt_body`: "Si escaneas el QR de un comprobante Nequi, el contenido del QR viaja al backend de ASSSIE SAS, que consulta la API de Nequi para verificar el pago. No se guarda el QR crudo ni el nombre del pagador; si el pago es nuevo se guarda como observación con monto, fecha y referencia."
  - Actualizar `ResourceStringsTest` si es necesario (solo si agrega chequeos; los keys deben existir en los tres idiomas).

---

### Task 5 — Privacidad y legal

**Files:** Modify `docs/legal/aviso-de-privacidad.md`,
`docs/legal/politica-de-tratamiento.md`,
`android/app/src/main/res/raw/legal_aviso.txt`,
`android/app/src/main/res/raw/legal_politica.txt`,
`android/app/src/main/java/co/asssie/qrlibre/ui/PrivacyScreen.kt`,
`android/app/src/main/java/co/asssie/qrlibre/domain/LegalGate.kt`,
strings; Tests:
`android/app/src/test/java/co/asssie/qrlibre/ui/PrivacySectionsTest.kt`
(actualizar a 7 secciones), `LegalTextsTest` (debe seguir verde).

- Aviso: agregar viñeta/bullet de validación de comprobantes (QR enviado al
  backend, consulta a Nequi, sin guardar QR crudo ni nombre del pagador; se
  guarda monto/fecha/referencia como observación 90 días). Mantener teléfono
  `300 520 4177`, sin voseo.
- Política: agregar fila en tabla de la sección 4 y mención en secciones 9
  (terceros/subencargados: API de Nequi para validación) y 11 (retención:
  observación 90 días; QR no se almacena). Sin voseo.
- Copias `res/raw` actualizadas en paralelo (texto plano con viñetas `•`).
- `PrivacyScreen`: agregar sección `privacy_receipt_title/body` (actualizar
  test a 7 secciones y `eachSectionKeepsItsOwnBody`).
- `LegalGate.LEGAL_VERSION = 3`.

---

### Task 6 — Verificación

Desde `android/`:
- `./gradlew --offline :app:testFullDebugUnitTest`
- `./gradlew --offline :app:testLiteDebugUnitTest`
- `./gradlew --offline :app:assembleFullDebug :app:assembleLiteDebug` (o
  `./gradlew --offline test assembleDebug` según flavors del repo)
