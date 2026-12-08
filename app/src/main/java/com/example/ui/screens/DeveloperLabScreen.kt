package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.DevLabSection
import com.example.ui.MozukuUiState
import com.example.ui.MozukuViewModel
import com.example.ui.components.DualToneBadge
import com.example.ui.components.ExpressiveGradientBanner

@Composable
fun DeveloperLabScreen(
    uiState: MozukuUiState,
    viewModel: MozukuViewModel,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ExpressiveGradientBanner {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Science,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(32.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Mozuku Developer Lab",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(top = 4.dp),
                        ) {
                            DualToneBadge(
                                label = "MODE",
                                value = "OWNER UNLOCKED",
                                valueBackground = MaterialTheme.colorScheme.secondary,
                                valueContentColor = MaterialTheme.colorScheme.onSecondary,
                            )
                        }
                    }
                    FilledTonalIconButton(
                        onClick = { viewModel.setOptionsStudioVisible(true) },
                        modifier = Modifier.testTag("devlab_options_button"),
                    ) {
                        Icon(Icons.Rounded.Tune, contentDescription = "Open Options Studio")
                    }
                    FilledTonalIconButton(
                        onClick = { viewModel.lockDeveloperGate() },
                        modifier = Modifier.testTag("devlab_lock_vault_button"),
                    ) {
                        Icon(Icons.Rounded.Lock, contentDescription = "Lock Developer Gate")
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DevLabSection.entries.forEach { section ->
                    FilterChip(
                        selected = uiState.devLabSection == section,
                        onClick = { viewModel.selectDevLabSection(section) },
                        label = { Text(section.label) },
                        modifier = Modifier.testTag("devlab_tab_${section.name.lowercase()}"),
                    )
                }
            }

            AnimatedContent(
                targetState = uiState.devLabSection,
                transitionSpec = {
                    val forward = targetState.ordinal >= initialState.ordinal
                    (slideInHorizontally(
                        animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy)
                    ) { w -> if (forward) w / 4 else -w / 4 } + fadeIn()) togetherWith
                        (slideOutHorizontally { w -> if (forward) -w / 4 else w / 4 } + fadeOut())
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                label = "devLabPanels",
            ) { section ->
                when (section) {
                    DevLabSection.SELF_TESTS -> SelfTestsLogicPanel(uiState, viewModel)
                    DevLabSection.SFX_STUDIO -> SfxTestingPanel(uiState, viewModel)
                    DevLabSection.APP_INFO -> AppInfoPanel(uiState, viewModel)
                    DevLabSection.RUNNER_CMDS -> RunnerCommandsPanel(uiState, viewModel)
                    DevLabSection.UIX_SOURCE -> UixSourcePanel(uiState, viewModel)
                }
            }

            Spacer(Modifier.height(2.dp))
        }
    }
}
