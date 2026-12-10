# Términos, aviso y versión en desarrollo — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Pedir aceptación de Términos y Aviso de Privacidad solo antes de las funciones que envían datos (validación por correo), y mostrar un aviso persistente de versión en desarrollo.

**Architecture:** Un `LegalStore` (SharedPreferences) guarda la versión aceptada; un `LegalGate` puro decide si las funciones de datos están habilitadas. `QrLibreApp` intercepta la navegación a `Dest.VALIDATION` y, si falta aceptar, abre un `LegalScreen` en modo bloqueo. Un `DevBanner` se muestra arriba de Inicio cuando `BuildConfig.DEV_BUILD` es true.

**Tech Stack:** Kotlin, Jetpack Compose (Material3), SharedPreferences, JUnit4.

**Spec:** `docs/superpowers/specs/2026-12-09-terminos-aviso-y-version-desarrollo-design.md`

## Global Constraints

- Ediciones `full` y `lite`; mismo comportamiento en ambas.
- Español prevalece en los textos legales; el resto de la UI sigue i18n es/en/zh.
- No se envía nada al backend por la aceptación: se guarda en el dispositivo.
- La app debe funcionar completa sin aceptar, salvo la validación por correo.
- `LEGAL_VERSION = 1` mientras no cambie el texto legal.

## Review Focus

1. Rechazar («Ahora no») o volver atrás desde el aviso no debe dejar la app en una pantalla sin salida.
2. Una actualización que sube `LEGAL_VERSION` debe volver a pedir aceptación antes de usar datos.
3. Rotar la pantalla durante el aviso no debe perder el modo bloqueo ni duplicar el flujo.
4. Con `DEV_BUILD = false` (release) el banner no debe ocupar espacio ni mostrarse.
5. Si un `res/raw` legal falta o está vacío, la pantalla no debe romper: muestra un texto de respaldo.

---

### Task 1: LegalGate y LegalStore

**Files:**
- Create: `android/app/src/main/java/co/asssie/qrlibre/data/LegalGate.kt`
- Create: `android/app/src/main/java/co/asssie/qrlibre/data/LegalStore.kt`
- Test: `android/app/src/test/java/co/asssie/qrlibre/data/LegalGateTest.kt`

**Interfaces:**
- Produces: `LegalGate.LEGAL_VERSION: Int = 1`, `LegalGate.canUseDataFeatures(acceptedVersion: Int): Boolean`, `LegalGate.needsAcceptance(acceptedVersion: Int): Boolean`; `LegalStore(context).acceptedVersion(): Int`, `.acceptedAt(): Long`, `.markAccepted(version: Int = LegalGate.LEGAL_VERSION, at: Long = System.currentTimeMillis())`.

- [ ] **Step 1: Write the failing test**

```kotlin
package co.asssie.qrlibre.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LegalGateTest {
    @Test fun no_acceptance_blocks_data_features() {
        assertFalse(LegalGate.canUseDataFeatures(0))
        assertTrue(LegalGate.needsAcceptance(0))
    }

    @Test fun the_current_version_allows_data_features() {
        assertTrue(LegalGate.canUseDataFeatures(LegalGate.LEGAL_VERSION))
    }

    @Test fun an_older_version_needs_acceptance_again() {
        assertTrue(LegalGate.needsAcceptance(LegalGate.LEGAL_VERSION - 1))
    }
}
```

- [ ] **Step 2: Run it to verify it fails**

Run: `cd android && ANDROID_HOME=/Users/erik/Library/Android/sdk ./gradlew --offline testDebugUnitTest --tests "co.asssie.qrlibre.data.LegalGateTest"`
Expected: FAIL (unresolved `LegalGate`).

- [ ] **Step 3: Implement LegalGate and LegalStore**

```kotlin
// data/LegalGate.kt
package co.asssie.qrlibre.data

internal object LegalGate {
    const val LEGAL_VERSION = 1
    fun canUseDataFeatures(acceptedVersion: Int): Boolean = acceptedVersion >= LEGAL_VERSION
    fun needsAcceptance(acceptedVersion: Int): Boolean = !canUseDataFeatures(acceptedVersion)
}
```

