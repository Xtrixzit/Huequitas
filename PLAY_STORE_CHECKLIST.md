# Checklist de Preparación para Google Play Store — Huequitas

**Application ID:** `com.aistudio.huequitas.kxmzpq`  
**Versión actual:** `versionCode = 1`, `versionName = "1.0"`  
**SDK Objetivo / Compilación:** `targetSdk = 36` (`compileSdk = 36`, `minSdk = 24`)

---

## 1. Pruebas y Verificaciones Ejecutadas en Código (Aprobadas)

| Verificación | Resultado | Detalle |
| --- | --- | --- |
| Compilación Gradle (`compile_applet`) | Aprobado | Build completo sin errores |
| Android Lint (`lint_applet`) | Aprobado | **0 errores** y **0 advertencias propias** de app (`DefaultLocale` y `RedundantLabel` corregidos) |
| Pruebas Unitarias y Robolectric (`./gradlew :app:testDebugUnitTest`) | Aprobado (9/9) | 8 pruebas Robolectric (políticas de manifiesto, `GeoUtils`, `FilterState`, `RecognizedPromoApps`, `DetectedPromoStore`, `AuthScreen`, `PromosRadarTab`, lanzamiento de `MainActivity`) + 1 prueba unitaria |
| Reglas de Seguridad Firestore (`node --test firestore.test.js`) | Aprobado (4/4) | Aislamiento por usuario, bloqueo sin sesión, validación de esquema/promos y favoritos privados |
| Manifiesto y Badging (`aapt2 dump badging`) | Aprobado | `launchable-activity: com.example.MainActivity`, `targetSdkVersion: 36`, `application-label: Huequitas` |
| Firma de APK (`apksigner verify`) | Aprobado | Firma v2 válida (el `.aab` de producción requiere Upload Keystore propio en Play Console) |

---

## 2. Cumplimiento de Políticas de Google Play Implementado en la App

1. **Target API Level:** Configurado en `targetSdk = 36` (Android 16), cumpliendo el requisito vigente de Google Play.
2. **Privacidad y Almacenamiento sin Permisos Amplios:** La selección de fotos de reseñas y huequitas usa `ActivityResultContracts.PickVisualMedia` (Android Photo Picker), sin solicitar `READ_EXTERNAL_STORAGE` ni `READ_MEDIA_IMAGES`.
3. **Ubicación con Privilegio Mínimo:** Solo declara `ACCESS_COARSE_LOCATION` y `ACCESS_FINE_LOCATION` en primer plano con solicitud en tiempo de ejecución; no solicita `ACCESS_BACKGROUND_LOCATION`.
4. **Visibilidad de Paquetes (`<queries>`):** Declaración explícita únicamente de las apps de mapas (`Google Maps`, `Waze`) y de las apps de delivery / cadenas de comida soportadas por el radar; sin `QUERY_ALL_PACKAGES`.
5. **Detector de Promociones (`NotificationListenerService`):** Protegido con `android.permission.BIND_NOTIFICATION_LISTENER_SERVICE`, activado manualmente por el usuario en Ajustes del sistema e incluye aviso explícito dentro de la pestaña **Promos** indicando que el procesamiento es **100 % local** y nunca se suben notificaciones a servidores externos.
6. **Eliminación de Cuenta y Datos dentro de la App:** Implementado botón **"Eliminar cuenta y datos"** con diálogo de confirmación en la pestaña **Guardadas / Perfil**, que borra la lista de favoritos en Firestore, limpia el historial local de promos (`DetectedPromoStore`) y elimina la cuenta de Firebase Auth.
7. **Reglas R8 / ProGuard (`app/proguard-rules.pro`):** Reglas agregadas para proteger los modelos de Firestore (`com.example.data.**`) y de detección de promos (`DetectedPromo`) en compilaciones `release` con minificación.
8. **Metadatos y Nombre de App:** `"Huequitas"` (9 caracteres, sin mayúsculas sostenidas, emojis ni reclamos promocionales).

---

## 3. Pendiente de Documentar y Configurar en Google Play Console (Antes de Publicar)

Estos pasos deben realizarse directamente en tu cuenta de **Google Play Console** y servidor web antes de enviar a producción:

1. **Política de Privacidad Pública (URL obligatoria):**
   - Publicar una URL HTTPS accesible sin login que explique el uso de:
     - Inicio de sesión con Google / Firebase Auth (nombre, correo, UID).
     - Ubicación aproximada/precisa para calcular cercanía a huequitas y centrar el mapa.
     - Fotos y reseñas cargadas voluntariamente por el usuario en Firestore.
     - Acceso opcional a notificaciones (`NotificationListenerService`) usado estrictamente en el dispositivo para detectar descuentos de delivery y cadenas.
     - Cómo solicitar la eliminación de cuenta y datos (enlace web de soporte + opción integrada en la app).

2. **Formulario de Seguridad de los Datos (Data Safety):**
   - Declarar recopilación de **Información personal** (nombre, correo, ID de usuario de Google Sign-In), **Ubicación** (para funcionalidad de la app) y **Fotos / Contenido generado por el usuario**.
   - Indicar que el usuario puede solicitar la eliminación de su cuenta y datos tanto desde la app como mediante el enlace web de eliminación.
   - Declarar cifrado en tránsito (HTTPS / Firebase TLS).

3. **Declaración de Permisos y Acceso en "Contenido de la App":**
   - **Acceso a notificaciones (`NotificationListenerService`):** En Play Console -> *Contenido de la app*, justificar que sirve para mostrar ofertas de delivery y tiendas dentro de la app sin recopilar ni transmitir notificaciones fuera del dispositivo, y subir un breve video demostrativo del flujo en la pestaña **Promos** si Google Play lo solicita.
   - **Acceso para Revisores (App Access):** Proveer instrucciones para probar la app con una cuenta de Google estándar de pruebas (ya que toda la experiencia principal requiere sesión con Google).
   - **Clasificación de contenido (IARC) y Público objetivo:** Completar cuestionario (contenido generado por usuarios / comida, recomendado 13+ o según normativa local).

4. **Firma de Producción y Generación del Android App Bundle (`.aab`):**
   - Configurar **Play App Signing** en Play Console y generar o usar tu Upload Keystore (`my-upload-key.jks`) con las variables de entorno `KEYSTORE_PATH`, `STORE_PASSWORD` y `KEY_PASSWORD`.
   - Agregar la huella **SHA-1 / SHA-256 de la clave de firma de Google Play** en la configuración de Firebase Console (para que Google Sign-In funcione en el APK/AAB distribuido por Play Store).
   - Compilar el paquete final con `./gradlew :app:bundleRelease` (archivo generado en `app/build/outputs/bundle/release/app-release.aab`).

5. **Materiales Gráficos y Ficha de la Tienda (Store Listing):**
   - **Ícono de alta resolución:** `512 × 512 px` PNG (32 bits).
   - **Gráfico de funciones (Feature Graphic):** `1024 × 500 px` PNG/JPEG.
   - **Capturas de pantalla:** Mínimo 2–8 capturas en teléfono (y recomendadas en tablet 7"/10") mostrando el Mapa interactivo, Cercanas, Radar de Promos, Reseña hacia Google Maps y Detalle con Waze/Maps.
   - **Descripciones:** Breve (máx. 80 caracteres) y completa (máx. 4000 caracteres), sin promesas exageradas ni marcas registradas sin contexto.

6. **Prueba Cerrada Obligatoria (si tu cuenta de Play Console es personal nueva):**
   - Completar una prueba cerrada con al menos **12 testers activos durante 14 días continuos** antes de solicitar acceso a Producción.
