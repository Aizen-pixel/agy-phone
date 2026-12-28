package com.agyphone.assistant.ui.panels

import android.net.Uri
import android.view.ViewGroup
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PanTool
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.agyphone.assistant.data.AppContainer
import com.agyphone.assistant.ui.theme.AmoledBlack
import com.agyphone.assistant.ui.theme.ElectricCyan
import com.agyphone.assistant.ui.theme.ElectricCyanContainer
import com.agyphone.assistant.ui.theme.EmergencyRed
import com.agyphone.assistant.ui.theme.StatusAmber
import com.agyphone.assistant.ui.theme.StatusGreen
import com.agyphone.assistant.ui.theme.StatusGreenContainer
import com.agyphone.assistant.ui.theme.SurfaceBorder
import com.agyphone.assistant.ui.theme.SurfaceDark
import com.agyphone.assistant.ui.theme.SurfaceElevated
import com.agyphone.assistant.ui.theme.TextMuted
import com.agyphone.assistant.ui.theme.TextPrimary
import com.agyphone.assistant.ui.theme.TextSecondary
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BuiltInBrowserSheet(
    initialUrl: String? = null,
    onDismiss: () -> Unit,
    onAttachScreenshot: (Uri) -> Unit,
) {
    val browser = AppContainer.inAppBrowser
    val currentUrl by browser.currentUrl.collectAsState()
    val pageTitle by browser.pageTitle.collectAsState()
    val isLoading by browser.isLoading.collectAsState()
    val userControl by browser.userControlActive.collectAsState()
    val isAgentDriving by browser.isAgentDriving.collectAsState()
    val consoleLogs by browser.consoleLogs.collectAsState()

    var urlInput by remember(currentUrl) { mutableStateOf(currentUrl.takeUnless { it == "about:blank" } ?: "") }
    var showConsole by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    DisposableEffect(Unit) {
        onDispose { browser.detachFromParent() }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SurfaceDark,
        dragHandle = null,
        shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.92f)
                .background(AmoledBlack)
        ) {
            // Top Header & URL bar
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SurfaceDark)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = pageTitle.ifBlank { "Built-in Browser" },
                        color = TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )

                    // Take Control / Hand Back pill
                    Surface(
                        color = if (userControl) StatusGreenContainer else if (isAgentDriving) ElectricCyanContainer else SurfaceElevated,
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(
                            1.dp,
                            if (userControl) StatusGreen.copy(alpha = 0.5f)
                            else if (isAgentDriving) ElectricCyan.copy(alpha = 0.5f)
                            else SurfaceBorder,
                        ),
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { browser.setUserControl(!userControl) }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        ) {
                            Icon(
                                imageVector = if (userControl) Icons.Rounded.PanTool else Icons.Rounded.SmartToy,
                                contentDescription = null,
                                tint = if (userControl) StatusGreen else ElectricCyan,
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = if (userControl) "Hand Back" else if (isAgentDriving) "Agent Driving" else "Take Control",
                                color = if (userControl) StatusGreen else TextPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }

                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close Browser",
                        tint = TextSecondary,
                        modifier = Modifier
                            .size(22.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { onDismiss() }
                    )
                }

                // URL Input + Navigation controls
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    BrowserIconBtn(Icons.AutoMirrored.Rounded.ArrowBack, "Back") { browser.goBack() }
                    BrowserIconBtn(Icons.AutoMirrored.Rounded.ArrowForward, "Forward") { browser.goForward() }
                    BrowserIconBtn(Icons.Rounded.Refresh, "Reload") { browser.reload() }

                    Box(
                        contentAlignment = Alignment.CenterStart,
                        modifier = Modifier
                            .weight(1f)
                            .height(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(SurfaceElevated)
                            .padding(horizontal = 10.dp),
                    ) {
                        BasicTextField(
                            value = urlInput,
                            onValueChange = { urlInput = it },
                            singleLine = true,
                            textStyle = TextStyle(
                                color = TextPrimary,
                                fontSize = 12.5.sp,
                                fontFamily = FontFamily.Monospace,
                            ),
                            cursorBrush = SolidColor(ElectricCyan),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                            keyboardActions = KeyboardActions(
                                onGo = { browser.navigateUser(urlInput) }
                            ),
                            modifier = Modifier.fillMaxWidth(),
                            decorationBox = { inner ->
                                if (urlInput.isEmpty()) {
                                    Text("https:// or localhost:3000", color = TextMuted, fontSize = 12.sp)
                                }
                                inner()
                            }
                        )
                    }

                    BrowserIconBtn(Icons.Rounded.CameraAlt, "Send Screenshot to Chat") {
                        scope.launch {
                            runCatching {
                                val (_, file) = browser.captureScreenshot()
                                onAttachScreenshot(Uri.fromFile(file))
                                onDismiss()
                            }
                        }
                    }

                    Surface(
                        color = if (showConsole) ElectricCyanContainer else SurfaceElevated,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .height(32.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { showConsole = !showConsole }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(horizontal = 8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Terminal,
                                contentDescription = "Console",
                                tint = if (showConsole) ElectricCyan else TextSecondary,
                                modifier = Modifier.size(14.dp),
                            )
                            if (consoleLogs.isNotEmpty()) {
                                Text(
                                    text = "${consoleLogs.size}",
                                    color = if (consoleLogs.any { it.level == "ERROR" }) EmergencyRed else TextSecondary,
                                    fontSize = 11.sp,
                                )
                            }
                        }
                    }
                }
            }

            if (isLoading) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp),
                    color = ElectricCyan,
                    trackColor = SurfaceDark,
                    gapSize = 0.dp,
                )
            } else {
                HorizontalDivider(thickness = 0.5.dp, color = SurfaceBorder)
            }

            // Live Chromium WebView
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                AndroidView(
                    factory = { ctx ->
                        browser.obtainWebView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                            )
                            val target = when {
                                !initialUrl.isNullOrBlank() -> initialUrl
                                currentUrl == "about:blank" -> "https://www.google.com"
                                else -> null
                            }
                            if (!target.isNullOrBlank()) {
                                urlInput = target
                                browser.navigateUser(target)
                            }
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }

            // Optional Console Drawer
            if (showConsole) {
                HorizontalDivider(thickness = 1.dp, color = SurfaceBorder)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(170.dp)
                        .background(SurfaceDark)
                        .padding(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "JS Console (${consoleLogs.size})",
                            color = TextPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "Clear",
                            color = ElectricCyan,
                            fontSize = 11.5.sp,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { browser.clearConsoleLogs() }
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    if (consoleLogs.isEmpty()) {
                        Text("No console output yet.", color = TextMuted, fontSize = 11.5.sp)
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            items(consoleLogs.reversed()) { log ->
                                val col = when (log.level) {
                                    "ERROR" -> EmergencyRed
                                    "WARNING" -> StatusAmber
                                    else -> TextSecondary
                                }
                                Text(
                                    text = "[${log.level}] ${log.message} (${log.source})",
                                    color = col,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    lineHeight = 15.sp,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BrowserIconBtn(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    desc: String,
    onClick: () -> Unit,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(32.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(SurfaceElevated)
            .clickable(onClick = onClick),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = desc,
            tint = TextSecondary,
            modifier = Modifier.size(16.dp),
        )
    }
}
