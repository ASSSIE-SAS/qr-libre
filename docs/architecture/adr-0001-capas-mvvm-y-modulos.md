# ADR 0001 — Capas, MVVM y módulos

- **Estado:** propuesto
- **Fecha:** 2026-12-11
- **Decide:** arquitectura de la app Android de QR Libre
- **Issues:** #191, #192, #193, #194, #195, #196, #197

## Contexto

La app tiene unas 23.000 líneas de Kotlin en 176 archivos y funciona. Lo que no tiene es una arquitectura declarada: los paquetes existen, pero no hay una dirección de dependencia escrita ni un criterio para decidir dónde va un archivo nuevo. Eso se ve en tres números:

- **7.699 de esas líneas viven en `ui/`** y no hay **ni un `ViewModel`** en `src/main`.
- **15 de los 29 archivos de `ui/` importan `data/` directamente**, y la persistencia se obtiene con `CapturesDb.get(context)`, un singleton estático (`data/CapturesDb.kt`, L340-L343).
- **`data/` concentra 36 archivos con ocho responsabilidades distintas**: SQLite, preferencias, keystore, red, parseo, dominio, eventos y transferencia.

La consecuencia más costosa no es estética: hay 493 pruebas unitarias y **cero** en `androidTest/`, así que toda la lógica que vive dentro de los composables y del `SpeakerService` no se verifica de ninguna forma.

## Decisión

### 1. Tres capas con una dirección de dependencia

```text
ui  ->  domain  <-  data
```

- **`domain`**: tipos y reglas puras. No conoce `android.*` ni Compose. Aquí viven `Verdict`, `PaymentNotice`, `BreBPayload`, `Capture`, `DayWindow`, `AnnouncePolicy`.
- **`data`**: persistencia, preferencias, keystore, red y transferencia. Implementa lo que el dominio necesita.
- **`ui`**: pantallas Compose y `ViewModel`. **No instancia** stores, bases ni clientes.

La flecha es una regla, no una sugerencia: `domain` no puede importar `ui` ni `data`, y `ui` no puede importar detalles de persistencia.

### 2. Presentación: MVVM con flujo unidireccional

Cada pantalla con estado propio tiene un `ViewModel` con un `UiState` inmutable:

```kotlin
data class HistoryUiState(
    val captures: List<Capture>,
    val todayTotal: Long?,
    val hero: HeroState,
    val loading: Boolean,
    val error: String?,
)

class HistoryViewModel(
    private val captures: CapturesDb,
    private val pairing: PairingStore,
) : ViewModel() {
    val state: StateFlow<HistoryUiState>
    fun onQueryChange(value: String)
    fun onClearConfirmed()
}
```

Reglas:

1. El composable recibe `state` y callbacks. No abre corrutinas de trabajo ni construye dependencias.
2. El estado es inmutable y sobrevive a la rotación por construcción, no por `rememberSaveable` manual.
3. La lógica de la pantalla se prueba en JVM, sin emulador.

### 3. Composición: un contenedor explícito

Un único composition root construye las dependencias y las pasa; nadie las busca por acceso estático.

```kotlin
class AppContainer(context: Context) {
    val captures: CapturesDb
    val observations: EmailObservationsDb
    val tokens: DeviceTokenStore
    val backend: BackendClient
}
```

Se eliminan los `object` con estado mutable y los `.get(context)` estáticos. Los eventos (`CaptureEvents`, `SelectionEvents`) pasan a ser flujos inyectados.

### 4. Estructura objetivo

```text
domain/
  Verdict.kt  PaymentNotice.kt  BreBPayload.kt  BreBCode.kt
  Capture.kt  CaptureSource.kt  DayWindow.kt
  AnnouncePolicy.kt  EmailObservationPolicy.kt

data/
  persistence/   CapturesDb  EmailObservationsDb
  preferences/   *Setting  *Store
  network/       BackendClient
  transfer/      CaptureImport  CaptureExport  CaptureCopy
  events/        CaptureEvents  SelectionEvents

ui/
  home/  history/  validation/  pairing/  settings/  display/
  components/  theme/
```

