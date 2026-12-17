# Sincronización de totales e historial del parlante — plan de implementación

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Al emparejar, el parlante recibe del capturador los créditos verificados recientes (monto, hora y app, nunca texto) y muestra los totales en Inicio/Cuentas y el historial en Historial; en Cuentas el parlante dice que las cuentas se ven en el celular principal.

**Architecture:** Frames autenticados `v2:` extendidos con `backfill`/`uid`, pedido de sync `sync1:` del parlante y cola serializada en el capturador; libro `SpeakerCreditStore` deduplicado por `uid`; Historial y Cuentas con rama `SPEAKER`.

**Tech Stack:** Kotlin, Jetpack Compose, Bluetooth GATT, JUnit 4. Sin dependencias nuevas.

**Spec:** `docs/superpowers/specs/2026-12-17-speaker-history-sync-design.md`

## Global Constraints

- Sin dependencias nuevas.
- Privacidad: `title`/`body` nunca cruzan Bluetooth; solo monto, app, paquete, hora, veredicto, contador, `backfill`, `uid`.
- El contador se asigna al enviar (desencolar), nunca al encolar; los frames en vivo tienen prioridad sobre el backfill; backfill con pausa ~40 ms.
- Dedupe por `uid` (`n:<id>`, `e:<observation_seq>`, `m:<id>:<epoch>`, respaldo `x:<id>:<epoch>:<amount>`).
- Strings es/en/zh con los mismos placeholders (`ResourceStringsTest`).
- Tests desde `android/`: `./gradlew --offline :app:testFullDebugUnitTest`.

## Review Focus

- Reconectar no debe duplicar totales ni filas de historial, ni anunciar pagos viejos en voz alta.
- Un capturador viejo (sin `backfill`/`uid`) debe seguir funcionando igual; un parlante viejo no recibe backfill.
- Un crédito de correo en vivo y su fila de backfill deben compartir `uid` (`e:<observation_seq>`) y no contarse dos veces.
- `SpeakerTotalStore` no debe duplicar una entrada vieja con mismo (`epochMs`, `amountMinor`) al llegar el primer backfill.
- En el parlante, Historial vacío muestra `history_speaker_empty` y Cuentas muestra la nota del celular principal, sin grilla de cuentas.

---

### Task 1: Campos `backfill`/`uid` del frame y pedido de sync

**Files:**
- Modify: `android/app/src/main/java/co/asssie/qrlibre/pairing/CaptureMessage.kt`
- Modify: `android/app/src/main/java/co/asssie/qrlibre/pairing/CapturePayloadParser.kt`
- Modify: `android/app/src/main/java/co/asssie/qrlibre/pairing/FrameCrypto.kt`
- Test: `android/app/src/test/java/co/asssie/qrlibre/pairing/CaptureFrameTest.kt`
- Test: `android/app/src/test/java/co/asssie/qrlibre/pairing/CapturePayloadParserTest.kt`
- Test: `android/app/src/test/java/co/asssie/qrlibre/pairing/FrameCryptoTest.kt`

**Interfaces:**
- Produces: `CaptureFrame(..., backfill: Boolean = false, uid: String = "")`; `encodeCaptureFrame` agrega `,"backfill":true|false,"uid":"..."` al final; `decodeCaptureFrame` lee ausentes como `false`/`""`; `sealSyncRequest(secret: ByteArray): String`; `isSyncRequest(raw: String, secret: ByteArray): Boolean`; constante `SYNC_PREFIX = "sync1:"`.
- Consumes: `sealText`/`openText` (privados en `FrameCrypto.kt`).

- [ ] **Step 1: Update failing tests** (en `CaptureFrameTest` y `CapturePayloadParserTest` las expectativas de `known`/`encodeEscapesStringsLikeTheExportBuilder` y `encodeKeepsTheWireKeyOrderStable` incluyen `"backfill":false,"uid":""`; agregar `decodeAcceptsMissingBackfillAndUidAsDefaults` usando el JSON viejo sin esas claves, y `roundTripsBackfillAndUid` con `backfill = true, uid = "e:42"`). En `FrameCryptoTest` agregar `syncRequestRoundTripsAndRejectsOtherSecretOrGarbage`:

