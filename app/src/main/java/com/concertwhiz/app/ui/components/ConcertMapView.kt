package com.concertwhiz.app.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.concertwhiz.app.domain.model.AffinityMatch
import com.concertwhiz.app.domain.model.ConcertEvent
import com.concertwhiz.app.domain.model.LocationSettings
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polygon
import java.io.File

@Composable
fun ConcertMapView(
    events: List<ConcertEvent>,
    location: LocationSettings,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var selectedEvent by remember(events) { mutableStateOf<ConcertEvent?>(null) }

    // Configure osmdroid user agent & tile cache directory once
    remember(context) {
        val cfg = Configuration.getInstance()
        cfg.userAgentValue = context.packageName
        val cacheBase = File(context.cacheDir, "osmdroid")
        cfg.osmdroidBasePath = cacheBase
        cfg.osmdroidTileCache = File(cacheBase, "tiles")
        true
    }

    val mapView = remember {
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            controller.setZoom(zoomForRadius(location.radiusMiles))
            controller.setCenter(GeoPoint(location.latitude, location.longitude))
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
            mapView.onDetach()
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        AndroidView(
            factory = { mapView },
            update = { map ->
                val center = GeoPoint(location.latitude, location.longitude)
                map.overlays.clear()

                // Travel radius circle overlay
                val radiusMeters = location.radiusMiles * 1609.34
                val circle = Polygon(map).apply {
                    points = Polygon.pointsAsCircle(center, radiusMeters)
                    fillPaint.color = Color.argb(28, 91, 75, 219)
                    outlinePaint.color = Color.argb(140, 91, 75, 219)
                    outlinePaint.strokeWidth = 3f
                }
                map.overlays.add(circle)

                // User's target location pin
                val homeMarker = Marker(map).apply {
                    position = center
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                    title = location.displayLocation
                    icon = createPinDrawable(
                        context = context,
                        fillColor = Color.rgb(33, 150, 243),
                        isHome = true
                    )
                    setOnMarkerClickListener { _, _ ->
                        selectedEvent = null
                        true
                    }
                }
                map.overlays.add(homeMarker)

                // Concert markers
                events.forEach { event ->
                    val lat = event.latitude ?: return@forEach
                    val lng = event.longitude ?: return@forEach
                    val isSelected = selectedEvent?.id == event.id
                    val pinColor = when (event.affinityMatch) {
                        AffinityMatch.EXACT_FAVORITE -> Color.rgb(91, 75, 219)
                        AffinityMatch.SIMILAR_ARTIST -> Color.rgb(232, 93, 117)
                        AffinityMatch.GENRE_MATCH -> Color.rgb(0, 184, 169)
                        AffinityMatch.DISCOVERY -> Color.rgb(100, 110, 130)
                    }
                    val marker = Marker(map).apply {
                        position = GeoPoint(lat, lng)
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                        title = "${event.artistName} @ ${event.venueName}"
                        icon = createPinDrawable(
                            context = context,
                            fillColor = pinColor,
                            isHome = false,
                            isSelected = isSelected
                        )
                        setOnMarkerClickListener { _, _ ->
                            selectedEvent = event
                            map.controller.animateTo(GeoPoint(lat, lng))
                            true
                        }
                    }
                    map.overlays.add(marker)
                }

                map.invalidate()
            },
            modifier = Modifier.fillMaxSize()
        )

        // Top-left concert count pill
        val mappedCount = events.count { it.latitude != null && it.longitude != null }
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
            tonalElevation = 4.dp,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(12.dp)
        ) {
            Text(
                text = "$mappedCount shows on map · ${location.radiusMiles} mi",
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }

        // Top-right recenter button
        SmallFloatingActionButton(
            onClick = {
                val center = GeoPoint(location.latitude, location.longitude)
                mapView.controller.setZoom(zoomForRadius(location.radiusMiles))
                mapView.controller.animateTo(center)
            },
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(12.dp)
        ) {
            Icon(imageVector = Icons.Default.MyLocation, contentDescription = "Recenter map")
        }

        // Bottom floating preview card when a concert marker is tapped
        selectedEvent?.let { event ->
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(12.dp)
            ) {
                ConcertCard(event = event)
                IconButton(
                    onClick = { selectedEvent = null },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close preview"
                    )
                }
            }
        }
    }
}

private fun zoomForRadius(radiusMiles: Int): Double = when {
    radiusMiles <= 20 -> 11.2
    radiusMiles <= 50 -> 10.0
    radiusMiles <= 100 -> 9.0
    else -> 8.0
}

private fun createPinDrawable(
    context: Context,
    fillColor: Int,
    isHome: Boolean,
    isSelected: Boolean = false
): Drawable {
    val density = context.resources.displayMetrics.density
    val sizeDp = when {
        isSelected -> 34
        isHome -> 24
        else -> 26
    }
    val sizePx = (sizeDp * density).toInt().coerceAtLeast(24)
    val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val cx = sizePx / 2f
    val cy = sizePx / 2f
    val outerRadius = (sizePx / 2f) - (2f * density)

    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.FILL
    }
    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = fillColor
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, cy, outerRadius, borderPaint)
    canvas.drawCircle(cx, cy, outerRadius - (2.5f * density), fillPaint)

    if (!isHome) {
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        canvas.drawCircle(cx, cy, outerRadius * 0.28f, dotPaint)
    }

    return BitmapDrawable(context.resources, bitmap)
}
