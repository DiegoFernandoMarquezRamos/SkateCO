# Contratos API REST — SkateCO (SCO)

**Módulo:** `Backend/` (Spring Boot 3, Java 21, PostGIS)  
**Consumidor principal:** `Aplicacion/` (Android — Retrofit / OkHttp / Kotlinx Serialization)  
**Fuentes de verdad:** Código fuente en `Backend/src/main/java/com/ud4/skateco/` (`controller/`, `dto/`, `config/SecurityConfig.java`, `exception/ApiExceptionHandler.java`) y [`docs/Analisis_Funcional_SCO.md`](Analisis_Funcional_SCO.md).

---

## 1. Convenciones Generales

| Parámetro | Valor |
| :--- | :--- |
| **Base URL (local)** | `http://localhost:8080` (configurable vía `PORT`) |
| **Base URL (emulador Android)** | `http://10.0.2.2:8080` |
| **Formato** | `application/json; charset=UTF-8` |
| **Política de sesión** | `STATELESS` (CSRF deshabilitado) |
| **Documentación OpenAPI** | `GET /swagger-ui.html`, `GET /v3/api-docs/**` (públicos) |
| **Sistema de coordenadas** | WGS 84 (`SRID 4326`), orden `(longitud, latitud)` |

### 1.1. Autenticación JWT (`Bearer`)
- Cabecera en endpoints protegidos: `Authorization: Bearer <token>`
- Algoritmo de firma: `HS256` (`HmacSHA256`), emisor `skateco-backend`.
- Expiración por defecto: `86400000` ms (24 horas).
- **Claims incluidos en el token (`JwtTokenService`):**
  - `iss`: `"skateco-backend"`
  - `sub`: UUID del usuario (`String`)
  - `iat` / `exp`: marcas temporales UNIX
  - `username`: nombre público del usuario
  - `email`: correo electrónico normalizado en minúsculas
  - `role`: `"USER"` o `"ADMIN"` (mapeado internamente a `ROLE_USER` / `ROLE_ADMIN`)

> **Privacidad de credenciales:** Los campos sensibles de `credenciales_usuario` (`password_hash`, `intentos_fallidos`, `bloqueado_hasta`) **nunca** se serializan ni exponen en ningún DTO de respuesta.

### 1.2. Formato Estándar de Errores (`ApiExceptionHandler`)
Todas las excepciones de dominio y validación devuelven:

```json
{
  "error": "ERROR_CODE",
  "message": "Descripción legible del error",
  "timestamp": "2026-12-14T10:00:00Z"
}
```

| Código HTTP | `error` | Cuándo ocurre |
| :--- | :--- | :--- |
| `400 Bad Request` | `VALIDATION_ERROR` | Error de Bean Validation (`@Valid`) en el body; `message` tiene formato `"<campo>: <motivo>"`. |
| `400 Bad Request` | `BAD_REQUEST` | Error de dominio (`DomainValidationException`): *Bounding Box* invertido (`min > max`), código de obstáculo desconocido o validación GPS a >= 100 m del spot. |
| `401 Unauthorized` | `UNAUTHORIZED` | Credenciales inválidas en `/api/auth/login`. En endpoints protegidos, Spring Security también devuelve `401` (sin cuerpo JSON de `ApiExceptionHandler`) si falta el token `Bearer` o es inválido/caducado. |
| `403 Forbidden` | *(Spring Security)* | Token JWT válido pero sin el rol requerido (ej. rol `USER` sobre `/api/admin/**`). |
| `404 Not Found` | `NOT_FOUND` | Recurso inexistente (`Spot` o `Usuario` no encontrado). |
| `409 Conflict` | `CONFLICT` | Violación de unicidad: email o username duplicado en registro, doble voto del mismo usuario sobre un spot o código de tipo de obstáculo ya existente. |
| `423 Locked` | `ACCOUNT_LOCKED` | Cuenta bloqueada temporalmente (**15 minutos**) tras **5 intentos fallidos** consecutivos de login. Se devuelve incluso si el 6.º intento usa la contraseña correcta. |

