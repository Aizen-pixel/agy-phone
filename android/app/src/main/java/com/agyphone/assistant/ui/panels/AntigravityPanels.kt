package com.agyphone.assistant.ui.panels

import android.annotation.SuppressLint
import android.view.ViewGroup
import android.webkit.WebView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.agyphone.assistant.data.AppContainer
import com.agyphone.assistant.data.ArtifactEntry
import com.agyphone.assistant.data.DiffSnapshot
import com.agyphone.assistant.data.RuleFileInfo
import com.agyphone.assistant.data.SshHostEntry
import com.agyphone.assistant.data.SwarmBoardSnapshot
import com.agyphone.assistant.data.TerminalResult
import com.agyphone.assistant.data.WorkspaceFileEntry
import com.agyphone.assistant.ui.chat.SlashCommandCatalog
import com.agyphone.assistant.ui.theme.AmoledBlack
import com.agyphone.assistant.ui.theme.BrandBlue
import com.agyphone.assistant.ui.theme.ElectricCyan
import com.agyphone.assistant.ui.theme.ElectricCyanContainer
import com.agyphone.assistant.ui.theme.EmergencyRed
import com.agyphone.assistant.ui.theme.EmergencyRedContainer
import com.agyphone.assistant.ui.theme.StatusAmber
import com.agyphone.assistant.ui.theme.StatusGreen
import com.agyphone.assistant.ui.theme.StatusGreenContainer
import com.agyphone.assistant.ui.theme.SurfaceBorder
import com.agyphone.assistant.ui.theme.SurfaceDark
import com.agyphone.assistant.ui.theme.SurfaceElevated
import com.agyphone.assistant.ui.theme.TextMuted
import com.agyphone.assistant.ui.theme.TextPrimary
import com.agyphone.assistant.ui.theme.TextSecondary
import com.agyphone.assistant.ui.theme.VividViolet
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
private fun PanelHeader(
    title: String,
    subtitle: String? = null,
    onRefresh: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, color = TextMuted, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (onRefresh != null) {
            Icon(
                imageVector = Icons.Rounded.Refresh,
                contentDescription = "Refresh",
                tint = TextSecondary,
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onRefresh)
            )
            Spacer(Modifier.width(10.dp))
        }
        Icon(
            imageVector = Icons.Rounded.Close,
            contentDescription = "Close",
            tint = TextSecondary,
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .clickable(onClick = onDismiss)
        )
    }
}

