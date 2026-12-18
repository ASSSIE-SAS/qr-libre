# Hero de Inicio para parlante emparejado — plan de implementación

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Rehacer `SpeakerHero` en Inicio con chip de estado, fila `Hoy` + ojo, monto grande de 44sp y `Ver más detalles`, igual que el hero de captura.

**Architecture:** Un solo composable privado en `HistoryScreen.kt` más un chip de estado; una clave nueva de string en es/en/zh. Sin tocar lógica de conexión ni el hero de captura.

**Tech Stack:** Kotlin, Jetpack Compose (Material 3), JUnit 4.

**Spec:** `docs/superpowers/specs/2026-12-17-speaker-home-hero-design.md`

## Global Constraints

- Sin dependencias nuevas.
- Tokens de `QrLibreColors` / `MaterialTheme`; tema claro y oscuro con contraste AA.
- Strings en es/en/zh con los mismos placeholders (`ResourceStringsTest`).
- No cambiar `ActiveSummary`, `HomeDetailsScreen` ni el servicio de parlante.
- Tests desde `android/`: `./gradlew --offline :app:testFullDebugUnitTest`.

## Review Focus

- Sin peer (`peerName` null o vacío) y desconectado debe decir "Desemparejado", no "Buscando a null…".
- Con peer y buscando debe decir "Buscando a <nombre>…", no "Buscando el teléfono que captura…".
- Con monto desconocido (`todayTotal == null`) debe mostrar "—", no "$ 0".
- El ojo de ocultar saldo debe mantener su descripción accesible y el monto enmascarado.
- El chip de estado debe ser legible en tema claro y oscuro (punto y texto con contraste).

---

### Task 1: Chip de estado y hero del parlante

**Files:**
- Modify: `android/app/src/main/java/co/asssie/qrlibre/ui/HistoryScreen.kt`
- Modify: `android/app/src/main/res/values/strings.xml`
- Modify: `android/app/src/main/res/values-en/strings.xml`
- Modify: `android/app/src/main/res/values-zh/strings.xml`
- Test: `android/app/src/test/java/co/asssie/qrlibre/res/ResourceStringsTest.kt` (existing)

**Interfaces:**
- Consumes: `SpeakerConnection` (`CONNECTED`, `CONNECTING`, `DISCONNECTED`, `IDLE`), `heroAmountText`, `DetailsLink`, `QrLibreColors`.
- Produces: `private fun SpeakerStatusChip(connected: Boolean, text: String)` y `SpeakerHero` reescrito con la misma firma.

- [ ] **Step 1: Add the new string to Spanish only**

In `values/strings.xml`, right after `hero_speaker_searching`:

```xml
<string name="hero_speaker_searching_peer">Buscando a %1$s…</string>
```

Run: `./gradlew --offline :app:testFullDebugUnitTest --tests "co.asssie.qrlibre.res.ResourceStringsTest"`
Expected: FAIL (missing in en/zh).

- [ ] **Step 2: Add translations**

In `values-en/strings.xml`:

```xml
<string name="hero_speaker_searching_peer">Looking for %1$s…</string>
```

In `values-zh/strings.xml`:

```xml
<string name="hero_speaker_searching_peer">正在寻找 %1$s…</string>
```

Run the same test; expected: PASS.

- [ ] **Step 3: Add `SpeakerStatusChip` and rewrite `SpeakerHero` in `HistoryScreen.kt`**

`SpeakerStatusChip(connected: Boolean, text: String)`:

- `Row` with `clip(RoundedCornerShape(50))`, background `QrLibreColors.LimeSoft` when `connected` else `QrLibreColors.Elevated`, padding 12 dp horizontal / 6 dp vertical, centered vertically.
- 8 dp circle dot: `QrLibreColors.Green` when connected else `QrLibreColors.Muted`.
- 8 dp spacer, then text in `labelMedium`, color `QrLibreColors.OnLimeSoft` when connected else `MaterialTheme.colorScheme.onSurfaceVariant`.

`SpeakerHero` status text:

- `CONNECTED`: `hero_speaker_linked` with peer name, or `pairing_speaker_link_connected` when the name is blank.
- `CONNECTING`, `DISCONNECTED`, `IDLE` with a peer name: `hero_speaker_searching_peer` with the name.
- `IDLE` without a peer name: `hero_speaker_unpaired`.
- `CONNECTING`, `DISCONNECTED` without a peer name: `hero_speaker_searching`.

`SpeakerHero` body (same card shape, `topTabs` first):

1. `SpeakerStatusChip(connected = connection == SpeakerConnection.CONNECTED, text = statusText)`.
2. Row: `history_label_today` in `titleSmall` / `QrLibreColors.Muted`, spacer weight, eye `IconButton` 48 dp with `hero_hide_balance` / `hero_show_balance` description and `ic_eye` / `ic_eye_off`.
3. Amount: `heroAmountText(todayTotal, hideBalance)` or `"—"` when null, style `displayMedium.copy(fontSize = 44.sp, lineHeight = 48.sp, letterSpacing = (-1.5).sp)`, `maxLines = 1`.
4. `DetailsLink(onClick = onOpenDetails, expanded = detailsExpanded)`.

Delete the now-unused private `SpeakerLinkLine` in `HistoryScreen.kt`. Keep the rest of the params/signature and the caller unchanged.

- [ ] **Step 4: Verify tests and compile**

Run: `./gradlew --offline :app:testFullDebugUnitTest` and `./gradlew --offline assembleFullDebug assembleLiteDebug`
Expected: BUILD SUCCESSFUL, no test failures.

- [ ] **Step 5: Commit**

```bash
git add android/app/src/main/java/co/asssie/qrlibre/ui/HistoryScreen.kt android/app/src/main/res/values/strings.xml android/app/src/main/res/values-en/strings.xml android/app/src/main/res/values-zh/strings.xml
git commit -m "feat(ui): redesign speaker home hero"
```
