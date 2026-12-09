package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.Cake
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.IntroGateStage
import com.example.ui.MozukuUiState
import com.example.ui.MozukuViewModel
import com.example.ui.components.DualToneBadge
import com.example.ui.components.ExpressivePillButton
import com.example.ui.components.ExpressivePillChip
import com.example.ui.components.ExpressiveScallopBadge
import com.example.ui.components.ExpressiveSpringCard
import com.example.ui.components.ExpressiveWavyProgress
import com.example.ui.components.OrionBackdropCanvas
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Full-screen Orion-inspired Animated Intro, Profile (Username + Birthday),
 * and Pre-Access Guided Setup Gate that must be completed before accessing the full app.
 */
@Composable
fun OnboardingGateScreen(
    uiState: MozukuUiState,
    viewModel: MozukuViewModel,
    modifier: Modifier = Modifier,
) {
    if (uiState.introStage != IntroGateStage.INTRO) {
        BackHandler {
            val prev = when (uiState.introStage) {
                IntroGateStage.PROFILE -> IntroGateStage.INTRO
                IntroGateStage.SETUP_STEPS -> IntroGateStage.PROFILE
                IntroGateStage.INTRO -> IntroGateStage.INTRO
            }
            viewModel.setIntroStage(prev)
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        OrionBackdropCanvas(animate = uiState.expressiveAnimationsEnabled)

        AnimatedContent(
            targetState = uiState.introStage,
            transitionSpec = {
                val forward = targetState.ordinal >= initialState.ordinal
                (slideInHorizontally(
                    animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy)
                ) { if (forward) it / 3 else -it / 3 } + fadeIn()) togetherWith
                    (slideOutHorizontally { if (forward) -it / 3 else it / 3 } + fadeOut())
            },
            modifier = Modifier.fillMaxSize(),
            label = "introGateTransition",
        ) { stage ->
            when (stage) {
                IntroGateStage.INTRO -> AnimatedWelcomeIntro(
                    onGetStarted = { viewModel.setIntroStage(IntroGateStage.PROFILE) },
                    onOpenOptions = { viewModel.setOptionsStudioVisible(true) },
                )

                IntroGateStage.PROFILE -> ProfileGateStep(
                    initialUsername = uiState.username,
                    initialBirthdayMillis = uiState.birthdayMillis,
                    onBack = { viewModel.setIntroStage(IntroGateStage.INTRO) },
                    onSaveAndContinue = { name, bday ->
                        viewModel.saveProfile(name, bday)
                        viewModel.setIntroStage(IntroGateStage.SETUP_STEPS)
                    },
                )

                IntroGateStage.SETUP_STEPS -> SetupWizardScreen(
                    uiState = uiState,
                    viewModel = viewModel,
                    headerNote = if (uiState.username.isNotBlank()) {
                        "Almost there, @${uiState.username}! Complete these 3 steps to unlock Mozuku."
                    } else {
                        "Complete these 3 steps before accessing the full app."
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AnimatedWelcomeIntro(
    onGetStarted: () -> Unit,
    onOpenOptions: () -> Unit,
) {
    var step1Visible by remember { mutableStateOf(false) }
    var step2Visible by remember { mutableStateOf(false) }
    var step3Visible by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        step1Visible = true
        delay(160)
        step2Visible = true
        delay(180)
        step3Visible = true
    }

    val logoScale by animateFloatAsState(
        targetValue = if (step1Visible) 1f else 0.55f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow,
        ),
        label = "introLogoScale",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        FilledTonalIconButton(
            onClick = onOpenOptions,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .testTag("intro_options_button"),
        ) {
            Icon(Icons.Rounded.ColorLens, contentDescription = "Options & Theme Studio")
        }

        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Box(modifier = Modifier.scale(logoScale)) {
                ExpressiveScallopBadge(
                    size = 136.dp,
                    badgeColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.28f),
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.mozuku_logo),
                        contentDescription = stringResource(id = R.string.cd_mozuku_logo),
                        modifier = Modifier
                            .size(96.dp)
                            .clip(RoundedCornerShape(28.dp)),
                    )
                }
            }

            AnimatedVisibility(
                visible = step2Visible,
                enter = fadeIn() + slideInVertically(
                    animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy)
                ) { it / 4 },
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ExpressivePillChip(
                        text = "WELCOME TO MOZUKU",
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Text(
                        text = "Mozuku",
                        style = MaterialTheme.typography.displayLarge,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = "Your Orion-styled Shizuku fork for Android 17 & Honor MagicOS 11 — with guided setup, custom themes, and zero guesswork.",
                        style = MaterialTheme.typography.bodyLarge,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            AnimatedVisibility(
                visible = step3Visible,
                enter = fadeIn() + scaleIn(
                    initialScale = 0.92f,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                ),
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        DualToneBadge(
                            label = "STEP 1",
                            value = "Profile & Bday",
                            valueBackground = MaterialTheme.colorScheme.primary,
                            valueContentColor = MaterialTheme.colorScheme.onPrimary,
                        )
                        DualToneBadge(
                            label = "STEP 2",
                            value = "3-Step Pairing",
                            valueBackground = MaterialTheme.colorScheme.secondary,
                            valueContentColor = MaterialTheme.colorScheme.onSecondary,
                        )
                        DualToneBadge(
                            label = "UI",
                            value = "14 Palettes",
                            valueBackground = MaterialTheme.colorScheme.tertiary,
                            valueContentColor = MaterialTheme.colorScheme.onTertiary,
                        )
                    }

                    ExpressiveSpringCard(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Verified,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(id = R.string.creator_attribution),
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Text(
                                    text = "Complete the quick profile & setup steps to unlock all Mozuku tools.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    ExpressivePillButton(
                        onClick = onGetStarted,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("intro_get_started_button"),
                    ) {
                        Icon(Icons.Rounded.RocketLaunch, contentDescription = null)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "Start Introduction",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.width(8.dp))
                        Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProfileGateStep(
    initialUsername: String,
    initialBirthdayMillis: Long,
    onBack: () -> Unit,
    onSaveAndContinue: (String, Long) -> Unit,
) {
    var username by rememberSaveable { mutableStateOf(initialUsername) }
    var birthdayMillis by rememberSaveable { mutableLongStateOf(initialBirthdayMillis) }
    var showDatePicker by remember { mutableStateOf(false) }

    LaunchedEffect(initialUsername) {
        if (username.isBlank() && initialUsername.isNotBlank()) {
            username = initialUsername
        }
    }
    LaunchedEffect(initialBirthdayMillis) {
        if (birthdayMillis == 0L && initialBirthdayMillis > 0L) {
            birthdayMillis = initialBirthdayMillis
        }
    }

    val formattedBirthday = remember(birthdayMillis) {
        formatBirthday(birthdayMillis)
    }
    val canContinue = username.trim().length >= 2 && birthdayMillis > 0L

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = if (birthdayMillis > 0L) birthdayMillis else 1104537600000L
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { birthdayMillis = it }
                        showDatePicker = false
                    },
                    modifier = Modifier.testTag("bday_confirm_button"),
                ) {
                    Text("Save Birthday")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Cancel")
                }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 580.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "PRE-ACCESS STEP 1 OF 2",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = "Set Your Username & Birthday",
                    style = MaterialTheme.typography.headlineLarge,
                )
                ExpressiveWavyProgress(progress = 0.5f)
            }

            ExpressiveSpringCard(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Person,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(30.dp),
                        )
                        Column {
                            Text(
                                text = "Personalize Mozuku",
                                style = MaterialTheme.typography.titleLarge,
                            )
                            Text(
                                text = "Stored locally on your device via DataStore.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    OutlinedTextField(
                        value = username,
                        onValueChange = { if (it.length <= 24) username = it },
                        label = { Text("Username") },
                        placeholder = { Text("e.g. Yuangames77") },
                        leadingIcon = { Icon(Icons.Rounded.AlternateEmail, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("profile_username_input"),
                    )

                    ExpressiveSpringCard(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        onClick = { showDatePicker = true },
                        modifier = Modifier.testTag("profile_bday_picker_card"),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Cake,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Birthday",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = if (birthdayMillis > 0L) formattedBirthday else "Tap to choose your birthday",
                                    style = MaterialTheme.typography.titleMedium,
                                )
                            }
                            FilledTonalButton(
                                onClick = { showDatePicker = true },
                                shape = RoundedCornerShape(14.dp),
                            ) {
                                Icon(Icons.Rounded.CalendarMonth, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Pick")
                            }
                        }
                    }

                    if (username.trim().isNotEmpty()) {
                        ExpressivePillChip(
                            text = "Preview: Welcome, @${username.trim()}!" +
                                if (birthdayMillis > 0L) " • 🎂 $formattedBirthday" else "",
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onBack,
                    modifier = Modifier
                        .height(54.dp)
                        .testTag("profile_back_button"),
                    shape = RoundedCornerShape(20.dp),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Back")
                }

                ExpressivePillButton(
                    onClick = { onSaveAndContinue(username, birthdayMillis) },
                    enabled = canContinue,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("profile_next_button"),
                ) {
                    Text(
                        text = if (canContinue) "Next: Setup Steps" else "Enter Username & Birthday",
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Spacer(Modifier.width(8.dp))
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null)
                }
            }
        }
    }
}

fun formatBirthday(millis: Long): String {
    if (millis <= 0L) return "Not set"
    val formatter = SimpleDateFormat("MMM dd, yyyy", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }
    return formatter.format(Date(millis))
}
