# Actualización dentro de la app (modal + instalación) — diseño

Reemplazar el modal actual de versión nueva (que abre GitHub en el navegador)
por un modal como el mockup y que **Actualizar ahora** descargue e instale el
APK desde la propia app, sin perder configuraciones. El backend entrega la
actualización (enfoque B, elegido el 2026-12-18) para que la app siga hablando
solo con `api.asssie.co`. Aplica a las ediciones full y lite.

## Estado actual

- Backend (repositorio privado): `GET /v1/app/version` devuelve
  `minimum_version`, `latest_version`, `update_url`, `message` y `notice`
  (`VersionPolicy` en `src/main.rs`, `app_version` en `src/api.rs`). La ruta es
  pública y está exenta de `require_auth` y de `enforce_app_version`.
- App: `BackendClient.appVersion()` lee ese JSON. `QrLibreApp` (al abrir) y
  `SettingsScreen` (buscar actualizaciones) muestran un `AlertDialog` con
  título, mensaje y botón **Descargar** que abre la release de GitHub con
  `openUpdate` + `updateUrl`. `UpdatePromptStore` recuerda el descarte 24 h;
  `isNewerVersion(info.minimum, ...)` vuelve la actualización obligatoria.
  Los textos viven en `res/values/strings.xml`, `values-en` y `values-zh`.
  `EmailWatchService` usa `update_title` como título de una notificación de
  versión mínima.
- Reglas: `AGENTS.md` dice que la app habla únicamente con
  `https://api.asssie.co` y `BackendClient` desactiva redirecciones; los
  permisos se auditan contra `.github/release-permissions.txt`; el README y la
  política de tratamiento describen usos de internet y permisos.

## Alcance

- Nuevo modal compartido por el chequeo de arranque y el de Ajustes, con el
  contenido del mockup: marca, título, versión nueva, explicación, **Novedades
  de esta versión** (2–3 líneas cortas), **Actualizar ahora**, **Ahora no**
  (salvo actualización obligatoria) y **Versión actual**.
- **Actualizar ahora** descarga el APK de la edición que corre (full/lite)
  desde el backend, lo verifica y lo entrega al instalador de Android
  (`PackageInstaller`), con confirmación del sistema. Los datos de la app se
  conservan.
- Backend: novedades cortas y APK por edición en la consulta de versión y una
  ruta pública que entrega el APK.
- Permiso `REQUEST_INSTALL_PACKAGES`, textos aparentes, política, README y
  lista de permisos de release actualizados.

## No objetivos

- Google Play / Play In-App Updates, publicación en Play ni instalación
  silenciosa fuera de la confirmación estándar de Android.
- Descargas o actualizaciones en segundo plano, parches delta, reanudación de
  descargas, cuentas o identificadores de dispositivo en el updater.
- Cambiar la política de versión mínima, el proceso de publicación de releases
  de GitHub ni la detección de pagos.
- Agregar hosts de red a la app o dependencias que sumen permisos.

## Anti-objetivos

- Que la app hable con `github.com`, `objects.githubusercontent.com` u otro
  host distinto de `api.asssie.co`.
- Aceptar una URL de descarga arbitraria desde la respuesta o desde un query.
- Instalar un APK sin verificar hash, tamaño, paquete, versión y firma.
- Instalar la edición lite sobre full o viceversa, o permitir un downgrade.
- Perder datos/configuración, descargar sin que el dueño toque **Actualizar
  ahora**, o bloquear la app si el updater falla.
- Convertir el backend en proxy abierto o romper apps viejas.

## Enfoques considerados

1. **GitHub directo (descartado).** La app baja el APK de la release y lee las
   novedades de la API de GitHub. Es menos código y no toca backend, pero suma
   hosts y un segundo perímetro a la app, rompe la regla de host único, expone
   la IP del teléfono a GitHub y depende de sus límites y nombres de asset.
