# Diseño: mover el backend a un repositorio privado

Fecha: 2026-12-01
Estado: pendiente de aprobación

## Intención y por qué

El backend de QR Libre va a recibir avisos de correo de comerciantes y a correr
en un servidor propio. Ese código y su operación no deben seguir creciendo en el
repositorio público de la app. Se mueve a un repositorio privado de la
organización y se elimina del repositorio público, que queda dedicado a la app
Android, al contrato público y a la documentación del producto.

La app sigue siendo open source. El backend privado no cambia la promesa de la
app: una observación de correo nunca se presenta como pago confirmado.

## Objetivos

- Crear `ASSSIE-SAS/qr-libre-backend` como repositorio privado.
- Migrar `backend/` con su historia de git (Opción A, `git subtree split`).
- Migrar la rama local `feat/ingesta-correo` con su trabajo de ingesta y cierre.
- Dejar el backend funcionando como repositorio independiente: CI propia,
  README, DEPLOY, `.gitignore`, licencia y documentación en la raíz.
- Eliminar `backend/` del repositorio público y actualizar CI, README,
  CONTRIBUTING y documentación afectada.
- No romper la app ni su integración continua.

## No objetivos

- Desplegar el backend en el servidor de casa (fase siguiente).
- Cambiar el comportamiento del backend o de la app.
- Mover el firmware (`qr-libre-firmware` ya es privado) o la app Android.
- Reescribir la historia del repositorio público.
- Cambiar la licencia del código ya publicado.

## Anti-objetivos

- Dejar dos copias divergentes de `backend/` en dos repositorios.
- Un CI público que apunte a una carpeta eliminada.
- Perder la rama `feat/ingesta-correo` o su historia.
- Publicar secretos, correos reales o fixtures privados en el repo nuevo.
- Presentar la migración como si borrara el código que ya fue público.

## Restricciones

- `main` del repositorio público está protegido: todo cambio entra por issue y
  pull request, con `Closes #N`.
- El código ya publicado está bajo licencia MIT; el repositorio privado no puede
  revocar esa licencia para lo ya publicado.
- Docker no está instalado en la máquina de desarrollo: el compose y la imagen
  se verifican en el servidor.
- No hay secretos que migrar: el token vive en `.env`, ignorado por git.
- El historial del repositorio público conserva `backend/`; la eliminación es
  solo hacia adelante.

## Enfoques considerados

### A. Mover con historia (elegido)

`git subtree split -P backend` extrae los commits que tocaron `backend/` a una
rama independiente. Esa rama se empuja como `main` del repo privado. La rama
`feat/ingesta-correo` se extrae igual y se rebasa sobre el nuevo `main`.

Ventajas: conserva blame, commits y provenance; el repo privado nace con la
historia real del backend; la revisión futura puede entender por qué el código
está como está.

Costos: el split no incluye archivos fuera de `backend/` (el `.gitignore` raíz y
el documento de la feature quedan fuera), así que el repo privado necesita un
commit de inicialización; además hay que ajustar rutas porque el backend pasa de
`backend/` a la raíz.

### B. Importar limpio (descartado)

Copiar el árbol actual a un repo privado con un commit de importación.

Ventajas: más simple y un solo commit.

Costos: se pierde el blame y la historia; los commits públicos del backend
quedan huérfanos respecto al repo privado. El usuario eligió A.

## Decisiones

### Repositorio

- Nombre: `ASSSIE-SAS/qr-libre-backend`.
- Visibilidad: privada.
- Descripción: backend de QR Libre para ingesta de correo y observaciones.
- La organización está en plan Free: los repos privados no admiten ramas
  protegidas ni rulesets. Se acepta `main` sin protección; la regla de issue
  primero y el PR se mantienen por convención y por el workflow
  `pr-requirements` (que reporta pero no bloquea). Si la org sube a Team, se
  activa la protección.
- Acceso: hoy el único miembro de la org es `STK1321`; no hay equipos. No se
  agregan colaboradores sin una decisión explícita.

