# Android: cuentas de usuario y correo de validación separado — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Registrar una cuenta personal en la app (correo + código) distinta del correo de validación del comercio, bloquear Mi cuenta en gris hasta que exista cuenta y renombrar “Validación reforzada” a “Registro del comercio”.

**Architecture:** Un `AccountTokenStore` cifrado guarda la sesión `qru_`; `BackendClient` suma los endpoints `/v1/account/*`. `AccountScreen` muestra el formulario gris con botón “Registrarme” sin sesión y lo habilita con sesión; el registro vive en `AccountRegistrationScreen`. `ValidationScreen` usa `/v1/account/merchants/*` cuando hay sesión de cuenta y mantiene `/v1/pair/*` para teléfonos sin cuenta; el `DeviceTokenStore` (`qrd_`) sigue siendo la sesión del comercio activo y el avatar sigue local.

**Tech Stack:** Kotlin, Jetpack Compose Material3, Activity Result (`PickVisualMedia`), HttpURLConnection/JSONObject, Android Keystore AES-GCM, JUnit + MockWebServer.

**Spec:** `docs/superpowers/specs/2026-12-21-cuentas-usuario-design.md`

## Global Constraints

- La app habla solo con `https://api.asssie.co` (`BuildConfig.API_BASE_URL`); sin dependencias nuevas.
- `BackendClient` no sigue redirecciones, no loguea tokens/códigos y manda códigos en el body.
- Quality gates: `./gradlew --no-daemon test assembleDebug :app:detekt :app:ktlintCheck` y `python3 scripts/check_file_sizes.py`; archivos target ≤300 líneas, hard ≤600.
- No tocar `android/app/config/ktlint/baseline.xml` ni `detekt/baseline.xml`; son line-keyed, cuidado al insertar líneas antes de funciones con baseline (preferir archivos nuevos o añadir al final).
- Mantener el contrato de `DeviceTokenStore` (`qrd_`) y el historial local de un solo comercio activo.
- Textos en `values/strings.xml`, `values-en/strings.xml` y `values-zh/strings.xml`.
- El avatar no se sube al servidor: sigue en `ProfileStore` local.
- Un correo de validación por cuenta; si la cuenta ya tiene comercio, la UI muestra el vinculado y no permite otro sin desconectar primero.

## Review Focus

- Un teléfono viejo con `qrd_` y sin cuenta sigue capturando y viendo Historial; Mi cuenta aparece en gris con “Registrarme” y no borra el dispositivo ni las observaciones.
- Un teléfono que se registra con `personal@x` y vincula `avisos@y` ve ambos correos separados en Mi cuenta; el header muestra el nombre de la cuenta y no el correo de validación.
- Un `401` de `/v1/account/me` limpia la sesión de cuenta y vuelve a Mi cuenta gris; no deja la UI habilitada a medias.
- Un comercio ya vinculado a otra cuenta (`409` en `merchants/verify`) muestra error y no guarda token de dispositivo ni limpia el historial local.
- Cambiar el nombre en Mi cuenta se refleja en el header al volver, y el avatar nuevo se ve en header, Ajustes y Mi cuenta sin reiniciar la app.

---

### Task 1: Cliente HTTP y modelos de cuenta

**Files:**
- Modify: `android/app/src/main/java/co/asssie/qrlibre/data/network/BackendModels.kt`
- Modify: `android/app/src/main/java/co/asssie/qrlibre/data/network/BackendClient.kt`
- Test: `android/app/src/test/java/co/asssie/qrlibre/data/BackendClientAccountAuthTest.kt`

