package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.debug.LogEntry
import com.example.debug.LogExportScope
import com.example.debug.LogLevel
import com.example.debug.MozukuLog
import com.example.ui.MozukuUiState
import com.example.ui.MozukuViewModel
import com.example.ui.components.ExpressiveScrollToTopFab
import com.example.ui.components.ExpressiveSpringCard
import kotlinx.coroutines.launch
import java.text.DecimalFormat

@Composable
fun DebugConsoleScreen(
    uiState: MozukuUiState,
    logs: List<LogEntry>,
    diskSizeBytes: Long,
    hasPreviousCrash: Boolean,
    viewModel: MozukuViewModel,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    var commandText by remember { mutableStateOf("env") }
    val showScrollToTop by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 3 }
    }

    val allEntries by viewModel.logs.collectAsStateWithLifecycle()
    val matchingExportCount = remember(
        allEntries,
        uiState.logExportScope,
        uiState.selectedLogFilter,
        uiState.logSearchQuery,
    ) {
        allEntries.count {
            uiState.logExportScope.matches(
                entry = it,
                levelFilter = uiState.selectedLogFilter,
                searchQuery = uiState.logSearchQuery,
            )
        }
    }

    // SAF Document creator so user can directly download a scoped .txt log copy to Downloads
    val saveTxtLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain"),
    ) { uri ->
        if (uri != null) {
            viewModel.saveFilteredLogToUri(uri, "txt")
        }
    }

    LaunchedEffect(logs.size, uiState.autoScrollLogs) {
        if (uiState.autoScrollLogs && logs.isNotEmpty()) {
            listState.animateScrollToItem(logs.lastIndex)
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Header & Export / Clear Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Debug & Real-Time Logs",
                        style = MaterialTheme.typography.headlineMedium,
                    )
                    Text(
                        text = "${logs.size} lines • ${formatBytes(diskSizeBytes)} / 5 MB rolling",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(
                    onClick = { viewModel.clearAllLogs() },
                    modifier = Modifier.testTag("clear_logs_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteSweep,
                        contentDescription = "Clear Logs",
                        tint = MaterialTheme.colorScheme.error,
                    )
                }
            }

            // Download-Only Scope Selector + Export Actions
            ExpressiveSpringCard(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Download Only Mode",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "$matchingExportCount entries in scope",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        LogExportScope.entries.forEach { scope ->
                            FilterChip(
                                selected = uiState.logExportScope == scope,
                                onClick = { viewModel.setLogExportScope(scope) },
                                label = { Text(scope.chipLabel) },
                                modifier = Modifier.testTag("export_scope_${scope.fileSuffix}"),
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val actionLabel = if (uiState.logExportScope == LogExportScope.ALL) {
                            "Share All"
                        } else {
                            "Share ${uiState.logExportScope.chipLabel}"
                        }
                        Button(
                            onClick = {
                                viewModel.buildShareLogIntent("log")?.let { shareIntent ->
                                    val chooser = Intent.createChooser(
                                        shareIntent,
                                        context.getString(R.string.debug_log_share_title),
                                    )
                                    context.startActivity(chooser)
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("share_log_button"),
                            shape = RoundedCornerShape(16.dp),
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(actionLabel, maxLines = 1)
                        }

                        FilledTonalButton(
                            onClick = {
                                val fileName = "mozuku_${uiState.logExportScope.fileSuffix}.txt"
                                saveTxtLauncher.launch(fileName)
                            },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("save_txt_log_button"),
                            shape = RoundedCornerShape(16.dp),
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Save .TXT")
                        }

                        OutlinedButton(
                            onClick = { viewModel.clearAllLogs() },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("clear_logs_text_button"),
                            shape = RoundedCornerShape(16.dp),
                        ) {
                            Text("Clear")
                        }
                    }
                }
            }

            // Previous Crash Snapshot Card
            AnimatedVisibility(visible = hasPreviousCrash) {
                val crashText = remember(hasPreviousCrash) {
                    MozukuLog.readLatestCrashReport().orEmpty()
                }
                ExpressiveSpringCard(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Last Uncaught Crash Preserved on Disk",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                            OutlinedButton(
                                onClick = { viewModel.dismissCrashBanner() },
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Text("Dismiss")
                            }
                        }
                        Text(
                            text = crashText.lines().take(6).joinToString("\n"),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                }
            }

            // Diagnostic Command Runner + Probes
            ExpressiveSpringCard(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedTextField(
                            value = commandText,
                            onValueChange = { commandText = it },
                            leadingIcon = { Icon(Icons.Rounded.Terminal, contentDescription = null) },
                            label = { Text("Run diagnostic command") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("debug_command_input"),
                        )
                        FilledTonalButton(
                            onClick = { viewModel.runDiagnosticCommand(commandText) },
                            enabled = !uiState.isRunningCommand,
                            modifier = Modifier
                                .height(54.dp)
                                .testTag("run_command_button"),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = "Run command")
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilledTonalButton(
                            onClick = { viewModel.runSystemProbe() },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("probe_binder_chip"),
                        ) {
                            Icon(Icons.Rounded.Memory, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("System Probe")
                        }
                        FilledTonalButton(
                            onClick = { viewModel.startWirelessPairingWatcher() },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("probe_mdns_chip"),
                        ) {
                            Text("mDNS Probe")
                        }
                        FilledTonalButton(
                            onClick = { viewModel.runDiagnosticCommand("env") },
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Text("env")
                        }
                        FilledTonalButton(
                            onClick = { viewModel.runDiagnosticCommand("network") },
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Text("network")
                        }
                        OutlinedButton(
                            onClick = { viewModel.triggerNonFatalTestException() },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("test_silent_error_button"),
                        ) {
                            Icon(Icons.Rounded.BugReport, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Test Error")
                        }
                    }

                    Text(
                        text = uiState.lastCommandOutput,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary,
                        maxLines = 4,
                    )
                }
            }

            // Search & Level Filter Chips
            OutlinedTextField(
                value = uiState.logSearchQuery,
                onValueChange = { viewModel.updateLogSearchQuery(it) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                placeholder = { Text("Filter logs by tag or message...") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("log_search_input"),
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilterChip(
                    selected = uiState.selectedLogFilter == null,
                    onClick = { viewModel.setLogFilter(null) },
                    label = { Text("ALL") },
                )
                LogLevel.entries.forEach { lvl ->
                    FilterChip(
                        selected = uiState.selectedLogFilter == lvl,
                        onClick = {
                            viewModel.setLogFilter(if (uiState.selectedLogFilter == lvl) null else lvl)
                        },
                        label = { Text(lvl.name) },
                    )
                }
                FilterChip(
                    selected = uiState.autoScrollLogs,
                    onClick = { viewModel.toggleAutoScrollLogs(!uiState.autoScrollLogs) },
                    label = { Text("Auto-Scroll") },
                )
            }

            // Live Scrolling Terminal Container
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                tonalElevation = 1.dp,
            ) {
                if (logs.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "No log entries match your filter.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("debug_log_list"),
                        contentPadding = PaddingValues(start = 12.dp, top = 12.dp, end = 12.dp, bottom = 72.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(logs, key = { it.id }) { entry ->
                            LogRow(entry = entry)
                        }
                    }
                }
            }
        }

        ExpressiveScrollToTopFab(
            visible = showScrollToTop,
            onClick = {
                viewModel.toggleAutoScrollLogs(false)
                coroutineScope.launch { listState.animateScrollToItem(0) }
            },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 22.dp, bottom = 22.dp),
            testTag = "debug_scroll_to_top_fab",
        )
    }
}

@Composable
private fun LogRow(entry: LogEntry) {
    val badgeColor = when (entry.level) {
        LogLevel.ERROR, LogLevel.CRASH -> MaterialTheme.colorScheme.error
        LogLevel.WARN -> Color(0xFFFFC857)
        LogLevel.INFO -> MaterialTheme.colorScheme.secondary
        LogLevel.LOGCAT -> MaterialTheme.colorScheme.tertiary
        LogLevel.DEBUG -> MaterialTheme.colorScheme.primary
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = entry.timestamp.substringAfter(" "),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "[${entry.level.shortCode}/${entry.source}]",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = badgeColor,
            )
            Text(
                text = entry.tag,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        Text(
            text = entry.message,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f),
        )
    }
}

private fun formatBytes(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return "${DecimalFormat("#.#").format(kb)} KB"
    return "${DecimalFormat("#.##").format(kb / 1024.0)} MB"
}