### 1.3. Enumeraciones y Catálogo Semilla
- **`RolUsuario`:** `USER`, `ADMIN` *(el rol `GUEST` es exclusivamente local en Android)*.
- **`EstadoSuelo`:** `LISO`, `RUGOSO`, `AGRIETADO`.
- **`EstadoSpot`:** `PENDIENTE`, `PUBLICADO`, `ARCHIVADO`.
- **Catálogo semilla `tipos_obstaculo` (`V1__init_schema.sql`):**
  `STAIRS` (*Escaleras*), `HANDRAIL` (*Barandilla*), `LEDGE` (*Bordillo / Cajón*), `MANUAL_PAD` (*Manual Pad*), `BANK` (*Plano Inclinado*), `GAP` (*Gap / Salto*), `BOWL` (*Bowl / Transición*).

---

## 2. Resumen de Endpoints Implementados

| Método | Ruta | Autenticación / Rol | Descripción | Códigos HTTP |
| :--- | :--- | :--- | :--- | :--- |
| `GET` | `/api/health` | Público | Comprobación de estado del servicio | `200` |
| `POST` | `/api/auth/register` | Público | Registro de nuevo skater (`USER`) | `201`, `400`, `409` |
| `POST` | `/api/auth/login` | Público | Inicio de sesión con bloqueo por 5 fallos | `200`, `400`, `401`, `423` |
| `GET` | `/api/obstaculos` | Público | Listado del catálogo de tipos de obstáculo | `200` |
| `GET` | `/api/spots` | Público | Listado de spots `PUBLICADO` (BBox + filtro obstáculos) | `200`, `400` |
| `GET` | `/api/spots/{id}` | Público | Ficha detallada de un spot por UUID | `200`, `404` |
| `POST` | `/api/spots` | `USER` / `ADMIN` | Alta de un nuevo spot | `201`, `400`, `401`, `404` |
| `POST` | `/api/spots/{id}/validaciones` | `USER` / `ADMIN` | Validación comunitaria GPS (`ST_DWithin` < 100 m) | `201`, `400`, `401`, `404`, `409` |
| `POST` | `/api/spots/{spotId}/photos/presign` | `USER` / `ADMIN` | Genera URL prefirmada S3 para subida directa WebP | `200`, `400`, `401`, `404` |
| `POST` | `/api/spots/{spotId}/photos/confirm` | `USER` / `ADMIN` | Confirma y persiste metadatos de foto en `fotos_spot` | `201`, `400`, `401`, `404`, `409` |
| `PATCH` | `/api/admin/spots/{id}/estado` | `ADMIN` | Moderación de estado (`PENDIENTE`/`PUBLICADO`/`ARCHIVADO`) | `200`, `400`, `401`, `403`, `404` |
| `POST` | `/api/admin/obstaculos` | `ADMIN` | Alta de nuevo tipo en `tipos_obstaculo` | `201`, `400`, `401`, `403`, `409` |

---

## 3. Especificación Detallada por Módulo

### 3.1. Salud del Servicio (`HealthController`)

#### `GET /api/health`
- **Acceso:** Público (`permitAll`).
- **Respuesta `200 OK`:**
```json
{
  "status": "UP",
  "service": "skateco-backend",
  "timestamp": "2026-12-14T10:00:00Z"
}
```

---

### 3.2. Autenticación (`AuthController` — `RF-01`, `RF-02`, `VISTA-01`)

#### `POST /api/auth/register`
- **Acceso:** Público (`permitAll`).
- **Request (`RegisterRequest`):**
```json
{
  "username": "skater_madrid",
  "email": "skater@skateco.es",
  "password": "Password123!"
}
```
  - Validaciones: `username` (`@NotBlank`, 3..30 caracteres), `email` (`@NotBlank`, `@Email`, max 100, se normaliza a minúsculas), `password` (`@NotBlank`, 8..100 caracteres).
  - Rol asignado siempre: `USER`.
- **Respuesta `201 Created` (`AuthResponse`):**
```json
{
  "token": "eyJhbGciOiJIUzI1NiJ9...",
  "tokenType": "Bearer",
  "expiresInMs": 86400000,
  "user": {
    "id": "550e8400-e29b-41d4-a716-446655440000",
    "username": "skater_madrid",
    "email": "skater@skateco.es",
    "rol": "USER"
  }
}
```
- **Errores:**
  - `400 Bad Request` (`VALIDATION_ERROR`): campos inválidos o faltantes.
  - `409 Conflict` (`CONFLICT`): `"El email ya está registrado"` o `"El nombre de usuario ya está en uso"`.

