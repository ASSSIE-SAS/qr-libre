# Aviso remoto, sello oficial y marca ASSSIE — plan de implementación (app)

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Mostrar en la app el sello de versión oficial, el aviso remoto que llega con la consulta de versión, la marca `by ASSSIE` en el splash/onboarding/Ajustes y el enlace de TikTok `@devconhijos`.

**Architecture:** El sello compara la huella del certificado de firma propio con la huella de release de ASSSIE. El aviso viaja como `notice` opcional dentro de `/v1/app/version` y se descarta por `id` en preferencias. Los recursos de marca se agregan al splash del sistema y se reutilizan en Compose.

**Tech Stack:** Kotlin, Jetpack Compose, Android Gradle, JUnit 4, MockWebServer, recursos Android (vector/PNG/layer-list, strings es/en/zh).

**Spec:** `docs/superpowers/specs/2026-12-18-aviso-sello-marca-design.md`

## Global Constraints

- No agregar pedidos de red nuevos: el aviso usa la consulta de versión existente, una vez al abrir y solo con términos aceptados.
- No enviar identificadores en la consulta de versión.
- El sello es local y no bloquea ni inventa un sello cuando la firma no coincide.
- La URL de TikTok es fija, HTTPS: `https://www.tiktok.com/@devconhijos`.
- Strings visibles en es/en/zh; artefactos técnicos y nombres de código en inglés.
- Tests desde `android/`: `./gradlew --offline test assembleDebug`.

## Review Focus

- Un JSON de versión sin `notice`, con `notice: null` o con `text` vacío no debe romper el parseo ni mostrar tarjeta.
- Un aviso con el mismo `id` ya descartado no reaparece; uno con `id` nuevo sí.
- Un APK firmado con otra llave (debug u otra) no debe mostrar el sello oficial.
- El splash debe seguir compilando en API 26..30 y API 31+ sin depender de atributos de otra versión.
- Los textos de marca y TikTok no deben cambiar el comportamiento de los tests legales ni las traducciones existentes.

---

### Task 1: Sello de versión oficial

**Files:**
- Create: `android/app/src/main/java/co/asssie/qrlibre/data/persistence/OfficialInstall.kt`
- Create: `android/app/src/main/java/co/asssie/qrlibre/ui/OfficialSeal.kt`
- Create: `android/app/src/main/res/drawable/ic_verified.xml`
- Modify: `android/app/src/main/java/co/asssie/qrlibre/ui/SettingsScreen.kt`
- Modify: `android/app/src/main/java/co/asssie/qrlibre/ui/OnboardingScreen.kt`
- Modify: `android/app/src/main/java/co/asssie/qrlibre/ui/LiteOnboardingScreen.kt`
- Modify: `android/app/src/main/res/values/strings.xml`, `values-en/strings.xml`, `values-zh/strings.xml`
- Test: `android/app/src/test/java/co/asssie/qrlibre/data/OfficialInstallTest.kt`

**Interfaces:**
- Produces: `OfficialInstall.SIGNING_SHA256`, `OfficialInstall.matchesOfficialCertificate(sha256: String): Boolean`, `OfficialInstall.isOfficial(context: Context): Boolean`, `@Composable OfficialSealBadge(modifier: Modifier = Modifier)`.

- [ ] **Step 1: Write the failing test**