2. **Backend entrega la actualización (elegido).** La app sigue hablando solo
   con `api.asssie.co`; el backend resuelve la release fija de GitHub, expone
   novedades cortas y entrega el APK. Más trabajo, pero control central,
   auditabilidad y fallback limpio.
3. **Solo cambiar el modal (descartado).** Mantiene el botón que abre GitHub
   en el navegador; no cumple “actualizar directamente desde la aplicación”.

## Decisiones tomadas

- Se reemplaza el modal existente; no se crea una pantalla nueva. Ambos puntos
  de entrada (arranque y Ajustes) usan el mismo modal.
- **Novedades**: hasta 3 líneas cortas (≤ 80 caracteres cada una, texto plano
  sin Markdown) derivadas de las notas de la release en GitHub. El backend las
  extrae del primer elemento de cada bullet (si el bullet arranca con
  `**Título**: …`, usa `Título`; si no, la primera oración recortada en límite
  de palabra). Si no hay notas, la sección no se muestra.
- El APK se entrega por el backend; el `message` del backend se mantiene como
  cuerpo personalizado cuando no está vacío (comportamiento actual).
- Si la respuesta no trae datos del APK (backend viejo o metadatos no
  disponibles), el botón principal vuelve al flujo actual de abrir la release
  en el navegador. Si falla la descarga/verificación/instalación, se muestra el
  error, **Reintentar** y, como alternativa, el enlace validado al navegador.
- La actualización obligatoria (`minimum_version` más nueva) mantiene el modal
  no descartable y sin **Ahora no**.
- Se corrige el texto legal y el README para mencionar la descarga de
  actualizaciones y el permiso de instalar apps desconocidas, **sin subir
  `LEGAL_VERSION`** (decisión del dueño el 2026-12-18): no se vuelve a pedir
  aceptación a quien ya aceptó.

## Backend

### Contrato `GET /v1/app/version?edition=full|lite`

`edition` es opcional; sin valor se comporta como `full` (compatibilidad con
apps viejas, que ignoran los campos nuevos). Un valor desconocido responde
`400`. La respuesta conserva todos los campos actuales y suma dos opcionales:

```json
{
  "minimum_version": "0.0.0",
  "latest_version": "0.8.16",
  "update_url": "",
  "message": "",
  "notice": { "id": "…", "text": "…" },
  "notes": ["Cuentas y Radar 4×1000", "Sincronización del parlante"],
  "apk": {
    "path": "/v1/app/apk?edition=full&version=0.8.16",
    "sha256": "<64 hex en minúsculas>",
    "size": 3759987
  }
}
```

- `notes`: arreglo de 0..=3 strings cortos, ya saneados; nunca `null` si se
  puede calcular (si no, se omite o queda vacío).
- `apk`: objeto o ausente/null. `path` siempre es una ruta relativa del mismo
  host e incluye la versión exacta cuyos `sha256`/`size` se anuncian;
  `sha256` es el digest del asset; `size` en bytes.
- Los campos se calculan a partir de la release `v<LATEST_APP_VERSION>-android`
  (full) o `v<LATEST_APP_VERSION>-lite-android` (lite) del repositorio fijo
  `ASSSIE-SAS/qr-libre`, obtenida de la API de GitHub y cacheada. Si GitHub
  falla o no hay asset/digest, `notes` queda vacío y `apk` ausente: la consulta
  de versión debe seguir respondiendo con los campos de siempre y con timeout
  acotado (no bloquear el arranque de las apps).

### Contrato `GET /v1/app/apk?edition=full|lite&version=<latest>`

- Pública, sin token, exenta de `enforce_app_version` y de `require_auth` como
  `/v1/app/version` (una app por debajo del mínimo también debe poder bajar la
  actualización). `edition` es obligatoria; valor faltante/desconocido → `400`.
- `version` debe coincidir con `LATEST_APP_VERSION`; si no coincide (la
  versión cambió entre la consulta y la descarga, o se retiró una release),
  responde `409` sin bytes. La app, ante `409`, vuelve a consultar
  `/v1/app/version`, actualiza el modal y reintenta con los metadatos nuevos.
  Así un `sha256`/`size` anunciado siempre corresponde a los bytes servidos y
  no se puede pedir una versión retirada.
