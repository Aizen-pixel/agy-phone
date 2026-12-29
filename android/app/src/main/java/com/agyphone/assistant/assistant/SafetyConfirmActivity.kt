package com.agyphone.assistant.assistant

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.agyphone.assistant.data.AppContainer
import com.agyphone.assistant.ui.theme.AgyPhoneTheme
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
import kotlinx.coroutines.delay

class SafetyConfirmActivity : ComponentActivity() {

    private var requestId: String? = null
    private var resolved = false

    private fun finishWithDecision(allowed: Boolean) {
        if (resolved) return
        resolved = true
        requestId?.let { AppContainer.safetyGuardrails.resolveDecision(it, allowed) }
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppContainer.init(this)

        val id = intent?.getStringExtra(EXTRA_REQUEST_ID)
        val req = id?.let { AppContainer.safetyGuardrails.getPendingRequest(it) }
        if (id == null || req == null) {
            finish()
            return
        }
        requestId = id

        setContent {
            AgyPhoneTheme {
                var secondsLeft by remember { mutableIntStateOf(60) }
                LaunchedEffect(Unit) {
                    while (secondsLeft > 0) {
                        delay(1000L)
                        secondsLeft--
                    }
                    finishWithDecision(false)
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xAA000000))
                        .padding(20.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = SurfaceDark,
                        border = BorderStroke(1.dp, StatusAmber.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(18.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Shield,
                                    contentDescription = null,
                                    tint = StatusAmber,
                                    modifier = Modifier.size(24.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = req.title,
                                        color = TextPrimary,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = "Safety Guardrail · ${req.riskCategory} · ${secondsLeft}s",
                                        color = StatusAmber,
                                        fontSize = 11.5.sp,
                                    )
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = SurfaceElevated,
                                border = BorderStroke(0.6.dp, SurfaceBorder),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.padding(12.dp),
                                ) {
                                    Text(
                                        text = "Tool: ${req.toolName}",
                                        color = TextMuted,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                    )
                                    Text(
                                        text = req.detail,
                                        color = TextPrimary,
                                        fontSize = 13.sp,
                                        lineHeight = 18.sp,
                                    )
                                }
                            }

                            Text(
                                text = "Agy Mobile paused before completing this action. Allow once or deny?",
                                color = TextSecondary,
                                fontSize = 12.sp,
                            )

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                OutlinedButton(
                                    onClick = { finishWithDecision(false) },
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(0.9.dp, EmergencyRed.copy(alpha = 0.6f)),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text("Deny", color = EmergencyRed, fontWeight = FontWeight.SemiBold)
                                }
                                Button(
                                    onClick = { finishWithDecision(true) },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = StatusGreenContainer,
                                        contentColor = StatusGreen,
                                    ),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Spacer(Modifier.width(2.dp))
                                    Text("Allow Once", fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (!resolved && isFinishing) {
            finishWithDecision(false)
        }
    }

    companion object {
        const val EXTRA_REQUEST_ID = "request_id"
    }
}