#### `POST /api/auth/login`
- **Acceso:** Público (`permitAll`).
- **Request (`LoginRequest`):**
```json
{
  "email": "skater@skateco.es",
  "password": "Password123!"
}
```
  - Validaciones: `email` (`@NotBlank`, `@Email`), `password` (`@NotBlank`).
- **Reglas de bloqueo (`AuthService`):**
  - Cada contraseña incorrecta incrementa `intentos_fallidos` en `credenciales_usuario`.
  - Al alcanzar `5` intentos fallidos, se establece `bloqueado_hasta = now + 15 minutos`.
  - Mientras `bloqueado_hasta` esté en el futuro, cualquier intento devuelve `423 Locked` aunque la contraseña sea correcta.
  - Un login exitoso reinicia `intentos_fallidos = 0` y `bloqueado_hasta = null`.
- **Respuesta `200 OK` (`AuthResponse`):** misma estructura que `/api/auth/register`.
- **Errores:**
  - `400 Bad Request` (`VALIDATION_ERROR`): email/password vacíos o mal formados.
  - `401 Unauthorized` (`UNAUTHORIZED`): `"Credenciales inválidas"`.
  - `423 Locked` (`ACCOUNT_LOCKED`): `"Cuenta bloqueada temporalmente por demasiados intentos fallidos"`.

---

### 3.3. Catálogo de Obstáculos (`ObstaculoController` — `RF-05`)

#### `GET /api/obstaculos`
- **Acceso:** Público (`permitAll`).
- **Respuesta `200 OK` (`List<TipoObstaculoResponse>` ordenados por `id ASC`):**
```json
[
  {
    "id": 1,
    "codigo": "STAIRS",
    "nombreEs": "Escaleras"
  },
  {
    "id": 3,
    "codigo": "LEDGE",
    "nombreEs": "Bordillo / Cajón"
  }
]
```

---

### 3.4. Spots y Validación Comunitaria (`SpotController` — `RF-03`, `RF-05`, `RF-06`, `RF-07`, `RF-11`)

#### `GET /api/spots`
- **Acceso:** Público (`permitAll`).
- **Query Params (todos opcionales):**
  - `minLon`, `minLat`, `maxLon`, `maxLat` (`Double`): si los 4 están presentes, filtra en PostGIS por *Bounding Box* (`ST_MakeEnvelope` con SRID 4326 e índice GiST `idx_spots_geometria`). Si falta alguno, lista todos los spots `PUBLICADO`.
  - `obstaculos` (`List<String>`): uno o varios códigos de obstáculo (case-insensitive, ej. `?obstaculos=LEDGE&obstaculos=STAIRS`).
- **Respuesta `200 OK` (`List<SpotResponse>` — solo spots con `estado = "PUBLICADO"`):**
```json
[
  {
    "id": "b2f1c9a0-3c4e-4d5a-8e1f-1234567890ab",
    "nombre": "Plaza de Colón",
    "descripcion": "Mítico spot de street en el centro de Madrid con bordillos de granito y suelo pulido.",
    "estadoSuelo": "LISO",
    "estado": "PUBLICADO",
    "longitud": -3.69,
    "latitud": 40.425,
    "fechaCreacion": "2026-12-14T09:00:00Z",
    "obstaculos": [
      {
        "id": "a1b2c3d4-1111-2222-3333-444455556666",
        "codigo": "LEDGE",
        "nombreEs": "Bordillo / Cajón",
        "detalles": "Bordillos de granito encerados y manual pad"
      }
    ],
    "fotos": [
      {
        "id": "f1e2d3c4-1111-2222-3333-444455556666",
        "objectKey": "spots/b2f1c9a0/photo1.webp",
        "formato": "image/webp",
        "pesoBytes": 145230
      }
    ],
    "votosPositivos": 12
  }
]
```
- **Errores:**
  - `400 Bad Request` (`BAD_REQUEST`): `"Bounding box inválido: min debe ser menor o igual que max"`.

#### `GET /api/spots/{id}`
- **Acceso:** Público (`permitAll`).
- **Path Param:** `id` (`UUID`).
- **Respuesta `200 OK` (`SpotResponse`):** objeto individual con la misma forma que los elementos de `GET /api/spots`.
- **Errores:**
  - `404 Not Found` (`NOT_FOUND`): `"Spot no encontrado"`.

