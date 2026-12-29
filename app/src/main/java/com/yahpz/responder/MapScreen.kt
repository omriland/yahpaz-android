package com.yahpz.responder

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.LatLngBounds
import com.google.android.gms.maps.model.MapStyleOptions
import com.google.android.libraries.places.api.Places
import com.google.android.libraries.places.api.model.AutocompleteSessionToken
import com.google.android.libraries.places.api.model.Place
import com.google.android.libraries.places.api.net.FetchPlaceRequest
import com.google.android.libraries.places.api.net.FindAutocompletePredictionsRequest
import com.google.maps.android.compose.CameraMoveStartedReason
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapEffect
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.MarkerInfoWindow
import com.google.maps.android.compose.MarkerState
import com.google.maps.android.compose.rememberCameraPositionState
import com.google.maps.android.data.geojson.GeoJsonLayer
import com.yahpz.domain.ISRAEL_MAP_LAT
import com.yahpz.domain.ISRAEL_MAP_LNG
import com.yahpz.domain.ISRAEL_MAP_ZOOM
import com.yahpz.domain.ISRAEL_VIEW_BBOX
import com.yahpz.domain.LIVE_MAP_POLL_MS
import com.yahpz.domain.LatLngBbox
import com.yahpz.domain.LiveMapPin
import com.yahpz.domain.MAP_ADDRESS_LOAD_FAILED
import com.yahpz.domain.MAP_LAYERS_TITLE
import com.yahpz.domain.MAP_LAYER_MILE_POSTS
import com.yahpz.domain.MAP_LAYER_POLICE
import com.yahpz.domain.MAP_LEGEND_LIVE
import com.yahpz.domain.MAP_LEGEND_UNAVAILABLE
import com.yahpz.domain.MAP_LOAD_FAILED
import com.yahpz.domain.MAP_CREDIT_LINK
import com.yahpz.domain.MAP_CREDIT_URL
import com.yahpz.domain.MAP_FIX_LINK
import com.yahpz.domain.MAP_FIX_URL
import com.yahpz.domain.MAP_NEARBY_EMPTY
import com.yahpz.domain.MAP_NEARBY_TITLE
import com.yahpz.domain.MAP_ROAD_KM_CREDIT
import com.yahpz.domain.MAP_ROAD_KM_FAILED
import com.yahpz.domain.MAP_ROAD_KM_LOADING
import com.yahpz.domain.MAP_ROAD_KM_READY
import com.yahpz.domain.MAP_SEARCH_PLACEHOLDER
import com.yahpz.domain.MAP_TITLE
import com.yahpz.domain.MAP_UNAVAILABLE_TITLE
import com.yahpz.domain.MapPin
import com.yahpz.domain.MapPoint
import com.yahpz.domain.MapUserPinTone
import com.yahpz.domain.MilePost
import com.yahpz.domain.NearbyResponder
import com.yahpz.domain.OpsMapLayers
import com.yahpz.domain.SEARCH_VIEW_RADIUS_KM
import com.yahpz.domain.VOLUNTEER_STATUS_LABELS
import com.yahpz.domain.VolunteerStatus
import com.yahpz.domain.catalogViewForViewport
import com.yahpz.domain.defaultOpsMapLayers
import com.yahpz.domain.freshLivePins
import com.yahpz.domain.managesUnit
import com.yahpz.domain.mapBoundsForRadiusKm
import com.yahpz.domain.mapResponderPinLabel
import com.yahpz.domain.mapUserPinChrome
import com.yahpz.domain.milePostTooltip
import com.yahpz.domain.milePostsInView
import com.yahpz.domain.nearbyDistanceLabel
import com.yahpz.domain.nearbyResponders
import com.yahpz.domain.pointsToMeasure
import com.yahpz.domain.padBbox
import com.yahpz.domain.pointInBbox
import com.yahpz.domain.shouldShowMilePosts
import com.yahpz.domain.zoomAfterCatalogClusterClick
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.json.JSONObject