```kotlin
// data/LegalStore.kt
package co.asssie.qrlibre.data

import android.content.Context

class LegalStore(context: Context) {
    private val preferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun acceptedVersion(): Int = preferences.getInt(KEY_VERSION, 0)
    fun acceptedAt(): Long = preferences.getLong(KEY_AT, 0L)

    fun markAccepted(
        version: Int = LegalGate.LEGAL_VERSION,
        at: Long = System.currentTimeMillis(),
    ) {
        preferences.edit().putInt(KEY_VERSION, version).putLong(KEY_AT, at).apply()
    }

    private companion object {
        const val PREFS_NAME = "legal"
        const val KEY_VERSION = "accepted_version"
        const val KEY_AT = "accepted_at"
    }
}
```

- [ ] **Step 4: Run the test to verify it passes**

Run: same command as Step 2.
Expected: PASS (3 tests).

- [ ] **Step 5: Commit**

```bash
git add android/app/src/main/java/co/asssie/qrlibre/data/LegalGate.kt \
        android/app/src/main/java/co/asssie/qrlibre/data/LegalStore.kt \
        android/app/src/test/java/co/asssie/qrlibre/data/LegalGateTest.kt
git commit -m "feat(legal): add legal gate and acceptance store"
```

---

### Task 2: Aviso de versión en desarrollo

**Files:**
- Modify: `android/app/build.gradle.kts` (`defaultConfig`, add `buildConfigField`)
- Create: `android/app/src/main/java/co/asssie/qrlibre/ui/DevBanner.kt`
- Modify: `android/app/src/main/res/values/strings.xml`, `values-en/strings.xml`, `values-zh/strings.xml`
- Modify: `android/app/src/main/java/co/asssie/qrlibre/ui/QrLibreApp.kt` (root Column)
- Test: `android/app/src/test/java/co/asssie/qrlibre/ui/DevBannerTest.kt`

**Interfaces:**
- Produces: `BuildConfig.DEV_BUILD: Boolean`; `devBannerVisible(devBuild: Boolean): Boolean`; `@Composable DevBanner()`.

- [ ] **Step 1: Write the failing test**

```kotlin
package co.asssie.qrlibre.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DevBannerTest {
    @Test fun the_banner_follows_the_build_flag() {
        assertTrue(devBannerVisible(true))
        assertFalse(devBannerVisible(false))
    }
}
```

- [ ] **Step 2: Run it to verify it fails**

Run: `cd android && ANDROID_HOME=/Users/erik/Library/Android/sdk ./gradlew --offline testDebugUnitTest --tests "co.asssie.qrlibre.ui.DevBannerTest"`
Expected: FAIL (unresolved `devBannerVisible`).

- [ ] **Step 3: Add the flag and the banner**

In `android/app/build.gradle.kts`, inside `defaultConfig`, add:

```kotlin
buildConfigField("boolean", "DEV_BUILD", "true")
```

Create `ui/DevBanner.kt`:

```kotlin
package co.asssie.qrlibre.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import co.asssie.qrlibre.R

internal fun devBannerVisible(devBuild: Boolean): Boolean = devBuild

@Composable
internal fun DevBanner() {
    Text(
        text = stringResource(R.string.dev_build_banner),
        style = MaterialTheme.typography.labelMedium,
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .padding(horizontal = 16.dp, vertical = 6.dp),
    )
}
```

Add `dev_build_banner` to `values/strings.xml` («Versión en desarrollo: puede fallar. Verificá cada pago en tu banco.»), and an English and Chinese label to `values-en`/`values-zh` (es prevails; a translation is fine for the banner).

In `QrLibreApp.kt`, inside the root `Column` before `AnimatedContent`:

```kotlin
if (devBannerVisible(BuildConfig.DEV_BUILD)) {
    DevBanner()
}
```

- [ ] **Step 4: Run the test and build**

