package com.example.shizuku

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.MozukuPreferencesRepository
import com.example.debug.MozukuLog
import com.example.service.MozukuAdbEngine
import com.example.ui.theme.MozukuTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku
import rikka.shizuku.ShizukuApiConstants

/**
 * Handles Shizuku permission confirmation prompts when third-party apps (such as ZArchiver)
 * call Shizuku.requestPermission(...) or startActivity("moe.shizuku.privileged.api.intent.action.REQUEST_PERMISSION").
 */
class ShizukuPermissionActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        val reqUid = intent.getIntExtra("uid", -1)
        val reqPid = intent.getIntExtra("pid", -1)
        val reqCode = intent.getIntExtra("requestCode", 0)
        val pkgName = intent.getStringExtra("packageName")
            ?: intent.getStringExtra(ShizukuApiConstants.ATTACH_APPLICATION_PACKAGE_NAME)
            ?: callingPackage
            ?: "Unknown package"

        val appLabel = runCatching {
            val ai = packageManager.getApplicationInfo(pkgName, 0)
            packageManager.getApplicationLabel(ai).toString()
        }.getOrDefault(pkgName)

        val repo = MozukuPreferencesRepository(applicationContext)

        setContent {
            val prefs by repo.preferencesFlow.collectAsStateWithLifecycle(
                initialValue = com.example.data.MozukuUserPrefs()
            )
            MozukuTheme(
                surfaceMode = prefs.surfaceMode,
                selectedPaletteIndex = prefs.selectedPaletteIndex,
                useWallpaperColors = prefs.useWallpaperColors,
                customPrimaryHue = prefs.customPrimaryHue,
                customSecondaryHue = prefs.customSecondaryHue,
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.6f),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Surface(
                            modifier = Modifier.widthIn(max = 440.dp),
                            shape = RoundedCornerShape(28.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            tonalElevation = 6.dp,
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                verticalArrangement = Arrangement.spacedBy(16.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        modifier = Modifier.size(48.dp),
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Rounded.Shield,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                            )
                                        }
                                    }
                                    Column {
                                        Text(
                                            text = "Allow $appLabel to use Mozuku?",
                                            style = MaterialTheme.typography.titleLarge,
                                        )
                                        Text(
                                            text = pkgName,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }

                                Text(
                                    text = "This grants Shizuku-compatible ADB shell access (UID 2000) to $appLabel through Mozuku's compatibility bridge.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    OutlinedButton(
                                        onClick = { dispatchDecision(repo, pkgName, reqUid, reqPid, reqCode, allowed = false) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(50.dp),
                                        shape = RoundedCornerShape(18.dp),
                                    ) {
                                        Icon(Icons.Rounded.Close, contentDescription = null)
                                        Spacer(Modifier.width(6.dp))
                                        Text("Deny")
                                    }
                                    Button(
                                        onClick = { dispatchDecision(repo, pkgName, reqUid, reqPid, reqCode, allowed = true) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(50.dp),
                                        shape = RoundedCornerShape(18.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.secondary,
                                            contentColor = MaterialTheme.colorScheme.onSecondary,
                                        ),
                                    ) {
                                        Icon(Icons.Rounded.Check, contentDescription = null)
                                        Spacer(Modifier.width(6.dp))
                                        Text("Allow always")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    @android.annotation.SuppressLint("RestrictedApi")
    private fun dispatchDecision(
        repo: MozukuPreferencesRepository,
        packageName: String,
        uid: Int,
        pid: Int,
        requestCode: Int,
        allowed: Boolean,
    ) {
        CoroutineScope(Dispatchers.IO).launch {
            runCatching {
                repo.setPackageAuthorized(packageName, allowed)
                val allAuthorized = repo.preferencesFlow.first().authorizedPackages
                MozukuAdbEngine.syncAuthorizedPackages(applicationContext, allAuthorized)
                val reply = Bundle().apply {
                    putBoolean(ShizukuApiConstants.REQUEST_PERMISSION_REPLY_ALLOWED, allowed)
                    putBoolean(ShizukuApiConstants.REQUEST_PERMISSION_REPLY_IS_ONETIME, false)
                }
                if (uid > 0 && Shizuku.pingBinder()) {
                    Shizuku.dispatchPermissionConfirmationResult(uid, pid, requestCode, reply)
                }
                MozukuLog.i("ShizukuPerm", "Permission for $packageName (uid=$uid) -> $allowed")
            }.onFailure {
                MozukuLog.recordSilentError("ShizukuPerm", "dispatchDecision", it)
            }
            withContext(Dispatchers.Main) {
                setResult(if (allowed) RESULT_OK else RESULT_CANCELED, Intent())
                finish()
            }
        }
    }
}