### Estructura

El contenido de `backend/` pasa a la raíz del repo privado:

```
Cargo.toml, Cargo.lock, Dockerfile, docker-compose.yml,
.env.example, README.md, DEPLOY.md, src/, tests/, fixtures/
```

- `backend/README.md` pasa a ser `README.md` del repo (retitulado, con enlace al
  repo público de la app).
- `backend/DEPLOY.md` pasa a `DEPLOY.md` y se ajustan las rutas (`cd backend`
  desaparece, `backend/.env` pasa a `.env`).
- El `.gitignore` se escribe de nuevo para la raíz: `/target/`, `.env`,
  `fixtures/private/`, `.DS_Store`.
- Se copia `LICENSE` (MIT) del repo público. El código ya publicado sigue bajo
  MIT; el repo es privado, no propietario.
- Se mueven los documentos del backend: `odd/tasks/bank-email-ingest.md` y
  `odd/tasks/backend-servidor.md`, con rutas relativas a la raíz.

### CI y flujo

- `.github/workflows/ci.yml`: solo el job de backend, sin
  `working-directory: backend`; `cargo test --all-targets` y
  `cargo clippy --all-targets -- -D warnings`.
- `.github/workflows/pr-requirements.yml`: se copia la regla de issue enlazada.
- La rama `feat/ingesta-correo` se migra y se abre un PR en el repo privado.
- Se crea una issue en el repo privado para la ingesta y el despliegue, y el PR
  la cierra.

### Ramas públicas

- Se elimina `origin/feat/backend-desplegable`: su cambio ya está duplicado en
  `main` y dejaría una copia viva del backend en el repo público.
- Las ramas históricas (pre-rewrite, `chore/*`, `test/*`) no se tocan: ya son
  públicas, borrarlas no oculta nada y su eliminación no forma parte de esta
  limpieza. Si se quisiera una purga total de refs, sería un trabajo aparte y
  seguiría sin borrar la historia de `main`.

### Ruleset del repo público

El ruleset `main protegida` exige los checks `android`, `backend` y
`linked-issue`. Al quitar el job `backend`, hay que editar el ruleset para
eliminar ese check requerido; si no, el PR de limpieza queda bloqueado
esperando un estado que ya no se reporta. El cambio se hace con `gh api` como
parte de la limpieza, antes de mergear el PR.

### Documentación y provenance

- Este diseño se versiona en el repo público dentro del PR de limpieza; la
  verificación de referencias colgantes lo excluye explícitamente.
- El documento movido `odd/tasks/backend-servidor.md` conserva una sección de
  provenance con el mapeo de hashes públicos a hashes privados, porque
  `subtree split` y el rebase reescriben los hashes. Las tablas de evidencia
  siguen citando los hashes públicos como referencia histórica.
- Los `README.md` y `DEPLOY.md` se adaptan en el PR privado de la feature, no en
  el commit de inicialización, para evitar conflictos de rebase.

### Fixtures reales

`backend/fixtures/private/` contiene correos reales, está ignorado y no se
versiona. Se copia a mano al working tree del repo privado después del clon,
se mantiene en `.gitignore` y nunca se agrega a git. Si no se copia, se pierde
la evidencia local de las reglas de banco.

### Orden de la migración

1. Crear el repo privado vacío.
2. Extraer `backend-main` de `main` público y empujarlo como `main` privado.
3. Clonar el repo privado y copiar a mano `backend/fixtures/private/` al working
   tree, sin agregarlo a git.
4. En el repo privado, commit de inicialización: `.gitignore`, `LICENSE`, CI,
   reglas de PR y documentos movidos. Sin tocar `README.md` ni `DEPLOY.md` para
   evitar conflictos con la rama de la feature.
5. Extraer `backend-ingesta` de `feat/ingesta-correo`, rebasarlo sobre el nuevo
   `main` y empujarlo como `feat/ingesta-correo` privado.
