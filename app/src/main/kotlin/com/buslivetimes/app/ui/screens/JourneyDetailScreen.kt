package com.buslivetimes.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.buslivetimes.app.data.JourneyLeg
import com.buslivetimes.app.data.PlannedJourney
import com.buslivetimes.app.ui.components.TransitIcons
import com.buslivetimes.app.ui.theme.TransitTheme
import java.util.Locale

@Composable
fun JourneyDetailScreen(
    fromLabel: String,
    toLabel: String,
    journey: PlannedJourney,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = TransitTheme.colors
    val expandedLegs = remember { mutableStateMapOf<Int, Boolean>() }
    val totalWalkMinutes = journey.legs
        .filter { it.modeName.equals("walking", ignoreCase = true) }
        .sumOf { it.durationMinutes }

    BackHandler(onBack = onBack)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
    ) {
        // Top header bar with Back + From ↓ To
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.cardSurface)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onBack)
                    .padding(end = 8.dp, top = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = TransitIcons.ArrowBack,
                    contentDescription = "Back",
                    tint = colors.livePositive,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "ALL JOURNEY RESULTS",
                    color = colors.livePositive,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.7.sp
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = fromLabel.ifBlank { "My GPS" },
                color = colors.textPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "↓",
                color = colors.livePositive,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = toLabel,
                color = colors.textPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Summary pill card (route chain + fare + walk min + big duration)
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = colors.cardElevated,
                border = BorderStroke(1.dp, colors.cardBorder)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        items(journey.legs) { leg ->
                            LegModeChip(leg = leg)
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            journey.farePounds?.let { fare ->
                                Text(
                                    text = String.format(Locale.UK, "£%.2f", fare),
                                    color = colors.textPrimary,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            if (totalWalkMinutes > 0) {
                                Text(
                                    text = "Walk $totalWalkMinutes min",
                                    color = colors.textSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = "${journey.durationMinutes}",
                                color = colors.livePositive,
                                fontSize = 28.sp,
                                fontWeight = FontWeight.Bold,
                                lineHeight = 28.sp
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = "min",
                                color = colors.livePositive,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(bottom = 3.dp)
                            )
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = colors.cardBorder, thickness = 0.8.dp)

        // Vertical step-by-step timeline cards
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(journey.legs.size) { index ->
                val leg = journey.legs[index]
                val isWalk = leg.modeName.equals("walking", ignoreCase = true)
                val isExpanded = expandedLegs[index] == true

                if (isWalk) {
                    WalkLegCard(leg = leg)
                } else {
                    TransitLegTimelineCard(
                        leg = leg,
                        expanded = isExpanded,
                        onToggleStops = {
                            if (leg.intermediateStops.isNotEmpty()) {
                                expandedLegs[index] = !isExpanded
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun WalkLegCard(leg: JourneyLeg) {
    val colors = TransitTheme.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = colors.cardSurface,
        border = BorderStroke(1.dp, colors.cardBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = leg.instruction.ifBlank { "Walk to ${leg.arrivalName}" },
                    color = colors.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (leg.arrivalName.isNotBlank() && !leg.instruction.contains(leg.arrivalName)) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = leg.arrivalName,
                        color = colors.textSecondary,
                        fontSize = 11.sp
                    )
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = "${leg.durationMinutes} min",
                color = colors.textSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun TransitLegTimelineCard(
    leg: JourneyLeg,
    expanded: Boolean,
    onToggleStops: () -> Unit
) {
    val colors = TransitTheme.colors
    val mode = leg.modeName.lowercase()
    val lineColor = when {
        mode == "bus" -> Color(0xFFEF4444)
        mode.contains("national-rail") || mode.contains("rail") -> Color(0xFF38BDF8)
        mode.contains("elizabeth") -> Color(0xFF818CF8)
        mode.contains("overground") -> Color(0xFFF97316)
        mode.contains("dlr") -> Color(0xFF14B8A6)
        else -> colors.livePositive
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = colors.cardSurface,
        border = BorderStroke(1.dp, colors.cardBorder)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            // Route badge header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .background(lineColor.copy(alpha = 0.2f))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = leg.lineName.ifBlank {
                                leg.modeName.replaceFirstChar { it.uppercase() }
                            },
                            color = lineColor,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = leg.modeName.replaceFirstChar { it.uppercase() },
                        color = colors.textSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                Text(
                    text = "${leg.durationMinutes} min",
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = colors.cardBorder, thickness = 0.5.dp)
            Spacer(modifier = Modifier.height(10.dp))

            // Boarding stop row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StopLetterNode(
                    letter = leg.departureStopLetter.ifBlank { "•" },
                    color = lineColor
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = leg.departureName.ifBlank { "Departure" },
                    color = colors.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (leg.departureTime.isNotBlank()) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = leg.departureTime,
                        color = colors.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Middle vertical line + expandable intermediate stops
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
                    .clickable(enabled = leg.intermediateStops.isNotEmpty(), onClick = onToggleStops)
            ) {
                Box(
                    modifier = Modifier
                        .width(26.dp)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .fillMaxHeight()
                            .background(lineColor)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(vertical = 8.dp)
                ) {
                    val stopCount = leg.intermediateStops.size
                    if (stopCount > 0) {
                        Text(
                            text = if (expanded) "▴ Hide $stopCount stops" else "▾ $stopCount stops • Tap to view",
                            color = colors.textSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        AnimatedVisibility(visible = expanded) {
                            Column(
                                modifier = Modifier.padding(top = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                leg.intermediateStops.forEach { stopName ->
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .size(5.dp)
                                                .clip(CircleShape)
                                                .background(lineColor.copy(alpha = 0.7f))
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = stopName,
                                            color = colors.textSecondary,
                                            fontSize = 12.sp
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        Text(
                            text = leg.instruction.ifBlank { "${leg.durationMinutes} min ride" },
                            color = colors.textSecondary,
                            fontSize = 11.sp
                        )
                    }
                }
            }

            // Alighting stop row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StopLetterNode(
                    letter = leg.arrivalStopLetter.ifBlank { "•" },
                    color = lineColor
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = leg.arrivalName.ifBlank { "Arrival" },
                    color = colors.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (leg.arrivalTime.isNotBlank()) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = leg.arrivalTime,
                        color = colors.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun StopLetterNode(letter: String, color: Color) {
    Box(
        modifier = Modifier
            .size(26.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(color),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = letter.take(2),
            color = Color.White,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

@Composable
private fun LegModeChip(leg: JourneyLeg) {
    val colors = TransitTheme.colors
    val mode = leg.modeName.lowercase()
    val bg = when {
        mode == "bus" -> if (colors.isDark) Color(0xFF421C22) else Color(0xFFFEE2E2)
        mode == "walking" -> colors.cardSurface
        mode.contains("national-rail") || mode.contains("rail") -> Color(0x2838BDF8)
        mode.contains("tube") || mode.contains("elizabeth") || mode.contains("overground") -> Color(0x286366F1)
        else -> colors.chipSelectedBg
    }
    val fg = when {
        mode == "bus" -> if (colors.isDark) Color(0xFFF87171) else Color(0xFFB91C1C)
        mode == "walking" -> colors.textSecondary
        mode.contains("national-rail") || mode.contains("rail") -> Color(0xFF38BDF8)
        mode.contains("tube") || mode.contains("elizabeth") || mode.contains("overground") -> Color(0xFF818CF8)
        else -> colors.chipSelectedText
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(7.dp))
            .background(bg)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(
            text = when {
                mode == "walking" -> "Walk"
                leg.lineName.isNotBlank() -> leg.lineName.take(10)
                else -> leg.modeName.replaceFirstChar { it.uppercase() }.take(8)
            },
            color = fg,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}
