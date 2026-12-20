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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.buslivetimes.app.data.PlannedJourney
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
    val scope = rememberCoroutineScope()

    var useGpsFrom by remember { mutableStateOf(true) }
    var fromQuery by remember { mutableStateOf("") }
    var toQuery by remember { mutableStateOf("") }
    var selectedFrom by remember { mutableStateOf<StopSearchSuggestion?>(null) }
    var selectedTo by remember { mutableStateOf<StopSearchSuggestion?>(null) }

    var fromSuggestions by remember { mutableStateOf<List<StopSearchSuggestion>>(emptyList()) }
    var toSuggestions by remember { mutableStateOf<List<StopSearchSuggestion>>(emptyList()) }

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

    fun runPlan() {
        val fromParam = when {
            useGpsFrom && uiState.userGpsLocation != null ->
                "${uiState.userGpsLocation.latitude},${uiState.userGpsLocation.longitude}"
            selectedFrom != null -> "${selectedFrom!!.latitude},${selectedFrom!!.longitude}"
            fromQuery.isNotBlank() -> fromQuery.trim()
            else -> null
        }
        val toParam = when {
            selectedTo != null -> "${selectedTo!!.latitude},${selectedTo!!.longitude}"
            toQuery.isNotBlank() -> toQuery.trim()
            else -> null
        }

        if (fromParam == null || toParam == null) {
            errorMessage = if (fromParam == null) {
                "Enable GPS or enter a starting stop."
            } else {
                "Enter a destination stop, station, or place."
            }
            return
        }

        scope.launch {
            isSearching = true
            errorMessage = null
            fromSuggestions = emptyList()
            toSuggestions = emptyList()
            val res = TflTransitClient.fetchJourneys(fromParam, toParam)
            res.onSuccess { list ->
                journeys = list
                if (list.isEmpty()) errorMessage = "No TfL journeys found for that route."
            }.onFailure {
                errorMessage = "Could not plan journey right now."
            }
            isSearching = false
        }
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
                // From row with GPS toggle pill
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
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable {
                                useGpsFrom = !useGpsFrom
                                if (useGpsFrom) {
                                    fromQuery = ""
                                    selectedFrom = null
                                }
                            },
                        shape = RoundedCornerShape(999.dp),
                        color = if (useGpsFrom) colors.chipSelectedBg else colors.cardElevated,
                        border = BorderStroke(
                            1.dp,
                            if (useGpsFrom) colors.chipSelectedBorder else colors.cardBorder
                        )
                    ) {
                        Text(
                            text = if (useGpsFrom) "Using My GPS" else "Use My GPS",
                            color = if (useGpsFrom) colors.chipSelectedText else colors.textSecondary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                        )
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
                Button(
                    onClick = { runPlan() },
                    modifier = Modifier
                        .fillMaxWidth()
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
