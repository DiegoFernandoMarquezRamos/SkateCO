# Plan de Pruebas — SkateCO (SCO)

**Proyecto:** SkateCO (`com.ud4.skateco` / `com.skateco.sco`)  
**Fecha objetivo de entrega:** 11 de diciembre de 2026  
**Referencias vigentes:** [`docs/handover-antigravity.md`](handover-antigravity.md) y [`docs/Analisis_Funcional_SCO.md`](Analisis_Funcional_SCO.md)

---

## 1. Objetivo y Alcance

Definir la estrategia, el entorno de ejecución y los casos de prueba necesarios para verificar el correcto funcionamiento del ecosistema **SkateCO** (Backend REST + Cliente Android *Offline-First*), asegurando la trazabilidad con los requisitos funcionales (`RF-01` a `RF-12`) y las cinco vistas especificadas (`VISTA-01` a `VISTA-05`).

### Límites del alcance actual
- **Entorno 100 % local y reproducible:** Todas las pruebas de integración se ejecutan en local mediante **Docker / Testcontainers** (PostGIS y LocalStack) y **Room (`BundledSQLiteDriver`)** en JVM/emulador.
- **Despliegue en Google Cloud aparcado:** No se incluyen pruebas de infraestructura cloud, pipelines de despliegue ni servicios administrados remotos en esta fase.

---

## 2. Estrategia y Stack de Testing

### 2.1. Backend (`Backend/` — Spring Boot 3, Java 21)
| Capa / Tipo de Prueba | Herramientas | Qué valida |
| :--- | :--- | :--- |
| **Migraciones y Esquema** | Flyway + Hibernate (`ddl-auto: validate`) | Coherencia exacta entre entidades JPA/Hibernate Spatial 6 y el DDL en PostgreSQL/PostGIS. |
| **Persistencia Espacial** | Testcontainers (`postgis/postgis:16-3.4`) + JTS | Geometrías `Point` SRID 4326 con orden `Coordinate(lon, lat)`, índice **GiST**, *Bounding Box* y `ST_DWithin` (sin `PostgisDialect`). |
| **Almacenamiento S3** | Testcontainers (**LocalStack**) | Generación de *Presigned URLs* y flujo de subida/referencia de `fotos_spot` en formato `image/webp`. |
| **Controladores y Seguridad** | `MockMvc` + `spring-security-test` (`jwt()`) | Contratos REST, RBAC (`USER` / `ADMIN`), validación de DTOs y bloqueo temporal tras 5 intentos fallidos. |
| **Lógica de Negocio** | JUnit 5 + Mockito | Casos de uso de autenticación, alta de *spots*, unicidad de voto y moderación. |

### 2.2. Cliente Android (`Aplicacion/` — Kotlin, Jetpack Compose)
| Capa / Tipo de Prueba | Herramientas | Qué valida |
| :--- | :--- | :--- |
| **Dominio y ViewModels (MVVM + UDF)** | **JUnit 5** (`de.mannodermaus.android-junit5` + `junit-platform-launcher`), **MockK**, **Turbine** | Emisión determinista de estados en `StateFlow`, validaciones de formularios, manejo de errores y *debounce(300)* en cámara. |
| **Persistencia Local (SSOT)** | Room + **`BundledSQLiteDriver`** | Transiciones de estado (`PENDIENTE_SYNC`, `SINCRONIZANDO`, `SINCRONIZADO`, `ERROR_SYNC`), generación de UUID en cliente y consultas reactivas offline. |
| **Sincronización Diferida** | WorkManager (`@HiltWorker`) + **`TestListenableWorkerBuilder`** | Reintentos con `NetworkType.CONNECTED`, paso de estados y limpieza tras subida exitosa. |
| **Multimedia y Privacidad** | JUnit 5 + `androidx.exifinterface:exifinterface` (1.4.2+) | Submuestreo (`inSampleSize`), compresión a WebP y eliminación verificada de metadatos EXIF (GPS, dispositivo, fecha). |
| **Edge AI (On-Device)** | LiteRT (`XNNPACK` / `GPU`, sin NNAPI) | Filtro preliminar local para descartar imágenes negras o *spam* visual sin bloquear el hilo principal. |
| **UI y Cartografía** | Compose UI Test + `AndroidView` (`MapLibre` + `LifecycleEventObserver`) | Renderizado de `VISTA-01` a `VISTA-05`, ciclo de vida del mapa y flujo completo de invitado (`GUEST`) vs. autenticado. |

