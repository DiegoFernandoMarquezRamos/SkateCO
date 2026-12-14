# Guía de Ramas y Traspasos — SkateCO (SCO)

## 1. Convenio de Ramas en GitHub
- **Rama principal estable:** `main` (solo recibe merges verificados desde `develop` o entregas cerradas).
- **Rama base de integración:** `develop` (punto de partida para todas las tareas diarias).
- **Ramas cortas por rol y tarea:**
  - **Backend:** `feat/backend-<modulo>` o `fix/backend-<bug>` (ej. `feat/backend-postgis-flyway`, `fix/backend-jwt-lockout`).
  - **Android:** `feat/android-<modulo>` o `fix/android-<bug>` (ej. `feat/android-map-offline`, `feat/android-workmanager-sync`).
  - **QA / CI-CD / Docs:** `chore/qa-<alcance>` o `docs/<alcance>` (ej. `chore/qa-testcontainers`, `docs/plan-de-pruebas`).

### Reglas básicas de flujo
1. Cada rama debe cubrir **una única tarea acotada** de un solo rol.
2. Antes de abrir PR hacia `develop`, ejecutar las pruebas locales del módulo afectado (`mvn test` en `Backend/` o `.\gradlew.bat testDebugUnitTest` en `Aplicacion/`).
3. No mezclar cambios de Backend, Android y configuración cloud en la misma rama.

---

## 2. Plantilla de Traspaso entre Grupos

Cuando un grupo termine una pieza que desbloquea a otro, o detecte un fallo/cambio de contrato que dependa de otro rol, debe añadir una entrada en `## Traspasos Activos` dentro de [`docs/handover-antigravity.md`](../handover-antigravity.md) (y registrarla en Notion si aplica) con estos 5 campos:

```markdown
### [YYYY-MM-DD] <Origen> -> <Destino>: <Título breve>
- **Rama / Referencia:** `feat/...` (y enlace a Notion si aplica)
- **Qué falló o cambió:** Descripción concreta (endpoint, DTO, migración, estado de Room o caso `CP-XX`).
- **Dónde:** Archivo(s) o clase(s) exacta(s).
- **Qué se espera del rol receptor:** Acción concreta necesaria para desbloquear o verificar.
- **Criterio de cierre:** Test o `CP-XX` que debe pasar tras el cambio.
```
