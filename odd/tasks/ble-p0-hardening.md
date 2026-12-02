# BLE P0 hardening: encrypted, minimal, replay-safe frames

Branch: `fix/p0-ble-hardening` (from `origin/main`)
Status: in progress. TDD ON. User authorized the P0 fixes on 2026-12-02.

## Why

The capture -> speaker/display link sent the full notification `title` and
`body` as plaintext JSON with an HMAC. That protected authenticity but not
confidentiality, and the speaker accepted any subscriber without bonding.
The speaker also read the whole body of every selected notification instead of
announcing only recognised credits.

This change closes the confidentiality, replay and content-exposure gaps that
could turn a beta utility into a real incident at a merchant's counter.

## Scope

- The wire carries only: `id`, `app`, `epoch_ms`, `verdict`, `amount_minor`,
  `counter`. No `title`, no `body`, no raw notification text.
- Frames are AES-128-GCM with a key derived from the pairing secret through
  HKDF-SHA256. The AEAD tag replaces the old HMAC; `v1:` plaintext frames are
  rejected.
- A persistent monotonic counter is added to every frame. The speaker stores
  the last accepted counter per peer and drops stale or replayed frames.
- The speaker announces only frames with a parsed positive amount, using the
  same "payment notice, N pesos" sentence as the local mode. It never reads a
  notification body.
- The spoken/local copy no longer says "Pago recibido"; it says "Aviso de pago".
- The in-app privacy copy discloses that only the amount leaves the phone over
  Bluetooth to the paired second device, encrypted.
- README, pairing contract and ESP32 contract are updated to the new wire.
- Release note: this wire is incompatible with 0.5.1. The next release must be
  0.6.0 (versionCode 7) and both phones must be updated and re-paired. This
  branch does not bump the build version; the release commit does.

## Non-goals (follow-up)

- Mandatory LE bonding / address pinning for subscribers. AES-GCM already
  removes passive confidentiality exposure; bonding and address pinning need
  two-phone validation.
- Rotating the pairing secret from a dedicated UI action. Unpairing still
  clears the peer; a rotation flow needs its own UX pass.
- Encrypting the local Room database and redacting the JSON export.

## Tasks

- [x] Define `CaptureFrame` and encode/decode the minimal wire JSON.
- [x] Add HKDF-SHA256 + AES-GCM seal/open with tests, including a RFC 5869
      vector, tamper rejection, wrong-key rejection and nonce uniqueness.
- [x] Add `FrameCounter` policy and persist `next`/`last accepted` counters.
- [x] Update `CaptureBroadcaster` to seal a minimal frame with the next counter.
- [x] Update `CaptureReceiver` to open the frame, accept the counter once, and
      expose a `CaptureFrame` (never plaintext notification text).
- [x] Add `speakerAnnouncement` and wire it into `SpeakerService`; remove the
      body-reading path from speaker mode.
- [x] Change `speech_payment_received` in es/en/zh and update fixtures/tests.
- [x] Update privacy strings, README, pairing task and ESP32 contract.
- [x] Run `./gradlew testDebugUnitTest` and report the exact result.

## Acceptance

- A captured frame no longer contains `title` or `body`, on the wire or in the
  speaker UI/state.
- A frame sealed with one secret cannot be opened with another; a modified
  ciphertext, nonce or tag returns null and is counted as dropped.
- The same frame cannot be accepted twice: the second delivery is dropped.
- Speaker mode stays silent for a frame with `amount_minor = null` (debits,
  marketing, unknown notices) and speaks only "Aviso de pago, N pesos".
- Local mode still announces only Nequi Bre-B credits and keeps its history.
- The app still declares no `INTERNET` permission.
- Existing unit tests pass; new crypto/counter/announcement tests cover the
  behaviour above.

## Verification (2026-12-02)

- `ANDROID_HOME=/Users/erik/Library/Android/sdk ./gradlew --no-daemon testDebugUnitTest assembleDebug`
  → `BUILD SUCCESSFUL`; 323 tests, 0 failures, 0 errors, 0 skipped.
- `aapt2 dump permissions app-debug.apk` → the documented permission set;
  `android.permission.INTERNET` is absent.
- Two-phone BLE test on hardware: pending. The unit surface covers the wire,
  the crypto, the counter and the speaker gate; Bluetooth itself still needs a
  real capture phone + speaker/display pass.

## Residual risk after this change

- Any BLE central can still connect and fill one of the three subscriber slots.
  It receives only AES-GCM ciphertext and cannot read or forge it without the
  pairing secret, but it can deny the real speaker a slot. Mandatory LE bonding
  or a subscribe handshake is the next hardening step.
- The pairing QR is still the trust anchor. It rotates on unpair, but a QR
  photographed during the pairing window can authorise a peer until the owner
  unpairs. Address pinning plus a short pairing window is the follow-up.
- The local Room database and the JSON export still contain the full stored
  notices; they are local-only and were not part of this P0.