---

## 3. Matriz Consolidada de Casos de Prueba (`CP-01` a `CP-14`)

Estado verificado frente a la base de código actual en Backend (`2777983` + `f4e2be2` + `e0f35f5`, **12/12** tests en verde sobre Testcontainers PostGIS + LocalStack + `MockMvc`: `AuthIntegrationTest` 3/3, `OpenApiIntegrationTest` 1/1, `PhotoPresignIntegrationTest` 2/2, `SpotSpatialIntegrationTest` 4/4, `UserCrudIntegrationTest` 2/2) y Android (`e9f9f21` + `a0e1a7c` + `ef94c30` + `04fd071`, **39/39** tests en verde con JUnit 5, `BundledSQLiteDriver`, `TestListenableWorkerBuilder`, MockK y Turbine — incluyendo `CreateSpotViewModelTest` 5/5, `MapViewModelTest` 3/3, `SpotPhotoResolverTest` 3/3, `MapBoundsNormalizationTest` 4/4, `SpotRemoteDataSourceTest` 4/4, `LoginViewModelTest` 10/10 — más `:app:assembleDebug` OK). Cobertura consolidada: **14/14 casos (`CP-01`–`CP-14`)**.

| ID | Alias Módulo | Caso de Prueba | Requisitos / Vista | Capa | Clase y Método de Test Implementado | Estado Actual |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **CP-01** | `CP-AUTH-01` | Registro, inicio de sesión (`USER` / `ADMIN`) y gestión de perfil/contraseña/baja propia | `RF-01` (`VISTA-01`, `VISTA-05`) | Backend (`MockMvc` + PostGIS) | `Backend/src/test/java/com/ud4/skateco/AuthIntegrationTest.java` (`cp01_registerAndLoginUserAndAdminWithJwtClaimsAndNoSensitiveFields`) + `Backend/src/test/java/com/ud4/skateco/UserCrudIntegrationTest.java` (2/2 OK: `GET/PATCH/DELETE /api/users/me`, `PUT /api/users/me/password`, preservación de spots) | **Aprobado** (`2777983`, `e0f35f5`) |
| **CP-02** | `CP-AUTH-02` | Bloqueo temporal (15 min, `423 Locked`) tras 5 intentos fallidos incluso con contraseña correcta al 6.º | `RF-02` (`VISTA-01`) | Backend (`MockMvc` + PostGIS) | `Backend/src/test/java/com/ud4/skateco/AuthIntegrationTest.java` (`cp02_lockAccountAfterFiveFailedAttemptsEvenWithCorrectPasswordOnSixth`) | **Aprobado** (`2777983`) |
| **CP-03** | `CP-AUTH-04` | Modo Invitado (`GUEST`), registro en UI y detección offline previa a HTTP en login | `RF-01`, `RF-03` (`VISTA-01`) | Android (ViewModel + Turbine) | `Aplicacion/app/src/test/java/com/ud4/skateco/ui/viewmodel/LoginViewModelTest.kt` (10/10 OK: bloqueo offline previo a HTTP, `Continue as Guest`, login/registro y parseo `400`/`409`/`423`) | **Aprobado** (`a0e1a7c`, `ef94c30`) |
| **CP-04** | `CP-MAP-01` | Consulta espacial por *Bounding Box* (SRID 4326, `Coordinate(lon, lat)`, índice GiST) y normalización en zoom amplio | `RF-03` (`VISTA-02`) | Backend + Android | `Backend/src/test/java/com/ud4/skateco/SpotSpatialIntegrationTest.java` (`cp04_boundingBoxAndObstacleFilterWithPostgisGist`) + `Aplicacion/app/src/test/java/com/ud4/skateco/ui/components/MapBoundsNormalizationTest.kt` (4/4 OK) | **Aprobado** (`2777983`, `ef94c30`) |
| **CP-05** | `CP-MAP-02` | Filtrado por tipo de obstáculo en API y caché reactiva de Room | `RF-05` (`VISTA-02`) | Backend + Android | `Backend/src/test/java/com/ud4/skateco/SpotSpatialIntegrationTest.java` (`cp04_boundingBoxAndObstacleFilterWithPostgisGist`) + `Aplicacion/app/src/test/java/com/ud4/skateco/data/local/SpotDaoBundledSqliteTest.kt` (`observeSpots filters reactively by obstacleCode and query`) | **Aprobado** (`2777983`, `e9f9f21`) |
| **CP-06** | `CP-MAP-03` | *Debounce* de cámara (300 ms) + `distinctUntilChanged` y ciclo de vida MapLibre | `RF-03`, `RF-04` (`VISTA-02`) | Android (Turbine + MockK) | `Aplicacion/app/src/test/java/com/ud4/skateco/ui/viewmodel/MapViewModelTest.kt` (`camera bounds changes are debounced by 300ms and deduplicated`) | **Aprobado** (`e9f9f21`) |
| **CP-07** | `CP-MAP-04` | Exploración Offline desde Room SSOT preservando pendientes locales | `RF-03`, `RF-08` (`VISTA-02`) | Android (Room `BundledSQLiteDriver` + Turbine) | `Aplicacion/app/src/test/java/com/ud4/skateco/ui/viewmodel/MapViewModelTest.kt` (`uiState emits offline flag when refresh fails and keeps Room spots`) + `Aplicacion/app/src/test/java/com/ud4/skateco/data/local/SpotDaoBundledSqliteTest.kt` (`mergeRemoteSpotsPreservingPending never overwrites PENDIENTE_SYNC or SINCRONIZANDO rows`) | **Aprobado** (`e9f9f21`) |
| **CP-08** | `CP-SPOT-01` | Creación Offline de spot en Room con UUID generado en cliente, GPS real, foto WebP y encolado en WorkManager | `RF-07`, `RF-08` (`VISTA-04`) | Android (ViewModel + Room + Retrofit) | `Aplicacion/app/src/test/java/com/ud4/skateco/ui/viewmodel/CreateSpotViewModelTest.kt` (5/5 OK: GPS real, rechazo `isMock`, `EdgeAiSpotFilter`, múltiples obstáculos) + `Aplicacion/app/src/test/java/com/ud4/skateco/data/remote/SpotRemoteDataSourceTest.kt` (4/4 OK: flujo `create -> presign -> PUT -> confirm`) + `SpotDaoBundledSqliteTest.kt` | **Aprobado** (`a0e1a7c`, `ef94c30`, `04fd071`) |
| **CP-09** | `CP-SPOT-02` | Sincronización diferida con `WorkManager` (`PENDIENTE_SYNC` → `SINCRONIZADO`, reintento con `ERROR_SYNC` y re-lanzamiento de `CancellationException`) | `RF-08` (`VISTA-04`) | Android (`TestListenableWorkerBuilder`) | `Aplicacion/app/src/test/java/com/ud4/skateco/data/worker/SpotSyncWorkerTest.kt` (3/3: `doWork transitions PENDIENTE_SYNC to SINCRONIZADO...`, `doWork marks ERROR_SYNC and returns retry...`, `doWork rethrows CancellationException...`) | **Aprobado** (`e9f9f21`) |
| **CP-10** | `CP-SPOT-03` | Submuestreo, compresión a WebP y eliminación verificada de metadatos EXIF (`TAG_GPS_*`, `TAG_MAKE`, `TAG_MODEL`) | `RF-09` (`VISTA-04`) | Android (`ExifInterface` 1.4.2+) | `Aplicacion/app/src/test/java/com/ud4/skateco/data/media/ImagePrivacyProcessorTest.kt` (2/2 OK: submuestreo, compresión WebP y limpieza verificada de `TAG_GPS_*`, `TAG_MAKE` y `TAG_MODEL` con `ExifInterface` 1.4.2+) | **Aprobado** (`a0e1a7c`) |
| **CP-11** | `CP-SPOT-05` | Subida desacoplada S3 (*Presigned PUT*), lectura por *Presigned GET URL* (Coil 3) y limpieza S3 post-commit | `RF-06`, `RF-09` (`VISTA-03`, `VISTA-04`) | Backend (PostGIS + LocalStack) + Android | `Backend/src/test/java/com/ud4/skateco/PhotoPresignIntegrationTest.java` (2/2 OK: presign + PUT + confirm + GET HTTP real sobre `url` + borrado S3 post-commit) + `Aplicacion/app/src/test/java/com/ud4/skateco/ui/components/SpotPhotoResolverTest.kt` (3/3 OK: prioridad local/remota y `cacheKey` estable) | **Aprobado** (`f4e2be2`, `e0f35f5`, `ef94c30`) |
| **CP-12** | `CP-SPOT-04` | Filtro visual Edge AI con LiteRT (`XNNPACK` / `GPU`, con NNAPI deshabilitado) | `RF-10` (`VISTA-04`) | Android (LiteRT) | `Aplicacion/app/src/test/java/com/ud4/skateco/data/media/EdgeAiSpotFilterTest.kt` (2/2: `createInterpreterOptions enables XNNPACK and disables NNAPI`, `createInterpreterOptions for GPU also keeps NNAPI disabled`) | **Aprobado** (`e9f9f21`) |
| **CP-13** | `CP-VAL-01` / `CP-VAL-02` | Validación por proximidad GPS (`ST_DWithin` < 100 m; `400` a 500 m), voto único (`409`) y edición/borrado de spots con ownership | `RF-11` (`VISTA-03`) | Backend (Testcontainers PostGIS + `MockMvc`) | `Backend/src/test/java/com/ud4/skateco/SpotSpatialIntegrationTest.java` (4/4 OK: proximidad, `409` doble voto, `PATCH`/`DELETE /api/spots/{id}` por creador/`ADMIN` y `403` para terceros) | **Aprobado** (`2777983`, `e0f35f5`) |
| **CP-14** | `CP-MOD-01` / `CP-AUTH-03` | RBAC en `/api/admin/**` (`401`/`403`), moderación de spots, catálogo `tipos_obstaculo` y baja admin de usuarios (guarda último `ADMIN`) | `RF-01`, `RF-12` (`VISTA-05`) | Backend (`MockMvc` + `jwt()` + PostGIS) | `Backend/src/test/java/com/ud4/skateco/AuthIntegrationTest.java` (`cp03_adminEndpointsRequireAdminRoleWithMockMvcJwt`) + `SpotSpatialIntegrationTest.java` (4/4) + `UserCrudIntegrationTest.java` (`DELETE /api/admin/users/{id}`, guarda último `ADMIN`) | **Aprobado** (`2777983`, `e0f35f5`) |

