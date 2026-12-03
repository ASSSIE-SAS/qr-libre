# Mover el backend a un repositorio privado — Plan de implementación

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Migrar `backend/` y la rama `feat/ingesta-correo` a un repositorio privado con su historia, y dejar el repositorio público dedicado a la app.

**Architecture:** `git subtree split -P backend` extrae la historia del backend a una rama independiente que se publica como `main` del repo privado. La rama de la feature se extrae igual, se rebasa sobre el nuevo `main` y se adapta a la raíz. Recién después se elimina `backend/` del repo público y se ajustan CI, reglas y documentación.

**Tech Stack:** git (subtree, rebase), GitHub CLI (`gh api`, `gh repo`, `gh pr`), Rust/Cargo, GitHub Actions.

**Spec:** `docs/superpowers/specs/2026-12-01-mover-backend-a-repo-privado-design.md`

## Global Constraints

- No se reescribe la historia del repo público.
- El repo privado se crea vacío; la primera publicación es la rama extraída.
- No se versionan `.env`, `fixtures/private/`, correos reales, keystores ni APKs.
- El código ya publicado sigue bajo MIT; el repo privado conserva `LICENSE`.
- La org está en plan Free: el `main` privado queda sin protección; issue/PR por convención.
- `main` público está protegido: issue + PR + `Closes #N`.
- Docker no está instalado: compose e imagen se verifican en el servidor.
- Idioma: documentación en español; commits y comentarios de código en inglés.

## Review Focus

- El ruleset `main protegida` exige el check `backend`; si el job se elimina sin editar el ruleset, el PR público queda bloqueado para siempre.
- `subtree split` descarta archivos fuera de `backend/` (`.gitignore`, el documento de la feature): si no se agregan en el commit de inicialización, se pierden.
- Los hashes se reescriben en el split y el rebase: sin mapeo de provenance, la tabla de evidencia del documento movido deja de ser verificable.
- `fixtures/private/` contiene correos reales ignorados: si solo se clona el repo, se pierden; si se copia mal, se commitean.
- La rama `feat/ingesta-correo` vive solo en local: si se borra el working copy antes de empujarla al privado, se pierde el trabajo de ingesta.

---

### Task 1: Congelar y extraer las historias

**Files:**
- No se modifican archivos versionados.
- Crea ramas locales: `backend-main`, `backend-ingesta`.

**Interfaces:**
- Produce: ramas locales `backend-main` (árbol igual a `main:backend`) y `backend-ingesta` (árbol igual a `feat/ingesta-correo:backend`), y sus SHAs.

- [ ] **Step 1: Confirmar estado limpio y respaldos**

```bash
cd ~/Desktop/qr-libre
git status --porcelain
git log --oneline -6
git branch backup/ingesta-full feat/ingesta-correo
```

Esperado: solo aparecen los documentos de diseño/plan sin trackear; `HEAD` es `840ed0f`; la rama de respaldo apunta a `feat/ingesta-correo`.

- [ ] **Step 2: Extraer la historia del backend desde `main`**

```bash
git subtree split -P backend -b backend-main main
git rev-parse backend-main^{tree} main:backend
```

Esperado: los dos hashes de árbol son idénticos. `git log --oneline backend-main | wc -l` coincide con `git log --oneline main -- backend | wc -l`.

- [ ] **Step 3: Extraer la historia del backend desde la feature**

```bash
git subtree split -P backend -b backend-ingesta feat/ingesta-correo
git rev-parse backend-ingesta^{tree} feat/ingesta-correo:backend
```

Esperado: los dos hashes de árbol son idénticos. `git log --oneline backend-ingesta` muestra los commits de refactor, packaging, docs y fix (el commit del documento de la feature se descarta por estar fuera de `backend/`).

- [ ] **Step 4: Confirmar que el split no arrastra archivos prohibidos**

```bash
git ls-tree -r --name-only backend-ingesta | grep -E '(^|/)\.env$|fixtures/private/' || echo "sin secretos"
git ls-tree -r --name-only backend-main | grep -E 'fixtures/private/' || echo "sin fixtures privados"
```

Esperado: ambos comandos imprimen la frase `sin ...`.

---

### Task 2: Crear el repo privado y publicar `main`

**Files:**
- Crea el repositorio remoto `ASSSIE-SAS/qr-libre-backend`.
- Agrega el remoto local `backend`.

**Interfaces:**
- Produce: repo privado con `main` = `backend-main`.

- [ ] **Step 1: Verificar que el repo no exista**

```bash
gh repo view ASSSIE-SAS/qr-libre-backend --json name 2>&1 || true
```