```kotlin
@Test fun syncRequestRoundTripsAndRejectsOtherSecretOrGarbage() {
    val request = sealSyncRequest(secret)
    assertTrue(request.startsWith("sync1:"))
    assertTrue(isSyncRequest(request, secret))
    assertFalse(isSyncRequest(request, otherSecret))
    assertFalse(isSyncRequest("sync1:garbage", secret))
    assertFalse(isSyncRequest("", secret))
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `./gradlew --offline :app:testFullDebugUnitTest --tests "co.asssie.qrlibre.pairing.*"`
Expected: FAIL (unresolved `backfill`/`uid`/`sealSyncRequest`).

- [ ] **Step 3: Implement** in `CaptureMessage.kt`, `CapturePayloadParser.kt`, `FrameCrypto.kt` per the Interfaces block. In `FrameCrypto.kt`:

```kotlin
internal const val SYNC_PREFIX = "sync1:"
fun sealSyncRequest(secret: ByteArray): String = sealText("{\"sync\":1}", secret, SYNC_PREFIX)
fun isSyncRequest(raw: String, secret: ByteArray): Boolean = openText(raw, secret, SYNC_PREFIX) != null
```

In `CapturePayloadParser.kt` parse `backfill` as `Flag` (null/absent = false, wrong type = null frame) and `uid` as `Text` (null/absent = `""`, wrong type = null frame). In `encodeCaptureFrame` append the two keys in that order.

- [ ] **Step 4: Run tests to verify they pass**

Run: `./gradlew --offline :app:testFullDebugUnitTest --tests "co.asssie.qrlibre.pairing.*"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add android/app/src/main/java/co/asssie/qrlibre/pairing/CaptureMessage.kt android/app/src/main/java/co/asssie/qrlibre/pairing/CapturePayloadParser.kt android/app/src/main/java/co/asssie/qrlibre/pairing/FrameCrypto.kt android/app/src/test/java/co/asssie/qrlibre/pairing/CaptureFrameTest.kt android/app/src/test/java/co/asssie/qrlibre/pairing/CapturePayloadParserTest.kt android/app/src/test/java/co/asssie/qrlibre/pairing/FrameCryptoTest.kt
git commit -m "feat(pairing): add backfill uid and sync request to frames"
```

---

### Task 2: `observationSeq` en `Capture`, selección pura de créditos a sincronizar

**Files:**
- Modify: `android/app/src/main/java/co/asssie/qrlibre/domain/Capture.kt`
- Modify: `android/app/src/main/java/co/asssie/qrlibre/data/persistence/CapturesDb.kt`
- Modify: `android/app/src/main/java/co/asssie/qrlibre/pairing/CaptureMessage.kt` (agregar `source: CaptureSource = CaptureSource.NOTIFICATION`)
- Modify: `android/app/src/main/java/co/asssie/qrlibre/email/EmailAnnouncementRoute.kt` (`source = CaptureSource.EMAIL`)
- Create: `android/app/src/main/java/co/asssie/qrlibre/domain/CreditSelection.kt`
- Modify: `android/app/src/main/java/co/asssie/qrlibre/ui/HistoryPresentation.kt` y `HistoryScreen.kt` (mover `creditNotices` y `dedupeCrossChannelCredits` a `domain/CreditSelection.kt` y dejar imports)
- Test: Create `android/app/src/test/java/co/asssie/qrlibre/domain/SyncCreditsTest.kt`
- Test: existing `CreditNoticesTest`, `HistoryTotalsTest`, `CapturesDbSchemaTest`/`CapturesDbUpgradeTest` (ajustar imports/columnas si hace falta).

**Interfaces:**
- Produces:
  - `Capture(..., observationSeq: Long? = null)`; `CAPTURE_COLUMNS` suma `"observation_seq"` al final (índice 9) y `toCapture` lo mapea.
  - `CaptureMessage(..., source: CaptureSource = CaptureSource.NOTIFICATION)`.
  - En `domain/CreditSelection.kt` (package `co.asssie.qrlibre.domain`):
    - `fun creditNotices(captures: List<Capture>, classify: (Capture) -> NoticeKind): List<Capture>` (movida tal cual).
    - `fun dedupeCrossChannelCredits(credits: List<Capture>, amountOf: (Capture) -> Long?, windowMs: Long = AnnouncementGate.WINDOW_MS): List<Capture>` (movida tal cual).
    - `data class SyncCredit(val frameId: Long, val uid: String, val app: String, val pkg: String, val epochMs: Long, val amountMinor: Long)`.
    - `internal fun syncUid(capture: Capture): String` = `"e:<observationSeq>"` si `source == EMAIL && observationSeq != null`, `"m:<id>:<epochMs>"` si `source == EMAIL`, si no `"n:<id>"`.
    - `internal fun syncFrameId(capture: Capture): Long` = `observationSeq` si `source == EMAIL && observationSeq != null`, si no `id`.
    - `fun syncCredits(captures: List<Capture>, nowMs: Long, windowMs: Long = 30L * 24 * 60 * 60 * 1000, limit: Int = 200): List<SyncCredit>`.
  - `SyncCredits.kt` no crea archivo si todo vive en `domain/CreditSelection.kt`.

- [ ] **Step 1: Write failing tests** en `SyncCreditsTest`:

```kotlin
package co.asssie.qrlibre.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncCreditsTest {
    private fun capture(
        id: Long,
        pkg: String,
        app: String,
        title: String,
        body: String,
        epochMs: Long,
        verified: Boolean = true,
        source: CaptureSource = CaptureSource.NOTIFICATION,
        observationSeq: Long? = null,
    ) = Capture(id, pkg, app, title, body, epochMs, null, source, verified, observationSeq)

    @Test fun keepsOnlyVerifiedCreditsWithCanonicalUid() {
        val now = 1_797_000_000_000L
        val rows = listOf(
            capture(1, "com.nequi.MobileApp", "Nequi", "Te enviaron plata por Bre-B", "Recibiste $ 5.000", now - 1_000),
            capture(2, "com.nequi.MobileApp", "Nequi", "Envío de plata exitoso", "Enviaste $ 5.000", now - 2_000),
            capture(3, "com.other", "Otra", "Te enviaron plata por Bre-B", "Recibiste $ 5.000", now - 3_000, verified = false),
            capture(4, "co.asssie.qrlibre.email", "Bancolombia", "Bancolombia", "Recibiste $ 7.000", now - 4_000, source = CaptureSource.EMAIL, observationSeq = 42L),
        )
        val credits = syncCredits(rows, nowMs = now)
        assertEquals(listOf("e:42" to 42L, "n:1" to 1L), credits.map { it.uid to it.frameId }.sortedBy { it.first })
    }

    @Test fun dedupesNotificationAndEmailPairAndRespectsWindowOrderAndLimit() {
        val now = 1_797_000_000_000L
        val day = 24L * 60 * 60 * 1000
        val pair = listOf(
            capture(10, "com.nequi.MobileApp", "Nequi", "Te enviaron plata por Bre-B", "Recibiste $ 5.000", now - 10 * day),
            capture(11, "co.asssie.qrlibre.email", "Bancolombia", "Bancolombia", "Recibiste $ 5.000", now - 10 * day - 5_000, source = CaptureSource.EMAIL, observationSeq = 7L),
            capture(12, "com.nequi.MobileApp", "Nequi", "Te enviaron plata por Bre-B", "Recibiste $ 9.000", now - 40 * day),
        )
        val credits = syncCredits(pair, nowMs = now)
        assertEquals(1, credits.size)
        assertTrue(credits.single().uid.startsWith("e:") || credits.single().uid.startsWith("n:"))
        assertEquals(7L * 100_000L, credits.single().amountMinor)
        // limit takes newest in ascending order
        val many = (1..5).map { i ->
            capture(i.toLong(), "com.nequi.MobileApp", "Nequi", "Te enviaron plata por Bre-B", "Recibiste $ ${i * 1000}", now - (500 - i) * 60_000L)
        }
        assertEquals(listOf(4L, 5L), syncCredits(many, nowMs = now, limit = 2).map { it.frameId })
    }
}
```

Adjust amounts/format to real parser expectations when implementing (use amounts the parser recognizes; e.g. "$ 5.000" → 500_000). The test asserts the rule: only verified credits, excludes debits/unverified, dedupes notification+email, 30-day window, chronological order, cap to newest.

- [ ] **Step 2: Run tests to verify they fail**

Run: `./gradlew --offline :app:testFullDebugUnitTest --tests "co.asssie.qrlibre.domain.SyncCreditsTest"`
Expected: FAIL (unresolved `syncCredits`/`observationSeq`).

- [ ] **Step 3: Implement** the model/DB/message changes and move `creditNotices`/`dedupeCrossChannelCredits` to `domain/CreditSelection.kt`; implement `syncCredits` as:
  - filter rows `epochMs` within `[nowMs - windowMs, nowMs]`;
  - `creditNotices(rows) { classifyNotice(it.packageName, it.title, it.body) }`, filter `verified`;
  - `dedupeCrossChannelCredits(credits) { parsePaymentNotice(it.packageName, it.title, it.body)?.amountMinor }`;
  - mapNotNull with amount > 0, `SyncCredit(syncFrameId, syncUid, app, packageName, epochMs, amount)`;
  - `sortedBy { it.epochMs }.takeLast(limit)`.
  Update imports in `HistoryPresentation.kt`, `HistoryScreen.kt`, tests (`CreditNoticesTest`, `HistoryTotalsTest`).

- [ ] **Step 4: Run tests to verify they pass**

Run: `./gradlew --offline :app:testFullDebugUnitTest --tests "co.asssie.qrlibre.domain.SyncCreditsTest" --tests "co.asssie.qrlibre.ui.CreditNoticesTest" --tests "co.asssie.qrlibre.ui.HistoryTotalsTest"` y luego `:app:testFullDebugUnitTest`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add android/app/src/main/java/co/asssie/qrlibre/domain/Capture.kt android/app/src/main/java/co/asssie/qrlibre/domain/CreditSelection.kt android/app/src/main/java/co/asssie/qrlibre/data/persistence/CapturesDb.kt android/app/src/main/java/co/asssie/qrlibre/pairing/CaptureMessage.kt android/app/src/main/java/co/asssie/qrlibre/email/EmailAnnouncementRoute.kt android/app/src/main/java/co/asssie/qrlibre/ui/HistoryPresentation.kt android/app/src/main/java/co/asssie/qrlibre/ui/HistoryScreen.kt android/app/src/test/java/co/asssie/qrlibre/domain/SyncCreditsTest.kt android/app/src/test/java/co/asssie/qrlibre/ui/CreditNoticesTest.kt android/app/src/test/java/co/asssie/qrlibre/ui/HistoryTotalsTest.kt
git commit -m "feat(pairing): select verified credits for speaker sync"
```

