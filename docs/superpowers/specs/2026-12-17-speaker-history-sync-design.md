# Sincronización de totales e historial del parlante — diseño

Al emparejar, el teléfono parlante arranca en $0 y con el Historial vacío porque
solo recibe avisos en vivo por Bluetooth desde que se conecta. El dueño espera
ver la misma plata y los mismos pagos recibidos que ya tiene el teléfono que
captura, sin volver a capturar nada. Aprobado el 2026-12-17: sincronizar (1) los
totales de hoy/semana (y el mes de Cuentas con el mismo libro) y (2) el
historial de pagos recibidos con monto, hora y app; nunca el texto del aviso.

## Por qué

- Hoy el parlante (`historyWindowTotals`, `SpeakerTotalStore`) solo suma los
  `CaptureFrame` que llegan por Bluetooth después de conectar.
- El historial del parlante lee la base local de capturas, que en un parlante
  está vacía.
- El POCO de prueba tiene hoy **$ 2.950 en 7 pagos (2 apps)** y 22 capturas
  guardadas; el OPPO muestra $ 0.
- El contrato de privacidad ya prohíbe que `title`/`body` crucen por Bluetooth:
  `CaptureFrame` solo lleva monto, app, paquete, hora, veredicto y contador.

## Objetivos

- Al suscribirse el parlante al GATT del capturador, el capturador envía un
  backfill autenticado de los pagos recibidos verificados de los últimos 30
  días (hasta 200, en orden cronológico ascendente) como `CaptureFrame` con
  `backfill = true`.
- El parlante guarda esos créditos en un libro local `SpeakerCreditStore`
  (`uid`, `app`, `pkg`, `epochMs`, `amountMinor`), deduplicado por `uid`, y
  actualiza `SpeakerTotalStore` solo con créditos nuevos.
- Los frames de backfill **no se anuncian en voz alta** ni se tratan como
  avisos en vivo; actualizan totales e Historial.
- En rol `SPEAKER`, Historial muestra los créditos sincronizados en cards
  (monograma, app, hora, monto tabular), con búsqueda por app/monto/fecha y
  chips de app; sin detalle (no hay texto que mostrar).
- Inicio (hoy/semana) y Cuentas (mes) salen del libro del parlante con los
  créditos sincronizados + en vivo, sin doble conteo.
- Compatibilidad entre versiones:
  - capturador viejo + parlante nuevo: el capturador ignora el pedido de sync
    y no manda backfill; el parlante sigue funcionando como hoy;
  - capturador nuevo + parlante viejo: el parlante viejo no pide sync, así que
    el capturador no le manda backfill (no lo anuncia ni le rompe el contador).

## No objetivos

- Sincronizar `title`/`body`, detalle de captura, observaciones crudas de correo
  ni el radar de salidas/cuentas 4×1000 (sigue viviendo en el capturador).
- Que el parlante capture o que el capturador tome datos del parlante.
- Borrar o editar el historial del capturador desde el parlante.
- Sincronizar si el parlante está desconectado; al reconectar se reintenta.

## Anti-objetivos

- Duplicar pagos al reconectar (el backfill se reenvía; no debe sumar dos
  veces).
- Anunciar en voz alta pagos viejos del backfill.
- Aceptar frames sin autenticar o romper el contador monotónico del emisor.
- Mandar un payload que no entre en una notificación BLE (MTU negociado 517,
  mismo tamaño de frame que hoy).
- Inventar texto de aviso para las filas del parlante.

## Enfoques considerados

1. **Solo totales agregados**: el capturador manda un resumen de hoy/semana.
   Barato, pero no da el historial que el dueño también pidió.
2. **Backfill de créditos con frames autenticados + pedido de sync (elegido)**:
   reutiliza el cifrado y el contador existentes, respeta la privacidad y
   funciona con capturador/parlante de versiones distintas en ambos sentidos.
3. **Exportar/importar JSON por otro canal**: agrega superficie (archivos,
   red) y no es automático al emparejar.

## Protocolo

- `CaptureFrame` suma dos campos opcionales:
  - `backfill: Boolean = false` (encoder escribe `"backfill":true|false`;
    parser lee ausente como `false`);
  - `uid: String = ""` (identidad estable del crédito; encoder lo escribe,
    parser lo lee con default `""` para emisores viejos).