/** The website's quiet base: no shops, attractions or transit icons. */
private const val QUIET_MAP_STYLE =
    """[{"featureType":"poi","stylers":[{"visibility":"off"}]},{"featureType":"transit","stylers":[{"visibility":"off"}]}]"""

/** What lies on top of what, from the bottom up. */
private object MapLayerOrder {
    const val KM_POST = 0f
    const val VOLUNTEER = 1f
    /** Above single volunteers, so a neighbour's label never hides the count. */
    const val CLUSTER = 2f
    const val LIVE = 3f
    const val FOCUSED = 4f
    const val SEARCH = 5f
}

@Composable
fun MapScreen(app: AppModel, ui: AppUiState, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val mapsKey = BuildConfig.MAPS_API_KEY
    val manages = managesUnit(ui.roles)

    var pins by remember { mutableStateOf<List<MapPin>>(emptyList()) }
    var livePins by remember { mutableStateOf<List<LiveMapPin>>(emptyList()) }
    var milePosts by remember { mutableStateOf<List<MilePost>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var loadFailed by remember { mutableStateOf(false) }
    var layers by remember { mutableStateOf(defaultOpsMapLayers()) }
    var layersOpen by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var predictions by remember { mutableStateOf<List<PlacePredictionUi>>(emptyList()) }
    var searchOrigin by remember { mutableStateOf<LatLng?>(null) }
    /** Goes up with every pick, so picking the same address again is a new search. */
    var searchNumber by remember { mutableIntStateOf(0) }
    var roadKmAnswer by remember { mutableStateOf<RoadKmAnswer?>(null) }
    var searchLabel by remember { mutableStateOf("") }
    var placesError by remember { mutableStateOf<String?>(null) }
    var sessionToken by remember { mutableStateOf(AutocompleteSessionToken.newInstance()) }
    var zoom by remember { mutableFloatStateOf(ISRAEL_MAP_ZOOM) }
    var bbox by remember { mutableStateOf(ISRAEL_VIEW_BBOX) }
    var focusedUserId by remember { mutableStateOf<String?>(null) }

    val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(
            LatLng(ISRAEL_MAP_LAT, ISRAEL_MAP_LNG),
            ISRAEL_MAP_ZOOM,
        )
    }

    LaunchedEffect(Unit) {
        if (mapsKey.isBlank()) {
            loading = false
            return@LaunchedEffect
        }
        ensurePlacesInitialized(context, mapsKey)
        loading = true
        loadFailed = false
        runCatching {
            pins = YahpazAPI.fetchUnitMapPins()
            milePosts = loadMilePostsAsset(context)
        }.onFailure {
            loadFailed = true
        }
        loading = false
    }

    LaunchedEffect(manages, ui.userId) {
        if (!manages || mapsKey.isBlank()) {
            livePins = emptyList()
            return@LaunchedEffect
        }
        while (true) {
            runCatching {
                livePins = YahpazAPI.fetchLiveMapPins()
            }
            delay(LIVE_MAP_POLL_MS)
        }
    }

    // The list opens with straight lines and re-sorts when the road distances arrive.
    LaunchedEffect(searchNumber, searchOrigin, pins) {
        val origin = searchOrigin ?: return@LaunchedEffect
        val roadKm = withTimeoutOrNull(ROAD_KM_TIMEOUT_MS) {
            YahpazAPI.fetchRoadKm(
                MapPoint(origin.latitude, origin.longitude),
                pointsToMeasure(pins, origin.latitude, origin.longitude),
            ).getOrNull()
        }
        roadKmAnswer = RoadKmAnswer(searchNumber, pins, roadKm)
    }
    // An answer for an earlier search must not show for a moment under the new one.
    val currentAnswer = roadKmAnswer?.takeIf { it.searchNumber == searchNumber && it.pins === pins }
    val roadKmStatus = when {
        currentAnswer == null -> RoadKmStatus.LOADING
        currentAnswer.roadKm == null -> RoadKmStatus.FAILED
        else -> RoadKmStatus.READY
    }
    val nearby = remember(searchOrigin, pins, currentAnswer) {
        searchOrigin?.let { origin ->
            nearbyResponders(pins, origin.latitude, origin.longitude, roadKm = currentAnswer?.roadKm.orEmpty())
        }.orEmpty()
    }
    val focusedRow = nearby.find { it.userId == focusedUserId }
    val focusedPinKey = focusedRow?.let { "${it.userId}:${it.kind}:${it.lat}:${it.lng}" }
    // A road distance can change the address of the chosen volunteer. The map follows, unless a finger moved it.
    LaunchedEffect(focusedPinKey) {
        val row = focusedRow ?: return@LaunchedEffect
        if (cameraPositionState.cameraMoveStartedReason == CameraMoveStartedReason.GESTURE) return@LaunchedEffect
        cameraPositionState.animate(CameraUpdateFactory.newLatLngZoom(LatLng(row.lat, row.lng), 14f))
    }

    LaunchedEffect(searchQuery) {
        placesError = null
        if (searchQuery.isBlank()) {
            predictions = emptyList()
            searchOrigin = null
            return@LaunchedEffect
        }
        // Picking an address writes it in the field. That is not typing, so the suggestions stay closed.
        fun isPickedAddress() = searchOrigin != null && searchQuery == searchLabel
        if (isPickedAddress()) {
            predictions = emptyList()
            return@LaunchedEffect
        }
        delay(280)
        if (mapsKey.isBlank()) return@LaunchedEffect
        ensurePlacesInitialized(context, mapsKey)
        val client = Places.createClient(context)
        val request = FindAutocompletePredictionsRequest.builder()
            .setQuery(searchQuery)
            .setCountries(listOf("IL"))
            .setSessionToken(sessionToken)
            .build()
        runCatching {
            val response = client.findAutocompletePredictions(request).await()
            if (isPickedAddress()) return@LaunchedEffect
            predictions = response.autocompletePredictions.map {
                PlacePredictionUi(it.placeId, it.getPrimaryText(null).toString(), it.getFullText(null).toString())
            }
        }.onFailure {
            predictions = emptyList()
        }
    }

    if (mapsKey.isBlank()) {
        Column(Modifier.fillMaxSize().background(FieldTheme.page)) {
            ScreenBar(MAP_TITLE, onBack = onBack)
            EmptyState(title = MAP_UNAVAILABLE_TITLE, modifier = Modifier.padding(16.dp))
        }
        return
    }

    fun openPrediction(prediction: PlacePredictionUi) {
        placesError = null
        scope.launch {
            val place = fetchPlaceLatLng(context, prediction.placeId)
            if (place == null) {
                placesError = MAP_ADDRESS_LOAD_FAILED
                return@launch
            }
            searchQuery = prediction.primary
            predictions = emptyList()
            searchLabel = prediction.primary
            searchOrigin = place
            searchNumber += 1
            focusedUserId = null
            sessionToken = AutocompleteSessionToken.newInstance()
            val bounds = mapBoundsForRadiusKm(
                place.latitude,
                place.longitude,
                SEARCH_VIEW_RADIUS_KM,
            )
            cameraPositionState.animate(
                CameraUpdateFactory.newLatLngBounds(
                    LatLngBounds(
                        LatLng(bounds.south, bounds.west),
                        LatLng(bounds.north, bounds.east),
                    ),
                    80,
                ),
            )
        }
    }

    // Clipped, so the nearby list casts no shadow on the strip under the map.
    Box(Modifier.fillMaxSize().clipToBounds().background(FieldTheme.page)) {
            when {
                loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = FieldTheme.accent)
                }
                loadFailed && pins.isEmpty() -> EmptyState(
                    title = MAP_LOAD_FAILED,
                    actionTitle = "ניסיון נוסף",
                    onAction = {
                        scope.launch {
                            loading = true
                            loadFailed = false
                            runCatching { pins = YahpazAPI.fetchUnitMapPins() }
                                .onFailure { loadFailed = true }
                            loading = false
                        }
                    },
                )
                else -> {
                    val nowMs = System.currentTimeMillis()
                    val liveFresh = freshLivePins(livePins, nowMs)
                        .filter { pointInBbox(it.lat, it.lng, padBbox(bbox)) }
                    val (clusters, catalogPoints) = catalogViewForViewport(pins, bbox, zoom)
                    val mileInView = milePostsInView(milePosts, bbox)
                    val showMiles = shouldShowMilePosts(layers.milePosts, zoom, mileInView.size)

                    GoogleMap(
                        modifier = Modifier.fillMaxSize(),
                        cameraPositionState = cameraPositionState,
                        properties = remember {
                            MapProperties(isMyLocationEnabled = false, mapStyleOptions = MapStyleOptions(QUIET_MAP_STYLE))
                        },
                        uiSettings = MapUiSettings(
                            zoomControlsEnabled = false,
                            mapToolbarEnabled = false,
                            compassEnabled = true,
                        ),
                        onMapLoaded = {
                            val position = cameraPositionState.position
                            zoom = position.zoom
                            cameraPositionState.projection?.visibleRegion?.latLngBounds?.let { bounds ->
                                bbox = LatLngBbox(
                                    south = bounds.southwest.latitude,
                                    west = bounds.southwest.longitude,
                                    north = bounds.northeast.latitude,
                                    east = bounds.northeast.longitude,
                                )
                            }
                        },
                    ) {
                        LaunchedEffect(cameraPositionState.isMoving) {
                            if (!cameraPositionState.isMoving) {
                                zoom = cameraPositionState.position.zoom
                                cameraPositionState.projection?.visibleRegion?.latLngBounds?.let { bounds ->
                                    bbox = LatLngBbox(
                                        south = bounds.southwest.latitude,
                                        west = bounds.southwest.longitude,
                                        north = bounds.northeast.latitude,
                                        east = bounds.northeast.longitude,
                                    )
                                }
                            }
                        }

                        PoliceGeoJsonEffect(enabled = layers.policeStations)

                        catalogPoints.forEach { pin ->
                            val chrome = mapUserPinChrome(pin)
                            val look = mapPinLook(chrome.tone, chrome.unavailable)
                            val key = "${pin.userId}:${pin.kind}:${pin.lat}:${pin.lng}"
                            val icon = MapPinBitmaps.volunteer(context, look, mapResponderPinLabel(pin.callsign, pin.fullName))
                            MarkerInfoWindow(
                                state = MarkerState(position = LatLng(pin.lat, pin.lng)),
                                icon = icon.descriptor,
                                anchor = icon.anchor,
                                zIndex = if (focusedPinKey == key) MapLayerOrder.FOCUSED else MapLayerOrder.VOLUNTEER,
                            ) {
                                MapPinTip(pin.label, chrome.tooltip, look.ink)
                            }
                        }
                        clusters.forEach { cluster ->
                            val icon = MapPinBitmaps.cluster(context, cluster.count)
                            Marker(
                                state = MarkerState(position = LatLng(cluster.lat, cluster.lng)),
                                title = cluster.count.toString(),
                                icon = icon.descriptor,
                                anchor = icon.anchor,
                                zIndex = MapLayerOrder.CLUSTER,
                                onClick = {
                                    scope.launch {
                                        cameraPositionState.animate(
                                            CameraUpdateFactory.newLatLngZoom(
                                                LatLng(cluster.lat, cluster.lng),
                                                zoomAfterCatalogClusterClick(zoom),
                                            ),
                                        )
                                    }
                                    true
                                },
                            )
                        }
                        searchOrigin?.let { origin ->
                            val icon = MapPinBitmaps.search(context, searchLabel)
                            Marker(
                                state = MarkerState(position = origin),
                                title = searchLabel,
                                icon = icon.descriptor,
                                anchor = icon.anchor,
                                zIndex = MapLayerOrder.SEARCH,
                            )
                        }
                        if (showMiles) {
                            mileInView.forEach { post ->
                                val icon = MapPinBitmaps.kmPost(context, post.km)
                                MarkerInfoWindow(
                                    state = MarkerState(position = LatLng(post.lat, post.lng)),
                                    icon = icon.descriptor,
                                    anchor = icon.anchor,
                                    zIndex = MapLayerOrder.KM_POST,
                                ) {
                                    MapPinTip(milePostTooltip(post), null, FieldTheme.accent)
                                }
                            }
                        }
                        liveFresh.forEach { pin ->
                            val icon = MapPinBitmaps.live(context, pin.label)
                            MarkerInfoWindow(
                                state = MarkerState(position = LatLng(pin.lat, pin.lng)),
                                icon = icon.descriptor,
                                anchor = icon.anchor,
                                zIndex = MapLayerOrder.LIVE,
                            ) {
                                MapPinTip(pin.label, pin.tooltip, MapPinLook.LIVE.ink)
                            }
                        }
                    }
                }
            }
        MapSearch(
            query = searchQuery,
            onQuery = { searchQuery = it },
            predictions = predictions,
            onPrediction = ::openPrediction,
            error = placesError,
            showLegend = searchOrigin == null && predictions.isEmpty(),
            showsLive = manages,
            onLayers = { layersOpen = true },
            onBack = onBack,
            modifier = Modifier.align(Alignment.TopCenter).widthIn(max = 560.dp),
        )
        if (searchOrigin != null) {
            NearbyPanel(
                modifier = Modifier.align(Alignment.BottomCenter).widthIn(max = 560.dp),
                nearby = nearby,
                searchNumber = searchNumber,
                roadKmStatus = roadKmStatus,
                onFocus = { row ->
                    focusedUserId = row.userId
                    scope.launch {
                        cameraPositionState.animate(
                            CameraUpdateFactory.newLatLngZoom(LatLng(row.lat, row.lng), 14f),
                        )
                    }
                },
                onClear = {
                    searchQuery = ""
                    searchOrigin = null
                    focusedUserId = null
                },
            )
        }
    }
    if (layersOpen) LayersSheet(layers, onChange = { layers = it }, onClose = { layersOpen = false })
}

