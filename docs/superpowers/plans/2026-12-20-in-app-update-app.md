# Android: actualización dentro de la app — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Reemplazar el modal de versión nueva por el modal compartido con novedades cortas y `Actualizar ahora`, que descarga el APK desde `api.asssie.co`, lo verifica y lo instala con `PackageInstaller`.

**Architecture:** El contrato de versión suma `notes`/`apk` en `data/network`. Un paquete `data/update/` concentra descarga (HttpURLConnection sin redirecciones), verificación pura/Android (firma, paquete, versionCode), instalador (PackageInstaller) y estado puro del flujo. `ui/UpdateDialog.kt` es el único modal, usado por `QrLibreAppDialogs` y `SettingsScreen`; los strings viven en es/en/zh.

**Tech Stack:** Kotlin, Jetpack Compose Material3, HttpURLConnection, PackageManager/PackageInstaller, JUnit4 + MockWebServer (ya en dev-dependencies).

**Spec:** `docs/superpowers/specs/2026-12-18-actualizacion-en-app-design.md` (commit `f01a20d`, rebasado en `7b4903b`).

## Global Constraints

- La app habla únicamente con `https://api.asssie.co` (debug puede usar `-Pqrlibre.apiBaseUrl` para pruebas); `HttpURLConnection` con `instanceFollowRedirects = false` y HTTPS en release.
- `apk.path` solo se acepta si es exactamente `/v1/app/apk?edition=<full|lite>&version=<latest>`; `sha256` exactamente 64 hex minúsculas; `size` en `1..=41_943_040` (40 MiB). Cualquier otro valor deja `apk = null`.
- El APK solo se instala si: `packageName` es el de esta edición, `versionCode` del archivo es estrictamente mayor al instalado, el conjunto de certificados SHA-256 coincide con el instalado, y el SHA-256/tamaño del archivo coinciden con lo anunciado. Nada de esto se salta ni se hace fuera de `PackageInstaller` con confirmación del sistema.
- No hay descarga ni pedido de red antes de aceptar la versión legal (`shouldCheckForUpdates`), ni en segundo plano; solo tras tocar `Actualizar ahora`.
- Forzada (`minimum_version` más nueva): sin `Ahora no` y sin dismiss. Opcional: `Ahora no` guarda el descarte con `UpdatePromptStore` (24 h) en el modal de arranque; en Ajustes limpia el diálogo.
- `LEGAL_VERSION` queda en `4`; solo se corrigen textos legales. `REQUEST_INSTALL_PACKAGES` se suma al manifiesto, `.github/release-permissions.txt` y `README.md`.
- Límites #290: archivo nuevo ≤ 300 líneas objetivo / 600 duro; función ≤ 30 (Detekt 60), Composable ≤ 80, parámetros ≤ 6; no agregar entradas a baselines. Strings nuevos en `values`, `values-en`, `values-zh` con los mismos placeholders (`ResourceStringsTest`). Sin dependencias nuevas.
- Sin push a `main`; no usar `gh pr merge`.

## Review Focus

- `LATEST_APP_VERSION` cambió entre la consulta y la descarga (`409`): la app debe reconsultar `/v1/app/version`, actualizar el modal y no reintentar con el hash/versión viejos.
- Backend viejo o GitHub caído: la respuesta sin `notes`/`apk` debe seguir mostrando el modal y ofrecer el botón de navegador; la app no debe crashear ni quedar sin salida.
- APK manipulado, de la otra edición, downgrade o con otra firma: el archivo se rechaza antes de abrir el instalador y no se deja el temp en caché.
- Descarga interrumpida/HTTP no-200/redirección/tamaño excedido: se borra el parcial, se muestra error con `Reintentar` y enlace al navegador.
- Permiso de instalar apps desconocidas revocado o cancelado: el flujo vuelve a `NeedsPermission` sin descargar de nuevo hasta que el usuario lo active y vuelva a la app.
- Actualización forzada: `Ahora no` no existe y ni back ni tocar afuera cierran el modal.
- `RequestInstallPackages` y textos legales actualizados sin subir `LEGAL_VERSION`; ninguna captura/vista pierde el soporte de versiones anteriores del backend.

---

