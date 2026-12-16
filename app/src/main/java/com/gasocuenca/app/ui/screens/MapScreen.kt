package com.gasocuenca.app.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.util.LruCache
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.gasocuenca.app.domain.model.EvStationWithMetrics
import com.gasocuenca.app.domain.model.RadiusFilter
import com.gasocuenca.app.domain.model.ReferenceLocation
import com.gasocuenca.app.domain.model.StationWithMetrics
import com.gasocuenca.app.domain.model.formatPowerKwLabel
import com.gasocuenca.app.ui.components.formatFuelPriceCompact
import com.gasocuenca.app.ui.components.toColor
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polygon
import android.graphics.Color as AndroidColor

@Composable
fun MapScreen(
    stations: List<StationWithMetrics>,
    referenceLocation: ReferenceLocation,
    selectedRadius: RadiusFilter,
    isLocatingGps: Boolean,
    mapCenterTrigger: Long,
    onStationClick: (String) -> Unit,
    onLongPressMap: (Double, Double) -> Unit,
    onCenterRadiusAtMapCenter: (Double, Double) -> Unit,
    onGpsButtonClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val currentOnStationClick by rememberUpdatedState(onStationClick)
    val currentOnLongPressMap by rememberUpdatedState(onLongPressMap)
    val currentOnCenterRadiusAtMapCenter by rememberUpdatedState(onCenterRadiusAtMapCenter)

    var lastAppliedCenterTrigger by remember { mutableLongStateOf(mapCenterTrigger) }
    var lastAppliedRadius by remember { mutableStateOf(selectedRadius) }
    var lastRenderedOverlayKey by remember {
        mutableStateOf<Triple<List<StationWithMetrics>, ReferenceLocation, RadiusFilter>?>(null)
    }

    val badgeCache = remember { LruCache<String, BitmapDrawable>(96) }

    val mapView = remember {
        MapView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            clipChildren = true
            clipToPadding = true
            clipToOutline = true
            outlineProvider = ViewOutlineProvider.BOUNDS
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            minZoomLevel = 6.0
            maxZoomLevel = 19.0
            controller.setZoom(zoomForRadius(selectedRadius))
            controller.setCenter(
                GeoPoint(referenceLocation.latitude, referenceLocation.longitude)
            )
        }
    }

    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            (mapView.parent as? ViewGroup)?.removeView(mapView)
            mapView.onDetach()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
    ) {
        AndroidView(
            factory = { ctx ->
                (mapView.parent as? ViewGroup)?.removeView(mapView)
                FrameLayout(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    clipChildren = true
                    clipToPadding = true
                    clipToOutline = true
                    outlineProvider = ViewOutlineProvider.BOUNDS
                    addView(
                        mapView,
                        FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                    )
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .clipToBounds(),
            update = { _ ->
                val view = mapView
                if (mapCenterTrigger != lastAppliedCenterTrigger) {
                    lastAppliedCenterTrigger = mapCenterTrigger
                    lastAppliedRadius = selectedRadius
                    val targetPoint = GeoPoint(
                        referenceLocation.latitude,
                        referenceLocation.longitude
                    )
                    view.controller.setZoom(zoomForRadius(selectedRadius))
                    view.controller.animateTo(targetPoint)
                } else if (selectedRadius != lastAppliedRadius) {
                    lastAppliedRadius = selectedRadius
                    view.controller.setZoom(zoomForRadius(selectedRadius))
                }

                val overlayKey = Triple(stations, referenceLocation, selectedRadius)
                if (overlayKey == lastRenderedOverlayKey) {
                    return@AndroidView
                }
                lastRenderedOverlayKey = overlayKey

                view.overlays.clear()

                // 1. Captura de pulsación prolongada para fijar punto manual
                val eventsOverlay = MapEventsOverlay(object : MapEventsReceiver {
                    override fun singleTapConfirmedHelper(p: GeoPoint?): Boolean = false

                    override fun longPressHelper(p: GeoPoint?): Boolean {
                        if (p != null) {
                            currentOnLongPressMap(p.latitude, p.longitude)
                            return true
                        }
                        return false
                    }
                })
                view.overlays.add(eventsOverlay)

                // 2. Círculo de radio activo
                val centerGeoPoint = GeoPoint(
                    referenceLocation.latitude,
                    referenceLocation.longitude
                )
                selectedRadius.radiusKm?.let { radiusKm ->
                    val circlePolygon = Polygon(view).apply {
                        points = Polygon.pointsAsCircle(centerGeoPoint, radiusKm * 1000.0)
                        fillPaint.color = AndroidColor.argb(26, 15, 118, 110)
                        outlinePaint.color = AndroidColor.argb(140, 15, 118, 110)
                        outlinePaint.strokeWidth = 3f
                        setOnClickListener { _, _, _ -> false }
                    }
                    view.overlays.add(circlePolygon)
                }

                // 3. Marcador del punto de referencia (GPS / Capital / Punto manual)
                val refMarker = Marker(view).apply {
                    position = centerGeoPoint
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                    icon = createReferencePinDrawable(context)
                    title = referenceLocation.label
                    setOnMarkerClickListener { _, _ -> true }
                }
                view.overlays.add(refMarker)

                // 4. Marcadores de gasolineras con etiqueta de precio y color por percentil
                // Pintamos primero las más caras para que las baratas (verdes) queden encima al solaparse
                stations.asReversed().forEach { item ->
                    val priceText = formatFuelPriceCompact(item.selectedPrice)
                    val bgColor = item.priceTier.toColor().toArgb()
                    val cacheKey = "F|${priceText}|$bgColor|${item.isFavorite}|${item.station.isRestricted}|${item.hasDiscount}"
                    val badge = badgeCache.get(cacheKey) ?: createBadgeDrawable(
                        context = context,
                        label = buildString {
                            if (item.isFavorite) append("★ ")
                            if (item.hasDiscount) append("↓")
                            append(priceText)
                            if (item.station.isRestricted) append(" ·R")
                        },
                        backgroundColor = bgColor
                    ).also { badgeCache.put(cacheKey, it) }

                    val marker = Marker(view).apply {
                        position = GeoPoint(item.station.latitude, item.station.longitude)
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                        icon = badge
                        title = item.station.displayName
                        setOnMarkerClickListener { _, _ ->
                            currentOnStationClick(item.station.id)
                            true
                        }
                    }
                    view.overlays.add(marker)
                }

                view.invalidate()
            }
        )

        // Controles flotantes del mismo tamaño (Centrar radio aquí + GPS)
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.End
        ) {
            FloatingActionButton(
                onClick = {
                    val center = mapView.mapCenter
                    currentOnCenterRadiusAtMapCenter(center.latitude, center.longitude)
                },
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.primary
            ) {
                Icon(
                    imageVector = Icons.Rounded.CenterFocusStrong,
                    contentDescription = "Centrar radio en el centro del mapa"
                )
            }

            FloatingActionButton(
                onClick = onGpsButtonClick,
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
            ) {
                if (isLocatingGps) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.5.dp
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.MyLocation,
                        contentDescription = "Centrar en mi ubicación GPS"
                    )
                }
            }
        }

        // Ayuda discreta de pulsación larga y centrado de radio
        Surface(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 12.dp, bottom = 12.dp, end = 84.dp),
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
            tonalElevation = 2.dp
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.TouchApp,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Pulsa largo para centrar el área",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private fun zoomForRadius(radius: RadiusFilter): Double = when (radius) {
    RadiusFilter.KM_5 -> 13.5
    RadiusFilter.KM_10 -> 12.6
    RadiusFilter.KM_15 -> 12.0
    RadiusFilter.ALL_PROVINCE -> 9.4
}

