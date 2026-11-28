package com.handterminal.launcher.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import androidx.compose.foundation.Canvas
import androidx.core.content.ContextCompat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.handterminal.launcher.data.map.LocationFix
import com.handterminal.launcher.data.map.MapStyleConfig
import com.handterminal.launcher.domain.model.FocusZone
import com.handterminal.launcher.domain.model.LauncherUiState
import com.handterminal.launcher.ui.chrome.ChamferCard
import com.handterminal.launcher.ui.chrome.ChamferShape
import com.handterminal.launcher.ui.chrome.GrantAccessRow
import com.handterminal.launcher.ui.chrome.TerminalChip
import com.handterminal.launcher.ui.theme.TerminalTheme
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.location.LocationComponentActivationOptions
import org.maplibre.android.location.LocationComponentOptions
import org.maplibre.android.location.modes.CameraMode
import org.maplibre.android.location.modes.RenderMode
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import java.util.Locale

/**
 * Interactive MapLibre dark street map screen with lifecycle synchronization (`ON_STOP` pause),
 * zoom (`0.7x..2.4x`), coordinate grid overlay, center GPS reticle, live street/coord footer,
 * `OPEN IN MAPS >`, and an offline dark grid fallback when tiles/GL are unavailable.
 */
@Composable
fun MapScreen(
    uiState: LauncherUiState,
    locationFix: LocationFix?,
    recenterNonce: Int,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    onToggleGrid: () -> Unit,
    onRecenter: () -> Unit,
    onOpenInMaps: (Double, Double) -> Unit,
    onRequestLocationAccess: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val palette = TerminalTheme.palette
    val typography = TerminalTheme.typography
    val contentFocused = uiState.focusZone == FocusZone.CONTENT
    val mapAvailable = remember(context) { MapStyleConfig.ensureInitialized(context) }

    val centerLat = locationFix?.latitude ?: MapStyleConfig.DEFAULT_LATITUDE
    val centerLon = locationFix?.longitude ?: MapStyleConfig.DEFAULT_LONGITUDE
    val areaLabel = locationFix?.areaLabel ?: "SECTOR // OFFLINE GRID"

    var panOffsetX by remember { mutableFloatStateOf(0f) }
    var panOffsetY by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(recenterNonce) {
        panOffsetX = 0f
        panOffsetY = 0f
    }

    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Header controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicText(
                    text = "MAP",
                    style = typography.sectionHeader.copy(color = palette.primaryText),
                )
                BasicText(
                    text = String.format(Locale.US, "[%.1fX]", uiState.mapZoomLevel),
                    style = typography.monoLabel.copy(color = palette.accent),
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TerminalChip(
                    label = "-",
                    onClick = onZoomOut,
                    modifier = Modifier.testTag("map_zoom_out"),
                )
                TerminalChip(
                    label = "+",
                    onClick = onZoomIn,
                    modifier = Modifier.testTag("map_zoom_in"),
                )
                TerminalChip(
                    label = "GRID",
                    onClick = onToggleGrid,
                    active = uiState.mapGridEnabled,
                    modifier = Modifier.testTag("map_grid_toggle"),
                )
                TerminalChip(
                    label = "CENTER",
                    onClick = onRecenter,
                    active = contentFocused,
                    modifier = Modifier.testTag("map_recenter"),
                )
            }
        }

        // Map viewport
        val mapShape = remember { ChamferShape(10.dp) }
        val borderColor = if (contentFocused) palette.accent else palette.hairlineBorder
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(mapShape)
                .background(palette.baseSurface, mapShape)
                .border(1.dp, borderColor, mapShape)
                .testTag("map_viewport"),
        ) {
            if (mapAvailable) {
                MapLibreViewHost(
                    latitude = centerLat,
                    longitude = centerLon,
                    locationFix = locationFix,
                    locationPermissionGranted = uiState.locationPermissionGranted,
                    accentColorArgb = palette.accent.toArgb(),
                    zoomLevel = uiState.mapZoomLevel,
                    recenterNonce = recenterNonce,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                OfflineCoordinateGrid(
                    zoomLevel = uiState.mapZoomLevel,
                    panOffsetX = panOffsetX,
                    panOffsetY = panOffsetY,
                    onPan = { dx, dy ->
                        panOffsetX += dx
                        panOffsetY += dy
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }

            if (uiState.mapGridEnabled) {
                MapReticleGridOverlay(modifier = Modifier.fillMaxSize())
            }

            // Center GPS reticle
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width * 0.5f
                val cy = size.height * 0.5f
                val r = 10.dp.toPx()
                drawCircle(
                    color = palette.accent.copy(alpha = 0.85f),
                    radius = r,
                    center = Offset(cx, cy),
                    style = Stroke(width = 1.25.dp.toPx()),
                )
                drawCircle(
                    color = palette.accent,
                    radius = 2.dp.toPx(),
                    center = Offset(cx, cy),
                )
            }
        }

        if (!uiState.locationPermissionGranted) {
            GrantAccessRow(
                message = "LOCATION ACCESS FOR LIVE GPS LOCK",
                onGrantClick = onRequestLocationAccess,
            )
        }

        // Footer coordinates and external Maps launcher
        ChamferCard(
            modifier = Modifier.fillMaxWidth(),
            focused = contentFocused,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    BasicText(
                        text = areaLabel,
                        style = typography.monoValue,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    BasicText(
                        text = String.format(Locale.US, "LAT %.4f // LON %.4f", centerLat, centerLon),
                        style = typography.monoLabel,
                        maxLines = 1,
                    )
                }
                TerminalChip(
                    label = "OPEN IN MAPS >",
                    onClick = { onOpenInMaps(centerLat, centerLon) },
                    active = true,
                )
            }
        }
    }
}

