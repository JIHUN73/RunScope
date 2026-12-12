package app.runscope.mobile.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.runscope.mobile.data.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun WifiDialog(client: PcClient, onDismiss: () -> Unit) {
    var code by remember { mutableStateOf("") }
    var ip by remember { mutableStateOf("") }
    var manual by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Wi-Fi로 PC 연결") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("PC와 휴대폰을 같은 Wi-Fi에 연결하고 PC에서 RunScope Wi-Fi를 실행하세요.")
                Text("실행기에 표시된 코드를 5분 안에 입력하세요. 실행기를 다시 열면 코드가 바뀌어요.",
                    style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(value = code, onValueChange = {
                    code = cleanCode(it).take(12)
                    error = null
                }, enabled = !busy, singleLine = true, label = { Text("연결 코드 12자") },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters,
                        keyboardType = KeyboardType.Ascii, autoCorrectEnabled = false),
                    modifier = Modifier.fillMaxWidth())
                if (manual) {
                    OutlinedTextField(value = ip, onValueChange = {
                        ip = it.filter { c -> c in '0'..'9' || c=='.' }.take(15)
                    }, enabled = !busy, singleLine = true, label = { Text("PC 주소 (선택)") },
                        supportingText = { Text("비워 두면 자동으로 찾아요.") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                        modifier = Modifier.fillMaxWidth())
                } else TextButton(enabled = !busy, onClick = { manual = true }) { Text("PC 주소 직접 입력") }
                if (busy) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text("PC를 확인하고 있어요.")
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                client.address?.let {
                    Text("연결을 지운 뒤 같은 PC에 다시 연결하려면 PC 실행기를 재시작하세요.",
                        style = MaterialTheme.typography.bodySmall)
                    TextButton(enabled = !busy, onClick = { client.forgetWifi(); onDismiss() }) {
                        Text("저장된 연결 지우기 · $it")
                    }
                }
            }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("닫기") } },
        confirmButton = {
            Button(enabled = !busy && code.length == 12, onClick = {
                busy = true
                error = null
                scope.launch {
                    try {
                        client.pair(code,ip)
                        onDismiss()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: PairError) {
                        error = e.explanation
                        manual = true
                    } catch (_: Exception) {
                        error = "연결할 수 없어요. PC 실행기와 사설망 방화벽 설정을 확인해 주세요."
                    } finally { busy = false }
                }
            }) { Text("연결") }
        })
}