---

### Task 3: Libro del parlante, cola de envío, backfill y dedupe

**Files:**
- Create: `android/app/src/main/java/co/asssie/qrlibre/data/preferences/SpeakerCreditStore.kt`
- Modify: `android/app/src/main/java/co/asssie/qrlibre/data/preferences/SpeakerTotalStore.kt`
- Modify: `android/app/src/main/java/co/asssie/qrlibre/bluetooth/CaptureBroadcaster.kt`
- Modify: `android/app/src/main/java/co/asssie/qrlibre/bluetooth/CaptureReceiver.kt`
- Modify: `android/app/src/main/java/co/asssie/qrlibre/ui/PairingScreen.kt` (limpiar `SpeakerCreditStore` junto a `SpeakerTotalStore`)
- Modify: `android/app/src/test/java/co/asssie/qrlibre/data/SpeakerTotalsTest.kt`
- Test: Create `android/app/src/test/java/co/asssie/qrlibre/data/SpeakerCreditStoreTest.kt`

**Interfaces:**
- Produces:
  - `SpeakerCreditStore.kt`:
    - `data class SpeakerCredit(val uid: String, val app: String, val pkg: String, val epochMs: Long, val amountMinor: Long)`
    - `internal fun encodeSpeakerCredits(entries: List<SpeakerCredit>): String`
    - `internal fun decodeSpeakerCredits(raw: String?): List<SpeakerCredit>`
    - `fun cryptoUid(frame: CaptureFrame): String` = `frame.uid.ifBlank { "x:${frame.id}:${frame.epochMs}:${frame.amountMinor ?: 0}" }` (pure, testeable)
    - `class SpeakerCreditStore(context)`: `entries(nowMs): List<SpeakerCredit>` (más nuevo primero, retención 30 días, cap 200), `record(credit, nowMs): Boolean` (false si `uid` repetido), `clear()`.
  - `SpeakerTotalStore`:
    - `internal fun mergeSpeakerTotals(entries: List<SpeakerTotalEntry>, epochMs: Long, amountMinor: Long): List<SpeakerTotalEntry>` (pura; no agrega si ya existe `(epochMs, amountMinor)`, ordena, respeta `MAX_ENTRIES`).
    - `RETENTION_MS = 31 días`; `record` usa `mergeSpeakerTotals`.