#### `POST /api/spots`
- **Acceso:** Autenticado (`USER` o `ADMIN`). El creador se extrae del claim `sub` del JWT.
- **Request (`CreateSpotRequest`):**
```json
{
  "nombre": "Spot Retiro",
  "descripcion": "Bordillos de granito en el parque",
  "estadoSuelo": "LISO",
  "longitud": -3.6844,
  "latitud": 40.4153,
  "obstaculos": [
    {
      "tipoCodigo": "LEDGE",
      "detalles": "Bordillo bajo"
    }
  ]
}
```
  - Validaciones:
    - `nombre`: `@NotBlank`, max 100.
    - `descripcion`: opcional, max 2000.
    - `estadoSuelo`: `@NotNull` (`LISO` | `RUGOSO` | `AGRIETADO`).
    - `longitud`: `-180.0` .. `180.0`.
    - `latitud`: `-90.0` .. `90.0`.
    - `obstaculos`: opcional; cada elemento requiere `tipoCodigo` (`@NotBlank`, max 30, debe existir en `tipos_obstaculo`) y `detalles` opcional (max 100).
- **Respuesta `201 Created` (`SpotResponse`):** spot creado con `estado: "PUBLICADO"`.
- **Errores:**
  - `400 Bad Request` (`VALIDATION_ERROR` o `BAD_REQUEST` si `tipoCodigo` es desconocido).
  - `401 Unauthorized`: sin JWT válido.
  - `404 Not Found` (`NOT_FOUND`): usuario autenticado no existe en BD.

#### `POST /api/spots/{id}/validaciones`
- **Acceso:** Autenticado (`USER` o `ADMIN`). El votante se extrae de `jwt.sub`.
- **Path Param:** `id` (`UUID` del spot).
- **Request (`ValidateSpotRequest`):**
```json
{
  "longitud": -3.6848,
  "latitud": 40.4153,
  "votoPositivo": true
}
```
  - Validaciones: `longitud` (`-180.0`..`180.0`), `latitud` (`-90.0`..`90.0`), `votoPositivo` (`boolean`).
  - Reglas de negocio: unicidad por `(spot_id, usuario_id)` y proximidad PostGIS `ST_DWithin` menor a **100 metros**.
- **Respuesta `201 Created` (`ValidacionResponse`):**
```json
{
  "id": "9f8e7d6c-1111-2222-3333-444455556666",
  "spotId": "b2f1c9a0-3c4e-4d5a-8e1f-1234567890ab",
  "usuarioId": "550e8400-e29b-41d4-a716-446655440000",
  "votoPositivo": true,
  "fechaVoto": "2026-12-14T10:15:00Z"
}
```
- **Errores:**
  - `400 Bad Request` (`VALIDATION_ERROR` o `BAD_REQUEST`: `"Debes estar a menos de 100 metros del spot para validarlo"`).
  - `401 Unauthorized`: sin JWT válido.
  - `404 Not Found` (`NOT_FOUND`): spot o usuario no encontrado.
  - `409 Conflict` (`CONFLICT`): `"El usuario ya ha validado este spot"`.

---

### 3.5. Subida Desacoplada de Fotografías S3 (`SpotController` — `RF-09`, `VISTA-04`, `CP-11`)

La subida de imágenes **nunca** utiliza `MultipartFile` contra Spring Boot. El cliente sigue un flujo en 3 pasos: (1) solicitar URL prefirmada, (2) ejecutar `PUT` binario directo contra S3 / LocalStack, y (3) confirmar los metadatos en PostgreSQL (`fotos_spot`).

#### `POST /api/spots/{spotId}/photos/presign`
- **Acceso:** Autenticado (`USER` o `ADMIN`).
- **Path Param:** `spotId` (`UUID` del spot).
- **Request (`PhotoPresignRequest`):**
```json
{
  "formato": "image/webp",
  "pesoBytes": 12345
}
```
  - Validaciones: `formato` debe ser `"image/webp"` y `pesoBytes > 0`.
