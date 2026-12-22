package com.buslivetimes.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.buslivetimes.app.data.ServiceLineStatus
import com.buslivetimes.app.ui.components.TransitIcons
import com.buslivetimes.app.ui.main.TransitUiState
import com.buslivetimes.app.ui.theme.TransitTheme

@Composable
fun LiveStatusScreen(
    uiState: TransitUiState,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = TransitTheme.colors
    var searchQuery by remember { mutableStateOf("") }
    var expandedLineId by remember { mutableStateOf<String?>(null) }

    val filteredStatuses = remember(uiState.serviceStatuses, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) uiState.serviceStatuses
        else uiState.serviceStatuses.filter {
            it.name.lowercase().contains(q) ||
                it.modeName.lowercase().contains(q) ||
                it.statusSeverityDescription.lowercase().contains(q)
        }
    }

    val disrupted = filteredStatuses.filterNot {
        it.statusSeverityDescription.equals("Good Service", ignoreCase = true)
    }
    val goodService = filteredStatuses.filter {
        it.statusSeverityDescription.equals("Good Service", ignoreCase = true)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "Live Status",
                    color = colors.textPrimary,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (uiState.serviceStatuses.isEmpty()) {
                        "Tap refresh to load TfL line status"
                    } else {
                        "${disrupted.size} disrupted • ${goodService.size} good service"
                    },
                    color = colors.textSecondary,
                    fontSize = 12.sp
                )
            }
            IconButton(onClick = onRefresh) {
                Icon(
                    imageVector = TransitIcons.Refresh,
                    contentDescription = "Refresh statuses",
                    tint = colors.livePositive,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Search line or mode…", fontSize = 13.sp) },
            leadingIcon = {
                Icon(
                    imageVector = TransitIcons.Search,
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(12.dp))

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (uiState.serviceStatuses.isEmpty()) {
                item {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onRefresh),
                        shape = RoundedCornerShape(16.dp),
                        color = colors.cardSurface,
                        border = BorderStroke(1.dp, colors.cardBorder)
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "No line status loaded yet",
                                color = colors.textPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Tap here to fetch live Tube, Elizabeth line, Overground, DLR & Tram status.",
                                color = colors.textSecondary,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }

            if (disrupted.isNotEmpty()) {
                item {
                    Text(
                        text = "DISRUPTIONS • ${disrupted.size}",
                        color = colors.delayWarning,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp,
                        modifier = Modifier.padding(start = 4.dp, bottom = 2.dp)
                    )
                }
                items(disrupted, key = { "dis_${it.id}" }) { line ->
                    val expanded = expandedLineId == line.id
                    val lineColor = tflOfficialLineColor(line.id, line.name)
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                expandedLineId = if (expanded) null else line.id
                            },
                        shape = RoundedCornerShape(14.dp),
                        color = colors.cardSurface,
                        border = BorderStroke(1.dp, colors.delayWarning.copy(alpha = 0.55f))
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(lineColor),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = line.name.take(1).uppercase(),
                                        color = if (line.name.contains("Circle", true) || line.name.contains("Hammersmith", true))
                                            Color(0xFF111827) else Color.White,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = line.name,
                                        color = colors.textPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = line.statusSeverityDescription,
                                        color = colors.delayWarning,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Text(
                                    text = if (expanded) "▴" else "▾",
                                    color = colors.textSecondary,
                                    fontSize = 14.sp
                                )
                            }
                            AnimatedVisibility(visible = expanded && !line.reason.isNullOrBlank()) {
                                Text(
                                    text = line.reason.orEmpty(),
                                    color = colors.textSecondary,
                                    fontSize = 12.sp,
                                    modifier = Modifier.padding(top = 8.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (goodService.isNotEmpty()) {
                val grouped = goodService.groupBy { formatModeHeading(it.modeName) }
                grouped.forEach { (heading, lines) ->
                    item(key = "hdr_$heading") {
                        Text(
                            text = heading.uppercase(),
                            color = colors.textSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp,
                            modifier = Modifier.padding(start = 4.dp, top = 6.dp, bottom = 2.dp)
                        )
                    }
                    // 2-column grid rows
                    val rows = lines.chunked(2)
                    items(rows, key = { r -> "row_${heading}_${r.joinToString("_") { it.id }}" }) { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            pair.forEach { line ->
                                GoodServiceTile(
                                    line = line,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (pair.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GoodServiceTile(
    line: ServiceLineStatus,
    modifier: Modifier = Modifier
) {
    val colors = TransitTheme.colors
    val lineColor = tflOfficialLineColor(line.id, line.name)
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = colors.cardSurface,
        border = BorderStroke(1.dp, colors.cardBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(lineColor),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = line.name.take(1).uppercase(),
                    color = if (line.name.contains("Circle", true) ||
                        line.name.contains("Hammersmith", true) ||
                        line.name.contains("Waterloo", true)
                    ) Color(0xFF111827) else Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = line.name,
                color = colors.textPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Box(
                modifier = Modifier
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(colors.livePositive.copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center
            ) {
                val tickColor = colors.livePositive
                Canvas(modifier = Modifier.size(10.dp)) {
                    val path = Path().apply {
                        moveTo(size.width * 0.16f, size.height * 0.52f)
                        lineTo(size.width * 0.42f, size.height * 0.78f)
                        lineTo(size.width * 0.86f, size.height * 0.24f)
                    }
                    drawPath(
                        path = path,
                        color = tickColor,
                        style = Stroke(
                            width = 1.8.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )
                }
            }
        }
    }
}

private fun formatModeHeading(modeName: String): String = when (modeName.lowercase()) {
    "tube" -> "Tube"
    "elizabeth-line" -> "Elizabeth line"
    "overground" -> "Overground"
    "dlr" -> "DLR"
    "tram" -> "Tram"
    else -> modeName.replaceFirstChar { it.uppercase() }
}

private fun tflOfficialLineColor(id: String, name: String): Color {
    val key = "$id $name".lowercase()
    return when {
        key.contains("bakerloo") -> Color(0xFFB36305)
        key.contains("central") -> Color(0xFFE32017)
        key.contains("circle") -> Color(0xFFFFD300)
        key.contains("district") -> Color(0xFF00782A)
        key.contains("elizabeth") -> Color(0xFF6950A1)
        key.contains("hammersmith") -> Color(0xFFF3A9BB)
        key.contains("jubilee") -> Color(0xFFA0A5A9)
        key.contains("metropolitan") -> Color(0xFF9B0056)
        key.contains("northern") -> Color(0xFF1F2937)
        key.contains("piccadilly") -> Color(0xFF003688)
        key.contains("victoria") -> Color(0xFF0098D4)
        key.contains("waterloo") -> Color(0xFF95CDBA)
        key.contains("overground") || key.contains("liberty") || key.contains("lioness") ||
            key.contains("mildmay") || key.contains("suffragette") || key.contains("weaver") ||
            key.contains("windrush") -> Color(0xFFEF7B10)
        key.contains("dlr") -> Color(0xFF00A4A7)
        key.contains("tram") -> Color(0xFF84B817)
        else -> Color(0xFFDC241F)
    }
}
