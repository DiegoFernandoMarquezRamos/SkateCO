# Reglas de Rol — QA y CI/CD (SkateCO / SCO)

**Ámbito:** `.github/workflows/`, tests en `Backend/` y `Aplicacion/`, [`docs/plan-de-pruebas.md`](../plan-de-pruebas.md)  
**Fuentes de verdad:** [`docs/handover-antigravity.md`](../handover-antigravity.md) y [`docs/plan-de-pruebas.md`](../plan-de-pruebas.md)

---

## 1. Reglas Técnicas Obligatorias
- **Framework de pruebas en Android (Gradle 9+):**
  - Usar **JUnit 5** con `de.mannodermaus.android-junit5` y **`junit-platform-launcher`**.
  - Usar extensiones **`@ExtendWith`** de JUnit 5.
  - Librerías base: **MockK**, **Turbine** (para `StateFlow`), **`BundledSQLiteDriver`** (para Room en local) y **`TestListenableWorkerBuilder`** (para `@HiltWorker`).
- **Corrutinas en tests y producción:** Nunca silenciar ni capturar `CancellationException` en bloques `catch` genéricos.
- **Pruebas en Backend:** JUnit 5 + **Testcontainers** (`postgis/postgis:16-3.4` y LocalStack) + **`MockMvc`** (`jwt()`).
- **Trazabilidad:** Mantener actualizada la matriz **`CP-01` a `CP-14`** (vinculada a `RF-01`–`RF-12` y `HU-01`–`HU-04`) en [`docs/plan-de-pruebas.md`](../plan-de-pruebas.md) y en Notion.
- **CI/CD en GitHub Actions:**
  - Workflows filtrados por rutas de módulo (`Backend/**` y `Aplicacion/**`, o `backend/**` y `android/**` según corresponda) para no ejecutar compilaciones cruzadas innecesarias.

---

## 2. Restricciones ("Qué NO hacer")
- **NO** usar **`@get:Rule`** ni reglas/runners de JUnit 4 en nuevos tests de Android.
- **NO** capturar `CancellationException` en `catch (e: Exception)` genéricos (re-lanzar siempre o capturar excepciones específicas).
- **NO** omitir `junit-platform-launcher` en entornos con Gradle 9+.
- **NO** validar consultas espaciales de Backend contra H2.
- **NO** añadir pasos de despliegue a Google Cloud en los workflows de CI/CD mientras el despliegue cloud siga aparcado.

---

## 3. Criterios de Traspaso a Otros Grupos
- **Hacia Backend o Android:** Cuando un caso `CP-01`–`CP-14` falle o quede bloqueado por un defecto de código, migración o contrato, registrar el traspaso en [`docs/handover-antigravity.md`](../handover-antigravity.md) (y en la Bitácora de Notion) indicando: caso `CP-XX`, traza del fallo, archivo/método afectado y condición para re-ejecutar.
