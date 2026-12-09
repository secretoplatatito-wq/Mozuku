package com.example.ui.screens

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.example.data.AppApiScope
import com.example.service.InstalledAppItem
import com.example.ui.AppsSectionTab
import com.example.ui.MozukuUiState
import com.example.ui.MozukuViewModel
import com.example.ui.components.ExpressivePillChip
import com.example.ui.components.ExpressiveScrollToTopFab
import com.example.ui.components.ExpressiveSegmentedPillTabs
import com.example.ui.components.ExpressiveSpringCard
import kotlinx.coroutines.launch

@Composable
fun AuthorizedAppsScreen(
    uiState: MozukuUiState,
    viewModel: MozukuViewModel,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    val showScrollToTop by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 2 }
    }

    val myAppsCount = remember(uiState.installedApps) {
        uiState.installedApps.count { !it.isSystemApp }
    }
    val hiddenAppsCount = remember(uiState.installedApps) {
        uiState.installedApps.count { it.isSystemApp }
    }

    val visibleApps = remember(
        uiState.installedApps,
        uiState.appSearchQuery,
        uiState.appsSectionTab,
    ) {
        val query = uiState.appSearchQuery.trim()
        val wantSystem = uiState.appsSectionTab == AppsSectionTab.HIDDEN_APPS
        uiState.installedApps.filter { app ->
            val tabMatch = app.isSystemApp == wantSystem
            val queryMatch = query.isEmpty() ||
                app.appName.contains(query, ignoreCase = true) ||
                app.packageName.contains(query, ignoreCase = true)
            tabMatch && queryMatch
        }
    }

    LaunchedEffect(uiState.appsSectionTab) {
        if (listState.firstVisibleItemIndex > 0) {
            listState.scrollToItem(0)
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize()
                .padding(horizontal = 20.dp),
        ) {
            Spacer(modifier = Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text(
                        text = "Authorized Apps",
                        style = MaterialTheme.typography.headlineMedium,
                    )
                    Text(
                        text = "${uiState.authorizedPackages.size} authorized • ${visibleApps.size} shown",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(
                    onClick = { viewModel.loadInstalledApps() },
                    modifier = Modifier.testTag("refresh_apps_button"),
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh installed apps")
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = if (uiState.service.shizukuBinderActive) {
                    MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (uiState.service.shizukuBinderActive) {
                                "Mozuku Core Active (Built-in UID-${uiState.service.shizukuServerUid} • API v${uiState.service.shizukuApiVersion})"
                            } else {
                                "Mozuku Built-in Core Standby"
                            },
                            style = MaterialTheme.typography.labelLarge,
                        )
                        Text(
                            text = if (uiState.service.shizukuBinderActive) {
                                "Toggle apps below — Mozuku powers ZArchiver & Shizuku clients directly with no external app needed."
                            } else {
                                "Mozuku IS your standalone UID-2000 engine. Pair 'mozuku' once and tap Start."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (!uiState.service.shizukuBinderActive) {
                        FilledTonalButton(
                            onClick = { viewModel.completeSetupAndStart() },
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Text("Start")
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Orion-style My Apps / Hidden Apps segmented pill tabs
            ExpressiveSegmentedPillTabs(
                items = AppsSectionTab.entries,
                selectedItem = uiState.appsSectionTab,
                labelOf = { tab ->
                    when (tab) {
                        AppsSectionTab.MY_APPS -> "My Apps ($myAppsCount)"
                        AppsSectionTab.HIDDEN_APPS -> "Hidden Apps ($hiddenAppsCount)"
                    }
                },
                onSelect = { viewModel.selectAppsSectionTab(it) },
                modifier = Modifier.testTag("apps_section_tabs"),
            )

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = uiState.appSearchQuery,
                onValueChange = { viewModel.updateAppSearchQuery(it) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                placeholder = { Text("Search apps or package name...") },
                singleLine = true,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("apps_search_input"),
            )

            Spacer(modifier = Modifier.height(10.dp))

            if (uiState.isLoadingApps) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            } else if (visibleApps.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Apps,
                            contentDescription = null,
                            modifier = Modifier.size(48.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "No matching apps in ${uiState.appsSectionTab.label}",
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(visibleApps, key = { it.packageName }) { app ->
                        val activeScopes = uiState.packageScopes[app.packageName] ?: AppApiScope.ALL_IDS
                        AppAuthorizationRow(
                            modifier = Modifier.animateItem(
                                fadeInSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                placementSpec = spring(
                                    dampingRatio = Spring.DampingRatioLowBouncy,
                                    stiffness = Spring.StiffnessMediumLow,
                                ),
                            ),
                            app = app,
                            isAuthorized = app.packageName in uiState.authorizedPackages,
                            activeScopes = activeScopes,
                            onToggle = { checked ->
                                viewModel.togglePackageAuthorized(app.packageName, checked)
                            },
                            onToggleScope = { scopeId ->
                                viewModel.togglePackageScope(app.packageName, scopeId)
                            },
                        )
                    }
                }
            }
        }

        // Animated scroll-to-top FAB (appears on scroll down in both My Apps & Hidden Apps)
        ExpressiveScrollToTopFab(
            visible = showScrollToTop,
            onClick = {
                coroutineScope.launch {
                    listState.animateScrollToItem(0)
                }
            },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 22.dp, bottom = 22.dp),
            testTag = "apps_scroll_to_top_fab",
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AppAuthorizationRow(
    app: InstalledAppItem,
    isAuthorized: Boolean,
    activeScopes: Set<String>,
    onToggle: (Boolean) -> Unit,
    onToggleScope: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val bitmap = remember(app.packageName) {
        runCatching { app.icon?.toBitmap(96, 96)?.asImageBitmap() }.getOrNull()
    }

    ExpressiveSpringCard(
        modifier = modifier,
        selected = isAuthorized,
        containerColor = if (isAuthorized) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        border = if (isAuthorized) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
        } else {
            null
        },
        onClick = { onToggle(!isAuthorized) },
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap,
                        contentDescription = "${app.appName} icon",
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(14.dp)),
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Apps,
                        contentDescription = null,
                        modifier = Modifier.size(44.dp),
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = app.appName,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${app.packageName} • v${app.versionName}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (app.hasShizukuProvider) {
                        ExpressivePillChip(
                            text = "Shizuku Client",
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                    }
                }

                Switch(
                    checked = isAuthorized,
                    onCheckedChange = onToggle,
                    modifier = Modifier.testTag("switch_${app.packageName}"),
                )
            }

            if (isAuthorized) {
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    AppApiScope.entries.forEach { scope ->
                        FilterChip(
                            selected = activeScopes.contains(scope.id),
                            onClick = { onToggleScope(scope.id) },
                            label = { Text(scope.label, style = MaterialTheme.typography.labelSmall) },
                        )
                    }
                }
            }
        }
    }
}