- Consumes: Task 1 `CaptureFrame.backfill/uid`, `sealSyncRequest`/`isSyncRequest`; Task 2 `syncCredits`, `SyncCredit`, `CaptureMessage.source`.

- [ ] **Step 1: Write failing tests**

En `SpeakerCreditStoreTest`:

```kotlin
package co.asssie.qrlibre.data

import co.asssie.qrlibre.data.preferences.SpeakerCredit
import co.asssie.qrlibre.data.preferences.cryptoUid
import co.asssie.qrlibre.data.preferences.decodeSpeakerCredits
import co.asssie.qrlibre.data.preferences.encodeSpeakerCredits
import co.asssie.qrlibre.pairing.CaptureFrame
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeakerCreditStoreTest {
    @Test fun codecRoundTripsEscapedAppAndUid() {
        val entries = listOf(
            SpeakerCredit("n:1", "Banco; Demo: Café ☕", "com.x", 1_000L, 500_000L),
            SpeakerCredit("e:42", "Bancolombia", "co.asssie.qrlibre.email", 2_000L, 700_000L),
        )
        assertEquals(entries, decodeSpeakerCredits(encodeSpeakerCredits(entries)))
        assertTrue(decodeSpeakerCredits(null).isEmpty())
        assertTrue(decodeSpeakerCredits("bad;:::").isEmpty())
    }

    @Test fun fallbackUidWhenOldSenderOmitsIt() {
        val frame = CaptureFrame(7, "Nequi", "com.nequi", true, 1_000L, "payment", 500_000L, 42)
        assertEquals("x:7:1000:500000", cryptoUid(frame))
        assertEquals("n:1", cryptoUid(frame.copy(uid = "n:1")))
    }
}
```