private fun createReferencePinDrawable(context: Context): BitmapDrawable {
    val density = context.resources.displayMetrics.density
    val sizePx = (24f * density).toInt().coerceAtLeast(24)
    val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val center = sizePx / 2f

    val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.argb(65, 15, 118, 110)
        style = Paint.Style.FILL
    }
    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.WHITE
        style = Paint.Style.FILL
    }
    val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.rgb(15, 118, 110)
        style = Paint.Style.FILL
    }

    canvas.drawCircle(center, center, center, haloPaint)
    canvas.drawCircle(center, center, center * 0.62f, borderPaint)
    canvas.drawCircle(center, center, center * 0.44f, dotPaint)

    return BitmapDrawable(context.resources, bitmap)
}

private fun createBadgeDrawable(
    context: Context,
    label: String,
    backgroundColor: Int
): BitmapDrawable {
    val density = context.resources.displayMetrics.density

    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.WHITE
        textSize = 11.5f * density
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }

    val padH = 7f * density
    val padV = 4.5f * density
    val pointerH = 6f * density
    val cornerRadius = 8f * density
    val strokeW = 1.5f * density

    val textWidth = textPaint.measureText(label)
    val fm = textPaint.fontMetrics
    val textHeight = fm.descent - fm.ascent

    val pillWidth = textWidth + padH * 2f
    val pillHeight = textHeight + padV * 2f
    val totalWidth = (pillWidth + strokeW * 2f).toInt().coerceAtLeast(1)
    val totalHeight = (pillHeight + pointerH + strokeW * 2f).toInt().coerceAtLeast(1)

    val bitmap = Bitmap.createBitmap(totalWidth, totalHeight, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)

    val rect = RectF(
        strokeW,
        strokeW,
        strokeW + pillWidth,
        strokeW + pillHeight
    )

    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = backgroundColor
        style = Paint.Style.FILL
    }
    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.WHITE
        style = Paint.Style.STROKE
        strokeWidth = strokeW
    }

    // Puntero inferior
    val centerX = totalWidth / 2f
    val pointerPath = Path().apply {
        moveTo(centerX - 5f * density, rect.bottom - 1f)
        lineTo(centerX + 5f * density, rect.bottom - 1f)
        lineTo(centerX, rect.bottom + pointerH)
        close()
    }

    canvas.drawPath(pointerPath, bgPaint)
    canvas.drawRoundRect(rect, cornerRadius, cornerRadius, bgPaint)
    canvas.drawRoundRect(rect, cornerRadius, cornerRadius, borderPaint)

    val textX = rect.left + padH
    val textY = rect.top + padV - fm.ascent
    canvas.drawText(label, textX, textY, textPaint)

    return BitmapDrawable(context.resources, bitmap)
}

