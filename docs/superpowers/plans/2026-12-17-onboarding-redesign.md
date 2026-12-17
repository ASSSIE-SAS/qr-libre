# Onboarding full y lite con el rediseño — plan de implementación

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Rediseñar el onboarding full (4 pasos con radar 4×1000) y lite (3 pasos) con el lenguaje visual actual (cards, lima, Geist, progreso segmentado, CTA oscuro).

**Architecture:** Un archivo compartido `OnboardingChrome.kt` con los componentes de ambas pantallas; `OnboardingScreen` pasa a `VALUE → RADAR → ACCESS → PAIR` (PAIR solo con emparejamiento) y `LiteOnboardingScreen` conserva `VALUE → LINK → READY`; strings nuevos en es/en/zh reemplazando `lite_onboarding_step` por `onboarding_step`.

**Tech Stack:** Kotlin, Jetpack Compose (Material 3, sin dependencias nuevas), JUnit 4.

**Spec:** `docs/superpowers/specs/2026-12-17-onboarding-redesign-design.md`

## Global Constraints

- Sin dependencias nuevas.
- Sin red, cuenta ni datos personales durante el onboarding.
- Tokens de `QrLibreColors` y `MaterialTheme`; tema claro y oscuro con contraste AA.
- Targets táctiles ≥ 48 dp; CTA principal 52 dp de alto.
- Strings visibles en es/en/zh con los mismos placeholders (`ResourceStringsTest`).
- `OnboardingStep.next/steps(pairingAvailable)` y `LiteOnboardingStep` siguen siendo funciones puras testeadas.
- Tests desde `android/`: `./gradlew --offline :app:testFullDebugUnitTest --tests "<clase>"`.

## Review Focus

- Un build sin emparejamiento (`pairingAvailable = false`) no debe mostrar `PAIR` ni el rótulo "Paso 4 de 4": `steps(false)` termina en `ACCESS`.
- Con el permiso de notificaciones ya concedido, `ACCESS` debe mostrar solo el CTA "Continuar" (sin "Abrir ajustes"); se verifica en dispositivo.
- En `ACCESS` sin permiso, "Abrir ajustes" llama a `onOpenNotificationSettings` y "Continuar" avanza sin conceder; se verifica en dispositivo.
- Los textos nuevos no deben romper la paridad es/en/zh ni cambiar placeholders (`ResourceStringsTest`).
- La flecha atrás solo existe desde el paso 2 en ambas pantallas y retrocede un paso sin cerrar el onboarding; se verifica en dispositivo.

---

### Task 1: Paso RADAR en el flujo full

**Files:**
- Modify: `android/app/src/main/java/co/asssie/qrlibre/ui/OnboardingScreen.kt` (enum `OnboardingStep`)
- Test: `android/app/src/test/java/co/asssie/qrlibre/ui/OnboardingStepTest.kt`

**Interfaces:**
- Produces: `OnboardingStep { VALUE, RADAR, ACCESS, PAIR }`; `steps(pairingAvailable: Boolean): List<OnboardingStep>` con orden `VALUE, RADAR, ACCESS, PAIR` (sin `PAIR` si `pairingAvailable=false`); `next(pairingAvailable: Boolean): OnboardingStep?`.
- Consumes: nothing.

- [ ] **Step 1: Write the failing test** in `OnboardingStepTest.kt`