En `SpeakerTotalsTest` agregar:

```kotlin
@Test fun mergingTheSameLegacyEntryTwiceDoesNotDuplicateIt() {
    val base = listOf(SpeakerTotalEntry(epochMs = 1_000L, amountMinor = 20_000L))
    val merged = mergeSpeakerTotals(base, epochMs = 1_000L, amountMinor = 20_000L)
    assertEquals(base, merged)
    val added = mergeSpeakerTotals(base, epochMs = 2_000L, amountMinor = 20_000L)
    assertEquals(2, added.size)
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `./gradlew --offline :app:testFullDebugUnitTest --tests "co.asssie.qrlibre.data.SpeakerCreditStoreTest" --tests "co.asssie.qrlibre.data.SpeakerTotalsTest"`
Expected: FAIL (unresolved new APIs).

- [ ] **Step 3: Implement the stores** per Interfaces. Codec: entries separated by `;`, fields `uid:app:pkg:epochMs:amountMinor` with `java.net.URLEncoder.encode(..., "UTF-8")` / `URLDecoder.decode`; ignore malformed/blank-uid/non-positive entries. Cap 200; retention 30 días. `SpeakerTotalStore.record` delega en `mergeSpeakerTotals` y `RELENTION_MS = 31L * 24 * 60 * 60 * 1000`.

- [ ] **Step 4: Wire `CaptureReceiver`**

  - Add `private val credits = SpeakerCreditStore(appContext)`.
  - `handleFrame`, after `if (frame == null || !store.acceptFrameCounter(frame.counter)) { dropped++; return }`:
    - `val uid = cryptoUid(frame)`
    - if `amountMinor != null && amountMinor > 0`: `val recorded = runCatching { credits.record(SpeakerCredit(uid, frame.app, frame.pkg, frame.epochMs, amountMinor)) }.getOrDefault(false)`; if `!recorded` `return@synchronized`; `runCatching { totals.record(frame.epochMs, amountMinor) }`; `CaptureEvents.notifyChanged()`.
    - if `frame.backfill` `return@synchronized` (no `lastMessage`, no `_frames`, no voice).
    - else keep current `_state.update { it.copy(connection = CONNECTED, lastMessage = frame) }` + `_frames.tryEmit(frame)` (for non-credit frames too, preserving behavior).
  - In `onDescriptorWrite` with `GATT_SUCCESS` for `CLIENT_CONFIG_UUID`, after the success path, write the sealed sync request on the characteristic (store the characteristic from discovery in a field; on API 33+ `gatt.writeCharacteristic(characteristic, value, WRITE_TYPE_DEFAULT) == BluetoothStatusCodes.SUCCESS`, else deprecated `characteristic.value = value; gatt.writeCharacteristic(characteristic)`), using `activeSecret` and `sealSyncRequest`. Ignore write failure (no drop).
  - Clear `characteristic` on `dropLinkLocked`/`closeGattLocked`.

- [ ] **Step 5: Wire `CaptureBroadcaster`**

  - Add pending queue: `private data class PendingFrame(val id: Long, val uid: String, val app: String, val pkg: String, val providerVerified: Boolean, val epochMs: Long, val verdict: String?, val amountMinor: Long, val backfill: Boolean)`.
  - State: `private val outbound = ArrayDeque<Pair<BluetoothDevice?, PendingFrame>>()` where `device == null` means "all subscribers (live)"; `private val handler = Handler(Looper.getMainLooper())`; `private val drain = Runnable { drainLocked() }`; `private var drainingScheduled = false`.
  - `enqueueLocked(pair, front)` adds at front/back; `scheduleDrainLocked(delayMs)` uses `handler.postDelayed` guarded by a token/boolean so only one drain is pending. Live frames go to the front with delay 0 when the queue is not idle (so they preempt pending backfill); backfill items are added at the back.
  - `drainLocked()` runs one item at a time inside `synchronized(lock)`: pop first; if live (`device == null`), targets = current subscribers (excluding displays? keep current behavior: all subscribers, as `onCaptured` did) and notify all; if backfill, notify only its device if still in `subscribers`; allocate `counter = store.nextFrameCounter()` right before sealing; build `CaptureFrame(..., counter, backfill, uid)`, seal with `store.localPayload()?.secret`; notify; then schedule next drain: 0 ms for live item, `BACKFILL_INTERVAL_MS = 40L` for backfill item. If no items, clear scheduled flag.
  - `onCaptured(message)`: keep validation (role/payload/permissions/ensureServer/shouldSend/shouldBroadcast); build `PendingFrame` with `uid = if (message.source == CaptureSource.EMAIL) "e:${message.id}" else "n:${message.id}"` and amount = checkNotNull; if the queue is empty and nothing is scheduled, send synchronously (assign counter, seal, notify all) and return `sent > 0` as today; otherwise enqueue live at front with priority immediate, and return `subscribers.isNotEmpty()`.
  - `onCharacteristicWriteRequest`: after existing UUID check, read `raw = String(value ?: ByteArray(0), Charsets.UTF_8)`; if `payload != null && isSyncRequest(raw, payload.secret)`: ack success (existing path), then call `requestBackfillLocked(device)` (only if `subscribers.contains(device)` and role CAPTURE): start a background `Thread` that reads `CapturesDb.get(appContext).capturesBetween(now - 30d, now + 1)` and computes `syncCredits(rows, now)`; back on `handler.post` inside `synchronized(lock)`, if the device is still subscribed, enqueue each credit as a backfill `PendingFrame` for that device (in order) and schedule drain. Cancel on disconnect: in `onConnectionStateChange(STATE_DISCONNECTED)` remove queued items for that device (both backfill and any item targeted to it); clear/stop scheduled drain if empty.
  - `teardownLocked` clears `outbound` and cancels scheduled callbacks.
  - Note: backfill results from a DB read should be limited to the same sync window/limit constants from `CreditSelection` (`SYNC_WINDOW_MS`, `SYNC_LIMIT` made public constants in `domain/CreditSelection.kt`).

- [ ] **Step 6: Clear both ledgers on unpair/role change/clear**

In `PairingScreen.kt`, next to every `SpeakerTotalStore(context).clear()` add `SpeakerCreditStore(context).clear()` (unpair and role-change paths, and wherever the reset `SpeakerTotalStore` appears).

- [ ] **Step 7: Verify tests and compile**

Run: `./gradlew --offline :app:testFullDebugUnitTest` and `./gradlew --offline assembleFullDebug assembleLiteDebug`
Expected: BUILD SUCCESSFUL.

- [ ] **Step 8: Commit**

```bash
git add android/app/src/main/java/co/asssie/qrlibre/data/preferences/SpeakerCreditStore.kt android/app/src/main/java/co/asssie/qrlibre/data/preferences/SpeakerTotalStore.kt android/app/src/main/java/co/asssie/qrlibre/bluetooth/CaptureBroadcaster.kt android/app/src/main/java/co/asssie/qrlibre/bluetooth/CaptureReceiver.kt android/app/src/main/java/co/asssie/qrlibre/ui/PairingScreen.kt android/app/src/main/java/co/asssie/qrlibre/domain/CreditSelection.kt android/app/src/test/java/co/asssie/qrlibre/data/SpeakerCreditStoreTest.kt android/app/src/test/java/co/asssie/qrlibre/data/SpeakerTotalsTest.kt
git commit -m "feat(speaker): persist synced credits and backfill on connect"
```

---

### Task 4: Historial del parlante con créditos sincronizados

**Files:**
- Modify: `android/app/src/main/java/co/asssie/qrlibre/ui/HistoryScreen.kt`
- Modify: `android/app/src/main/java/co/asssie/qrlibre/ui/HistoryPresentation.kt`
- Modify: `android/app/src/main/res/values/strings.xml`, `values-en/strings.xml`, `values-zh/strings.xml`
- Test: Create/extend `android/app/src/test/java/co/asssie/qrlibre/ui/SpeakerHistoryFilterTest.kt`

**Interfaces:**
- Produces: `fun filterSpeakerCredits(credits: List<SpeakerCredit>, filter: HistoryFilter): List<SpeakerCredit>` (pure; matches app lowercase, `formatCop(amountMinor)` lowercase, date `dd/MM/yyyy`, time `HH:mm`); string `history_speaker_empty` es/en/zh. `SpeakerCreditRow(credit: SpeakerCredit, modifier: Modifier = Modifier)` privada.
- Consumes: `SpeakerCreditStore` (Task 3), `HistoryFilter`.

- [ ] **Step 1: Add failing test + string RED**

Test `SpeakerHistoryFilterTest`:

```kotlin
package co.asssie.qrlibre.ui

