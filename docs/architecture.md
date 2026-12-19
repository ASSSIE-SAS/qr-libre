# Arquitectura y estándar de calidad de la app Android

Este documento es la regla vigente para el código de `android/`. La decisión de fondo (capas, MVVM, módulos) está en [ADR 0001](architecture/adr-0001-capas-mvvm-y-modulos.md); aquí están las reglas concretas, los umbrales y cómo los verifica la integración continua. Issue: #290.

## Capas

| Capa | Qué contiene | Puede depender de |
|---|---|---|
| `domain` | Kotlin puro: tipos y reglas de negocio (parser de avisos, selección de créditos, 4×1000, ventanas de día, Bre-B). | Solo `domain`, `java.*`, `kotlin.*`, `kotlinx.*` |
| `data` | Repositorios, SQLite, red, preferencias, keystore. Implementa lo que el dominio necesita. | `domain`, Android |
| `ui` | Composables sin estado propio y `ViewModel` con `UiState` inmutable y callbacks. | `domain`, interfaces de `data` |
| `platform` | Listener de notificaciones, Bluetooth, cámara, voz (TTS), Keystore, siempre detrás de un adaptador. | `domain`, Android |

Dirección única: `ui → domain ← data`. Un composable no abre bases de datos, no hace peticiones HTTP y no construye stores; los recibe a través de un `ViewModel` o de un repositorio.

## Módulos Gradle

| Módulo | Estado | Contenido |
|---|---|---|
| `:app` | existe | Composition root: `MainActivity`, navegación, sabores `full`/`lite`. |
| `:core:domain` | existe (piloto) | El paquete `co.asssie.qrlibre.domain`. Sin plugin de Android: un `import android.*` no compila. |
| `:core:model`, `:core:designsystem`, `:core:database`, `:core:network`, `:core:testing` | pendiente | Se extraen de `:app` uno por PR. |
| `:feature:history`, `:feature:receipts`, `:feature:settings`, `:feature:pairing`, `:feature:validation` | pendiente | Una feature por PR, empezando por la que tenga `ViewModel`. |

Reglas de dependencia entre módulos:

1. Una feature no depende de otra feature.
2. Un módulo `:core:*` no depende de features ni de `:app`.
3. `:core:domain` no depende de ningún otro módulo del proyecto.
4. `:app` compone; no contiene reglas de negocio nuevas.

## Umbrales

| Qué | Meta | Revisar | Límite duro | Lo mide |
|---|---|---|---|---|
| Archivo Kotlin en `src/main` | ≤ 300 líneas | > 400 | > 600 | `scripts/quality/kotlin_size.py` |
| Composable | ≤ 80 líneas | > 80 | > 120 | `scripts/quality/kotlin_size.py` |
| Función (no composable) | 25–30 líneas | > 40 | > 60 | Detekt `LongMethod` |
| Clase o `ViewModel` | ≤ 200 líneas | > 200 | > 300 | Detekt `LargeClass` |
| Parámetros | ≤ 5–6 | | > 6 (constructor > 7) | Detekt `LongParameterList` (no aplica a composables) |
| Complejidad ciclomática | ≤ 8–10 | | > 10 | Detekt `CyclomaticComplexMethod` |
| Anidamiento | ≤ 3 | | > 3 | Detekt `NestedBlockDepth` |

Además: `internal` por defecto y API pública mínima por módulo; sin números mágicos fuera de composables y constantes (`MagicNumber`); sin imports con comodín.

## Código nuevo

- Sin `object` globales con estado mutable.
- Sin accesos estáticos `get(context)` o `getInstance(context)`; las dependencias se pasan desde el composition root.
- Sin SQL, red ni `java.net` dentro de `ui/`.
- El dominio no importa `android.*`, `androidx.*` ni otras capas de la app.

## Línea base y trinquete

El código de hoy no cumple todo esto, así que cada verificación congela lo existente y falla solo con lo nuevo:

- `android/<módulo>/detekt-baseline.xml`: hallazgos de Detekt y ktlint que ya existían.
- `android/config/quality/size-baseline.txt`: archivos de más de 600 líneas y composables de más de 120. Cada entrada puede bajar, nunca subir. Cuando un archivo queda bajo el límite, el script avisa para retirarlo.
- `android/config/quality/boundaries-baseline.txt`: imports de `ui/` hacia persistencia o red, `get(context)` y objetos globales con estado que ya existían. Las reglas del dominio y del grafo de módulos no tienen línea base: siempre deben pasar.

Al tocar un archivo congelado se deja más pequeño de lo que estaba. Nadie agrega entradas a mano a una línea base; si hace falta regenerarla, se explica en el PR.

## Cómo correr las verificaciones

Desde la raíz del repositorio:

```bash
python3 scripts/quality/kotlin_size.py
python3 scripts/quality/check_boundaries.py
python3 -m unittest discover -s scripts/quality -p 'test_*.py'
```

Desde `android/`:

```bash
./gradlew detekt test assembleDebug
./gradlew detekt --auto-correct   # corrige el formato de ktlint
```

En CI, el job `quality` corre los scripts y el job `android` corre `detekt` junto con las pruebas y las APK.

## Estado al introducir el estándar (diciembre 2026)

- `domain` dependía de `data.network` (`EmailObservation`) y de `speaker` (`AnnouncementGate`); se corrigió al crear `:core:domain`.
- `HistoryScreen.kt` (1.712 líneas), `ValidationScreen.kt` (1.260) y `SpeakerService.kt` (848) se dividieron por sección sin cambiar comportamiento.
- Siguen congelados, entre otros: los composables `QrLibreApp` (902 líneas), `HistoryScreen` (589), `ValidationScreen` (548), `QrScreen` (507) y `SettingsScreen` (408), y once archivos de más de 600 líneas, con `QrLibreApp.kt`, `PairingScreen.kt` y `PortafolioScreen.kt` a la cabeza. La lista completa está en `size-baseline.txt`.
- 20 imports de `ui/` hacia persistencia o red, 5 `get(context)` estáticos y 9 objetos globales con estado.

## Siguientes pasos

Cada paso es un PR con CI en verde y sin cambio visible para el usuario:

1. `ViewModel` con `UiState` para `HistoryScreen` y `ValidationScreen` (#192); con eso sus composables bajan del límite.
2. `AppContainer` como composition root y retiro de `get(context)` y objetos globales (#193).
3. `QrLibreApp`: estado de navegación en un state holder y cada destino en su composable.
4. Separar el resto de `SpeakerService` (#195).
5. Extraer `:core:*` y la primera `:feature:*` (#196).