6. En esa rama, commit de adaptación de rutas y README/DEPLOY para el repo
   independiente, el documento de la feature y el mapeo de provenance.
7. Abrir el PR privado, verificar CI y mergear.
8. Recién entonces, en el repo público: crear la issue, rama, eliminar
   `backend/`, actualizar CI/README/CONTRIBUTING/ROADMAP, quitar el documento
   `odd/tasks/bank-email-ingest.md`, editar el ruleset para eliminar el check
   `backend`, borrar `origin/feat/backend-desplegable` y abrir el PR con
   `Closes #N`.
9. Verificar que el repo público no tenga referencias colgantes y que la app
   siga verde.

### Limpieza del repo público

- Eliminar `backend/` completo.
- Quitar el job `backend` de `.github/workflows/ci.yml`.
- `README.md`: reemplazar la sección «El backend» por un puntero al repo privado.
- `CONTRIBUTING.md`: quitar el backend de la descripción del proyecto y de la
  lista de jobs; aclarar que el backend vive en el repo privado.
- `docs/ROADMAP.md`: mantener el hito de producto, sin instrucciones de código.
- Eliminar `odd/tasks/bank-email-ingest.md` (se movió al privado).
- No tocar Android, firmware ni el sitio web.

## Verificación

Repo privado:

- `cargo test --all-targets` y `cargo clippy --all-targets -- -D warnings` en
  verde.
- `git log main` contiene la historia del backend; `git log` de la rama contiene
  los commits de la ingesta.
- `git ls-files` incluye todo lo que estaba en `backend/` más los archivos de
  inicialización; no incluye `.env` ni `fixtures/private/`.
- `git check-ignore .env fixtures/private/*` confirma que ambos quedan fuera.
- El documento de la feature incluye el mapeo de provenance.
- CI del PR en verde.

Repo público:

- `git ls-tree -r main backend` vacío después del merge.
- `git grep -n "backend" -- . ':(exclude)docs/superpowers/specs/2026-12-01-mover-backend-a-repo-privado-design.md'`
  solo devuelve referencias intencionales (puntero al repo privado, roadmap de
  producto).
- El ruleset ya no exige el check `backend` y el PR de limpieza puede mergear.
- `origin/feat/backend-desplegable` ya no existe.
- CI de Android en verde; no queda ningún job que invoque `cargo`.
- La app no cambia.

## Rollback

- El repo privado es aditivo: si algo falla, se puede borrar sin afectar al
  público.
- La eliminación en el público es un commit reversible (`git revert`) mientras
  no se reescriba la historia.
- Las ramas extraídas (`backend-main`, `backend-ingesta`) quedan locales hasta
  confirmar la migración.

## Riesgos aceptados

- El código del backend ya fue público: queda en la historia, en forks y en
  cachés. El repo privado protege solo el trabajo futuro.
- El código ya publicado sigue bajo MIT. Un repo privado no lo vuelve
  propietario.
- El split no trae el `.gitignore` raíz ni el documento de la feature; se
  resuelven con el commit de inicialización.
- Los enlaces viejos a `qr-libre/tree/main/backend` dejarán de funcionar.
- El compose y la imagen siguen sin verificarse localmente por falta de Docker.
- La org está en Free: el `main` del repo privado queda sin protección. Con un
  solo miembro el riesgo es bajo; si entra más gente o se quiere bloqueo real,
  hay que subir a Team.
- Las ramas históricas del repo público que contienen backend siguen existiendo;
  la migración es hacia adelante y no pretende purgar refs antiguas.
- `subtree split` y el rebase reescriben hashes; la trazabilidad se conserva con
  el mapeo de provenance, no con hashes idénticos.

## Lo que queda al builder

- Redactar el README del repo privado a partir del README del backend.
- Ajustar rutas en DEPLOY y en los documentos movidos.
- Decidir el texto exacto del puntero en README/CONTRIBUTING públicos.
- Nombrar la issue privada y la issue pública.
