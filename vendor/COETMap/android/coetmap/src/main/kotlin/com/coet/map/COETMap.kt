// COETMap — COET's map on Android: the ImmersiveMap look (tilted 3D city, extruded
// buildings, hillshaded terrain) drawn by MapLibre Native from OpenStreetMap world tiles.
// It reads the same style template and palette roles as the web library (shared/ is
// packaged as assets). The library holds no colors: apps pass a COETMapPalette mapped from
// their own design tokens. Camera values match web and iOS: bearing and pitch in radians.
//
// MapLibre Native 13.7.1 (stable) draws Web Mercator only, so Android has no globe view
// and no 3D terrain mesh yet; the style's globe, sky and terrain keys are dropped here.

package com.coet.map

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import org.json.JSONObject
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.FillExtrusionLayer
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.Layer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.RasterLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.android.style.sources.ImageSource
import org.maplibre.android.geometry.LatLngQuad
import android.graphics.Bitmap
import kotlin.math.PI
import kotlin.math.roundToInt

private const val DEG = 180.0 / PI
private const val OVERLAY_PREFIX = "coet-overlay-"

/** One color per role (see shared/palette.roles.json). */
data class COETMapPalette(
    val sky: Color,
    val horizon: Color,
    val land: Color,
    val residential: Color,
    val park: Color,
    val water: Color,
    val waterLabel: Color,
    val shade: Color,
    val paper: Color,
    val roadMajor: Color,
    val roadMinor: Color,
    val casing: Color,
    val boundary: Color,
    val building: Color,
    val label: Color,
    val labelStrong: Color,
    val halo: Color,
) {
    internal fun byRole(): Map<String, Color> = mapOf(
        "sky" to sky, "horizon" to horizon, "land" to land, "residential" to residential,
        "park" to park, "water" to water, "waterLabel" to waterLabel, "shade" to shade,
        "paper" to paper, "roadMajor" to roadMajor, "roadMinor" to roadMinor, "casing" to casing,
        "boundary" to boundary, "building" to building, "label" to label,
        "labelStrong" to labelStrong, "halo" to halo,
    )
}

internal fun Color.css(): String =
    "rgba(${(red * 255).roundToInt()}, ${(green * 255).roundToInt()}, ${(blue * 255).roundToInt()}, $alpha)"

/** Where the camera looks: bearing clockwise from north, pitch from straight down, radians. */
data class COETMapCamera(
    val latitude: Double,
    val longitude: Double,
    val zoom: Double,
    val bearing: Double = 0.0,
    val pitch: Double = 0.0,
) {
    internal fun toPosition(): CameraPosition = CameraPosition.Builder()
        .target(LatLng(latitude, longitude))
        .zoom(zoom)
        .bearing(bearing * DEG)
        .tilt(pitch * DEG)
        .build()

    internal companion object {
        fun from(p: CameraPosition) = COETMapCamera(
            latitude = p.target?.latitude ?: 0.0,
            longitude = p.target?.longitude ?: 0.0,
            zoom = p.zoom,
            bearing = p.bearing / DEG,
            pitch = p.tilt / DEG,
        )
    }
}

/** A place a composable marker stands on (its bottom centre sits on the coordinate). */
data class COETMapMarker(val id: String, val latitude: Double, val longitude: Double)

/**
 * Data drawn over the base map. Features carry their own paint in properties: `color`
 * (CSS color string), and for extrusions `height` / `base` in meters.
 */
data class COETMapOverlay(
    val id: String,
    val type: Type,
    val geoJson: String = "",
    val opacity: Float = 0.9f,
    /** [Type.Image] only: the picture, draped over the ground between [corners]. */
    val image: Bitmap? = null,
    /** [Type.Image] only: (lat, lon) top-left, top-right, bottom-right, bottom-left. */
    val corners: List<Pair<Double, Double>> = emptyList(),
    /** [Type.Image] only: draw under the roads or under the 3D buildings instead of on top. */
    val beneath: Beneath? = null,
) {
    /**
     * [Image] drapes a bitmap over the ground — the cheap way to paint a smooth, blurred
     * data field (one texture, no per-feature geometry). Same as the web library's `image`.
     */
    enum class Type { Extrusion, Fill, Line, Circle, Image }
    enum class Beneath { Roads, Buildings }
}

