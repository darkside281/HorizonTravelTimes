package com.buslivetimes.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.buslivetimes.app.R
import com.buslivetimes.app.data.AppPreferences
import com.buslivetimes.app.data.BusArrivalAlertManager
import com.buslivetimes.app.data.GitHubReleaseInfo
import com.buslivetimes.app.data.GitHubUpdateChecker
import com.buslivetimes.app.ui.components.LivePulseDot
import com.buslivetimes.app.ui.components.TransitIcons
import com.buslivetimes.app.ui.main.TransitUiState
import com.buslivetimes.app.ui.theme.AppThemeMode
import com.buslivetimes.app.ui.theme.TransitTheme
import com.buslivetimes.app.widget.HorizonStopWidgetProvider
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun OptionsScreen(
    uiState: TransitUiState,
    onToggleDarkMode: () -> Unit,
    onSelectThemeMode: (AppThemeMode) -> Unit = {},
    onToggleShowLiveBuses: () -> Unit = {},
    onToggleShowTrainStations: () -> Unit = {},
    onToggleShowSmsShortcut: () -> Unit = {},
    onToggleShowLeaveNow: () -> Unit = {},
    onToggleShowClosureBadges: () -> Unit = {},
    onToggleShowLiveScheduledBadge: () -> Unit = {},
    onToggleOfflineCacheEnabled: () -> Unit = {},
    onToggleShowShelterIndicator: () -> Unit = {},
    onToggleLargerAccessibleText: () -> Unit = {},
    onToggleWeeklyUpdateCheck: () -> Unit = {},
    onClearOfflineCache: () -> Unit = {},
    onBackupRestored: () -> Unit = {},
    onUpdateBadgeChanged: (String?) -> Unit = {},
    onSaveNationalRailToken: (String) -> Unit = {},
    onSaveBodsApiKey: (String) -> Unit = {},
    onSaveRttCredentials: (String, String) -> Unit = { _, _ -> },
    onToggleNationalRailEnabled: () -> Unit = {},
    onToggleBodsEnabled: () -> Unit = {},
    onToggleRttEnabled: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = TransitTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val currentVersionName = remember { GitHubUpdateChecker.getCurrentVersionName(context) }
    val currentVersionCode = remember { GitHubUpdateChecker.getCurrentVersionCode(context) }

    var pinnedWidgetStopId by remember { mutableStateOf(AppPreferences.getWidgetStopId(context)) }
    val savedStops = remember(uiState.savedStops) { AppPreferences.loadSavedStops(context) }

    var apiKeysExpanded by remember { mutableStateOf(false) }
    var widgetExpanded by remember { mutableStateOf(savedStops.isNotEmpty()) }

    var isCheckingUpdate by remember { mutableStateOf(false) }
    var isDownloadingUpdate by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableIntStateOf(0) }
    var updateStatusText by remember { mutableStateOf<String?>(null) }
    var availableRelease by remember { mutableStateOf<GitHubReleaseInfo?>(null) }
    var maintenanceStatus by remember { mutableStateOf<String?>(null) }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val json = AppPreferences.exportBackupJson(context)
            context.contentResolver.openOutputStream(uri)?.use { stream ->
                stream.write(json.toByteArray(Charsets.UTF_8))
            } ?: error("Unable to open destination file")
        }.onSuccess {
            maintenanceStatus = "Backup saved successfully"
        }.onFailure { err ->
            maintenanceStatus = "Backup failed: ${err.message ?: "error"}"
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val json = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                ?: error("Unable to read backup file")
            AppPreferences.importBackupJson(context, json).getOrThrow()
        }.onSuccess { count ->
            onBackupRestored()
            pinnedWidgetStopId = AppPreferences.getWidgetStopId(context)
            HorizonStopWidgetProvider.triggerRefresh(context)
            maintenanceStatus = "Restored $count settings & saved items"
        }.onFailure { err ->
            maintenanceStatus = "Restore failed: ${err.message ?: "invalid file"}"
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        // Branded Hero Header
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            color = colors.cardSurface,
            border = BorderStroke(1.dp, colors.cardBorder)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.horizontalGradient(
                            colors = if (uiState.isDarkMode) {
                                listOf(Color(0x2834D399), Color(0x1838BDF8), Color(0x1A6366F1))
                            } else {
                                listOf(Color(0x16059669), Color(0x100284C7), Color(0x0D6366F1))
                            }
                        )
                    )
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.horizon_logo),
                        contentDescription = "Horizon Travel Times logo",
                        modifier = Modifier
                            .size(54.dp)
                            .clip(RoundedCornerShape(14.dp))
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Horizon",
                                color = colors.textPrimary,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(
                                        Brush.horizontalGradient(
                                            colors = listOf(
                                                Color(0xFF2DD4BF),
                                                Color(0xFF818CF8),
                                                Color(0xFFE879F9)
                                            )
                                        )
                                    )
                                    .padding(horizontal = 9.dp, vertical = 2.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "v$currentVersionName",
                                    color = Color(0xFF0A0F1E),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Travel Times",
                            color = colors.textSecondary,
                            fontSize = 12.sp,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // 1. APPEARANCE — Visual theme swatch cards
        SectionLabel(text = "APPEARANCE")
        Spacer(modifier = Modifier.height(8.dp))
        SettingsCard {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(
                    text = "App Theme",
                    color = colors.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Remembered automatically across app updates",
                    color = colors.textSecondary,
                    fontSize = 12.sp
                )
                Spacer(modifier = Modifier.height(12.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ThemeSwatchTile(
                            title = "Horizon",
                            subtitle = "Default",
                            bgColor = Color(0xFF0A0F1E),
                            accentA = Color(0xFF34D399),
                            accentB = Color(0xFF38BDF8),
                            selected = uiState.themeMode == AppThemeMode.HORIZON,
                            onClick = { onSelectThemeMode(AppThemeMode.HORIZON) },
                            modifier = Modifier.weight(1f)
                        )
                        ThemeSwatchTile(
                            title = "Aurora",
                            subtitle = "Teal • Pink",
                            bgColor = Color(0xFF0B0A16),
                            accentA = Color(0xFF2DD4BF),
                            accentB = Color(0xFFE879F9),
                            selected = uiState.themeMode == AppThemeMode.AURORA,
                            onClick = { onSelectThemeMode(AppThemeMode.AURORA) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ThemeSwatchTile(
                            title = "Light",
                            subtitle = "Bright",
                            bgColor = Color(0xFFF8FAFC),
                            accentA = Color(0xFF059669),
                            accentB = Color(0xFF2563EB),
                            selected = uiState.themeMode == AppThemeMode.LIGHT,
                            onClick = { onSelectThemeMode(AppThemeMode.LIGHT) },
                            modifier = Modifier.weight(1f)
                        )
                        ThemeSwatchTile(
                            title = "OLED Dark",
                            subtitle = "Pure Black",
                            bgColor = Color(0xFF050807),
                            accentA = Color(0xFF34D399),
                            accentB = Color(0xFF6366F1),
                            selected = uiState.themeMode == AppThemeMode.OLED_DARK,
                            onClick = { onSelectThemeMode(AppThemeMode.OLED_DARK) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // 2. MAP & TRANSIT — Grouped toggles with tinted icon badges
        SectionLabel(text = "MAP & TRANSIT")
        Spacer(modifier = Modifier.height(8.dp))
        SettingsCard {
            ToggleSettingsRow(
                icon = TransitIcons.Bus,
                iconTint = if (uiState.showLiveBusesOnMap) colors.livePositive else colors.textSecondary,
                iconBg = if (uiState.showLiveBusesOnMap) colors.chipSelectedBg else colors.cardElevated,
                title = "Live Buses on Map",
                subtitle = "Track approaching buses with live heading arrow",
                checked = uiState.showLiveBusesOnMap,
                onCheckedChange = { onToggleShowLiveBuses() },
                activeTrackColor = colors.livePositive,
                activeThumbColor = Color(0xFF042218)
            )
            CardHairline()
            ToggleSettingsRow(
                icon = TransitIcons.ClockBoard,
                iconTint = if (uiState.showTrainStations) Color(0xFF6366F1) else colors.textSecondary,
                iconBg = if (uiState.showTrainStations) Color(0x226366F1) else colors.cardElevated,
                title = "Train Stations Overlay",
                subtitle = "National Rail, Tube, Overground & Elizabeth line",
                checked = uiState.showTrainStations,
                onCheckedChange = { onToggleShowTrainStations() },
                activeTrackColor = Color(0xFF6366F1),
                activeThumbColor = Color.White
            )
            CardHairline()
            ToggleSettingsRow(
                icon = TransitIcons.Search,
                iconTint = if (uiState.showSmsShortcut) Color(0xFF38BDF8) else colors.textSecondary,
                iconBg = if (uiState.showSmsShortcut) Color(0x2038BDF8) else colors.cardElevated,
                title = "Offline SMS 87287 Button",
                subtitle = "Show quick SMS stop-code lookup button on London stops",
                checked = uiState.showSmsShortcut,
                onCheckedChange = { onToggleShowSmsShortcut() },
                activeTrackColor = Color(0xFF38BDF8),
                activeThumbColor = Color(0xFF061B2B)
            )
            CardHairline()
            ToggleSettingsRow(
                icon = TransitIcons.MyLocation,
                iconTint = if (uiState.showLeaveNow) Color(0xFF34D399) else colors.textSecondary,
                iconBg = if (uiState.showLeaveNow) Color(0x2034D399) else colors.cardElevated,
                title = "Leave Now Countdown",
                subtitle = "Combine walk time with live ETA to show when to set off",
                checked = uiState.showLeaveNow,
                onCheckedChange = { onToggleShowLeaveNow() },
                activeTrackColor = Color(0xFF34D399),
                activeThumbColor = Color(0xFF062018)
            )
            CardHairline()
            ToggleSettingsRow(
                icon = TransitIcons.Refresh,
                iconTint = if (uiState.showClosureBadges) Color(0xFFF59E0B) else colors.textSecondary,
                iconBg = if (uiState.showClosureBadges) Color(0x22F59E0B) else colors.cardElevated,
                title = "Stop Closure & Alert Badges",
                subtitle = "Show CLOSED / ALERT badges and notices on disrupted stops",
                checked = uiState.showClosureBadges,
                onCheckedChange = { onToggleShowClosureBadges() },
                activeTrackColor = Color(0xFFF59E0B),
                activeThumbColor = Color(0xFF231600)
            )
            CardHairline()
            ToggleSettingsRow(
                icon = TransitIcons.Bus,
                iconTint = if (uiState.showLiveScheduledBadge) Color(0xFF10B981) else colors.textSecondary,
                iconBg = if (uiState.showLiveScheduledBadge) Color(0x2210B981) else colors.cardElevated,
                title = "Live vs. Scheduled Badge",
                subtitle = "Label each arrival as LIVE or SCHED to avoid confusion",
                checked = uiState.showLiveScheduledBadge,
                onCheckedChange = { onToggleShowLiveScheduledBadge() },
                activeTrackColor = Color(0xFF10B981),
                activeThumbColor = Color(0xFF052016)
            )
            CardHairline()
            ToggleSettingsRow(
                icon = TransitIcons.BookmarkFilled,
                iconTint = if (uiState.offlineCacheEnabled) Color(0xFF38BDF8) else colors.textSecondary,
                iconBg = if (uiState.offlineCacheEnabled) Color(0x2038BDF8) else colors.cardElevated,
                title = "Offline Stop & Times Cache",
                subtitle = "Keep last-fetched stops and arrivals available without signal",
                checked = uiState.offlineCacheEnabled,
                onCheckedChange = { onToggleOfflineCacheEnabled() },
                activeTrackColor = Color(0xFF38BDF8),
                activeThumbColor = Color(0xFF061B2B)
            )
            CardHairline()
            ToggleSettingsRow(
                icon = TransitIcons.Map,
                iconTint = if (uiState.showShelterIndicator) Color(0xFF2DD4BF) else colors.textSecondary,
                iconBg = if (uiState.showShelterIndicator) Color(0x202DD4BF) else colors.cardElevated,
                title = "Shelter / Rain Cue",
                subtitle = "Highlight sheltered vs. open-air stops when OSM data is available",
                checked = uiState.showShelterIndicator,
                onCheckedChange = { onToggleShowShelterIndicator() },
                activeTrackColor = Color(0xFF2DD4BF),
                activeThumbColor = Color(0xFF06201C)
            )
            CardHairline()
            ToggleSettingsRow(
                icon = TransitIcons.Wheelchair,
                iconTint = if (uiState.largerAccessibleText) Color(0xFF818CF8) else colors.textSecondary,
                iconBg = if (uiState.largerAccessibleText) Color(0x22818CF8) else colors.cardElevated,
                title = "Larger Accessible Text",
                subtitle = "Boost in-app text size (+15%) alongside system font scaling",
                checked = uiState.largerAccessibleText,
                onCheckedChange = { onToggleLargerAccessibleText() },
                activeTrackColor = Color(0xFF818CF8),
                activeThumbColor = Color.White
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        // 3. HOME SCREEN WIDGET — Clean collapsible card
        SectionLabel(text = "HOME SCREEN WIDGET")
        Spacer(modifier = Modifier.height(8.dp))
        SettingsCard {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { widgetExpanded = !widgetExpanded }
                        .padding(horizontal = 14.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconBadge(
                        icon = TransitIcons.BookmarkFilled,
                        tint = Color(0xFF38BDF8),
                        bg = Color(0x2038BDF8)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Horizon Live Stop Widget",
                            color = colors.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        val activeStop = savedStops.firstOrNull {
                            it.id == (pinnedWidgetStopId ?: savedStops.firstOrNull()?.id)
                        }
                        Text(
                            text = activeStop?.name ?: "Save a stop to pin it to your home screen",
                            color = colors.textSecondary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = if (widgetExpanded) "Hide" else "Edit",
                        color = colors.livePositive,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                AnimatedVisibility(visible = widgetExpanded) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 14.dp, bottom = 14.dp)
                    ) {
                        CardHairline()
                        Spacer(modifier = Modifier.height(10.dp))
                        if (savedStops.isEmpty()) {
                            Text(
                                text = "Bookmark a stop on the Map or Times tab first, then add the 'Horizon Live Stop' widget from your home screen.",
                                color = colors.textSecondary,
                                fontSize = 12.sp
                            )
                        } else {
                            savedStops.forEach { stop ->
                                val isSelected = (pinnedWidgetStopId ?: savedStops.first().id) == stop.id
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 3.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            pinnedWidgetStopId = stop.id
                                            AppPreferences.setWidgetStopId(context, stop.id)
                                            HorizonStopWidgetProvider.triggerRefresh(context)
                                        },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isSelected) colors.chipSelectedBg else colors.cardElevated,
                                    border = BorderStroke(
                                        1.dp,
                                        if (isSelected) colors.chipSelectedBorder else colors.cardBorder
                                    )
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 9.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = buildString {
                                                append(stop.name)
                                                if (!stop.stopLetter.isNullOrBlank()) append(" (${stop.stopLetter})")
                                            },
                                            color = if (isSelected) colors.chipSelectedText else colors.textPrimary,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = if (isSelected) "Pinned" else "Pin",
                                            color = if (isSelected) colors.chipSelectedText else colors.textSecondary,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Button(
                                onClick = { HorizonStopWidgetProvider.triggerRefresh(context) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(40.dp),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.cardElevated,
                                    contentColor = colors.textPrimary
                                )
                            ) {
                                Text(
                                    text = "Refresh Widget Now",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // 4. DATA & API KEYS — Collapsible so page stays tidy
        var tokenInput by remember(uiState.nationalRailToken) { mutableStateOf(uiState.nationalRailToken) }
        var bodsInput by remember(uiState.bodsApiKey) { mutableStateOf(uiState.bodsApiKey) }
        var rttUserInput by remember(uiState.rttUsername) { mutableStateOf(uiState.rttUsername) }
        val rttReady = rttUserInput.isNotBlank()
        val configuredCount = listOf(tokenInput.isNotBlank(), bodsInput.isNotBlank(), rttReady).count { it }
        val activeCount = listOf(
            tokenInput.isNotBlank() && uiState.nationalRailEnabled,
            bodsInput.isNotBlank() && uiState.bodsEnabled,
            rttReady && uiState.rttEnabled
        ).count { it }

        SectionLabel(text = "DATA & API KEYS")
        Spacer(modifier = Modifier.height(8.dp))
        SettingsCard {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { apiKeysExpanded = !apiKeysExpanded }
                        .padding(horizontal = 14.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconBadge(
                        icon = TransitIcons.RoutePlan,
                        tint = Color(0xFF6366F1),
                        bg = Color(0x226366F1)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Optional Live Feeds",
                            color = colors.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Rail Data, RTT & UK BODS • $activeCount active • $configuredCount saved",
                            color = colors.textSecondary,
                            fontSize = 12.sp
                        )
                    }
                    StatusChip(
                        text = if (apiKeysExpanded) "Done" else "Configure",
                        bg = if (activeCount > 0) colors.chipSelectedBg else colors.cardElevated,
                        fg = if (activeCount > 0) colors.livePositive else colors.textSecondary,
                        border = if (activeCount > 0) colors.chipSelectedBorder else colors.cardBorder
                    )
                }

                AnimatedVisibility(visible = apiKeysExpanded) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 14.dp, bottom = 14.dp)
                    ) {
                        CardHairline()
                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Rail Data Marketplace API Key",
                                    color = colors.textPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = when {
                                        tokenInput.isBlank() -> "Optional"
                                        uiState.nationalRailEnabled -> "Active ✓"
                                        else -> "Paused (key kept)"
                                    },
                                    color = when {
                                        tokenInput.isBlank() -> colors.textSecondary
                                        uiState.nationalRailEnabled -> colors.livePositive
                                        else -> colors.delayWarning
                                    },
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Switch(
                                checked = uiState.nationalRailEnabled,
                                onCheckedChange = { onToggleNationalRailEnabled() },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color(0xFF042218),
                                    checkedTrackColor = colors.livePositive
                                )
                            )
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Free token from raildata.org.uk for Southeastern & Thameslink trains.",
                            color = colors.textSecondary,
                            fontSize = 11.sp
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = tokenInput,
                            onValueChange = {
                                tokenInput = it
                                onSaveNationalRailToken(it)
                            },
                            placeholder = { Text("Paste Consumer key…", fontSize = 13.sp) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        )

                        Spacer(modifier = Modifier.height(10.dp))
                        var serviceDetailsInput by remember { mutableStateOf(AppPreferences.getNrServiceDetailsKey(context)) }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Service Details API Key (optional)",
                                color = colors.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (serviceDetailsInput.isNotBlank()) "Saved ✓" else "Optional",
                                color = if (serviceDetailsInput.isNotBlank()) colors.livePositive else colors.textSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Separate free Consumer key from raildata.org.uk 'Service Details' product — unlocks full previous stops & live train tracking.",
                            color = colors.textSecondary,
                            fontSize = 11.sp
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedTextField(
                            value = serviceDetailsInput,
                            onValueChange = {
                                serviceDetailsInput = it
                                AppPreferences.setNrServiceDetailsKey(context, it)
                            },
                            placeholder = { Text("Paste Service Details Consumer key…", fontSize = 13.sp) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        )

                        Spacer(modifier = Modifier.height(14.dp))
                        CardHairline()
                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "UK BODS API Key",
                                    color = colors.textPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = when {
                                        bodsInput.isBlank() -> "Optional"
                                        uiState.bodsEnabled -> "Active ✓"
                                        else -> "Paused (key kept)"
                                    },
                                    color = when {
                                        bodsInput.isBlank() -> colors.textSecondary
                                        uiState.bodsEnabled -> colors.livePositive
                                        else -> colors.delayWarning
                                    },
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Switch(
                                checked = uiState.bodsEnabled,
                                onCheckedChange = { onToggleBodsEnabled() },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color(0xFF042218),
                                    checkedTrackColor = colors.livePositive
                                )
                            )
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Free key from data.bus-data.dft.gov.uk for outside-London buses.",
                            color = colors.textSecondary,
                            fontSize = 11.sp
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = bodsInput,
                            onValueChange = {
                                bodsInput = it
                                onSaveBodsApiKey(it)
                            },
                            placeholder = { Text("Paste BODS API key…", fontSize = 13.sp) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        )

                        Spacer(modifier = Modifier.height(14.dp))
                        CardHairline()
                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Realtime Trains API (data.rtt.io)",
                                    color = colors.textPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = when {
                                        !rttReady -> "Optional"
                                        uiState.rttEnabled -> "Active ✓"
                                        else -> "Paused (token kept)"
                                    },
                                    color = when {
                                        !rttReady -> colors.textSecondary
                                        uiState.rttEnabled -> colors.livePositive
                                        else -> colors.delayWarning
                                    },
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Switch(
                                checked = uiState.rttEnabled,
                                onCheckedChange = { onToggleRttEnabled() },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color(0xFF042218),
                                    checkedTrackColor = colors.livePositive
                                )
                            )
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Personal API token from api-portal.rtt.io (data.rtt.io) for live Southeastern, Thameslink & UK trains. Never share or commit your token.",
                            color = colors.textSecondary,
                            fontSize = 11.sp
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = rttUserInput,
                            onValueChange = {
                                rttUserInput = it
                                onSaveRttCredentials(it, "")
                            },
                            placeholder = { Text("Paste RTT JWT token…", fontSize = 13.sp) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // 5. UPDATES & STATUS
        SectionLabel(text = "UPDATES & STATUS")
        Spacer(modifier = Modifier.height(8.dp))
        SettingsCard {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconBadge(
                        icon = TransitIcons.Refresh,
                        tint = colors.livePositive,
                        bg = colors.chipSelectedBg
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Manual GitHub Update",
                            color = colors.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Checks only when you tap below (no auto-update)",
                            color = colors.textSecondary,
                            fontSize = 11.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Button(
                    onClick = {
                        if (isCheckingUpdate || isDownloadingUpdate) return@Button
                        scope.launch {
                            isCheckingUpdate = true
                            updateStatusText = null
                            availableRelease = null
                            val res = GitHubUpdateChecker.checkLatestRelease()
                            res.onSuccess { release ->
                                if (GitHubUpdateChecker.isNewerVersion(release.versionClean, currentVersionName)) {
                                    availableRelease = release
                                    updateStatusText = "Update available: ${release.tagName}"
                                    onUpdateBadgeChanged(release.tagName)
                                } else {
                                    updateStatusText = "You're up to date (latest: ${release.tagName})"
                                    onUpdateBadgeChanged(null)
                                }
                            }.onFailure { err ->
                                updateStatusText = "Could not check GitHub: ${err.message ?: "network error"}"
                            }
                            isCheckingUpdate = false
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accentCta,
                        contentColor = colors.onAccentCta
                    )
                ) {
                    if (isCheckingUpdate) {
                        CircularProgressIndicator(
                            color = colors.onAccentCta,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                    } else {
                        Text(
                            text = "Check for Updates",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                if (updateStatusText != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = updateStatusText!!,
                        color = if (availableRelease != null) colors.livePositive else colors.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                val release = availableRelease
                if (release != null) {
                    if (release.releaseNotes.isNotBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = release.releaseNotes.take(240),
                            color = colors.textSecondary,
                            fontSize = 11.sp
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = {
                            if (isDownloadingUpdate) return@Button
                            val apkUrl = release.apkDownloadUrl
                            if (apkUrl.isNullOrBlank()) {
                                GitHubUpdateChecker.openReleasePage(context, release.htmlUrl)
                                return@Button
                            }
                            scope.launch {
                                isDownloadingUpdate = true
                                downloadProgress = 0
                                val res = GitHubUpdateChecker.downloadApk(context, apkUrl) { pct ->
                                    downloadProgress = pct
                                }
                                isDownloadingUpdate = false
                                res.onSuccess { file ->
                                    val launched = GitHubUpdateChecker.launchApkInstaller(context, file)
                                    updateStatusText = if (launched) {
                                        "Installer opened for ${release.tagName}"
                                    } else {
                                        "Allow 'Install unknown apps', then tap Download again."
                                    }
                                }.onFailure { err ->
                                    updateStatusText = "Download failed: ${err.message ?: "error"}"
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(42.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.livePositive,
                            contentColor = Color(0xFF042218)
                        )
                    ) {
                        Text(
                            text = when {
                                isDownloadingUpdate -> "Downloading… $downloadProgress%"
                                release.apkDownloadUrl != null -> "Download & Install ${release.tagName}"
                                else -> "Open ${release.tagName} on GitHub"
                            },
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                CardHairline()
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Weekly Update Check",
                            color = colors.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Quietly show a dot on Options when a new release is out",
                            color = colors.textSecondary,
                            fontSize = 11.sp
                        )
                    }
                    Switch(
                        checked = uiState.weeklyUpdateCheckEnabled,
                        onCheckedChange = { onToggleWeeklyUpdateCheck() },
                        colors = SwitchDefaults.colors(
                            checkedTrackColor = colors.livePositive,
                            checkedThumbColor = Color(0xFF062018)
                        )
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            val ok = BusArrivalAlertManager.sendTestAlert(context)
                            maintenanceStatus = if (ok) {
                                "Test notification sent"
                            } else {
                                "Notification permission is off — enable it in Android Settings"
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.cardElevated,
                            contentColor = colors.textPrimary
                        )
                    ) {
                        Text(
                            text = "Test Alert",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                    Button(
                        onClick = {
                            onClearOfflineCache()
                            maintenanceStatus = "Offline stop & times cache cleared"
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.cardElevated,
                            contentColor = colors.textPrimary
                        )
                    ) {
                        Text(
                            text = "Clear Cache",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            exportBackupLauncher.launch("horizon-travel-times-backup.json")
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.chipSelectedBg,
                            contentColor = colors.chipSelectedText
                        )
                    ) {
                        Text(
                            text = "Export Backup",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                    Button(
                        onClick = {
                            importBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.cardElevated,
                            contentColor = colors.textPrimary
                        )
                    ) {
                        Text(
                            text = "Restore Backup",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
                if (maintenanceStatus != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = maintenanceStatus!!,
                        color = colors.livePositive,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                InfoRow(
                    label = "Nearby Stops Loaded",
                    value = if (uiState.hasRealStopsLoaded) "${uiState.stops.size} live stops" else "Waiting for fix"
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // 6. ABOUT
        SectionLabel(text = "ABOUT")
        Spacer(modifier = Modifier.height(8.dp))
        SettingsCard {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                InfoRow(label = "App Name", value = "Bus Live Times")
                AboutDivider()
                InfoRow(label = "Package", value = "com.buslivetimes.app")
                AboutDivider()
                InfoRow(label = "Live Bus Feed", value = "TfL Unified API")
                AboutDivider()
                InfoRow(label = "Train Feed", value = "Realtime Trains (realtimetrains.co.uk)")
                AboutDivider()
                InfoRow(label = "Vehicle GPS", value = "bustimes.org / BODS")
                AboutDivider()
                InfoRow(label = "Fallback Stops", value = "OpenStreetMap Overpass")
                AboutDivider()
                InfoRow(label = "Map Tiles", value = "© OpenStreetMap")
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    val colors = TransitTheme.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = colors.cardSurface,
        border = BorderStroke(1.dp, colors.cardBorder)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            content()
        }
    }
}

@Composable
private fun CardHairline() {
    HorizontalDivider(
        color = TransitTheme.colors.cardBorder,
        thickness = 0.6.dp
    )
}

@Composable
private fun AboutDivider() {
    Spacer(modifier = Modifier.height(9.dp))
    CardHairline()
    Spacer(modifier = Modifier.height(9.dp))
}

@Composable
private fun IconBadge(
    icon: ImageVector,
    tint: Color,
    bg: Color
) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(bg),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(19.dp)
        )
    }
}

@Composable
private fun StatusChip(
    text: String,
    bg: Color,
    fg: Color,
    border: Color,
    leadingDot: Boolean = false
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = bg,
        border = BorderStroke(1.dp, border)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (leadingDot) {
                LivePulseDot(color = fg, sizeDp = 6)
                Spacer(modifier = Modifier.width(5.dp))
            }
            Text(
                text = text,
                color = fg,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ThemeSwatchTile(
    title: String,
    subtitle: String,
    bgColor: Color,
    accentA: Color,
    accentB: Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = TransitTheme.colors
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable { onClick() },
        shape = RoundedCornerShape(14.dp),
        color = if (selected) colors.chipSelectedBg else colors.cardElevated,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) colors.livePositive else colors.cardBorder
        )
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(28.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(bgColor)
                    .border(0.6.dp, colors.cardBorder, RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(accentA)
                    )
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(accentB)
                    )
                }
            }
            Spacer(modifier = Modifier.height(7.dp))
            Text(
                text = title,
                color = if (selected) colors.chipSelectedText else colors.textPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
            Text(
                text = if (selected) "Active" else subtitle,
                color = if (selected) colors.livePositive else colors.textSecondary,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ToggleSettingsRow(
    icon: ImageVector,
    iconTint: Color,
    iconBg: Color,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    activeTrackColor: Color,
    activeThumbColor: Color
) {
    val colors = TransitTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconBadge(icon = icon, tint = iconTint, bg = iconBg)
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = colors.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(1.dp))
            Text(
                text = subtitle,
                color = colors.textSecondary,
                fontSize = 12.sp
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = activeThumbColor,
                checkedTrackColor = activeTrackColor,
                uncheckedBorderColor = colors.cardBorder
            )
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        color = TransitTheme.colors.textSecondary,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.9.sp,
        modifier = Modifier.padding(start = 6.dp)
    )
}

@Composable
private fun InfoRow(label: String, value: String) {
    val colors = TransitTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = colors.textPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium
        )
        Text(
            text = value,
            color = colors.textSecondary,
            fontSize = 12.sp
        )
    }
}