### Task 1: Contrato de versión y parseo

**Files:**
- Create: `android/app/src/main/java/co/asssie/qrlibre/data/network/UpdateModels.kt`
- Modify: `android/app/src/main/java/co/asssie/qrlibre/data/network/BackendModels.kt` (`AppVersionInfo` suma `notes`/`apk`)
- Modify: `android/app/src/main/java/co/asssie/qrlibre/data/network/BackendClient.kt` (`appVersion(edition)` y query `?edition=`)
- Create: `android/app/src/main/java/co/asssie/qrlibre/data/network/UpdateVersionParsing.kt`
- Test: `android/app/src/test/java/co/asssie/qrlibre/data/BackendClientAccountTest.kt` y `BackendClientUpdateTest.kt` (nuevo, MockWebServer)

**Interfaces:**
- Produces `internal enum class UpdateEdition(val wire: String) { FULL("full"), LITE("lite") }` y `internal data class UpdateApk(val path: String, val sha256: String, val size: Long)`.
- Produces `internal fun currentUpdateEdition(lite: Boolean = BuildConfig.LITE): UpdateEdition`.
- Produces `internal const val MAX_UPDATE_APK_BYTES: Long = 40L * 1024 * 1024` y `internal fun expectedApkPath(edition: UpdateEdition, version: String): String`.
- `AppVersionInfo(..., val notes: List<String> = emptyList(), val apk: UpdateApk? = null)`.
- `BackendClient.appVersion(edition: UpdateEdition = currentUpdateEdition()): AppVersionInfo?` pide `/v1/app/version?edition=${edition.wire}`.
- `internal fun parseUpdateNotes(item: JSONObject): List<String>` y `internal fun parseUpdateApk(item: JSONObject, edition: UpdateEdition, latest: String): UpdateApk?`.

- [ ] **Step 1: Escribir tests fallidos** en `BackendClientUpdateTest.kt`:

```kotlin
@Test fun appVersionReadsNotesAndValidApkForTheRunningEdition() {
    server.enqueue(MockResponse().setResponseCode(200).setBody(
        """{"minimum_version":"0.8.0","latest_version":"0.8.16","update_url":"","message":"",
            "notes":["Cuentas y Radar 4×1000","Sincronización del parlante"],
            "apk":{"path":"/v1/app/apk?edition=full&version=0.8.16","sha256":"${"a".repeat(64)}","size":3759987}}"""
    ))
    val info = client.appVersion(UpdateEdition.FULL)!!
    assertEquals(listOf("Cuentas y Radar 4×1000", "Sincronización del parlante"), info.notes)
    assertEquals(UpdateApk("/v1/app/apk?edition=full&version=0.8.16", "a".repeat(64), 3759987), info.apk)
    assertEquals("/v1/app/version?edition=full", server.takeRequest().path)
}

@Test fun invalidApkFieldsAreIgnoredAndLegacyPayloadStillWorks() {
    for (apk in listOf(
        """{"path":"https://evil.example/apk","sha256":"${"a".repeat(64)}","size":10}""",
        """{"path":"/v1/app/apk?edition=full&version=0.8.16","sha256":"abc","size":10}""",
        """{"path":"/v1/app/apk?edition=lite&version=0.8.16","sha256":"${"a".repeat(64)}","size":10}""",
        """{"path":"/v1/app/apk?edition=full&version=0.8.16","sha256":"${"a".repeat(64)}","size":0}"""
    )) {
        server.enqueue(MockResponse().setResponseCode(200).setBody(
            """{"minimum_version":"0.8.0","latest_version":"0.8.16","update_url":"","message":"","apk":$apk}"""
        ))
        assertNull(client.appVersion(UpdateEdition.FULL)!!.apk)
    }
    server.enqueue(MockResponse().setResponseCode(200).setBody(
        """{"minimum_version":"0.8.0","latest_version":"0.8.16","update_url":"","message":"","notes":[""],"apk":null}"""
    ))
    val legacy = client.appVersion(UpdateEdition.FULL)!!
    assertTrue(legacy.notes.isEmpty()); assertNull(legacy.apk)
}
```

