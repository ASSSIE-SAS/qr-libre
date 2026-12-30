# Feature: rediseño de Mi cuenta

Objetivo: que Mi cuenta diga de un vistazo quién es la cuenta, qué se guarda
y qué se sincroniza, con estados claros y acciones ordenadas.

Rama: `feat/account-redesign` sobre `main` (`a292141`). Runner: Gradle desde
`android/` con `ANDROID_HOME=/Users/erik/Library/Android/sdk`; verificación
también con `npm run verify` si se toca la landing (no en esta tarea).

## Specs

- **S1.** Con sesión, el encabezado muestra foto, nombre y correo. Tocar la
  foto abre el selector; el área táctil sigue la forma del círculo. El correo
  de la cuenta se muestra sin sello «Verificado».
- **S2.** El nombre es una fila que abre un diálogo con «Cancelar» y «Guardar»;
  se quita el botón fijo «Guardar cambios». Si falla el guardado, el diálogo
  sigue abierto con lo escrito y el error. Cargar el perfil no pisa un nombre
  en edición.
- **S3.** La foto muestra progreso al procesarla y un error claro si no se
  puede leer o guardar; sólo actualiza el avatar si el guardado funcionó. Si el
  selector no está disponible, también muestra el error.
- **S4.** La sección «En todos tus teléfonos» explica que el nombre, la foto, el
  tema, las horas del turno y ocultar saldo siguen a la cuenta, y que no se
  suben los pagos leídos de notificaciones, el historial, el parlante
  emparejado ni la clave Bre-B. No muestra «Sincronizado».
- **S5.** «Avisos del banco por correo» reemplaza a «Correo de validación».
  Muestra el correo vinculado o la acción de vincular. Mientras carga muestra
  un indicador; si falla muestra el error y «Reintentar», sin decir «Sin
  vincular».
- **S6.** «Cerrar sesión» es neutro (botón y confirmación del diálogo).
  «Eliminar cuenta» va aparte, al final, y es la única acción en rojo; la
  acción de desvincular el comercio también es neutra.
- **S7.** Sin sesión: título, una frase con el beneficio y el botón «Iniciar
  sesión» visibles sin desplazarse, sin campos apagados ni foto desvanecida.
  Se mantienen el aviso de que la app funciona sin cuenta y el de sesión
  vencida.
- **S8.** Estados: cargando, error con «Reintentar», sin internet (mismo
  `Unavailable` con el texto de conexión), guardando y guardado. Con error se
  siguen viendo el último nombre y la foto.
- **S9.** Se borran los textos sin uso `account_edit_email`,
  `account_email_linked`, `account_saved` y `account_email_link` en los tres
  idiomas, y los que queden sin uso por el rediseño (`account_email_verified`,
  `account_email_account`). Se conservan las traducciones equivalentes en
  español, inglés y chino.
- **S10.** Límites: sólo interfaz. No cambian rutas del servidor, permisos,
  dependencias, textos legales ni `LEGAL_VERSION`. No cambia cuándo se
  sincroniza (`data/sync/`) ni el recorrido de entrar o eliminar cuenta. No se
  ofrece «Quitar foto». Se usan `QrLibreColors`, `FlatCard` y `BackHeader`; se
  ve bien en tema claro y oscuro.
- **S11.** Se comprueba en full y lite, en español, inglés y chino, en 360 dp
  con letra al 200 %, con TalkBack (cada acción una vez, áreas de 48 dp o más).
  Pruebas unitarias: cargar el perfil no pisa un nombre en edición, fallo al
  guardar conserva lo escrito y reintentar vuelve a cargar. Desde `android/`:
  `./gradlew test assembleDebug detekt ktlintCheck`,
  `python3 scripts/check_file_sizes.py` y
  `python3 scripts/check_boundaries.py` en verde. El PR trae capturas de antes
  y después con datos de ejemplo, nunca cuentas reales.

## Tareas

- **T1.** Estado de la pantalla con dependencias inyectables (carga, error,
  reintento, diálogo de nombre, foto) y pruebas unitarias. — hecho
  (`AccountScreenState.kt`, `AccountLocalStore`, `AccountGateway`,
  `AccountScreenStateTest`).
- **T2.** Componentes nuevos del rediseño en archivos separados (encabezado,
  diálogo de nombre, sección de sincronización, avisos del banco, sesión,
  bloqueo) y `AccountScreen`. — hecho.
- **T3.** Textos en es/en/zh, limpieza de textos sin uso y estilos de tema
  claro/oscuro. — hecho.
- **T4.** Verificación: Gradle, detekt, ktlint, ratchet y fronteras.
  — hecho: `./gradlew --offline test assembleDebug :app:detekt :app:ktlintCheck`
  en verde; `check_file_sizes.py` y `check_boundaries.py` en verde.
- **T5.** Capturas de antes y después con datos de ejemplo; PR. — hecho
  (`.github/assets/account-redesign/`). PR pendiente de revisión.

## Log

- **L1.** "ahora quedo aca el issue
  https://github.com/ASSSIE-SAS/qr-libre-official/issues/13 y procede"
- **L2.** Decisiones de implementación: «sin internet» usa el mismo
  `AccountProfileResult.Unavailable` con el texto actual de conexión, sin
  permiso ni detección de red nuevos (límite «sólo interfaz»). El estado de la
  pantalla se separa de Android con interfaces para probar carga, guardado y
  reintento. Se quitan el sello «Verificado» y la etiqueta «Correo de la
  cuenta»; se agrega «el historial» a lo que no sale del teléfono.
- **L3.** Verificación manual en emulador `qrlibre` (Android 15, full debug):
  sesión de ejemplo `revisor@qrlibre.example`; probado guardar nombre con
  error sin red (el diálogo conserva lo escrito) y éxito con «Guardado»;
  estado de carga con error y «Reintentar»; tema oscuro; 360 dp con letra al
  200 %; cerrar sesión y vista bloqueada. Capturas en
  `.github/assets/account-redesign/`.