> **Nota de cobertura adicional (`CP-VAL-03`):** `SpotDetailViewModel` y `SpotDetailScreen` (`a0e1a7c`) ya leen Room SSOT y deshabilitan el botón de validación GPS en modo offline; la comprobación de *Mock Locations* (`isFromMockProvider`) se completará en pruebas instrumentadas sobre emulador/dispositivo físico.

---

## 4. Detalle de Casos de Prueba por Módulo

### 4.1. Autenticación, Roles y Seguridad (`RF-01`, `RF-02` — `VISTA-01`)
| ID | Caso de Prueba | Capa | Entrada / Precondición | Resultado Esperado |
| :--- | :--- | :--- | :--- | :--- |
| **CP-AUTH-01** (`CP-01`) | Registro e inicio de sesión exitoso (`USER` / `ADMIN`) | Backend (`MockMvc` + PostGIS) | Credenciales válidas en `usuarios` + `credenciales_usuario`. | `201 Created` (registro) / `200 OK` (login) con JWT válido conteniendo el rol correspondiente; contraseña y metadatos de bloqueo nunca expuestos en DTOs. |
| **CP-AUTH-02** (`CP-02`) | Bloqueo temporal tras 5 intentos fallidos | Backend (JUnit 5 / `MockMvc`) | 5 peticiones de login consecutivas con contraseña incorrecta. | `intentos_fallidos` llega a 5, se establece `bloqueado_hasta` (+15 min) y el 6.º intento devuelve `423 Locked` (`ACCOUNT_LOCKED`) aunque la contraseña sea correcta. |
| **CP-AUTH-03** (`CP-14`) | Acceso denegado por RBAC en endpoints de administración | Backend (`MockMvc` + `jwt()`) | Token con rol `USER` o petición sin token sobre `/api/admin/**`. | `403 Forbidden` para `USER` y `401 Unauthorized` sin token. |
| **CP-AUTH-04** (`CP-03`) | Modo Invitado (`GUEST`) y detección offline en login | Android (ViewModel + Turbine) | Sin conexión (`NetworkMonitor` offline) o pulsación en *"Continue as Guest"*. | El login sin red muestra aviso sin lanzar petición HTTP; el acceso invitado navega a `VISTA-02` en solo lectura desde Room. |