/** Border lines only, so the station areas never tint the map. */
private const val POLICE_LINE_COLOR = 0xD91D4E89.toInt()
private const val POLICE_LINE_WIDTH_DP = 1.25f

@Composable
private fun PoliceGeoJsonEffect(enabled: Boolean) {
    val context = LocalContext.current
    var layer by remember { mutableStateOf<GeoJsonLayer?>(null) }
    MapEffect(enabled) { map ->
        layer?.removeLayerFromMap()
        layer = null
        if (!enabled) return@MapEffect
        runCatching {
            val json = context.assets.open("map/police-station-boundaries.geojson").bufferedReader().use { it.readText() }
            val geo = GeoJsonLayer(map, JSONObject(json))
            geo.defaultPolygonStyle.apply {
                strokeColor = POLICE_LINE_COLOR
                strokeWidth = POLICE_LINE_WIDTH_DP * context.resources.displayMetrics.density
                fillColor = android.graphics.Color.TRANSPARENT
            }
            geo.addLayerToMap()
            layer = geo
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            layer?.removeLayerFromMap()
            layer = null
        }
    }
}

/** The search and its answers, floating over the map. */
@Composable
internal fun MapSearch(
    query: String,
    onQuery: (String) -> Unit,
    predictions: List<PlacePredictionUi>,
    onPrediction: (PlacePredictionUi) -> Unit,
    error: String?,
    showLegend: Boolean,
    showsLive: Boolean,
    onLayers: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val focusManager = LocalFocusManager.current
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FloatingIcon(YzIcons.Back, BACK_LABEL, onBack)
            SearchField(query, onQuery, MAP_SEARCH_PLACEHOLDER, Modifier.weight(1f).shadow(4.dp, CircleShape))
            FloatingIcon(YzIcons.Layers, MAP_LAYERS_TITLE, onLayers)
        }
        error?.let { NoteBox(it, tone = NoteTone.WARN) }
        if (predictions.isNotEmpty()) {
            Surface(shape = RoundedCornerShape(16.dp), color = FieldTheme.raised, shadowElevation = 4.dp) {
                Column(Modifier.padding(horizontal = 12.dp)) {
                    predictions.take(6).forEachIndexed { index, prediction ->
                        if (index > 0) RowDivider()
                        RecordRow(
                            title = prediction.primary,
                            meta = prediction.full,
                            onClick = {
                                // Closes the keyboard, which would cover the address on the map.
                                focusManager.clearFocus()
                                onPrediction(prediction)
                            },
                        )
                    }
                }
            }
        }
        if (showLegend) MapLegendCard(showsLive, Modifier.align(Alignment.End))
    }
}

