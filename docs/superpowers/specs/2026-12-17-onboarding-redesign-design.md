# Onboarding full y lite con el rediseño — diseño

Alinear el onboarding de QR Libre (full y lite) con el lenguaje visual nuevo
(cards, lima cítrico, Geist, jerarquía por tipografía) y con lo que la app ya
hace hoy (radar 4×1000 y cuentas). Aprobado el 2026-12-17: enfoque 2 de 3
(rediseño con las mejoras), en la conversación con el dueño.

## Objetivo

- **Full**: pasar de 3 a 4 pasos cortos: `VALUE → RADAR → ACCESS → PAIR`
  (`PAIR` solo cuando el build ofrece emparejamiento).
  - `RADAR` (nuevo): cuenta que la app detecta las cuentas de bancos y
    billeteras, lo que recibís y lo que sale cada mes, y estima el 4×1000,
    con una cuenta marcada como exenta.
  - El resto de los pasos conserva su comportamiento: permiso de
    notificaciones (abrir ajustes / continuar) y emparejar (ahora /
    después).
- **Lite**: mantener `VALUE → LINK → READY` con la misma estética y copy
  actual.
- **Lenguaje visual** en ambos:
  - fondo de página y tarjetas blancas `FlatCard`;
  - ícono del paso en círculo `LimeSoft` (48 dp) con glifo de 22 dp;
  - tipografía Geist y jerarquía título/ cuerpo;
  - progreso en segmentos (píldoras) en vez de puntos grises, más el rótulo
    "Paso X de N";
  - CTA principal oscuro (`onSurface` de fondo, `surface` de texto) de 52 dp
    de alto y ancho completo; acción secundaria como `TextButton`;
  - botón de volver (flecha) en pasos posteriores al primero y "Saltar"
    arriba a la derecha;
  - targets táctiles ≥ 48 dp y contraste AA en tema claro y oscuro usando los
    tokens de `QrLibreColors`.

## No objetivos

- Pedir cuenta, correo, datos personales o internet durante el onboarding.
- Cambiar el flujo de permisos, el destino de `onFinish` ni la persistencia de
  `onboardingSeen`.
- Tocar las pantallas destino (Validación reforzada, Emparejamiento).
- Cambiar la lógica pura de `OnboardingStep`/`LiteOnboardingStep` más allá de
  agregar `RADAR` al orden.

## Anti-objetivos

- Mostrar montos de ejemplo como si fueran datos reales.
- Prometer confirmación bancaria o certificación del 4×1000 (es una
  estimación).
- Dejar párrafos largos sin jerarquía o repetir el titular en dos lugares.
- Nombrar una pantalla en los strings `*_phones` (regla de
  `ResourceStringsTest`).

## Enfoques considerados

1. **Refresh visual**: mismos 3 pasos y misma copy; solo aplicar cards,
   iconos y tipografía. Barato, pero no presenta radar/cuentas.
2. **Rediseño con las mejoras (elegido)**: full en 4 pasos con `RADAR`; lite
   en 3 con el mismo estilo. Muestra el valor actual y conserva la lógica
   testeada de pasos.
3. **Bienvenida única + checklist**: una pantalla de beneficios y los pasos
   contextuales dentro de la app. Menos toques, pero cambia el flujo y los
   tests existentes.

## Cómo se arma

### Pantalla full (`OnboardingScreen.kt`)

- `enum OnboardingStep { VALUE, RADAR, ACCESS, PAIR }`; `steps(pairingAvailable)`
  filtra `PAIR` cuando no hay emparejamiento y `next` sigue siendo puro.
- Layout vertical en tres zonas:
  - arriba: flecha atrás (si `stepIndex > 0`) y "Saltar";
  - medio (scrollable si hace falta): ícono del paso en círculo lima suave,
    rótulo "Paso X de N", título, cuerpo y, según el paso, una tarjeta de
    apoyo;
  - abajo: segmentos de progreso y botones.
- Pasos:
  1. `VALUE`: ícono `ic_bell`; título y cuerpo `onboarding_value_title/body`;
     tarjeta lima suave con `onboarding_privacy`; CTA "Empezar".
  2. `RADAR`: ícono `ic_portfolio`; título `onboarding_radar_title`; cuerpo
     `onboarding_radar_body`; CTA "Continuar".
  3. `ACCESS`: ícono `ic_device`; título/cuerpo `onboarding_access_*`; estado
     con punto (pendiente/concedido); si falta el permiso, botón "Abrir
     ajustes" + "Continuar"; si ya está, solo "Continuar".
  4. `PAIR`: ícono `ic_qr`; título/cuerpo `onboarding_pair_*` (variante
     `_phones` cuando no hay pantalla); CTA "Emparejar ahora" + "Después".

### Pantalla lite (`LiteOnboardingScreen.kt`)

- Misma estructura y componentes que full; pasos `VALUE`, `LINK`, `READY`.
- `READY`: CTA "Conectar con mi correo" + "Ahora no".
- `LINK` conserva la tarjeta de apoyo con `lite_onboarding_link_hint`.

### Strings (es; se agregan en `values-en` y `values-zh` con los mismos
placeholders)

- `onboarding_radar_title`: "Radar 4×1000"
- `onboarding_radar_body`: "Detecta tus cuentas, lo que recibes y lo que sale
  cada mes, y estima cuánto te cuesta el 4×1000. Puedes marcar una cuenta como
  exenta."
- `onboarding_step`: "Paso %1$d de %2$d" (lo usan full y lite; reemplaza a
  `lite_onboarding_step`, que se quita de los tres idiomas).
- Se conservan `onboarding_*` y `lite_onboarding_*` existentes.

### Tests

- Actualizar `OnboardingStepTest`: `VALUE → RADAR → ACCESS → PAIR` con
  emparejamiento; sin emparejamiento termina en `ACCESS`.
- `LiteOnboardingStepTest` sin cambios.
- `ResourceStringsTest` cubre paridad y placeholders de las claves nuevas.

## Queda a cargo de quien implementa

- Elección fina de íconos, espaciados y animación entre pasos (sin
  dependencias nuevas).
- Redacción exacta en inglés y chino de `onboarding_radar_*`.
- Confirmar si la flecha atrás aparece desde el segundo paso en full (se
  propone que sí).