**Interfaces:**
- Consumes: `request(method, path, token, body)` y `PairedDevice` existentes; `RequestCodeResult` y `PairResult` existentes.
- Produces:
  - `data class AccountSession(val accountId: String, val email: String, val token: String, val displayName: String?)`
  - `data class AccountMerchant(val id: String, val email: String)`
  - `data class AccountProfile(val accountId: String, val email: String, val displayName: String?, val merchant: AccountMerchant?)`
  - `sealed interface AccountVerifyResult { Success(session), InvalidCode, RateLimited(retryAfterSeconds: Long?), UpgradeRequired, Unavailable }`
  - `sealed interface AccountProfileResult { Success(profile), Unauthorized, UpgradeRequired, Unavailable, Conflict }`
  - `fun requestAccountCode(email: String): RequestCodeResult`
  - `fun verifyAccountCode(email: String, code: String): AccountVerifyResult`
  - `fun accountMe(token: String): AccountProfileResult`
  - `fun updateAccountName(token: String, displayName: String): AccountProfileResult`
  - `fun logoutAccount(token: String): Boolean`
  - `fun requestMerchantCode(accountToken: String, email: String): RequestCodeResult`
  - `fun verifyMerchantCode(accountToken: String, email: String, code: String, deviceLabel: String): PairResult`

- [ ] **Step 1: Escribir tests fallando con MockWebServer**

En `BackendClientAccountAuthTest.kt` (mismo patrón que `BackendClientPairingTest`): `requestAccountCode_postsAccountStartAndMaps202ToSent`; `verifyAccountCode_parsesSession201`; `accountMe_parsesMerchantAndMaps401`; `updateAccountName_putsNameAndReadsProfile`; `requestMerchantCode_postsBearerAndMaps409ToConflict`; `verifyMerchantCode_usesAccountBearerAndParsesDevice201`. Afirmar path `/v1/account/start`, `/v1/account/verify`, `/v1/account/me`, `/v1/account/merchants/start`, `/v1/account/merchants/verify`, header `Authorization: Bearer qru_...` y JSON bodies exactos.

- [ ] **Step 2: Correr y verificar que falla**

Run: `cd android && ./gradlew --no-daemon :app:testFullDebugUnitTest --tests co.asssie.qrlibre.data.BackendClientAccountAuthTest`
Expected: FAIL por métodos no definidos.

- [ ] **Step 3: Implementar modelos y métodos**

Normalizar email con `trim().lowercase()`; código de 6 dígitos con la misma validación que `verifyPairingCode`; respuestas: `202` Sent/Disabled/RateLimited/Upgrade; `201` parsea `account_id/email/token/display_name`; `401` → Unauthorized/InvalidCode; `409` → Conflict (en `RequestCodeResult` agregar `object Conflict` si no existe, o mapear a `Unavailable` solo en verify; en `PairResult` agregar `object Conflict` para `409` de `verifyMerchantCode`). `updateAccountName` manda `{"display_name": ...}` a `PUT /v1/account/me`.

- [ ] **Step 4: Correr tests nuevos y los de pairing existentes**