@Composable
private fun FloatingIcon(icon: ImageVector, label: String, onClick: () -> Unit) {
    Surface(shape = CircleShape, color = FieldTheme.raised, shadowElevation = 4.dp) {
        YzIconButton(icon, label, onClick = onClick)
    }
}

/** [showsLive]: only a shift lead or a manager gets the volunteers on the way. */
@Composable
internal fun MapLegendCard(showsLive: Boolean, modifier: Modifier = Modifier) {
    Surface(modifier, shape = RoundedCornerShape(12.dp), color = FieldTheme.raised, shadowElevation = 2.dp) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            LegendRow(MapPinLook.VOLUNTEER, VOLUNTEER_STATUS_LABELS.getValue(VolunteerStatus.ACTIVE_VOLUNTEER))
            LegendRow(MapPinLook.VEHICLE_TRAINING, VOLUNTEER_STATUS_LABELS.getValue(VolunteerStatus.PERSONAL_VEHICLE_TRAINING))
            LegendRow(MapPinLook.PHONE_TRAINING, VOLUNTEER_STATUS_LABELS.getValue(VolunteerStatus.PHONE_TRAINING))
            LegendRow(mapPinLook(MapUserPinTone.VOLUNTEER, unavailable = true), MAP_LEGEND_UNAVAILABLE)
            if (showsLive) LegendRow(MapPinLook.LIVE, MAP_LEGEND_LIVE)
        }
    }
}