Esperado: error `Could not resolve to a Repository`. Si existe, detenerse y reportar.

- [ ] **Step 2: Crear el repo privado vacío**

```bash
gh repo create ASSSIE-SAS/qr-libre-backend --private \
  --description "Backend privado de QR Libre: ingesta de correo y observaciones."
```

Esperado: `Created repository ASSSIE-SAS/qr-libre-backend`.

- [ ] **Step 3: Publicar la historia del backend**

```bash
git remote add backend git@github.com:ASSSIE-SAS/qr-libre-backend.git
git push backend backend-main:main
```

Esperado: push aceptado; `git ls-remote backend refs/heads/main` devuelve el SHA de `backend-main`.

- [ ] **Step 4: Confirmar visibilidad**

```bash
gh repo view ASSSIE-SAS/qr-libre-backend --json visibility,defaultBranchRef
```

Esperado: `"visibility":"PRIVATE"` y `"name":"main"`.

---

### Task 3: Inicializar el repo privado

**Files:**
- Create: `~/Desktop/qr-libre-backend/.gitignore`
- Create: `~/Desktop/qr-libre-backend/LICENSE`
- Create: `~/Desktop/qr-libre-backend/.github/workflows/ci.yml`
- Create: `~/Desktop/qr-libre-backend/.github/workflows/pr-requirements.yml`
- Create: `~/Desktop/qr-libre-backend/odd/tasks/backend-servidor.md`
- Create: `~/Desktop/qr-libre-backend/odd/tasks/bank-email-ingest.md`
- Copy (ignored): `~/Desktop/qr-libre-backend/fixtures/private/`

**Interfaces:**
- Consumes: `backend-main` publicado como `main`; documentos de `feat/ingesta-correo` y `main` públicos.
- Produce: `main` privado con CI, licencia, reglas de PR, documentos movidos y fixtures locales ignorados.

- [ ] **Step 1: Clonar y copiar los fixtures reales**

```bash
git clone git@github.com:ASSSIE-SAS/qr-libre-backend.git ~/Desktop/qr-libre-backend
cp -R ~/Desktop/qr-libre/backend/fixtures/private ~/Desktop/qr-libre-backend/fixtures/private
```

Esperado: el clon existe y `fixtures/private/` está presente pero sin trackear.

- [ ] **Step 2: Escribir `.gitignore`**

```gitignore
/target/
.env
fixtures/private/
.DS_Store
```

- [ ] **Step 3: Copiar la licencia y los workflows**

```bash
cp ~/Desktop/qr-libre/LICENSE ~/Desktop/qr-libre-backend/LICENSE
mkdir -p ~/Desktop/qr-libre-backend/.github/workflows
cp ~/Desktop/qr-libre/.github/workflows/pr-requirements.yml ~/Desktop/qr-libre-backend/.github/workflows/pr-requirements.yml
```

El `ci.yml` del repo privado contiene solo:

```yaml
name: CI
on:
  pull_request:
    branches: [main]
  push:
    branches: [main]
permissions:
  contents: read
concurrency:
  group: ci-${{ github.ref }}
  cancel-in-progress: true
jobs:
  backend:
    name: backend
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - uses: dtolnay/rust-toolchain@stable
        with:
          components: clippy, rustfmt
      - uses: Swatinem/rust-cache@v2
      - run: cargo test --all-targets
      - run: cargo clippy --all-targets -- -D warnings
```

- [ ] **Step 4: Copiar los documentos del backend**

```bash
mkdir -p ~/Desktop/qr-libre-backend/odd/tasks
git -C ~/Desktop/qr-libre show feat/ingesta-correo:odd/tasks/backend-servidor.md \
  > ~/Desktop/qr-libre-backend/odd/tasks/backend-servidor.md
git -C ~/Desktop/qr-libre show main:odd/tasks/bank-email-ingest.md \
  > ~/Desktop/qr-libre-backend/odd/tasks/bank-email-ingest.md
```

Esperado: los dos documentos existen en el repo privado.

- [ ] **Step 5: Ajustar las rutas a la raíz del repo**

En ambos documentos, cambiar `backend/src` → `src`, `backend/tests` → `tests`,
`backend/fixtures` → `fixtures` y `backend/.env` → `.env`. En
`bank-email-ingest.md`, `cargo test` deja de decir «en `backend/`».

- [ ] **Step 6: Agregar el mapeo de provenance**