```kotlin
class OfficialInstallTest {
    @Test fun theReleaseCertificateMatches() {
        assertTrue(OfficialInstall.matchesOfficialCertificate(OfficialInstall.SIGNING_SHA256))
        assertTrue(OfficialInstall.matchesOfficialCertificate(OfficialInstall.SIGNING_SHA256.uppercase()))
    }

    @Test fun anyOtherCertificateIsRejected() {
        assertFalse(OfficialInstall.matchesOfficialCertificate("00".repeat(32)))
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `./gradlew --offline :app:testFullDebugUnitTest --tests "co.asssie.qrlibre.data.OfficialInstallTest"`
Expected: FAIL because `OfficialInstall` does not exist.

- [ ] **Step 3: Implement the verifier and UI**

- `OfficialInstall.SIGNING_SHA256 = "ac56e66a0279c19d89b6a83cb822d8dc2af365441a86c0c483e7f1a1765ec4e1"`.
- Read own package signing certificates with `PackageManager.GET_SIGNING_CERTIFICATES` on API 28+ and `GET_SIGNATURES` below (same pattern as `ProviderVerifier`), and hash with `ProviderVerifier.sha256Hex`.
- `isOfficial(context)` returns true when any own signer digest matches; missing package/signature returns false.
- Add `ic_verified.xml` (simple check-badge vector, tintable).
- `OfficialSealBadge` renders icon + `R.string.official_seal_title` with accessible styling.
- Show it in the legal section of Settings when `OfficialInstall.isOfficial(context)` is true (e.g. `SettingsReadOnlyRow(title = official_seal_title, detail = official_seal_detail)`), and in the first step of both onboarding screens.
- Add strings:
  - es: `official_seal_title` = `Versión oficial de ASSSIE`, `official_seal_detail` = `Firma verificada`
  - en: `Official ASSSIE version`, `Verified signature`
  - zh: `ASSSIE 官方版本`, `签名已验证`

- [ ] **Step 4: Run test to verify it passes**

Run: `./gradlew --offline :app:testFullDebugUnitTest --tests "co.asssie.qrlibre.data.OfficialInstallTest"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add android/app/src/main/java/co/asssie/qrlibre/data/persistence/OfficialInstall.kt \
  android/app/src/main/java/co/asssie/qrlibre/ui/OfficialSeal.kt \
  android/app/src/main/res/drawable/ic_verified.xml \
  android/app/src/main/java/co/asssie/qrlibre/ui/SettingsScreen.kt \
  android/app/src/main/java/co/asssie/qrlibre/ui/OnboardingScreen.kt \
  android/app/src/main/java/co/asssie/qrlibre/ui/LiteOnboardingScreen.kt \
  android/app/src/main/res/values*/strings.xml \
  android/app/src/test/java/co/asssie/qrlibre/data/OfficialInstallTest.kt
