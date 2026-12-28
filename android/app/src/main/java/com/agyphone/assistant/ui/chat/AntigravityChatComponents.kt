package com.agyphone.assistant.ui.chat

import android.annotation.SuppressLint
import android.view.ViewGroup
import android.webkit.WebView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material.icons.rounded.RateReview
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.agyphone.assistant.data.BtwResult
import com.agyphone.assistant.data.DiffSummary
import com.agyphone.assistant.data.InlineArtifactCardData
import com.agyphone.assistant.data.MentionSuggestion
import com.agyphone.assistant.data.PendingUserQuestion
import com.agyphone.assistant.ui.theme.AmoledBlack
import com.agyphone.assistant.ui.theme.BrandBlue
import com.agyphone.assistant.ui.theme.ElectricCyan
import com.agyphone.assistant.ui.theme.ElectricCyanContainer
import com.agyphone.assistant.ui.theme.EmergencyRed
import com.agyphone.assistant.ui.theme.StatusGreen
import com.agyphone.assistant.ui.theme.SurfaceBorder
import com.agyphone.assistant.ui.theme.SurfaceDark
import com.agyphone.assistant.ui.theme.SurfaceElevated
import com.agyphone.assistant.ui.theme.TextMuted
import com.agyphone.assistant.ui.theme.TextPrimary
import com.agyphone.assistant.ui.theme.TextSecondary
import com.agyphone.assistant.ui.theme.VividViolet
import com.agyphone.assistant.ui.theme.VividVioletContainer

