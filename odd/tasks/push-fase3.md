# Feature: push Fase 3 — app (UnifiedPush)

## Objetivo

La app se registra como *connector* de UnifiedPush con el distributor (la app de
ntfy), manda su endpoint Web Push al backend (`PUT /v1/me/push`) y, cuando llega
un push **vacío**, consulta enseguida la API y anuncia el pago. El poll de 5/15 s
queda solo como respaldo. Plan en ASSSIE-SAS/qr-libre-backend#65 (decisión B).

## Specs

- **S1.** Dependencia `org.unifiedpush.android:connector:3.3.6` (Maven Central) y un
  `PushService` declarado en el manifiesto con la acción
  `org.unifiedpush.android.connector.PUSH_EVENT`, `exported="false"`.
- **S2.** Registro con el distributor usando la clave pública VAPID del backend
  (87 caracteres, base64url) cuando hay dispositivo emparejado y la vigilancia de
  correo está encendida. Sin distributor instalado no pasa nada: el poll sigue.
- **S3.** `onNewEndpoint` manda `{endpoint, keys:{p256dh, auth}}` a
  `PUT /v1/me/push` con el token de dispositivo. Una suscripción sin claves Web
  Push (distributor que no las da) no se registra.
- **S4.** `onMessage` despierta `EmailWatchService` (acción `ACTION_PUSH`) para un
  poll inmediato; si el servicio está detenido, se arranca; si el sistema rechaza
  el arranque en segundo plano, se ignora y el poll de respaldo cubre el aviso.
- **S5.** El push nunca trae contenido: la app siempre lee por la API autenticada.
- **S6.** El cuerpo de la suscripción (JSON, `https://` obligatorio) tiene test
  unitario; el resto se verifica compilando y en el teléfono.

## Tasks

- **T1.** Dependencia + servicio en el manifiesto. — pending
- **T2.** `push/QrLibrePushService.kt` (endpoint, mensaje, fallos) y
  `push/PushRegistration.kt`. — pending
- **T3.** `BackendClient.registerPush` + cuerpo testeable. — pending
- **T4.** `EmailWatchService`: canal de despertar, `ACTION_PUSH`, registro al
  arrancar. — pending
- **T5.** Tests unitarios del cuerpo y compilación (`assembleDebug`). — pending
- **T6.** Probar en el Samsung con ntfy instalado: pago por correo con la app
  cerrada suena sin esperar el poll. — pending

## Log

- **L1.** Pedido del usuario: "si procede" para arrancar la Fase 3 tras dejar ntfy
  (Fase 2) desplegado y a la espera del hostname de Cloudflare.
- **L2.** API del connector verificada en el código de `UnifiedPush/android-connector`
  (`PushService`, `PushEndpoint.url`, `PublicKeySet.pubKey/auth`) y la versión en
  Maven Central (3.3.6).
