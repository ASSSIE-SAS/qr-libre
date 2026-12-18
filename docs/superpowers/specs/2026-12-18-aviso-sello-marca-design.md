# Aviso remoto, sello de versión oficial y marca ASSSIE — diseño

## Intención

Que la app pueda mostrar mensajes que se activan desde el servicio de
versiones, que el usuario vea si su instalación es una versión oficial de
ASSSIE y que la marca `by ASSSIE` y el canal de TikTok `@devconhijos` estén
presentes en el arranque y en los lugares visibles de la app.

## Alcance

- **Sello de verificación** en la app cuando el APK está firmado con el
  certificado de release de ASSSIE.
- **Aviso remoto** descartable, entregado junto con la consulta de versión.
- **Imagen `by ASSSIE`** para el splash y reuso de la marca en onboarding y
  Ajustes.
- **Enlace de TikTok** `@devconhijos` en onboarding y Ajustes.

## Fuera de alcance

- No se agrega una cuenta, login ni identificador de dispositivo a la
  consulta de versión.
- No se agregan notificaciones push, sondeo en segundo plano ni pedidos de
  red nuevos: el aviso viaja en la misma consulta de versión que ya existe.
- No se cambian los textos legales ni la declaración de procesadores.
- No se cambia el sistema de actualización forzada (`MIN_APP_VERSION` /
  `LATEST_APP_VERSION`).
- La configuración operativa del servicio de versiones vive en su
  repositorio privado; este documento solo fija el contrato que consume la
  app.

## Enfoques considerados

1. **Elegido — aviso en la respuesta de versión + sello local.** El
   servicio agrega un objeto `notice` a la respuesta que la app ya consulta
   al abrir. El sello se calcula en el teléfono comparando la huella
   SHA-256 de la firma del APK con el certificado de release de ASSSIE.
   Reusa la consulta existente, no agrega dependencias ni superficie de
   administración, y funciona sin conexión para el sello.
2. **Mensaje administrado por base de datos y endpoint admin.** Permite
   cambiar el aviso sin reiniciar el servicio, pero suma migración, ruta
   administrativa y más código para un aviso que cambia poco.
3. **Aviso firmado con Ed25519.** Da autenticidad adicional al mensaje,
   pero suma manejo de llaves y verificación criptográfica; HTTPS con
   anclas del sistema ya cubre el transporte y no hay un secreto que
   comprometer.

## Diseño

### 1. Sello de versión oficial

- La app lee la huella SHA-256 de su propio certificado de firma (misma
  técnica que `ProviderVerifier` ya usa para apps de bancos).
- La huella esperada es la del certificado de release de ASSSIE SAS (la
  misma para las ediciones full y lite). Se guarda como constante en el
  código y se cubre con test unitario.
- Si la huella coincide, la app muestra un sello con ícono de verificación y
  el texto “Versión oficial de ASSSIE” en Ajustes (sección Legal y versión) y
  en la primera pantalla del onboarding.
- Si no coincide (build de desarrollo u otra firma), el sello no aparece; no
  se muestra un sello falso ni se bloquea la app.
- La comprobación es local, sin red y sin enviar datos.

### 2. Aviso remoto desde el servicio de versiones

Contrato público de la respuesta `GET /v1/app/version` (compatible hacia
atrás):

```json
{
  "minimum_version": "0.0.0",
  "latest_version": "0.8.16",
  "update_url": "",
  "message": "",
  "notice": { "id": "2026-12-18-oficial", "text": "Estás usando una versión oficial de ASSSIE." }
}
```

- `notice` es opcional; si falta, es `null` o `text` está vacío, la app no
  muestra nada.
- La app parsea `notice` dentro de `AppVersionInfo`. La consulta sigue
  haciéndose una sola vez al abrir y solo después de aceptar los términos
  vigentes, como hoy.
- El aviso se muestra como una tarjeta descartable en la pantalla de inicio
  (Inicio), con botón “Entendido”. No bloquea el uso y no tapa el historial.
- Al descartarlo, la app guarda el `id` del aviso en preferencias locales.
  El mismo `id` no vuelve a mostrarse; un `id` nuevo sí.
- Si el servicio devuelve un aviso distinto con el mismo `id`, la app
  actualiza el texto visible; el descarte se asocia al `id`.
- El servicio de versiones entrega `notice` a partir de su configuración de
  entorno; el detalle de variables, despliegue y tests se versiona en el
  repositorio privado del servicio.

### 3. Imagen `by ASSSIE` y splash

- Se crea una imagen de marca `by ASSSIE` que respeta la identidad aprobada
  (lime `#C8FF00`, negro `#000000` y la tipografía Geist disponible en la
  app). Se guarda el recurso Android y su fuente editable en
  `assets/branding/`.
- **Android 12+**: la imagen se muestra como branding image del splash del
  sistema (`windowSplashScreenBrandingImage`), debajo del ícono.
- **Android 11 y anteriores**: el splash usa un fondo con la misma imagen de
  marca para que el arranque no sea solo una pantalla en blanco.
- La imagen `by ASSSIE` también aparece como pie de marca en el onboarding
  y en Ajustes.
- Se respetan los textos en es/en/zh y el contraste existente.

### 4. TikTok

- Canal: `https://www.tiktok.com/@devconhijos` (usuario `@devconhijos`).
- Se muestra como fila “TikTok” con detalle `@devconhijos` en Ajustes
  (sección Legal y versión o sección propia de marca) y como texto en el pie
  del onboarding.
- El enlace abre el navegador solo por acción explícita del usuario; la URL
  es fija y HTTPS, nunca proviene del servicio. La app no hace pedidos de
  red propios para esto.

## Criterios de aceptación

- `GET /v1/app/version` con `notice` válido devuelve el aviso al cliente y
  sin `notice` mantiene el contrato actual.
- La app parsea `notice`, lo muestra una vez por `id`, lo oculta al
  descartarlo y lo vuelve a mostrar si cambia el `id`.
- Un APK firmado con el certificado de release de ASSSIE muestra el sello;
  uno firmado con otra llave no.
- El splash muestra “by ASSSIE” en Android 12+ y en versiones anteriores.
- `@devconhijos` aparece en onboarding y Ajustes, y abre el canal solo al
  tocarlo.
- Tests unitarios nuevos/actualizados en app y servicio; builds full y lite
  compilan.
- Sin referencias nuevas a infraestructura o configuración interna del
  servicio en el repositorio público.
