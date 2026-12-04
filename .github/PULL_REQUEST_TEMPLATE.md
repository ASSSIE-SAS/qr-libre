> **Un PR sin issue enlazada no se revisa.** Abre la issue primero y complétala abajo.

## Issue

Closes #

## Qué cambia

<!-- Describe el cambio en una o dos frases. -->

## Cómo lo probé

| Comando | Resultado |
|---|---|
|  |  |

## Checklist

- [ ] Enlacé la issue arriba con `Closes #N`.
- [ ] Las pruebas pasan (`./gradlew testDebugUnitTest` en `android/`).
- [ ] Si el cambio toca red, la app solo usa `INTERNET` para la validación por correo (#21), sin subir notificaciones.
- [ ] Actualicé la documentación o el registro en `odd/tasks/` si el cambio lo pedía.
- [ ] No incluí llaves, secretos ni el keystore.
