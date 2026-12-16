<p align="center">
  <img src="assets/icon.png" alt="Icono de gas-elrocho" width="112" height="112" />
</p>

<h1 align="center">gas-elrocho</h1>

<p align="center">
  <strong>Encuentra la gasolinera más barata en cualquier provincia de España.</strong><br />
  Precios oficiales en tiempo real, mapa interactivo y calculadora de ahorro.<br />
  Gratis, sin anuncios, sin registros y respetuosa con tu privacidad.
</p>

<p align="center">
  <a href="https://github.com/el-rocho/gas-elrocho/releases/latest">
    <strong>Descargar última versión (APK para Android)</strong>
  </a>
</p>

---

## ¿Qué puedes hacer con gas-elrocho?

**gas-elrocho** te permite consultar gasolineras en **las 52 provincias de España** (incluidas Ceuta y Melilla). Por defecto arranca en Cuenca, y puedes cambiar de provincia en un segundo desde los ajustes.

### 🗺️ Mapa interactivo y búsqueda donde tú quieras
- **Colores de un vistazo:** las gasolineras aparecen en el mapa con su precio y color según sean más baratas (verde), precio medio (ámbar) o más caras (rojo).
- **Centra el área donde necesites:** usa tu ubicación GPS, **mantén pulsado cualquier punto del mapa** o pulsa el botón de diana para mover el área de búsqueda a la zona que estés viendo.
- **Elige el radio:** filtra a **5 km**, **10 km**, **15 km** o toda la **Provincia**.

### ⛽ Precios oficiales, combustibles y descuentos
- Consulta en tiempo real los precios oficiales publicados por el Ministerio (MITECO) para **Gasolina 95 E5**, **Gasolina 98 E5**, **Gasóleo A (Diésel)** y **Gasóleo Premium**.
- **Descuentos por marca y descuento general:** configura en ajustes (o desde la ficha de cualquier estación) tus descuentos en **cént./L** o **%** (Repsol/Waylet, Moeve/Cepsa, BP, Shell/DISA, Galp, Carrefour, cooperativas locales…), diferenciando **Descuento directo** frente a **Saldo fidelización**, importes específicos en Premium y un **descuento general** acumulable o no para tarjetas bancarias.
- Toca cualquier gasolinera para ver todos sus combustibles (precio final y precio oficial del tótem), dirección, horario (destacando las abiertas **24H**), guardarla como favorita o abrir la ruta en tu app de navegación con **Cómo llegar**.
- Por defecto muestra solo gasolineras abiertas al público, con opción en ajustes de incluir también estaciones restringidas (**Solo socios / Cooperativa**).

### ⚡ Electrolineras (NAP DGT + complemento Mapa REVE)
- Alterna en un toque desde el icono superior entre **gasolineras** y **electrolineras** manteniendo tu provincia, radio y punto de referencia.
- Consulta puntos de recarga oficiales del **NAP DGT / MITERD** (actualizados diariamente y cacheados por provincia durante 24 horas) con filtros por potencia (**Todas**, **Rápida ≥50 kW**, **Ultra ≥150 kW**, **AC ≤22 kW**), tipo de conector (**CCS2**, **Tipo 2**, **CHAdeMO**) y **solo pago con tarjeta**.
- Accede a la ficha completa de conectores, potencias, horarios, favoritos y navegación, con enlace directo a **Mapa REVE** y consulta opcional en vivo de disponibilidad si configuras tu `x-api-key` en ajustes.

### 🏆 Top 10 y Favoritas
- Consulta al instante el ranking de gasolineras de tu zona ordenadas por **Baratas**, **Cercanas** o **Favoritas**.
- Busca rápidamente por localidad, municipio o marca (por ejemplo, *Repsol*, *Plenoil*, *Ballenoil*…).

### 🧮 Calculadora de ahorro ("¿Me compensa ir?")
- Compara tu gasolinera habitual o más cercana frente a otra más barata y comprueba el **ahorro neto real en euros**, descontando el combustible que gastas en desplazarte.
- Adapta el cálculo a tu coche indicando tu consumo (**L/100 km**), los litros que vas a repostar y si vas de **Ida y vuelta** o **Desvío / de paso**. Tus datos se guardan automáticamente.

