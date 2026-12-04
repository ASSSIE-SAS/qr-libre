# QR Libre

**Tu pago suena. Tu negocio sigue.**

Una app de Android, gratuita y de código abierto, que avisa en voz alta cuando entra un pago por QR. Para el comerciante que no puede dejar de atender para mirar el celular.

Un proyecto de [ASSSIE SAS](https://www.asssie.co) · [asssie.co/qr-libre](https://www.asssie.co/qr-libre)

![QR Libre: inicio, QR, historial y ajustes](.github/assets/hero.png)

---

## Descarga

**Versión 0.6.0** · Android 8.0 o superior · no está en Play Store.

**[Descargar la APK firmada](https://github.com/ASSSIE-SAS/qr-libre/releases/download/v0.6.0-android/QR-Libre-0.6.0-signed.apk)** · [Todas las versiones](https://github.com/ASSSIE-SAS/qr-libre/releases)

Se instala a mano. Al abrir el archivo, Android pide permiso para instalar apps de esta fuente, y Play Protect advierte que la app puede leer datos sensibles. La advertencia es correcta y es el punto: la app lee notificaciones, y no viene de Play Store. No es un análisis del código; es un aviso de procedencia.

Si venías de una compilación de depuración, desinstala antes de instalar esta: la firma cambia y Android no deja actualizar entre firmas distintas.

## Estado

Beta, en pruebas. No está en Play Store y no hay fecha para estarlo.

> **0.6.0:** el enlace Bluetooth usa frames cifrados con AES-GCM y sin texto de
> la notificación. Actualiza los dos teléfonos y vuelve a emparejar; una 0.5.1 no
> puede hablar con una 0.6.0.

Lo que sigue es lo que la versión 0.6.0 hace de verdad, y lo que deliberadamente no hace.

## Lo que resuelve

| Lo que pasa en el mostrador | Lo que hace QR Libre |
| --- | --- |
| No podés dejar de atender para mirar el celular | Anuncia en voz alta el monto, no el texto completo |
| El aviso se pierde entre notificaciones | Lee solo las apps que marcás; las demás se ignoran |
| Un envío no es un cobro | Distingue abono de débito y no anuncia envíos |
| El segundo teléfono o la pantalla no deben ver el texto | Manda solo el monto y la app de origen, cifrados |
| No querés depender de una cuenta ni de internet | Todo local: sin cuenta, sin red, sin servidores |

## Qué hace

- **Lee los avisos que ya llegan al teléfono**, solo de las apps que tú marques. Los avisos de las demás se ignoran.
- **Solo anuncia lo que entra.** Distingue abonos de débitos: un envío no se anuncia y no aparece en el historial del día.
- **Dice el monto, no el texto completo.** «Aviso de pago, 1.000 pesos», con un tono corto y una vibración antes de la voz. El segundo teléfono o la pantalla reciben solo el monto y la app de origen, cifrados.
- **Historial local** con el total del día, que puedes ocultar con un toque, el detalle de cada aviso y su copia al portapapeles.
- **Exporta el historial a JSON**, para llevarlo a otro lado.
- **La llave Bre-B** se extrae del QR que cargues o escanees; no hay que escribirla a mano.
- **Dos teléfonos.** Uno captura los avisos y otro los anuncia, emparejados una vez por Bluetooth.
- **Pantalla externa 2,8" (en preparación).** Producto oficial: ESP32-32E de 2,8" con batería, parlante y QR Bre-B. La C3 de 1,44" queda como kit de validación. La app ya empareja y aprovisiona; el firmware v2 se está cerrando en `qr-libre-firmware#49`.
- **Español, inglés y chino**, con selector de idioma por app.

## Capturas

Primer arranque: el resumen y **Empezar**.

![Primer arranque: resumen y Empezar](.github/assets/onboarding.png)

| Inicio | QR | Historial |
| --- | --- | --- |
| ![Inicio](.github/assets/home.png) | ![QR](.github/assets/qr.png) | ![Historial](.github/assets/history.png) |
| **Ajustes** | **Emparejamiento** | **Privacidad** |
| ![Ajustes](.github/assets/settings.png) | ![Emparejamiento](.github/assets/pairing.png) | ![Privacidad](.github/assets/privacy.png) |

## Qué no hace

- **No confirma pagos.** Un aviso del banco es una observación, no un pago verificado. El comprobante y el saldo siguen siendo los del banco.
- **No se conecta a tu cuenta bancaria** ni consulta saldos ni movimientos.
- **No usa internet.** La app no declara `android.permission.INTERNET`, y la integración continua falla si alguien la agrega.
- **No manda nada a ningún servidor.** Los avisos se leen, se guardan y se dicen dentro del teléfono.
- **No pide cuenta, no muestra anuncios, no rastrea.**
- **No reemplaza el comprobante del banco.**

## Lo que prometemos

- **Sin cuenta.** Abrís la app y ya.
- **Sin anuncios, nunca.**
- **Sin internet.** La app no declara `INTERNET`; la CI falla si alguien la agrega.
- **Tu historial es tuyo.** Se guarda en el teléfono y no se envía a ningún servidor.
- **Honestidad con el dato.** Un aviso es una observación, no un pago confirmado.
- **Para todas las personas.** Voz, texto grande, alto contraste y etiquetas para TalkBack.
- **Cuida tus datos móviles.** Nada se actualiza en segundo plano.

## Permisos

| Permiso | Para qué |
|---|---|
| Acceso a notificaciones | Leer los avisos que llegan. Es el corazón de la app y se concede desde Ajustes, no al instalar. |
| `POST_NOTIFICATIONS` | La notificación fija del servicio que mantiene la voz viva. |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_CONNECTED_DEVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK` | Seguir anunciando con la pantalla apagada y la app cerrada. |
| `BLUETOOTH_SCAN`, `BLUETOOTH_CONNECT`, `BLUETOOTH_ADVERTISE` | Buscar y hablar con el otro teléfono o con la pantalla. |
| `BLUETOOTH`, `BLUETOOTH_ADMIN` | Lo mismo en Android 11 y anteriores, donde el permiso no está separado. |
| `VIBRATE` | La vibración que precede al aviso. |
| `CAMERA` | Escanear un código QR: la llave Bre-B y el QR que empareja los dos teléfonos. Solo se abre cuando tú pulsas escanear; también puedes cargar el código como imagen compartida, sin usar la cámara. |

No están `android.permission.INTERNET` ni la ubicación: el escaneo Bluetooth se declara `neverForLocation` para que no pueda implicar acceso a la ubicación.

## Cómo funciona

```
Teléfono que captura                      Teléfono que anuncia o pantalla
  NotificationListenerService
    └─ parser por app de origen
         └─ clasificación: abono, débito, desconocido
              └─ deduplicación
                   └─ Room (historial local)
                        ├─ TextToSpeech
                        └─ Bluetooth LE ──► frame cifrado (AES-128-GCM, sin texto)
                                              ├─ voz
                                              └─ monto en la pantalla
```

El frame que cruza Bluetooth lleva solo `id`, app, hora, veredicto, monto y un contador; nunca el título ni el cuerpo de la notificación. El contador persistente hace que un frame capturado no se pueda repetir. El aviso nunca asciende de categoría: se guarda y se dice como **observación**. Nada en este repositorio convierte una notificación en un pago confirmado.

Cuando hay una pantalla emparejada, el teléfono se queda callado y es la pantalla la que muestra el monto. Es una decisión del proyecto, no un defecto: en el mostrador solo debe sonar un sitio.

## Compilar

### La app

Requiere JDK 17 y el SDK de Android 35.

```bash
cd android
./gradlew testDebugUnitTest assembleDebug
```

La APK de depuración queda en `android/app/build/outputs/apk/debug/`.

Para firmar una versión de release necesitas tu propio keystore, fuera del repositorio. El proyecto lo busca en `keystore.properties` o en la ruta que indique `QR_LIBRE_KEYSTORE_PROPERTIES`. Sin ese archivo, la compilación de release usa la llave de depuración y lo avisa en el log; nunca falla por eso.

### El backend

El backend en Rust que ingiere avisos de correo y expone la API vive en el repositorio privado `qr-libre-backend` de la organización. No forma parte de este repositorio ni de su integración continua.

## Firmware

El firmware de la pantalla oficial ESP32-32E de 2,8" (y de la C3 de validación) vive en el repositorio privado `qr-libre-firmware` de la organización, junto con su protocolo de emparejamiento y sus instrucciones de compilación. No forma parte de este repositorio ni de su integración continua.

El lado público del contrato, que es el que implementa la app, está descrito en [`odd/tasks/esp32-display.md`](odd/tasks/esp32-display.md).

## Qué sigue

- **Cerrar el firmware v2**: AES-GCM, `counter`, provisioning v2 con QR, allowlist y la placa 2,8" con voz/batería. La app ya envía `pkg`/verificación y el QR completo.
- **Importar** un respaldo exportado: hoy la app solo exporta.
- **Publicación en Play** mediante pruebas internas, para que Play Protect deje de advertir al instalar.
- **Confirmaciones oficiales**, con un proveedor contratado, sandbox y firmas documentadas. Una observación nunca asciende a pago confirmado sin esa evidencia.
- **Sincronización opcional**, que el usuario habilita a mano, y nunca como requisito para que la app funcione.

## Privacidad

La política completa está en [asssie.co/qr-libre/privacidad](https://www.asssie.co/qr-libre/privacidad).

En corto: los avisos se leen y se guardan en el teléfono y no se envían a ningún servidor. La app no tiene permiso de internet. Si emparejas un segundo teléfono o una pantalla, solo el monto del pago y la app de origen salen por Bluetooth, cifrados con AES-128-GCM; el texto de la notificación nunca sale del teléfono. El código está aquí para que puedas comprobarlo.

## Contribuir

Toda contribución empieza con una issue: `main` está protegida y no acepta push directo. El flujo, las ramas y lo que nunca se sube están en [`CONTRIBUTING.md`](CONTRIBUTING.md).

Lo más útil que puedes aportar, si conoces de cerca cómo llegan estos avisos en Colombia: **textos reales de notificaciones, anonimizados**, de bancos y billeteras que todavía no tienen parser.

## Licencia

[MIT](LICENSE). Un proyecto de ASSSIE SAS.

---

**In English.** QR Libre is a free, open-source Android app that speaks payment notifications out loud for small merchants. It reads only the apps you choose, announces incoming amounts (never the full notification text), keeps a local history, and can send only the amount and source app over encrypted Bluetooth to a second phone or a 2.8" ESP32 display. No account, no ads, no internet permission, no data sent to servers. A project by ASSSIE SAS. MIT licensed.