@Composable
private fun LegendRow(look: MapPinLook, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        MapPinLegendChip(look)
        Text(label, style = TypeScale.micro, color = FieldTheme.textSecondary, maxLines = 1)
    }
}

/** What a tap on a pin opens: a small note framed in the pin's own colour. */
@Composable
internal fun MapPinTip(title: String, detail: String?, frame: Color) {
    Surface(shape = RoundedCornerShape(4.dp), color = FieldTheme.raised, border = BorderStroke(1.dp, frame)) {
        Column(Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
            Text(title, style = TypeScale.micro, color = FieldTheme.textPrimary)
            detail?.let { Text(it, style = TypeScale.micro, color = FieldTheme.textSecondary) }
        }
    }
}

@Composable
private fun LayersSheet(layers: OpsMapLayers, onChange: (OpsMapLayers) -> Unit, onClose: () -> Unit) {
    AdaptiveBottomSheet(onDismissRequest = onClose) {
        SheetBody(MAP_LAYERS_TITLE) {
            RecordGroup {
                SwitchRow(MAP_LAYER_POLICE, layers.policeStations, { onChange(layers.copy(policeStations = it)) })
                SwitchRow(MAP_LAYER_MILE_POSTS, layers.milePosts, { onChange(layers.copy(milePosts = it)) })
            }
        }
    }
}

