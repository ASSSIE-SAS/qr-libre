# Voces del anuncio — diseño

Permitir que cada comerciante elija cómo suena el aviso de pago: tres perfiles
incluidos y, opcionalmente, la voz de un familiar grabada en el teléfono.
Aprobado el 2026-12-08: perfiles gratis, voz de familia a 2.000 COP, clonación
en la nube fuera de alcance.

## Objetivo

Que el aviso se escuche con una voz elegida por el comerciante y que el monto
siga siendo el dato principal, sin internet y con la app cerrada.

## No objetivos

- Clonación de voz (local o en servidor).
- Cobro dentro de la app en esta versión: no hay pasarela ni Play Billing en una
  APK fuera de Play Store.
- Cambiar el texto del aviso.

## Restricciones encontradas

- Grabar audio exige `RECORD_AUDIO`, que hoy la CI **rechaza** a propósito
  (`.github/workflows/ci.yml:52-57`). Cambiar esa lista es una decisión de
  seguridad: el permiso solo se usa en la pantalla de grabación.
- La promesa pública dice que la app no pide permisos que no use. Hay que
  actualizar README y la política de privacidad: el audio se guarda en el
  teléfono y no se sube.
- Hay dos emisores de voz: `SpeakerService` (notificaciones) y
  `EmailWatchService` (correo). Ambos deben respetar la voz elegida.
- El TTS y los audios deben funcionar con la pantalla apagada y la app cerrada.

## Decisiones

| Tema | Decisión |
|---|---|
| Perfiles | 3 presets de tono/velocidad sobre el TTS: Clara, Suave, Enérgica. Gratis, sin assets. |
| Voz de familia | Clip grabado en el teléfono; se reproduce antes del monto. Precio 2.000, cobro fuera de la app por ahora. |
| Dos voces | En la primera fase la frase suena grabada y el monto con el perfil elegido. La app lo dice explícitamente. |
| Almacenamiento | Archivo en el almacenamiento interno de la app; borrar desde Ajustes; nunca se sube. |
| Permiso | `RECORD_AUDIO` declarado, pedido solo al grabar y documentado. La CI deja de prohibirlo y sigue prohibiendo los demás. |
| Cobro | Diferido: la función se entrega sin bloqueo y el precio se implementa cuando exista medio de pago. |

## Enfoques considerados

1. **Tres voces grabadas por nosotros.** Requiere resolver el monto con audios;
   más trabajo y más peso. Descartado para la primera entrega.
2. **Perfiles del TTS del teléfono.** Offline, gratis, natural. Elegido.
3. **Clonación.** Viable solo con servidor y costo por aviso. Fuera de alcance.

## Flujo de uso

1. Ajustes → Voz del aviso.
2. Elegir entre Clara, Suave y Enérgica. Botón **Escuchar** con un monto de ejemplo.
3. Opcional: **Grabar voz de familia**. Se pide micrófono, se graba una frase
   corta, se escucha y se guarda. Se puede borrar.
4. El aviso reproduce la frase grabada (si existe) y luego el monto con el perfil.

## Fases

- **Fase 1:** perfiles, ajuste persistido, reproducción en ambos servicios,
  grabación de una frase, borrado, textos y permisos.
- **Fase 2 (si se aprueba después):** vocabulario numérico grabado para que el
  monto también suene con la voz de familia.

## Verificación

- Pruebas unitarias del mapeo de perfiles y de la composición del aviso.
- Prueba de que sin clip guardado se usa solo el TTS.
- Prueba de que el clip guardado se reproduce una vez y no se repite.
- Comprobación de permisos de la CI actualizada (solo cambia `RECORD_AUDIO`).
- Verificación manual en dispositivo: grabar, escuchar, cerrar la app y recibir
  un aviso.

## Riesgos

- El permiso de micrófono dispara revisión de privacidad y de seguridad; el
  cambio de la lista de la CI debe revisarse aparte.
- No se puede probar la grabación real en CI; se prueba con una interfaz falsa.
- Algunos motores TTS ignoran el tono; se documenta y se mantiene la velocidad.
