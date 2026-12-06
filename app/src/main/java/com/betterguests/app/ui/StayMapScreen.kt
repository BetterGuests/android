package com.betterguests.app.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.betterguests.app.R
import com.betterguests.app.data.LatLon
import com.betterguests.app.data.NearbyPlace
import com.betterguests.app.data.Stay
import com.betterguests.app.data.appleMapsUrl
import com.betterguests.app.data.formatMiles
import com.betterguests.app.data.formatMinutes
import com.betterguests.app.data.googleMapsUrl
import com.betterguests.app.data.routeGeoJson
import com.betterguests.app.data.routeMidpoint
import com.betterguests.ui.BG
import com.betterguests.ui.BGTheme
import com.betterguests.ui.BGLightColors
import com.betterguests.ui.BGBrandLoader
import com.betterguests.ui.BGCloseButton
import com.betterguests.ui.BGCloseSize
import com.betterguests.ui.BGGlyph
import com.betterguests.ui.BGIcon
import com.betterguests.ui.BGRadius
import com.betterguests.ui.BGSkeleton
import com.coet.map.COETMap
import com.coet.map.COETMapCamera
import com.coet.map.COETMapController
import com.coet.map.COETMapMarker
import com.coet.map.COETMapOverlay

private const val MINIMUM_ZOOM = 9.0
private const val MAXIMUM_ZOOM = 18.0
private const val PLACE_ZOOM = 16.0
private const val HOUSE_MARKER = "house"
private const val DRIVE_MARKER = "drive"
private const val PLACE_MARKER = "place:"
private const val ROUTE_COLOR = "#2f6fed"
private const val ROUTE_WIDTH = 5
private val routeTint = Color(0xFF2F6FED)
private val routeMargin = 56.dp

@Composable
fun StayMapScreen(
    stayModel: LoadViewModel<Stay?>,
    nearby: NearbyViewModel,
    onBack: () -> Unit,
    onNotice: (String) -> Unit,
) {
    val load by stayModel.state.collectAsStateWithLifecycle()
    val stay = (load as? Load.Ready)?.value
    val origin = stay?.spot
    Box(Modifier.fillMaxSize().background(BG.colors.ground)) {
        when {
            load == Load.Loading -> BGBrandLoader(Modifier.fillMaxSize())
            load == Load.Failed -> EmptyState(
                R.drawable.empty_lantern,
                "This stay didn't load",
                modifier = Modifier.fillMaxSize(),
                actionLabel = "Try again",
                onAction = stayModel::refresh,
            )
            stay == null || origin == null -> EmptyState(
                R.drawable.empty_compass,
                "Stay not found",
                modifier = Modifier.fillMaxSize(),
                actionLabel = "Go back",
                onAction = onBack,
            )
            else -> NearbyMap(stay, origin, nearby, onBack, onNotice)
        }
        if (load == Load.Failed) {
            MapPill("Back to stay", onBack, Modifier.statusBarsPadding().padding(16.dp))
        }
    }
}

@Composable
private fun NearbyMap(
    stay: Stay,
    origin: LatLon,
    model: NearbyViewModel,
    onBack: () -> Unit,
    onNotice: (String) -> Unit,
) {
    val search by model.search.collectAsStateWithLifecycle()
    val controller = remember { COETMapController() }
    var ready by remember { mutableStateOf(false) }
    var barHeight by remember { mutableIntStateOf(0) }
    var sheetHeight by remember { mutableIntStateOf(0) }
    val focus = LocalFocusManager.current
    val home = COETMapCamera(origin.latitude, origin.longitude, STAY_ZOOM, pitch = STAY_PITCH)

    BackHandler(search.showsList || search.selected != null) {
        if (search.selected != null) model.searchAgain() else model.clear()
    }

    val margin = with(LocalDensity.current) { routeMargin.roundToPx() }
    val route = search.route
    LaunchedEffect(ready, route) {
        if (ready && route != null) {
            controller.fit(
                route.points.map { it.latitude to it.longitude },
                intArrayOf(margin, barHeight + margin, margin, sheetHeight + margin / 2),
                PLACE_ZOOM,
            )
        }
    }

    val driveSeconds = route?.durationSeconds
    val driveAt = if (route != null && driveSeconds != null) routeMidpoint(route.points) else null
    val markers = buildList {
        add(COETMapMarker(HOUSE_MARKER, origin.latitude, origin.longitude, centered = true))
        search.pins.forEach {
            add(COETMapMarker(PLACE_MARKER + it.id, it.at.latitude, it.at.longitude))
        }
        if (driveAt != null) add(COETMapMarker(DRIVE_MARKER, driveAt.latitude, driveAt.longitude))
    }
    val overlays = remember(route) {
        route?.let {
            listOf(
                COETMapOverlay(
                    "route",
                    COETMapOverlay.Type.Line,
                    routeGeoJson(it.points, ROUTE_COLOR, ROUTE_WIDTH),
                ),
            )
        }.orEmpty()
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val listLimit = maxHeight * 0.4f
        COETMap(
            camera = home,
            palette = mapPalette(),
            modifier = Modifier.fillMaxSize().semantics { contentDescription = "Map around ${stay.title}" },
            controller = controller,
            markers = markers,
            overlays = overlays,
            minZoom = MINIMUM_ZOOM,
            maxZoom = MAXIMUM_ZOOM,
            ornamentInsetPx = sheetHeight,
            onReady = { ready = true },
        ) { marker ->
            when {
                marker.id == HOUSE_MARKER -> HousePin(stay.title)
                marker.id == DRIVE_MARKER && driveSeconds != null -> DriveTime(formatMinutes(driveSeconds))
                else -> search.pins.firstOrNull { PLACE_MARKER + it.id == marker.id }?.let { place ->
                    PlacePin(place.name, place.id == search.selected?.id) {
                        focus.clearFocus()
                        model.choose(place, origin)
                    }
                }
            }
        }

        Row(
            Modifier
                .fillMaxWidth()
                .onSizeChanged { barHeight = it.height }
                .statusBarsPadding()
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MapPill("Back to stay", onBack, glyph = BGGlyph.Back)
            Box(Modifier.weight(1f))
            MapPill("3D", { controller.toggleTilt() })
            MapPill("Recenter", {
                model.clearRoute()
                controller.fly(home, durationSeconds = 1.2)
            })
        }

        val shape = RoundedCornerShape(topStart = BGRadius.sheet, topEnd = BGRadius.sheet)
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .onSizeChanged { sheetHeight = it.height }
                .shadow(16.dp, shape)
                .background(BG.colors.card, shape)
                .navigationBarsPadding()
                .imePadding()
                .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(Modifier.align(Alignment.CenterHorizontally)) { SheetPill() }
            val selected = search.selected
            if (selected != null && !search.showsList) {
                SelectedPlace(stay, origin, selected, model::searchAgain, onNotice)
            } else {
                if (search.showsList) {
                    Results(search.results, search.selected, Modifier.heightIn(max = listLimit)) {
                        focus.clearFocus()
                        model.choose(it, origin)
                    }
                }
                SearchField(
                    search.text,
                    "Search near ${stay.title}",
                    onChange = { model.type(it, origin) },
                    onSubmit = {
                        focus.clearFocus()
                        model.submit(origin)
                    },
                    onClear = model::clear,
                )
            }
            Text("Places by Geoapify and OpenStreetMap", style = type(11.sp, BG.colors.ink3))
        }
    }
}