/** Past this the straight lines are more useful than more waiting. */
private const val ROAD_KM_TIMEOUT_MS = 6000L

internal enum class RoadKmStatus { LOADING, READY, FAILED }

/** What came back for one search. [roadKm] is null when the distances could not be read. */
private class RoadKmAnswer(val searchNumber: Int, val pins: List<MapPin>, val roadKm: Map<MapPoint, Double>?)

@Composable
internal fun NearbyPanel(
    nearby: List<NearbyResponder>,
    searchNumber: Int,
    roadKmStatus: RoadKmStatus,
    onFocus: (NearbyResponder) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth().heightIn(max = 320.dp),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        color = FieldTheme.raised,
        shadowElevation = 8.dp,
    ) {
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            SectionHead(MAP_NEARBY_TITLE, count = nearby.size.takeIf { it > 0 }, actionTitle = "ניקוי", onAction = onClear)
            if (nearby.isEmpty()) {
                SheetEmpty(MAP_NEARBY_EMPTY)
            } else {
                RoadKmStatusLine(roadKmStatus)
                val listState = rememberLazyListState()
                // The list would otherwise follow its old first row and hide closer people above it.
                LaunchedEffect(searchNumber, roadKmStatus) { listState.scrollToItem(0) }
                LazyColumn(state = listState) {
                    itemsIndexed(nearby, key = { _, row -> row.userId }) { index, row ->
                        RecordRow(
                            modifier = Modifier.animateItem(),
                            title = row.fullName,
                            meta = listOfNotNull(
                                nearbyDistanceLabel(row),
                                row.callsign.takeIf { it.isNotBlank() }?.let { "או״ק $it" },
                                row.name,
                                row.formattedAddress,
                            ).filter { it.isNotBlank() }.joinToString(" · "),
                            onClick = { onFocus(row) },
                            leading = { Avatar(row.fullName) },
                        )
                    }
                    if (roadKmStatus == RoadKmStatus.READY) item { RoadKmCredit() }
                }
            }
        }
    }
}