Actualizar en `BackendClientAccountTest` las llamadas `client.appVersion()` a `client.appVersion(UpdateEdition.FULL)` y la ruta esperada a `/v1/app/version?edition=full`.

- [ ] **Step 2: Correr** desde `android/`:
`./gradlew --no-daemon :app:testFullDebugUnitTest --tests "co.asssie.qrlibre.data.BackendClientUpdateTest"`; esperado FAIL por compilación (tipos faltantes).

- [ ] **Step 3: Implementar** `UpdateModels.kt`, extender `BackendModels.kt` y `BackendClient.kt` (path con `edition.wire`), y `UpdateVersionParsing.kt` con validación exacta de `expectedApkPath`, regex `^[0-9a-f]{64}$`, `size in 1..MAX_UPDATE_APK_BYTES`; `notes`: JSONArray → trim, `isNotBlank`, `take(3)`. `appVersion` usa estos parsers; si un campo inválido deja `null` sin perder el resto.

- [ ] **Step 4: Correr** `./gradlew --no-daemon :app:testFullDebugUnitTest --tests "co.asssie.qrlibre.data.BackendClientUpdateTest" --tests "co.asssie.qrlibre.data.BackendClientAccountTest"` y también `testLiteDebugUnitTest` (mismos filtros); esperado PASS.

- [ ] **Step 5: Commit**

```bash
git add android/app/src/main/java/co/asssie/qrlibre/data/network android/app/src/test/java/co/asssie/qrlibre/data
git commit -m "feat(update): parse update notes and apk metadata from version endpoint"
```

---

### Task 2: Descarga verificada y verificación de APK

**Files:**
- Create: `android/app/src/main/java/co/asssie/qrlibre/data/update/UpdateDownloader.kt`
- Create: `android/app/src/main/java/co/asssie/qrlibre/data/update/ApkVerification.kt`
- Create: `android/app/src/main/java/co/asssie/qrlibre/data/update/AndroidApkInspector.kt`
- Test: `android/app/src/test/java/co/asssie/qrlibre/data/update/UpdateDownloaderTest.kt`, `ApkVerificationTest.kt`

**Interfaces:**
- Produces `internal sealed interface UpdateDownloadResult { data class Success(val file: File) : UpdateDownloadResult; data class Failure(val reason: UpdateFailure) : UpdateDownloadResult }` y `internal enum class UpdateFailure { Network, Http, VersionChanged, Size, Hash, Storage }`.
- `internal class UpdateDownloader(private val baseUrl: String = BACKEND_BASE_URL) { fun download(apk: UpdateApk, target: File, onProgress: (Int) -> Unit = {}): UpdateDownloadResult }`.
- `internal data class AppFingerprint(val packageName: String, val versionCode: Long, val signerSha256: Set<String>)`.
- `internal enum class ApkVerification { Ok, WrongPackage, NotNewer, WrongSigner, Unreadable }` y `internal fun verifyUpdateArchive(archive: AppFingerprint?, installed: AppFingerprint): ApkVerification` en `data/update/ApkVerification.kt` (sin `android.*`, testeable en JVM).
- `internal class AndroidApkInspector(context: Context) { fun installed(): AppFingerprint; fun inspect(apk: File): AppFingerprint? }`.

- [ ] **Step 1: Tests fallidos**