import co.asssie.qrlibre.data.preferences.SpeakerCredit
import org.junit.Assert.assertEquals
import org.junit.Test

class SpeakerHistoryFilterTest {
    private val credits = listOf(
        SpeakerCredit("n:1", "Nequi", "com.nequi", 1_797_000_000_000L, 500_000L),
        SpeakerCredit("e:2", "Bancolombia", "co.asssie.qrlibre.email", 1_797_000_060_000L, 700_000L),
    )

    @Test fun filtersByAppAndKeepsOrder() {
        assertEquals(listOf("n:1"), filterSpeakerCredits(credits, HistoryFilter(app = "nequi")).map { it.uid })
    }

    @Test fun filtersByAmountText() {
        assertEquals(listOf("e:2"), filterSpeakerCredits(credits, HistoryFilter(query = "7.000")).map { it.uid })
    }
}
```

Add `history_speaker_empty` to Spanish only first; run `ResourceStringsTest` expecting fail (missing en/zh), then add:
- es: `Todavía no hay pagos recibidos del otro teléfono.`
- en: `No payments from the other phone yet.`
- zh: `还没有收到另一部手机的付款。`
Run `ResourceStringsTest` → PASS.

- [ ] **Step 2: Run filter test to verify it fails**

Run: `./gradlew --offline :app:testFullDebugUnitTest --tests "co.asssie.qrlibre.ui.SpeakerHistoryFilterTest"`
Expected: FAIL (unresolved `filterSpeakerCredits`).

- [ ] **Step 3: Implement filter** in `HistoryPresentation.kt` (uses `formatCop` from `MoneyFormat.kt`; date/time with `SimpleDateFormat("HH:mm dd/MM/yyyy")` style like `HistoryFilter`). Include app, formatted amount, day `dd/MM/yyyy`, and time `HH:mm` in the searchable text.

- [ ] **Step 4: Rework `HistoryScreen` speaker branch**

  - Add `val speakerMode = role == DeviceRole.SPEAKER` and state `var speakerCredits by remember { mutableStateOf<List<SpeakerCredit>?>(null) }`.
  - In `LaunchedEffect(role, version, dayTick, dayStartHour, dayEndHour, speakerState.lastMessage?.counter)`: when `speakerMode` load `SpeakerCreditStore(context).entries(now)` (and totals from `SpeakerTotalStore` as today); set `speakerCredits`; `captures` can stay loaded from `db.recentCaptures()` for non-speaker only (keep code paths safe: for speaker set `captures = emptyList()` or skip DB read? keep totals logic and set captures from db only when `!speakerMode`).
  - `historyCredits`, `filtered`, `apps`, `todayCredits` for capture mode unchanged. For speaker:
    - `speakerFiltered = remember(speakerCredits, query, appFilter) { speakerCredits?.let { filterSpeakerCredits(it, HistoryFilter(query, appFilter.ifBlank { null })) } }`
    - `apps` from `speakerCredits` distinct by app sorted.
    - `hasItems = if (speakerMode) !speakerFiltered.isNullOrEmpty() else !filtered.isNullOrEmpty()`
    - `loading = if (speakerMode) speakerCredits == null else captures == null`
    - `presentation` uses `hasCaptures = if (speakerMode) !speakerCredits.isNullOrEmpty() else !todayCredits.isNullOrEmpty()`.
  - Header: `hasList = hasItems` (so search/count/trash appear when there are synced credits).
  - Count: `toolbarCount = if (speakerMode) speakerFiltered.orEmpty().size else filtered.orEmpty().size`.
  - List rendering in `if (loading) skeleton else if (showsPaymentCards(tab))`: if visible empty → `TabEmpty(stringResource(if (speakerMode) R.string.history_speaker_empty else if (query.isBlank() && appFilter.isBlank()) R.string.history_all_empty else R.string.history_search_empty))`; if speakerMode → `items(visible, key = { it.uid }) { SpeakerCreditRow(it) }` else existing `CaptureListRow`.
  - `SpeakerCreditRow`: `FlatCard` padding 16 dp, Row: monogram circle 36 dp `LimeSoft` with first uppercase letter; Column app (`titleMedium`), timestamp `HH:mm dd/MM` (`bodySmall` muted); right amount `heroAmountText(credit.amountMinor, hideBalance)` (`titleMedium`, `tnum` via `fontFeatureSettings = "tnum"`), no click.
  - Confirm clear dialog: for `speakerMode` clear `SpeakerCreditStore(context)` + `SpeakerTotalStore(context)` and `CaptureEvents.notifyChanged()` instead of `db` clear (keep capture path untouched).

- [ ] **Step 5: Verify tests and compile**

Run: `./gradlew --offline :app:testFullDebugUnitTest` and `./gradlew --offline assembleFullDebug assembleLiteDebug`
Expected: BUILD SUCCESSFUL.

- [ ] **Step 6: Commit**

```bash
git add android/app/src/main/java/co/asssie/qrlibre/ui/HistoryScreen.kt android/app/src/main/java/co/asssie/qrlibre/ui/HistoryPresentation.kt android/app/src/main/res/values/strings.xml android/app/src/main/res/values-en/strings.xml android/app/src/main/res/values-zh/strings.xml android/app/src/test/java/co/asssie/qrlibre/ui/SpeakerHistoryFilterTest.kt
git commit -m "feat(speaker): show synced payment history on the speaker phone"
```

---

### Task 5: Cuentas del parlante con nota del celular principal

**Files:**
- Modify: `android/app/src/main/java/co/asssie/qrlibre/ui/PortafolioScreen.kt`
- Modify: `android/app/src/main/res/values/strings.xml`, `values-en/strings.xml`, `values-zh/strings.xml`

**Interfaces:**
- Produces: strings `portfolio_speaker_title` / `portfolio_speaker_body` es/en/zh:
  - es: `Se ve en el celular principal` / `Las cuentas, las salidas y el 4×1000 se ven en el teléfono que captura. Este teléfono solo recibe los pagos.`
  - en: `See it on the main phone` / `Accounts, outflows and the 4×1000 are shown on the capturing phone. This phone only receives payments.`
  - zh: `在主手机上查看` / `账户、支出和 4×1000 在负责捕获的手机上查看。本手机只接收付款。`
- Consumes: `PortafolioHero`, `FlatCard`, `QrLibreColors`, `DeviceRole.SPEAKER`.

- [ ] **Step 1: Add strings to Spanish only → run `ResourceStringsTest` (expect FAIL) → add en/zh → run again (PASS).**

- [ ] **Step 2: Speaker branch in `PortafolioScreen`**

  - `val speakerRole = role == DeviceRole.SPEAKER`; in the load block, when `speakerRole`: `accounts = emptyList()`, `summary = null`, `debits = emptyList()`, `creditsByAccount = emptyMap()`, keep `monthCredits` from `SpeakerTotalStore` (do not call `store.ensureAccounts*`/`backfillDebits*` on speaker; skip `store.accounts()`/`summarize`).
  - `selectedAccount` only when `!speakerRole`.
  - Header/hero unchanged (hero with synced month credits).
  - Skip `lite-note`/`coverage-note` when `speakerRole`.
  - Replace the accounts grid/empty block: when `speakerRole` show one `FlatCard` with Row: 40 dp `LimeSoft` circle with `ic_portfolio` icon tinted `OnLimeSoft`; Column: `portfolio_speaker_title` (`titleMedium`) and `portfolio_speaker_body` (`bodyMedium`/`onSurfaceVariant`). Do not show account cards.

- [ ] **Step 3: Verify tests and compile**

Run: `./gradlew --offline :app:testFullDebugUnitTest` and `./gradlew --offline assembleFullDebug assembleLiteDebug`
Expected: BUILD SUCCESSFUL.

- [ ] **Step 4: Commit**

```bash
git add android/app/src/main/java/co/asssie/qrlibre/ui/PortafolioScreen.kt android/app/src/main/res/values/strings.xml android/app/src/main/res/values-en/strings.xml android/app/src/main/res/values-zh/strings.xml
git commit -m "feat(speaker): point Cuentas to the main phone on the speaker"
```
