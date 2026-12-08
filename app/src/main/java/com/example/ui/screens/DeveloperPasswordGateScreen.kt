package com.example.ui.screens

import android.app.Activity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.audio.MozukuSfxEngine
import com.example.audio.UiSfxPreset
import com.example.security.DeveloperVault
import com.example.ui.MozukuUiState
import com.example.ui.MozukuViewModel
import com.example.ui.components.DualToneBadge
import com.example.ui.components.ExpressivePillButton
import com.example.ui.components.ExpressivePillChip
import com.example.ui.components.ExpressiveRingGauge
import com.example.ui.components.ExpressiveScallopBadge
import com.example.ui.components.ExpressiveSpringCard
import com.example.ui.components.OrionBackdropCanvas
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * First-open Developer Mode Owner Gate.
 * Verifies the owner passphrase against a salted 1024-round SHA-256 digest in DeveloperVault.
 * Three wrong attempts trigger immediate cache + app data self-destruct wipe and process exit.
 */
@Composable
fun DeveloperPasswordGateScreen(
    uiState: MozukuUiState,
    viewModel: MozukuViewModel,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var passwordInput by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    val shakeOffset = remember { Animatable(0f) }

    val remaining = (DeveloperVault.MAX_PASSWORD_ATTEMPTS - uiState.devFailedAttempts).coerceIn(0, 3)

    LaunchedEffect(uiState.devFailedAttempts) {
        if (uiState.devFailedAttempts in 1 until DeveloperVault.MAX_PASSWORD_ATTEMPTS) {
            for (delta in listOf(22f, -22f, 14f, -14f, 0f)) {
                shakeOffset.animateTo(
                    targetValue = delta,
                    animationSpec = spring(stiffness = Spring.StiffnessHigh),
                )
            }
        }
    }

    LaunchedEffect(uiState.isSelfDestructing) {
        if (uiState.isSelfDestructing) {
            MozukuSfxEngine.play(UiSfxPreset.SELF_DESTRUCT_SIREN, force = true)
            delay(1100L)
            viewModel.finalizeSelfDestructWipe()
            (context as? Activity)?.finishAffinity()
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        OrionBackdropCanvas(animate = uiState.expressiveAnimationsEnabled)

        Column(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 24.dp)
                .offset { IntOffset(shakeOffset.value.roundToInt(), 0) },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            ExpressiveScallopBadge(
                size = 112.dp,
                badgeColor = if (uiState.isSelfDestructing) {
                    MaterialTheme.colorScheme.error.copy(alpha = 0.42f)
                } else {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.34f)
                },
            ) {
                Image(
                    painter = painterResource(id = R.drawable.mozuku_logo),
                    contentDescription = stringResource(id = R.string.cd_mozuku_logo),
                    modifier = Modifier
                        .size(76.dp)
                        .clip(RoundedCornerShape(22.dp)),
                )
            }

            ExpressivePillChip(
                text = if (uiState.isSelfDestructing) "SELF-DESTRUCT ACTIVE" else "DEVELOPER PRE-RELEASE GATE",
                containerColor = if (uiState.isSelfDestructing) {
                    MaterialTheme.colorScheme.errorContainer
                } else {
                    MaterialTheme.colorScheme.primaryContainer
                },
                contentColor = if (uiState.isSelfDestructing) {
                    MaterialTheme.colorScheme.onErrorContainer
                } else {
                    MaterialTheme.colorScheme.onPrimaryContainer
                },
            )

            Text(
                text = if (uiState.isSelfDestructing) {
                    "Self-Destruct Sequence"
                } else {
                    "Mozuku Owner Access"
                },
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )

            Text(
                text = if (uiState.isSelfDestructing) {
                    "3 incorrect attempts reached. Wiping Mozuku app data, logs, and cache cleanly..."
                } else {
                    "Enter the owner developer password to access Mozuku's diagnostics, SFX engine, and Android 17 build tools."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )

            AnimatedVisibility(visible = uiState.isSelfDestructing) {
                ExpressiveSpringCard(containerColor = MaterialTheme.colorScheme.errorContainer) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteForever,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(30.dp),
                        )
                        Text(
                            text = "Purging cacheDir, filesDir, logs, and DataStore preferences...",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                }
            }

            if (!uiState.isSelfDestructing) {
                ExpressiveSpringCard(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            ExpressiveRingGauge(
                                progress = remaining / 3f,
                                centerLabel = "$remaining/3",
                                subLabel = "TRIES",
                                size = 78.dp,
                                activeColor = when (remaining) {
                                    3 -> MaterialTheme.colorScheme.primary
                                    2 -> MaterialTheme.colorScheme.tertiary
                                    else -> MaterialTheme.colorScheme.error
                                },
                            )
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(start = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                DualToneBadge(
                                    label = "VAULT",
                                    value = "SHA-256 x1024",
                                    valueBackground = MaterialTheme.colorScheme.secondary,
                                    valueContentColor = MaterialTheme.colorScheme.onSecondary,
                                    icon = Icons.Rounded.Shield,
                                )
                                Text(
                                    text = if (remaining == 1) {
                                        "Final warning: 1 wrong try wipes app data & cache!"
                                    } else {
                                        "3 wrong attempts erase app data & cache automatically."
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (remaining == 1) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                )
                            }
                        }

                        val submitAttempt = {
                            val ok = viewModel.submitDeveloperPassword(passwordInput)
                            if (!ok) {
                                passwordInput = ""
                                statusMessage = "Incorrect password."
                            }
                        }

                        OutlinedTextField(
                            value = passwordInput,
                            onValueChange = {
                                passwordInput = it
                                statusMessage = null
                            },
                            label = { Text("Owner Password") },
                            placeholder = { Text("Enter developer passphrase") },
                            leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null) },
                            trailingIcon = {
                                IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                    Icon(
                                        imageVector = if (passwordVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        contentDescription = "Toggle password visibility",
                                    )
                                }
                            },
                            singleLine = true,
                            visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                imeAction = ImeAction.Done,
                            ),
                            keyboardActions = KeyboardActions(onDone = { submitAttempt() }),
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("owner_password_input"),
                        )

                        if (statusMessage != null) {
                            Text(
                                text = statusMessage!!,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }

                        ExpressivePillButton(
                            onClick = submitAttempt,
                            enabled = passwordInput.isNotEmpty(),
                            sfxPreset = UiSfxPreset.SUCCESS_CHIME,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("unlock_owner_vault_button"),
                        ) {
                            Icon(Icons.Rounded.Lock, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Unlock Mozuku Developer Mode",
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }
            }
        }
    }
}