En `backend-servidor.md`, agregar una sección **Provenance** con el mapeo de los
hashes públicos `4d459a3`, `73c0848`, `806a5a3` y `aae21d2` a sus equivalentes
en `git log --oneline backend-ingesta`. `840ed0f` se marca como «documento, sin
equivalente en el split».

- [ ] **Step 7: Verificar que no se cuela nada privado**

```bash
cd ~/Desktop/qr-libre-backend
git status --porcelain
git check-ignore -v fixtures/private/bancolombia-real.eml .env
```

Esperado: `git status` solo muestra los archivos nuevos a agregar; los dos
`check-ignore` imprimen una regla de `.gitignore`.

- [ ] **Step 8: Commit y push**

```bash
git add .gitignore .github LICENSE odd
git commit -m "chore: initialize the private backend repository"
git push origin main
```

Esperado: CI no corre todavía (no hay PR); `git log --oneline -1` muestra el commit.

---

### Task 4: Migrar la rama de la feature

**Files:**
- Modify: `README.md` (raíz del repo privado)
- Modify: `DEPLOY.md`
- Modify: `odd/tasks/backend-servidor.md`
- Rama: `feat/ingesta-correo` en el repo privado.

**Interfaces:**
- Consumes: `backend-ingesta` y el `main` privado inicializado.
- Produce: `feat/ingesta-correo` privada, rebasada sobre `main`, con tests verdes.

- [ ] **Step 1: Publicar la rama extraída**

```bash
cd ~/Desktop/qr-libre
git push backend backend-ingesta:feat/ingesta-correo
```

- [ ] **Step 2: Rebasarla sobre el `main` inicializado**

```bash
cd ~/Desktop/qr-libre-backend
git fetch origin
git checkout -b feat/ingesta-correo origin/feat/ingesta-correo
git rebase main
```

Esperado: rebase sin conflictos; la rama contiene los commits de ingesta sobre el commit de inicialización.

- [ ] **Step 3: Adaptar el README**

- Título: `# QR Libre backend`.
- Agregar al inicio: repositorio privado; la app Android vive en
  `https://github.com/ASSSIE-SAS/qr-libre`.
- Verificar que no queden rutas `backend/`.

- [ ] **Step 4: Adaptar DEPLOY**

- Quitar `cd backend` de todos los comandos.
- Cambiar `backend/.env` por `.env`.
- Confirmar que `docker compose` y `cp .env.example .env` se ejecutan desde la
  raíz.

- [ ] **Step 5: Verificar tests y clippy en la raíz**

```bash
cargo test --all-targets --offline
cargo clippy --all-targets --offline -- -D warnings
```

Esperado: 62 pruebas, 0 fallos; clippy exit 0.

- [ ] **Step 6: Verificar que no haya rutas ni secretos colgantes**

```bash
grep -rn "cd backend\|backend/" README.md DEPLOY.md odd || true
git status --porcelain
git check-ignore -v .env fixtures/private/bancolombia-real.eml
```

Esperado: sin rutas `backend/`; solo archivos intencionales en `git status`;
`.env` y el fixture privado ignorados.

- [ ] **Step 7: Commit y push**

```bash
git add README.md DEPLOY.md odd
git commit -m "docs: adapt the backend docs to the standalone repository"
git push -u origin feat/ingesta-correo
```

Esperado: rama publicada.

---

### Task 5: Issue, PR y merge en el repo privado

**Files:**
- Crea issue y PR en `ASSSIE-SAS/qr-libre-backend`.

**Interfaces:**
- Consumes: rama `feat/ingesta-correo` privada.
- Produce: `main` privado con la ingesta mergeada y CI verde.

- [ ] **Step 1: Crear la issue privada**

```bash
gh issue create --repo ASSSIE-SAS/qr-libre-backend \
  --title "Ingesta de correo y despliegue del backend" \
  --body "Cerrar la ingesta de correo, el empaquetado para el servidor de casa y la documentación. Contexto: ASSSIE-SAS/qr-libre#21."
```

Esperado: issue creada; anotar el número `N`.

- [ ] **Step 2: Abrir el PR**

```bash
gh pr create --repo ASSSIE-SAS/qr-libre-backend \
  --base main --head feat/ingesta-correo \
  --title "feat(backend): email ingest and home server packaging" \
  --body "Closes #N

Migra la ingesta de correo, el compose con token obligatorio y la documentación de despliegue. Verificación: cargo test --all-targets y cargo clippy --all-targets -- -D warnings."
```

- [ ] **Step 3: Esperar CI**

```bash
gh pr checks --repo ASSSIE-SAS/qr-libre-backend --watch
```

Esperado: `backend` en verde (el repo privado no tiene protección, pero el check debe pasar).

