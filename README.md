<div align="center">
  <img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher_round.png" alt="Logo de Huequitas" width="96" />
  <h1>Huequitas</h1>
  <p><strong>Aplicación Android urbana</strong> para descubrir, registrar y reseñar restaurantes escondidos (<strong>huecas</strong>), ver promos cercanas en tiempo real y detectar descuentos de apps de delivery y cadenas reconocidas.</p>
  <img src="app/src/main/res/drawable-nodpi/img_urban_hero.jpg" alt="Ilustración urbana principal de Huequitas" width="680" />
</div>

---

## Descargar e Instalar APK (Android)

Descarga el instalador listo para Android directamente desde este repositorio:

- **[Descargar Huequitas-v1.0.apk](releases/Huequitas-v1.0.apk?raw=true)** (`28 MB` · Android 7.0+ / SDK 24 – 36)
- SHA-256: [`releases/SHA256SUMS.txt`](releases/SHA256SUMS.txt)

### Cómo instalar en tu teléfono Android
1. Toca el enlace **Descargar Huequitas-v1.0.apk** desde tu dispositivo Android (o descárgalo en tu PC y pásalo al teléfono).
2. Abre el archivo `Huequitas-v1.0.apk` desde tu carpeta **Descargas** o notificaciones.
3. Si Android lo solicita, activa **"Permitir desde esta fuente"** / **Instalar aplicaciones desconocidas** para tu navegador o gestor de archivos.
4. Pulsa **Instalar** y luego **Abrir**.

> **Nota sobre Google Sign-In:** Inicia sesión con tu cuenta de Google al abrir la app. Los permisos de **Ubicación** y **Acceso a notificaciones** (para el Radar de Promos) son opcionales y se configuran cuando los necesites.

---

## Identidad visual dentro de la app

| Ícono e identidad | Portada nocturna | Exploración y estados |
| :---: | :---: | :---: |
| <img src="app/src/main/res/drawable-nodpi/img_huequitas_icon.jpg" alt="Emblema Huequitas" width="180" /> | <img src="app/src/main/res/drawable-nodpi/img_urban_hero.jpg" alt="Arte urbano de Huequitas" width="260" /> | <img src="app/src/main/res/drawable-nodpi/img_empty_huecas.jpg" alt="Ilustración de huecas y mapa" width="260" /> |

---

## Funciones principales

- **Mapa interactivo y Cercanas:** Encuentra huecas escondidas ordenadas por distancia con filtros por tipo de cocina, rango de precio (`$` / `$$` / `$$$`), calificación mínima, horario 24h y promociones activas.
- **Un toque para llegar:** Abre la ruta directa en **Google Maps**, **Mapas** o **Waze**.
- **Fotos y reseñas hacia Google:** Registra nuevos rincones con fotos del selector de Android y comparte tus reseñas hacia Google Maps.
- **Radar de Promos:** Detecta localmente alertas de combos y descuentos en apps de delivery (Rappi, Uber Eats, PedidosYa, DiDi Food, etc.) y cadenas reconocidas, además de avisarte de combos en huecas cercanas.
- **Guardadas y control de cuenta:** Lista de favoritos sincronizada y opción integrada para eliminar tu cuenta y datos.

---

## Actualizaciones automáticas desde Git / GitHub

Cada `git push` a `main`/`master` o tag `v*` ejecuta [`.github/workflows/build-apk.yml`](.github/workflows/build-apk.yml), que:
1. Compila automáticamente el nuevo `.apk` con `GITHUB_REPO`, `GIT_COMMIT_SHA` y `versionCode` incrementado.
2. Publica el `.apk` en **GitHub Releases (`latest`)** y actualiza `version.json` y `releases/Huequitas-v1.0.apk`.
3. Cuando los usuarios abren Huequitas, la app consulta `version.json` y GitHub Releases: envía una notificación de Android y muestra una pantalla obligatoria que exige instalar la actualización antes de continuar.

## Compilar desde el código fuente

```bash
# Ejecutar pruebas unitarias y Robolectric
./gradlew :app:testDebugUnitTest

# Generar APK instalable
./gradlew :app:assembleDebug
```