@Composable
private fun SearchField(
    value: String,
    placeholder: String,
    onChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onClear: () -> Unit,
) {
    val fill = if (BG.colors.isDark) BGLightColors.card else BG.colors.sunken
    BGTheme(darkTheme = false, fonts = BG.fonts) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(52.dp)
                .background(fill, CircleShape)
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BGIcon(BGGlyph.Search, size = 18.dp, color = BG.colors.ink2)
            BasicTextField(
                value,
                onChange,
                modifier = Modifier.weight(1f).semantics { contentDescription = placeholder },
                textStyle = type(16.sp),
                singleLine = true,
                cursorBrush = SolidColor(BG.colors.ink),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
                decorationBox = { field ->
                    if (value.isEmpty()) {
                        Text(
                            placeholder,
                            style = type(16.sp, BG.colors.ink2),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    field()
                },
            )
            if (value.isNotEmpty()) BGCloseButton(onClear, label = "Clear search", size = BGCloseSize.Sm)
        }
    }
}

@Composable
private fun Results(
    load: Load<List<NearbyPlace>>?,
    selected: NearbyPlace?,
    modifier: Modifier,
    onChoose: (NearbyPlace) -> Unit,
) {
    Column(modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        when (load) {
            null, Load.Loading -> repeat(3) {
                Column(Modifier.padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    BGSkeleton(Modifier.fillMaxWidth(0.62f).height(12.dp))
                    BGSkeleton(Modifier.fillMaxWidth(0.4f).height(12.dp))
                }
            }
            Load.Failed -> ListingNote(
                "Search unavailable. Try again.",
                Modifier.padding(vertical = 16.dp),
            )
            is Load.Ready -> if (load.value.isEmpty()) {
                ListingNote("No results", Modifier.padding(vertical = 16.dp))
            } else {
                load.value.forEach { place ->
                    val tint = if (place.id == selected?.id) BG.colors.sunken else Color.Transparent
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(BGRadius.input))
                            .background(tint)
                            .clickable(role = Role.Button) { onChoose(place) }
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                place.name,
                                style = type(15.sp, weight = FontWeight.Medium),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (place.detail.isNotEmpty()) {
                                Text(
                                    place.detail,
                                    style = type(13.sp, BG.colors.ink2),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Text(formatMiles(place.distanceKm), style = type(13.sp, BG.colors.ink2))
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectedPlace(
    stay: Stay,
    origin: LatLon,
    place: NearbyPlace,
    onClose: () -> Unit,
    onNotice: (String) -> Unit,
) {
    val uri = LocalUriHandler.current
    val open = { url: String ->
        runCatching { uri.openUri(url) }.onFailure { onNotice("No app can open maps.") }
        Unit
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(place.name, style = type(16.sp, weight = FontWeight.SemiBold))
            ListingNote("${formatMiles(place.distanceKm)} from ${stay.title}")
        }
        BGCloseButton(onClose, label = "Back to search")
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        MapsLink("Apple Maps", R.drawable.maps_apple, Modifier.weight(1f)) { open(appleMapsUrl(origin, place.at)) }
        MapsLink("Google Maps", R.drawable.maps_google, Modifier.weight(1f)) {
            open(googleMapsUrl(origin, place.at))
        }
    }
}

@Composable
private fun MapsLink(label: String, @DrawableRes art: Int, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier
            .height(48.dp)
            .clip(CircleShape)
            .background(BG.colors.sunken)
            .clickable(role = Role.Button, onClick = onClick),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(painterResource(art), contentDescription = null, modifier = Modifier.size(24.dp))
        Text(label, style = type(14.sp, weight = FontWeight.Medium), maxLines = 1)
    }
}

@Composable
private fun DriveTime(label: String) {
    Text(
        label,
        style = type(13.sp, Color.White, FontWeight.SemiBold),
        modifier = Modifier
            .shadow(6.dp, CircleShape)
            .background(routeTint, CircleShape)
            .padding(horizontal = 10.dp, vertical = 5.dp),
    )
}
