package com.agyphone.assistant.ui.panels

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.agyphone.assistant.data.AppContainer
import com.agyphone.assistant.data.McpCatalogItem
import com.agyphone.assistant.data.McpMarketplaceCatalog
import com.agyphone.assistant.data.McpMarketplaceCategory
import com.agyphone.assistant.data.McpTransportKind
import com.agyphone.assistant.ui.theme.AmoledBlack
import com.agyphone.assistant.ui.theme.BrandBlue
import com.agyphone.assistant.ui.theme.ElectricCyan
import com.agyphone.assistant.ui.theme.ElectricCyanContainer
import com.agyphone.assistant.ui.theme.EmergencyRed
import com.agyphone.assistant.ui.theme.StatusGreen
import com.agyphone.assistant.ui.theme.StatusGreenContainer
import com.agyphone.assistant.ui.theme.SurfaceBorder
import com.agyphone.assistant.ui.theme.SurfaceDark
import com.agyphone.assistant.ui.theme.SurfaceElevated
import com.agyphone.assistant.ui.theme.TextMuted
import com.agyphone.assistant.ui.theme.TextPrimary
import com.agyphone.assistant.ui.theme.TextSecondary
import com.agyphone.assistant.ui.theme.VividViolet
import com.agyphone.assistant.ui.theme.VividVioletContainer
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun McpMarketplaceSheet(
    onDismiss: () -> Unit,
    onToast: (String) -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SurfaceDark,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.88f)
                .padding(horizontal = 16.dp, vertical = 6.dp),
        ) {
            val bridge = AppContainer.bridgeClient
            val cust by bridge.customizations.collectAsState()

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "MCP & Plugin Marketplace",
                        color = TextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "${cust.mcpServers.size} active MCP servers · 1-tap ARM64 & HTTP installs",
                        color = TextMuted,
                        fontSize = 11.5.sp,
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Refresh",
                    tint = TextSecondary,
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .clickable { bridge.refreshCustomizations() },
                )
                Spacer(Modifier.width(10.dp))
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Close",
                    tint = TextSecondary,
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onDismiss),
                )
            }

            McpMarketplaceContent(
                modifier = Modifier.weight(1f),
                onToast = onToast,
            )
        }
    }
}