```kotlin
@Test fun downloadVerifiesSizeAndShaAndReportsProgress() {
    val bytes = byteArrayOf(1, 2, 3, 4)
    val sha = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    server.enqueue(MockResponse().setResponseCode(200).setBody(Buffer().write(bytes)))
    val target = File(tempDir, "update.apk")
    val progress = mutableListOf<Int>()
    val result = downloader.download(UpdateApk("/v1/app/apk?edition=full&version=0.8.16", sha, bytes.size.toLong()), target) { progress += it }
    assertTrue(result is UpdateDownloadResult.Success)
    assertArrayEquals(bytes, target.readBytes())
    assertTrue(progress.isNotEmpty())
    assertEquals("/v1/app/apk?edition=full&version=0.8.16", server.takeRequest().path)
}
@Test fun downloadDeletesTheTargetOnHashMismatchAndDoesNotFollowRedirects() { /* 64 ceros o 302 -> Failure(Hash/Http) y target no existe */ }
@Test fun verificationRejectsWrongPackageDowngradeAndSignature() {
    val installed = AppFingerprint("co.asssie.qrlibre", 26, setOf("aa"))
    assertEquals(ApkVerification.Ok, verifyUpdateArchive(AppFingerprint("co.asssie.qrlibre", 27, setOf("aa")), installed))
    assertEquals(ApkVerification.WrongPackage, verifyUpdateArchive(AppFingerprint("co.asssie.qrlibre.lite", 27, setOf("aa")), installed))
    assertEquals(ApkVerification.NotNewer, verifyUpdateArchive(AppFingerprint("co.asssie.qrlibre", 26, setOf("aa")), installed))
    assertEquals(ApkVerification.WrongSigner, verifyUpdateArchive(AppFingerprint("co.asssie.qrlibre", 27, setOf("bb")), installed))
    assertEquals(ApkVerification.Unreadable, verifyUpdateArchive(null, installed))
}
```

- [ ] **Step 2: Correr** `./gradlew --no-daemon :app:testFullDebugUnitTest --tests "co.asssie.qrlibre.data.update.*"`; esperado FAIL por compilación.

- [ ] **Step 3: Implementar**:
  - `UpdateDownloader`: rechaza path que no empiece con `/v1/app/apk?edition=`; abre `URL(baseUrl.trimEnd('/') + apk.path)` como `HttpURLConnection`, `instanceFollowRedirects = false`, `connectTimeout = 15_000`, `readTimeout = 30_000`, `Accept: application/vnd.android.package-archive`, `X-App-Version: BuildConfig.VERSION_NAME`; `code == 409` → `Failure(VersionChanged)`, otro no-200 → `Failure(Http)`; escribe a `target` creando directorios, leyendo en bloques, hasheando SHA-256, cancelando si supera `apk.size` (también `Content-Length` si viene), llamando `onProgress` con porcentaje 0..100; al cerrar exige bytes == `apk.size` y digest == `apk.sha256` (comparar minúsculas); en cualquier error borra `target` (y devuelve `Failure(Size/Hash/Storage/Network)`).
  - `ApkVerification` pura con comparación de `packageName`, `versionCode > installed.versionCode`, `signerSha256` igual y no vacío; `AndroidApkInspector` usa `PackageManager.getPackageArchiveInfo`/`getPackageInfo` con `GET_SIGNING_CERTIFICATES` en API ≥ 28 y `GET_SIGNATURES` en API 26–27, calculando SHA-256 de cada certificado; `installed()` usa `context.packageName` y `versionCode` (API 28+ `longVersionCode`); `inspect()` devuelve `null` si no se puede leer.

- [ ] **Step 4: Correr** `./gradlew --no-daemon :app:testFullDebugUnitTest --tests "co.asssie.qrlibre.data.update.*"` y `:app:testLiteDebugUnitTest` igual; esperado PASS.

- [ ] **Step 5: Commit**

```bash
git add android/app/src/main/java/co/asssie/qrlibre/data/update android/app/src/test/java/co/asssie/qrlibre/data/update
git commit -m "feat(update): download and verify update apk before installing"
```

---

### Task 3: Instalador PackageInstaller y estado del flujo

**Files:**
- Create: `android/app/src/main/java/co/asssie/qrlibre/data/update/UpdateInstaller.kt`
- Create: `android/app/src/main/java/co/asssie/qrlibre/ui/UpdateFlow.kt` (estado puro)
- Test: `android/app/src/test/java/co/asssie/qrlibre/ui/UpdateFlowTest.kt`

**Interfaces:**
- Produces `internal sealed interface InstallOutcome { object Success : InstallOutcome; data class Failed(val reason: String?) : InstallOutcome }`.
- `internal class UpdateInstaller(context: Context)` con `fun canRequestInstall(): Boolean`, `fun openPermissionSettings()`, `fun install(apk: File, onOutcome: (InstallOutcome) -> Unit)`, `fun dispose()`.
- En `UpdateFlow.kt`: `internal sealed interface UpdateUiState { data object Ready; data class Downloading(val percent: Int); data object Verifying; data object AwaitingUser; data object NeedsPermission; data class Failed(val failure: UpdateFailure) }`, `internal fun canDismissUpdate(state: UpdateUiState, forced: Boolean): Boolean`, `internal fun isBusy(state: UpdateUiState): Boolean`.