- **Identidad canónica `uid`** (resuelve el desfase entre vivo y backfill):
  - notificación capturada: `uid = "n:<id de fila de captures>"`, y el `id`
    del frame es ese mismo id de fila (ya es así en vivo);
  - correo observado: `uid = "e:<observation_seq>"`, y el `id` del frame es
    `observation_seq` (ya es así en vivo en `emailCaptureMessage`);
  - fila de correo legacy sin `observation_seq`: `uid = "m:<id>:<epoch_ms>"`.
  - `CaptureMessage` suma `source: CaptureSource = NOTIFICATION`; el correo lo
    marca `EMAIL`; el capturador arma el `uid` con eso y con el `id`.
  - `Capture` (dominio) y `CapturesDb.CAPTURE_COLUMNS`/`toCapture` exponen
    `observationSeq: Long?` para que el backfill arme el mismo `uid` y `id`
    que usó el vivo.
  - El backfill usa el `epoch_ms` guardado en la fila; para correo sin hora
    legible ese es el instante del espejo (el vivo pudo usar su propio "ahora"
    unos ms distinto): da igual porque el dedupe es por `uid`.
  - Un emisor viejo (sin `uid`) se deduplica con la clave de respaldo
    `"x:<id>:<epoch_ms>:<amount_minor>"`.
- **Pedido de sync** (parlante → capturador): después de que
  `onDescriptorWrite` confirma el CCCD, `CaptureReceiver` escribe en la misma
  característica un texto sellado con prefijo `sync1:` (misma AES-128-GCM y
  clave HKDF que los frames; payload `{"sync":1}`). Helpers en `FrameCrypto`:
  `sealSyncRequest(secret): String`, `isSyncRequest(raw, secret): Boolean`.
- **Capturador**: en `onCharacteristicWriteRequest`, si el valor abre como
  pedido de sync válido, encola un backfill para ese `device`.
- **Backfill**:
  - Lee `CapturesDb` en un hilo/IO y selecciona con una función pura
    `syncCredits(captures, nowMs, sinceMs, limit)` en `pairing/` o `domain/`
    los créditos verificados (misma regla que `todayVerifiedTotals`:
    `classifyNotice == CREDIT`, `verified`, `parsePaymentNotice` con monto > 0
    y dedupe cross-channel notificación+correo) de los últimos 30 días, hasta
    200, orden ascendente por hora.
  - Por cada crédito arma
    `CaptureFrame(id, app, pkg, providerVerified = true, epochMs,
    verdict = "payment", amountMinor, counter, backfill = true, uid)`, lo
    sella y lo notifica.
- **Cola única serializada por device** (resuelve el orden del contador):
  - `CaptureBroadcaster` tiene una cola de salida por conexión; los frames en
    vivo y los del backfill pasan por la misma cola y el
    `nextFrameCounter()` se asigna **al desencolar/notificar**, nunca al
    encolar, para que el orden de llegada sea siempre creciente.
  - Un frame en vivo se pone al frente de la cola (prioridad sobre el backfill
    pendiente); si llega durante un backfill, se envía enseguida con el
    próximo contador y el backfill sigue después con contadores mayores.
  - El backfill se pacing ~40 ms entre notificaciones con un `Handler`; si el
    device se desconecta, se cancela lo pendiente para ese device.
- **Parlante**: `CaptureReceiver.handleFrame`, después de
  `acceptFrameCounter` (obligatorio también para backfill):
  - `uid` efectivo = `frame.uid` si no está vacío; si no,
    `"x:<id>:<epoch_ms>:<amount_minor>"`.
  - Si `amountMinor > 0` y `SpeakerCreditStore.record(...)` devuelve `true`
    (crédito nuevo): registra también en `SpeakerTotalStore` y notifica el
    evento de refresco (`CaptureEvents.notifyChanged()`).
  - Si el crédito ya existía: no registra totales, no emite ni actualiza
    `lastMessage`.
  - Si `frame.backfill`: no emite en `_frames` (no se anuncia) ni actualiza
    `lastMessage`; solo refresca el evento de UI.
  - Si es en vivo y el crédito es nuevo: comportamiento actual (totales,
    `lastMessage`, `_frames.tryEmit`).
  - Frame cifrado inválido o contador no creciente: se descarta y suma a
    `droppedFrames` como hoy.

## Libro del parlante

- Nuevo `SpeakerCreditStore` (prefs `speaker_credits`):
  - `SpeakerCredit(uid: String, app: String, pkg: String, epochMs: Long,
    amountMinor: Long)`.
  - Codec puro de texto tolerante a errores (una entrada por `;`, campos con
    `:`, `uid`/`app`/`pkg` percent-encoded en UTF-8); entradas inválidas se
    ignoran.
  - `record(credit): Boolean` devuelve `false` si ya existe `uid`, guarda
    ordenado por hora ascendente, cap 200, retención 30 días.
  - `entries(nowMs): List<SpeakerCredit>` (más nuevo primero para la UI),
    `clear()`.
