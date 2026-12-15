package com.gasocuenca.app

import android.app.Application
import org.osmdroid.config.Configuration
import java.io.File

class GasoCuencaApp : Application() {

    override fun onCreate() {
        super.onCreate()
        configureOsmdroid()
    }

    private fun configureOsmdroid() {
        val osmdroidPrefs = getSharedPreferences("osmdroid_prefs", MODE_PRIVATE)
        val config = Configuration.getInstance()
        config.load(this, osmdroidPrefs)
        // User-Agent propio obligatorio por la política de tiles de OpenStreetMap
        config.userAgentValue = "gas-elrocho/${BuildConfig.VERSION_NAME} (Android; com.gasocuenca.app)"
        // Almacenamos la caché de tiles en cacheDir para no requerir permisos de almacenamiento
        val basePath = File(cacheDir, "osmdroid").apply { mkdirs() }
        val tileCache = File(basePath, "tiles").apply { mkdirs() }
        config.osmdroidBasePath = basePath
        config.osmdroidTileCache = tileCache
    }
}
