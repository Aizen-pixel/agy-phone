package com.agyphone.assistant.ui.setup

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.agyphone.assistant.data.AuthStatus
import com.agyphone.assistant.data.EngineInstallState
import com.agyphone.assistant.ui.theme.AmoledBlack
import com.agyphone.assistant.ui.theme.BrandBlue
import com.agyphone.assistant.ui.theme.ComposerSurface
import com.agyphone.assistant.ui.theme.ElectricCyan
import com.agyphone.assistant.ui.theme.EmergencyRed
import com.agyphone.assistant.ui.theme.SurfaceBorder
import com.agyphone.assistant.ui.theme.SurfaceDark
import com.agyphone.assistant.ui.theme.SurfaceHighest
import com.agyphone.assistant.ui.theme.TextMuted
import com.agyphone.assistant.ui.theme.TextPrimary
import com.agyphone.assistant.ui.theme.TextSecondary
import java.util.Locale

@Composable
fun EngineInstallCard(
    installState: EngineInstallState,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = SurfaceDark,
        border = BorderStroke(0.7.dp, SurfaceBorder),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Download,
                    contentDescription = null,
                    tint = ElectricCyan,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Install Built-in AI Engine",
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "One-time download — Antigravity CLI, bridge & offline Whisper voice. No PC or Termux required.",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
            }

            when (installState) {
                is EngineInstallState.Downloading -> {
                    val dlMb = installState.downloadedBytes / (1024.0 * 1024.0)
                    val label = if (installState.totalBytes > 0L) {
                        val totMb = installState.totalBytes / (1024.0 * 1024.0)
                        String.format(Locale.US, "Downloading %.1f / %.1f MB · %d%%", dlMb, totMb, installState.percent)
                    } else {
                        String.format(Locale.US, "Downloading %.1f MB…", dlMb)
                    }
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = ElectricCyan
                    )
                    if (installState.totalBytes > 0L) {
                        LinearProgressIndicator(
                            progress = { (installState.percent / 100f).coerceIn(0f, 1f) },
                            color = BrandBlue,
                            trackColor = SurfaceHighest,
                            gapSize = 0.dp,
                            drawStopIndicator = {},
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(999.dp))
                        )
                    } else {
                        LinearProgressIndicator(
                            color = BrandBlue,
                            trackColor = SurfaceHighest,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(999.dp))
                        )
                    }
                    OutlinedButton(
                        onClick = onCancel,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(0.7.dp, SurfaceBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Cancel download", color = TextSecondary)
                    }
                }

                is EngineInstallState.Extracting -> {
                    Text(
                        text = installState.detail,
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricCyan
                    )
                    LinearProgressIndicator(
                        color = BrandBlue,
                        trackColor = SurfaceHighest,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(999.dp))
                    )
                }

                is EngineInstallState.Failed -> {
                    Text(
                        text = installState.message,
                        style = MaterialTheme.typography.labelSmall,
                        color = EmergencyRed
                    )
                    Button(
                        onClick = onDownload,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = BrandBlue,
                            contentColor = Color.White
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Retry Download & Install")
                    }
                }

                else -> {
                    Button(
                        onClick = onDownload,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = BrandBlue,
                            contentColor = Color.White
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Download & Install Engine")
                    }
                }
            }
        }
    }
}

@Composable
fun AntigravitySignInCard(
    authStatus: AuthStatus,
    startingLogin: Boolean,
    completingLogin: Boolean,
    onStartLogin: () -> Unit,
    onCompleteLogin: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var codeDraft by remember { mutableStateOf("") }
    var showCodeInput by remember(authStatus.pendingAuthUrl) {
        mutableStateOf(!authStatus.pendingAuthUrl.isNullOrBlank())
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = SurfaceDark,
        border = BorderStroke(0.7.dp, SurfaceBorder),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.AccountCircle,
                    contentDescription = null,
                    tint = ElectricCyan,
                    modifier = Modifier.size(21.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Sign in to Google Antigravity",
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Sign in with your own Antigravity account to chat & check live quotas.",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
            }

            Button(
                onClick = {
                    showCodeInput = true
                    onStartLogin()
                },
                enabled = !startingLogin && !completingLogin,
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = BrandBlue,
                    contentColor = Color.White
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (startingLogin) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(15.dp),
                        strokeWidth = 2.dp,
                        color = Color.White
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Opening Google Sign-In…")
                } else {
                    Text(if (showCodeInput) "Re-open Google Sign-In" else "Sign in with Google")
                }
            }

            if (showCodeInput) {
                OutlinedTextField(
                    value = codeDraft,
                    onValueChange = { codeDraft = it },
                    singleLine = true,
                    placeholder = {
                        Text(
                            text = "Paste authorization code or callback URL",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )
                    },
                    textStyle = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.Monospace,
                        color = TextPrimary
                    ),
                    trailingIcon = {
                        IconButton(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                val pasted = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty().trim()
                                if (pasted.isNotEmpty()) codeDraft = pasted
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentPaste,
                                contentDescription = "Paste code",
                                tint = ElectricCyan,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    },
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ElectricCyan,
                        unfocusedBorderColor = SurfaceBorder,
                        focusedContainerColor = AmoledBlack,
                        unfocusedContainerColor = AmoledBlack,
                        cursorColor = ElectricCyan
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Button(
                    onClick = { onCompleteLogin(codeDraft) },
                    enabled = codeDraft.isNotBlank() && !completingLogin,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ComposerSurface,
                        contentColor = TextPrimary
                    ),
                    border = BorderStroke(0.8.dp, ElectricCyan.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (completingLogin) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(15.dp),
                            strokeWidth = 2.dp,
                            color = ElectricCyan
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Verifying…", color = ElectricCyan)
                    } else {
                        Text("Complete Sign-In", color = ElectricCyan, fontWeight = FontWeight.Medium)
                    }
                }
            } else {
                TextButton(
                    onClick = { showCodeInput = true },
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text(
                        text = "Already have a code?",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                }
            }
        }
    }
}
