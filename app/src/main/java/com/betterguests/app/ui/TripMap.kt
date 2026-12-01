package com.betterguests.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.betterguests.app.data.Booking
import com.betterguests.app.data.GeoPoint
import com.betterguests.app.data.formatRange
import com.betterguests.ui.BG
import com.coet.map.COETMap
import com.coet.map.COETMapCamera
import com.coet.map.COETMapController
import com.coet.map.COETMapMarker
import com.coet.map.COETMapPalette
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sinh
import kotlin.math.tan
import kotlinx.coroutines.delay

private const val WORLD_SIZE_AT_ZOOM_ZERO = 512.0
private const val SINGLE_SPOT_ZOOM = 9.0
private const val FIT_MAX_ZOOM = 11.0
private const val SMALLEST_SPAN = 0.000001
private const val FLY_SECONDS = 0.9
private const val MAP_READY_POLL_MS = 50L
private const val PIN_TILT = 8f

private val fitPadding = 56.dp
private val overview = COETMapCamera(latitude = 30.0, longitude = -95.0, zoom = 2.6)
private val pinShape = RoundedCornerShape(12.dp)

private val lightPalette = COETMapPalette(
    sky = Color(0xFFDBE9F6),
    horizon = Color(0xFFEEF3F6),
    land = Color(0xFFF2EFE9),
    residential = Color(0xFFECE8DF),
    park = Color(0xFFC9E6B0),
    water = Color(0xFFA9D3F1),
    waterLabel = Color(0xFF4D7EA8),
    shade = Color(0xFF7A7466),
    paper = Color(0xFFFFFFFF),
    roadMajor = Color(0xFFFBD37C),
    roadMinor = Color(0xFFFFFFFF),
    casing = Color(0xFFD9D2C4),
    boundary = Color(0xFFB9AEBD),
    building = Color(0xFFE3DCCF),
    label = Color(0xFF4A4A4C),
    labelStrong = Color(0xFF1C1C1E),
    halo = Color(0xFFFFFFFF),
)

private val darkPalette = COETMapPalette(
    sky = Color(0xFF0E1A26),
    horizon = Color(0xFF1C1C1E),
    land = Color(0xFF242426),
    residential = Color(0xFF2A2A2D),
    park = Color(0xFF1F3A2A),
    water = Color(0xFF1D3A57),
    waterLabel = Color(0xFF7FA6CC),
    shade = Color(0xFF000000),
    paper = Color(0xFF3A3A3C),
    roadMajor = Color(0xFF7A6A45),
    roadMinor = Color(0xFF3D3D40),
    casing = Color(0xFF1A1A1C),
    boundary = Color(0xFF6C6475),
    building = Color(0xFF313134),
    label = Color(0xFFC7C7CC),
    labelStrong = Color(0xFFF2F2F7),
    halo = Color(0xFF1C1C1E),
)

data class TripSpot(val booking: Booking, val point: GeoPoint, val cover: String?)

data class TripViewport(val width: Dp, val height: Dp, val coveredTop: Dp, val coveredBottom: Dp)

private fun mercatorY(latitude: Double): Double =
    (1 - ln(tan(PI / 4 + Math.toRadians(latitude) / 2)) / PI) / 2

private fun latitudeAt(mercatorY: Double): Double = Math.toDegrees(atan(sinh(PI * (1 - 2 * mercatorY))))

