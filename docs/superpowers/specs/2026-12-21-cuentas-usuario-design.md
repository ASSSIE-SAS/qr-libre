# Cuentas de usuario y correo de validación separado — diseño

## Estado actual

Hoy la identidad del backend es el **comercio**: `merchants.email` es el correo
al que se manda el código de 6 dígitos de `/v1/pair/start` y `/v1/pair/verify`,
y el mismo correo identifica la cuenta. El teléfono guarda un token de
dispositivo (`qrd_`) atado al `merchant_id`. La app muestra ese mismo correo
como “Validación reforzada” y lo usa para el perfil local (`ProfileStore`), así
que no existe una cuenta personal separada ni un login.

Consecuencias:

- El correo personal del dueño y el correo del comercio que recibe los avisos
  del banco no pueden ser distintos.
- No hay forma de entrar desde otro teléfono con una cuenta: se vincula un
  dispositivo por vez con un código de comercio.
- “Mi cuenta” solo guarda nombre, correo y avatar en el teléfono; el correo no
  se verifica y la pantalla no tiene un estado real de registro.
- El nombre “Validación reforzada” ya no describe lo que se hace.

## Intención

Separar dos identidades, como en las apps de finanzas:

1. **Cuenta de usuario**: correo personal del dueño, nombre y avatar. Se crea
   con registro sin contraseña (código de 6 dígitos al correo de la cuenta) y
   devuelve una sesión de cuenta.
2. **Comercio / correo de validación**: correo que recibe los avisos del banco
   (o dirección de ingesta). Se vincula a la cuenta después, verificando ese
   correo con su propio código. Puede ser distinto del correo de la cuenta.

Con eso, `Mi cuenta` queda bloqueada en gris hasta que la cuenta exista, y el
registro del comercio pasa a llamarse **“Registro del comercio”** en Ajustes
(en lugar de “Validación reforzada”). El uso local de QR Libre sin cuenta sigue
funcionando: la cuenta solo hace falta para editar el perfil y para vincular
avisos por correo.

## Objetivos

- Registrarse/entrar con correo personal + código de 6 dígitos; el backend crea
  la cuenta si no existe y devuelve un token de cuenta.
- Guardar en la cuenta `email`, `display_name` (el avatar sigue local en el
  teléfono en esta fase).
- Vincular un comercio (correo de validación) a una cuenta, verificado con su
  propio código; el mismo correo puede ser el de la cuenta o ser distinto.
- El token de cuenta no reemplaza al token de dispositivo: los endpoints
  existentes de `/v1/me/*` y observaciones siguen autenticados por dispositivo.
- La app bloquea en gris foto, nombre y correo de `Mi cuenta` si no hay cuenta
  registrada, muestra el aviso y abre el registro.
- Renombrar la entrada de “Validación reforzada” a “Registro del comercio”.
- No permitir que una cuenta reclame un comercio ya vinculado a otra cuenta.

## No objetivos

- Contraseña, login con Google/Apple, recuperación de contraseña.
- Subir el avatar al servidor o almacenamiento de imágenes.
- KYC, documento, selfie, país o datos bancarios.
- Facturación o planes.
- Cambiar el flujo de captura local de notificaciones sin cuenta.
- Multipropietario de un mismo comercio, varios comercios por cuenta o un
  selector de comercios en el teléfono (se resuelve por soporte en esta fase).

## Restricciones

- El backend es Rust/Axum con `PgStore` y `MemoryStore`; el SQL vive solo en
  `src/api/store/pg/` y hay test de arquitectura (`tests/architecture.rs`).
- Las migraciones existentes llegan a `0027`; la nueva debe ser `0028` (no hay
  `0019`) y ser idempotente como las anteriores.
- Los tokens de dispositivo existentes (`qrd_`) y los endpoints `/v1/me/*`,
  `/v1/pair/start`, `/v1/pair/verify`, observaciones y push no deben romperse.
- El correo de validación de un comercio existente se sigue creando con
  autoservicio (`ensure_merchant_by_email`) y se vincula a la cuenta recién
  cuando la cuenta demuestra el código enviado a ese correo.
