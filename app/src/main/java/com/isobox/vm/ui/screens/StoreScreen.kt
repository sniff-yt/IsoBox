package com.isobox.vm.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.isobox.vm.data.IsoCatalog
import com.isobox.vm.data.IsoCategory
import com.isobox.vm.data.StoreIsoEntry
import com.isobox.vm.data.formatBytes
import com.isobox.vm.engine.DownloadState
import com.isobox.vm.engine.IsoDownloader
import com.isobox.vm.ui.components.InfoTag
import com.isobox.vm.ui.components.ShapeIconAvatar
import com.isobox.vm.ui.components.StatusPill

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
fun StoreScreen(
    downloadStates: Map<String, DownloadState>,
    isoDownloader: IsoDownloader,
    onStartDownload: (StoreIsoEntry) -> Unit,
    onCancelDownload: (String) -> Unit,
    onCreateVmFromIso: (StoreIsoEntry, String) -> Unit,
) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(IsoCategory.ALL) }

    val filtered = remember(query, selectedCategory) {
        IsoCatalog.entries.filter { entry ->
            val matchesCat = selectedCategory == IsoCategory.ALL || entry.category == selectedCategory
            val q = query.trim().lowercase()
            val matchesQuery = q.isEmpty() ||
                entry.name.lowercase().contains(q) ||
                entry.description.lowercase().contains(q) ||
                entry.category.label.lowercase().contains(q)
            matchesCat && matchesQuery
        }.sortedBy { it.name.lowercase() }
    }

    val groupedByLetter = remember(filtered) {
        filtered.groupBy { it.name.first().uppercaseChar() }
    }

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text("ISO Store") },
                subtitle = { Text("A–Z official OS images & drivers") },
                scrollBehavior = scrollBehavior,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search Windows, Android, Alpine, Ubuntu…") },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Rounded.Close, "Clear")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            item {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    IsoCategory.entries.forEach { cat ->
                        ToggleButton(
                            checked = selectedCategory == cat,
                            onCheckedChange = { selectedCategory = cat },
                            shapes = ToggleButtonDefaults.shapes(),
                        ) {
                            Text(cat.label)
                        }
                    }
                }
            }

            groupedByLetter.forEach { (letter, list) ->
                item(key = "header_$letter") {
                    Text(
                        text = letter.toString(),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 8.dp, top = 6.dp),
                    )
                }

                items(list, key = { it.id }) { entry ->
                    val state = downloadStates[entry.id] ?: DownloadState.Idle
                    val downloaded = state is DownloadState.Completed || isoDownloader.isDownloaded(entry.fileName)
                    val localPath = isoDownloader.getLocalFile(entry.fileName).absolutePath

                    StoreIsoCard(
                        entry = entry,
                        state = state,
                        downloaded = downloaded,
                        onDownload = { onStartDownload(entry) },
                        onCancel = { onCancelDownload(entry.id) },
                        onCreateVm = { onCreateVmFromIso(entry, localPath) },
                        onOpenOfficial = {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(entry.officialPageUrl)))
                            }
                        },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
private fun StoreIsoCard(
    entry: StoreIsoEntry,
    state: DownloadState,
    downloaded: Boolean,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onCreateVm: () -> Unit,
    onOpenOfficial: () -> Unit,
) {
    val (polygon, icon, bg, fg) = when (entry.category) {
        IsoCategory.WINDOWS -> Quad(
            MaterialShapes.Cookie4Sided,
            Icons.Rounded.DesktopWindows,
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer,
        )
        IsoCategory.ANDROID_X86 -> Quad(
            MaterialShapes.Cookie9Sided,
            Icons.Rounded.PhoneAndroid,
            MaterialTheme.colorScheme.tertiaryContainer,
            MaterialTheme.colorScheme.onTertiaryContainer,
        )
        IsoCategory.DRIVERS -> Quad(
            MaterialShapes.SoftBurst,
            Icons.Rounded.Extension,
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.onSecondaryContainer,
        )
        IsoCategory.LINUX -> Quad(
            MaterialShapes.Clover4Leaf,
            Icons.Rounded.Terminal,
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.onSecondaryContainer,
        )
        else -> Quad(
            MaterialShapes.Pentagon,
            Icons.Rounded.Album,
            MaterialTheme.colorScheme.surfaceContainerHigh,
            MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ShapeIconAvatar(
                    polygon = polygon,
                    icon = icon,
                    containerColor = bg,
                    iconTint = fg,
                    size = 48.dp,
                    iconSize = 22.dp,
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(entry.name, style = MaterialTheme.typography.titleMedium)
                    Text(
                        "${entry.version} · ${entry.sizeLabel} · ${entry.arch}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (downloaded) {
                    StatusPill(
                        label = "Saved",
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                } else if (entry.directDownloadUrl != null) {
                    StatusPill(
                        label = "Direct",
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            Text(
                text = entry.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                InfoTag(entry.category.label)
                if (entry.fastTestPick) {
                    InfoTag(
                        "Recommended",
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                }
            }

            if (state is DownloadState.Downloading) {
                Spacer(Modifier.height(12.dp))
                val progress = state.progress
                if (progress != null) {
                    LinearWavyProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                Spacer(Modifier.height(4.dp))
                val speedText = if (state.bytesPerSec > 0L) {
                    " · ${String.format("%.1f", state.bytesPerSec / (1024.0 * 1024.0))} MB/s"
                } else ""
                val streamText = if (state.streams > 1) " · ${state.streams}× parallel" else ""
                Text(
                    text = if (state.totalBytes > 0) {
                        "${formatBytes(state.downloadedBytes)} / ${formatBytes(state.totalBytes)}$speedText$streamText"
                    } else {
                        "${formatBytes(state.downloadedBytes)} downloaded$speedText$streamText"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            } else if (state is DownloadState.Failed) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Failed: ${state.message}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                when {
                    state is DownloadState.Downloading -> {
                        FilledTonalButton(
                            onClick = onCancel,
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.Close, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Cancel")
                        }
                    }
                    downloaded && entry.category != IsoCategory.DRIVERS -> {
                        Button(
                            onClick = onCreateVm,
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.CheckCircle, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Create VM")
                        }
                    }
                    entry.directDownloadUrl != null -> {
                        Button(
                            onClick = onDownload,
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.Download, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (downloaded) "Re-download" else "Download")
                        }
                    }
                    else -> {
                        FilledTonalButton(
                            onClick = onOpenOfficial,
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.OpenInBrowser, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Official download page")
                        }
                    }
                }
                if (entry.directDownloadUrl != null) {
                    FilledTonalIconButton(onClick = onOpenOfficial) {
                        Icon(Icons.Rounded.OpenInBrowser, "Official page")
                    }
                }
            }
        }
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