Run: `cd android && ANDROID_HOME=/Users/erik/Library/Android/sdk ./gradlew --offline testDebugUnitTest --tests "co.asssie.qrlibre.ui.DevBannerTest" assembleDebug`
Expected: PASS and BUILD SUCCESSFUL.

- [ ] **Step 5: Commit**

```bash
git add android/app/build.gradle.kts android/app/src/main/java/co/asssie/qrlibre/ui/DevBanner.kt \
        android/app/src/main/java/co/asssie/qrlibre/ui/QrLibreApp.kt \
        android/app/src/main/res/values/strings.xml android/app/src/main/res/values-en/strings.xml \
        android/app/src/main/res/values-zh/strings.xml \
        android/app/src/test/java/co/asssie/qrlibre/ui/DevBannerTest.kt
git commit -m "feat(ui): show a development build banner"
```

---

### Task 3: Textos legales y pantalla Legal

**Files:**
- Create: `android/app/src/main/res/raw/legal_aviso.txt`, `legal_terminos.txt`, `legal_politica.txt`
- Create: `android/app/src/main/java/co/asssie/qrlibre/ui/LegalScreen.kt`
- Modify: `android/app/src/main/res/values/strings.xml`, `values-en/strings.xml`, `values-zh/strings.xml`

**Interfaces:**
- Produces: `enum class LegalDocument(val labelRes: Int, val rawRes: Int) { AVISO, TERMINOS, POLITICA }`; `@Composable LegalScreen(acceptedVersion: Int, acceptedAt: Long, gate: Boolean, onAccept: () -> Unit, onDecline: () -> Unit, onBack: () -> Unit)`.

- [ ] **Step 1: Create the raw texts**

Copy the body (without the «BORRADOR» banner and without markdown headings) of `docs/legal/aviso-de-privacidad.md`, `docs/legal/terminos-y-condiciones.md` and `docs/legal/politica-de-tratamiento.md` into the three `res/raw/*.txt` files. Spanish only in `res/raw` (Spanish prevails). If a file is empty or missing, the screen must show `R.string.legal_unavailable`.

- [ ] **Step 2: Add the strings and the screen**

Add labels to `values/strings.xml` (and translate in `values-en`/`values-zh`): `legal_title` («Legal»), `legal_aviso` («Aviso de privacidad»), `legal_terminos` («Términos y condiciones»), `legal_politica` («Política de tratamiento»), `legal_accept` («Acepto»), `legal_decline` («Ahora no»), `legal_back` («Volver»), `legal_accepted` («Aceptado el %1$s (versión %2$d)»), `legal_unavailable` («Texto no disponible»).

Create `ui/LegalScreen.kt` with a `SingleChoiceSegmentedButtonRow` (or tabs) to switch `LegalDocument`, a scrollable `Text` that reads the selected `rawRes` via `context.resources.openRawResource(...).bufferedReader().use { it.readText() }` inside `remember(doc)`, and the actions: when `gate`, `Acepto` and `Ahora no`; otherwise `Volver`. Show the accepted version/date line when `acceptedVersion > 0`.

- [ ] **Step 3: Build**

Run: `cd android && ANDROID_HOME=/Users/erik/Library/Android/sdk ./gradlew --offline assembleDebug`
Expected: BUILD SUCCESSFUL. (UI-only; no unit test task here.)

- [ ] **Step 4: Manual check**

Open the screen from a temporary preview or after Task 4: the three tabs render their text, and an empty raw shows `legal_unavailable`.

- [ ] **Step 5: Commit**

```bash
git add android/app/src/main/res/raw android/app/src/main/java/co/asssie/qrlibre/ui/LegalScreen.kt \
        android/app/src/main/res/values/strings.xml android/app/src/main/res/values-en/strings.xml \
        android/app/src/main/res/values-zh/strings.xml
git commit -m "feat(legal): add legal texts and screen"
```

---

### Task 4: Bloquear solo la validación por correo

**Files:**
- Modify: `android/app/src/main/java/co/asssie/qrlibre/ui/Dest.kt`
- Modify: `android/app/src/main/java/co/asssie/qrlibre/ui/SettingsScreen.kt`
- Modify: `android/app/src/main/java/co/asssie/qrlibre/ui/QrLibreApp.kt`

