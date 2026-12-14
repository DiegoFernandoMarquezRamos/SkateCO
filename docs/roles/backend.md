# Reglas de Rol — Backend (SkateCO / SCO)

**Ámbito:** `Backend/`  
**Fuentes de verdad:** [`docs/handover-antigravity.md`](../handover-antigravity.md) y [`docs/Analisis_Funcional_SCO.md`](../Analisis_Funcional_SCO.md)

---

## 1. Reglas Técnicas Obligatorias
- **Stack base:** Spring Boot 3 y Java 21.
- **Persistencia espacial (Hibernate Spatial 6 / JTS):**
  - Usar `org.locationtech.jts.geom.Point` con **SRID 4326**.
  - Respetar el orden de coordenadas **`Coordinate(lon, lat)`** (longitud primero, latitud segundo).
  - Mantener índice espacial **GiST** (`idx_spots_geometria`) y consultas nativas/espaciales con `ST_DWithin` y *Bounding Box*.
  - Sin `PostgisDialect` (Hibernate 6 resuelve el soporte espacial automáticamente).
- **Migraciones y esquema:** Flyway obligatorio (`src/main/resources/db/migration/`) con `spring.jpa.hibernate.ddl-auto: validate`.
- **Seguridad *stateless*:** Spring Security 6 con JWT (`USER`, `ADMIN`), aislamiento 1:1 en `credenciales_usuario` y bloqueo temporal tras **5 intentos fallidos**.
- **Multimedia desacoplada:** Generación de **URLs prefirmadas** (S3 / LocalStack en local) para que el cliente realice `PUT` directo sin pasar binarios por el servidor Spring Boot.
- **Pruebas:** JUnit 5 + **Testcontainers** (`postgis/postgis:16-3.4` y **LocalStack**) + **`MockMvc`** con `jwt()`.

---

## 2. Restricciones ("Qué NO hacer")
- **NO** usar **H2** para probar lógica espacial, migraciones Flyway de PostGIS o consultas `ST_DWithin` / *Bounding Box*.
- **NO** declarar `PostgisDialect` en `application.yml` ni en propiedades de Hibernate.
- **NO** invertir el orden a `Coordinate(lat, lon)`.
- **NO** usar `ddl-auto: update` ni `create-drop`; cualquier cambio de tabla va en una nueva migración Flyway (`V2__...sql`, etc.).
- **NO** exponer `password_hash`, `intentos_fallidos` ni entidades `credenciales_usuario` en respuestas JSON o DTOs.
- **NO** recibir archivos de imagen en `MultipartFile` dentro del servidor Spring Boot (usar siempre Presigned URLs).
- **NO** configurar despliegue en Google Cloud ni tocar infraestructura remota por ahora.

---

## 3. Criterios de Traspaso a Otros Grupos
- **Hacia Android:** Cuando se cree o modifique un endpoint, DTO, estructura de error, claim JWT o flujo de URL prefirmada, anotar el contrato exacto (ruta, método, payload y códigos HTTP) en [`docs/handover-antigravity.md`](../handover-antigravity.md).
- **Hacia QA / CI-CD:** Cuando se añada una migración o endpoint cubierto por `CP-01`–`CP-14`, indicar qué caso de prueba queda listo para validar con Testcontainers / `MockMvc`.
