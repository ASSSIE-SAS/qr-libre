# Diseño: Términos, aviso de privacidad y aviso de versión en desarrollo

> Documento de diseño (corto). Aprobarlo antes de implementar.

## Intención y por qué

La app hoy funciona sin cuenta y guarda todo en el teléfono. Solo la validación por correo envía datos a ASSSIE SAS. La ley colombiana (Ley 1581 de 2012; Decreto 1377 de 2013) exige autorización previa, expresa e informada y su prueba cuando se tratan datos personales. Además, queremos decir con claridad que es una versión en desarrollo.

Objetivo: pedir aceptación **solo** antes de las funciones que envían datos, y mostrar un aviso honesto de que la app está en desarrollo, sin molestar a quien usa la app local.

## Enfoques considerados

1. **Bloqueo total hasta aceptar.** Simple, pero castiga a quien solo usa la app local, que no envía nada.
2. **Informativo, se puede saltar.** No deja prueba de autorización para la validación por correo.
3. **Bloqueo solo de las funciones que envían datos (elegido).** El resto de la app funciona sin aceptar; la validación por correo exige aceptar antes de activarse. Es lo más proporcional y lo que la ley pide.

## Qué se construye

- **Pantalla de Términos y Aviso** (`TermsScreen`): muestra el Aviso de Privacidad, los Términos y un enlace a la Política de Tratamiento. Botones «Acepto» y «Ahora no».
- **Cuándo aparece:** al intentar activar la validación por correo (y accesible siempre desde Ajustes → Legal). Si el usuario elige «Ahora no», la validación queda deshabilitada; el resto sigue igual.
- **Persistencia:** `LegalStore` (SharedPreferences, mismo patrón que `OnboardingStore`) guarda `accepted_version` y `accepted_at`. La versión del texto es una constante `LEGAL_VERSION` (hoy 1). Si `accepted_version < LEGAL_VERSION`, se vuelve a pedir antes de la validación.
- **Aviso de versión en desarrollo:** banner compacto y persistente arriba de Inicio («Versión en desarrollo: puede fallar. Verificá cada pago en tu banco»), atado a `BuildConfig.DEV_BUILD` (nuevo campo boolean, `true` por ahora, `false` en release estable). Texto completo en Ajustes → Acerca.
- **Textos:** los legales viven en `docs/legal/` (español prevalece). En la app se muestran en español; si se traducen a en/zh, se aclara que prevalece el español.

## Flujo

1. Inicio normal (sin cambios) si no se toca la validación.
2. Usuario toca «Activar validación por correo».
3. Si no aceptó la versión vigente → `TermsScreen` → «Acepto» guarda versión+fecha y continúa; «Ahora no» vuelve atrás sin activar.
4. Ajustes → Legal muestra los textos y la versión aceptada/fecha.
5. Banner de desarrollo visible solo con `DEV_BUILD`.

## Pruebas

- `LegalGateTest`: sin aceptar → validación bloqueada; aceptada la versión vigente → permitida; versión vieja → re-pide.
- `LegalStoreTest`: guarda y lee versión y fecha.
- `DevBannerTest`: visible con el flag `true`, oculto con `false`.
- Verificación manual: app sin aceptar funciona localmente; validación pide aceptar; tras aceptar, funciona.

## No objetivos

- No se guarda la aceptación en el backend (la app no tiene cuenta).
- No se cambia el onboarding existente.
- No se implementa push (#65) ni cambios del backend.

## Decisiones abiertas (no bloquean el diseño)

- Confirmar **retención 90 días** de observaciones.
- Confirmar **dígito de verificación del NIT** y **ciudad** del responsable. El correo de contacto es hola@asssie.co.
- Fecha de vigencia de los textos.

## Riesgos

- Traducciones legales: español prevalece; evitar que una traducción cambie el sentido.
- El banner no debe tapar el monto ni el botón principal; solo una línea.