- [ ] **Step 1: Test fallido** de estado puro:

```kotlin
@Test fun onlyIdleFailedOrPermissionStatesCanBeDismissedWhenOptional() {
    assertTrue(canDismissUpdate(UpdateUiState.Ready, forced = false))
    assertTrue(canDismissUpdate(UpdateUiState.Failed(UpdateFailure.Network), forced = false))
    assertTrue(canDismissUpdate(UpdateUiState.NeedsPermission, forced = false))
    assertFalse(canDismissUpdate(UpdateUiState.Downloading(10), forced = false))
    assertFalse(canDismissUpdate(UpdateUiState.Verifying, forced = false))
    assertFalse(canDismissUpdate(UpdateUiState.AwaitingUser, forced = false))
    assertFalse(canDismissUpdate(UpdateUiState.Ready, forced = true))
    assertTrue(isBusy(UpdateUiState.Downloading(0)))
    assertTrue(isBusy(UpdateUiState.AwaitingUser))
    assertFalse(isBusy(UpdateUiState.Failed(UpdateFailure.Hash)))
}
```

- [ ] **Step 2: Correr** `./gradlew --no-daemon :app:testFullDebugUnitTest --tests "co.asssie.qrlibre.ui.UpdateFlowTest"`; esperado FAIL.

- [ ] **Step 3: Implementar** `UpdateInstaller`:
  - `canRequestInstall()` usa `context.packageManager.canRequestPackageInstalls()`.
  - `openPermissionSettings()` lanza `Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))` con `FLAG_ACTIVITY_NEW_TASK` (try/catch `ActivityNotFoundException`).
  - `install()` registra un `BroadcastReceiver` con acción única `co.asssie.qrlibre.action.UPDATE_INSTALL_RESULT` y `setPackage(context.packageName)` (registerReceiver con `RECEIVER_NOT_EXPORTED` en API ≥ 33), crea sesión `PackageInstaller.SessionParams(MODE_FULL_INSTALL)` con `setSize(apk.length())`, copia el archivo con `session.openWrite("base.apk", 0, apk.length())`, `commit(pendingIntent.intentSender)` con `PendingIntent.getBroadcast(...)` (`FLAG_UPDATE_CURRENT` + `FLAG_MUTABLE` en API ≥ 31); en el receiver: `STATUS_PENDING_USER_ACTION` lanza el `EXTRA_INTENT` (agregando `FLAG_ACTIVITY_NEW_TASK` si hace falta) y avisa sigue esperando sin outcome terminal; `STATUS_SUCCESS` → `Success`; cualquier otro → `Failed(statusMessage)`; limpia receiver y llama `session.abandon()` si falla antes de commit. No loguea rutas ni contenido.
  - `dispose()` desregistra receiver si quedó registrado.

- [ ] **Step 4: Correr** `./gradlew --no-daemon :app:testFullDebugUnitTest --tests "co.asssie.qrlibre.ui.UpdateFlowTest"`; esperado PASS; `:app:compileFullDebugKotlin` sin errores.

- [ ] **Step 5: Commit**

```bash
git add android/app/src/main/java/co/asssie/qrlibre/data/update/UpdateInstaller.kt android/app/src/main/java/co/asssie/qrlibre/ui/UpdateFlow.kt android/app/src/test/java/co/asssie/qrlibre/ui/UpdateFlowTest.kt
git commit -m "feat(update): install verified apk through PackageInstaller"
```

---

### Task 4: Modal compartido, textos y conexión con arranque/Ajustes