- Las respuestas de “pedir código” no deben revelar si un correo existe:
  `202` uniforme para cuenta nueva, cuenta existente, inválida o limitada.
- La app debe seguir hablando solo con `https://api.asssie.co`, sin
  dependencias nuevas y respetando límites de tamaño de archivos y quality
  gates del repo.

## Alternativas

| Camino | Qué hace | Por qué no |
|---|---|---|
| **A (elegido)** | Cuenta sin contraseña con código al correo personal + token de cuenta; el correo de validación se vincula aparte con su propio código y conserva el token de dispositivo actual. | Reusa el mecanismo de códigos/desafíos y deja los endpoints actuales intactos; permite empezar a usar la cuenta sin migración forzada de los teléfonos ya vinculados. |
| B | Guardar el correo personal solo en la app (local) y seguir usando el correo de validación como única identidad del backend. | No hay cuenta real, no se puede entrar desde otro teléfono y el avatar/nombre siguen sin respaldo; no responde a “cómo lo hacen las apps”. |
| C | Cuenta con contraseña (email + password + sesión). | Hay que agregar hashing seguro, recuperación de contraseña, validaciones y fricción; los códigos OTP ya están montados y probados. Se puede agregar después si hace falta. |

## Cómo

### Modelo de datos (migración `0028_accounts.sql`)

- `accounts(id uuid pk, email text not null, display_name text, created_at,
  revoked_at)`, con índice único parcial `lower(email)` (mismo criterio que
  `merchants.email`).
- `account_tokens(id uuid, account_id uuid fk, token_hash text unique,
  created_at, last_seen_at, revoked_at)`: tokens de sesión de cuenta
  (`qru_...`, hash SHA-256 en la DB, igual que `qrd_`). La app guarda el token
  cifrado con Android Keystore, en un store nuevo (`AccountTokenStore`) para no
  romper el baseline de `DeviceTokenStore`.
- `account_challenges(id uuid, account_id uuid fk not null, code_hmac,
  attempts, expires_at, used_at, created_at)`: mismos límites que
  `pairing_challenges` (cooldown 60 s, 3 códigos/hora, 5 intentos, 10 minutos),
  con su índice por cuenta. `/v1/account/start` crea la fila de cuenta
  (idempotente, con lock por `lower(email)`, igual que `ensure_merchant_by_email`)
  antes de guardar el desafío; una cuenta puede existir sin token ni verificar
  todavía.
- `merchants.account_id uuid null references accounts(id)`, con índice único
  parcial sobre `account_id` donde no sea null: en esta fase una cuenta tiene
  **un solo comercio/correo de validación**. Un comercio puede estar sin dueño
  (compatibilidad), pero no puede ser reclamado por una segunda cuenta: si
  `account_id` ya está tomado, `verify` rechaza con `409` sin tocar el
  comercio. Si la cuenta ya tiene otro comercio, `verify` de un correo distinto
  responde `409`; primero hay que desconectar el comercio actual.
- Los códigos de comercio siguen en `pairing_challenges`; no se duplica la
  tabla. Para vincular a cuenta, el pedido de `verify` de comercio lleva el
  token de cuenta y el servicio guarda `merchants.account_id` en la misma
  transacción que canjea el desafío.

### Endpoints backend

Públicos (bootstrap, sin token):

- `POST /v1/account/start` `{email}` → `202` siempre (guarda desafío y manda
  código al correo de la cuenta, con los mismos techos/limiter que el OTP de
  comercios; `202` si el mailer está apagado o el correo es inválido).
- `POST /v1/account/verify` `{email, code}` → `201`
  `AccountSession {account_id, token, email, display_name}`; crea la cuenta si
  no existía; `401` código inválido/vencido; `429` demasiados intentos.

Con token de cuenta (`Authorization: Bearer qru_...`):

- `GET /v1/account/me` → `{account_id, email, display_name, merchant:{id,
  email, linked_at} | null}` (el `email` del comercio es el correo de
  validación; `null` si todavía no hay comercio vinculado).