/** Low-opacity map or coordinate grid backdrop rendered behind the Home scrim when enabled. */
@Composable
fun HomeMapBackdrop(
    locationFix: LocationFix?,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val palette = TerminalTheme.palette
    val mapAvailable = remember(context) { MapStyleConfig.ensureInitialized(context) }
    val lat = locationFix?.latitude ?: MapStyleConfig.DEFAULT_LATITUDE
    val lon = locationFix?.longitude ?: MapStyleConfig.DEFAULT_LONGITUDE

    Box(modifier = modifier.fillMaxSize().alpha(0.32f)) {
        if (mapAvailable) {
            MapLibreViewHost(
                latitude = lat,
                longitude = lon,
                locationFix = locationFix,
                locationPermissionGranted = false,
                accentColorArgb = palette.accent.toArgb(),
                zoomLevel = 1.0f,
                recenterNonce = 0,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            OfflineCoordinateGrid(
                zoomLevel = 1.0f,
                panOffsetX = 0f,
                panOffsetY = 0f,
                onPan = { _, _ -> },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun MapLibreViewHost(
    latitude: Double,
    longitude: Double,
    locationFix: LocationFix?,
    locationPermissionGranted: Boolean,
    accentColorArgb: Int,
    zoomLevel: Float,
    recenterNonce: Int,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val mapView = remember { MapView(context) }
    var mapRef by remember { mutableStateOf<MapLibreMap?>(null) }
    var loadedStyle by remember { mutableStateOf<Style?>(null) }

    DisposableEffect(lifecycleOwner, mapView) {
        mapView.getMapAsync { map ->
            mapRef = map
            map.uiSettings.isCompassEnabled = false
            map.uiSettings.isLogoEnabled = false
            map.uiSettings.isAttributionEnabled = false
            map.cameraPosition = CameraPosition.Builder()
                .target(LatLng(latitude, longitude))
                .zoom(MapStyleConfig.toCameraZoom(zoomLevel))
                .build()
            map.setStyle(MapStyleConfig.OPEN_FREE_MAP_DARK_STYLE_URL) { style ->
                loadedStyle = style
            }
        }

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                Lifecycle.Event.ON_DESTROY -> mapView.onDestroy()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            runCatching { mapView.onStop() }
            runCatching { mapView.onDestroy() }
        }
    }

    LaunchedEffect(mapRef, loadedStyle, locationPermissionGranted, accentColorArgb, locationFix) {
        val map = mapRef ?: return@LaunchedEffect
        val style = loadedStyle ?: return@LaunchedEffect
        val hasPermission = locationPermissionGranted && (
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
            )
        if (!hasPermission) return@LaunchedEffect

        enableMapLibreLocation(
            context = context,
            map = map,
            style = style,
            accentColorArgb = accentColorArgb,
            locationFix = locationFix,
        )
    }

    LaunchedEffect(latitude, longitude, zoomLevel, recenterNonce, mapRef) {
        val map = mapRef ?: return@LaunchedEffect
        val camera = CameraPosition.Builder()
            .target(LatLng(latitude, longitude))
            .zoom(MapStyleConfig.toCameraZoom(zoomLevel))
            .build()
        map.animateCamera(CameraUpdateFactory.newCameraPosition(camera), 250)
    }

    AndroidView(
        factory = { mapView },
        modifier = modifier,
    )
}

@SuppressLint("MissingPermission")
private fun enableMapLibreLocation(
    context: android.content.Context,
    map: MapLibreMap,
    style: Style,
    accentColorArgb: Int,
    locationFix: LocationFix?,
) {
    runCatching {
        val component = map.locationComponent
        if (!component.isLocationComponentActivated) {
            val options = LocationComponentOptions.builder(context)
                .foregroundTintColor(accentColorArgb)
                .bearingTintColor(accentColorArgb)
                .accuracyColor(accentColorArgb)
                .accuracyAlpha(0.20f)
                .pulseEnabled(true)
                .pulseColor(accentColorArgb)
                .build()
            val activation = LocationComponentActivationOptions.builder(context, style)
                .useDefaultLocationEngine(true)
                .locationComponentOptions(options)
                .build()
            component.activateLocationComponent(activation)
            component.isLocationComponentEnabled = true
            component.renderMode = RenderMode.COMPASS
            component.cameraMode = CameraMode.NONE
        }
        locationFix?.let { fix ->
            component.forceLocationUpdate(fix.toAndroidLocation())
        }
    }
}

@Composable
private fun OfflineCoordinateGrid(
    zoomLevel: Float,
    panOffsetX: Float,
    panOffsetY: Float,
    onPan: (Float, Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = TerminalTheme.palette
    Canvas(
        modifier = modifier.pointerInput(Unit) {
            detectDragGestures { change, dragAmount ->
                change.consume()
                onPan(dragAmount.x, dragAmount.y)
            }
        },
    ) {
        val spacing = (42.dp.toPx() * zoomLevel).coerceIn(20.dp.toPx(), 110.dp.toPx())
        val offsetX = ((panOffsetX % spacing) + spacing) % spacing
        val offsetY = ((panOffsetY % spacing) + spacing) % spacing

        var x = offsetX
        while (x < size.width) {
            drawLine(
                color = palette.hairlineBorder.copy(alpha = 0.7f),
                start = Offset(x, 0f),
                end = Offset(x, size.height),
                strokeWidth = 1f,
            )
            x += spacing
        }
        var y = offsetY
        while (y < size.height) {
            drawLine(
                color = palette.hairlineBorder.copy(alpha = 0.7f),
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = 1f,
            )
            y += spacing
        }
    }
}

@Composable
private fun MapReticleGridOverlay(modifier: Modifier = Modifier) {
    val palette = TerminalTheme.palette
    Canvas(modifier = modifier) {
        val step = 56.dp.toPx()
        val stroke = 1f
        var x = step
        while (x < size.width) {
            drawLine(
                color = palette.accent.copy(alpha = 0.22f),
                start = Offset(x, 0f),
                end = Offset(x, size.height),
                strokeWidth = stroke,
            )
            x += step
        }
        var y = step
        while (y < size.height) {
            drawLine(
                color = palette.accent.copy(alpha = 0.22f),
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = stroke,
            )
            y += step
        }
    }
}
