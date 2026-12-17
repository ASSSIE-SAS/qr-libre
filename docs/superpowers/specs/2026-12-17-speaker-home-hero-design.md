# Hero de Inicio para parlante emparejado — diseño

Rehacer el hero de Inicio cuando este teléfono es parlante de otro (rol
`SPEAKER`) para que tenga la misma jerarquía que el hero de captura y dejar de apilar tres líneas sueltas. Aprobado el 2026-12-17: enfoque 1 de 3 (hero de
plata con chip de estado), en la conversación con el dueño.

## Qué se ve hoy

En `SpeakerHero` (`HistoryScreen.kt`) se apilan:

- punto + "Parlante de otro teléfono",
- el nombre del peer (`POCO-PRUEBA`),
- la línea de estado ("Buscando el teléfono que captura…" / "Conectado a …"),
- "Hoy" + monto en `headlineMedium` + ojo,
- "Ver más detalles".

Se repite el peer y el monto queda más chico que en el hero de captura.

## Cómo queda

Mismo molde que el hero de captura (misma forma de card, `topTabs`, padding):

1. **Chip de estado** arriba, alineado a la izquierda, forma píldora:
   - conectado: fondo `LimeSoft`, punto verde (`QrLibreColors.Green`) y texto
     `hero_speaker_linked` ("Conectado a %1$s"); sin nombre de peer,
     `pairing_speaker_link_connected`;
   - buscando: fondo `Elevated`, punto `Muted`, texto nuevo
     `hero_speaker_searching_peer` ("Buscando a %1$s…") cuando hay peer, o
     `hero_speaker_searching` cuando no;
   - sin emparejar: fondo `Elevated`, punto `Muted`, `hero_speaker_unpaired`.
2. **Fila "Hoy" + ojo** igual a `ActiveSummary` (`history_label_today`,
   `IconButton` de 48 dp con el mismo ícono y descripción).
3. **Monto grande** con la misma tipografía del hero de captura (44 sp,
   línea 48 sp, tracking −1.5 sp, `tnum`, `maxLines = 1`) y el mismo
   `heroAmountText(monto, hideBalance)`.
4. **`DetailsLink`** ("Ver más detalles") debajo.

Se van del hero el título "Parlante de otro teléfono" y la línea del nombre
suelta; el rol sigue visible en Ajustes ("Suena con …"), en Emparejamiento y
en el detalle del saldo.

## No objetivos

- Cambiar la lógica de conexión, el servicio, el emparejamiento ni las
  métricas del parlante.
- Tocar `ActiveSummary` (hero de captura) ni `HomeDetailsScreen`.
- Cambiar el texto del chip de recuperación (`hero_speaker_recovery_*`).

## Anti-objetivos

- Dejar dos indicadores de estado compitiendo en el hero.
- Perder el ojo de ocultar saldo o su accesibilidad.
- Mostrar un monto en `0` cuando todavía no se conoce (se mantiene "—").

## Strings

- Nuevo en es/en/zh: `hero_speaker_searching_peer`
  - es: "Buscando a %1$s…"
  - en: "Looking for %1$s…"
  - zh: "正在寻找 %1$s…"
- Se reutilizan `hero_speaker_linked`, `hero_speaker_searching`,
  `hero_speaker_unpaired` y `pairing_speaker_link_connected`.
- `hero_speaker_title` queda sin uso visible en el hero; se conserva porque
  puede usarse en otros lugares (verificar referencias antes de quitarlo).

## Pruebas

- `ResourceStringsTest` cubre la paridad y el placeholder de la clave nueva.
- `HistoryHeroTest` y `HistoryPresentationTest` deben seguir verdes.
- Verificación en dispositivo en el OPPO emparejado con el POCO (conectado y
  buscando).