### 4.2. Mapa, Búsqueda Espacial y Filtros (`RF-03`, `RF-04`, `RF-05` — `VISTA-02`)
| ID | Caso de Prueba | Capa | Entrada / Precondición | Resultado Esperado |
| :--- | :--- | :--- | :--- | :--- |
| **CP-MAP-01** (`CP-04`) | Consulta espacial por *Bounding Box* | Backend (Testcontainers PostGIS) | Coordenadas `Coordinate(lon, lat)` en SRID 4326 con *spots* dentro y fuera del área. | Devuelve únicamente *spots* en estado `PUBLICADO` dentro del polígono usando el índice GiST (`idx_spots_geometria`). |
| **CP-MAP-02** (`CP-05`) | Filtrado por tipo de obstáculo | Backend + Android | Selección de chips (`STAIRS`, `HANDRAIL`, `LEDGE`, etc.). | Filtra reactivamente tanto en la API como sobre la caché local de Room (`tipos_obstaculo` / `obstaculos_spot`). |
| **CP-MAP-03** (`CP-06`) | *Debounce* de cámara (300 ms) y ciclo de vida MapLibre | Android (Turbine + Compose) | Múltiples eventos rápidos de movimiento/zoom en `< 300 ms` y cambios `ON_RESUME`/`ON_PAUSE`. | Solo se dispara una petición tras estabilizarse 300 ms; `LifecycleEventObserver` gestiona correctamente el `MapView` sin fugas. |
| **CP-MAP-04** (`CP-07`) | Exploración Offline desde Room SSOT | Android (Room `BundledSQLiteDriver`) | Dispositivo sin red con *spots* cacheados previamente. | `Flow<List<SpotEntity>>` emite los *spots* locales y se muestra el indicador discreto de modo sin conexión. |

