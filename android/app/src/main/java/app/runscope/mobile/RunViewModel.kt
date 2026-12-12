package app.runscope.mobile

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.runscope.mobile.data.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal sealed interface RunState {
    data object Restoring : RunState
    data class Interrupted(val job: ActiveAnalysis, val reason: AnalysisErrorCode? = null) : RunState
    data object Empty : RunState
    data object Reading : RunState
    data object Ready : RunState
    data class Running(
        val step: Step, val fraction: Float? = null, val analysisStartedMs: Long? = null,
    ) : RunState
    data class Failed(val code: AnalysisErrorCode) : RunState
    data class Done(val id: Long) : RunState
}

internal class RunViewModel(
    application: Application,
    val client: AnalysisClient,
    val policy: UploadPolicy = if (client.isDemo) UploadPolicy() else usbPolicy,
    private val history: History = History(application),
) : AndroidViewModel(application) {
    val isDemo get() = client.isDemo
    var corruptedCount by mutableIntStateOf(0)
        private set

    override fun onCleared() {
        history.close()
        super.onCleared()
    }

    private val storageLock = Mutex()
    private var task: Job? = null
    var state by mutableStateOf<RunState>(if (client is PcClient) RunState.Restoring else RunState.Empty)
        private set
    var video by mutableStateOf<VideoInfo?>(null)
        private set
    var speed by mutableStateOf("")
    var memo by mutableStateOf("")
    var records by mutableStateOf<List<SavedReport>?>(null)
        private set
    var storageError by mutableStateOf<String?>(null)
        private set
    private var lastUri: Uri? = null
    var pending by mutableStateOf(PendingDeletes())
        private set
    var syncing by mutableStateOf(false)
        private set
    private val remoteLock = Mutex()

    init { reload() }

    fun reload() {
        viewModelScope.launch {
            storageLock.withLock {
                try {
                    val loaded = withContext(Dispatchers.IO) { history.list() }
                    if (state == RunState.Restoring && client is PcClient) {
                        val saved = withContext(Dispatchers.IO) { history.activeJob() }
                        state = saved?.let { RunState.Interrupted(it) } ?: RunState.Empty
                    }
                    records = loaded.reports
                    corruptedCount = loaded.corruptedCount
                    storageError = null
                    retryDeletes()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    storageError = "저장된 기록을 읽지 못했어요."
                }
            }
        }
    }

    private val busy get() = state is RunState.Running || state is RunState.Interrupted || state == RunState.Restoring

    fun select(uri: Uri) {
        if (busy) return
        task?.cancel()
        lastUri = uri
        video = null
        speed = ""
        memo = ""
        state = RunState.Reading
        task = viewModelScope.launch {
            try {
                video = withContext(Dispatchers.IO) { readVideo(getApplication(), uri) }
                state = RunState.Ready
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                state = RunState.Failed(AnalysisErrorCode.VIDEO_CORRUPTED)
            }
        }
    }

    fun clearSelection() {
        if (busy) return
        task?.cancel()
        lastUri = null
        video = null
        speed = ""
        memo = ""
        state = RunState.Empty
    }

    fun editConditions() {
        if (state is RunState.Done && video != null) state = RunState.Ready
    }

    fun previewFailed(input: VideoInfo) {
        if (state == RunState.Ready && video === input) {
            video = null
            state = RunState.Failed(AnalysisErrorCode.VIDEO_CORRUPTED)
        }
    }

    fun start() {
        if (busy || state == RunState.Reading) return
        val input = video ?: return
        validateVideo(input, policy).hardErrors.firstOrNull()?.let {
            state = RunState.Failed(it)
            return
        }
        val kmh = if (isDemo) null else parseSpeed(speed) ?: run {
            state = RunState.Failed(AnalysisErrorCode.INVALID_SPEED)
            return
        }
        val conditions = listOfNotNull(kmh?.let { "$it km/h" }, memo.trim().ifEmpty { null }).joinToString(" · ")
        analyze(AnalysisRequest(input, kmh), input.name, conditions, null)
    }

    fun resumeAnalysis() {
        val stopped = state as? RunState.Interrupted ?: return
        val job = stopped.job
        analyze(null, job.name, job.conditions, job)
    }

    private suspend fun retire(job: ActiveAnalysis) {
        storageLock.withLock {
            withContext(Dispatchers.IO) { history.discardJob(job.jobId) }
        }
        retryDeletes()
    }

    private fun analyze(request: AnalysisRequest?, name: String, conditions: String, resume: ActiveAnalysis?) {
        state = RunState.Running(if (isDemo) Step.UPLOAD else Step.DISCOVER)
        task = viewModelScope.launch {
            var checkpoint = resume
            try {
                val progress: (Step, Float?) -> Unit = { step, fraction ->
                    val started = if (step == Step.ANALYZE && !isDemo) {
                        (state as? RunState.Running)?.analysisStartedMs ?: android.os.SystemClock.elapsedRealtime()
                    } else null
                    state = RunState.Running(step, fraction?.takeIf { it.isFinite() }?.coerceIn(0f, 1f), started)
                }
                val payload = if (client is PcClient) {
                    client.tracked(request, resume?.jobId, progress) { id ->
                        val accepted = ActiveAnalysis(id, name, conditions)
                        try {
                            storageLock.withLock { history.rememberJob(accepted) }
                        } catch (e: Exception) {
                            throw AnalysisFailure(AnalysisErrorCode.STORAGE_ERROR)
                        }
                        checkpoint = accepted
                    }
                } else client.analyze(requireNotNull(request), progress)
                check(payload.result.isDemo == isDemo)
                state = RunState.Running(Step.SAVE)
                storageLock.withLock {
                    val saved = withContext(Dispatchers.IO) {
                        history.add(name, conditions, payload, finishJob = checkpoint != null)
                    }
                    records = listOf(saved) + records.orEmpty()
                    state = RunState.Done(saved.id)
                    if (storageError != null) reload()
                }
                if (!isDemo && !payload.remoteCleared) retryDeletes()
            } catch (e: CancellationException) {
                // Only the explicit cancel action should discard the durable checkpoint.
                throw e
            } catch (e: Exception) {
                val code = (e as? AnalysisFailure)?.code ?: if ((state as? RunState.Running)?.step == Step.SAVE)
                    AnalysisErrorCode.STORAGE_ERROR else AnalysisErrorCode.UNKNOWN
                val active = checkpoint
                val retryable = code in setOf(AnalysisErrorCode.NETWORK_ERROR, AnalysisErrorCode.PC_NOT_FOUND,
                    AnalysisErrorCode.SERVER_ERROR, AnalysisErrorCode.SESSION_CHANGED, AnalysisErrorCode.STORAGE_ERROR)
                if (active != null && retryable) {
                    state = RunState.Interrupted(active, code)
                } else {
                    if (active != null) {
                        try { retire(active) } catch (e: CancellationException) { throw e }
                        catch (_: Exception) {
                            state = RunState.Interrupted(active, AnalysisErrorCode.STORAGE_ERROR)
                            return@launch
                        }
                    }
                    state = RunState.Failed(code)
                }
            }
        }
    }

    fun retry() {
        if (video == null) {
            lastUri?.let(::select)
        } else {
            start()
        }
    }

    fun cancel() {
        if ((state as? RunState.Running)?.step == Step.SAVE) return
        if (state == RunState.Reading) {
            clearSelection()
        } else if (state is RunState.Running || state is RunState.Interrupted) {
            val running = task
            state = RunState.Restoring
            running?.cancel()
            viewModelScope.launch {
                running?.join()
                try {
                    if (client is PcClient) {
                        val active = storageLock.withLock { withContext(Dispatchers.IO) { history.activeJob() } }
                        if (active != null) retire(active)
                    }
                    state = if (video == null) RunState.Empty else RunState.Ready
                } catch (e: CancellationException) { throw e }
                catch (_: Exception) { storageError = "중단된 작업을 정리하지 못했어요. 다시 불러와 주세요." }
            }
        }
    }

    var storageBytes by mutableStateOf<Long?>(null)
        private set
    var modifying by mutableStateOf(false)
        private set

    fun measureStorage() {
        viewModelScope.launch {
            storageLock.withLock {
                storageBytes = withContext(Dispatchers.IO) { runCatching { history.storageBytes() }.getOrNull() }
            }
        }
    }

    fun update(id: Long, name: String, memo: String, onSaved: () -> Unit) {
        if (modifying) return
        modifying = true
        viewModelScope.launch {
            try {
                storageLock.withLock {
                    val current = requireNotNull(records?.find { it.id == id })
                    val changed = withContext(Dispatchers.IO) { history.update(current, name, memo) }
                    records = records?.map { if (it.id == id) changed else it }
                    storageError = null
                    onSaved()
                }
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { storageError = "변경 사항을 저장하지 못했어요." }
            finally { modifying = false }
        }
    }

    fun deleteAll(count: Int) {
        if (modifying || busy) return
        modifying = true
        viewModelScope.launch {
            try {
                storageLock.withLock {
                    withContext(Dispatchers.IO) { history.removeAll(count) }
                    records = emptyList()
                    corruptedCount = 0
                    if (state is RunState.Done) clearSelection()
                    storageError = null
                }
                retryDeletes()
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { storageError = "전체 삭제를 완료하지 못했어요. 목록을 확인한 뒤 다시 시도하세요." }
            finally { modifying = false }
        }
    }

    fun delete(id: Long) {
        viewModelScope.launch {
            storageLock.withLock {
                try {
                    withContext(Dispatchers.IO) { history.remove(id) }
                    records = records?.filterNot { it.id == id }
                    if ((state as? RunState.Done)?.id == id) clearSelection()
                    storageError = null
                    retryDeletes()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    storageError = "기록을 삭제하지 못했어요. 다시 시도해 주세요."
                }
            }
        }
    }

    fun retryDeletes() {
        viewModelScope.launch {
            try {
                storageLock.withLock {
                    pending = withContext(Dispatchers.IO) { history.cleanImagesAndListPending() }
                    if (storageBytes != null) measureStorage()
                }
                if (isDemo || pending.jobs.isEmpty()) return@launch
                remoteLock.withLock {
                    syncing = true
                    try {
                        for (job in pending.jobs) {
                            if (!client.confirmDeletion(job)) continue
                            storageLock.withLock {
                                withContext(Dispatchers.IO) { history.confirmRemoteDelete(job) }
                                pending = pending.copy(jobs = pending.jobs - job)
                            }
                        }
                    } finally {
                        syncing = false
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                storageError = "삭제 대기 목록을 확인하지 못했어요. 다시 불러와 주세요."
            }
        }
    }
}

internal suspend fun AnalysisClient.confirmDeletion(job: String): Boolean {
    if (isDemo) return false
    return try {
        val result = kotlinx.coroutines.withTimeoutOrNull(15_000L) {
            withContext(Dispatchers.IO) { deleteRemote(job) }
        }
        result == RemoteDeleteResult.DELETED || result == RemoteDeleteResult.NOT_FOUND
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        false
    }
}
