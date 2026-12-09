# Roadmap

## Milestone 0 - Research / compliance
- [x] Choose reference projects from public READMEs.
- [x] Clone, audit LICENSE and sources, run upstream tests on developer machine.
- [x] Confirm real notification payloads in Colombia using anonymized samples (Nequi Bre-B; Daviplata pendiente de muestras).

## Milestone 1 - Android-only MVP
- [x] NotificationListenerService and explicit onboarding.
- [x] Provider-specific parser fixtures, debit/credit classifier, dedupe (Nequi completo; otros bancos pendientes).
- [x] Offline SQLite (`CapturesDb`) history; TTS; display merchant's issued Bre-B QR.
- [ ] Tests: false positive rate, missing notifications, latency, device reboots.

## Milestone 2 - Rust sync backend (repositorio privado)
- [x] Authenticated device registration, HTTPS only, revocable credentials (`DeviceTokenStore`, `/v1/pair/*`).
- [x] PostgreSQL multi-tenant event store, audit log, idempotency keys (`qr-libre-backend`).
- [ ] Background sync, report reconciliation states without claiming bank verification (polling en `EmailWatchService` hecho; push y conciliación pendientes).

## Milestone 3 - Official confirmations
- [ ] Select contracted provider with sandbox and documented signatures.
- [ ] Provider adapters, signed webhooks, reference matching, retries/reversals.
- [ ] Preserve source provenance; never upgrade Android observation without official evidence.