- `PUT /v1/account/me` `{display_name}` → `200` actualiza el nombre.
- `POST /v1/account/merchants/start` `{email}` → `202`: igual que
  `/v1/pair/start` (autoservicio de comercio + envío de código al correo de
  validación), pero exige cuenta y asocia el comercio al verificar. Si la
  cuenta ya tiene otro comercio vinculado, responde `409` sin mandar código.
- `POST /v1/account/merchants/verify` `{email, code, device_label}` → `201`
  `PairedDevice` (mismo JSON que `/v1/pair/verify`) y deja
  `merchants.account_id = cuenta`. `409` si ese comercio ya pertenece a otra
  cuenta o si la cuenta ya tiene otro comercio vinculado; el comercio sin dueño
  se reclama; si la cuenta ya lo tenía, el nuevo dispositivo se agrega.

Se mantienen `POST /v1/pair/start` y `/v1/pair/verify` como hoy para teléfonos
existentes y para la edición lite que no tenga cuenta. En una fase posterior se
puede requerir token de cuenta en esos endpoints si se quiere cerrar el alta
anónima de comercios.

### Auth y store

- `AuthContext` agrega `Account(Uuid)`; `require_auth` reconoce `qru_` y lo
  resuelve contra `account_tokens`. `merchant_id()` sigue devolviendo
  `Some(merchant_id)` solo para `Merchant`/`Device`; los handlers de cuenta
  piden `account_id()` y fallan `401` si el token es de comercio/dispositivo.
- `AccountRepo` nuevo en `src/api/store/` con métodos `find_account_by_email`,
  `ensure_account_by_email`, `insert_account_challenge`,
  `verify_and_redeem_account_challenge`, `create_account_token`,
  `find_account_by_token`, `update_account_name`, `link_merchant_to_account`,
  `find_merchant_by_account`. Implementaciones en `MemoryStore` y `PgStore`.
  `MerchantRepo` suma `account_id` en las consultas de comercio.
- Los códigos de cuenta usan el mismo HMAC con pepper y el mismo mailer
  (`PairingMailer`) con plantilla “código de cuenta”; los texos de correo no
  cambian el flujo de comercio.

### App Android

- `AccountTokenStore` nuevo (Keystore AES-GCM igual que `DeviceTokenStore`, prefs
  `account_session`, guarda `account_id`, `email` y token).
- Pantalla de registro/entrada de cuenta (`AccountRegistrationScreen`):
  correo personal → pedir código → código de 6 dígitos → guardar token y
  nombre; al volver a `Mi cuenta` ya está registrada. Reusa el patrón visual de
  `ValidationScreen` y los estados de error/límites.
- `Mi cuenta`:
  - Sin cuenta: avatar, nombre y correo en gris/deshabilitados, aviso “Primero
    regístrate con tu correo” y botón **Registrarme**; el botón abre la pantalla
    de registro. Nada se guarda hasta registrarse.
  - Con cuenta: nombre editable (sincroniza `PUT /v1/account/me`), avatar local
    editable con el lápiz, correo de cuenta visible; sección de **correo de
    validación** con el comercio vinculado o el botón para vincular un correo
    (usa `POST /v1/account/merchants/start|verify` y guarda el `qrd_` actual).
    El teléfono conserva un solo comercio activo (`DeviceTokenStore`); si se
    desconecta el comercio actual, se puede vincular otro.
  - El avatar sigue en `ProfileStore` local; nombre y correo de cuenta salen
    del servidor y se cachean localmente para el header.
- Ajustes: renombrar “Validación reforzada” a **“Registro del comercio”** y su
  detalle “Vincular este teléfono” → “Vincular correo del comercio”; la sección
  puede seguir llamándose “Dispositivos y validación” o pasar a “Dispositivos y
  comercio” (decisión de copy en el plan).