git commit -m "feat(app): show official ASSSIE version seal"
```

---

### Task 2: Aviso remoto desde `/v1/app/version`

**Files:**
- Modify: `android/app/src/main/java/co/asssie/qrlibre/data/network/BackendClient.kt`
- Create: `android/app/src/main/java/co/asssie/qrlibre/data/preferences/AppNoticeStore.kt`
- Modify: `android/app/src/main/java/co/asssie/qrlibre/ui/VersionCheck.kt`
- Create: `android/app/src/main/java/co/asssie/qrlibre/ui/AppNoticeBanner.kt`
- Modify: `android/app/src/main/java/co/asssie/qrlibre/ui/QrLibreApp.kt`
- Modify strings files
- Test: `android/app/src/test/java/co/asssie/qrlibre/data/BackendClientTest.kt`
- Test: `android/app/src/test/java/co/asssie/qrlibre/ui/VersionCheckTest.kt`

**Interfaces:**
- Produces: `data class AppNotice(val id: String, val text: String)`, `AppVersionInfo.notice: AppNotice? = null`, `noticeToShow(notice: AppNotice?, dismissedId: String?): AppNotice?`, `AppNoticeStore(context).dismissedId(): String?`, `AppNoticeStore(context).dismiss(id: String)`.
- Consumes: Task 1's strings/resources only where needed.

- [ ] **Step 1: Write the failing tests**

- In `BackendClientTest`: enqueue `200` with version JSON including `"notice":{"id":"n1","text":"Estás usando una versión oficial de ASSSIE."}`; assert `client.appVersion()` returns `AppNotice("n1", text)`. Enqueue JSON without `notice`; assert `notice == null`. Enqueue `"notice":{"id":"n1","text":"  "}`; assert `notice == null`.
- In `VersionCheckTest`:
  ```kotlin
  @Test fun aNoticeIsShownUnlessItsIdWasDismissed() {
      val notice = AppNotice("n1", "Hola")
      assertEquals(notice, noticeToShow(notice, dismissedId = null))
      assertEquals(notice, noticeToShow(notice, dismissedId = "n0"))
      assertNull(noticeToShow(notice, dismissedId = "n1"))
      assertNull(noticeToShow(null, dismissedId = null))
  }
  ```

- [ ] **Step 2: Run tests to verify they fail**

Run: `./gradlew --offline :app:testFullDebugUnitTest --tests "co.asssie.qrlibre.data.BackendClientTest" --tests "co.asssie.qrlibre.ui.VersionCheckTest"`
Expected: FAIL because `AppNotice`/`noticeToShow` do not exist.

- [ ] **Step 3: Implement parsing, storage and banner**

- Add `AppNotice` and `AppVersionInfo.notice`; parse `item.optJSONObject("notice")`, trimming `id`/`text` and requiring both non-empty.
- Add `noticeToShow` in `VersionCheck.kt`; add `AppNoticeStore` using a dedicated SharedPreferences file `app_notice`, key `dismissed_id`.
- In `QrLibreApp`, keep the existing single launch request; set `appNotice = noticeToShow(info.notice, AppNoticeStore(context).dismissedId())` before evaluating updates, so the notice works even when the app is up to date.
- Render `AppNoticeBanner(text, onDismiss)` at the top of the `RootTab.INICIO` column (below `DevBanner`), with button `R.string.app_notice_dismiss` = `Entendido` / `Got it` / `知道了`; on dismiss persist the id and clear state.
- Do not show the banner when notice is null/blank or when the launch is in local mode (no accepted legal version).

- [ ] **Step 4: Run tests to verify they pass**

Run: `./gradlew --offline :app:testFullDebugUnitTest --tests "co.asssie.qrlibre.data.BackendClientTest" --tests "co.asssie.qrlibre.ui.VersionCheckTest"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add android/app/src/main/java/co/asssie/qrlibre/data/network/BackendClient.kt \
  android/app/src/main/java/co/asssie/qrlibre/data/preferences/AppNoticeStore.kt \
  android/app/src/main/java/co/asssie/qrlibre/ui/VersionCheck.kt \
  android/app/src/main/java/co/asssie/qrlibre/ui/AppNoticeBanner.kt \
  android/app/src/main/java/co/asssie/qrlibre/ui/QrLibreApp.kt \
  android/app/src/main/res/values*/strings.xml \
  android/app/src/test/java/co/asssie/qrlibre/data/BackendClientTest.kt \
  android/app/src/test/java/co/asssie/qrlibre/ui/VersionCheckTest.kt
