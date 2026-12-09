package io.github.mihsian77.mirrorhub

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun MirrorHubApp(vm: MainViewModel = viewModel()) {
    val state by vm.state.collectAsState()

    MaterialTheme {
        Surface(modifier = Modifier.fillMaxSize()) {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item {
                    Column {
                        Text("MirrorHub", style = MaterialTheme.typography.headlineMedium)
                        Text(
                            "贴一个 GitHub 链接，选节点，下载",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                item { InputCard(state, vm) }
                item { NodeCard(state, vm) }
                item { HistoryCard(state) }
            }
        }
    }
}

@Composable
private fun InputCard(state: UiState, vm: MainViewModel) {
    Card {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = state.input,
                onValueChange = vm::onInputChange,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("GitHub 链接") },
                placeholder = { Text("https://github.com/...") },
                singleLine = true,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = vm::probe, enabled = !state.probing) {
                    Text(if (state.probing) "测速中" else "测速")
                }
                Button(
                    onClick = vm::download,
                    enabled = !state.downloading && state.input.isNotBlank(),
                ) {
                    Text(if (state.downloading) "下载中" else "下载")
                }
            }
            if (state.downloading) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Text(
                    "已下载 ${fmtBytes(state.progressBytes)}",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            state.lastMessage?.let {
                Text(it, style = MaterialTheme.typography.bodySmall)
            }
            state.error?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
private fun NodeCard(state: UiState, vm: MainViewModel) {
    Card {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("节点", style = MaterialTheme.typography.titleMedium)
            if (state.nodes.isEmpty()) {
                Text("没读到内置节点清单", style = MaterialTheme.typography.bodySmall)
            }
            state.nodes.take(12).forEach { row -> NodeLine(row) }
            if (state.nodes.size > 12) {
                Text(
                    "还有 ${state.nodes.size - 12} 个节点，按延迟排在后面",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun NodeLine(row: NodeRow) {
    val dotColor = when (row.ok) {
        true -> MaterialTheme.colorScheme.primary
        false -> MaterialTheme.colorScheme.error
        null -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("●", color = dotColor)
        Spacer(Modifier.width(8.dp))
        Text(
            row.id,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            row.latencyMs?.let { "${it}ms" } ?: "-",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    row.error?.let {
        Text(
            it,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
        )
    }
}

@Composable
private fun HistoryCard(state: UiState) {
    if (state.history.isEmpty()) return
    Card {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("最近下载", style = MaterialTheme.typography.titleMedium)
            state.history.take(8).forEach { h ->
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        h.title,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "${fmtBytes(h.bytes)} · ${fmtTime(h.at)} · ${h.nodeId ?: "-"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

private fun fmtBytes(bytes: Long): String = when {
    bytes >= 1024 * 1024 -> "%.1f MB".format(bytes / 1024.0 / 1024.0)
    bytes >= 1024 -> "%.0f KB".format(bytes / 1024.0)
    else -> "$bytes B"
}

private fun fmtTime(at: Long): String =
    SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(at))
