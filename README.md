# QR Libre

**Tu pago suena. Tu negocio sigue.**

Una app de Android, gratuita y de código abierto, que avisa en voz alta cuando entra un pago por QR. Para el comerciante que no puede dejar de atender para mirar el celular.

Un proyecto de [ASSSIE SAS](https://www.asssie.co) · [asssie.co/qr-libre](https://www.asssie.co/qr-libre)

![El dinero de hoy, las cuentas y el historial de pagos](.github/assets/hero-home-qr-history.jpg)

---

## Descarga

**Versión 0.8.20** · Android 8.0 o superior · no está en Play Store.

Hay dos ediciones y se instalan al lado, porque tienen paquetes distintos.

- **Full** (`co.asssie.qrlibre`): la caja que escucha las notificaciones del teléfono y, si la activas, también anuncia los pagos que llegan por correo.
  **[Descargar QR Libre 0.8.20](https://github.com/ASSSIE-SAS/qr-libre/releases/download/v0.8.20-android/QR-Libre-0.8.20-signed.apk)**
- **Lite** (`co.asssie.qrlibre.lite`): solo pagos por correo. **No lee notificaciones** ni declara ese acceso, así que no muestra el aviso de acceso a datos sensibles.
  **[Descargar QR Libre Lite 0.8.20](https://github.com/ASSSIE-SAS/qr-libre/releases/download/v0.8.20-lite-android/QR-Libre-Lite-0.8.20-signed.apk)**

[Todas las versiones](https://github.com/ASSSIE-SAS/qr-libre/releases)

Se instalan a mano. Al abrir el archivo, Android pide permiso para instalar apps de esta fuente y Play Protect avisa que la app es desconocida. En la **full** además advierte que puede leer datos sensibles: es correcto, lee notificaciones. En la **lite** ese aviso no aparece porque no las lee.

Si venías de una compilación de depuración, desinstala antes de instalar: la firma cambia y Android no deja actualizar entre firmas distintas.

## App oficial y backend

El backend en `https://api.asssie.co` es un servicio privado operado por ASSSIE SAS
para la app oficial de QR Libre (ediciones full y lite firmadas por ASSSIE SAS).
El código de este repositorio está bajo su licencia de código; esa licencia no
otorga acceso al backend alojado. Las builds modificadas, renombradas o no
oficiales no están autorizadas a conectarse al API. Ver
[API_TERMS.md](API_TERMS.md) y [TRADEMARKS.md](TRADEMARKS.md).

## Estado

Beta, en pruebas. No está en Play Store y no hay fecha para estarlo.

> **0.8.20:** corrige la foto de **Mi cuenta** (se guarda y respeta la orientación original de la foto) e incluye los cambios de la 0.8.19: voz en Android 11 o superior, anuncio al validar comprobantes, diagnóstico de fallos con el teléfono vinculado y el arreglo del backend que evita duplicar un pago de Nequi que llega por correo y por QR.
>
> **0.8.19:** corrige la voz en Android 11 o superior y costumbres de fabricantes que impedían anunciar: declara el servicio de texto a voz en el manifiesto, restaura el anuncio al validar un comprobante (QR o foto) en la edición oficial y deja de consumir el aviso en el rol Parlante. Con el teléfono vinculado, reporta una vez el último fallo (tipo y traza, nunca el mensaje) y el estado del teléfono (accesos, permiso de notificaciones, ahorro de batería y parlante) para diagnosticar por qué no suena. El backend deja de duplicar un pago de Nequi que llega por correo y por QR.
>
> **0.8.18:** restaura el botón **Validar comprobante** en la card HOY para abrir los botones flotantes **Validar QR con cámara** y **Validar foto del comprobante**, y mantiene la tarjeta de validación en la pestaña QR; los APK oficiales incluyen de nuevo la validación premium de comprobantes.
>
> **0.8.17:** **Actualización dentro de la app:** avisa cuando hay una versión nueva, descarga el APK verificado desde `api.asssie.co` y lo instala con la confirmación de Android. **Cuenta personal opcional:** entra con tu correo y un código de 6 dígitos, edita tu nombre y avatar (el avatar queda en el teléfono). **Registro del comercio:** el correo de validación puede ser distinto del correo personal, con pantalla y textos más claros. Mejora la UX/UI de Mi cuenta y de Registro del comercio; corrige el arranque de `SpeakerService`.
>
> **0.8.16:** validación de comprobantes QR/foto en la edición premium, OCR local con ML Kit, R8 full mode, resource shrinking y ofuscación.
>
> **0.8.15:** **Cuentas y Radar 4×1000.** Detecta tus cuentas de Bancolombia y Nequi a partir de avisos y correos, muestra lo recibido y las salidas del mes, estima el 4×1000 por cuenta y deja marcar una sola cuenta como exenta. **El parlante sincroniza al conectar:** recibe los totales de hoy, la semana y el mes y los pagos ya registrados en el celular principal (monto, hora y app; nunca el texto del aviso) y los muestra en Inicio, Cuentas e Historial; en Cuentas indica que las cuentas y el 4×1000 se ven en el celular principal. **Rediseño completo de la UX/UI** en Inicio, Cuentas, QR, Historial, Ajustes, Emparejamiento, Validación reforzada, Privacidad, Legal y onboarding (full en 4 pasos con Radar 4×1000; lite en 3). Las salidas de Bancolombia detectadas por correo se registran como débito con destinatario. Hereda las correcciones de 0.8.14.
>
> **0.8.14:** corrige el cierre inesperado por push FCM con la validación apagada; Historial solo con pagos recibidos; cabecera fija con buscador, filtros y conteo; deslizamiento entre Inicio, QR e Historial; hero lima con tema oscuro y saldo oculto sin filtrar montos; modos "Capturar y anunciar aquí" y "Parlante de otro teléfono" con recuperación en Inicio; Emparejamiento con uso normal por defecto.
>
> **0.8.13:** tema oscuro, horario del día configurable y total semanal; el parlante sigue el tema y el horario del capturador; pagos por correo al parlante; Ajustes agrupado y pantalla Datos; buscar actualizaciones; corrige el doble anuncio notificación+correo.
>
> **0.8.12:** compartir el QR de cobro corregido; el diálogo lee el comercio solo de un QR Bre-B válido; hereda FCM con la app cerrada, voz estable y avisos de Bancolombia (0.8.11).
>
> **0.8.11:** el aviso llega con la app cerrada por FCM; la voz vuelve a hablar; el pago aparece en Inicio al momento; avisos de Bancolombia.
>
> **0.8.10:** la voz del aviso por correo usa una frase fija ("Aviso por correo, N pesos"), solo COP y nombre de banco saneado; los textos pasan a tú. "Retirar mi autorización" pide el código de 6 dígitos al correo (un código equivocado no borra nada). "Anunciar pagos por correo" viene encendido por defecto. Refactor interno de `data/` y `domain/` (sin cambios visibles).
>
> **0.8.9:** la app anuncia y suma sólo los avisos que el servidor pudo verificar (Gmail y Outlook); el resto se guarda como aviso sin sumar. En Validación cada aviso muestra su estado. El cursor de correo se reinicia al revincular y los errores de versión/desvinculación/límite se muestran como corresponde.
>
> **0.8.8:** el QR de cobro pide huella también al borrarlo; la voz sigue sonando después de reiniciar y no corta pagos seguidos; la importación conserva lo verificado y limita el tamaño; ya no se consulta la versión sin consentimiento.
>
> **0.8.7:** al actualizar, un pago que ya estaba en el historial de 0.8.4 se reconoce y no se repite.
>
> **0.8.6:** actualizar desde 0.8.4 o 0.8.5 ya no deja la base local sin la columna que ordena los avisos por correo; sin este arreglo la vigilancia podía fallar tras la actualización.
>
> **0.8.5:** los pagos que llegan por correo aparecen en el historial con cualquier banco, una sola vez y con la hora correcta; el relleno de arranque recupera los pagos ya anunciados.
>
> **0.8.4:** mensajes y totales del historial solo con avisos verificados; el cambio del QR de cobro protegido con huella y CRC; Nequi y Daviplata verificadas por certificado; avisos de voz encolados sin pérdidas; release sin respaldo de firma de debug. UI de la dirección de ingesta más clara.
>
> **0.8.3:** un solo aviso por pago aunque estén activos el correo y las notificaciones. Sin cambios de permisos ni de detección.
>
> **0.8.2:** nuevo ícono QR redondeado en las dos ediciones, conservando el verde lima, el negro y la tipografía aprobada. Sin cambios en los permisos ni en la detección de pagos.
>
> **0.8.1:** la app avisa cuando hay una versión nueva, con el botón de descarga de su edición. Si la actualización es obligatoria, el aviso no se cierra.
>
> **0.8.0:** el anuncio de pagos por correo y la edición **lite**. La lite no lee
> notificaciones; la full sigue leyéndolas y además puede anunciar lo que llega
> por correo. La app avisa con la pantalla apagada y la app cerrada, y se
> reanuda después de reiniciar el teléfono.
>
> **0.7.0:** la validación por correo es opcional. Si la activas, la app usa
> internet solo para leer los pagos que ya llegaron por correo; el token se
> guarda cifrado en el Keystore y lo puedes revocar. Sin activarla, todo sigue
> local. El enlace Bluetooth de 0.6.0 (AES-GCM) sigue igual.
>
> **0.6.0:** el enlace Bluetooth usa frames cifrados con AES-GCM y sin texto de
> la notificación. Actualiza los dos teléfonos y vuelve a emparejar; una 0.5.1 no
> puede hablar con una 0.6.0.

Lo que sigue es lo que la versión 0.8.17 hace de verdad, y lo que deliberadamente no hace.

## Lo que resuelve

| Lo que pasa en el mostrador | Lo que hace QR Libre |
| --- | --- |
| No puedes dejar de atender para mirar el celular | Anuncia en voz alta el monto, no el texto completo |
| El aviso se pierde entre notificaciones | Lee solo las apps que marcas; las demás se ignoran |
| Un envío no es un cobro | Distingue abono de débito y no anuncia envíos |
| El segundo teléfono o la pantalla no deben ver el texto | Manda solo el monto, la app y la hora, cifrados |
| No quieres depender de una cuenta ni de internet | Todo local: funciona sin cuenta, sin red y sin servidores; la cuenta es opcional |

## Qué hace

- **Lee los avisos que ya llegan al teléfono**, solo de las apps que tú marques. Los avisos de las demás se ignoran.
- **Solo anuncia lo que entra.** Distingue abonos de débitos: un envío no se anuncia y no aparece en el historial del día.
- **Dice el monto, no el texto completo.** «Aviso de pago, 1.000 pesos», con un tono corto y una vibración antes de la voz. El segundo teléfono o la pantalla reciben solo el monto, la app y la hora, cifrados; el texto del aviso nunca cruza.
- **Historial local** con el total del día, que puedes ocultar con un toque, búsqueda por app, monto o fecha, filtros por app, el detalle de cada aviso y su copia al portapapeles.
- **Cuenta personal opcional.** Te registras con tu correo personal y un código de 6 dígitos, editas tu nombre y avatar (el avatar se queda en el teléfono), y vinculas un correo de validación del comercio que puede ser distinto del de tu cuenta.
- **Cuentas y Radar 4×1000.** Detecta tus cuentas de bancos y billeteras a partir de los avisos y correos, muestra lo recibido y las salidas del mes, estima el 4×1000 por cuenta según su tipo y el cupo exento, y deja marcar una sola cuenta como exenta. Todo se calcula en el teléfono.
- **Exporta e importa el historial a JSON**, para llevarlo a otro lado.
- **La llave Bre-B** se extrae del QR que cargues o escanees; no hay que escribirla a mano.
- **Dos teléfonos.** Uno captura los avisos y otro los anuncia, emparejados una vez por Bluetooth. Al conectar, el parlante recibe los totales y el historial de pagos recibidos que ya tenía el principal (monto, hora y app; nunca el texto del aviso). Las cuentas y el 4×1000 se ven en el celular principal.
- **Primer uso corto.** Onboarding de 4 pasos en la full (incluye Radar 4×1000) y de 3 en la lite.
- **Pantalla externa 2,8" (en preparación).** Producto oficial: ESP32-32E de 2,8" con batería, parlante y QR Bre-B. La C3 de 1,44" queda como kit de validación. La app ya empareja y aprovisiona; el firmware v2 se está cerrando en `qr-libre-firmware#49`.
- **Español, inglés y chino**, con selector de idioma por app.

## Capturas

### Modos y totales

- **Capturar y anunciar aquí** es el uso individual: Inicio suma los abonos reconocidos con origen verificado en este teléfono, por apps o correo. El anuncio local se puede desactivar sin dejar de guardar avisos.
- **Parlante de otro teléfono** suma los importes recibidos por Bluetooth y, al conectar, sincroniza los totales y los pagos recibidos que ya tenía el teléfono que captura (monto, hora y app, sin el texto del aviso). Su Historial muestra esos pagos sincronizados y Cuentas indica que las cuentas y el 4×1000 se ven en el celular principal. Son observaciones, no confirmaciones bancarias.
- Si Inicio muestra el modo parlante **desemparejado**, usa **Cambiar a uso individual** para abrir Emparejamiento y elige **Usar solo este teléfono**. El historial local se conserva; no se cambia el modo automáticamente al actualizar.
- Inicio muestra los períodos exactos en “Cómo se calcula el saldo”. El día aplica el horario configurado; la semana va de lunes a lunes a la hora de inicio e incluye abonos fuera del horario diario. El inicio se incluye y el final no.
- El estado de envío depende de la suscripción Bluetooth actual, no solo de un emparejamiento guardado. La pantalla vinculada se identifica por separado del parlante; si no está conectada y activaste el respaldo local, Inicio indica que se anuncia aquí.

| Inicio | Cuentas | Historial |
| --- | --- | --- |
| ![Inicio](.github/assets/home.png) | ![Cuentas](.github/assets/accounts.png) | ![Historial](.github/assets/history.png) |

| Onboarding | Radar 4×1000 | QR |
| --- | --- | --- |
| ![Empezar](.github/assets/onboarding.png) | ![Radar 4×1000](.github/assets/onboarding-radar.png) | ![QR](.github/assets/qr.png) |

| Parlante | Historial del parlante | Cuentas del parlante |
| --- | --- | --- |
| ![Inicio del parlante](.github/assets/speaker-home.png) | ![Historial del parlante](.github/assets/speaker-history.png) | ![Cuentas del parlante](.github/assets/speaker-accounts.png) |

| Ajustes | Emparejamiento | Privacidad |
| --- | --- | --- |
| ![Ajustes](.github/assets/settings.png) | ![Emparejamiento](.github/assets/pairing.png) | ![Privacidad](.github/assets/privacy.png) |

## Qué no hace

- **No confirma pagos.** Un aviso del banco es una observación, no un pago verificado. El comprobante y el saldo siguen siendo los del banco.
- **No se conecta a tu cuenta bancaria** ni consulta saldos ni movimientos.
- **No usa internet salvo la cuenta personal opcional, la validación por correo opcional, la consulta de versión, la descarga de la actualización y el diagnóstico con el teléfono vinculado.** Con la validación activa, Google (Firebase) despierta la app cuando llega un pago; si no vinculas el teléfono, la app no se registra en Firebase. La consulta de versión es una sola petición sin datos personales; si falla, la app sigue igual. La descarga de una versión nueva solo ocurre si tocas **Actualizar ahora**, baja el APK verificado desde `api.asssie.co` y Android pide tu confirmación antes de instalar. La app nunca sube el texto de tus notificaciones. Con el teléfono vinculado, envía una vez el último fallo (tipo de excepción y traza, sin el mensaje) y el estado del teléfono (accesos, permiso de notificaciones, ahorro de batería y parlante) para diagnosticar por qué no suenan los avisos.
- **No manda el contenido de tus avisos a ningún servidor.** Los avisos se leen, se guardan y se dicen dentro del teléfono.
- **No exige una cuenta, no muestra anuncios, no rastrea.** La cuenta personal es opcional para editar el perfil y vincular avisos por correo; el avatar se guarda solo en el teléfono.
- **No reemplaza el comprobante del banco.**

## Lo que prometemos

- **Funciona sin cuenta.** Abres la app y ya; la cuenta personal es opcional para editar el nombre y vincular avisos por correo.
- **Sin anuncios, nunca.**
- **Sin internet salvo la cuenta personal opcional, la validación por correo opcional, la consulta de versión, la descarga de la actualización y el diagnóstico con el teléfono vinculado.** La cuenta y la validación se activan a mano y se pueden cerrar, desconectar y revocar cuando quieras; la actualización solo se descarga cuando tú la pides.
- **Tu historial es tuyo.** Se guarda en el teléfono y no se envía a ningún servidor. Tu avatar se queda en el teléfono; la cuenta guarda correo personal, nombre y una sesión revocable. La validación por correo lee observaciones del servicio, no tu historial local.
- **Honestidad con el dato.** Un aviso es una observación, no un pago confirmado.
- **Para todas las personas.** Voz, texto grande, alto contraste y etiquetas para TalkBack.
- **Cuida tus datos móviles.** Nada se actualiza en segundo plano.

## Permisos

| Permiso | Para qué |
|---|---|
| Acceso a notificaciones | Leer los avisos que llegan. Es el corazón de la app y se concede desde Ajustes, no al instalar. |
| `POST_NOTIFICATIONS` | La notificación fija del servicio que mantiene la voz viva. |
| `RECEIVE_BOOT_COMPLETED` | Restaurar el anuncio por correo después de reiniciar el teléfono, solo si estaba activado. |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_CONNECTED_DEVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK` | Seguir anunciando con la pantalla apagada y la app cerrada. |
| `BLUETOOTH_SCAN`, `BLUETOOTH_CONNECT`, `BLUETOOTH_ADVERTISE` | Buscar y hablar con el otro teléfono o con la pantalla. |
| `BLUETOOTH`, `BLUETOOTH_ADMIN` | Lo mismo en Android 11 y anteriores, donde el permiso no está separado. |
| `USE_BIOMETRIC`, `USE_FINGERPRINT` | Pedir tu huella antes de mostrar el QR de cobro. No se usa para nada más y no desbloquea ningún dato. |
| `VIBRATE` | La vibración que precede al aviso. |
| `CAMERA` | Escanear un código QR: la llave Bre-B y el QR que empareja los dos teléfonos. Solo se abre cuando tú pulsas escanear; también puedes cargar el código como imagen compartida, sin usar la cámara. |
| `INTERNET` | Para la validación por correo opcional (emparejar el teléfono y leer las observaciones por HTTPS), para recibir el aviso de pago con la app cerrada, para consultar la versión, para descargar la actualización desde `api.asssie.co` cuando la pides y, con el teléfono vinculado, para enviar el último fallo y el estado del teléfono. Nunca sube el texto de las notificaciones ni el monto. |
| `REQUEST_INSTALL_PACKAGES` | Instalar la actualización que descarga la propia app. Android pide tu confirmación en cada instalación y, la primera vez, permiso para instalar apps desconocidas. Solo se usa cuando tocas **Actualizar ahora**. |
| `ACCESS_NETWORK_STATE`, `WAKE_LOCK` | Los usa Firebase Cloud Messaging, de Google, para entregar ese aviso con la app cerrada. Solo se registra después de vincular el teléfono y se borra al desvincularlo. |

La app no usa internet para nada más: el aviso de pago llega vacío (solo dice que hay algo nuevo), la consulta de versión no lleva identificadores, la descarga de la actualización solo baja de `api.asssie.co` cuando la pides y el contenido siempre se lee del servidor con el token del teléfono. Con el teléfono vinculado, el diagnóstico envía el tipo de excepción y la traza del último fallo (sin el mensaje) y si la app tiene acceso a notificaciones, permiso para mostrarlas, ahorro de batería desactivado y el estado del parlante. El tráfico va por HTTPS, sin cleartext, y el token se guarda en el Keystore de Android.

La ubicación no está declarada: el escaneo Bluetooth se declara `neverForLocation` para que no pueda implicar acceso a la ubicación.

## Cómo funciona

```
Teléfono que captura                      Teléfono que anuncia o pantalla
  NotificationListenerService
    └─ parser por app de origen
         └─ clasificación: abono, débito, desconocido
              └─ deduplicación
                   └─ SQLite (CapturesDb, historial local)
                        ├─ TextToSpeech
                        └─ Bluetooth LE ──► frame cifrado (AES-128-GCM, sin texto)
                                              ├─ voz
                                              └─ monto en la pantalla
```

El frame que cruza Bluetooth lleva solo `id`, app, hora, veredicto, monto, un contador y el identificador del crédito; nunca el título ni el cuerpo de la notificación. Al conectar, el parlante pide un backfill autenticado de los créditos verificados recientes con la misma regla; no suena la voz para esos pagos viejos y el dedupe evita duplicados al reconectar. El contador persistente hace que un frame capturado no se pueda repetir. El aviso nunca asciende de categoría: se guarda y se dice como **observación**. Nada en este repositorio convierte una notificación en un pago confirmado.

El segundo teléfono y la pantalla son opcionales: la app funciona completa sin ellos. Cuando uno está emparejado y recibe el aviso, el teléfono que captura se queda callado, porque en el mostrador solo debe sonar un sitio. Si está apagado, lejos o no conectado, el aviso suena en el teléfono que captura.

## Compilar

### La app

Requiere JDK 17 y el SDK de Android 35.

```bash
cd android
./gradlew test assembleDebug
```

La app tiene dos ediciones. La **full** (`co.asssie.qrlibre`) puede leer notificaciones y funciona como caja que las escucha. La **lite** (`co.asssie.qrlibre.lite`) no declara el `NotificationListenerService` ni su permiso: solo usa el correo y la voz, y por eso no muestra el aviso de acceso sensible al instalar. Ambas se compilan con el mismo comando.

La APK de depuración de cada edición queda en `android/app/build/outputs/apk/full/debug/` y `android/app/build/outputs/apk/lite/debug/`.

Para firmar una versión de release necesitas tu propio keystore, fuera del repositorio. El proyecto lo busca en `keystore.properties` o en la ruta que indique `QR_LIBRE_KEYSTORE_PROPERTIES`. Si falta ese archivo o alguno de sus campos, las tareas de empaquetado/firma de release fallan explícitamente; nunca producen un APK sin firmar ni usan la llave de depuración.

### El servicio de correo

El servicio que procesa los avisos por correo vive en un repositorio privado de la organización. No forma parte de este repositorio ni de su integración continua.

## Firmware

El firmware de la pantalla oficial ESP32-32E de 2,8" (y de la C3 de validación) vive en el repositorio privado `qr-libre-firmware` de la organización, junto con su protocolo de emparejamiento y sus instrucciones de compilación. No forma parte de este repositorio ni de su integración continua.

El lado público del contrato, que es el que implementa la app, está descrito en [`odd/tasks/esp32-display.md`](odd/tasks/esp32-display.md).

## Qué sigue

- **Cerrar el firmware v2**: AES-GCM, `counter`, provisioning v2 con QR, allowlist y la placa 2,8" con voz/batería. La app ya envía `pkg`/verificación y el QR completo.
- **Publicación en Play** mediante pruebas internas, para que Play Protect deje de advertir al instalar.
- **Confirmaciones oficiales**, con un proveedor contratado, sandbox y firmas documentadas. Una observación nunca asciende a pago confirmado sin esa evidencia.
- **Validación por correo (opcional)**: la app solo consulta las observaciones que ya entraron por correo, con un token de dispositivo revocable. El texto de las notificaciones nunca sale del teléfono. Seguimiento en [#21](https://github.com/ASSSIE-SAS/qr-libre/issues/21).

## Cuenta personal y registro del comercio (opcional)

La app sigue funcionando sin internet y sin cuenta. La cuenta personal y el registro del comercio son opcionales:

- **Cuenta personal:** te registras con tu correo personal y un código de 6 dígitos. La cuenta guarda tu correo, tu nombre y una sesión revocable; el avatar se queda solo en el teléfono.
- **Registro del comercio (correo de validación):** es un correo aparte, que puede ser distinto del correo de tu cuenta. Se verifica con su propio código de 6 dígitos y vincula un token de dispositivo revocable a este teléfono.

El registro del comercio funciona así:

1. El banco manda un correo por cada pago.
2. Lo reenvías a tu **dirección de ingesta** (no es tu token).
3. El servicio lo guarda como observación `unverified`.
4. Vinculas este teléfono con el **código de emparejamiento** (o desde tu cuenta) y la app lee solo tus observaciones.

El token no se usa para reenviar: identifica tu comercio para consultar tus pagos, es revocable y se guarda protegido en el servidor. La app lo guarda en el Keystore del teléfono y no sube el texto de las notificaciones.

Un correo no es una confirmación bancaria: es una observación con procedencia. La app lo mostrará como **“observado por correo”**, nunca como pago confirmado.

## Privacidad

La política completa está en [asssie.co/qr-libre/privacidad](https://www.asssie.co/qr-libre/privacidad).

En corto: los avisos se leen y se guardan en el teléfono y no se envían a ningún servidor. La app usa internet para la cuenta personal opcional, la validación por correo (si la activas), consultar si hay una versión nueva, descargar la actualización cuando la pides y, con el teléfono vinculado, enviar el último fallo (tipo y traza, sin el mensaje) y el estado del teléfono, sin datos personales en la consulta de versión. La cuenta guarda tu correo personal, nombre y una sesión revocable cifrada en el Keystore; el correo de validación es un dato separado verificado con su propio código. El avatar se guarda solo en el teléfono. En la validación lee las observaciones que ya llegaron por correo con un token de dispositivo revocable, guardado en el Keystore; nunca sube el texto de tus notificaciones. Con el teléfono vinculado, Google (Firebase) recibe un identificador de la app para poder despertarla con un aviso vacío. Si emparejas un segundo teléfono o una pantalla, solo el monto del pago, la app, la hora y un identificador del crédito salen por Bluetooth, cifrados con AES-128-GCM; el texto del aviso nunca cruza. El código está aquí para que puedas comprobarlo.

![Privacidad](.github/assets/privacy.png)

## Publicar una versión

1. Sube `versionCode` y `versionName` en `android/app/build.gradle.kts` (la lite agrega el sufijo `-lite` sola).
2. Compila las dos ediciones firmadas:
   - **Piloto / prueba controlada** (conserva el banner de desarrollo y, en la edición completa, muestra *Registro del comercio* y *Emparejamiento* como «Próximamente» y no menciona la pantalla externa):
     ```bash
     cd android
     QR_LIBRE_KEYSTORE_PROPERTIES=/ruta/keystore.properties \
       ./gradlew test assembleFullRelease assembleLiteRelease
     ```
   - **Versión estable** (agrega `-Pqrlibre.stable=true` para apagar el banner de desarrollo y una propiedad por cada función que ofrezca la edición completa: `-Pqrlibre.email=true` para la validación por correo, `-Pqrlibre.speaker=true` para el modo de dos teléfonos y `-Pqrlibre.display=true` cuando salga la pantalla externa):
     ```bash
     cd android
     QR_LIBRE_KEYSTORE_PROPERTIES=/ruta/keystore.properties \
       ./gradlew test assembleFullRelease assembleLiteRelease \
       -Pqrlibre.stable=true -Pqrlibre.email=true \
       -Pqrlibre.speaker=true
     ```

   Una función sin su propiedad queda oculta en la edición completa, pero quien ya la usa conserva el acceso después de actualizar. En la lite, la validación por correo está siempre disponible. En `debug` están todas encendidas.
3. Antes de publicar, comprueba que cada APK conserve la firma de su edición anterior. Desde la raíz del repositorio, ejecuta para cada edición:
   ```bash
   python3 .github/scripts/check-upgrade-signing.py /ruta/apksigner /ruta/anterior.apk /ruta/candidata.apk
   ```
   Debe terminar con código 0 y `Signing certificate continuity passed`. Si la firma cambia, no publiques: las instalaciones existentes no podrían actualizarse normalmente.
4. Conserva el mapa de R8 de cada edición para desofuscar trazas de producción: quedan en `android/app/build/outputs/mapping/fullRelease/mapping.txt` y `android/app/build/outputs/mapping/liteRelease/mapping.txt`.
5. Publica **dos releases**, una APK cada una: `v<versión>-android` (full) y `v<versión>-lite-android` (lite), y adjunta el `mapping.txt` correspondiente con el nombre `mapping-<versión>-<full|lite>.txt` (`gh release upload <tag> ...`). La auditoría solo cuenta `*.apk`, así que un `.txt` adjunto no la rompe.
6. Avisa al servicio de versiones que hay una versión nueva (paso fuera de este repositorio). Las apps instaladas muestran el aviso de versión nueva y descargan el APK desde `/v1/app/apk` en `api.asssie.co`; si la versión vieja deja de ser segura, ese mismo servicio puede marcar la actualización como obligatoria.
7. Actualiza los enlaces de Descarga de este README.

El aviso de versión existe desde la 0.8.1: una 0.8.0 no puede avisar que hay una 0.8.1.

## Contribuir

Toda contribución empieza con una issue: `main` está protegida y no acepta push directo. El flujo, las ramas y lo que nunca se sube están en [`CONTRIBUTING.md`](CONTRIBUTING.md).

Lo más útil que puedes aportar, si conoces de cerca cómo llegan estos avisos en Colombia: **textos reales de notificaciones, anonimizados**, de bancos y billeteras que todavía no tienen parser.

## Licencia

[MIT](LICENSE). Un proyecto de ASSSIE SAS.

---

**In English.** QR Libre is a free, open-source Android app that speaks payment notifications out loud for small merchants. It reads only the apps you choose, announces incoming amounts (never the full notification text), keeps a local history, and can send only the payment amount, source app and time over encrypted Bluetooth to a second phone or a 2.8" ESP32 display; a paired speaker also syncs the recent received payments from the main phone. It also includes a monthly 4×1000 estimate per account in the Cuentas tab. It works without an account; the optional personal account (personal email, name, revocable session) only unlocks profile editing and linking email notices. The avatar stays on the phone. No ads, and no data sent to servers except the optional account and email validation. The app uses the internet for the optional account, the optional email validation (the business validation email is verified separately and can differ from the account email), for a version check without personal data, and to download an update only when you ask for it. With validation, the merchant forwards bank emails to their ingest address, and the app only reads those observations with a revocable device token kept in the Android Keystore. Only on a linked phone, Firebase (Google) wakes the app with an empty push; notification text never leaves the phone. A project by ASSSIE SAS. MIT licensed.