- Solo sirve el APK de la release fijada por `LATEST_APP_VERSION` y la edición
  pedida; la URL de origen se deriva siempre del repo y tag fijos (nunca de un
  parámetro). Debe haber exactamente un asset `.apk`; si no, `404`/`503`.
- Verifica tamaño y digest SHA-256 contra los metadatos de GitHub antes de
  servirlo; responde `200` con `Content-Type:
  application/vnd.android.package-archive` y `Content-Length`, o
  `502`/`503` si no se pudo obtener un APK íntegro. Nunca cachea ni sirve un
  archivo que no coincida con el digest.
- Cachea metadatos de release y bytes del APK en el servidor, acotado por
  edición y versión (unos pocos MB), para no volver a GitHub en cada descarga;
  se invalida al cambiar `LATEST_APP_VERSION` o ante error de integridad.
- Los logs de request (que ya registran solo path y estado) no agregan datos
  personales ni query strings; la métrica de ruta debe usar una clase fija.

### Backend: pruebas y operación

- Inyectar una fuente de releases (trait) para probar sin red: extracción de
  notas (bullets, negrita, textos largos, sin bullets), selección de edición y
  tag, parser de campos nuevos, `400` de edición inválida, `409` cuando
  `version` no coincide con `LATEST_APP_VERSION`, exención de auth y versión
  mínima, fallback ante fallo de GitHub, verificación de digest/tamaño y caché.
- No cambia el contrato de `MIN_APP_VERSION`, `LATEST_APP_VERSION`,
  `UPDATE_URL` ni `UPDATE_MESSAGE`. Se documenta en `DEPLOY.md` el nuevo
  endpoint y que las release deben existir en GitHub con su `.apk` y notas
  antes de actualizar `LATEST_APP_VERSION`.

## App

### Cliente y datos

- `AppVersionInfo` suma `notes: List<String>` y `apk: UpdateApk?` opcionales
  (`path`, `sha256`, `size`). El parser ignora campos inválidos (hash que no
  sea 64 hex, tamaño ≤ 0, path que no sea el esperado) y deja `apk = null`.
- La consulta de versión envía `edition=full|lite` según `BuildConfig.LITE`.
  El cliente solo acepta como `apk.path` la ruta esperada del mismo host
  (`/v1/app/apk?edition=<edición que corre>&version=<latest>`); la URL final se
  arma con `BACKEND_BASE_URL`, HTTPS y sin redirecciones. Ante `409` vuelve a
  consultar versión y actualiza el modal antes de reintentar.

### Modal

- Composable único compartido por `QrLibreApp` y `SettingsScreen`:
  - marca “QR Libre” + “by ASSSIE” (reutilizar la imagen/estilo de marca
    existente),
  - título “Actualización disponible”,
  - cuerpo: `message` del backend si no está vacío; si no, “Hay una nueva
    versión de QR Libre (X). Actualiza directamente desde la aplicación sin
    perder tus configuraciones.”,
  - “Novedades de esta versión” con viñetas `notes` (se omite si no hay),
  - botón principal **Actualizar ahora** (o **Descargar** si no hay APK),
  - **Ahora no** solo si no es obligatoria,
  - pie “Versión actual: X” con la versión instalada.
- Estados del modal: listo, descargando (progreso o indeterminado), verificando,
  esperando confirmación del instalador, error (con **Reintentar** y fallback
  al navegador). Mientras descarga/instala no se descarta; en obligatoria no se
  puede cerrar. “Ahora no” mantiene el descarte de `UpdatePromptStore` y su
  recordatorio de 24 h.
- Strings nuevos en es/en/zh; `update_title` sigue sirviendo a
  `EmailWatchService` (revisar que su uso como notificación siga siendo claro).

### Descarga, verificación e instalación