@Composable
private fun PanelTabStrip(
    tabs: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(bottom = 10.dp),
    ) {
        tabs.forEachIndexed { idx, label ->
            val sel = idx == selectedIndex
            Surface(
                color = if (sel) ElectricCyanContainer else SurfaceElevated,
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, if (sel) ElectricCyan.copy(alpha = 0.5f) else SurfaceBorder),
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .clickable { onSelect(idx) }
            ) {
                Text(
                    text = label,
                    color = if (sel) ElectricCyan else TextSecondary,
                    fontSize = 12.sp,
                    fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun darkFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = ElectricCyan,
    unfocusedBorderColor = SurfaceBorder,
    focusedTextColor = TextPrimary,
    unfocusedTextColor = TextPrimary,
    cursorColor = ElectricCyan,
    focusedContainerColor = SurfaceElevated,
    unfocusedContainerColor = SurfaceElevated,
)

// ---------------------------------------------------------------------------
// 1. Projects & Workspace File Explorer Sheet
// ---------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProjectsFilesSheet(
    onDismiss: () -> Unit,
    onInsertMention: (String) -> Unit,
    onToast: (String) -> Unit,
) {
    val bridge = AppContainer.bridgeClient
    val projects by bridge.projects.collectAsState()
    val scope = rememberCoroutineScope()
    var tab by remember { mutableIntStateOf(0) }
    var activeCwd by remember { mutableStateOf(bridge.currentCwd()) }
    var currentRel by remember { mutableStateOf("") }
    var files by remember { mutableStateOf<List<WorkspaceFileEntry>>(emptyList()) }
    var previewFileName by remember { mutableStateOf<String?>(null) }
    var previewContent by remember { mutableStateOf<String?>(null) }
    var newProjectName by remember { mutableStateOf("") }
    var newProjectLoc by remember { mutableStateOf("linux") }
    var extraDirInput by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }

    fun loadDir(cwd: String, rel: String) {
        scope.launch {
            loading = true
            bridge.listWorkspaceFiles(cwd, rel).onSuccess {
                files = it
                currentRel = rel
            }
            loading = false
        }
    }

    LaunchedEffect(Unit) {
        bridge.fetchProjects()
        loadDir(activeCwd, "")
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SurfaceDark,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.86f)
                .padding(horizontal = 16.dp, vertical = 6.dp)
        ) {
            PanelHeader(
                title = "Projects & Files",
                subtitle = "Active workspace: $activeCwd",
                onRefresh = {
                    scope.launch {
                        bridge.fetchProjects()
                        loadDir(activeCwd, currentRel)
                    }
                },
                onDismiss = onDismiss,
            )
            PanelTabStrip(listOf("Projects", "File Explorer", "New / Add Dir"), tab) { tab = it }

            when (tab) {
                0 -> {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                        items(projects) { p ->
                            val isActive = p.path == activeCwd
                            Surface(
                                color = if (isActive) ElectricCyanContainer else SurfaceElevated,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, if (isActive) ElectricCyan.copy(alpha = 0.5f) else SurfaceBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        scope.launch {
                                            bridge.updateConversationWorkspace(cwd = p.path).onSuccess {
                                                activeCwd = p.path
                                                loadDir(p.path, "")
                                                onToast("Workspace switched to ${p.name}")
                                            }
                                        }
                                    }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(12.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Folder,
                                        contentDescription = null,
                                        tint = if (isActive) ElectricCyan else StatusAmber,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(p.name, color = TextPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                                            Surface(
                                                color = AmoledBlack,
                                                shape = RoundedCornerShape(4.dp),
                                            ) {
                                                Text(
                                                    text = if (p.location == "android") "Android Files" else if (p.location == "home") "Home" else "Linux",
                                                    color = TextMuted,
                                                    fontSize = 10.sp,
                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                                )
                                            }
                                        }
                                        Text(p.path, color = TextMuted, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                                        if (p.isGit) {
                                            Text(
                                                text = "git:${p.branch.ifBlank { "main" }}" + if (p.modifiedCount > 0) " · ${p.modifiedCount} modified" else " · clean",
                                                color = if (p.modifiedCount > 0) StatusAmber else StatusGreen,
                                                fontSize = 11.sp,
                                            )
                                        }
                                    }
                                    if (isActive) {
                                        Icon(Icons.Rounded.Check, null, tint = ElectricCyan, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> {
                    if (previewContent != null && previewFileName != null) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 8.dp)) {
                            Icon(
                                Icons.AutoMirrored.Rounded.ArrowBack,
                                "Back",
                                tint = ElectricCyan,
                                modifier = Modifier
                                    .size(20.dp)
                                    .clickable { previewContent = null; previewFileName = null }
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                previewFileName!!,
                                color = TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            OutlinedButton(onClick = {
                                onInsertMention("@${previewFileName!!}")
                                onDismiss()
                            }) {
                                Text("@Mention", fontSize = 11.5.sp)
                            }
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(AmoledBlack)
                                .padding(10.dp)
                                .verticalScroll(rememberScrollState())
                        ) {
                            Text(
                                text = previewContent!!,
                                color = TextSecondary,
                                fontSize = 11.5.sp,
                                fontFamily = FontFamily.Monospace,
                                lineHeight = 16.sp,
                            )
                        }
                    } else {
                        if (currentRel.isNotEmpty()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        val parent = currentRel.substringBeforeLast('/', "")
                                        loadDir(activeCwd, parent)
                                    }
                                    .padding(vertical = 6.dp),
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, tint = ElectricCyan, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(".. ($currentRel)", color = ElectricCyan, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                            }
                        }
                        if (loading) {
                            Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = ElectricCyan, modifier = Modifier.size(24.dp))
                            }
                        } else {
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.weight(1f)) {
                                items(files) { entry ->
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(SurfaceElevated)
                                            .clickable {
                                                if (entry.isDir) {
                                                    loadDir(activeCwd, entry.relativePath)
                                                } else {
                                                    scope.launch {
                                                        bridge.readWorkspaceFile(activeCwd, entry.relativePath).onSuccess { content ->
                                                            previewFileName = entry.relativePath
                                                            previewContent = content
                                                        }.onFailure { onToast(it.message ?: "Could not read file") }
                                                    }
                                                }
                                            }
                                            .padding(horizontal = 10.dp, vertical = 9.dp),
                                    ) {
                                        Icon(
                                            imageVector = if (entry.isDir) Icons.Rounded.Folder else Icons.Rounded.Description,
                                            contentDescription = null,
                                            tint = if (entry.isDir) StatusAmber else TextSecondary,
                                            modifier = Modifier.size(17.dp),
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            entry.name,
                                            color = TextPrimary,
                                            fontSize = 12.5.sp,
                                            modifier = Modifier.weight(1f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (!entry.isDir) {
                                            Text(
                                                "${(entry.size / 1024L).coerceAtLeast(1L)} KB",
                                                color = TextMuted,
                                                fontSize = 10.5.sp,
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Text(
                                                "@",
                                                color = ElectricCyan,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .clickable {
                                                        onInsertMention("@${entry.relativePath}")
                                                        onDismiss()
                                                    }
                                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                2 -> {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                        Text("Create New Project", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        OutlinedTextField(
                            value = newProjectName,
                            onValueChange = { newProjectName = it },
                            label = { Text("Project name (e.g. my-app)", color = TextMuted) },
                            singleLine = true,
                            colors = darkFieldColors(),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("linux" to "/root/projects (Fast)", "android" to "/sdcard/AgyProjects").forEach { (k, label) ->
                                val sel = newProjectLoc == k
                                Surface(
                                    color = if (sel) ElectricCyanContainer else SurfaceElevated,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, if (sel) ElectricCyan else SurfaceBorder),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { newProjectLoc = k }
                                ) {
                                    Text(
                                        text = label,
                                        color = if (sel) ElectricCyan else TextSecondary,
                                        fontSize = 11.5.sp,
                                        modifier = Modifier.padding(10.dp),
                                    )
                                }
                            }
                        }
                        Button(
                            onClick = {
                                if (newProjectName.isBlank()) return@Button
                                scope.launch {
                                    bridge.createProject(newProjectName.trim(), newProjectLoc, true).onSuccess { createdPath ->
                                        bridge.updateConversationWorkspace(cwd = createdPath)
                                        activeCwd = createdPath
                                        newProjectName = ""
                                        tab = 0
                                        onToast("Created & opened $createdPath")
                                    }.onFailure { onToast(it.message ?: "Create failed") }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = BrandBlue, contentColor = Color.White),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Rounded.CreateNewFolder, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Create Project (with git init)")
                        }

                        HorizontalDivider(color = SurfaceBorder)
                        Text("Add Extra Directory (/add-dir)", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        OutlinedTextField(
                            value = extraDirInput,
                            onValueChange = { extraDirInput = it },
                            label = { Text("Absolute path (e.g. /sdcard/Download)", color = TextMuted) },
                            singleLine = true,
                            colors = darkFieldColors(),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedButton(
                            onClick = {
                                if (extraDirInput.isBlank()) return@OutlinedButton
                                scope.launch {
                                    bridge.updateConversationWorkspace(addDir = extraDirInput.trim()).onSuccess {
                                        onToast("Added extra directory ${extraDirInput.trim()}")
                                        extraDirInput = ""
                                    }.onFailure { onToast(it.message ?: "Failed") }
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Attach Directory to Current Chat")
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 2. Diff & Artifacts Review Sheet
// ---------------------------------------------------------------------------

@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiffArtifactsSheet(
    initialTab: Int = 0,
    onDismiss: () -> Unit,
    onToast: (String) -> Unit,
) {
    val bridge = AppContainer.bridgeClient
    val scope = rememberCoroutineScope()
    var tab by remember { mutableIntStateOf(initialTab) }
    var diff by remember { mutableStateOf<DiffSnapshot?>(null) }
    var artifacts by remember { mutableStateOf<List<ArtifactEntry>>(emptyList()) }
    var expandedFile by remember { mutableStateOf<String?>(null) }
    var selectedArtifact by remember { mutableStateOf<ArtifactEntry?>(null) }
    var commitMessage by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }

    fun reload() {
        scope.launch {
            loading = true
            bridge.fetchDiff().onSuccess { diff = it }
            bridge.fetchArtifacts().onSuccess { artifacts = it }
            loading = false
        }
    }

    LaunchedEffect(Unit) { reload() }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SurfaceDark,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.88f)
                .padding(horizontal = 16.dp, vertical = 6.dp)
        ) {
            PanelHeader(
                title = "Review Changes & Artifacts",
                subtitle = diff?.let { if (it.isGitRepo) "${it.cwd} (${it.branch})" else it.cwd },
                onRefresh = { reload() },
                onDismiss = onDismiss,
            )
            PanelTabStrip(
                listOf("Changes (${diff?.files?.size ?: 0})", "Artifacts (${artifacts.size})"),
                tab,
            ) { tab = it }

            if (loading) {
                Box(Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = ElectricCyan, modifier = Modifier.size(26.dp))
                }
            } else if (tab == 0) {
                val d = diff
                if (d == null || !d.isGitRepo) {
                    Text(
                        "Current workspace (${bridge.currentCwd()}) is not a git repository. Create or switch to a git project in Projects & Files.",
                        color = TextMuted,
                        fontSize = 12.5.sp,
                    )
                } else if (d.files.isEmpty()) {
                    Text("Working tree clean — no uncommitted changes on ${d.branch}.", color = StatusGreen, fontSize = 13.sp)
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                        items(d.files) { f ->
                            val expanded = expandedFile == f.path
                            Surface(
                                color = SurfaceElevated,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, SurfaceBorder),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { expandedFile = if (expanded) null else f.path },
                                    ) {
                                        Text(
                                            text = f.status,
                                            color = StatusAmber,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = FontFamily.Monospace,
                                            modifier = Modifier.width(24.dp),
                                        )
                                        Text(
                                            text = f.path,
                                            color = TextPrimary,
                                            fontSize = 12.5.sp,
                                            fontFamily = FontFamily.Monospace,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Text("+${f.additions}", color = StatusGreen, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                                        Spacer(Modifier.width(5.dp))
                                        Text("-${f.deletions}", color = EmergencyRed, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                    if (expanded && f.patch.isNotBlank()) {
                                        Spacer(Modifier.height(8.dp))
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(AmoledBlack)
                                                .padding(8.dp)
                                        ) {
                                            f.patch.lines().take(80).forEach { line ->
                                                val lineColor = when {
                                                    line.startsWith("+") && !line.startsWith("+++") -> StatusGreen
                                                    line.startsWith("-") && !line.startsWith("---") -> EmergencyRed
                                                    line.startsWith("@@") -> ElectricCyan
                                                    else -> TextSecondary
                                                }
                                                Text(
                                                    text = line,
                                                    color = lineColor,
                                                    fontSize = 10.5.sp,
                                                    fontFamily = FontFamily.Monospace,
                                                    lineHeight = 14.sp,
                                                )
                                            }
                                        }
                                        Spacer(Modifier.height(6.dp))
                                        Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                                            Text(
                                                "Discard file",
                                                color = EmergencyRed,
                                                fontSize = 11.5.sp,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .clickable {
                                                        scope.launch {
                                                            bridge.runGitAction("discard", filePath = f.path).onSuccess {
                                                                onToast(it)
                                                                reload()
                                                            }.onFailure { onToast(it.message ?: "Discard failed") }
                                                        }
                                                    }
                                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        OutlinedTextField(
                            value = commitMessage,
                            onValueChange = { commitMessage = it },
                            placeholder = { Text("Commit message…", color = TextMuted, fontSize = 12.sp) },
                            singleLine = true,
                            colors = darkFieldColors(),
                            modifier = Modifier.weight(1f),
                        )
                        Button(
                            onClick = {
                                scope.launch {
                                    val msg = commitMessage.trim().ifEmpty { "Update from Agy Mobile" }
                                    bridge.runGitAction("commit", message = msg).onSuccess {
                                        commitMessage = ""
                                        onToast(it.take(120))
                                        reload()
                                    }.onFailure { onToast(it.message ?: "Commit failed") }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = BrandBlue, contentColor = Color.White),
                        ) {
                            Text("Commit", fontSize = 12.sp)
                        }
                    }
                }
            } else {
                val sel = selectedArtifact
                if (sel != null) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 8.dp)) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            null,
                            tint = ElectricCyan,
                            modifier = Modifier.size(20.dp).clickable { selectedArtifact = null }
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(sel.name, color = TextPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                    if (sel.kind == "html") {
                        AndroidView(
                            factory = { ctx ->
                                WebView(ctx).apply {
                                    layoutParams = ViewGroup.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                    )
                                    settings.javaScriptEnabled = true
                                    setBackgroundColor(android.graphics.Color.parseColor("#070709"))
                                    loadDataWithBaseURL(null, sel.preview, "text/html", "utf-8", null)
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp)),
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(AmoledBlack)
                                .padding(12.dp)
                                .verticalScroll(rememberScrollState())
                        ) {
                            Text(
                                text = sel.preview.ifBlank { "(Binary/image artifact: ${sel.path})" },
                                color = TextPrimary,
                                fontSize = 12.5.sp,
                                lineHeight = 18.sp,
                            )
                        }
                    }
                } else if (artifacts.isEmpty()) {
                    Text("No artifacts saved yet. Use /plan or /generative_ui to generate interactive artifacts.", color = TextMuted, fontSize = 12.5.sp)
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                        items(artifacts) { art ->
                            Surface(
                                color = SurfaceElevated,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, SurfaceBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { selectedArtifact = art },
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(12.dp)) {
                                    Icon(
                                        imageVector = if (art.kind == "html") Icons.Rounded.Code else Icons.Rounded.Description,
                                        contentDescription = null,
                                        tint = ElectricCyan,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(art.name, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                        Text(
                                            "${art.kind.uppercase()} · ${(art.size / 1024L).coerceAtLeast(1L)} KB",
                                            color = TextMuted,
                                            fontSize = 11.sp,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 3. Plugins, Skills, Rules, MCP & Custom Agents Manager
// ---------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomizationsSheet(
    initialTab: Int = 0,
    onDismiss: () -> Unit,
    onRunSkill: (String) -> Unit,
    onToast: (String) -> Unit,
) {
    val bridge = AppContainer.bridgeClient
    val cust by bridge.customizations.collectAsState()
    val scope = rememberCoroutineScope()
    var tab by remember { mutableIntStateOf(initialTab) }

    var pluginTarget by remember { mutableStateOf("") }
    var pluginOutput by remember { mutableStateOf("") }

    var editingRule by remember { mutableStateOf<RuleFileInfo?>(null) }
    var ruleName by remember { mutableStateOf("") }
    var ruleContent by remember { mutableStateOf("") }
    var ruleScope by remember { mutableStateOf("global") }
    var creatingRule by remember { mutableStateOf(false) }

    var mcpName by remember { mutableStateOf("") }
    var mcpUrl by remember { mutableStateOf("") }

    LaunchedEffect(Unit) { bridge.fetchCustomizations() }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SurfaceDark,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.88f)
                .padding(horizontal = 16.dp, vertical = 6.dp)
        ) {
            PanelHeader(
                title = "Plugins, Skills, Rules & MCP",
                subtitle = "${cust.plugins.size} plugins · ${cust.skills.size} skills · ${cust.rules.size} rules · ${cust.mcpServers.size} MCP · ${cust.hooksCount} hooks",
                onRefresh = { bridge.refreshCustomizations() },
                onDismiss = onDismiss,
            )
            PanelTabStrip(listOf("Marketplace", "Plugins", "Skills", "Rules", "MCP & Agents"), tab) { tab = it }

            when (tab) {
                0 -> {
                    McpMarketplaceContent(
                        modifier = Modifier.weight(1f),
                        onToast = onToast,
                    )
                }

                1 -> {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = pluginTarget,
                                onValueChange = { pluginTarget = it },
                                placeholder = { Text("Plugin name or catalog id…", color = TextMuted, fontSize = 12.sp) },
                                singleLine = true,
                                colors = darkFieldColors(),
                                modifier = Modifier.weight(1f),
                            )
                            Button(
                                onClick = {
                                    if (pluginTarget.isBlank()) return@Button
                                    scope.launch {
                                        bridge.runPluginAction("install", pluginTarget.trim()).fold(
                                            onSuccess = { pluginOutput = it; pluginTarget = ""; onToast("Plugin installed") },
                                            onFailure = { pluginOutput = it.message ?: "Failed" },
                                        )
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = BrandBlue, contentColor = Color.White),
                            ) { Text("Install", fontSize = 12.sp) }
                        }
                        if (pluginOutput.isNotBlank()) {
                            Text(pluginOutput, color = TextSecondary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                        }
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                            if (cust.plugins.isEmpty()) {
                                item {
                                    Text("No CLI plugins installed yet. Enter a plugin name above or ask Agy with /plugin.", color = TextMuted, fontSize = 12.sp)
                                }
                            }
                            items(cust.plugins) { p ->
                                Surface(
                                    color = SurfaceElevated,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, SurfaceBorder),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(10.dp)) {
                                        Icon(Icons.Rounded.Extension, null, tint = VividViolet, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(p.name, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                            Text("${p.status} ${p.description}".trim(), color = TextMuted, fontSize = 11.sp)
                                        }
                                        Text(
                                            "Remove",
                                            color = EmergencyRed,
                                            fontSize = 11.5.sp,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .clickable {
                                                    scope.launch {
                                                        bridge.runPluginAction("uninstall", p.name).onSuccess { onToast(it) }
                                                    }
                                                }
                                                .padding(horizontal = 6.dp, vertical = 4.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                2 -> {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                        if (cust.skills.isEmpty()) {
                            item {
                                Text("No custom SKILL.md files found yet in ~/.gemini/antigravity-cli/skills or project .agy/skills. Use /learn to create one.", color = TextMuted, fontSize = 12.sp)
                            }
                        }
                        items(cust.skills) { sk ->
                            Surface(
                                color = SurfaceElevated,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, SurfaceBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        onRunSkill("/${sk.name} ")
                                        onDismiss()
                                    },
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(11.dp)) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("/${sk.name}", color = ElectricCyan, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Monospace)
                                        if (sk.description.isNotBlank()) {
                                            Text(sk.description, color = TextSecondary, fontSize = 11.5.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                    Text(sk.scope, color = TextMuted, fontSize = 10.5.sp)
                                }
                            }
                        }
                    }
                }

                3 -> {
                    if (editingRule != null || creatingRule) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.AutoMirrored.Rounded.ArrowBack,
                                    null,
                                    tint = ElectricCyan,
                                    modifier = Modifier.size(20.dp).clickable { editingRule = null; creatingRule = false }
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(if (creatingRule) "New Rule (.md)" else editingRule!!.name, color = TextPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                            }
                            if (creatingRule) {
                                OutlinedTextField(
                                    value = ruleName,
                                    onValueChange = { ruleName = it },
                                    label = { Text("Filename (e.g. coding-style.md)", color = TextMuted) },
                                    singleLine = true,
                                    colors = darkFieldColors(),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            OutlinedTextField(
                                value = ruleContent,
                                onValueChange = { ruleContent = it },
                                label = { Text("Markdown rule instructions", color = TextMuted) },
                                colors = darkFieldColors(),
                                modifier = Modifier.fillMaxWidth().weight(1f),
                            )
                            Button(
                                onClick = {
                                    scope.launch {
                                        bridge.saveRuleFile(
                                            name = ruleName.ifBlank { editingRule?.name ?: "custom.md" },
                                            content = ruleContent,
                                            scope = ruleScope,
                                            existingPath = editingRule?.path,
                                        ).onSuccess {
                                            onToast("Rule saved")
                                            editingRule = null
                                            creatingRule = false
                                        }.onFailure { onToast(it.message ?: "Save failed") }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = BrandBlue, contentColor = Color.White),
                                modifier = Modifier.fillMaxWidth(),
                            ) { Text("Save Rule") }
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                            OutlinedButton(onClick = {
                                creatingRule = true
                                ruleName = ""
                                ruleContent = "# Custom Rule\n\n"
                                ruleScope = "global"
                            }) {
                                Icon(Icons.Rounded.Add, null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("New Rule", fontSize = 12.sp)
                            }
                        }
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                            items(cust.rules) { r ->
                                Surface(
                                    color = SurfaceElevated,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, SurfaceBorder),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            editingRule = r
                                            ruleName = r.name
                                            ruleContent = r.content
                                            ruleScope = r.scope
                                        },
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(11.dp)) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(r.name, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                            Text("${r.scope} · ${r.path}", color = TextMuted, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        if (r.name != "agy-phone.md") {
                                            Icon(
                                                Icons.Rounded.Delete,
                                                "Delete",
                                                tint = EmergencyRed,
                                                modifier = Modifier
                                                    .size(18.dp)
                                                    .clickable {
                                                        scope.launch {
                                                            bridge.deleteRuleFile(r.path).onSuccess { onToast("Deleted ${r.name}") }
                                                        }
                                                    }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                4 -> {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(
                                    value = mcpName,
                                    onValueChange = { mcpName = it },
                                    placeholder = { Text("Name", color = TextMuted, fontSize = 11.5.sp) },
                                    singleLine = true,
                                    colors = darkFieldColors(),
                                    modifier = Modifier.weight(0.35f),
                                )
                                OutlinedTextField(
                                    value = mcpUrl,
                                    onValueChange = { mcpUrl = it },
                                    placeholder = { Text("https://…/mcp", color = TextMuted, fontSize = 11.5.sp) },
                                    singleLine = true,
                                    colors = darkFieldColors(),
                                    modifier = Modifier.weight(0.65f),
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        if (mcpName.isBlank() || mcpUrl.isBlank()) return@Button
                                        scope.launch {
                                            bridge.runMcpAction("add", name = mcpName.trim(), url = mcpUrl.trim()).onSuccess {
                                                mcpName = ""; mcpUrl = ""; onToast("Added MCP server")
                                            }.onFailure { onToast(it.message ?: "MCP add failed") }
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = BrandBlue, contentColor = Color.White),
                                ) { Text("Add HTTP MCP", fontSize = 12.sp) }
                                OutlinedButton(onClick = {
                                    scope.launch {
                                        bridge.registerPhoneMcp().onSuccess { onToast("Synced phone MCP (${AppContainer.toolRegistry.toolCount} tools)") }
                                    }
                                }) { Text("Sync Phone MCP", fontSize = 12.sp) }
                            }
                        }

                        items(cust.mcpServers) { m ->
                            Surface(
                                color = SurfaceElevated,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, SurfaceBorder),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(11.dp)) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(m.name, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                        Text("${m.transport} · ${m.target}".trim(), color = TextMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    if (m.name != "phone") {
                                        Icon(
                                            Icons.Rounded.Delete,
                                            null,
                                            tint = EmergencyRed,
                                            modifier = Modifier.size(18.dp).clickable {
                                                scope.launch {
                                                    bridge.runMcpAction("remove", name = m.name).onSuccess { onToast("Removed ${m.name}") }
                                                }
                                            }
                                        )
                                    } else {
                                        Text("${AppContainer.toolRegistry.toolCount} tools", color = StatusGreen, fontSize = 11.sp)
                                    }
                                }
                            }
                        }

                        if (cust.agents.isNotEmpty()) {
                            item {
                                Spacer(Modifier.height(6.dp))
                                Text("Custom Agents (--agent)", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            }
                            items(cust.agents) { ag ->
                                Surface(
                                    color = SurfaceElevated,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, SurfaceBorder),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            scope.launch {
                                                bridge.updateConversationWorkspace(agent = ag.name).onSuccess {
                                                    onToast("Switched chat agent to ${ag.name}")
                                                }
                                            }
                                        },
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(11.dp)) {
                                        Icon(Icons.Rounded.SmartToy, null, tint = ElectricCyan, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(ag.name, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                            if (ag.description.isNotBlank()) {
                                                Text(ag.description, color = TextMuted, fontSize = 11.sp, maxLines = 2)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 4. Swarm Board & Subagents Monitor
// ---------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SwarmBoardSheet(
    onDismiss: () -> Unit,
    onInsertCommand: (String) -> Unit,
) {
    val bridge = AppContainer.bridgeClient
    val scope = rememberCoroutineScope()
    var board by remember { mutableStateOf<SwarmBoardSnapshot?>(null) }

    fun reload() {
        scope.launch {
            bridge.fetchSwarmBoard().onSuccess { board = it }
        }
    }

    LaunchedEffect(Unit) { reload() }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SurfaceDark,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.84f)
                .padding(horizontal = 16.dp, vertical = 6.dp)
        ) {
            PanelHeader(
                title = "Swarm Board & Subagents",
                subtitle = board?.title?.ifBlank { if (board?.active == true) "Active swarm" else "Multi-agent orchestration" },
                onRefresh = { reload() },
                onDismiss = onDismiss,
            )

            // Quick launch chips
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 12.dp)) {
                listOf("/swarm " to "Start Swarm", "/teamwork " to "Teamwork", "/boost " to "Boost", "/run-workflow " to "Workflow").forEach { (cmd, label) ->
                    Surface(
                        color = ElectricCyanContainer,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable {
                                onInsertCommand(cmd)
                                onDismiss()
                            }
                    ) {
                        Text(label, color = ElectricCyan, fontSize = 11.5.sp, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                    }
                }
            }

            val b = board
            if (b == null || (b.roster.isEmpty() && b.messages.isEmpty() && b.subagents.isEmpty())) {
                Text(
                    "No active swarm or subagent activity in this conversation yet. Tap a launcher above to start a coordinated multi-agent session.",
                    color = TextMuted,
                    fontSize = 12.5.sp,
                )
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                    if (b.roster.isNotEmpty()) {
                        item { Text("Worker Roster", color = TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
                        items(b.roster) { r ->
                            Surface(color = SurfaceElevated, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(10.dp)) {
                                    Box(
                                        Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(if (r.state == "working") StatusGreen else TextMuted)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(r.name, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                                    Text("${r.model} · ${r.state}", color = TextMuted, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                    if (b.messages.isNotEmpty()) {
                        item { Text("Shared Message Board", color = TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
                        items(b.messages) { msg ->
                            Surface(color = SurfaceElevated, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text("#${msg.seq} ${msg.author}", color = ElectricCyan, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                                    Text(msg.text, color = TextPrimary, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                    if (b.subagents.isNotEmpty()) {
                        item { Text("Recent Subagent Calls", color = TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
                        items(b.subagents) { sa ->
                            Surface(color = SurfaceElevated, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(sa.name, color = VividViolet, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                        Text(sa.state, color = if (sa.state == "DONE") StatusGreen else StatusAmber, fontSize = 11.sp)
                                    }
                                    if (sa.params.isNotBlank()) {
                                        Text(sa.params.take(180), color = TextMuted, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 5. Persistent Background Automations & Schedules Sheet
// ---------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AutomationsSheet(
    onDismiss: () -> Unit,
    onToast: (String) -> Unit,
) {
    val scheduler = AppContainer.automationScheduler
    val jobs by scheduler.jobs.collectAsState()
    var title by remember { mutableStateOf("") }
    var prompt by remember { mutableStateOf("") }
    var delayMin by remember { mutableStateOf("10") }
    var repeatMin by remember { mutableStateOf("0") }
    val timeFmt = remember { SimpleDateFormat("HH:mm, MMM d", Locale.getDefault()) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SurfaceDark,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.86f)
                .padding(horizontal = 16.dp, vertical = 6.dp)
        ) {
            PanelHeader(
                title = "Automations & Schedules",
                subtitle = "Runs persistently via Android Foreground Service (even screen off)",
                onDismiss = onDismiss,
            )

            Surface(
                color = SurfaceElevated,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, SurfaceBorder),
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(12.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        placeholder = { Text("Task title (e.g. Morning Summary)", color = TextMuted, fontSize = 12.sp) },
                        singleLine = true,
                        colors = darkFieldColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = prompt,
                        onValueChange = { prompt = it },
                        placeholder = { Text("Prompt to run automatically…", color = TextMuted, fontSize = 12.sp) },
                        colors = darkFieldColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = delayMin,
                            onValueChange = { delayMin = it.filter(Char::isDigit) },
                            label = { Text("Start in (min)", color = TextMuted, fontSize = 11.sp) },
                            singleLine = true,
                            colors = darkFieldColors(),
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = repeatMin,
                            onValueChange = { repeatMin = it.filter(Char::isDigit) },
                            label = { Text("Repeat (min, 0=once)", color = TextMuted, fontSize = 11.sp) },
                            singleLine = true,
                            colors = darkFieldColors(),
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Button(
                        onClick = {
                            if (prompt.isBlank()) return@Button
                            val d = delayMin.toIntOrNull()?.coerceAtLeast(1) ?: 5
                            val r = repeatMin.toIntOrNull()?.coerceAtLeast(0) ?: 0
                            scheduler.addJob(title.ifBlank { prompt.take(36) }, prompt.trim(), d, r)
                            title = ""
                            prompt = ""
                            onToast("Automation scheduled in ${d}m")
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = BrandBlue, contentColor = Color.White),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Rounded.Schedule, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Create Schedule / Automation")
                    }
                }
            }

            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                if (jobs.isEmpty()) {
                    item { Text("No scheduled jobs yet. Create one above or use /schedule in chat.", color = TextMuted, fontSize = 12.sp) }
                }
                items(jobs, key = { it.id }) { j ->
                    Surface(
                        color = SurfaceElevated,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, SurfaceBorder),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(11.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(j.title, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "Next: ${timeFmt.format(Date(j.nextRunAtMs))}" + if (j.repeatMinutes > 0) " · every ${j.repeatMinutes}m" else " · one-shot",
                                        color = ElectricCyan,
                                        fontSize = 11.sp,
                                    )
                                }
                                Icon(
                                    Icons.Rounded.PlayArrow,
                                    "Run Now",
                                    tint = StatusGreen,
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .clickable {
                                            scheduler.runNow(j.id)
                                            onToast("Running '${j.title}' now…")
                                        }
                                )
                                Spacer(Modifier.width(6.dp))
                                Switch(
                                    checked = j.enabled,
                                    onCheckedChange = { scheduler.toggleJob(j.id, it) },
                                )
                                Icon(
                                    Icons.Rounded.Delete,
                                    "Delete",
                                    tint = EmergencyRed,
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clickable { scheduler.deleteJob(j.id) }
                                )
                            }
                            Text(j.prompt, color = TextSecondary, fontSize = 11.5.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            if (j.lastResult.isNotBlank()) {
                                Text("Last: ${j.lastResult}", color = TextMuted, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 6. Integrated Proot Linux Terminal Sheet
// ---------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TerminalSheet(
    initialCommand: String = "",
    onDismiss: () -> Unit,
) {
    val bridge = AppContainer.bridgeClient
    val scope = rememberCoroutineScope()
    var command by remember { mutableStateOf(initialCommand) }
    var running by remember { mutableStateOf(false) }
    var history by remember { mutableStateOf<List<Pair<String, TerminalResult>>>(emptyList()) }
    val cwd = remember { bridge.currentCwd() }

    fun runCmd(cmd: String) {
        val cleaned = cmd.trim()
        if (cleaned.isEmpty() || running) return
        scope.launch {
            running = true
            command = ""
            bridge.execTerminal(cleaned, cwd).onSuccess { res ->
                history = (history + (cleaned to res)).takeLast(30)
            }.onFailure { err ->
                history = (history + (cleaned to TerminalResult(ok = false, exitCode = 1, stderr = err.message ?: "Error", cwd = cwd))).takeLast(30)
            }
            running = false
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SurfaceDark,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.86f)
                .padding(horizontal = 14.dp, vertical = 6.dp)
        ) {
            PanelHeader(title = "Integrated Terminal", subtitle = "Debian Proot · $cwd", onDismiss = onDismiss)

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(bottom = 8.dp),
            ) {
                listOf("ls -la", "git status", "agy --version", "agy usage", "uname -a").forEach { quick ->
                    Surface(
                        color = SurfaceElevated,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, SurfaceBorder),
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { runCmd(quick) },
                    ) {
                        Text(quick, color = ElectricCyan, fontSize = 11.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp))
                    }
                }
            }

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(AmoledBlack)
                    .padding(10.dp),
            ) {
                if (history.isEmpty()) {
                    item {
                        Text("$ Ready in $cwd. Run any Linux, git, node, python, or agy CLI command.", color = TextMuted, fontSize = 11.5.sp, fontFamily = FontFamily.Monospace)
                    }
                }
                items(history) { (cmd, res) ->
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("$ $cmd", color = ElectricCyan, fontSize = 12.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold)
                        if (res.stdout.isNotBlank()) {
                            Text(res.stdout, color = TextPrimary, fontSize = 11.5.sp, fontFamily = FontFamily.Monospace, lineHeight = 15.sp)
                        }
                        if (res.stderr.isNotBlank()) {
                            Text(res.stderr, color = EmergencyRed, fontSize = 11.5.sp, fontFamily = FontFamily.Monospace, lineHeight = 15.sp)
                        }
                        Text("exit ${res.exitCode} · ${res.durationMs}ms", color = if (res.ok) StatusGreen else EmergencyRed, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = command,
                    onValueChange = { command = it },
                    placeholder = { Text("Enter shell command…", color = TextMuted, fontSize = 12.sp) },
                    singleLine = true,
                    colors = darkFieldColors(),
                    modifier = Modifier.weight(1f),
                )
                Button(
                    onClick = { runCmd(command) },
                    enabled = !running && command.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = BrandBlue, contentColor = Color.White),
                ) {
                    if (running) {
                        CircularProgressIndicator(color = AmoledBlack, modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Rounded.Terminal, null, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 7. Remote Control & SSH Hosts Sheet
// ---------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RemoteSshSheet(
    onDismiss: () -> Unit,
    onOpenTerminalCmd: (String) -> Unit,
    onToast: (String) -> Unit,
) {
    val bridge = AppContainer.bridgeClient
    val scope = rememberCoroutineScope()
    var rcOutput by remember { mutableStateOf("") }
    var hosts by remember { mutableStateOf<List<SshHostEntry>>(emptyList()) }
    var hostName by remember { mutableStateOf("") }
    var hostAddr by remember { mutableStateOf("") }
    var hostUser by remember { mutableStateOf("root") }
    var hostPort by remember { mutableStateOf("22") }

    LaunchedEffect(Unit) {
        bridge.runRemoteControl("status").onSuccess { rcOutput = it }
        bridge.fetchSshHosts().onSuccess { hosts = it }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SurfaceDark,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.84f)
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            PanelHeader(title = "Remote Control & SSH", subtitle = "agy remote-control & remote servers", onDismiss = onDismiss)

            Text("Antigravity Remote Control", color = TextPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("status" to "Status", "start" to "Start", "stop" to "Stop").forEach { (act, label) ->
                    OutlinedButton(onClick = {
                        scope.launch {
                            bridge.runRemoteControl(act).onSuccess { rcOutput = it }
                        }
                    }) { Text(label, fontSize = 12.sp) }
                }
            }
            if (rcOutput.isNotBlank()) {
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(AmoledBlack).padding(10.dp)) {
                    Text(rcOutput, color = TextSecondary, fontSize = 11.5.sp, fontFamily = FontFamily.Monospace)
                }
            }

            HorizontalDivider(color = SurfaceBorder)
            Text("SSH Remote Hosts", color = TextPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = hostName,
                    onValueChange = { hostName = it },
                    placeholder = { Text("Label", color = TextMuted, fontSize = 11.5.sp) },
                    singleLine = true,
                    colors = darkFieldColors(),
                    modifier = Modifier.weight(0.4f),
                )
                OutlinedTextField(
                    value = hostAddr,
                    onValueChange = { hostAddr = it },
                    placeholder = { Text("IP / Host", color = TextMuted, fontSize = 11.5.sp) },
                    singleLine = true,
                    colors = darkFieldColors(),
                    modifier = Modifier.weight(0.6f),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = hostUser,
                    onValueChange = { hostUser = it },
                    placeholder = { Text("User", color = TextMuted, fontSize = 11.5.sp) },
                    singleLine = true,
                    colors = darkFieldColors(),
                    modifier = Modifier.weight(0.5f),
                )
                OutlinedTextField(
                    value = hostPort,
                    onValueChange = { hostPort = it.filter(Char::isDigit) },
                    placeholder = { Text("Port", color = TextMuted, fontSize = 11.5.sp) },
                    singleLine = true,
                    colors = darkFieldColors(),
                    modifier = Modifier.weight(0.25f),
                )
                Button(
                    onClick = {
                        if (hostAddr.isBlank()) return@Button
                        scope.launch {
                            bridge.saveSshHost(
                                SshHostEntry(
                                    name = hostName.ifBlank { hostAddr },
                                    host = hostAddr.trim(),
                                    user = hostUser.ifBlank { "root" },
                                    port = hostPort.toIntOrNull() ?: 22,
                                )
                            ).onSuccess {
                                hosts = it
                                hostName = ""; hostAddr = ""
                                onToast("SSH host saved")
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BrandBlue, contentColor = Color.White),
                ) { Text("Save", fontSize = 12.sp) }
            }

            hosts.forEach { h ->
                Surface(color = SurfaceElevated, shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, SurfaceBorder), modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(10.dp)) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(h.name, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            Text("${h.user}@${h.host}:${h.port}", color = TextMuted, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                        }
                        Text(
                            "Test",
                            color = ElectricCyan,
                            fontSize = 11.5.sp,
                            modifier = Modifier.clickable {
                                scope.launch {
                                    bridge.testSshHost(h).onSuccess { onToast(it.take(120)) }
                                }
                            }.padding(horizontal = 6.dp, vertical = 4.dp),
                        )
                        Text(
                            "Shell",
                            color = StatusGreen,
                            fontSize = 11.5.sp,
                            modifier = Modifier.clickable {
                                onDismiss()
                                onOpenTerminalCmd("ssh -p ${h.port} ${h.user}@${h.host} 'uname -a && ls -la'")
                            }.padding(horizontal = 6.dp, vertical = 4.dp),
                        )
                        Icon(
                            Icons.Rounded.Delete,
                            null,
                            tint = EmergencyRed,
                            modifier = Modifier.size(18.dp).clickable {
                                scope.launch { bridge.deleteSshHost(h.id).onSuccess { hosts = it } }
                            }
                        )
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 8. Theme Picker Sheet (/theme) & Help / Changelog Sheet (/help, /changelog)
// ---------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThemePickerSheet(onDismiss: () -> Unit) {
    val current by AppContainer.settings.themePreset.collectAsState()
    val presets = listOf(
        Triple("carbon", "Antigravity Carbon", "Desktop Antigravity charcoal & crisp blue accent"),
        Triple("amoled", "Pure AMOLED Black", "True #000000 OLED battery-saving black"),
        Triple("midnight", "Midnight Blue", "Deep slate navy surfaces & sky blue accent"),
        Triple("tokyo", "Tokyo Night", "Classic indigo-violet developer dark theme"),
    )
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = SurfaceDark) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PanelHeader(title = "Antigravity Theme (/theme)", onDismiss = onDismiss)
            presets.forEach { (id, name, desc) ->
                val sel = current == id
                Surface(
                    color = if (sel) ElectricCyanContainer else SurfaceElevated,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, if (sel) ElectricCyan else SurfaceBorder),
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable {
                        AppContainer.settings.setThemePreset(id)
                        onDismiss()
                    },
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(12.dp)) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(name, color = TextPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                            Text(desc, color = TextMuted, fontSize = 11.5.sp)
                        }
                        if (sel) Icon(Icons.Rounded.Check, null, tint = ElectricCyan, modifier = Modifier.size(18.dp))
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HelpChangelogSheet(
    initialTab: Int = 0,
    onDismiss: () -> Unit,
    onSelectCommand: (String) -> Unit,
    onToast: (String) -> Unit,
) {
    val bridge = AppContainer.bridgeClient
    val cust by bridge.customizations.collectAsState()
    val scope = rememberCoroutineScope()
    var tab by remember { mutableIntStateOf(initialTab) }
    var search by remember { mutableStateOf("") }
    var changelogText by remember { mutableStateOf("Loading changelog…") }
    var updating by remember { mutableStateOf(false) }

    LaunchedEffect(tab) {
        if (tab == 1) {
            bridge.fetchChangelog().onSuccess { changelogText = it.ifBlank { "No changelog text available." } }
        }
    }

    val filtered = remember(search, cust.skills) {
        SlashCommandCatalog.filterCommands(if (search.isBlank()) "/" else search, cust.skills)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SurfaceDark,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.86f)
                .padding(horizontal = 16.dp, vertical = 6.dp)
        ) {
            PanelHeader(title = "Antigravity Commands & CLI", onDismiss = onDismiss)
            PanelTabStrip(listOf("Slash Commands (${filtered.size})", "Changelog & Update"), tab) { tab = it }

            if (tab == 0) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Filter commands (e.g. swarm, diff, browser)…", color = TextMuted, fontSize = 12.sp) },
                    singleLine = true,
                    colors = darkFieldColors(),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                )
                LazyColumn(verticalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.weight(1f)) {
                    items(filtered) { spec ->
                        Surface(
                            color = SurfaceElevated,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, SurfaceBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    onSelectCommand(spec.command + if (spec.takesArgs) " " else "")
                                    onDismiss()
                                },
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(10.dp)) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(spec.command, color = ElectricCyan, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Monospace)
                                    Text(spec.description, color = TextSecondary, fontSize = 11.5.sp)
                                }
                                Text(spec.category, color = TextMuted, fontSize = 10.sp)
                            }
                        }
                    }
                }
            } else {
                Button(
                    onClick = {
                        scope.launch {
                            updating = true
                            bridge.runCliUpdate().fold(
                                onSuccess = { onToast(it.take(120)); changelogText = it },
                                onFailure = { onToast(it.message ?: "Update failed") },
                            )
                            updating = false
                        }
                    },
                    enabled = !updating,
                    colors = ButtonDefaults.buttonColors(containerColor = BrandBlue, contentColor = Color.White),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                ) {
                    Text(if (updating) "Checking / Updating agy CLI…" else "Run agy update")
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(AmoledBlack)
                        .padding(10.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(changelogText, color = TextSecondary, fontSize = 11.5.sp, fontFamily = FontFamily.Monospace, lineHeight = 16.sp)
                }
            }
        }
    }
}