Run: `cd android && ./gradlew --no-daemon :app:testFullDebugUnitTest --tests co.asssie.qrlibre.data.BackendClientAccountAuthTest --tests co.asssie.qrlibre.data.BackendClientPairingTest`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add android/app/src/main/java/co/asssie/qrlibre/data/network/BackendModels.kt android/app/src/main/java/co/asssie/qrlibre/data/network/BackendClient.kt android/app/src/test/java/co/asssie/qrlibre/data/BackendClientAccountAuthTest.kt
git commit -m "feat(account): add account API models and client methods"
```

---

### Task 2: AccountTokenStore y reglas de estado de Mi cuenta

**Files:**
- Create: `android/app/src/main/java/co/asssie/qrlibre/data/preferences/AccountTokenStore.kt`
- Create: `android/app/src/main/java/co/asssie/qrlibre/ui/AccountRules.kt`
- Test: `android/app/src/test/java/co/asssie/qrlibre/ui/AccountRulesTest.kt`

**Interfaces:**
- Consumes: `ProfileStore` local (nombre/avatar) y Keystore Android.
- Produces:
  - `data class StoredAccount(val accountId: String, val email: String, val displayName: String?, val token: String)`
  - `AccountTokenStore(context)` con `hasToken(): Boolean`, `load(): StoredAccount?`, `save(account: StoredAccount): Boolean`, `updateDisplayName(name: String)`, `clear()`; prefs `account_session`, clave Keystore `qr-libre-account-session`.
  - `internal fun accountCanEdit(hasAccount: Boolean): Boolean`
  - `internal fun accountHeaderName(cached: String?): String?` (null si vacío/blank)
  - `internal fun shouldRememberLegacyValidationEmail(hasAccount: Boolean): Boolean` (false si hay cuenta: el correo de validación se guarda aparte).

- [ ] **Step 1: Escribir test de reglas que falle**

`AccountRulesTest.kt`:
```kotlin
@Test fun accountFieldsStayLockedWithoutAccount() {
    assertFalse(accountCanEdit(hasAccount = false))
    assertTrue(accountCanEdit(hasAccount = true))
}
@Test fun validationEmailDoesNotOverwriteAccountEmail() {
    assertFalse(shouldRememberLegacyValidationEmail(hasAccount = true))
    assertTrue(shouldRememberLegacyValidationEmail(hasAccount = false))
}
```
Y que `accountHeaderName("  ")` sea null.

- [ ] **Step 2: Correr y verificar que falla**

Run: `cd android && ./gradlew --no-daemon :app:testFullDebugUnitTest --tests co.asssie.qrlibre.ui.AccountRulesTest`
Expected: FAIL por funciones inexistentes.

- [ ] **Step 3: Implementar reglas y store**

`AccountRules.kt` con las tres funciones puras. `AccountTokenStore` replica `DeviceTokenStore` (AES/GCM, IV 12 bytes, `Base64.NO_WRAP`, borra clave al limpiar) pero con prefs y alias propios; guarda `account_id`, `email`, `display_name` y token cifrado. No toca `ProfileStore` ni `DeviceTokenStore`.

- [ ] **Step 4: Correr test de reglas y compilar**

Run: `cd android && ./gradlew --no-daemon :app:testFullDebugUnitTest --tests co.asssie.qrlibre.ui.AccountRulesTest :app:assembleDebug`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add android/app/src/main/java/co/asssie/qrlibre/data/preferences/AccountTokenStore.kt android/app/src/main/java/co/asssie/qrlibre/ui/AccountRules.kt android/app/src/test/java/co/asssie/qrlibre/ui/AccountRulesTest.kt
git commit -m "feat(account): store encrypted account session and account UI rules"
```

---

### Task 3: Pantalla de registro de cuenta y navegación

**Files:**
- Create: `android/app/src/main/java/co/asssie/qrlibre/ui/AccountRegistrationScreen.kt`
- Create: `android/app/src/main/java/co/asssie/qrlibre/ui/AccountRegistrationState.kt`
- Modify: `android/app/src/main/java/co/asssie/qrlibre/ui/Dest.kt`
- Modify: `android/app/src/main/java/co/asssie/qrlibre/ui/QrLibreAppShell.kt`
- Modify: `android/app/src/main/res/values{,-en,-zh}/strings.xml`

**Interfaces:**
- Consumes: `BackendClient.requestAccountCode/verifyAccountCode`, `AccountTokenStore`, `ProfileStore.setDisplayName`.
- Produces: `Dest.ACCOUNT_REGISTER`; `AccountRegistrationScreen(onBack: () -> Unit, onRegistered: () -> Unit)`; `AccountRegistrationState` con `email`, `otp`, `codeSent`, `busy`, `error`, `feedback`, `sendCode(codeRequests, onCodeRequest)`, `verifyCode(onRegistered)`.

- [ ] **Step 1: Agregar strings y test de estado/reglas**

Strings es/en/zh: `account_register_title` (“Registrarme”/“Sign up”/“注册”), `account_register_headline` (“Crea tu cuenta”), `account_register_intro` (“Escribe tu correo personal. Te enviamos un código de 6 dígitos; este correo es tu cuenta y puede ser distinto del correo del comercio.”), `account_register_email_label` (“Correo personal”), `account_register_code_title` (“Revisa tu correo”), `account_register_code_sent` (“Si el correo es válido, enviamos un código a %1$s.”), `account_register_code_label` (“Código de 6 dígitos”), `account_register_send` (“Enviar código”), `account_register_verify` (“Crear cuenta”), `account_register_email_invalid`, `account_register_invalid_code`, `account_register_unavailable`, `account_register_limit`, `account_register_disabled`. Test puro `AccountRulesTest.registrationCodeInputKeepsSixDigits` si se agrega helper de sanitización; si no hay lógica pura nueva, el test cubre el mapeo de resultados en `AccountRegistrationState` con un fake de `BackendClient` (hacer `BackendClient` abierto o extraer interfaz `AccountApi`).

