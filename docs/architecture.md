# Arquitectura y calidad de código — QrLibre (Android)

Este documento fija el estándar de calidad de la app Android y el mecanismo para
mejorarla sin frenar features. Complementa el ADR
[`docs/architecture/adr-0001-capas-mvvm-y-modulos.md`](architecture/adr-0001-capas-mvvm-y-modulos.md)
y la issue #290.

## Capas y dirección de dependencias

```text
ui  ->  domain  <-  data
```

- **`domain/`**: Kotlin puro, sin `android.*`, `androidx.*`, Compose ni capas
  `ui`/`data`/`speaker`. Reglas de negocio y tipos.
- **`data/`**: persistencia (`CapturesDb`, `EmailObservationsDb`), preferencias,
  red (`BackendClient`), transferencia, Keystore. Implementa lo que necesita el
  dominio; no conoce `ui`.
- **`platform`/servicios** (`notifications/`, `bluetooth/`, `speaker/`, `email/`):
  adaptadores de Android detrás de lógica testeable.
- **`ui/`**: pantallas Compose y estado de presentación. No debe acceder a SQLite
  ni red desde un composable.

Fronteras actuales verificadas automáticamente:
- `domain/` vive en el módulo `:core:domain`, que no tiene el plugin de Android:
  un `import android.*`, `androidx.*` o de otra capa de la app **no compila**.
- `android/scripts/check_boundaries.py` (CI): el dominio importa solo el dominio,
  `java.*`, `kotlin.*` y `kotlinx.*`; `ui/` no importa persistencia, el cliente
  HTTP, SQLite ni `java.net`; no hay `get(context)` estáticos ni `object` con
  estado mutable nuevos; una feature no depende de otra y un `:core:*` no depende
  de features ni de `:app`. Lo existente está congelado en
  `android/config/quality/boundaries-baseline.txt`; las reglas del dominio y del
  grafo de módulos no tienen línea base.

## Composition root y ViewModels

- `AppContainer` (`co.asssie.qrlibre`) construye una sola vez por proceso las
  bases (`CapturesDb`, `EmailObservationsDb`) y los enlaces Bluetooth
  (`CaptureBroadcaster`, `CaptureReceiver`). No hay `get(context)` estáticos:
  los componentes que crea Android (servicios, receivers) llegan con
  `context.appContainer`, y las pantallas reciben sus dependencias desde ahí.
- Una pantalla con estado propio usa un `ViewModel` creado con
  `viewModel { ... }` y dependencias del contenedor. El primero es
  `HistoryViewModel` (Inicio e Historial, uno por pestaña): carga, totales,
  veredicto y borrado salen del composable.

## Módulos

`:app`, `:ext` y `:core:domain` existen; el resto es el objetivo.

```text
:app                 composición, MainActivity, navegación, sabores full/lite
:core:domain         Kotlin puro (sin plugin Android) — existe, piloto de #290
:core:data           persistencia, red, preferencias
:core:ui             tema y componentes compartidos
:feature:home  :feature:history  :feature:validation
:feature:pairing  :feature:settings  :feature:receipts
```

Una feature no depende de otra; `:app` solo compone. `:core:domain` fue la
primera extracción; la siguiente es una feature, con build y tests verdes en cada paso.

## Umbrales de tamaño y complejidad

| Elemento | Objetivo | Revisar | Límite duro |
|---|---:|---:|---:|
| Archivo Kotlin | ≤ 300 líneas | > 400 | > 600 (nuevo) |
| Clase/ViewModel | ≤ 200 | > 300 | Detekt `LargeClass` 300 |
| Función | ≤ 30 | > 40 | Detekt `LongMethod` 60 |
| Composable | ≤ 80 | > 120 | dividir |
| Parámetros | ≤ 5 | > 6 | Detekt `LongParameterList` 6 |
| Complejidad | ≤ 8 | > 10 | Detekt `CyclomaticComplexMethod` 10 |
| Anidamiento | ≤ 2–3 | > 3 | Detekt `NestedBlockDepth` 3 |

Los límites no son un fin: son alarmas. La regla de diseño es **una razón para
cambiar por clase** y **una feature por módulo**.

## Controles automáticos (fase 0)

- **Detekt** (`android/app/config/detekt/detekt.yml`): longitud de métodos/clases,
  parámetros, complejidad, anidamiento, funciones, números mágicos. Baseline en
  `android/app/config/detekt/baseline.xml`; las violaciones nuevas fallan el build.
- **ktlint** (`android/app/config/ktlint/baseline.xml`): formato y estilo;
  baseline congelado de la deuda existente. Antes de agregar código nuevo,
  formatearlo (por ejemplo con `:app:ktlintTestSourceSetFormat` sobre el archivo
  nuevo) o corregirlo a mano.
- **Ratchet de tamaño** (`android/scripts/check_file_sizes.py` y
  `android/config/quality/line-baseline.txt`): 18 archivos > 400 líneas quedaron
  congelados en su tamaño actual; no pueden crecer. Un archivo nuevo o no listado
  no puede superar 600 líneas. Los > 300 generan aviso para dividirlos al tocarlos.
- **Fronteras** (`android/scripts/check_boundaries.py` y
  `android/config/quality/boundaries-baseline.txt`): ver arriba.

Comandos (desde `android/`):

```bash
./gradlew --no-daemon test assembleDebug detekt ktlintCheck
python3 scripts/check_file_sizes.py
python3 scripts/check_boundaries.py
```

## Plan de mejora incremental

1. **#290 fase 0 (este cambio)**: estándar, Detekt/ktlint, baseline, ratchet y
   test de frontera. Sin cambios de comportamiento.
2. **#195**: dividir `SpeakerService` y extraer lógica testeable.
3. **#192/#193**: ViewModels/estado y composition root sin singletons nuevos.
4. **#261**: partir `HistoryScreen`, `ValidationScreen`, `QrLibreApp`,
   `PairingScreen` y `PortafolioScreen` por componentes y estado.
5. **#196**: extraer módulos Gradle por feature; cada PR deja build y tests verdes.
6. **#290 fase final**: endurecer umbrales y reducir el baseline al bajar deuda.

## Reglas para PRs nuevos

- Archivo nuevo ≤ 300 líneas (objetivo) y nunca > 600.
- No hacer crecer un archivo congelado; si hay que tocarlo, extraer primero o
  reducir al menos lo que se agrega.
- Nada de lógica de negocio en composables; estado en ViewModel/state holder.
- `internal` por defecto; API pública mínima.
- Tests JVM para la lógica nueva; no agregar permisos/dependencias sin justificar.
- Respetar la frontera full/lite y la regla de observación (no confirmación bancaria).