**Interfaces:**
- Consumes: `LegalGate`, `LegalStore`, `LegalScreen`.
- Produces: `Dest.LEGAL`.

- [ ] **Step 1: Add the destination**

In `Dest.kt`, add `LEGAL` to the enum. In `backDestination`, map `Dest.LEGAL -> Dest.SETTINGS`. Add `Dest.LEGAL` to the `gearDestination` branch that returns `Dest.SETTINGS`.

- [ ] **Step 2: Add the Settings entry**

In `SettingsScreen.kt`, add a parameter `onOpenLegal: () -> Unit` and a row «Legal» next to «Privacidad» that calls it.

- [ ] **Step 3: Wire the gate in QrLibreApp**

Move `val context = LocalContext.current` above the `showOnboarding` block, add `val legalStore = remember(context) { LegalStore(context) }`, and `var pendingValidation by rememberSaveable { mutableStateOf(false) }`. Add:

```kotlin
val requestValidation: () -> Unit = {
    if (LegalGate.canUseDataFeatures(legalStore.acceptedVersion())) {
        dest = Dest.VALIDATION
    } else {
        pendingValidation = true
        dest = Dest.LEGAL
    }
}
```

Replace both `dest = Dest.VALIDATION` entry points (lite onboarding `onFinish` and Settings `onOpenValidation`) with `requestValidation()` after setting `validationParent`. In the `when (target)`, add:

```kotlin
Dest.LEGAL -> LegalScreen(
    acceptedVersion = legalStore.acceptedVersion(),
    acceptedAt = legalStore.acceptedAt(),
    gate = pendingValidation,
    onAccept = {
        legalStore.markAccepted(LegalGate.LEGAL_VERSION)
        if (pendingValidation) {
            pendingValidation = false
            dest = Dest.VALIDATION
        } else {
            dest = Dest.SETTINGS
        }
    },
    onDecline = {
        pendingValidation = false
        dest = validationParent
    },
    onBack = {
        val wasGate = pendingValidation
        pendingValidation = false
        dest = if (wasGate) validationParent else Dest.SETTINGS
    },
)
```

Pass `onOpenLegal = { pendingValidation = false; dest = Dest.LEGAL }` to `SettingsScreen`. Extend the `BackHandler` so `Dest.LEGAL` with `pendingValidation` returns to `validationParent`.

- [ ] **Step 4: Build and manual check**

Run: `cd android && ANDROID_HOME=/Users/erik/Library/Android/sdk ./gradlew --offline testDebugUnitTest assembleDebug`
Expected: BUILD SUCCESSFUL. Manual: sin aceptar, Inicio/Historial/QR funcionan y la validación abre el aviso; «Ahora no» vuelve; «Acepto» entra a la validación; Ajustes → Legal abre en modo lectura; rotar durante el aviso conserva el modo.

- [ ] **Step 5: Commit**

```bash
git add android/app/src/main/java/co/asssie/qrlibre/ui/Dest.kt \
        android/app/src/main/java/co/asssie/qrlibre/ui/SettingsScreen.kt \
        android/app/src/main/java/co/asssie/qrlibre/ui/QrLibreApp.kt
git commit -m "feat(legal): gate email validation behind acceptance"
```

---

### Task 5: Cierre

**Files:**
- Modify: `docs/legal/*.md`, `docs/superpowers/specs/2026-12-09-terminos-aviso-y-version-desarrollo-design.md` (solo si cambió una decisión)

- [ ] **Step 1: Run the full suite**

Run: `cd android && ANDROID_HOME=/Users/erik/Library/Android/sdk ./gradlew --offline test assembleDebug`
Expected: BUILD SUCCESSFUL, sin fallas.

- [ ] **Step 2: Confirm the open data**

Confirmar dígito de verificación del NIT y ciudad; retención 90 días. Si cambian, actualizar `docs/legal/*` y `res/raw/*` (mantener `LEGAL_VERSION`).