### 🌙 Cómoda, rápida y privada
- **Modo día / noche** con un botón directo en la barra superior.
- **Sin anuncios, sin cuentas y sin rastreo:** funciona incluso en móviles sin Servicios de Google (como **GrapheneOS**).
- Guarda los datos consultados durante 30 minutos para abrir al instante y funcionar incluso si te quedas sin cobertura, con botón **Actualizar** cuando quieras refrescar precios.

---

## Cómo instalarla en tu móvil Android

> **Requisitos:** Android 8.0 o superior.

### Opción 1: Descarga directa (la más sencilla)

1. Entra en la página de **[Última versión (Releases)](https://github.com/el-rocho/gas-elrocho/releases/latest)**.
2. Descarga el archivo **`gas-elrocho-v*.apk`**.
3. Abre el archivo descargado en tu móvil y pulsa **Instalar** (si Android te pide permiso para instalar aplicaciones desde el navegador, acéptalo).

### Opción 2: Con Obtainium (recomendada para actualizaciones automáticas)

Si usas **[Obtainium](https://obtainium.imranr.dev/)** en Android o GrapheneOS, podrás recibir nuevas versiones automáticamente sin tener que descargarlas a mano:

1. Abre **Obtainium** y pulsa **Añadir app**.
2. Pega esta dirección:
   ```text
   https://github.com/el-rocho/gas-elrocho
   ```
3. Pulsa **Añadir** e **Instalar**.

---

## Consejos rápidos de uso

- **Cambiar de provincia:** pulsa el icono de ajustes (arriba a la derecha) → **Provincia (España)** → busca tu provincia o capital.
- **Buscar en otra zona del mapa:** muévete por el mapa y mantén pulsado en el punto que quieras (o pulsa el botón de diana) para centrar allí el radio de búsqueda.
- **Fuente de datos personalizada (avanzado):** en ajustes → **Fuente de datos (API)** puedes configurar otra URL JSON compatible si alguna vez lo necesitas.

---

<details>
<summary><strong>Información técnica y compilación para desarrolladores</strong></summary>

### Stack técnico

- **Lenguaje y UI:** Kotlin `2.0.21` + Jetpack Compose (Material 3, BOM `2025.02.00`)
- **Gradle / AGP:** Gradle Wrapper `8.9`, Android Gradle Plugin `8.7.3`, JDK `17`
- **SDK:** `minSdk = 26`, `targetSdk = 35`, `compileSdk = 35`
- **Red y datos:** `OkHttp 4.12.0`, `kotlinx-serialization-json 1.7.3`, `DataStore Preferences 1.1.2`
- **Mapa:** OpenStreetMap mediante `osmdroid-android 6.1.20` (sin Google Maps SDK ni API Keys)
- **Ubicación:** `LocationManager` nativo de Android (sin Google Play Services)

### Compilación local desde terminal

**Requisitos previos:** JDK 17 y Android SDK (Platform 35) configurados en `ANDROID_HOME` o `local.properties`.

- **Windows (PowerShell):**
  ```powershell
  .\gradlew.bat testDebugUnitTest assembleDebug
  ```
- **Linux / macOS:**
  ```bash
  chmod +x ./gradlew
  ./gradlew testDebugUnitTest assembleDebug
  ```

El APK generado queda en `app/build/outputs/apk/debug/app-debug.apk`.

### Compilación en Android Studio

1. Abre la carpeta raíz del proyecto con **Android Studio** (Ladybug / Meerkat o superior).
2. Espera a que finalice **Gradle Sync**.
3. Ejecuta **Build → Build Bundle(s) / APK(s) → Build APK(s)** o lanza la app directamente en un dispositivo con depuración USB.

### Publicación automática y firma de APK

- Cada `push` a `main` ejecuta tests y compila el APK en `.github/workflows/build-apk.yml`.
- Cada tag con prefijo `v` (por ejemplo `git tag v1.1.3 && git push origin v1.1.3`) publica automáticamente una GitHub Release con el APK y `SHA256SUMS.txt` mediante `.github/workflows/release-apk.yml`.
- El repositorio incluye un `app/debug.keystore` fijo para que las actualizaciones *debug* en Obtainium compartan siempre la misma firma. Si añades los secretos `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS` y `KEY_PASSWORD` en **Settings → Secrets and variables → Actions**, las releases se firmarán automáticamente en modo `release`.

</details>