- `ValidationScreen` de comercio: si hay sesión de cuenta, pide los códigos a
  `/v1/account/merchants/start` y verifica con `/v1/account/merchants/verify`
  (enviando el token de cuenta); si no hay sesión, mantiene el flujo actual de
  `/v1/pair/*`.
- Cabecera de Inicio/Cuentas y `SettingsAccountSection` leen el nombre cacheado
  de la cuenta; si no hay cuenta, muestran `Mi negocio`.

### Compatibilidad y migración

- Los teléfonos ya vinculados con `qrd_` siguen funcionando sin cuenta; el
  comercio queda con `account_id NULL`. Si después crean una cuenta y vinculan
  ese mismo correo de validación, el comercio se reclama en el `verify`.
- El alta anónima por `/v1/pair/*` sigue abierta en esta fase; el operador
  puede cerrarla con `QR_LIBRE_SELF_SIGNUP=closed` como hoy. La misma
  `SignupPolicy` y allowlist aplican a `POST /v1/account/merchants/start`: con
  el registro cerrado, una cuenta autenticada solo puede crear comercios nuevos
  si su correo de validación está en la allowlist; los comercios ya registrados
  se siguen vinculando. El `202` uniforme no revela si el alta fue suprimida.
- No se borran tokens de dispositivo ni observaciones existentes.

### Límites, seguridad y legal

- Los endpoints de cuenta usan los mismos límites que el OTP de comercio por
  correo/IP y el presupuesto global; el `202` es uniforme y los errores no
  revelan si el correo existe.
- Los tokens de cuenta se guardan hasheados (SHA-256) y se pueden revocar; se
  agrega logout/revocar sesión en `Mi cuenta` (mínimo `POST
  /v1/account/logout` o `DELETE /v1/account/session`).
- Actualizar privacidad y términos para declarar el correo personal, el nombre
  y la sesión de cuenta; el avatar no sale del teléfono. `LEGAL_VERSION` se
  mantiene en 4 salvo que legal pida nueva aceptación.
- No se envía el texto de notificaciones al servidor; el correo de cuenta es
  solo identidad/contacto.

## Decisiones que quedan para quien implemente

- Nombres exactos de los métodos `AccountRepo` y el tipo de `AccountSession`
  en los modelos compartidos.
- Prefijo del token de cuenta (`qru_` propuesto) y formato de `AccountId` en
  logs.
- Si `GET /v1/account/me` alcanza para mostrar el comercio vinculado o se
  agrega `GET /v1/account/merchants`; en esta fase el objeto único `merchant`
  alcanza.
- Copy final de la sección en Ajustes (“Dispositivos y comercio” vs
  “Dispositivos y validación”) y del botón de registro.
- Cómo se trata un comercio existente con varios dispositivos al reclamarlo
  (se conservan todos; el nuevo token se agrega).
- Si el registro de cuenta exige aceptar términos explícitamente en el primer
  `verify` o si se reusa el gate legal existente; por defecto se reusa.

## Cómo se verifica

- Backend unitario/store: crear cuenta una vez (idempotente), desafío con
  cooldown/techos, canje de código, token de cuenta hasheado, vinculación de
  comercio, rechazo de comercio de otra cuenta.
- Backend integración HTTP: `start` siempre `202`; `verify` crea cuenta y
  devuelve token; `GET/PUT /v1/account/me`; `merchants/start` + `verify`
  devuelve `PairedDevice` y aparece en `GET /v1/account/me`; cuenta A no puede
  reclamar comercio de cuenta B; los endpoints viejos `/v1/pair/*` y `/v1/me/*`
  siguen pasando sus tests.
- App: tests de `BackendClient` para los endpoints nuevos, estados de
  `AccountScreen` (sin cuenta gris, con cuenta editable, avatar local), y
  validación con y sin sesión de cuenta.
- Manual en POCO: registrar cuenta con correo personal, editar nombre/avatar,
  vincular un correo de comercio distinto con código, ver en Ajustes “Registro
  del comercio” y en Historial los avisos del comercio vinculado; un teléfono
  ya vinculado sigue funcionando sin registrarse.