- **Migración de totales viejos (sin pérdida)**: no se borra nada.
  `SpeakerTotalStore.record` pasa a ser idempotente por
  (`epochMs`, `amountMinor`): si ya hay una entrada vieja igual, no agrega otra.
  Así el primer backfill repuebla `SpeakerCreditStore` y los totales viejos
  siguen sumando una sola vez; los créditos nuevos que ya estaban en el libro
  viejo no se duplican. La retención de `SpeakerTotalStore` sube de 10 a 31
  días para cubrir el mes de Cuentas con lo sincronizado (mismo cap).
- Al desemparejar/cambiar rol/borrar historial local se limpian **ambos**
  libros (`PairingScreen` y la confirmación de borrar de `HistoryScreen`).

## UI del parlante

- `HistoryScreen` con `role == SPEAKER`:
  - Carga `SpeakerCreditStore.entries(now)` para la lista y para el estado
    "hay pagos hoy"; no usa la base local de capturas en el parlante.
  - `HistoryTab.ALL` pinta `SpeakerCreditRow`: monograma lima con inicial,
    app (`titleMedium`), hora (`bodySmall` muted), monto a la derecha
    (`titleMedium`, `tnum`); sin cuerpo y sin click.
  - Búsqueda y filtro por app con una función pura
    `filterSpeakerCredits(credits, query, app)` (app, monto formateado o
    fecha); chips de apps igual que hoy; contador `history_all_count` igual.
  - Vacío con string nuevo `history_speaker_empty` ("Todavía no hay pagos
    recibidos del otro teléfono.") en es/en/zh; búsqueda sin resultados usa
    `history_search_empty`.
  - "Borrar historial" en parlante limpia `SpeakerCreditStore` +
    `SpeakerTotalStore` local (no toca al capturador), con la misma
    confirmación.
  - `SpeakerHero` no cambia; los totales ya salen de `SpeakerTotalStore`.
- `PortafolioScreen` (Cuentas) con `role == SPEAKER`:
  - Mantiene el hero "Recibido este mes" con los créditos sincronizados.
  - Reemplaza la grilla/vacío de cuentas por una `FlatCard` informativa con
    ícono en círculo `LimeSoft`: título `portfolio_speaker_title` ("Se ve en el
    celular principal") y cuerpo `portfolio_speaker_body` ("Las cuentas, las
    salidas y el 4×1000 se ven en el teléfono que captura. Este teléfono solo
    recibe los pagos."), en es/en/zh.
  - No muestra tarjetas de cuentas, detalle ni nota de cobertura en el
    parlante.

## Pruebas

- `CapturePayloadParserTest`: `backfill` y `uid` ida y vuelta; ausentes =
  `false` / `""`.
- `FrameCryptoTest`: `sealSyncRequest`/`isSyncRequest` válido, secreto
  distinto/basura rechazados.
- Nuevo `SyncCreditsTest`: créditos verificados, excluye débitos/marketing/no
  verificados, dedupe notificación+correo, `uid` canónico (email usa
  `observation_seq`), ventana de 30 días, orden y cap.
- Nuevo `SpeakerCreditStoreTest`: codec puro (escape de `;`/`:`/acentos),
  dedupe por `uid`, retención, cap, `clear`.
- Nuevo test de migración de `SpeakerTotalStore`: `record` no duplica una
  entrada vieja con mismo (`epochMs`, `amountMinor`).
- Strings es/en/zh (`ResourceStringsTest`) para `history_speaker_empty`,
  `portfolio_speaker_title`, `portfolio_speaker_body`.
- Verificación en dispositivo: con POCO capturando y OPPO parlante, el OPPO
  muestra hoy $ 2.950 / 7 pagos e Historial con los pagos; reconectar no
  duplica ni anuncia pagos viejos.

## Archivos

- Modificar: `pairing/CaptureMessage.kt`, `pairing/CapturePayloadParser.kt`,
  `pairing/FrameCrypto.kt`, `bluetooth/CaptureBroadcaster.kt`,
  `bluetooth/CaptureReceiver.kt`, `data/preferences/SpeakerTotalStore.kt`,
  `domain/Capture.kt`, `data/persistence/CapturesDb.kt`,
  `notifications/QrLibreNotificationListener.kt` (solo si hace falta marcar
  source), `ui/HistoryScreen.kt`, `ui/HistoryPresentation.kt` (o helper puro),
  `ui/PortafolioScreen.kt`, `ui/PairingScreen.kt`, `res/values*/strings.xml`.
- Crear: `data/preferences/SpeakerCreditStore.kt`,
  `pairing/SyncCredits.kt` (o `domain/`), tests nuevos.

## Queda a cargo de quien implementa

- Pacing exacto y reintentos del backfill; tamaño de la cola y cancelación al
  desconectar.
- Formato exacto del codec del libro y constantes de retención/cap.
- Diseño fino de `SpeakerCreditRow` y del filtro por monto/fecha.
- Verificar que el write de `sync1:` no interfiera con `notifyConfigChanged`
  (orden descriptor → recibe config → envía sync request).
