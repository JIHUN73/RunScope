package app.runscope.mobile.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.runscope.mobile.RunViewModel
import app.runscope.mobile.data.*

@Composable
internal fun RecordEditor(model: RunViewModel, record: SavedReport, close: () -> Unit) {
    var name by rememberSaveable(record.id) { mutableStateOf(record.name) }
    var memo by rememberSaveable(record.id) { mutableStateOf(record.editableMemo) }
    AlertDialog(onDismissRequest = { if (!model.modifying) close() },
        title = { Text("기록 편집") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(name, { name = it.take(maxOf(100, record.name.length)) },
                    label = { Text("리포트 이름") }, singleLine = true, isError = name.isBlank())
                record.speedLabel?.let { Text("분석 당시 속도  $it", style = MaterialTheme.typography.bodySmall, color = Muted) }
                OutlinedTextField(memo, { memo = it.take(maxOf(160, record.editableMemo.length)) },
                    label = { Text("촬영 메모") }, minLines = 2, maxLines = 5)
                model.storageError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(onClick = { model.update(record.id, name, memo, close) },
                enabled = name.isNotBlank() && !model.modifying) { Text("저장") }
        },
        dismissButton = { TextButton(enabled = !model.modifying, onClick = close) { Text("취소") } })
}

@Composable
internal fun <T> ChoiceMenu(selected: T, choices: List<T>, title: (T) -> String, select: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { open = true }) {
            Text(title(selected))
            Glyph(app.runscope.mobile.R.drawable.ic_down, tint = LocalContentColor.current, size = 16.dp)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            choices.forEach { option ->
                DropdownMenuItem(text = { Text(title(option)) }, onClick = { open = false; select(option) })
            }
        }
    }
}
