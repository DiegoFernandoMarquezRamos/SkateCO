---
trigger: always_on
---

# Reglas de Contexto Vigente — SkateCO (SCO)

1. **Fuente de verdad:** Toma siempre como referencia [`docs/handover-antigravity.md`](../../docs/handover-antigravity.md) y [`docs/Analisis_Funcional_SCO.md`](../../docs/Analisis_Funcional_SCO.md). Ignora el anteproyecto antiguo.
2. **Despliegue Cloud:** El despliegue en Google Cloud está aparcado. No configures ni modifiques infraestructura cloud salvo que el usuario lo pida explícitamente; prioriza desarrollo y pruebas locales (Docker Compose / Testcontainers / LocalStack).
3. **Stack Backend:** Spring Boot 3, Java 21, Spring Security (JWT `USER`/`ADMIN`, bloqueo tras 5 intentos fallidos), Hibernate Spatial 6 / JTS (`Point` SRID 4326, `Coordinate(lon, lat)`, índice GiST, sin `PostgisDialect`), Flyway (`ddl-auto: validate`), Testcontainers (PostGIS / LocalStack) y `MockMvc` (`jwt()`).
4. **Stack Android:** Kotlin, Jetpack Compose, Clean Architecture + MVVM + UDF, Hilt, Room SSOT (`PENDIENTE_SYNC`, `SINCRONIZANDO`, `SINCRONIZADO`, `ERROR_SYNC`, UUID en cliente), `WorkManager` (`@HiltWorker` + `TestListenableWorkerBuilder`), MapLibre Native SDK (`org.maplibre.gl:android-sdk` en `AndroidView` + `LifecycleEventObserver`, estilo `Dark` de OpenFreeMap, `debounce(300)`, clustering nativo), Edge AI con LiteRT (`XNNPACK` / `GPU`, sin NNAPI), WebP sin EXIF (`androidx.exifinterface:exifinterface` 1.4.2+), JUnit 5 (`de.mannodermaus.android-junit5` + `junit-platform-launcher`), MockK, Turbine y `BundledSQLiteDriver`.
