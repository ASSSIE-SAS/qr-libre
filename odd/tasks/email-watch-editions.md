# Email watch and the lite/full editions

Objective: announce email payments by voice without reading notifications, and ship two editions — full (capture phone) and lite (email only, no sensitive access). Branch `feat/email-watch-editions`. Delivery: ask-on-risk. Test runner: `./gradlew test assembleDebug` in `android/`.

## Specs

- **S1** — When the backend already has a payment that arrived by email, the phone announces it out loud, like the local notification does today. Quote: «cuando se detecte el pago por correo se envia la notificacion a la app para que nos avise asi como esta ahora con la notificacion que avise el pago».
- **S2** — Two variants: full and lite. Quote: «si las dos variantes».
- **S3** — The lite edition does not declare `NotificationListenerService` nor any notification access, so the sensitive-access warning does not appear for it.
- **S4** — The app never uploads notification text; an email is an observation, not a bank confirmation. The existing copy stays honest: the watch polls every 5 s while the phone charges and every 15 s on battery.
- **S8** — The lite first run is a three-page onboarding (Siguiente, Siguiente) that ends on the email pairing; the setup screen shows one short line and leaves the detail under “Cómo funciona”, and it does not list the email payments (they live in Historial). Quote: «en la lite quita Validacion refozada texto muy largo mejor dejar un tooltip ... deberia verse como un onbonrdin que uno le de sigueinte sigueinte».
- **S6** — In the lite edition, Inicio is the money panel (today's total and the email watch state), not the history list. The payments list lives in Historial, and the sync, the connection and the watch toggle live in Ajustes. Quote: «mejorar el home asi como estaba en la otra version con el panel ... no el home aparece el historial y debe estar en la parte de historial y mas bien la sincronizacion y el conectado este en configuracion».
- **S7** — The email watch keeps working with the app closed: a foreground service survives the UI being closed, the watch restarts when the owner opens the app, and a boot receiver brings it back after a reboot when the preference is on. Quote: «si la app esta cerrada debe wseguir funcionado es la idea».
- **S9** — The OTP screen tells a returning merchant that the code recovers their payments and reminds them to check Spam or Promotions; the resend button respects the 60 s cooldown. Quote: «me envio el OTP pero nunca llego ... seria como bienvenido de vuelta».
- **S10** — The Validation screen shows the merchant's ingest address with a copy action, loaded from the backend with the paired token; the address is never served to anonymous or admin callers. Quote: «de donde saco la direccion de ingesta».
- **S11** — The lite onboarding shows “Paso X de 3”, a back action and a hint about the ingest address; Validación separates status, watch, ingest address and danger actions, shows “Paso 1 de 2”/“2 de 2” while unpaired, and keeps the address in monospace with a copy action. Quote: «ACTULIZA EL ONBORDING MEJOA LA UX UI DE VALIDACION REFORZADA».
- **S5** — Issue-first and green CI; the published 0.7.0 is not overwritten until the 0.8.0 release.

## Tasks

- **T1** — `EmailWatchService` + `EmailWatchSetting` + toggle in Validation. Linked: S1. Route: inline. Commit `bdd00d9`. Done: the service polls `/v1/observations`, speaks new payments and mirrors Nequi into the local history.
- **T2** — Flavors `full`/`lite`, lite manifest without the listener, lite UI (Inicio = Validación, gear to Settings, hidden Apps/Pairing/Display/Announce). Linked: S2, S3. Route: inline. Commit `afbf5ea`.
- **T3** — CI audits both editions, asserts the lite boundary, and the release audit checks the edition; README/CONTRIBUTING and the sync copy corrected. Linked: S2, S3, S4, S5. Commits `f454d41`, `eba8449`, `fc92397`. Done.
- **T4** — Build the signed lite APK, install it on the Xiaomi, confirm Inicio=Validación, no listener, voice and history. Linked: S1, S2, S3. Done on the emulator: package `co.asssie.qrlibre.lite`, Inicio=Validación, no listener, pairing, watch enabled, history row `$7.777` and TTS synthesis observed. Pending on the Xiaomi: MIUI blocks new-package ADB installs (`INSTALL_FAILED_USER_RESTRICTED`); the signed lite APK is on the phone in `Download/qr-libre-lite.apk` for a manual install.
- **T5** — Privacy policy and site: OTP by email, watch, two editions. Linked: S4. Pending.
- **T6** — Publish `v0.8.0-android` (full) and `v0.8.0-lite-android` (lite) with the audit, update the site downloads and the ASUS version variables. Linked: S5. Pending.

## Log

- **L1** — «quiero que probemos el flujo asi cuando se detecte el pago por correo se envia la notificacion a la app para que nos avise asi como esta ahora con la notificacion que avise el pago».
- **L2** — «si escuche».
- **L3** — «si las dos variantes».
- **E1** — 0.8.0 full installed on the Xiaomi `ace242eb`, paired with an operator code; test payments $1.234 and $4.321 appeared and the user heard the announcement. The phone TTS engine was `null`; set to `com.google.android.tts` / `es-US`.
- **E3** — Lite validated on the `qrlibre` emulator (Android 15): Settings hides Apps/Pairing/Display/Announce, the watch mirrored `Nequi $7.777` into History, `last_seq` advanced and Google TTS synthesized the line.
- **E2** — `./gradlew test assembleDebug` green for both flavors; `aapt2` confirms the lite APK has no `QrLibreNotificationListener` and the full keeps it. Package names are `co.asssie.qrlibre` and `co.asssie.qrlibre.lite`.
- **E4** — Independent verifier found two CI blockers (`| head -1` under `-o pipefail` exits 141) and flagged the fresh-install cursor flood. Fixed in `eba8449` (capture badging once; prime the cursor; `occurredAt` timestamps) and `fc92397` (drain every history page before priming ends, with `EmailWatchCursorTest`). Recheck: both blockers PASS under `bash --noprofile --norc -eo pipefail`.
- **L4** — «si y mejoar el home asi como estaba en la otra version con el panel paneas se sincronice no el home aparece el historial y debe estar en la parte de historial y nas bien la sicronicacion y el conectado este en configuracion».
- **E5** — Lite Home rebuilt as the panel: `HistoryScreen` with `emailOnly`, no listener setup cards, `ActiveSummary` shows "Anunciando pagos por correo" and today's total; `ValidationScreen` stays only behind Ajustes. Verified on the Xiaomi: Home panel `$ 5.555`/1 pago, Historial lists the row, Ajustes shows "Validación reforzada / Conectado".
- **L5** — «si la app esta cerrada debe wseguir funcionado es la idea».
- **E6** — Closed-app verified on the Xiaomi: after wiping the app from recents the service kept polling, a new `Nequi $2.222` was spoken (TTS synthesis in logcat) and stored in Historial. Found and fixed a real gap: after a reinstall the preference stayed on but the service was stopped; `MainActivity` now asks again on foregrounding and `EmailWatchBootReceiver` restores it on boot. Poll is 5 s while charging, 15 s on battery (`EmailWatchPollTest`).
- **L6** — «en la lite quita VAlidacion refozada texto muy largo mejor dejar un tooltip aparecen pagos de nequi en el home no es viable como funciona no se ve bien deberia verse como un onbonrdin que uno le de sigueinte sigueinte».
- **E7** — Lite onboarding verified on the Xiaomi: three pages (value, link, watch) with Siguiente/Siguiente, then Home; it does not reappear. Validation screen shows the one-line intro, no payment list, and the long detail behind “Cómo funciona”. Updating the app by `adb install -r` kept the captured history (`firstInstallTime` unchanged, row `$3.333` present).
- **E8** — Full clean run on the Xiaomi after `pm clear`: onboarding (3 pages) → “Conectar con mi correo” → operator code → Conectado; back returns Home (not Settings); toggle on; `Nequi $7.777` and, with the app swiped from recents, `Nequi $8.888` were spoken (~4 s each, TTS log) and the panel read `$ 16.665` in 2 pagos. The stale APK in `Download/qr-libre-lite.apk` had replaced the build; it is refreshed and every install now uses the current file.
- **L7** — «VI UN CASO DESISTALE Y COLVI ABRIR LA APP ME ENVIO EL OTP PERO NUNCA LLEGO YO CREO QUE ES PQ YA ESTA DE ALTA EL COMERCIA EN ESE CASO SERIA COMO BIENVENIDO DE VUELTA NOSE QUE ES LO MAS SEGURO» y «ME LELGO EL DE PRUEBA QUE ENVIASTE A SI Y LOS OTROS SI LELGARON A SPAM DEBE SER POR EL HTML CASI SIEMPRE ES ESO REVISA BIEN».
- **E9** — Cause verified: the OTP email was text-only (no HTML) and the domain has no DMARC; Resend is verified and the probe reported `delivered`. Backend branch `fix/pairing-email-html` (PR #37) sends multipart text+HTML. App copy added: returning-merchant line and Spam hint on the code screen.
- **L8** — «PROCEDE CON EL CAMIBO AUTOMATICO PARA EL REENVIO QUE NECESITAMOS Y DE DONDE SACO LA DIRECCION DE INGESTA».
- **E10** — Backend #39 deployed: `/internal/ingest` relays Gmail's forwarding confirmation to the merchant email, and `GET /v1/me/ingest` returns the address to a device token. App shows the address with a copy button (verified on the Xiaomi).
- **L9** — «ACTULIZA EL ONBORDING MEJOA LA UX UI DE VALIDACION REFORZADA».
- **E11** — Verified on the Xiaomi after `pm clear`: onboarding with Paso 1/2/3, Volver, ingest hint; Validación with “Paso 1 de 2”, welcome-back line, then the split cards (status, watch, ingest address with copy, danger actions). Re-paired with an operator code and the watch left on.
- **D1** — The 0.7.0 published release is untouched; the new editions ship as 0.8.0. The release audit now expects exactly one APK per release, so full and lite get separate tags.