**Files:**
- Create: `android/app/src/main/java/co/asssie/qrlibre/ui/UpdateDialog.kt` (contenido + orquestación del flujo)
- Modify: `android/app/src/main/java/co/asssie/qrlibre/ui/QrLibreAppDialogs.kt` (usar `UpdateDialog`, quitar `AlertDialog` de update)
- Modify: `android/app/src/main/java/co/asssie/qrlibre/ui/SettingsDialogs.kt` (eliminar `SettingsUpdateDialog` o delegarlo a `UpdateDialog`)
- Modify: `android/app/src/main/java/co/asssie/qrlibre/ui/SettingsScreen.kt` (pasar `onRefreshUpdate`/`onDismiss` al modal compartido)
- Modify: `android/app/src/main/res/values/strings.xml`, `values-en/strings.xml`, `values-zh/strings.xml`
- Test: `android/app/src/test/java/co/asssie/qrlibre/res/ResourceStringsTest.kt` cubre paridad; `UpdateFlowTest` sigue verde

**Interfaces:**
- `@Composable internal fun UpdateDialog(info: AppVersionInfo, forced: Boolean, onDismiss: () -> Unit, onVersionChanged: (AppVersionInfo) -> Unit)` (en `ui/UpdateDialog.kt`).
- Strings: `update_dialog_title` (“Actualización disponible”), `update_notes_title` (“Novedades de esta versión”), `update_now` (“Actualizar ahora”), `update_later` → valor “Ahora no”, `update_current_version` (“Versión actual: %1$s”), `update_downloading` (“Descargando…”), `update_downloading_percent` (“Descargando… %1$d%%”), `update_verifying` (“Verificando la actualización…”), `update_installing` (“Esperando la confirmación de Android…”), `update_retry` (“Reintentar”), `update_open_settings` (“Abrir ajustes”), `update_permission_needed`, `update_error_network`, `update_error_file`, `update_error_verify`, `update_error_install`, `update_download_browser` (“Descargar desde el navegador”); `update_body` se conserva con el texto nuevo “Hay una nueva versión de QR Libre (%1$s). Actualiza directamente desde la aplicación sin perder tus configuraciones.”; `update_download` queda “Descargar” para el fallback. Traducir todas a `values-en` y `values-zh` con los mismos placeholders.
- `UpdateDialog` usa `Dialog` + `Surface`/`Column`: marca `QR Libre` + `by ASSSIE` (reusar `brand_by_asssie`/`by_asssie_mono` o texto), título `update_dialog_title`, cuerpo `info.message` si no está vacío o `update_body(info.latest)`, viñetas `info.notes` solo si hay, estado/en progreso, botón principal, `Ahora no` si `!forced` y `canDismissUpdate`, pie `update_current_version(BuildConfig.VERSION_NAME)`. Partir en composables chicos (`UpdateNotes`, `UpdateActions`, etc.) para respetar Composable ≤ 80 y archivo ≤ 300 líneas.
- Flujo de `UpdateDialog`: si `info.apk == null`: botón `update_download` → `openUpdate(context, updateUrl(info, BuildConfig.LITE))` y `onDismiss` si `!forced`. Si hay `apk`: botón `update_now` → si `!installer.canRequestInstall()`: estado `NeedsPermission` + abrir ajustes; si se concede, empezar; si no, al volver `ON_RESUME` reintentar. Descargar con `UpdateDownloader` en `Dispatchers.IO` a `File(context.cacheDir, "updates/qr-libre-${info.latest}.apk")`; progreso actualiza `Downloading(percent)`; éxito → `Verifying` → `AndroidApkInspector` + `verifyUpdateArchive` contra `installed()`; fallo → borrar archivo y `Failed(Verify)`; OK → `UpdateInstaller.install(file)` con estado `AwaitingUser`, y `Failed(Install)` si falla. `Failure(VersionChanged)` (HTTP 409) → reconsultar `BackendClient(signer = DeviceAttestation(context)).appVersion(currentUpdateEdition())` en IO; si llega info, llamar `onVersionChanged(info)` y volver a `Ready`; si no, `Failed(Network)`. En `Failed`: botón `update_retry` y acción `update_download_browser` → `openUpdate(...)`; `onDismissRequest` respeta `canDismissUpdate`.
- `SettingsScreen.kt`: reemplazar `SettingsUpdateDialog(info, onDismiss)` por `UpdateDialog(info, forced, onDismiss = { availableUpdate = null }, onVersionChanged = { availableUpdate = it })`; en `QrLibreAppDialogs.kt` usar `UpdateDialog(pendingUpdate, forced, onDismiss = { state.dismissUpdate(pendingUpdate) }, onVersionChanged = { state.updateInfo = it })`.

