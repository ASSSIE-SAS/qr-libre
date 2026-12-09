# Claude Code

Las instrucciones técnicas del proyecto están en `AGENTS.md`, compartidas con Codex, y el flujo de trabajo en `CONTRIBUTING.md`. Este archivo solo importa `AGENTS.md` y agrega lo propio de Claude Code.

@AGENTS.md

## Solo para Claude Code

### `.claude/settings.json` es una barandilla, no control de acceso

Qué hace:
- **Permite sin preguntar:** leer estado/diff/log de git y GitHub, y correr pruebas/compilaciones de depuración (`./gradlew test`, `assembleDebug`).
- **Pregunta antes de:** `git push` a ramas de PR.
- **Rechaza:**
  - leer `keystore.properties` y `*.jks`;
  - `gh pr merge`;
  - cualquier push directo que apunte a `main`.

Si dudas, respeta siempre `CONTRIBUTING.md`: toda contribución empieza en una issue y entra por Pull Request con `Closes #N`.