git commit -m "feat(app): show remote notice from the version service"
```

---

### Task 3: Imagen `by ASSSIE`, splash y TikTok

**Files:**
- Create: `assets/branding/by-asssie.svg` (source) and image resource in `android/app/src/main/res/drawable-xxhdpi/` (splash branding + mono variant for Compose)
- Create/modify: `android/app/src/main/res/drawable/splash_window_background.xml`
- Modify: `android/app/src/main/res/values/themes.xml`, `values-v31/themes.xml`
- Modify: `android/app/src/main/java/co/asssie/qrlibre/ui/OnboardingChrome.kt`
- Modify: `OnboardingScreen.kt`, `LiteOnboardingScreen.kt`, `SettingsScreen.kt`
- Create: `android/app/src/main/java/co/asssie/qrlibre/ui/BrandLinks.kt`
- Modify strings es/en/zh
- Test: `android/app/src/test/java/co/asssie/qrlibre/ui/BrandLinksTest.kt`

**Interfaces:**
- Produces: `TIKTOK_URL = "https://www.tiktok.com/@devconhijos"`, `openTikTok(context: Context)`, `@Composable BrandFooter(onOpenTikTok: () -> Unit, official: Boolean, modifier: Modifier = Modifier)`.
- Consumes: `OfficialInstall.isOfficial` and `OfficialSealBadge` from Task 1.

- [ ] **Step 1: Write the failing test**

```kotlin
class BrandLinksTest {
    @Test fun tiktokLinkIsTheFixedHttpsChannel() {
        assertEquals("https://www.tiktok.com/@devconhijos", TIKTOK_URL)
        assertTrue(TIKTOK_URL.startsWith("https://"))
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `./gradlew --offline :app:testFullDebugUnitTest --tests "co.asssie.qrlibre.ui.BrandLinksTest"`
Expected: FAIL because `TIKTOK_URL` does not exist.

- [ ] **Step 3: Create assets and wire the UI**

- Generate the lockup image `by ASSSIE` with Geist fonts in the approved lime/black identity; keep the source under `assets/branding/` and add Android drawable(s). Use a splash branding image of approximately 200×80 dp rendered at xxhdpi (600×240 px) and a mono Compose variant tintable with `onSurface`.
- API 31+: add `android:windowSplashScreenBrandingImage` to `Theme.QrLibre.Splash`.
- API <31: `Theme.QrLibre.Splash` uses a layer-list background with the same branding image.
- Add `TIKTOK_URL`, `openTikTok`, `BrandFooter`; render `BrandFooter` at the bottom of both onboarding screens and at the bottom of Settings; add a Settings row `TikTok` with detail `@devconhijos` opening the browser only on tap.
- Add strings for brand accessibility and settings (`brand_by_asssie`, `settings_tiktok_title`, `settings_tiktok_detail` = `@devconhijos`) in es/en/zh.
- Ensure the splash works with the existing light background and Compose footer remains readable in dark theme via tinted mono drawable.

- [ ] **Step 4: Run test and build**

Run: `./gradlew --offline :app:testFullDebugUnitTest --tests "co.asssie.qrlibre.ui.BrandLinksTest" :app:assembleDebug`
Expected: PASS and BUILD SUCCESSFUL.

- [ ] **Step 5: Commit**

```bash
git add assets/branding android/app/src/main/res/drawable* \
  android/app/src/main/res/values/themes.xml android/app/src/main/res/values-v31/themes.xml \
  android/app/src/main/java/co/asssie/qrlibre/ui/OnboardingChrome.kt \
  android/app/src/main/java/co/asssie/qrlibre/ui/OnboardingScreen.kt \
  android/app/src/main/java/co/asssie/qrlibre/ui/LiteOnboardingScreen.kt \
  android/app/src/main/java/co/asssie/qrlibre/ui/SettingsScreen.kt \
  android/app/src/main/java/co/asssie/qrlibre/ui/BrandLinks.kt \
  android/app/src/main/res/values*/strings.xml \
  android/app/src/test/java/co/asssie/qrlibre/ui/BrandLinksTest.kt
git commit -m "feat(app): add by ASSSIE splash branding and TikTok link"
```

---

### Task 4: Verificación final y entrega

**Files:**
- Test: full suite; `docs/superpowers/specs/2026-12-18-aviso-sello-marca-design.md` and plan already on branch.

- [ ] **Step 1: Run full app checks**

Run: `cd android && ./gradlew --offline test assembleDebug`
Expected: BUILD SUCCESSFUL, all tests pass.

- [ ] **Step 2: Verify contract edge cases**

Run focused tests for `BackendClientTest`, `VersionCheckTest`, `OfficialInstallTest`, `BrandLinksTest`, `LegalTextsTest`, `ContrastTest` and confirm green.

- [ ] **Step 3: Commit planning docs and open PR**

- Add design/plan docs to the feature branch, create issue first, create PR with `Closes #<issue>`, wait for `android`, `release-r8`, `linked-issue`, merge.

- [ ] **Step 4: Final report**

Report tests, merged PR, and any pending backend deployment/configuration item. Do not mention private backend internals in public files.