### 4.3. Alta de Spot, Offline-First, Multimedia y Edge AI (`RF-07`, `RF-08`, `RF-09`, `RF-10` — `VISTA-04`)
| ID | Caso de Prueba | Capa | Entrada / Precondición | Resultado Esperado |
| :--- | :--- | :--- | :--- | :--- |
| **CP-SPOT-01** (`CP-08`) | Creación Offline en Room con UUID en cliente | Android (Room + `BundledSQLiteDriver`) | Usuario autenticado pulsa `GUARDAR SPOT` sin cobertura. | Se genera UUID en cliente, se guarda en Room con estado `PENDIENTE_SYNC`, WebP en `filesDir` y se encola el worker. |
| **CP-SPOT-02** (`CP-09`) | Sincronización diferida con `WorkManager` | Android (`TestListenableWorkerBuilder`) | Spot en `PENDIENTE_SYNC` y red disponible (`NetworkType.CONNECTED`). | Transición `PENDIENTE_SYNC` → `SINCRONIZANDO` → `SINCRONIZADO`; ante fallo transitorio pasa a `ERROR_SYNC` / reintento sin duplicar registro gracias al UUID. |
| **CP-SPOT-03** (`CP-10`) | Compresión WebP y eliminación de metadatos EXIF | Android (`ExifInterface` 1.4.2+) | Imagen JPEG original con etiquetas GPS, modelo de cámara y orientación. | Archivo resultante en formato `image/webp` con peso reducido y sin etiquetas EXIF sensibles (`TAG_GPS_*`, `TAG_MAKE`, `TAG_MODEL` vacíos). |
| **CP-SPOT-04** (`CP-12`) | Filtro visual Edge AI con LiteRT (`XNNPACK` / `GPU`) | Android (LiteRT) | Imagen válida de entorno urbano vs. imagen en negro / *spam*. | La imagen válida supera el umbral; el *spam* se rechaza localmente antes de solicitar URL prefirmada (siempre con NNAPI desactivado). |
| **CP-SPOT-05** (`CP-11`) | Flujo de subida desacoplada S3 (*Presigned URL*) | Backend (Testcontainers LocalStack) | Solicitud de URL prefirmada + PUT directo del WebP + registro en `fotos_spot`. | El objeto queda almacenado en el bucket de LocalStack y `fotos_spot` persiste `object_key`, `image/webp` y `peso_bytes > 0`. |

