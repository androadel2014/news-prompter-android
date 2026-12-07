package com.andrewmetry.newsprompter.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.andrewmetry.newsprompter.AppGraph
import com.andrewmetry.newsprompter.data.Script
import com.andrewmetry.newsprompter.data.TextTools
import com.andrewmetry.newsprompter.ui.components.AppCard
import com.andrewmetry.newsprompter.ui.components.ConfirmDialog
import com.andrewmetry.newsprompter.ui.components.EmptyState
import com.andrewmetry.newsprompter.ui.components.PrimaryButton
import com.andrewmetry.newsprompter.ui.components.QuietButton
import com.andrewmetry.newsprompter.ui.components.ScreenHeader
import com.andrewmetry.newsprompter.ui.components.SecondaryButton
import com.andrewmetry.newsprompter.ui.components.forContent
import com.andrewmetry.newsprompter.ui.theme.NP
import com.andrewmetry.newsprompter.util.Format
import kotlinx.coroutines.launch

@Composable
fun ScriptsTab(
    onNew: () -> Unit,
    onEdit: (String) -> Unit,
    onPrompt: (String) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val scripts by AppGraph.scripts.items.collectAsState()
    val sorted = remember(scripts) { scripts.sortedByDescending { it.updatedAt } }
    var toDelete by remember { mutableStateOf<Script?>(null) }
    val scope = rememberCoroutineScope()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            ScreenHeader(
                title = "Scripts",
                subtitle = when (sorted.size) {
                    0 -> "Your teleprompter library"
                    1 -> "1 script saved on this phone"
                    else -> "${sorted.size} scripts saved on this phone"
                },
            ) {
                QuietButton("Settings", onClick = onOpenSettings)
            }
        }
        if (sorted.isEmpty()) {
            item {
                EmptyState(
                    title = "No scripts yet",
                    message = "Tap “New script” to write or paste your first script. Each line becomes one paragraph in the prompter.",
                    glyph = "¶",
                    actionLabel = "New script",
                    onAction = onNew,
                )
            }
        }
        items(sorted, key = { it.id }) { script ->
            ScriptCard(
                script = script,
                onPrompt = { onPrompt(script.id) },
                onEdit = { onEdit(script.id) },
                onDelete = { toDelete = script },
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
    }

    toDelete?.let { script ->
        ConfirmDialog(
            title = "Delete this script?",
            message = "“${script.title}” will be removed from this phone. This can't be undone.",
            confirmLabel = "Delete script",
            onConfirm = {
                scope.launch { AppGraph.scripts.delete(script.id) }
                toDelete = null
            },
            onDismiss = { toDelete = null },
        )
    }
}

@Composable
private fun ScriptCard(
    script: Script,
    onPrompt: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val paragraphCount = remember(script.body) { TextTools.paragraphs(script.body).size }
    val preview = remember(script.body) { TextTools.preview(script.body) }
    AppCard(modifier) {
        Text(
            script.title,
            style = MaterialTheme.typography.headlineSmall.forContent(script.title),
            color = NP.Text,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth(),
        )
        if (preview.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(
                preview,
                style = MaterialTheme.typography.bodyLarge.forContent(preview),
                color = NP.Muted,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "${if (paragraphCount == 1) "1 paragraph" else "$paragraphCount paragraphs"} · Edited ${Format.dateTime(script.updatedAt)}",
            style = MaterialTheme.typography.bodySmall,
            color = NP.Faint,
        )
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            PrimaryButton("Prompt & film", onClick = onPrompt, modifier = Modifier.weight(1.4f), minHeight = 50.dp)
            SecondaryButton("Edit", onClick = onEdit, modifier = Modifier.weight(0.8f), minHeight = 50.dp, horizontalPadding = 8.dp)
            SecondaryButton("Delete", onClick = onDelete, modifier = Modifier.weight(0.9f), tint = NP.Red, minHeight = 50.dp, horizontalPadding = 8.dp)
        }
    }
}