fun frameTrips(spots: List<TripSpot>, viewport: TripViewport): COETMapCamera {
    if (spots.isEmpty()) return overview
    val longitudes = spots.map { it.point.longitude }
    val rows = spots.map { mercatorY(it.point.latitude) }
    val west = longitudes.min()
    val east = longitudes.max()
    val north = rows.min()
    val south = rows.max()
    val visibleHeight = viewport.height - viewport.coveredTop - viewport.coveredBottom
    val roomAcross = (viewport.width - fitPadding * 2).value.coerceAtLeast(1f)
    val roomDown = (visibleHeight - fitPadding * 2).value.coerceAtLeast(1f)
    val across = ((east - west) / 360).coerceAtLeast(SMALLEST_SPAN)
    val down = (south - north).coerceAtLeast(SMALLEST_SPAN)
    val zoom = if (west == east && north == south) {
        SINGLE_SPOT_ZOOM
    } else {
        min(
            log2(roomAcross / (WORLD_SIZE_AT_ZOOM_ZERO * across)),
            log2(roomDown / (WORLD_SIZE_AT_ZOOM_ZERO * down)),
        ).coerceIn(0.0, FIT_MAX_ZOOM)
    }
    val visibleCenter = viewport.coveredTop + visibleHeight / 2
    val shift = (viewport.height / 2 - visibleCenter).value / (WORLD_SIZE_AT_ZOOM_ZERO * 2.0.pow(zoom))
    return COETMapCamera(
        latitude = latitudeAt((north + south) / 2 + shift),
        longitude = (west + east) / 2,
        zoom = zoom,
    )
}

@Composable
fun TripMap(spots: List<TripSpot>, viewport: TripViewport, onOpen: (String) -> Unit) {
    val controller = remember { COETMapController() }
    val framed = frameTrips(spots, viewport)

    suspend fun showAll() {
        while (controller.currentCamera() == null) delay(MAP_READY_POLL_MS)
        controller.fly(framed, FLY_SECONDS)
    }

    LaunchedEffect(framed) {
        if (coroutineContext[MotionDurationScale]?.scaleFactor == 0f) {
            while (controller.currentCamera() == null) delay(MAP_READY_POLL_MS)
            controller.jump(framed)
        } else {
            showAll()
        }
    }

    Box(Modifier.fillMaxSize()) {
        COETMap(
            camera = framed,
            palette = if (isSystemInDarkTheme()) darkPalette else lightPalette,
            modifier = Modifier.fillMaxSize().semantics { contentDescription = "Map of your trips" },
            controller = controller,
            markers = spots.map { COETMapMarker(it.booking.id, it.point.latitude, it.point.longitude) },
        ) { marker ->
            val index = spots.indexOfFirst { it.booking.id == marker.id }
            spots.getOrNull(index)?.let { spot ->
                TripPin(spot, if (index % 2 == 0) -PIN_TILT else PIN_TILT) { onOpen(spot.booking.id) }
            }
        }
        ShowAllButton(
            enabled = spots.isNotEmpty(),
            modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(16.dp),
        ) { controller.fly(framed, FLY_SECONDS) }
    }
}

@Composable
private fun TripPin(spot: TripSpot, tilt: Float, onClick: () -> Unit) {
    val booking = spot.booking
    Box(
        Modifier
            .size(48.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics {
                contentDescription =
                    "Open your ${booking.listingTitle} trip, ${formatRange(booking.startsOn, booking.endsOn)}"
            },
        contentAlignment = Alignment.Center,
    ) {
        RemotePhoto(
            spot.cover,
            Modifier
                .size(44.dp)
                .rotate(tilt)
                .shadow(6.dp, pinShape)
                .clip(pinShape)
                .border(2.5.dp, Color.White, pinShape),
        )
    }
}

@Composable
private fun ShowAllButton(enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val ink = if (enabled) BG.colors.ink else BG.colors.ink3
    Box(
        modifier
            .size(48.dp)
            .shadow(6.dp, CircleShape)
            .clip(CircleShape)
            .background(BG.colors.card)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "Show all trips" },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(22.dp)) {
            val line = 1.8.dp.toPx()
            val reach = size.minDimension / 2
            val ring = reach * 0.7f
            drawCircle(ink, radius = ring, style = Stroke(line))
            listOf(Offset(0f, -1f), Offset(0f, 1f), Offset(-1f, 0f), Offset(1f, 0f)).forEach { way ->
                drawLine(
                    ink,
                    center + Offset(way.x * ring * 0.55f, way.y * ring * 0.55f),
                    center + Offset(way.x * reach, way.y * reach),
                    line,
                )
            }
        }
    }
}