```kotlin
package co.asssie.qrlibre.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OnboardingStepTest {
    @Test
    fun steps_advance_until_the_end() {
        assertEquals(
            listOf(
                OnboardingStep.VALUE,
                OnboardingStep.RADAR,
                OnboardingStep.ACCESS,
                OnboardingStep.PAIR,
            ),
            OnboardingStep.steps(pairingAvailable = true),
        )
        assertEquals(OnboardingStep.RADAR, OnboardingStep.VALUE.next(pairingAvailable = true))
        assertEquals(OnboardingStep.ACCESS, OnboardingStep.RADAR.next(pairingAvailable = true))
        assertEquals(OnboardingStep.PAIR, OnboardingStep.ACCESS.next(pairingAvailable = true))
        assertNull(OnboardingStep.PAIR.next(pairingAvailable = true))
    }

    @Test
    fun without_pairing_the_flow_keeps_radar_and_ends_at_access() {
        assertEquals(
            listOf(OnboardingStep.VALUE, OnboardingStep.RADAR, OnboardingStep.ACCESS),
            OnboardingStep.steps(pairingAvailable = false),
        )
        assertEquals(OnboardingStep.RADAR, OnboardingStep.VALUE.next(pairingAvailable = false))
        assertEquals(OnboardingStep.ACCESS, OnboardingStep.RADAR.next(pairingAvailable = false))
        assertNull(OnboardingStep.ACCESS.next(pairingAvailable = false))
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `./gradlew --offline :app:testFullDebugUnitTest --tests "co.asssie.qrlibre.ui.OnboardingStepTest"`
Expected: FAIL (unresolved reference `RADAR`).

- [ ] **Step 3: Add `RADAR` to `OnboardingStep`**

In `OnboardingScreen.kt`, enum order must be:

```kotlin
internal enum class OnboardingStep {
    VALUE,
    RADAR,
    ACCESS,
    PAIR,
    ;
```

Keep the existing `next`/`steps` bodies unchanged.

- [ ] **Step 4: Run test to verify it passes**

Run: `./gradlew --offline :app:testFullDebugUnitTest --tests "co.asssie.qrlibre.ui.OnboardingStepTest"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add android/app/src/main/java/co/asssie/qrlibre/ui/OnboardingScreen.kt android/app/src/test/java/co/asssie/qrlibre/ui/OnboardingStepTest.kt
git commit -m "feat(onboarding): add radar step to full flow"
```

---

### Task 2: Chrome compartido y pantalla full rediseñada

**Files:**
- Create: `android/app/src/main/java/co/asssie/qrlibre/ui/OnboardingChrome.kt`
- Modify: `android/app/src/main/java/co/asssie/qrlibre/ui/OnboardingScreen.kt`
- Modify: `android/app/src/main/res/values/strings.xml`
- Modify: `android/app/src/main/res/values-en/strings.xml`
- Modify: `android/app/src/main/res/values-zh/strings.xml`
- Test: `android/app/src/test/java/co/asssie/qrlibre/res/ResourceStringsTest.kt` (existing)

**Interfaces:**
- Produces (en `OnboardingChrome.kt`):
  - `@Composable internal fun OnboardingTopBar(onBack: (() -> Unit)?, onSkip: () -> Unit, modifier: Modifier = Modifier)`
  - `@Composable internal fun OnboardingStepHeader(stepLabel: String, @DrawableRes iconRes: Int, title: String, body: String, modifier: Modifier = Modifier, support: @Composable ColumnScope.() -> Unit = {})`
  - `@Composable internal fun OnboardingProgress(current: Int, total: Int, modifier: Modifier = Modifier)` — `current` es 1-based.
  - `@Composable internal fun OnboardingPrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier)`
  - `@Composable internal fun OnboardingNote(text: String, modifier: Modifier = Modifier)`
- Consumes: `OnboardingStep` de Task 1; `FlatCard`, `QrLibreColors`, `Theme` existentes.

- [ ] **Step 1: Add new strings to Spanish only**

In `values/strings.xml` (after the existing `onboarding_*` block):

```xml
<string name="onboarding_step">Paso %1$d de %2$d</string>
<string name="onboarding_radar_title">Radar 4×1000</string>
<string name="onboarding_radar_body">Detecta tus cuentas, lo que recibes y lo que sale cada mes, y estima cuánto te cuesta el 4×1000. Puedes marcar una cuenta como exenta.</string>
```

Run: `./gradlew --offline :app:testFullDebugUnitTest --tests "co.asssie.qrlibre.res.ResourceStringsTest"`
Expected: FAIL (`English keys differ`).

- [ ] **Step 2: Add translations to English and Chinese**

In `values-en/strings.xml`:

```xml
<string name="onboarding_step">Step %1$d of %2$d</string>
<string name="onboarding_radar_title">4×1000 radar</string>
<string name="onboarding_radar_body">Finds your accounts, what comes in and what goes out each month, and estimates your 4×1000 fee. You can mark one account as exempt.</string>
```

In `values-zh/strings.xml`:

```xml
<string name="onboarding_step">第 %1$d 步，共 %2$d 步</string>
<string name="onboarding_radar_title">4×1000 雷达</string>
<string name="onboarding_radar_body">自动识别你的账户、每月收入和支出，并估算 4×1000 手续费。你可以把其中一个账户标记为免收。</string>
```

Run the same `ResourceStringsTest` command; expected: PASS.

- [ ] **Step 3: Create `OnboardingChrome.kt`**

Implement the five composables with these visual rules:

- `OnboardingTopBar`: `Row` full width, min height 48 dp, left side shows `IconButton` with `R.drawable.ic_arrow_back` (48 dp, contentDescription `R.string.nav_back`) only when `onBack != null`; the right side has `TextButton(onClick = onSkip)` with `R.string.onboarding_skip`.
- `OnboardingStepHeader`: column starting with a 48 dp circle (`CircleShape`) filled `QrLibreColors.LimeSoft` containing a 22 dp `Icon(painterResource(iconRes))` tinted `QrLibreColors.OnLimeSoft`; then `stepLabel` in `labelMedium` / `onSurfaceVariant`; `title` in `headlineSmall`, `FontWeight.SemiBold`, `onSurface`; `body` in `bodyMedium`, `onSurfaceVariant`; then `support()`.
- `OnboardingProgress`: `Row` of `total` segments, each `weight(1f)`, height 6 dp, `RoundedCornerShape(50)`, spaced 6 dp; segment `index < current` uses `QrLibreColors.Lime`, otherwise `outlineVariant`.
- `OnboardingPrimaryButton`: `Button` full width, `heightIn(min = 52.dp)`, `ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.onSurface, contentColor = MaterialTheme.colorScheme.surface)`, label in `titleSmall` / `FontWeight.SemiBold`.
- `OnboardingNote`: `FlatCard` full width with `containerColor = QrLibreColors.LimeSoft`, inner `Text` in `bodyMedium` / `QrLibreColors.OnLimeSoft`, padding 16 dp horizontal / 14 dp vertical.

- [ ] **Step 4: Rework `OnboardingScreen.kt`**

Replace the body layout with:

```kotlin
Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 20.dp, vertical = 12.dp),
    ) {
        BackHandler(enabled = stepIndex > 0) { stepIndex -= 1 }
        OnboardingTopBar(
            onBack = if (stepIndex > 0) ({ stepIndex -= 1 }) else null,
            onSkip = onSkip,
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.Center,
        ) {
            // step content, see mapping below
        }
        Column(modifier = Modifier.fillMaxWidth()) {
            OnboardingProgress(
                current = stepIndex + 1,
                total = steps.size,
                modifier = Modifier.padding(bottom = 16.dp),
            )
            // footer buttons, see mapping below
        }
    }
}
```

Step mapping (all labels via `stringResource`):

- Every step computes `stepLabel = stringResource(R.string.onboarding_step, stepIndex + 1, steps.size)`.
- `VALUE`: `iconRes = R.drawable.ic_bell`, `title = onboarding_value_title`, `body = onboarding_value_body`, `support = { OnboardingNote(stringResource(R.string.onboarding_privacy)) }`; footer: `OnboardingPrimaryButton(stringResource(R.string.onboarding_start), onClick = advance)`.
- `RADAR`: `iconRes = R.drawable.ic_portfolio`, `title = onboarding_radar_title`, `body = onboarding_radar_body`, no support; footer: `OnboardingPrimaryButton(stringResource(R.string.onboarding_continue), onClick = advance)`.
- `ACCESS`: `iconRes = R.drawable.ic_device`, `title = onboarding_access_title`, `body = onboarding_access_body`, `support = { AccessStatus(notificationAccess) }` where `AccessStatus` is a `Row` with an 8 dp circle (`QrLibreColors.Green` if granted else `MaterialTheme.colorScheme.outline`) and text `onboarding_access_granted` / `onboarding_access_pending` in `bodyMedium` / `onSurfaceVariant`; footer:
  - if `!notificationAccess`: `OnboardingPrimaryButton(stringResource(R.string.onboarding_access_button), onClick = onOpenNotificationSettings)`, `Spacer(8.dp)`, `TextButton(onClick = advance, modifier = Modifier.fillMaxWidth())` with `R.string.onboarding_continue`;
  - if `notificationAccess`: `OnboardingPrimaryButton(stringResource(R.string.onboarding_continue), onClick = advance)`.
- `PAIR`: `iconRes = R.drawable.ic_qr`, `title`/`body` keep the `displayAvailable` variant (`onboarding_pair_title` / `onboarding_pair_title_phones`, `onboarding_pair_body` / `onboarding_pair_body_phones`); footer: `OnboardingPrimaryButton(stringResource(R.string.onboarding_pair_button), onClick = { onFinish(true) })`, `Spacer(8.dp)`, `TextButton(onClick = { onFinish(false) }, modifier = Modifier.fillMaxWidth())` with `R.string.onboarding_pair_skip`.

Keep all existing parameters and `onSkip`/`onFinish` wiring unchanged.

- [ ] **Step 5: Verify tests and compile**

Run: `./gradlew --offline :app:testFullDebugUnitTest` and `./gradlew --offline :app:compileFullDebugKotlin`
Expected: BUILD SUCCESSFUL, no test failures.

- [ ] **Step 6: Commit**

```bash
git add android/app/src/main/java/co/asssie/qrlibre/ui/OnboardingChrome.kt android/app/src/main/java/co/asssie/qrlibre/ui/OnboardingScreen.kt android/app/src/main/res/values/strings.xml android/app/src/main/res/values-en/strings.xml android/app/src/main/res/values-zh/strings.xml
git commit -m "feat(onboarding): redesign full onboarding with radar step"
```

---

### Task 3: Pantalla lite rediseñada con el chrome compartido

**Files:**
- Modify: `android/app/src/main/java/co/asssie/qrlibre/ui/LiteOnboardingScreen.kt`
- Modify: `android/app/src/main/res/values/strings.xml`
- Modify: `android/app/src/main/res/values-en/strings.xml`
- Modify: `android/app/src/main/res/values-zh/strings.xml`
- Test: `android/app/src/test/java/co/asssie/qrlibre/ui/LiteOnboardingStepTest.kt` (existing, must stay green)

**Interfaces:**
- Consumes: `OnboardingTopBar`, `OnboardingStepHeader`, `OnboardingProgress`, `OnboardingPrimaryButton`, `OnboardingNote` de Task 2; `R.string.onboarding_step` de Task 2.
- Produces: `LiteOnboardingStep { VALUE, LINK, READY }` sin cambios.

- [ ] **Step 1: Rework `LiteOnboardingScreen.kt`**

Use the same outer layout as the full screen (Surface → Column with `windowInsetsPadding(WindowInsets.safeDrawing)`, padding 20 dp horizontal / 12 dp vertical, `BackHandler(enabled = stepIndex > 0)`, `OnboardingTopBar(onBack = if (stepIndex > 0) ({ stepIndex -= 1 }) else null, onSkip = onSkip)`, scrollable middle with `OnboardingStepHeader`, footer with `OnboardingProgress` + buttons).

Step mapping:

- `VALUE`: `iconRes = R.drawable.ic_bell`, titles/bodies from `lite_onboarding_value_*`, support `OnboardingNote(stringResource(R.string.onboarding_privacy))`.
- `LINK`: `iconRes = R.drawable.ic_device`, titles/bodies from `lite_onboarding_link_*`, support `OnboardingNote(stringResource(R.string.lite_onboarding_link_hint))`.
- `READY`: `iconRes = R.drawable.ic_qr`, titles/bodies from `lite_onboarding_ready_*`, no support.
- All steps: `stepLabel = stringResource(R.string.onboarding_step, stepIndex + 1, LiteOnboardingStep.entries.size)`.
- Footer buttons: `VALUE`/`LINK` → `OnboardingPrimaryButton(stringResource(R.string.lite_onboarding_next), onClick = { step.next()?.let { stepIndex = it.ordinal } })`; `READY` → `OnboardingPrimaryButton(stringResource(R.string.lite_onboarding_connect), onClick = { onFinish(true) })`, `Spacer(8.dp)`, `TextButton(onClick = { onFinish(false) }, modifier = Modifier.fillMaxWidth())` with `R.string.lite_onboarding_later`.

- [ ] **Step 2: Remove the old step string**

Delete `<string name="lite_onboarding_step">…</string>` from `values/strings.xml`, `values-en/strings.xml`, and `values-zh/strings.xml`.

Verify with `grep -rn "lite_onboarding_step" android/app/src`: expected no matches.

- [ ] **Step 3: Verify tests and compile**

Run: `./gradlew --offline :app:testFullDebugUnitTest` and `./gradlew --offline assembleFullDebug assembleLiteDebug`
Expected: BUILD SUCCESSFUL, no test failures.

- [ ] **Step 4: Commit**

```bash
git add android/app/src/main/java/co/asssie/qrlibre/ui/LiteOnboardingScreen.kt android/app/src/main/res/values/strings.xml android/app/src/main/res/values-en/strings.xml android/app/src/main/res/values-zh/strings.xml
git commit -m "feat(onboarding): restyle lite onboarding with shared chrome"
```