- [ ] **Step 1: Escribir los strings nuevos** en las tres locales (y actualizar `update_body`/`update_later`); correr `./gradlew --no-daemon :app:testFullDebugUnitTest --tests "co.asssie.qrlibre.res.ResourceStringsTest"`; esperado RED si falta alguna clave/placeholder.
- [ ] **Step 2: Implementar `UpdateFlow.kt`/`UpdateDialog.kt`** con el contenido y la orquestación de arriba; conectar callers; correr `:app:testFullDebugUnitTest --tests "co.asssie.qrlibre.ui.UpdateFlowTest" --tests "co.asssie.qrlibre.res.ResourceStringsTest"` y `:app:testLiteDebugUnitTest` con los mismos filtros; esperado PASS.
- [ ] **Step 3: Verificar límites** con `python3 scripts/check_file_sizes.py` desde `android/` y `./gradlew --no-daemon :app:detekt :app:ktlintCheck`; corregir sin tocar baselines.
- [ ] **Step 4: Commit**

```bash
git add android/app/src/main/java/co/asssie/qrlibre/ui android/app/src/main/res
git commit -m "feat(update): share the new update dialog across launch and settings"
```

---

### Task 5: Permisos, textos legales y documentación

**Files:**
- Modify: `android/app/src/main/AndroidManifest.xml` (declaración comentada de `REQUEST_INSTALL_PACKAGES`)
- Modify: `.github/release-permissions.txt` (orden alfabético: `RECEIVE_BOOT_COMPLETED`, `REQUEST_INSTALL_PACKAGES`, `USE_BIOMETRIC`)
- Modify: `README.md` (fila de permiso en la tabla y las frases de “no usa internet salvo…” para incluir la descarga de la actualización)
- Modify: `AGENTS.md` (regla de host único: la actualización baja de `/v1/app/apk` en `api.asssie.co`, nada de GitHub desde la app)
- Modify: `android/app/src/main/res/raw/legal_politica.txt` y `docs/legal/politica-de-tratamiento.md` (“el aviso y la descarga de versiones nuevas son lo único que usa internet…”)
- Test: `android/app/src/test/java/co/asssie/qrlibre/legal/LegalTextsTest.kt` y `PermissionDocumentationTest.kt` (nuevo, lectura de manifiesto y `.github/release-permissions.txt`)

- [ ] **Step 1: Tests fallidos**: en `LegalTextsTest` agregar aserción de que las dos políticas mencionan `descarga de versiones nuevas`; crear `PermissionDocumentationTest` que lea `android/app/src/main/AndroidManifest.xml` y `.github/release-permissions.txt` y falle si falta `REQUEST_INSTALL_PACKAGES` en alguno. Correr los tests; esperado FAIL.
- [ ] **Step 2: Aplicar manifiesto, lista de permisos, README, AGENTS y textos legales** (sin cambiar `LegalGate.LEGAL_VERSION`, que sigue en 4). Verificar con grep que `REQUEST_INSTALL_PACKAGES` está en manifiesto y lista.
- [ ] **Step 3: Correr verificación completa** desde `android/`:

```bash
./gradlew --no-daemon test assembleDebug :app:detekt :app:ktlintCheck
python3 scripts/check_file_sizes.py
```

Debe terminar en verde en full y lite (los tests nuevos incluidos). Si hay dispositivo/emulador, probar manualmente: instalar sobre la versión actual, permiso de apps desconocidas la primera vez, cancelar la instalación del sistema, datos/historial intactos, aviso obligatorio sin “Ahora no”, error de red con reintento y fallback al navegador, lite no acepta full y viceversa.

- [ ] **Step 4: Commit**

```bash
git add android/app/src/main/AndroidManifest.xml android/app/src/main/res/raw/legal_politica.txt docs/legal/politica-de-tratamiento.md .github/release-permissions.txt README.md AGENTS.md android/app/src/test/java/co/asssie/qrlibre/legal android/app/src/test/java/co/asssie/qrlibre/PermissionDocumentationTest.kt
git commit -m "docs(update): document install permission and update download disclosure"
```
