# Feature: push Fase 3 — app con FCM

## Objetivo

La app recibe el aviso del backend por **Firebase Cloud Messaging** (gratis, sin
app extra: Google Play Services mantiene la conexión y despierta QR Libre con la
app cerrada). Cuando llega el mensaje, la app consulta la API y anuncia el pago;
el poll de 5/15 s queda como respaldo. Reemplaza el camino UnifiedPush/ntfy.

## Specs

- **S1.** `com.google.gms.google-services` 4.6.0 + `firebase-bom:35.3.0` +
  `firebase-messaging`; `android/app/google-services.json` cubre **ambas**
  ediciones (`co.asssie.qrlibre` y `co.asssie.qrlibre.lite`).
- **S2.** `QrLibreMessagingService` (no exportado, acción
  `com.google.firebase.MESSAGING_EVENT`): `onNewToken` manda el token al backend
  (`PUT /v1/me/push`); `onMessageReceived` despierta `EmailWatchService`.
- **S3.** Al arrancar la vigilancia se pide el token actual
  (`FirebaseMessaging.token`) y se manda; sin dispositivo emparejado no se hace
  nada. Sin Play Services o sin Firebase configurado, falla en silencio y el
  poll sigue.
- **S4.** El mensaje es **data-only sin contenido**: la app siempre lee el pago
  por la API autenticada.
- **S5.** El cuerpo del endpoint (`{token}`, 16–4096 chars, charset seguro) tiene
  test unitario.
- **S6.** Si el sistema rechaza el arranque en segundo plano, el poll de respaldo
  cubre el aviso.

## Tasks

- **T1.** Gradle + manifiesto (plugin, BOM, servicio FCM). — done
- **T2.** `push/PushRegistration.kt` y `push/QrLibreMessagingService.kt`. — done
- **T3.** `BackendClient.registerPush(token, pushToken)` + `pushTokenBody`. — done
- **T4.** Test del cuerpo y compilación de la edición full. — done
- **T5.** `google-services.json` de la edición **lite** y build de las dos. — pending
- **T6.** Prueba en el Samsung con la app cerrada (necesita el backend con la
  cuenta de servicio cargada). — pending

## Log

- **L1.** Primer intento: UnifiedPush (#207). El usuario frenó por el costo de
  instalar la app de ntfy en cada celular y eligió FCM.
- **L2.** Migración a FCM en la app: depende de `google-services.json`. El de la
  edición full ya está (`qr-libre-18ffd`, paquete `co.asssie.qrlibre`); falta el
  de `co.asssie.qrlibre.lite` para que `processLiteDebugGoogleServices` no falle.