- [ ] **Step 2: Implementar `AccountRegistrationState` y la pantalla**

Sigue el patrón visual de `ValidationScreen`/`ValidationPairingActions`: paso 1 correo + “Enviar código” (limitar a 4 envíos por sesión como `OTP_SEND_LIMIT`), paso 2 código + “Crear cuenta”. En éxito: `AccountTokenStore.save(StoredAccount(...))`; si `displayName` viene vacío, `ProfileStore.setDisplayName(email.substringBefore('@'))` solo como nombre inicial; llamar `onRegistered()` para volver a `Dest.ACCOUNT`. Mostrar error y estados `RateLimited`/`Disabled`/`UpgradeRequired` sin filtrar existencia de correo.

- [ ] **Step 3: Navegación y back**

En `Dest.kt`: agregar `ACCOUNT_REGISTER`; `backDestination(ACCOUNT_REGISTER) -> ACCOUNT`; `gearDestination` lo trata como `SETTINGS` (entra en la lista existente o en `else` para no romper baseline). En `QrLibreAppShell`: rama `Dest.ACCOUNT_REGISTER -> AccountRegistrationScreen(onBack = { state.dest = Dest.ACCOUNT }, onRegistered = { state.dest = Dest.ACCOUNT })`. `AccountScreen` recibe `onOpenRegister` y el shell lo lleva a `Dest.ACCOUNT_REGISTER`.

- [ ] **Step 4: Correr tests, lint y assemble**

Run: `cd android && ./gradlew --no-daemon test assembleDebug :app:detekt :app:ktlintCheck && python3 scripts/check_file_sizes.py`
Expected: BUILD SUCCESSFUL.

- [ ] **Step 5: Commit**

```bash
git add android/app/src/main/java/co/asssie/qrlibre/ui/AccountRegistrationScreen.kt android/app/src/main/java/co/asssie/qrlibre/ui/AccountRegistrationState.kt android/app/src/main/java/co/asssie/qrlibre/ui/Dest.kt android/app/src/main/java/co/asssie/qrlibre/ui/QrLibreAppShell.kt android/app/src/main/res/values* android/app/src/test
git commit -m "feat(account): add passwordless account registration screen"
```

---

### Task 4: Mi cuenta bloqueada en gris / habilitada con cuenta y correo de validación separado

**Files:**
- Modify: `android/app/src/main/java/co/asssie/qrlibre/ui/AccountScreen.kt`
- Modify: `android/app/src/main/java/co/asssie/qrlibre/ui/SettingsAccountRows.kt`
- Modify: `android/app/src/main/java/co/asssie/qrlibre/ui/HistoryHeader.kt`
- Modify: `android/app/src/main/res/values{,-en,-zh}/strings.xml`

**Interfaces:**
- Consumes: `AccountTokenStore`, `AccountProfileResult`, `AccountRules`, `ProfileStore`.
- Produces:
  - `AccountScreen(onBack, onOpenValidation, onOpenRegister)`.
  - Sin sesión: `accountCanEdit(false)` deshabilita avatar/nombre/correo y muestra aviso `account_locked_notice` + botón `account_register_title` que llama `onOpenRegister`.
  - Con sesión: `accountMe(token)` en `LaunchedEffect`; nombre editable, avatar editable, correo de cuenta visible; si `profile.merchant != null` muestra “Correo de validación” + `merchant.email`; si null muestra “Vincular correo del comercio” → `onOpenValidation`. Si `Unauthorized`: `AccountTokenStore.clear()` y estado bloqueado. Guardar llama `updateAccountName` y actualiza `AccountTokenStore` + `ProfileStore`.

