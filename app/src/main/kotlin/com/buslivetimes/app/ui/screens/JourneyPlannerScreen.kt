package com.buslivetimes.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.buslivetimes.app.data.AppPreferences
import com.buslivetimes.app.data.PlannedJourney
import com.buslivetimes.app.data.SavedTrip
import com.buslivetimes.app.data.StopSearchSuggestion
import com.buslivetimes.app.data.TflTransitClient
import com.buslivetimes.app.ui.components.TransitIcons
import com.buslivetimes.app.ui.main.TransitUiState
import com.buslivetimes.app.ui.theme.TransitTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun JourneyPlannerScreen(
    uiState: TransitUiState,
    modifier: Modifier = Modifier
) {
    val colors = TransitTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var useGpsFrom by remember { mutableStateOf(true) }
    var fromQuery by remember { mutableStateOf("") }
    var toQuery by remember { mutableStateOf("") }
    var selectedFrom by remember { mutableStateOf<StopSearchSuggestion?>(null) }
    var selectedTo by remember { mutableStateOf<StopSearchSuggestion?>(null) }

    var fromSuggestions by remember { mutableStateOf<List<StopSearchSuggestion>>(emptyList()) }
    var toSuggestions by remember { mutableStateOf<List<StopSearchSuggestion>>(emptyList()) }

    var savedTrips by remember { mutableStateOf(AppPreferences.loadSavedTrips(context)) }
    var recentTrips by remember { mutableStateOf(AppPreferences.loadRecentTrips(context)) }

    var isSearching by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var journeys by remember { mutableStateOf<List<PlannedJourney>>(emptyList()) }

    // Debounced TfL autocomplete for "From"
    LaunchedEffect(fromQuery, useGpsFrom) {
        if (useGpsFrom || fromQuery.trim().length < 2 || selectedFrom?.name == fromQuery) {
            fromSuggestions = emptyList()
            return@LaunchedEffect
        }
        delay(280L)
        fromSuggestions = TflTransitClient.searchStopPoints(fromQuery).getOrDefault(emptyList())
    }

    // Debounced TfL autocomplete for "To"
    LaunchedEffect(toQuery) {
        if (toQuery.trim().length < 2 || selectedTo?.name == toQuery) {
            toSuggestions = emptyList()
            return@LaunchedEffect
        }
        delay(280L)
        toSuggestions = TflTransitClient.searchStopPoints(toQuery).getOrDefault(emptyList())
    }

    fun buildCurrentTrip(): SavedTrip? {
        val fromName = if (useGpsFrom) {
            "My GPS"
        } else {
            selectedFrom?.name ?: fromQuery.trim()
        }
        val toName = selectedTo?.name ?: toQuery.trim()
        if (toName.isBlank()) return null
        if (!useGpsFrom && fromName.isBlank()) return null

        val fromParam = when {
            useGpsFrom -> uiState.userGpsLocation?.let { "${it.latitude},${it.longitude}" }.orEmpty()
            selectedFrom != null -> "${selectedFrom!!.latitude},${selectedFrom!!.longitude}"
            else -> fromQuery.trim()
        }
        val toParam = when {
            selectedTo != null -> "${selectedTo!!.latitude},${selectedTo!!.longitude}"
            else -> toQuery.trim()
        }
        val id = "${if (useGpsFrom) "GPS" else fromName.lowercase()}->${toName.lowercase()}"
        return SavedTrip(
            id = id,
            fromName = fromName,
            fromParam = fromParam,
            useGpsFrom = useGpsFrom,
            toName = toName,
            toParam = toParam
        )
    }

    fun isCurrentTripSaved(): Boolean {
        val current = buildCurrentTrip() ?: return false
        return savedTrips.any { it.id == current.id }
    }

    fun toggleSaveCurrentTrip() {
        val current = buildCurrentTrip() ?: run {
            errorMessage = "Enter a destination before saving a trip."
            return
        }
        val updated = if (savedTrips.any { it.id == current.id }) {
            savedTrips.filterNot { it.id == current.id }
        } else {
            listOf(current) + savedTrips
        }
        savedTrips = updated
        AppPreferences.saveTrips(context, updated)
    }

    fun removeSavedTrip(tripId: String) {
        val updated = savedTrips.filterNot { it.id == tripId }
        savedTrips = updated
        AppPreferences.saveTrips(context, updated)
    }

    fun runPlanWithParams(
        fromParam: String,
        toParam: String,
        tripToRecord: SavedTrip?
    ) {
        scope.launch {
            isSearching = true
            errorMessage = null
            fromSuggestions = emptyList()
            toSuggestions = emptyList()
            val res = TflTransitClient.fetchJourneys(fromParam, toParam)
            res.onSuccess { list ->
                journeys = list
                if (list.isEmpty()) {
                    errorMessage = "No TfL journeys found for that route."
                } else if (tripToRecord != null) {
                    val updatedRecents = (listOf(tripToRecord) + recentTrips.filterNot { it.id == tripToRecord.id }).take(6)
                    recentTrips = updatedRecents
                    AppPreferences.saveRecentTrips(context, updatedRecents)
                }
            }.onFailure {
                errorMessage = "Could not plan journey right now."
            }
            isSearching = false
        }
    }

    fun runPlan() {
        val fromParam = when {
            useGpsFrom && uiState.userGpsLocation != null ->
                "${uiState.userGpsLocation.latitude},${uiState.userGpsLocation.longitude}"
            !useGpsFrom && selectedFrom != null -> "${selectedFrom!!.latitude},${selectedFrom!!.longitude}"
            !useGpsFrom && fromQuery.isNotBlank() -> fromQuery.trim()
            else -> null
        }
        val toParam = when {
            selectedTo != null -> "${selectedTo!!.latitude},${selectedTo!!.longitude}"
            toQuery.isNotBlank() -> toQuery.trim()
            else -> null
        }

        if (fromParam == null || toParam == null) {
            errorMessage = if (fromParam == null) {
                if (useGpsFrom) "Waiting for GPS fix — or switch to Enter Location."
                else "Enter a starting stop or station."
            } else {
                "Enter a destination stop, station, or place."
            }
            return
        }

        runPlanWithParams(fromParam, toParam, buildCurrentTrip())
    }

    fun applyAndRunTrip(trip: SavedTrip) {
        useGpsFrom = trip.useGpsFrom
        if (trip.useGpsFrom) {
            fromQuery = ""
            selectedFrom = null
        } else {
            fromQuery = trip.fromName
            selectedFrom = null
        }
        toQuery = trip.toName
        selectedTo = null
        val fromParam = if (trip.useGpsFrom) {
            uiState.userGpsLocation?.let { "${it.latitude},${it.longitude}" }
        } else {
            trip.fromParam.ifBlank { trip.fromName }
        }
        if (fromParam == null) {
            errorMessage = "Waiting for GPS fix — or switch From to Enter Location."
            return
        }
        runPlanWithParams(fromParam, trip.toParam.ifBlank { trip.toName }, trip)
    }

    fun swapLocations() {
        if (useGpsFrom) return
        val oldFromQuery = fromQuery
        val oldFromSelected = selectedFrom
        fromQuery = toQuery
        selectedFrom = selectedTo
        toQuery = oldFromQuery
        selectedTo = oldFromSelected
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Text(
            text = "Journey Planner",
            color = colors.textPrimary,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = "Door-to-door London bus & rail routes via TfL",
            color = colors.textSecondary,
            fontSize = 12.sp
        )

        Spacer(modifier = Modifier.height(14.dp))

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = colors.cardSurface,
            border = BorderStroke(1.dp, colors.cardBorder)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                // Clear 2-option segmented toggle: My GPS | Enter Location
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "FROM",
                        color = colors.textSecondary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp
                    )
                    if (!useGpsFrom && (fromQuery.isNotBlank() || toQuery.isNotBlank())) {
                        Text(
                            text = "Swap ⇅",
                            color = colors.livePositive,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { swapLocations() }
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.cardElevated)
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(true to "My GPS", false to "Enter Location").forEach { (gpsOption, label) ->
                        val active = useGpsFrom == gpsOption
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (active) colors.chipSelectedBg else colors.cardElevated)
                                .clickable {
                                    useGpsFrom = gpsOption
                                    if (gpsOption) {
                                        fromQuery = ""
                                        selectedFrom = null
                                        fromSuggestions = emptyList()
                                    }
                                }
                                .padding(vertical = 7.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                color = if (active) colors.chipSelectedText else colors.textSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                if (!useGpsFrom) {
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = fromQuery,
                        onValueChange = {
                            fromQuery = it
                            selectedFrom = null
                        },
                        placeholder = { Text("Starting stop or station…", fontSize = 13.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )
                    if (fromSuggestions.isNotEmpty()) {
                        SuggestionList(
                            suggestions = fromSuggestions.take(4),
                            onPick = { picked ->
                                selectedFrom = picked
                                fromQuery = picked.name
                                fromSuggestions = emptyList()
                            }
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = TransitIcons.MyLocation,
                            contentDescription = null,
                            tint = Color(0xFF2563EB),
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (uiState.userGpsLocation != null) {
                                "Current GPS location"
                            } else {
                                "Waiting for GPS fix…"
                            },
                            color = colors.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "TO",
                    color = colors.textSecondary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp
                )
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = toQuery,
                    onValueChange = {
                        toQuery = it
                        selectedTo = null
                    },
                    placeholder = { Text("Where to? (e.g. Bexleyheath, Abbey Wood…)", fontSize = 13.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )
                if (toSuggestions.isNotEmpty()) {
                    SuggestionList(
                        suggestions = toSuggestions.take(5),
                        onPick = { picked ->
                            selectedTo = picked
                            toQuery = picked.name
                            toSuggestions = emptyList()
                        }
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = { runPlan() },
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.accentCta,
                            contentColor = colors.onAccentCta
                        )
                    ) {
                        if (isSearching) {
                            CircularProgressIndicator(
                                color = colors.onAccentCta,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Text(
                                text = "Plan Journey",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    val saved = isCurrentTripSaved()
                    Surface(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { toggleSaveCurrentTrip() },
                        shape = RoundedCornerShape(12.dp),
                        color = if (saved) colors.chipSelectedBg else colors.cardElevated,
                        border = BorderStroke(1.dp, if (saved) colors.chipSelectedBorder else colors.cardBorder)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (saved) TransitIcons.BookmarkFilled else TransitIcons.BookmarkOutline,
                                contentDescription = if (saved) "Remove saved trip" else "Save trip",
                                tint = if (saved) colors.chipSelectedText else colors.textSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }

        // Saved Trips & Recent Searches quick chips
        if (savedTrips.isNotEmpty() || recentTrips.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            if (savedTrips.isNotEmpty()) {
                Text(
                    text = "SAVED TRIPS",
                    color = colors.textSecondary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp,
                    modifier = Modifier.padding(start = 4.dp, bottom = 5.dp)
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(savedTrips, key = { it.id }) { trip ->
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable { applyAndRunTrip(trip) },
                            shape = RoundedCornerShape(999.dp),
                            color = colors.chipSelectedBg,
                            border = BorderStroke(1.dp, colors.chipSelectedBorder)
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 11.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = trip.label,
                                    color = colors.chipSelectedText,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(
                                    imageVector = TransitIcons.Close,
                                    contentDescription = "Remove saved trip",
                                    tint = colors.chipSelectedText,
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clickable { removeSavedTrip(trip.id) }
                                )
                            }
                        }
                    }
                }
            }
            if (recentTrips.isNotEmpty()) {
                if (savedTrips.isNotEmpty()) Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "RECENT",
                    color = colors.textSecondary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp,
                    modifier = Modifier.padding(start = 4.dp, bottom = 5.dp)
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(recentTrips, key = { "recent_${it.id}" }) { trip ->
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable { applyAndRunTrip(trip) },
                            shape = RoundedCornerShape(999.dp),
                            color = colors.cardSurface,
                            border = BorderStroke(1.dp, colors.cardBorder)
                        ) {
                            Text(
                                text = trip.label,
                                color = colors.textSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        }

        if (errorMessage != null) {
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = errorMessage!!,
                color = colors.delayWarning,
                fontSize = 12.sp
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(journeys) { journey ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = colors.cardSurface,
                    border = BorderStroke(1.dp, colors.cardBorder)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${journey.durationMinutes} min",
                                color = colors.livePositive,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${journey.startTime} → ${journey.arrivalTime}",
                                color = colors.textSecondary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        // Mode / route badges strip
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(journey.legs) { leg ->
                                val bg = when (leg.modeName.lowercase()) {
                                    "bus" -> if (colors.isDark) Color(0xFF3F1D24) else Color(0xFFFEE2E2)
                                    "walking" -> colors.cardElevated
                                    else -> colors.chipSelectedBg
                                }
                                val fg = when (leg.modeName.lowercase()) {
                                    "bus" -> if (colors.isDark) Color(0xFFF87171) else Color(0xFFB91C1C)
                                    "walking" -> colors.textSecondary
                                    else -> colors.chipSelectedText
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(bg)
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = if (leg.lineName.isNotBlank()) {
                                            "${leg.lineName} (${leg.durationMinutes}m)"
                                        } else {
                                            "${leg.modeName.replaceFirstChar { it.uppercase() }} ${leg.durationMinutes}m"
                                        },
                                        color = fg,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        HorizontalDivider(color = colors.cardBorder, thickness = 0.5.dp)
                        Spacer(modifier = Modifier.height(8.dp))

                        journey.legs.forEach { leg ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 3.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Text(
                                    text = "${leg.durationMinutes}m",
                                    color = colors.textSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.width(34.dp)
                                )
                                Text(
                                    text = leg.instruction.ifBlank { "${leg.departureName} → ${leg.arrivalName}" },
                                    color = colors.textPrimary,
                                    fontSize = 12.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SuggestionList(
    suggestions: List<StopSearchSuggestion>,
    onPick: (StopSearchSuggestion) -> Unit
) {
    val colors = TransitTheme.colors
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        shape = RoundedCornerShape(12.dp),
        color = colors.cardElevated,
        border = BorderStroke(1.dp, colors.cardBorder)
    ) {
        Column {
            suggestions.forEach { s ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onPick(s) }
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = TransitIcons.Search,
                        contentDescription = null,
                        tint = colors.livePositive,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = s.name,
                        color = colors.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