@Composable
fun SlashCommandPopup(
    commands: List<SlashCommandSpec>,
    onSelect: (SlashCommandSpec) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (commands.isEmpty()) return
    Surface(
        color = Color(0xFF131219),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, SurfaceBorder),
        shadowElevation = 8.dp,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(max = 220.dp)
    ) {
        LazyColumn(modifier = Modifier.padding(vertical = 4.dp)) {
            items(commands.take(18), key = { it.command }) { spec ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelect(spec) }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = spec.command,
                        color = if (spec.isSkill) VividViolet else ElectricCyan,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = FontFamily.Monospace,
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = spec.description,
                        color = TextSecondary,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
fun MentionPopup(
    suggestions: List<MentionSuggestion>,
    onSelect: (MentionSuggestion) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (suggestions.isEmpty()) return
    Surface(
        color = Color(0xFF131219),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, SurfaceBorder),
        shadowElevation = 8.dp,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(max = 200.dp)
    ) {
        LazyColumn(modifier = Modifier.padding(vertical = 4.dp)) {
            items(suggestions.take(15)) { item ->
                val tagColor = when (item.kind) {
                    "skill" -> VividViolet
                    "rule" -> StatusGreen
                    "mcp" -> Color(0xFFFDD663)
                    else -> ElectricCyan
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelect(item) }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Surface(
                        color = tagColor.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(5.dp),
                    ) {
                        Text(
                            text = item.kind.uppercase(),
                            color = tagColor,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = item.label,
                        color = TextPrimary,
                        fontSize = 12.5.sp,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (item.subtitle.isNotBlank()) {
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = item.subtitle,
                            color = TextMuted,
                            fontSize = 10.5.sp,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun BtwAnswerBanner(
    result: BtwResult?,
    isLoading: Boolean,
    onCopy: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (result == null && !isLoading) return
    Surface(
        color = Color(0xFF141320),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, VividViolet.copy(alpha = 0.45f)),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.AutoAwesome, null, tint = VividViolet, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (isLoading) "/btw running in background…" else "/btw · ${result?.prompt?.take(42).orEmpty()}",
                    color = VividViolet,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (!isLoading && result != null) {
                    Text(
                        text = "Copy",
                        color = ElectricCyan,
                        fontSize = 11.5.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(onClick = onCopy)
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
                Icon(
                    Icons.Rounded.Close,
                    "Dismiss",
                    tint = TextMuted,
                    modifier = Modifier.size(16.dp).clickable(onClick = onDismiss),
                )
            }
            if (isLoading) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CircularProgressIndicator(color = VividViolet, modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                    Text("Checking without interrupting your main chat…", color = TextSecondary, fontSize = 12.sp)
                }
            } else if (result != null) {
                Text(
                    text = result.answer,
                    color = TextPrimary,
                    fontSize = 12.5.sp,
                    lineHeight = 18.sp,
                    maxLines = 8,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun QuotePreviewChip(
    quotedText: String,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = SurfaceElevated,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(0.7.dp, ElectricCyan.copy(alpha = 0.35f)),
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = 6.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
        ) {
            Icon(Icons.Rounded.FormatQuote, null, tint = ElectricCyan, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                text = quotedText.replace("\n", " ").trim(),
                color = TextSecondary,
                fontSize = 11.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Icon(
                Icons.Rounded.Close,
                "Remove quote",
                tint = TextMuted,
                modifier = Modifier.size(15.dp).clickable(onClick = onClear),
            )
        }
    }
}

@Composable
fun InlineDiffPill(
    diff: DiffSummary,
    onReviewClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (diff.filesChanged <= 0) return
    Surface(
        color = Color(0xFF101016),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(0.7.dp, SurfaceBorder),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onReviewClick),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            Text(
                text = "${diff.filesChanged} file${if (diff.filesChanged == 1) "" else "s"} changed",
                color = TextSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
            )
            Spacer(Modifier.width(8.dp))
            Text("+${diff.additions}", color = StatusGreen, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Monospace)
            Spacer(Modifier.width(4.dp))
            Text("-${diff.deletions}", color = EmergencyRed, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Monospace)
            Spacer(Modifier.weight(1f))
            Surface(
                color = SurfaceElevated,
                shape = RoundedCornerShape(7.dp),
                border = BorderStroke(0.6.dp, SurfaceBorder),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Icon(Icons.Rounded.RateReview, null, tint = TextPrimary, modifier = Modifier.size(13.dp))
                    Text("Review", color = TextPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

@Composable
fun InlineAskQuestionCard(
    pending: PendingUserQuestion,
    onSubmit: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val selections = remember(pending.id) { mutableStateMapOf<Int, Set<String>>() }
    var customOther by remember(pending.id) { mutableStateOf("") }

    Surface(
        color = SurfaceDark,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.5f)),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Quiz, null, tint = ElectricCyan, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(8.dp))
                Text("Agy is asking you", color = ElectricCyan, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Icon(Icons.Rounded.Close, "Dismiss", tint = TextMuted, modifier = Modifier.size(18.dp).clickable(onClick = onDismiss))
            }

            pending.questions.forEachIndexed { qIdx, qItem ->
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(qItem.question, color = TextPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                    val chosen = selections[qIdx].orEmpty()
                    qItem.options.forEach { opt ->
                        val isSel = opt in chosen
                        Surface(
                            color = if (isSel) ElectricCyanContainer else SurfaceElevated,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, if (isSel) ElectricCyan else SurfaceBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    if (qItem.isMultiSelect) {
                                        selections[qIdx] = if (isSel) chosen - opt else chosen + opt
                                    } else {
                                        selections[qIdx] = setOf(opt)
                                        // If single question & single select, allow instant submit on second tap or use Submit button
                                    }
                                },
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .background(if (isSel) ElectricCyan else Color.Transparent)
                                        .then(Modifier.padding(1.dp)),
                                ) {
                                    if (isSel) {
                                        Icon(Icons.Rounded.Check, null, tint = AmoledBlack, modifier = Modifier.size(12.dp))
                                    }
                                }
                                Spacer(Modifier.width(8.dp))
                                Text(opt, color = if (isSel) TextPrimary else TextSecondary, fontSize = 12.5.sp)
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = customOther,
                onValueChange = { customOther = it },
                placeholder = { Text("Or type a custom answer…", color = TextMuted, fontSize = 12.sp) },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = ElectricCyan,
                    unfocusedBorderColor = SurfaceBorder,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary,
                    focusedContainerColor = SurfaceElevated,
                    unfocusedContainerColor = SurfaceElevated,
                ),
                modifier = Modifier.fillMaxWidth(),
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(0.4f)) {
                    Text("Skip", fontSize = 12.sp)
                }
                Button(
                    onClick = {
                        val lines = pending.questions.mapIndexed { idx, q ->
                            val picked = selections[idx].orEmpty().joinToString(", ")
                            val ans = picked.ifBlank { customOther.trim() }.ifBlank { q.options.firstOrNull().orEmpty() }
                            "Q: ${q.question}\nA: $ans"
                        }.toMutableList()
                        if (customOther.isNotBlank() && selections.isNotEmpty()) {
                            lines.add("Additional note: ${customOther.trim()}")
                        }
                        onSubmit(lines.joinToString("\n\n"))
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BrandBlue, contentColor = Color.White),
                    modifier = Modifier.weight(0.6f),
                ) {
                    Text("Submit Answer", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun InlineArtifactCard(
    artifact: InlineArtifactCardData,
    onProceed: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = Color(0xFF101017),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, if (artifact.kind == "widget") VividViolet.copy(alpha = 0.45f) else ElectricCyan.copy(alpha = 0.4f)),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (artifact.kind == "widget") Icons.Rounded.Code else Icons.Rounded.Description,
                    contentDescription = null,
                    tint = if (artifact.kind == "widget") VividViolet else ElectricCyan,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(artifact.title, color = TextPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                    Text(artifact.kind.uppercase(), color = TextMuted, fontSize = 10.sp)
                }
                Icon(Icons.Rounded.Close, "Dismiss", tint = TextMuted, modifier = Modifier.size(17.dp).clickable(onClick = onDismiss))
            }

            if (!artifact.html.isNullOrBlank()) {
                val htmlDoc = remember(artifact.html) {
                    if (artifact.html.contains("<html", ignoreCase = true)) {
                        artifact.html
                    } else {
                        "<html><head><meta name='viewport' content='width=device-width,initial-scale=1'><style>body{background:#0B0B10;color:#ECEBF0;font-family:sans-serif;margin:10px;}</style></head><body>${artifact.html}</body></html>"
                    }
                }
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 720)
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            setBackgroundColor(android.graphics.Color.parseColor("#0B0B10"))
                            loadDataWithBaseURL(null, htmlDoc, "text/html", "utf-8", null)
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp)
                        .clip(RoundedCornerShape(10.dp)),
                )
            } else if (artifact.markdown.isNotBlank()) {
                HorizontalDivider(color = SurfaceBorder)
                Text(
                    text = artifact.markdown.take(3000),
                    color = TextSecondary,
                    fontSize = 12.5.sp,
                    lineHeight = 18.sp,
                )
            }

            if (artifact.requestProceed) {
                Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = onProceed,
                        colors = ButtonDefaults.buttonColors(containerColor = BrandBlue, contentColor = Color.White),
                    ) {
                        Text("Proceed", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}