- [ ] **Step 1: Agregar strings y tests de reglas**

Strings: `account_locked_notice` (“Primero regístrate con tu correo para editar tu cuenta.”), `account_email_account` (“Correo de la cuenta”), `account_email_validation` (“Correo de validación”), `account_email_validation_none` (“Sin vincular”), `account_link_merchant` (“Vincular correo del comercio”), `account_session_ended` (“Tu sesión venció. Regístrate de nuevo.”), `account_name_saved` (“Guardado”). Extender `AccountRulesTest` para el estado derivado: sin cuenta → locked; con cuenta y merchant → muestra email de validación; con `Unauthorized` → locked.

- [ ] **Step 2: Implementar el estado bloqueado y el habilitado**

Sin cuenta: mantener `ProfileAvatar` visible pero sin click/lápiz (o gris con alpha), `OutlinedTextField` con `enabled = false` para nombre y correo, sin botones Guardar/Vincular; mostrar aviso y botón “Registrarme”. Con cuenta: `LaunchedEffect(session.token)` llama `accountMe`; manejar `Conflict`/`Unavailable` con mensaje; `Guardar` llama `updateAccountName`; si OK actualiza `AccountTokenStore.updateDisplayName`, `ProfileStore.setDisplayName`, `ProfileStore.setEmail(session.email)` y muestra confirmación. El header de Inicio y `SettingsAccountSection` usan `ProfileStore.name() ?: profile_default_name` (no el correo de validación).

- [ ] **Step 3: Renombrar “Validación reforzada”**

En los tres `strings.xml`: `validation_title` = “Registro del comercio” / “Business registration” / “商户注册”; `validation_detail` = “Vincular correo del comercio” / “Link the business email” / “绑定商户邮箱”; `validation_detail_connected` = “Conectado” se mantiene. Actualizar cualquier test/string que espere el nombre viejo.

- [ ] **Step 4: Correr gates**

Run: `cd android && ./gradlew --no-daemon test assembleDebug :app:detekt :app:ktlintCheck && python3 scripts/check_file_sizes.py`
Expected: BUILD SUCCESSFUL.

- [ ] **Step 5: Commit**

```bash
git add android/app/src/main/java/co/asssie/qrlibre/ui/AccountScreen.kt android/app/src/main/java/co/asssie/qrlibre/ui/SettingsAccountRows.kt android/app/src/main/java/co/asssie/qrlibre/ui/HistoryHeader.kt android/app/src/main/res/values* android/app/src/test
git commit -m "feat(account): gate Mi cuenta behind registration and show separate validation email"
```

---

### Task 5: Registro del comercio con la cuenta y compatibilidad con teléfonos viejos

**Files:**
- Modify: `android/app/src/main/java/co/asssie/qrlibre/ui/ValidationScreenState.kt`
- Modify: `android/app/src/main/java/co/asssie/qrlibre/ui/ValidationPairingActions.kt`
- Modify: `android/app/src/main/java/co/asssie/qrlibre/ui/ValidationScreen.kt`
- Test: `android/app/src/test/java/co/asssie/qrlibre/ui/ValidationStepsTest.kt` o nuevo `ValidationAccountModeTest.kt`

**Interfaces:**
- Consumes: `AccountTokenStore.hasToken()/load()`, `requestMerchantCode/verifyMerchantCode` de Task 1, `shouldRememberLegacyValidationEmail`.
- Produces: helper puro `internal enum class ValidationMode { ACCOUNT, LEGACY }` y `validationMode(hasAccount: Boolean): ValidationMode`; `sendCode` y `verifyCode` eligen endpoints según el modo; `409` de verify muestra error de comercio ya vinculado y no toca `DeviceTokenStore`; `verifyCode` solo llama `ProfileStore.rememberEmail` en modo LEGACY.

- [ ] **Step 1: Escribir test del modo y mapeo de conflictos**

`ValidationAccountModeTest`: `hasAccount=false -> LEGACY`, `true -> ACCOUNT`; `rememberEmail` false en ACCOUNT; `PairResult.Conflict` se mapea a mensaje `validation_merchant_conflict` sin guardar token.