/** One line in every state, so the list under it does not move when the distances arrive. */
@Composable
private fun RoadKmStatusLine(status: RoadKmStatus) {
    Row(
        modifier = Modifier.heightIn(min = 20.dp).semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (status == RoadKmStatus.LOADING) {
            CircularProgressIndicator(Modifier.size(14.dp), color = FieldTheme.accent, strokeWidth = 2.dp)
        }
        val text = when (status) {
            RoadKmStatus.LOADING -> MAP_ROAD_KM_LOADING
            RoadKmStatus.FAILED -> MAP_ROAD_KM_FAILED
            RoadKmStatus.READY -> MAP_ROAD_KM_READY
        }
        Text(text, style = TypeScale.micro, color = FieldTheme.textSecondary, maxLines = 1)
    }
}

/** OpenStreetMap's terms and the routing server's policy ask for the credit and both links. */
@Composable
private fun RoadKmCredit() {
    val text = buildAnnotatedString {
        append("$MAP_ROAD_KM_CREDIT ")
        withLink(noteLink(MAP_CREDIT_URL)) { append(MAP_CREDIT_LINK) }
        append(" · ")
        withLink(noteLink(MAP_FIX_URL)) { append(MAP_FIX_LINK) }
    }
    Text(text, Modifier.padding(vertical = 12.dp), style = TypeScale.micro, color = FieldTheme.textSecondary)
}

private fun noteLink(url: String) =
    LinkAnnotation.Url(url, TextLinkStyles(SpanStyle(textDecoration = TextDecoration.Underline)))

internal data class PlacePredictionUi(
    val placeId: String,
    val primary: String,
    val full: String,
)

private fun ensurePlacesInitialized(context: Context, apiKey: String) {
    if (!Places.isInitialized()) {
        Places.initialize(context.applicationContext, apiKey)
    }
}

private suspend fun fetchPlaceLatLng(context: Context, placeId: String): LatLng? =
    withContext(Dispatchers.IO) {
        runCatching {
            val client = Places.createClient(context)
            val request = FetchPlaceRequest.builder(
                placeId,
                listOf(Place.Field.LAT_LNG),
            ).build()
            val place = client.fetchPlace(request).await().place
            place.latLng
        }.getOrNull()
    }

@Serializable
private data class MilePostJson(
    val road: String,
    val km: Int,
    val lat: Double,
    val lng: Double,
)

private suspend fun loadMilePostsAsset(context: Context): List<MilePost> =
    withContext(Dispatchers.IO) {
        runCatching {
            val raw = context.assets.open("map/mile-posts.json").bufferedReader().use { it.readText() }
            Json { ignoreUnknownKeys = true }
                .decodeFromString<List<MilePostJson>>(raw)
                .map { MilePost(road = it.road.trim(), km = it.km, lat = it.lat, lng = it.lng) }
                .filter { it.road.isNotEmpty() && it.km >= 1 }
        }.getOrElse { emptyList() }
    }
