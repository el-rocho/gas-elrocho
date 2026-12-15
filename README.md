# GasoCuenca ⛽

Aplicación nativa Android en **Kotlin + Jetpack Compose (Material 3)** para consultar en tiempo real las gasolineras más baratas de **Cuenca y cualquier provincia de España**, sin servidores intermedios ni API Keys de pago.

## Funcionalidades principales

- **Selector de las 52 provincias españolas (MITECO) + API personalizable:** consulta directa al endpoint público del Ministerio (`FiltroProvincia/XX`, con Cuenca `16` por defecto) usando `OkHttp` + `Kotlinx Serialization` + Coroutines. Desde **Filtros y configuración → Provincia (España)** puedes buscar y elegir cualquiera de las 52 provincias (incluyendo Ceuta y Melilla), y en **Fuente de datos (API)** puedes configurar además una URL o cabecera HTTP personalizada.
- **Caché local inteligente por provincia (30 min):** guarda el JSON descargado en `cacheDir` aislado por provincia. Si es válido carga al instante desde disco; si falla la red, hace fallback a la última caché disponible. Incluye botón **"Actualizar ahora"** con *cooldown* de 2 minutos y fecha oficial exacta (`Fecha`) del JSON.
- **Limpieza y filtrado real:**
  - Conversión robusta de decimales españoles con coma (`"1,549"`, `"-2,137400"`) a `Double`.
  - Descarte automático de estaciones sin precio para el combustible elegido o con coordenadas inválidas.
  - Filtro de acceso (`Tipo Venta`): muestra por defecto solo estaciones públicas (`"P"`), con interruptor opcional para incluir estaciones restringidas (`"R"`) marcadas como **Solo socios / Cooperativa**.
- **Mapa interactivo OpenStreetMap (`osmdroid`):**
  - Sin Google Maps SDK ni API Keys, configurado con `User-Agent` propio y caché de tiles en `cacheDir`.
  - Centrado automático en la capital de la provincia elegida (por defecto **Cuenca capital, `40.0704, -2.1374`**).
  - GPS opcional con `LocationManager` nativo (sin dependencia de Google Play Services), **pulsación prolongada en el mapa** y botón flotante **Centrar radio en el centro del mapa** para fijar el radio de búsqueda exactamente donde necesites.
  - Radio configurable (`5 km`, `10 km` por defecto, `15 km`, `Toda la provincia`), marcadores coloreados por percentil de precio (verde / ámbar / rojo) con etiqueta de precio y barra resumen (mínimo, medio y máximo).
- **Combustibles y ficha de estación:**
  - Selector rápido: **Gasolina 95 E5**, **Gasolina 98 E5**, **Gasóleo A (Diésel)** y **Gasóleo Premium**.
  - Ficha en *Bottom Sheet* con todos los precios de la estación, horario destacando **24H**, favoritos persistidos en `DataStore` y botón **"Cómo llegar"** mediante `Intent` nativo (`geo:lat,lon?q=lat,lon(Rotulo)`).
- **Top 10 y Calculadora realista ("¿Me compensa ir?"):**
  - Ranking ordenable por precio o distancia, buscador por localidad/rótulo y filtro de favoritas.
  - Comparador de gasolinera cercana/favorita frente a una más barata con consumo (`L/100 km`), litros a repostar y modo **Ida y vuelta (×2)** o **Solo desvío / de paso (×1)** persistidos en `DataStore`.
  - Aplica un **factor corrector ×1,25** sobre la distancia Haversine en línea recta para aproximar los km reales por carretera, mostrando coste del trayecto, ahorro bruto y **ahorro neto final en euros** (verde si compensa, rojo si pierdes dinero).
- **Tema día / noche con selector rápido:** switch en la barra superior junto al botón de configuración (persistido en `DataStore`, siguiendo al sistema por defecto) y permisos mínimos (`INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_COARSE_LOCATION`, `ACCESS_FINE_LOCATION`).

---

## Stack técnico

- **Gradle Wrapper:** `8.9`
- **Android Gradle Plugin:** `8.7.3`
- **Kotlin:** `2.0.21` (con Compose Compiler Plugin integrado)
- **JDK:** `17`
- **SDK:** `minSdk = 26`, `targetSdk = 35`, `compileSdk = 35`
- **Compose BOM:** `2025.02.00` (Material 3)
- **Red / JSON:** `OkHttp 4.12.0` + `kotlinx-serialization-json 1.7.3`
- **Persistencia:** `DataStore Preferences 1.1.2`
- **Mapa:** `osmdroid-android 6.1.20`

---

## Cómo descargar o compilar el APK

### Opción 1: Descarga directa con Obtainium / GitHub Releases (recomendada)

1. Abre **Obtainium** en Android / GrapheneOS y añade la URL:
   `https://github.com/el-rocho/gas-elrocho`
2. O descarga directamente `GasoCuenca-v*.apk` desde la sección **Releases** del repositorio.
3. Para publicar una nueva versión automáticamente desde GitHub Actions, crea y sube un tag con prefijo `v` (por ejemplo `git tag v1.0.1 && git push origin v1.0.1`).

> **Nota sobre firma y actualizaciones en Obtainium:** el repositorio incluye un `app/debug.keystore` genérico fijo para que todas las compilaciones *debug* (en local o en GitHub Actions) compartan la misma firma y **Obtainium actualice encima sin conflictos**. Si más adelante quieres publicar con una firma privada (necesaria para distribución pública o Play Store), basta con añadir en **Settings → Secrets and variables → Actions** los secretos `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS` y `KEY_PASSWORD` y el workflow firmará automáticamente en modo `release`.

### Opción 2: Compilación automática en cada commit (GitHub Actions)

1. Abre el repositorio en GitHub: https://github.com/el-rocho/gas-elrocho
2. Ve a la pestaña **Actions** → **Build GasoCuenca APK** (`.github/workflows/build-apk.yml`).
3. Descarga el artefacto **`GasoCuenca-debug-apk`** y extrae `app-debug.apk`.

### Opción 2: Compilación local desde terminal

**Requisitos previos:** JDK 17 instalado y Android SDK (con Platform 35) configurado mediante `ANDROID_HOME` o `local.properties`.

- **Windows (PowerShell):**
  ```powershell
  .\gradlew.bat testDebugUnitTest assembleDebug
  ```
- **Linux / macOS:**
  ```bash
  chmod +x ./gradlew
  ./gradlew testDebugUnitTest assembleDebug
  ```

El APK generado se guardará en:
```text
app/build/outputs/apk/debug/app-debug.apk
```

### Opción 3: Android Studio

1. Abre la carpeta raíz del proyecto con **Android Studio** (Ladybug / Meerkat o superior).
2. Espera a que finalice **Gradle Sync**.
3. Pulsa **Build → Build Bundle(s) / APK(s) → Build APK(s)** o ejecuta directamente sobre un móvil conectado con depuración USB activada.
