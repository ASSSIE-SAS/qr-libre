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
- `DomainBoundaryTest`: `domain/` no importa `android.*` ni `androidx.*`.
- Excepciones existentes hasta #290: `RadarNotice.kt` importa `data.network` y
  `CreditSelection.kt` importa `speaker`; un archivo nuevo de `domain/` no puede
  agregar acoplamiento.

## Módulos objetivo (fase posterior)

```text
:app                 composición, MainActivity, navegación, sabores full/lite
:core:domain         Kotlin puro (sin plugin Android)
:core:data           persistencia, red, preferencias
:core:ui             tema y componentes compartidos
:feature:home  :feature:history  :feature:validation
:feature:pairing  :feature:settings  :feature:receipts
```

Una feature no depende de otra; `:app` solo compone. La primera extracción será
un piloto (`SpeakerService` o `HistoryScreen`) con build y tests verdes en cada paso.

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
- **Test de frontera** (`DomainBoundaryTest`): falla si `domain/` importa Android
  o si un archivo nuevo importa capas prohibidas.

Comandos (desde `android/`):

```bash
./gradlew --no-daemon test assembleDebug :app:detekt :app:ktlintCheck
python3 scripts/check_file_sizes.py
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