@Composable
fun McpMarketplaceContent(
    modifier: Modifier = Modifier,
    onToast: (String) -> Unit,
) {
    val bridge = AppContainer.bridgeClient
    val cust by bridge.customizations.collectAsState()
    val scope = rememberCoroutineScope()

    var selectedCategory by remember { mutableStateOf(McpMarketplaceCategory.ALL) }
    var searchQuery by remember { mutableStateOf("") }
    var busyId by remember { mutableStateOf<String?>(null) }
    var pendingConfigItem by remember { mutableStateOf<McpCatalogItem?>(null) }
    var pendingConfigValue by remember { mutableStateOf("") }
    var showCustomDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        bridge.fetchCustomizations()
    }

    val installedNames = remember(cust.mcpServers) {
        cust.mcpServers.map { it.name.lowercase() }.toSet()
    }

    val filteredItems = remember(selectedCategory, searchQuery) {
        val q = searchQuery.trim().lowercase()
        McpMarketplaceCatalog.entries.filter { item ->
            val catOk = selectedCategory == McpMarketplaceCategory.ALL || item.category == selectedCategory
            val qOk = q.isEmpty() ||
                item.title.lowercase().contains(q) ||
                item.subtitle.lowercase().contains(q) ||
                item.description.lowercase().contains(q) ||
                item.id.lowercase().contains(q)
            catOk && qOk
        }
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = ElectricCyan,
        unfocusedBorderColor = SurfaceBorder,
        focusedTextColor = TextPrimary,
        unfocusedTextColor = TextPrimary,
        cursorColor = ElectricCyan,
        focusedContainerColor = SurfaceElevated,
        unfocusedContainerColor = SurfaceElevated,
    )

    fun installItem(item: McpCatalogItem, configValue: String = "") {
        scope.launch {
            busyId = item.id
            val resolvedHeader = if (!item.headerPrefix.isNullOrBlank() && configValue.isNotBlank()) {
                item.headerPrefix + configValue.trim()
            } else {
                ""
            }
            val resolvedArgs = item.args.map { arg ->
                if (!item.argPlaceholder.isNullOrBlank() && arg == item.argPlaceholder) {
                    configValue.trim().ifEmpty { item.defaultArgValue }
                } else {
                    arg
                }
            }
            bridge.runMcpAction(
                action = "add",
                name = item.id,
                url = item.url,
                command = item.command,
                args = resolvedArgs,
                header = resolvedHeader,
            ).fold(
                onSuccess = {
                    onToast("Installed ${item.title}")
                },
                onFailure = {
                    onToast(it.message ?: "Failed to install ${item.title}")
                },
            )
            busyId = null
        }
    }

    fun removeItem(item: McpCatalogItem) {
        scope.launch {
            busyId = item.id
            bridge.runMcpAction(action = "remove", name = item.id).fold(
                onSuccess = { onToast("Removed ${item.title}") },
                onFailure = { onToast(it.message ?: "Failed to remove ${item.title}") },
            )
            busyId = null
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        // Search + Custom button
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search MCP servers…", color = TextMuted, fontSize = 12.sp) },
                leadingIcon = {
                    Icon(Icons.Rounded.Search, contentDescription = null, tint = TextMuted, modifier = Modifier.size(18.dp))
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = fieldColors,
                modifier = Modifier.weight(1f),
            )
            OutlinedButton(
                onClick = { showCustomDialog = true },
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(0.8.dp, ElectricCyan.copy(alpha = 0.5f)),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Custom", color = ElectricCyan, fontSize = 12.sp)
            }
        }

        // Category pills
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(bottom = 10.dp),
        ) {
            McpMarketplaceCategory.entries.forEach { cat ->
                val selected = cat == selectedCategory
                Surface(
                    color = if (selected) ElectricCyanContainer else SurfaceElevated,
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, if (selected) ElectricCyan.copy(alpha = 0.5f) else SurfaceBorder),
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable { selectedCategory = cat },
                ) {
                    Text(
                        text = cat.label,
                        color = if (selected) ElectricCyan else TextSecondary,
                        fontSize = 11.5.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
        }

        // Catalog list
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 14.dp),
            modifier = Modifier.weight(1f),
        ) {
            items(filteredItems, key = { it.id }) { item ->
                val isInstalled = item.isPinnedBuiltin || item.id.lowercase() in installedNames
                val isBusy = busyId == item.id

                Surface(
                    color = SurfaceElevated,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(
                        width = if (isInstalled) 0.9.dp else 0.6.dp,
                        color = if (isInstalled) StatusGreen.copy(alpha = 0.4f) else SurfaceBorder,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(12.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Extension,
                                contentDescription = null,
                                tint = if (isInstalled) StatusGreen else ElectricCyan,
                                modifier = Modifier.size(18.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title,
                                    color = TextPrimary,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = item.subtitle,
                                    color = TextSecondary,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Surface(
                                color = when (item.transport) {
                                    McpTransportKind.BUILTIN -> StatusGreenContainer
                                    McpTransportKind.HTTP -> ElectricCyanContainer
                                    McpTransportKind.NODE_LOCAL -> StatusGreenContainer
                                    McpTransportKind.STDIO_NPX -> VividVioletContainer
                                },
                                shape = RoundedCornerShape(6.dp),
                            ) {
                                Text(
                                    text = item.transport.badge,
                                    color = when (item.transport) {
                                        McpTransportKind.BUILTIN -> StatusGreen
                                        McpTransportKind.HTTP -> ElectricCyan
                                        McpTransportKind.NODE_LOCAL -> StatusGreen
                                        McpTransportKind.STDIO_NPX -> VividViolet
                                    },
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                        }

                        Text(
                            text = item.description,
                            color = TextMuted,
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp,
                        )

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = "@mcp:${item.id}",
                                color = TextMuted,
                                fontSize = 10.5.sp,
                                fontFamily = FontFamily.Monospace,
                            )

                            when {
                                isBusy -> {
                                    CircularProgressIndicator(
                                        color = ElectricCyan,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }

                                item.isPinnedBuiltin -> {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Icon(Icons.Rounded.Check, null, tint = StatusGreen, modifier = Modifier.size(14.dp))
                                        Text(
                                            text = "${AppContainer.toolRegistry.toolCount} tools active",
                                            color = StatusGreen,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Medium,
                                        )
                                    }
                                }

                                isInstalled -> {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Rounded.Check, null, tint = StatusGreen, modifier = Modifier.size(14.dp))
                                            Spacer(Modifier.width(3.dp))
                                            Text("Installed", color = StatusGreen, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                                        }
                                        OutlinedButton(
                                            onClick = { removeItem(item) },
                                            shape = RoundedCornerShape(999.dp),
                                            border = BorderStroke(0.7.dp, EmergencyRed.copy(alpha = 0.5f)),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                            modifier = Modifier.height(28.dp),
                                        ) {
                                            Icon(Icons.Rounded.Delete, null, tint = EmergencyRed, modifier = Modifier.size(13.dp))
                                            Spacer(Modifier.width(3.dp))
                                            Text("Remove", color = EmergencyRed, fontSize = 11.sp)
                                        }
                                    }
                                }

                                else -> {
                                    Button(
                                        onClick = {
                                            if (item.configPromptLabel != null) {
                                                pendingConfigItem = item
                                                pendingConfigValue = item.defaultArgValue
                                            } else {
                                                installItem(item)
                                            }
                                        },
                                        shape = RoundedCornerShape(999.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = ElectricCyanContainer,
                                            contentColor = ElectricCyan,
                                        ),
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 2.dp),
                                        modifier = Modifier.height(28.dp),
                                    ) {
                                        Text("Install", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Optional credential / path configuration dialog for marketplace items
    val cfgItem = pendingConfigItem
    if (cfgItem != null) {
        AlertDialog(
            onDismissRequest = { pendingConfigItem = null },
            containerColor = SurfaceDark,
            title = {
                Text(
                    text = "Configure ${cfgItem.title}",
                    color = TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!cfgItem.configPromptHint.isNullOrBlank()) {
                        Text(cfgItem.configPromptHint, color = TextSecondary, fontSize = 12.sp)
                    }
                    OutlinedTextField(
                        value = pendingConfigValue,
                        onValueChange = { pendingConfigValue = it },
                        label = { Text(cfgItem.configPromptLabel ?: "Value", color = TextMuted) },
                        placeholder = { Text(cfgItem.configPromptPlaceholder.orEmpty(), color = TextMuted) },
                        singleLine = true,
                        visualTransformation = if (cfgItem.isSecretConfig) {
                            PasswordVisualTransformation()
                        } else {
                            VisualTransformation.None
                        },
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val value = pendingConfigValue.trim()
                        pendingConfigItem = null
                        installItem(cfgItem, value)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BrandBlue, contentColor = Color.White),
                ) {
                    Text("Install")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingConfigItem = null }) {
                    Text("Cancel", color = TextSecondary)
                }
            },
        )
    }

    // Custom HTTP or Stdio MCP dialog
    if (showCustomDialog) {
        var customName by remember { mutableStateOf("") }
        var customMode by remember { mutableStateOf("http") }
        var customUrl by remember { mutableStateOf("") }
        var customHeader by remember { mutableStateOf("") }
        var customCommand by remember { mutableStateOf("") }
        var customArgs by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showCustomDialog = false },
            containerColor = SurfaceDark,
            title = {
                Text("Add Custom MCP Server", color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("http" to "HTTP URL", "stdio" to "Stdio Command").forEach { (id, label) ->
                            val sel = customMode == id
                            Surface(
                                color = if (sel) ElectricCyanContainer else SurfaceElevated,
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(1.dp, if (sel) ElectricCyan.copy(alpha = 0.5f) else SurfaceBorder),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable { customMode = id },
                            ) {
                                Text(
                                    text = label,
                                    color = if (sel) ElectricCyan else TextSecondary,
                                    fontSize = 11.5.sp,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = customName,
                        onValueChange = { customName = it.filter { ch -> ch.isLetterOrDigit() || ch == '-' || ch == '_' } },
                        label = { Text("Server name", color = TextMuted) },
                        placeholder = { Text("my-mcp", color = TextMuted) },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    if (customMode == "http") {
                        OutlinedTextField(
                            value = customUrl,
                            onValueChange = { customUrl = it },
                            label = { Text("Endpoint URL", color = TextMuted) },
                            placeholder = { Text("https://example.com/mcp", color = TextMuted) },
                            singleLine = true,
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = customHeader,
                            onValueChange = { customHeader = it },
                            label = { Text("Optional header", color = TextMuted) },
                            placeholder = { Text("Authorization: Bearer ...", color = TextMuted) },
                            singleLine = true,
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        OutlinedTextField(
                            value = customCommand,
                            onValueChange = { customCommand = it },
                            label = { Text("Command", color = TextMuted) },
                            placeholder = { Text("npx or node", color = TextMuted) },
                            singleLine = true,
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = customArgs,
                            onValueChange = { customArgs = it },
                            label = { Text("Arguments (space-separated)", color = TextMuted) },
                            placeholder = { Text("-y @org/mcp-server", color = TextMuted) },
                            singleLine = true,
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val name = customName.trim()
                        if (name.isEmpty()) return@Button
                        showCustomDialog = false
                        scope.launch {
                            val res = if (customMode == "http") {
                                bridge.runMcpAction(
                                    action = "add",
                                    name = name,
                                    url = customUrl.trim(),
                                    header = customHeader.trim(),
                                )
                            } else {
                                val parsedArgs = customArgs.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
                                bridge.runMcpAction(
                                    action = "add",
                                    name = name,
                                    command = customCommand.trim(),
                                    args = parsedArgs,
                                )
                            }
                            res.fold(
                                onSuccess = { onToast("Added MCP server '$name'") },
                                onFailure = { onToast(it.message ?: "Failed adding '$name'") },
                            )
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BrandBlue, contentColor = Color.White),
                ) {
                    Text("Add")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCustomDialog = false }) {
                    Text("Cancel", color = TextSecondary)
                }
            },
        )
    }
}