- Permiso `REQUEST_INSTALL_PACKAGES` en el manifiesto principal (ambas
  ediciones), actualizado en `.github/release-permissions.txt`, README y textos
  legales (la política suma la descarga de actualizaciones). Se mantiene la
  regla de host único. `LEGAL_VERSION` no cambia.
- Antes de instalar, si `PackageManager.canRequestPackageInstalls()` es falso,
  abrir `ACTION_MANAGE_UNKNOWN_APP_SOURCES` para el paquete y al volver
  reintentar.
- Descargar a un archivo temporal en `cacheDir`, con timeout, límite de
  tamaño y cancelación si supera `size`; calcular SHA-256 mientras se escribe y
  comparar con `apk.sha256`.
- Con el APK descargado, verificar con `PackageManager.getPackageArchiveInfo`:
  mismo `applicationId` que la edición instalada, `versionCode` mayor al
  instalado y certificado de firma igual al certificado de la app instalada.
  Si algo falla, borrar el temporal y mostrar error sin ofrecer instalar.
- Instalar con `PackageInstaller`: sesión `MODE_FULL_INSTALL`, copiar el APK,
  `commit` con `PendingIntent` a un receptor que maneje confirmación del
  usuario (`STATUS_PENDING_USER_ACTION`), éxito y fallos; limpiar archivo
  temporal y sesión al terminar. Los datos y ajustes se conservan porque es
  una actualización normal de la misma app y firma.
- Builds de desarrollo con otra firma no podrán instalar un release: se
  muestra error (no se intenta saltar la verificación).

### App: pruebas

- Unitarias: parseo de `AppVersionInfo` con `notes`/`apk` válidos e inválidos;
  validación de `apk.path`; cálculo de hash; estado del modal y mensajes;
  verificación de metadatos del APK aislada del `PackageManager`; paridad de
  strings en es/en/zh.
- Manual en dispositivo: actualización desde la versión anterior; permiso de
  instalar apps desconocidas la primera vez; cancelar la confirmación del
  sistema; datos/emparejamiento/historial intactos tras actualizar; forzada sin
  “Ahora no”; error de red con reintento y fallback al navegador; lite no
  acepta full y viceversa; APK alterado rechazado.

## Orden de despliegue y rollback

1. Desplegar backend con los campos y endpoint nuevos (las apps viejas ignoran
   lo agregado; sin assets o con GitHub caído responden igual que hoy).
2. Publicar la app con el modal y updater (issue + PR + release). Los usuarios
   de 0.8.15 hacen una última actualización por navegador; desde esta versión
   en adelante se actualizan desde el modal.
3. Actualizar `LATEST_APP_VERSION` cuando el APK y las notas de la release ya
   existan. Rollback: si el APK/endpoint falla, la app ofrece reintento y el
   enlace al navegador; volver `LATEST_APP_VERSION` atrás restaura el aviso
   anterior sin tocar la app.

## Riesgos

- Ancho de banda del servidor de casa al servir ~4 MB por actualización: se
  mitiga con caché en el backend y, si crece el piloto, CDN delante.
- Dependencia de GitHub desde el backend: se acota con timeouts, caché y
  fallback que no rompe el aviso de versión.
- El permiso de instalar apps desconocidas y la confirmación del sistema
  agregan fricción una vez; es el costo de no usar Play.
- Diferencias de fabricantes en el flujo de `PackageInstaller` / ajustes de
  instalación: cubrir con prueba manual en los teléfonos del piloto.

## Lo que queda al builder

- Nombres de módulos/archivos y detalles internos de Rust (cliente GitHub,
  caché, stream) y Kotlin (descargador, verificador, sesión de instalación,
  receptor), sin cambiar los contratos de arriba.
- Estilo visual fino del modal con los tokens existentes, progreso exacto y
  textos definitivos en es/en/zh.
- Cobertura exacta de tests y los ajustes necesarios en el workflow de release
  de la app para que el APK y sus notas existan antes de subir
  `LATEST_APP_VERSION`.
