# Release 0.8.15, capturas y landing

Objective: take real device screenshots of the new features, fix the repository
docs (README/AGENTS), bump the app to 0.8.15, publish signed full and lite
releases, and update the public landing with the new features and captures.
Branch: `feat/radar-4x1000`; delivery: feature PR, release PR, two GitHub
releases, backend LATEST_APP_VERSION, landing PR. Runner: Android Gradle unit
tests + debug/release builds, landing `npm run verify`.

## Specs

- S1: Capturas nuevas de las funcionalidades (onboarding full con Radar 4×1000,
  Inicio/Cuentas capture, Historial, QR, Ajustes, Emparejamiento, Privacidad,
  parlante conectado con totales e historial sincronizados, Cuentas del parlante)
  tomadas de dispositivo real, sin datos personales, textos de avisos reales,
  llaves Bre-B ni secretos de emparejamiento; guardadas en `.github/assets` y en
  la landing.
- S2: Versión 0.8.15 (versionCode 25) publicada: releases firmadas full y lite
  con mapping, auditoría de permisos/versión/edición/firma y backend
  `LATEST_APP_VERSION=0.8.15` (`MIN` sigue suave).
- S3: Landing pública actualizada: contenido de QR Libre con Cuentas/Radar
  4×1000 y sincronización del parlante, sección de capturas, FAQ actualizada,
  `latest-release.json` en 0.8.15, `npm run verify` verde y despliegue.
- S4: README y `.md` del repo corregidos: versión y enlaces 0.8.15, notas de
  0.8.11–0.8.15, `\n>` literal roto, "0.8.4" obsoleto, Room→SQLite, capturas
  nuevas, funciones actuales (Radar/Cuentas, onboarding, sync parlante) y
  pendientes corregidos; AGENTS.md con mapa actualizado.
- S5: Pruebas y compilaciones verdes (full y lite).

## Tasks

- T1 | S1 | done | capturas reales tomadas; sin datos personales; `poco-account-detail` descartada por nombre personal.
- T2 | S4,S5 | inline | versionCode 25 / 0.8.15; README y AGENTS actualizados; pendiente re-capturar Ajustes con 0.8.15.
- T3 | S2 | pending | PR de feature, PR de release, build firmado, releases, backend.
- T4 | S3 | pending | landing: capturas, contenido, FAQ, verify, PR/merge y deploy.

## Log

- L1: User request: "procede con fotos de las nuevas funcionalidades aactuliza la lading priblica la version arregla el .md del repo actuliza todo".
- L2: Landing repo at `/Users/erik/Desktop/notifications-pay` (ASSSIE-LANDING, Astro); screenshots captured on OPPO (speaker connected) and POCO (capture); temporary debug build without dev banner used for clean captures and reverted.
- L3: README fixed for 0.8.15; old broken literal `\n>` and 0.8.10 header fixed; screenshots updated.