@Composable
fun EvMapScreen(
    stations: List<EvStationWithMetrics>,
    referenceLocation: ReferenceLocation,
    selectedRadius: RadiusFilter,
    isLocatingGps: Boolean,
    mapCenterTrigger: Long,
    onStationClick: (String) -> Unit,
    onLongPressMap: (Double, Double) -> Unit,
    onCenterRadiusAtMapCenter: (Double, Double) -> Unit,
    onGpsButtonClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val currentOnStationClick by rememberUpdatedState(onStationClick)
    val currentOnLongPressMap by rememberUpdatedState(onLongPressMap)
    val currentOnCenterRadiusAtMapCenter by rememberUpdatedState(onCenterRadiusAtMapCenter)

    var lastAppliedCenterTrigger by remember { mutableLongStateOf(mapCenterTrigger) }
    var lastAppliedRadius by remember { mutableStateOf(selectedRadius) }
    var lastRenderedOverlayKey by remember {
        mutableStateOf<Triple<List<EvStationWithMetrics>, ReferenceLocation, RadiusFilter>?>(null)
    }
    val badgeCache = remember { LruCache<String, BitmapDrawable>(96) }

    val mapView = remember {
        MapView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            clipChildren = true
            clipToPadding = true
            clipToOutline = true
            outlineProvider = ViewOutlineProvider.BOUNDS
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            minZoomLevel = 6.0
            maxZoomLevel = 19.0
            controller.setZoom(zoomForRadius(selectedRadius))
            controller.setCenter(
                GeoPoint(referenceLocation.latitude, referenceLocation.longitude)
            )
        }
    }

    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            (mapView.parent as? ViewGroup)?.removeView(mapView)
            mapView.onDetach()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
    ) {
        AndroidView(
            factory = { ctx ->
                (mapView.parent as? ViewGroup)?.removeView(mapView)
                FrameLayout(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    clipChildren = true
                    clipToPadding = true
                    clipToOutline = true
                    outlineProvider = ViewOutlineProvider.BOUNDS
                    addView(
                        mapView,
                        FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                    )
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .clipToBounds(),
            update = { _ ->
                val view = mapView
                if (mapCenterTrigger != lastAppliedCenterTrigger) {
                    lastAppliedCenterTrigger = mapCenterTrigger
                    lastAppliedRadius = selectedRadius
                    val targetPoint = GeoPoint(
                        referenceLocation.latitude,
                        referenceLocation.longitude
                    )
                    view.controller.setZoom(zoomForRadius(selectedRadius))
                    view.controller.animateTo(targetPoint)
                } else if (selectedRadius != lastAppliedRadius) {
                    lastAppliedRadius = selectedRadius
                    view.controller.setZoom(zoomForRadius(selectedRadius))
                }

                val overlayKey = Triple(stations, referenceLocation, selectedRadius)
                if (overlayKey == lastRenderedOverlayKey) {
                    return@AndroidView
                }
                lastRenderedOverlayKey = overlayKey

                view.overlays.clear()

                // 1. Pulsación prolongada para fijar punto manual
                val eventsOverlay = MapEventsOverlay(object : MapEventsReceiver {
                    override fun singleTapConfirmedHelper(p: GeoPoint?): Boolean = false

                    override fun longPressHelper(p: GeoPoint?): Boolean {
                        if (p != null) {
                            currentOnLongPressMap(p.latitude, p.longitude)
                            return true
                        }
                        return false
                    }
                })
                view.overlays.add(eventsOverlay)

                // 2. Círculo de radio activo
                val centerGeoPoint = GeoPoint(
                    referenceLocation.latitude,
                    referenceLocation.longitude
                )
                selectedRadius.radiusKm?.let { radiusKm ->
                    val circlePolygon = Polygon(view).apply {
                        points = Polygon.pointsAsCircle(centerGeoPoint, radiusKm * 1000.0)
                        fillPaint.color = AndroidColor.argb(26, 15, 118, 110)
                        outlinePaint.color = AndroidColor.argb(140, 15, 118, 110)
                        outlinePaint.strokeWidth = 3f
                        setOnClickListener { _, _, _ -> false }
                    }
                    view.overlays.add(circlePolygon)
                }

                // 3. Marcador del punto de referencia
                val refMarker = Marker(view).apply {
                    position = centerGeoPoint
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                    icon = createReferencePinDrawable(context)
                    title = referenceLocation.label
                    setOnMarkerClickListener { _, _ -> true }
                }
                view.overlays.add(refMarker)

                // 4. Marcadores de electrolineras (con agrupamiento ligero si hay >220 puntos en Provincia)
                val shouldCluster = selectedRadius == RadiusFilter.ALL_PROVINCE && stations.size > 220
                if (shouldCluster) {
                    val cellDeg = 0.045
                    val clusters = stations.groupBy { item ->
                        val latCell = kotlin.math.floor(item.station.latitude / cellDeg).toInt()
                        val lonCell = kotlin.math.floor(item.station.longitude / cellDeg).toInt()
                        latCell to lonCell
                    }
                    clusters.values
                        .sortedBy { group -> group.maxOf { it.station.maxPowerKw } }
                        .forEach { group ->
                            if (group.size == 1) {
                                addSingleEvMarker(
                                    view = view,
                                    context = context,
                                    badgeCache = badgeCache,
                                    item = group.first(),
                                    onStationClick = currentOnStationClick
                                )
                            } else {
                                val avgLat = group.map { it.station.latitude }.average()
                                val avgLon = group.map { it.station.longitude }.average()
                                val bestTier = group.maxBy { it.station.maxPowerKw }.powerTier
                                val bgColor = bestTier.toColor().toArgb()
                                val label = "⚡${group.size}"
                                val cacheKey = "EVC|$label|$bgColor"
                                val badge = badgeCache.get(cacheKey) ?: createBadgeDrawable(
                                    context = context,
                                    label = label,
                                    backgroundColor = bgColor
                                ).also { badgeCache.put(cacheKey, it) }

                                val marker = Marker(view).apply {
                                    position = GeoPoint(avgLat, avgLon)
                                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                                    icon = badge
                                    title = "${group.size} electrolineras"
                                    setOnMarkerClickListener { _, _ ->
                                        currentOnCenterRadiusAtMapCenter(avgLat, avgLon)
                                        view.controller.setZoom(13.0)
                                        view.controller.animateTo(GeoPoint(avgLat, avgLon))
                                        true
                                    }
                                }
                                view.overlays.add(marker)
                            }
                        }
                } else {
                    // Pintamos primero las menos potentes para que las rápidas/ultrarrápidas queden encima
                    stations.asReversed().forEach { item ->
                        addSingleEvMarker(
                            view = view,
                            context = context,
                            badgeCache = badgeCache,
                            item = item,
                            onStationClick = currentOnStationClick
                        )
                    }
                }

                view.invalidate()
            }
        )

        // Controles flotantes (Centrar radio aquí + GPS)
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.End
        ) {
            FloatingActionButton(
                onClick = {
                    val center = mapView.mapCenter
                    currentOnCenterRadiusAtMapCenter(center.latitude, center.longitude)
                },
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.primary
            ) {
                Icon(
                    imageVector = Icons.Rounded.CenterFocusStrong,
                    contentDescription = "Centrar radio en el centro del mapa"
                )
            }

            FloatingActionButton(
                onClick = onGpsButtonClick,
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
            ) {
                if (isLocatingGps) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.5.dp
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.MyLocation,
                        contentDescription = "Centrar en mi ubicación GPS"
                    )
                }
            }
        }

        // Ayuda discreta
        Surface(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 12.dp, bottom = 12.dp, end = 84.dp),
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
            tonalElevation = 2.dp
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.TouchApp,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Pulsa largo para centrar el área",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private fun addSingleEvMarker(
    view: MapView,
    context: Context,
    badgeCache: LruCache<String, BitmapDrawable>,
    item: EvStationWithMetrics,
    onStationClick: (String) -> Unit
) {
    val powerText = formatPowerKwLabel(item.station.maxPowerKw)
    val bgColor = item.powerTier.toColor().toArgb()
    val label = buildString {
        if (item.isFavorite) append("★ ")
        append("⚡")
        append(powerText)
    }
    val cacheKey = "EV|$label|$bgColor"
    val badge = badgeCache.get(cacheKey) ?: createBadgeDrawable(
        context = context,
        label = label,
        backgroundColor = bgColor
    ).also { badgeCache.put(cacheKey, it) }

    val marker = Marker(view).apply {
        position = GeoPoint(item.station.latitude, item.station.longitude)
        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
        icon = badge
        title = item.station.displayName
        setOnMarkerClickListener { _, _ ->
            onStationClick(item.station.id)
            true
        }
    }
    view.overlays.add(marker)
}