- [ ] **Step 4: Mergear**

```bash
gh pr merge --repo ASSSIE-SAS/qr-libre-backend --merge --delete-branch
```

Esperado: `main` contiene la ingesta; la rama remota se elimina.

- [ ] **Step 5: Verificar `main`**

```bash
git checkout main
git pull
cargo test --all-targets --offline
cargo clippy --all-targets --offline -- -D warnings
git log --oneline -8
```

Esperado: tests y clippy en verde; el log muestra el merge y los commits de la feature.

---

### Task 6: Preparar la limpieza del repo público

**Files:**
- Delete: `backend/` (todo)
- Delete: `odd/tasks/bank-email-ingest.md`
- Modify: `.github/workflows/ci.yml` (quitar job `backend`)
- Modify: `.github/PULL_REQUEST_TEMPLATE.md` (quitar `cargo test` del backend)
- Modify: `README.md` (sección «El backend» → puntero)
- Modify: `CONTRIBUTING.md` (descripción y jobs)
- Modify: `docs/ROADMAP.md` (hito de producto)
- Modify: `.gitignore` (quitar líneas del backend)
- Add: `docs/superpowers/specs/2026-12-01-mover-backend-a-repo-privado-design.md`
- Add: `docs/superpowers/plans/2026-12-01-mover-backend-a-repo-privado.md`

**Interfaces:**
- Consumes: repo privado ya mergeado y verificado.
- Produce: rama `chore/mover-backend-a-repo-privado` lista para PR.

- [ ] **Step 1: Crear la issue pública**

```bash
gh issue create --repo ASSSIE-SAS/qr-libre \
  --title "Mover el backend a un repositorio privado" \
  --body "El backend deja de vivir en el repo público de la app. Se migra con su historia a ASSSIE-SAS/qr-libre-backend y se limpian CI, README y CONTRIBUTING. Ver docs/superpowers/specs/2026-12-01-mover-backend-a-repo-privado-design.md."
```

Esperado: issue creada; anotar `N`.

- [ ] **Step 2: Crear la rama desde `main`**

```bash
cd ~/Desktop/qr-libre
git checkout main
git pull
git checkout -b chore/mover-backend-a-repo-privado
```

- [ ] **Step 3: Eliminar backend y su documento**

Primero confirmar que los correos reales ya están en el repo privado:

```bash
test -f ~/Desktop/qr-libre-backend/fixtures/private/bancolombia-real.eml
test -f ~/Desktop/qr-libre-backend/fixtures/private/nequi-real.eml
```

Luego eliminar del público, incluidos los archivos ignorados que quedan en disco:

```bash
git rm -r backend
git rm odd/tasks/bank-email-ingest.md
rm -rf backend
```

- [ ] **Step 4: Quitar el job `backend` del CI público**

En `.github/workflows/ci.yml`, eliminar el bloque `backend:` completo. Es el
último job del archivo: va desde `backend:` hasta el final. No tocar el job
`android`.

- [ ] **Step 5: Actualizar el README**

Reemplazar la sección `### El backend` por:

```markdown
### El backend

El backend en Rust que ingiere avisos de correo y expone la API vive en el
repositorio privado `qr-libre-backend` de la organización. No forma parte de
este repositorio ni de su integración continua.
```

- [ ] **Step 6: Actualizar CONTRIBUTING**

Quitar «y un backend en Rust» de la descripción; quitar el bullet `backend` de
la lista de jobs y cambiar «tres jobs» por «dos jobs». Aclarar que el backend
vive en el repositorio privado `qr-libre-backend`.

- [ ] **Step 7: Actualizar el roadmap**

En `docs/ROADMAP.md`, dejar el hito como producto, sin instrucciones de código.

- [ ] **Step 8: Limpiar `.gitignore`**

Quitar `/backend/target/` y `backend/fixtures/private/`.

- [ ] **Step 9: Actualizar la plantilla de PR**

En `.github/PULL_REQUEST_TEMPLATE.md`, quitar la mención a `cargo test` en
`backend/`; la verificación queda solo para `android/`.

- [ ] **Step 10: Agregar el diseño y el plan**

```bash
git add docs/superpowers/specs/2026-12-01-mover-backend-a-repo-privado-design.md
git add docs/superpowers/plans/2026-12-01-mover-backend-a-repo-privado.md
```

- [ ] **Step 11: Commit en dos unidades**

```bash
git add .github README.md CONTRIBUTING.md docs/ROADMAP.md .gitignore odd
git commit -m "chore: remove the backend from the public repository"

git add docs/superpowers
git commit -m "docs: record the backend migration design and plan"
```