### 5. Módulos Gradle

```text
:app                # composición, MainActivity, navegación, sabores full/lite
:core:domain        # Kotlin puro, sin el plugin de Android
:core:data          # persistencia, red, preferencias
:core:ui            # tema y componentes compartidos
:feature:home  :feature:history  :feature:validation
:feature:pairing  :feature:settings
```

Un feature no depende de otro feature. `:core:domain` no declara el plugin de Android, así que un `import android.*` allí **no compila**. Esa es la única forma de que la frontera sobreviva: convertirla en un error de build.

### 6. Patrones que se adoptan

| Patrón | Dónde |
|---|---|
| MVVM con `UiState` | pantallas con estado |
| Flujo unidireccional (UDF) | eventos hacia arriba, estado hacia abajo |
| State holder | `SpeakerSession`, `PairingState`, `DisplayPairing` |
| Repository | `CapturesDb`, `EmailObservationsDb`, `BackendClient` |
| Adapter | `CueSink`, `ProviderVerifier`, motor de voz |
| Strategy | `AnnouncePolicy`, `EmailObservationPolicy` |
| Composition Root | `AppContainer` |
| Codec puro testeable | `decodeHideBalance`/`encodeHideBalance` |

### 7. Antipatrones prohibidos

| Antipatrón | Ejemplo actual que lo motiva |
|---|---|
| Lógica de negocio en el composable | `ui/ValidationScreen.kt`: 18 `remember { mutableStateOf }` y stores creados dentro |
| God composable | `ValidationScreen` (1.211 líneas), `HistoryScreen` (1.147) |
| Service Locator | `CapturesDb.get(context)`, `EmailObservationsDb.get(context)` |
| Estado global mutable | `CaptureEvents`, `SelectionEvents`, `FrameCounter` |
| Paquete cajón | `data/` con ocho responsabilidades |
| God service | `speaker/SpeakerService.kt` (880 líneas, seis responsabilidades) |

### 8. Criterio: "listo para ser módulo"

Una pieza puede extraerse a un módulo cuando:

1. no importa `ui`;
2. si es dominio, no importa `android.*` ni Compose;
3. sus pruebas corren en JVM sin emulador;
4. expone una sola fachada pública;
5. `:app` solo la compone.

## Consecuencias

**A favor**

- La lógica deja de estar atrapada en composables y pasa a probarse en JVM.
- La rotación y el ciclo de vida dejan de ser un caso especial por pantalla.
- Las fronteras se sostienen solas: el build falla si se cruzan.
- Un cambio de una tarjeta deja de obligar a leer mil líneas.

**En contra**

- Más archivos y más ceremonia por pantalla.
- La migración toca las dos pantallas más grandes del proyecto.
- Un contenedor manual es menos automático que un framework de inyección.

**Lo que no cambia:** la frontera `full`/`lite`, los permisos y su auditoría, la regla de que la app habla solo con `https://api.asssie.co`, y la regla de que un aviso es una observación y nunca un pago confirmado.

## Alternativas consideradas

- **Seguir con singletons y estado en composables.** Es lo más barato hoy, pero deja sin pruebas la mitad más riesgosa y no da criterio de modularización.
- **Hilt desde el inicio.** Resuelve inyección con menos código, pero agrega una dependencia que el repositorio exige justificar y complica la verificación. Un contenedor manual es suficiente y reversible.
- **Módulos dinámicos o entrega por demanda.** Agrega complejidad de distribución que la app no necesita; esta modularización es de compilación, no de entrega.

## Plan de migración

1. **#191** (este ADR): fijar la decisión.
2. **#194**: crear `domain/` y separar `data/` por responsabilidad.
3. **#193**: `AppContainer` y eliminación de singletons globales.
4. **#192**: `ViewModel` por pantalla, empezando por `ValidationScreen` y `HistoryScreen`.
5. **#195**: separar `SpeakerService`.
6. **#196**: extraer módulos Gradle, en tres pasos con CI verde cada uno.

Cada paso deja el build y las pruebas en verde y no cambia el comportamiento visible.