/** Moves the camera from code: the same commands as the web and iOS libraries. */
class COETMapController {
    internal var map: MapLibreMap? = null

    fun currentCamera(): COETMapCamera? = map?.cameraPosition?.let(COETMapCamera::from)

    fun jump(to: COETMapCamera) {
        map?.moveCamera(CameraUpdateFactory.newCameraPosition(to.toPosition()))
    }

    fun fly(to: COETMapCamera, durationSeconds: Double = 1.35, onFinish: ((Boolean) -> Unit)? = null) {
        map?.animateCamera(
            CameraUpdateFactory.newCameraPosition(to.toPosition()),
            (durationSeconds * 1000).toInt(),
            object : MapLibreMap.CancelableCallback {
                override fun onCancel() { onFinish?.invoke(false) }
                override fun onFinish() { onFinish?.invoke(true) }
            },
        )
    }

    fun cancelFlight() {
        map?.cancelTransitions()
    }

    fun zoomBy(delta: Double) {
        currentCamera()?.let { fly(it.copy(zoom = it.zoom + delta), 0.3) }
    }

    fun resetNorth() {
        currentCamera()?.let { fly(it.copy(bearing = 0.0), 0.5) }
    }

    /** Between straight down and a tilted view (radians). */
    fun toggleTilt(tilted: Double = 1.0) {
        currentCamera()?.let { fly(it.copy(pitch = if (it.pitch > 0.1) 0.0 else tilted), 0.6) }
    }
}

/** Fills the shared style template with a palette (Android drops globe, sky and terrain). */
fun buildCOETMapStyle(context: Context, palette: COETMapPalette): String {
    val template = context.assets.open("style.template.json").bufferedReader().use { it.readText() }
    val sources = JSONObject(context.assets.open("sources.json").bufferedReader().use { it.readText() })
    val values = palette.byRole().mapValues { it.value.css() } + mapOf(
        "tiles" to sources.getString("tiles"),
        "glyphs" to sources.getString("glyphs"),
        "terrain" to sources.getString("terrain"),
    )
    val filled = Regex("\\{\\{(\\w+)\\}\\}").replace(template) { m ->
        values[m.groupValues[1]] ?: error("COETMap: no value for {{${m.groupValues[1]}}}")
    }
    return JSONObject(filled).apply {
        remove("projection")
        remove("sky")
        remove("terrain")
        getJSONObject("sources").remove("terrain")
    }.toString()
}

/**
 * The map. Gestures: drag to pan, pinch to zoom, twist to rotate, two-finger drag to tilt.
 *
 * @param camera where the camera starts
 * @param palette one color per role, from the app's tokens
 * @param marker draws one marker; its bottom centre stands on the marker's coordinate
 */