- [ ] **Step 12: Verificar que no queden referencias colgantes**

```bash
git ls-tree -r --name-only HEAD backend
git grep -n "backend" -- . ':(exclude)docs/superpowers'
```

Esperado: el primer comando no imprime nada; el segundo solo muestra el puntero
al repo privado y el roadmap de producto.

---

### Task 7: Ruleset, rama vieja y PR público

**Files:**
- Actualiza el ruleset `main protegida` (id `28420164`).
- Elimina `origin/feat/backend-desplegable`.
- Crea el PR público.

**Interfaces:**
- Consumes: rama `chore/mover-backend-a-repo-privado` y issue pública `N`.
- Produce: `main` público sin backend, con el ruleset coherente.

- [ ] **Step 1: Quitar el check `backend` del ruleset**

```bash
gh api repos/ASSSIE-SAS/qr-libre/rulesets/28420164 \
  --jq '{name,target,enforcement,conditions,rules,bypass_actors}' > /tmp/ruleset.json
jq '.bypass_actors //= [] | (.rules[] | select(.type=="required_status_checks") | .parameters.required_status_checks) |= map(select(.context!="backend"))' \
  /tmp/ruleset.json > /tmp/ruleset-new.json
gh api --method PUT repos/ASSSIE-SAS/qr-libre/rulesets/28420164 --input /tmp/ruleset-new.json
gh api repos/ASSSIE-SAS/qr-libre/rulesets/28420164 --jq '.rules[] | select(.type=="required_status_checks")'
```

Esperado: la respuesta ya no incluye `backend` en
`required_status_checks`; siguen `android` y `linked-issue`.

- [ ] **Step 2: Borrar la rama pública redundante**

```bash
git push origin --delete feat/backend-desplegable
git branch -D feat/backend-desplegable 2>/dev/null || true
```

Esperado: la rama remota ya no existe.

- [ ] **Step 3: Abrir el PR público**

```bash
git push -u origin chore/mover-backend-a-repo-privado
gh pr create --repo ASSSIE-SAS/qr-libre \
  --base main --head chore/mover-backend-a-repo-privado \
  --title "chore: move the backend to a private repository" \
  --body "Closes #N

El backend se movió a ASSSIE-SAS/qr-libre-backend con su historia. Este PR elimina backend/, el job de CI y las referencias en README/CONTRIBUTING, y quita el check backend del ruleset. La app no cambia."
```

- [ ] **Step 4: Esperar checks y mergear**

```bash
gh pr checks --watch
gh pr merge --merge --delete-branch
```

Esperado: `android` y `linked-issue` en verde; merge aceptado; `main` sin
`backend/`.

- [ ] **Step 5: Verificación final del público**

```bash
git checkout main
git pull
git ls-tree -r --name-only HEAD backend
git grep -n "backend" -- . ':(exclude)docs/superpowers'
gh api repos/ASSSIE-SAS/qr-libre/rulesets/28420164 --jq '.rules[] | select(.type=="required_status_checks")'
git ls-remote --heads origin feat/backend-desplegable
```

Esperado: sin árbol `backend`; solo referencias intencionales; el ruleset sin
`backend`; sin rama remota vieja.

---

### Task 8: Cierre y memoria

**Files:**
- No modifica archivos.

- [ ] **Step 1: Confirmar el repo privado**

```bash
gh repo view ASSSIE-SAS/qr-libre-backend --json visibility,defaultBranchRef
git -C ~/Desktop/qr-libre-backend log --oneline -10
git -C ~/Desktop/qr-libre-backend ls-files | grep -E '^\.env$|fixtures/private/' || echo "sin secretos"
```

Esperado: privado, `main` con la ingesta, sin secretos.

- [ ] **Step 2: Guardar el estado en engram**

Guardar una observación con: nombre del repo privado, SHAs del split, mapeo de
provenance, issue/PR de ambos repos, y el pendiente de desplegar en el servidor
de casa.

- [ ] **Step 3: Reportar**

Resumen para el usuario: qué se movió, qué se eliminó, qué quedó pendiente
(despliegue real, protección del repo privado si suben a Team) y los enlaces a
los PR.

## Rollback

- Antes del merge público, `git reset --hard main` descarta la rama de limpieza.
- Después del merge, `git revert` del commit de limpieza restaura `backend/` en
  el público.
- El repo privado se puede borrar sin afectar al público hasta que se confirme
  la migración; las ramas `backend-main` y `backend-ingesta` quedan locales.