- [ ] **Step 2: Implementar selección de endpoints**

En `ValidationScreenState`, guardar `accountSession = AccountTokenStore(context).load()` (refrescar al entrar). En `sendCode`: si hay sesión usar `client.requestMerchantCode(session.token, normalized)`; si no `client.requestPairingCode(normalized)`. En `verifyCode`: si hay sesión usar `client.verifyMerchantCode(session.token, normalizedEmail, otp, Build.MODEL)` y ante `Success` guardar `DeviceTokenStore`, pero no pisar el correo/nombre de cuenta (`ProfileStore.rememberEmail` solo en LEGACY); si `Conflict` mostrar error nuevo `validation_merchant_conflict`; si no hay sesión mantener el flujo actual. Mantener el prefill de correo de validación solo si hay `DeviceTokenStore` sin cuenta, nunca con `accountEmail` si hay cuenta.

- [ ] **Step 3: Correr tests y regresión de validación**

Run: `cd android && ./gradlew --no-daemon test assembleDebug :app:detekt :app:ktlintCheck && python3 scripts/check_file_sizes.py`
Expected: BUILD SUCCESSFUL.

- [ ] **Step 4: Commit**

```bash
git add android/app/src/main/java/co/asssie/qrlibre/ui/Validation*.kt android/app/src/main/res/values* android/app/src/test
git commit -m "feat(account): link merchant email with account session and keep legacy pairing"
```

---

### Task 6: Privacidad, documentación y verificación manual

**Files:**
- Modify: `android/app/src/main/res/raw/legal_privacidad.txt` (o el archivo legal vigente), `android/app/src/main/java/co/asssie/qrlibre/ui/PrivacyScreen.kt` si aplica
- Modify: `docs/legal/politica-de-tratamiento.md` (si existe en la app) y `README.md`/`AGENTS.md` si describen validación
- Test: suite completa + POCO

**Interfaces:**
- Consumes: todo lo anterior.
- Produces: textos legales y docs que declaran cuenta personal, correo de validación separado y avatar local.

- [ ] **Step 1: Actualizar textos legales y de privacidad**

Agregar que la cuenta guarda correo personal, nombre y token de sesión cifrado; que el correo de validación es un dato separado y se verifica con código; que el avatar se guarda solo en el teléfono. No cambiar `LEGAL_VERSION` salvo indicación legal.

- [ ] **Step 2: Correr todos los gates de la app**

Run: `cd android && ./gradlew --no-daemon test assembleDebug :app:detekt :app:ktlintCheck && python3 scripts/check_file_sizes.py`
Expected: BUILD SUCCESSFUL y “Tamano de archivos OK”.

- [ ] **Step 3: Prueba manual en POCO (cuando el backend de cuentas esté desplegado o en staging con `-Pqrlibre.apiBaseUrl`)**

Verificar: sin cuenta Mi cuenta gris con “Registrarme”; registrar cuenta `personal@x`; editar nombre y avatar y verlo en header/Ajustes; vincular comercio `avisos@y` con código; ver Historial del comercio; desvincular y volver a vincular; teléfono viejo sin cuenta sigue capturando; renombrar “Registro del comercio” en Ajustes.

- [ ] **Step 4: Commit**

```bash
git add android/app/src/main/res/raw android/app/src/main/java/co/asssie/qrlibre/ui/PrivacyScreen.kt docs README.md AGENTS.md
git commit -m "docs(account): explain account registration and separate validation email"
```

---

## Self-review notes

- Cobertura: cliente (Task 1), sesión cifrada y reglas (Task 2), registro (Task 3), Mi cuenta bloqueada/desbloqueada + copy (Task 4), registro del comercio y compatibilidad legacy (Task 5), privacidad/manual (Task 6).
- El avatar local y el único comercio activo se respetan en todas las tareas; no se agregan dependencias ni se tocan baselines.
- Los contratos JSON usados aquí son los definidos en el plan backend (`AccountSession`, `AccountProfile`, `PairedDevice`, `409` de conflicto).
