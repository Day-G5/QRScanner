package com.dextral.qrscanner.ui.history

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dextral.qrscanner.AppContainer
import com.dextral.qrscanner.R
import com.dextral.qrscanner.data.CsvExporter
import com.dextral.qrscanner.data.HistoryEntity
import com.dextral.qrscanner.scan.CodeFormat
import com.dextral.qrscanner.scan.CodeType
import com.dextral.qrscanner.scan.ResultParser
import com.dextral.qrscanner.scan.ScanResult
import com.dextral.qrscanner.ui.common.AdSlot
import com.dextral.qrscanner.ui.common.icon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(container: AppContainer, showAds: Boolean, onOpen: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repo = container.historyRepository
    var query by rememberSaveable { mutableStateOf("") }
    var favoritesOnly by rememberSaveable { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    val items by remember(query, favoritesOnly) { repo.observe(query, favoritesOnly) }.collectAsState(initial = emptyList())

    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        // UTF-8 BOM so Excel reads non-ASCII content correctly.
                        val csv = "﻿" + CsvExporter.toCsv(repo.all())
                        context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(csv.toByteArray(Charsets.UTF_8)) } != null
                    }.getOrDefault(false)
                }
                Toast.makeText(context, if (ok) R.string.exported else R.string.export_failed, Toast.LENGTH_SHORT).show()
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(stringResource(R.string.history)) },
            actions = {
                IconButton({ exporter.launch("qr-scanner-history.csv") }) {
                    Icon(Icons.Filled.FileDownload, contentDescription = stringResource(R.string.export_csv))
                }
                IconButton({ confirmClear = true }) {
                    Icon(Icons.Filled.DeleteSweep, contentDescription = stringResource(R.string.clear_history))
                }
            },
        )
        OutlinedTextField(
            value = query, onValueChange = { query = it }, singleLine = true,
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            placeholder = { Text(stringResource(R.string.search_history)) },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        )
        Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = favoritesOnly, onClick = { favoritesOnly = !favoritesOnly }, label = { Text(stringResource(R.string.favourites)) })
        }
        if (items.isEmpty()) {
            Text(
                stringResource(if (query.isNotBlank() || favoritesOnly) R.string.history_no_match else R.string.history_empty),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f).padding(24.dp),
            )
        } else {
            LazyColumn(Modifier.weight(1f)) {
                items(items, key = { it.id }) { item ->
                    HistoryRow(
                        item,
                        onClick = {
                            val format = CodeFormat.fromName(item.format)
                            container.currentResult.value = ScanResult(
                                raw = item.content, format = format, parsed = ResultParser.parse(item.content, format),
                                historyId = item.id, favorite = item.favorite,
                            )
                            onOpen()
                        },
                        onFavorite = { scope.launch { repo.setFavorite(item.id, !item.favorite) } },
                        onDelete = { scope.launch { repo.delete(item.id) } },
                    )
                    HorizontalDivider()
                }
            }
        }
        AdSlot(showAds)
    }

    if (confirmClear) {
        var keepFavorites by remember { mutableStateOf(true) }
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(stringResource(R.string.clear_history)) },
            text = {
                Column {
                    Text(stringResource(R.string.clear_history_message))
                    Row(Modifier.clickable { keepFavorites = !keepFavorites }, verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(keepFavorites, { keepFavorites = it })
                        Text(stringResource(R.string.keep_favourites))
                    }
                }
            },
            confirmButton = {
                TextButton({
                    confirmClear = false
                    scope.launch { repo.clear(keepFavorites) }
                }) { Text(stringResource(R.string.clear)) }
            },
            dismissButton = { TextButton({ confirmClear = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun HistoryRow(item: HistoryEntity, onClick: () -> Unit, onFavorite: () -> Unit, onDelete: () -> Unit) {
    val type = CodeType.fromName(item.type)
    val date = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(item.timestampMs))
    val kind = stringResource(if (item.kind == HistoryEntity.CREATED) R.string.created else R.string.scanned)
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        leadingContent = { Icon(type.icon(), contentDescription = type.label, tint = MaterialTheme.colorScheme.primary) },
        headlineContent = { Text(item.title.ifBlank { item.content }, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent = { Text("$kind · ${type.label} · $date", maxLines = 1, overflow = TextOverflow.Ellipsis) },
        trailingContent = {
            Row {
                IconButton(onFavorite) {
                    Icon(
                        if (item.favorite) Icons.Filled.Star else Icons.Filled.StarBorder,
                        contentDescription = stringResource(if (item.favorite) R.string.unfavourite else R.string.favourite),
                    )
                }
                IconButton(onDelete) { Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.delete)) }
            }
        },
    )
}
