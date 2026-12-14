# Handover Diario — SkateCO (SCO)

## Foco actual
- MVP local operativo de **SkateCO (SCO)** en rama `dev` (Backend Spring Boot + PostGIS Docker + Swagger UI + Cliente Android conectado por USB `adb reverse`), manteniendo el despliegue en Google Cloud aparcado.
- **Próximos pasos (Sprint 3):**
  - Añadir flujo/botón de registro en `LoginScreen` (el método `LoginViewModel.register()` ya existe).
  - Conectar en Retrofit la validación GPS (`POST /api/spots/{id}/validaciones`) y moderación `ADMIN` desde `SpotDetailViewModel` y `ProfileViewModel`.
  - Añadir servicio `localstack` a `Backend/docker-compose.yml` para pruebas interactivas de subida de fotos WebP en local.

## Decisiones vigentes
- **Fuente de verdad:** [`docs/Analisis_Funcional_SCO.md`](Analisis_Funcional_SCO.md), [`docs/api-contracts.md`](api-contracts.md), este handover y las reglas de rol en `docs/roles/`; ignorar el anteproyecto anterior.
- **Despliegue cloud:** Aparcado por ahora; prioridad absoluta a desarrollo local (Docker Compose, Testcontainers, LocalStack) y QA.
- **Puertos y entorno local:** PostgreSQL PostGIS en Docker en puerto **`5433`** (`Backend/docker-compose.yml` y `DB_URL` por defecto en `application.yml`), Backend en puerto **`8081`** (`server.port: ${PORT:8081}`, Swagger UI en `/swagger-ui.html`), y Android apuntando a `http://localhost:8081/` en `NetworkModule.kt` con `usesCleartextTraffic="true"` solo en `src/debug/AndroidManifest.xml` para pruebas en móvil físico vía `adb reverse tcp:8081 tcp:8081`.
- **Backend:** Spring Boot 3, Java 21, Spring Security (JWT `USER`/`ADMIN`, bloqueo tras 5 intentos), Hibernate Spatial 6 / JTS (`Point` SRID 4326, `Coordinate(lon, lat)`, índice GiST, sin `PostgisDialect`), Flyway (`ddl-auto: validate`), URLs prefirmadas (PUT directo), `springdoc-openapi-starter-webmvc-ui` (`2.8.5`), Testcontainers (PostGIS / LocalStack) y `MockMvc` (`jwt()`).
- **Android:** Kotlin, Jetpack Compose, Clean Architecture + MVVM + UDF, Hilt, Room SSOT (`PENDIENTE_SYNC`, `SINCRONIZANDO`, `SINCRONIZADO`, `ERROR_SYNC`, UUID en cliente, sin sobrescribir pendientes al refrescar), `WorkManager` (`@HiltWorker` + `TestListenableWorkerBuilder`, desactivando `WorkManagerInitializer`), Retrofit/OkHttp alineado con `docs/api-contracts.md` (`OkHttpS3DirectUploader` para PUT directo WebP), MapLibre Native SDK (`org.maplibre.gl:android-sdk` en `AndroidView` + `LifecycleEventObserver`, estilo `Dark` de OpenFreeMap, `debounce(300)` + `distinctUntilChanged` + `flatMapLatest`, clustering nativo), Edge AI con LiteRT (`XNNPACK` / `GPU`, sin NNAPI), WebP sin EXIF (`androidx.exifinterface:exifinterface` 1.4.2+), JUnit 5 (`de.mannodermaus.android-junit5` + `junit-platform-launcher`), MockK, Turbine y `BundledSQLiteDriver`.

## Reglas por Rol
- **Backend:** [`docs/roles/backend.md`](roles/backend.md)
- **Android:** [`docs/roles/android.md`](roles/android.md)
- **QA / CI-CD:** [`docs/roles/qa-ci.md`](roles/qa-ci.md)
- **Ramas y Traspasos:** [`docs/roles/ramas-y-traspasos.md`](roles/ramas-y-traspasos.md)

## Protocolo de Traspaso entre Grupos
1. **Cuándo activar un traspaso:** Siempre que un fallo, bloqueo o cambio de contrato cruce fronteras entre Backend, Android o QA/CI (por ejemplo: cambio en un DTO, endpoint, claim JWT, estado de Room o fallo en `CP-01`–`CP-14`).
2. **Dónde registrarlo:** Anotar el traspaso en la sección inferior de este archivo (o en la **Bitácora de Decisiones y Bugs** de Notion) siguiendo la plantilla de [`docs/roles/ramas-y-traspasos.md`](roles/ramas-y-traspasos.md).
3. **Regla de oro:** Ningún grupo modifica código fuera de su dominio sin dejar trazado el motivo y el contrato esperado.

## Espacio de Trabajo en Notion
- **Página principal — SkateCO (SCO) — Workspace y Decisiones Vigentes:** https://app.notion.com/p/4311f96723748181b258c99771b7c93e?pvs=204
- **Base de datos — Tareas e Hitos — SkateCO:** https://app.notion.com/p/4311f9672374817c8c6fcd52eb7426ed (`collection://4311f967-2374-81c5-9ea4-000b0ed8fc7b`)
- **Base de datos — Matriz de Pruebas (CP-01 a CP-14):** https://app.notion.com/p/4311f96723748139aed6f7d8a74fec33 (`collection://4311f967-2374-81a0-8251-000bc484f163`)
- **Base de datos — Bitácora de Decisiones y Bugs:** https://app.notion.com/p/4311f967237481f6849ffad0921bee1a (`collection://4311f967-2374-8190-928f-000b1af95a23`)

## Traspasos Activos
- *(Sin traspasos pendientes actualmente).*