@Composable
fun COETMap(
    camera: COETMapCamera,
    palette: COETMapPalette,
    modifier: Modifier = Modifier,
    controller: COETMapController? = null,
    markers: List<COETMapMarker> = emptyList(),
    overlays: List<COETMapOverlay> = emptyList(),
    minZoom: Double = 0.0,
    maxZoom: Double = 20.0,
    maxPitch: Double = 1.3,
    onCameraChange: ((COETMapCamera) -> Unit)? = null,
    marker: @Composable (COETMapMarker) -> Unit = {},
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var style by remember { mutableStateOf<Style?>(null) }
    var frame by remember { mutableIntStateOf(0) } // bumps on every camera move
    val mapView = remember {
        MapLibre.getInstance(context)
        MapView(context).also { it.onCreate(null) }
    }

    DisposableEffect(lifecycle, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            controller?.map = null
            mapView.onDestroy()
        }
    }

    LaunchedEffect(mapView) {
        mapView.getMapAsync { m ->
            m.cameraPosition = camera.toPosition()
            m.setMinZoomPreference(minZoom)
            m.setMaxZoomPreference(maxZoom)
            m.setMaxPitchPreference(maxPitch * DEG)
            m.addOnCameraMoveListener {
                frame++
                onCameraChange?.invoke(COETMapCamera.from(m.cameraPosition))
            }
            controller?.map = m
            map = m
        }
    }

    // (Re)style when the palette changes, e.g. on a light/dark switch.
    LaunchedEffect(map, palette) {
        val m = map ?: return@LaunchedEffect
        m.setStyle(Style.Builder().fromJson(buildCOETMapStyle(context, palette))) { s -> style = s }
    }

    LaunchedEffect(style, overlays) {
        val s = style ?: return@LaunchedEffect
        s.layers.filter { it.id.startsWith(OVERLAY_PREFIX) }.forEach { s.removeLayer(it) }
        s.sources.filter { it.id.startsWith(OVERLAY_PREFIX) }.forEach { s.removeSource(it) }
        for (ov in overlays) {
            val id = OVERLAY_PREFIX + ov.id
            if (ov.type == COETMapOverlay.Type.Image) {
                val bitmap = ov.image ?: continue
                if (ov.corners.size != 4) continue
                val (tl, tr, br, bl) = ov.corners.map { LatLng(it.first, it.second) }
                s.addSource(ImageSource(id, LatLngQuad(tl, tr, br, bl), bitmap))
                val raster = RasterLayer(id, id).withProperties(
                    PropertyFactory.rasterOpacity(ov.opacity),
                    PropertyFactory.rasterFadeDuration(0f),
                    PropertyFactory.rasterResampling("linear"),
                )
                val under = when (ov.beneath) {
                    COETMapOverlay.Beneath.Roads -> "road-casing"
                    COETMapOverlay.Beneath.Buildings -> "building-3d"
                    null -> "label-road"
                }
                if (s.getLayer(under) != null) s.addLayerBelow(raster, under) else s.addLayer(raster)
                continue
            }
            s.addSource(GeoJsonSource(id, ov.geoJson))
            val color = Expression.toColor(Expression.coalesce(Expression.get("color"), Expression.literal(palette.roadMajor.css())))
            val layer: Layer = when (ov.type) {
                COETMapOverlay.Type.Extrusion -> FillExtrusionLayer(id, id).withProperties(
                    PropertyFactory.fillExtrusionColor(color),
                    PropertyFactory.fillExtrusionHeight(Expression.coalesce(Expression.get("height"), Expression.literal(20))),
                    PropertyFactory.fillExtrusionBase(Expression.coalesce(Expression.get("base"), Expression.literal(0))),
                    PropertyFactory.fillExtrusionOpacity(ov.opacity),
                    PropertyFactory.fillExtrusionVerticalGradient(true),
                )
                COETMapOverlay.Type.Fill -> FillLayer(id, id).withProperties(
                    PropertyFactory.fillColor(color),
                    PropertyFactory.fillOpacity(ov.opacity),
                )
                COETMapOverlay.Type.Line -> LineLayer(id, id).withProperties(
                    PropertyFactory.lineColor(color),
                    PropertyFactory.lineWidth(Expression.coalesce(Expression.get("width"), Expression.literal(3))),
                    PropertyFactory.lineOpacity(ov.opacity),
                )
                COETMapOverlay.Type.Circle -> CircleLayer(id, id).withProperties(
                    PropertyFactory.circleColor(color),
                    PropertyFactory.circleRadius(Expression.coalesce(Expression.get("radius"), Expression.literal(5))),
                    PropertyFactory.circleOpacity(ov.opacity),
                )
                COETMapOverlay.Type.Image -> continue
            }
            if (s.getLayer("label-road") != null) s.addLayerBelow(layer, "label-road") else s.addLayer(layer)
        }
    }

    Box(modifier) {
        AndroidView(factory = { mapView }, modifier = Modifier.matchParentSize())
        val m = map
        if (m != null) {
            @Suppress("UNUSED_EXPRESSION") frame // re-place markers on every camera move
            for (mk in markers) {
                val p = m.projection.toScreenLocation(LatLng(mk.latitude, mk.longitude))
                Box(
                    Modifier.layout { measurable, constraints ->
                        val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
                        layout(0, 0) {
                            placeable.place(
                                (p.x - placeable.width / 2f).roundToInt(),
                                (p.y - placeable.height).roundToInt(),
                            )
                        }
                    },
                ) { marker(mk) }
            }
        }
    }
}
