# Reglas de Rol — Android Offline-First (SkateCO / SCO)

**Ámbito:** `Aplicacion/`  
**Fuentes de verdad:** [`docs/handover-antigravity.md`](../handover-antigravity.md) y [`docs/Analisis_Funcional_SCO.md`](../Analisis_Funcional_SCO.md)

---

## 1. Reglas Técnicas Obligatorias
- **Arquitectura:** Kotlin, Jetpack Compose, **Clean Architecture + MVVM + UDF** (*Unidirectional Data Flow* con `StateFlow`) e inyección de dependencias con **Hilt**.
- **Persistencia local (Room SSOT):**
  - Room es la *Single Source of Truth* (SSOT).
  - Estados de sincronización obligatorios: `PENDIENTE_SYNC`, `SINCRONIZANDO`, `SINCRONIZADO`, `ERROR_SYNC`.
  - Generación de **UUID en el cliente** al crear un *spot* offline.
  - Al refrescar datos desde la API remota, **no sobrescribir** registros locales que estén en `PENDIENTE_SYNC` o `SINCRONIZANDO`.
- **Sincronización diferida (`WorkManager`):**
  - Usar `@HiltWorker` con `AssistedInject`.
  - **Desactivar `androidx.work.WorkManagerInitializer`** en `AndroidManifest.xml` para que Hilt inicialice el `WorkerFactory` personalizado.
- **Cartografía (`MapLibre Native`):**
  - Usar `org.maplibre.gl:android-sdk` dentro de `AndroidView` gestionado con `LifecycleEventObserver`.
  - Estilo **`Dark` de OpenFreeMap**.
  - Flujo de cámara con **`debounce(300)` + `distinctUntilChanged` + `flatMapLatest`** y **clustering nativo**.
- **Multimedia y Edge AI:**
  - Submuestreo (`inSampleSize`), compresión **WebP** y limpieza de metadatos EXIF con `androidx.exifinterface:exifinterface` **1.4.2+** en `Dispatchers.Default`.
  - Inferencia local con **LiteRT** usando delegado **`XNNPACK` o `GPU`**.

---

## 2. Restricciones ("Qué NO hacer")
- **NO** usar **NNAPI** en LiteRT; usar únicamente `XNNPACK` o `GPU`.
- **NO** sobrescribir en Room registros locales en estado `PENDIENTE_SYNC` o `SINCRONIZANDO` al sincronizar desde servidor.
- **NO** dejar activo `androidx.work.WorkManagerInitializer` cuando se use `@HiltWorker`.
- **NO** subir imágenes sin comprimir a WebP ni sin eliminar etiquetas EXIF de privacidad (`TAG_GPS_*`, `TAG_MAKE`, `TAG_MODEL`).
- **NO** lanzar peticiones de *Bounding Box* en cada evento de cámara sin `debounce(300)` + `distinctUntilChanged` + `flatMapLatest`, ni omitir el `LifecycleEventObserver` en `MapView`.
- **NO** capturar `CancellationException` en bloques `catch` genéricos de corrutinas.

---

## 3. Criterios de Traspaso a Otros Grupos
- **Hacia Backend:** Si un DTO remoto no coincide con el modelo esperado, falla la subida `PUT` a la URL prefirmada o falta un filtro/campo en la API, registrar el error HTTP, payload y comportamiento esperado en [`docs/handover-antigravity.md`](../handover-antigravity.md).
- **Hacia QA / CI-CD:** Al implementar un flujo de `ViewModel`, `Room` o `@HiltWorker`, indicar qué casos de `CP-03`, `CP-05`–`CP-10`, `CP-12` o `CP-13` requieren verificación en `TestListenableWorkerBuilder`, Turbine o `BundledSQLiteDriver`.
