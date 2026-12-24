# Cómo contribuir a QR Libre

QR Libre es un proyecto de código abierto de ASSSIE SAS: una app de Android que avisa en voz alta cuando entra un pago por QR. El servicio que procesa los avisos por correo vive en un repositorio privado de la organización. Las contribuciones son bienvenidas, siempre que respeten el flujo y las reglas descritas en este documento.

## El flujo: issue primero

Toda contribución empieza con una issue. No se abre un pull request sin una issue que lo respalde.

1. Abre una issue y describe el problema o la propuesta. Usa las plantillas del repositorio.
2. Crea una rama desde `main` con el prefijo correspondiente.
3. Abre un pull request que cierre la issue: escribe `Closes #N` en la descripción, donde `N` es el número de la issue.
4. Espera la revisión. Cuando los checks estén en verde y haya aprobación, se hace el merge.

La rama `main` está protegida: no se permite push directo, force push ni eliminación. Todo cambio entra por pull request y requiere los checks en verde.

## Ramas

Usa un prefijo según el tipo de cambio, seguido de un nombre corto en minúsculas:

- `feat/` para una función nueva. Ejemplo: `feat/aviso-por-voz`.
- `fix/` para una corrección. Ejemplo: `fix/permiso-bluetooth`.
- `docs/` para documentación. Ejemplo: `docs/guia-instalacion`.
- `chore/` para tareas de mantenimiento. Ejemplo: `chore/actualizar-dependencias`.

## Commits

Seguimos Conventional Commits (`feat:`, `fix:`, `docs:`, `chore:`, `refactor:`, `test:`). Cada commit debe ser una unidad de trabajo revisable. Las pruebas y la documentación van en el mismo commit que el comportamiento que describen.

## Qué se revisa

La integración continua ejecuta tres jobs:

- `android`: pruebas unitarias de ambas ediciones y compilación de las APK de depuración con `./gradlew test assembleDebug`. El job también comprueba que la lite no declare el listener de notificaciones.
- `release-r8`: verifica que la compilación de release falle sin `keystore.properties`, compila ambas ediciones con R8 y una llave de prueba desechable, y archiva los `mapping.txt` resultantes.
- `linked-issue`: verifica que el pull request enlace una issue.

Además, al publicar una release corre una **auditoría del APK**: descarga el archivo adjunto y comprueba que sus permisos coincidan con `.github/release-permissions.txt`, que la versión coincida con la etiqueta, que la firma sea la del proyecto y que la edición declarada (full o lite) coincida con el listener de notificaciones. Si cambias los permisos de la app, actualiza esa lista y el README en el mismo cambio: la auditoría falla si no coinciden.

Los permisos sensibles que la app nunca declara —ubicación, contactos, SMS, micrófono, estado del teléfono y registro de llamadas— están en la lista denegada de la integración continua: si una dependencia los agrega por merge, el job falla.

Además, no se agrega una dependencia nueva sin explicar el motivo en la issue o en el pull request.

## Pendientes en el código

Un pendiente lleva el número de la issue que lo cierra: `TODO(#N): ...` o `FIXME(#N): ...`. No se usan `HACK` ni `XXX`. El job `todos` falla si encuentra uno sin issue; en local, `bash scripts/check-todos.sh` hace la misma revisión y `bash scripts/check-todos.sh --online` comprueba además que las issues sigan abiertas.

## Lo que nunca se sube

El repositorio es público. Nunca subas:

- El keystore, que vive fuera del repositorio en `~/Desktop/qr-libre-keys/`.
- `keystore.properties`.
- APKs o AAB firmados.
- Secretos de emparejamiento ni credenciales de ningún tipo.

## Alcance

Este repositorio mantiene las funciones actuales de la app. Se aceptan correcciones y mejoras a esas funciones; no se agregarán funciones de administración ni de manejo de hardware.

## Idioma

El código y los identificadores van en inglés. **Los mensajes de commit y los comentarios del código también.** La documentación y los textos visibles para el usuario van en español.

El historial se lee mucho más de lo que se escribe: un commit en español obliga a traducirlo cada vez que alguien busca por qué cambió algo.

## Licencia

Al contribuir, aceptas que tu aporte quede bajo la licencia del repositorio: MIT, según el archivo `LICENSE`. El copyright corresponde a ASSSIE SAS y a los contribuyentes de QR Libre.
