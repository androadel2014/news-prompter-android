package com.andrewmetry.newsprompter.ui.editor

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.andrewmetry.newsprompter.AppGraph
import com.andrewmetry.newsprompter.data.TextTools
import com.andrewmetry.newsprompter.ui.components.ConfirmDialog
import com.andrewmetry.newsprompter.ui.components.PrimaryButton
import com.andrewmetry.newsprompter.ui.components.QuietButton
import com.andrewmetry.newsprompter.ui.components.SecondaryButton
import com.andrewmetry.newsprompter.ui.theme.NP
import kotlinx.coroutines.launch

@Composable
fun ScriptEditorScreen(
    scriptId: String?,
    onClose: () -> Unit,
    onSavedAndPrompt: (String) -> Unit,
) {
    val existing = remember(scriptId) { scriptId?.let { AppGraph.scripts.get(it) } }
    var title by rememberSaveable { mutableStateOf(existing?.title.orEmpty()) }
    var body by rememberSaveable { mutableStateOf(existing?.body.orEmpty()) }
    var confirmDiscard by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val dirty = title != existing?.title.orEmpty() || body != existing?.body.orEmpty()
    val paragraphCount = remember(body) { TextTools.paragraphs(body).size }
    val canSave = body.isNotBlank()

    fun save(thenPrompt: Boolean) {
        scope.launch {
            val saved = AppGraph.scripts.save(existing?.id, title, body)
            if (thenPrompt) onSavedAndPrompt(saved.id) else onClose()
        }
    }

    BackHandler(enabled = dirty) { confirmDiscard = true }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            QuietButton("Cancel", onClick = { if (dirty) confirmDiscard = true else onClose() })
            Text(
                if (existing == null) "New script" else "Edit script",
                style = MaterialTheme.typography.titleMedium,
                color = NP.Text,
                modifier = Modifier.weight(1f),
            )
            QuietButton("Save", onClick = { save(false) }, tint = NP.Gold, enabled = canSave)
        }

        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
        ) {
            val fieldColors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = NP.Gold,
                unfocusedBorderColor = NP.Outline,
                focusedContainerColor = NP.Surface,
                unfocusedContainerColor = NP.Surface,
                cursorColor = NP.Gold,
                focusedLabelColor = NP.Gold,
                unfocusedLabelColor = NP.Muted,
                focusedTextColor = NP.Text,
                unfocusedTextColor = NP.Text,
            )
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Title") },
                placeholder = { Text("e.g. Evening bulletin") },
                singleLine = true,
                textStyle = TextStyle(fontSize = 20.sp, textDirection = TextDirection.Content, color = NP.Text),
                shape = RoundedCornerShape(16.dp),
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = body,
                onValueChange = { body = it },
                label = { Text("Script") },
                placeholder = { Text("Write or paste the script here. Press Enter to start a new paragraph.") },
                textStyle = TextStyle(fontSize = 18.sp, lineHeight = 28.sp, textDirection = TextDirection.Content, color = NP.Text),
                shape = RoundedCornerShape(16.dp),
                colors = fieldColors,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 320.dp),
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Each line becomes one paragraph in the prompter · " +
                    if (paragraphCount == 1) "1 paragraph" else "$paragraphCount paragraphs",
                style = MaterialTheme.typography.bodySmall,
                color = NP.Faint,
            )
            Spacer(Modifier.height(20.dp))
            PrimaryButton(
                "Save and open in prompter",
                onClick = { save(true) },
                enabled = canSave,
                modifier = Modifier.fillMaxWidth(),
            )
            if (!canSave) {
                Spacer(Modifier.height(6.dp))
                Text("Add some script text to save.", style = MaterialTheme.typography.bodySmall, color = NP.Muted)
            }
            if (existing != null) {
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryButton(
                        "Delete script",
                        onClick = { confirmDelete = true },
                        tint = NP.Red,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            Spacer(Modifier.height(32.dp))
        }
    }

    if (confirmDiscard) {
        ConfirmDialog(
            title = "Discard your changes?",
            message = "You have edits that aren't saved yet.",
            confirmLabel = "Discard",
            dismissLabel = "Keep editing",
            onConfirm = {
                confirmDiscard = false
                onClose()
            },
            onDismiss = { confirmDiscard = false },
        )
    }
    if (confirmDelete && existing != null) {
        ConfirmDialog(
            title = "Delete this script?",
            message = "“${existing.title}” will be removed from this phone. This can't be undone.",
            confirmLabel = "Delete script",
            onConfirm = {
                confirmDelete = false
                scope.launch {
                    AppGraph.scripts.delete(existing.id)
                    onClose()
                }
            },
            onDismiss = { confirmDelete = false },
        )
    }
}
