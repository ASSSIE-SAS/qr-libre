# Pendientes del usuario (15/12/2026)

Objetivo: implementar las sugerencias abiertas #237, #239 y #240 en la app Android. Rama `feat/pendientes-usuario`; runner `./gradlew testFullDebugUnitTest testLiteDebugUnitTest`.

## Specs

- **S1 (#237)** — Switch de tema claro/oscuro en Ajustes, persistido localmente, aplicado a toda la app y con contraste accesible. Texto del usuario: "Un switch para cambiar entre modo claro y modo oscuro para mejor visibilidad".
- **S2 (#239)** — Hora de inicio del día configurable (default medianoche) para los totales de Inicio/Historial, y total semanal además del diario. Texto del usuario: "trabajamos de 8 PM a 4 AM aproximadamente y sería bueno poder ver el total de esa franja horaria. O el total de la semana y no que haga el corte siempre a las 12 de la noche."
- **S3 (#240)** — El dispositivo vinculado que suena muestra el total recibido en su propia pantalla, con su contador local de montos verificados recibidos por Bluetooth. Texto del usuario: "También sería bueno poder ver el total en ambos dispositivos."

## Tasks

- T1 (#237): ThemeStore + paleta oscura dinámica + switch en Ajustes + tests — hecho, commit de la rama.
- T2 (#239): DayCutoffStore + DayWindow con hora de corte y semana + diálogo en Ajustes + línea semanal en Inicio — hecho, commit de la rama.
- T3 (#240): SpeakerTotalStore + registro en CaptureReceiver + SpeakerHero con total diario/semanal — hecho, commit de la rama.

## Log

- L1 (usuario): "procede con los pendientes del usuarios"
- Decisión #239: el día empieza a la hora elegida; la semana corre de lunes a lunes a esa misma hora.
- Decisión #240: contador local del parlante alimentado por los frames cifrados ya recibidos; no se cambia el contrato del frame Bluetooth.