### 4.4. Validación Comunitaria y Moderación (`RF-06`, `RF-11`, `RF-12` — `VISTA-03`, `VISTA-05`)
| ID | Caso de Prueba | Capa | Entrada / Precondición | Resultado Esperado |
| :--- | :--- | :--- | :--- | :--- |
| **CP-VAL-01** (`CP-13`) | Validación por proximidad GPS (`ST_DWithin` < 100 m) | Backend (Testcontainers PostGIS) | Usuario envía coordenadas a 40 m del *spot* vs. a 500 m. | Acepta el voto a 40 m (`201 Created`); rechaza con error de dominio (`400 Bad Request`) a 500 m. |
| **CP-VAL-02** (`CP-13`) | Prevención de doble voto (`UNIQUE (spot_id, usuario_id)`) | Backend (PostGIS) | Mismo usuario intenta votar dos veces el mismo *spot*. | El segundo intento es rechazado con `409 Conflict` manteniendo la integridad de `validaciones_spot`. |
| **CP-VAL-03** | Bloqueo de *Mock Locations* y modo Offline en detalle | Android (ViewModel + MockK) | Proveedor de ubicación simulado (`isFromMockProvider`) o sin conexión. | Se bloquea el envío de validación mostrando aviso al usuario; el botón queda deshabilitado sin red. |
| **CP-MOD-01** (`CP-14`) | Aprobación, archivo y gestión de catálogo (`ADMIN`) | Backend (`MockMvc` + `jwt()`) | Usuario con rol `ADMIN` aprueba/archiva un *spot* o añade un tipo en `tipos_obstaculo`. | El *spot* cambia a `PUBLICADO` o `ARCHIVADO` y el nuevo tipo queda disponible en el catálogo. |

---

## 5. Criterios de Aceptación y Comandos de Ejecución Local

### Criterios de salida para la entrega
1. **Backend:** Arranque limpio de migraciones Flyway con `ddl-auto: validate`, suite de `MockMvc` y Testcontainers (PostGIS + LocalStack) en verde al 100 %.
2. **Android:** Compilación limpia y ejecución sin fallos de los tests unitarios JUnit 5 (ViewModels con Turbine/MockK, Room con `BundledSQLiteDriver`, `WorkManager` con `TestListenableWorkerBuilder` y limpieza EXIF).
3. **Trazabilidad:** Todos los requisitos `RF-01` a `RF-12` cubiertos por al menos un caso de prueba automatizado o de verificación documentada.

### Comandos de verificación local
- **Backend (requiere Docker activo para Testcontainers):**
  ```powershell
  cd Backend
  mvn test
  ```
- **Android (tests unitarios locales JUnit 5):**
  ```powershell
  cd Aplicacion
  .\gradlew.bat testDebugUnitTest
  ```