- **Respuesta `200 OK` (`PhotoPresignResponse`):**
```json
{
  "uploadUrl": "http://localhost:4566/skateco-spots/spots/<spotId>/<uuid>.webp?X-Amz-Algorithm=...",
  "objectKey": "spots/<spotId>/<uuid>.webp",
  "expiresInSeconds": 300
}
```
- **Errores:**
  - `400 Bad Request` (`VALIDATION_ERROR` o `BAD_REQUEST`): formato distinto de `image/webp` o `pesoBytes <= 0`.
  - `401 Unauthorized`: sin JWT válido.
  - `404 Not Found` (`NOT_FOUND`): spot no encontrado.

#### Paso intermedio — `PUT <uploadUrl>` (Directo a S3 / LocalStack)
- El cliente Android realiza un `PUT` HTTP directo a `uploadUrl` con cabecera `Content-Type: image/webp` y el binario WebP sin metadatos EXIF en el cuerpo.

#### `POST /api/spots/{spotId}/photos/confirm`
- **Acceso:** Autenticado (`USER` o `ADMIN`).
- **Path Param:** `spotId` (`UUID` del spot).
- **Request (`PhotoConfirmRequest`):**
```json
{
  "objectKey": "spots/<spotId>/<uuid>.webp",
  "formato": "image/webp",
  "pesoBytes": 12345
}
```
  - Validaciones: `objectKey` debe corresponder al prefijo `spots/<spotId>/`, `formato` igual a `"image/webp"` y `pesoBytes > 0`.
- **Respuesta `201 Created` (`SpotResponse.FotoResponse`):**
```json
{
  "id": "f1e2d3c4-1111-2222-3333-444455556666",
  "objectKey": "spots/<spotId>/<uuid>.webp",
  "formato": "image/webp",
  "pesoBytes": 12345
}
```
- **Errores:**
  - `400 Bad Request` (`VALIDATION_ERROR` o `BAD_REQUEST`): prefijo de `objectKey`, formato o tamaño inválido.
  - `401 Unauthorized`: sin JWT válido.
  - `404 Not Found` (`NOT_FOUND`): spot no encontrado.
  - `409 Conflict` (`CONFLICT`): `objectKey` ya registrado en `fotos_spot`.

---

### 3.6. Administración y Moderación (`AdminController` — `RF-12`, `VISTA-05`)

Todos los endpoints bajo `/api/admin/**` exigen `ROLE_ADMIN` tanto en `SecurityConfig` como en `@PreAuthorize("hasRole('ADMIN')")`.

#### `PATCH /api/admin/spots/{id}/estado`
- **Acceso:** Solo `ADMIN`.
- **Path Param:** `id` (`UUID` del spot).
- **Request (`UpdateSpotEstadoRequest`):**
```json
{
  "estado": "ARCHIVADO"
}
```
  - Validaciones: `estado` (`@NotNull`: `PENDIENTE` | `PUBLICADO` | `ARCHIVADO`).
- **Respuesta `200 OK` (`SpotResponse`):** spot actualizado con el nuevo estado. Si pasa a `ARCHIVADO` o `PENDIENTE`, deja de aparecer en `GET /api/spots`.
- **Errores:**
  - `400 Bad Request` (`VALIDATION_ERROR`).
  - `401 Unauthorized`: sin token JWT.
  - `403 Forbidden`: token válido con rol `USER`.
  - `404 Not Found` (`NOT_FOUND`): `"Spot no encontrado"`.

#### `POST /api/admin/obstaculos`
- **Acceso:** Solo `ADMIN`.
- **Request (`CreateTipoObstaculoRequest`):**
```json
{
  "codigo": "POLE_JAM",
  "nombreEs": "Pole Jam"
}
```
  - Validaciones: `codigo` (`@NotBlank`, max 30, se normaliza a MAYÚSCULAS), `nombreEs` (`@NotBlank`, max 50).
- **Respuesta `201 Created` (`TipoObstaculoResponse`):**
```json
{
  "id": 8,
  "codigo": "POLE_JAM",
  "nombreEs": "Pole Jam"
}
```
- **Errores:**
  - `400 Bad Request` (`VALIDATION_ERROR`).
  - `401 Unauthorized`: sin token JWT.
  - `403 Forbidden`: token válido con rol `USER`.
  - `409 Conflict` (`CONFLICT`): `"Ya existe un tipo de obstáculo con el código <CODIGO>"`.
