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
    data object Empty : RunState
    data object Reading : RunState
    data object Ready : RunState
    data class Running(val step: Step, val fraction: Float? = null) : RunState
    data class Failed(val code: AnalysisErrorCode) : RunState
    data class Done(val id: Long) : RunState
}

internal class RunViewModel(
    application: Application,
    val client: AnalysisClient,
    val policy: UploadPolicy = UploadPolicy(),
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
    var state by mutableStateOf<RunState>(RunState.Empty)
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

    fun usePC(input: VideoInfo) {
        if (state is RunState.Running) return
        task?.cancel()
        lastUri = null
        video = input
        memo = ""
        state = RunState.Ready
    }

    fun select(uri: Uri) {
        if (state is RunState.Running) return
        task?.cancel()
        lastUri = uri
        video = null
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
        if (state is RunState.Running) return
        task?.cancel()
        lastUri = null
        video = null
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
        if (state is RunState.Running || state == RunState.Reading) return
        val input = video ?: return
        validateVideo(input, policy).hardErrors.firstOrNull()?.let {
            state = RunState.Failed(it)
            return
        }
        val conditions = memo.trim()
        state = RunState.Running(Step.UPLOAD)
        task = viewModelScope.launch {
            try {
                val payload = client.analyze(AnalysisRequest(input, speed.replace(",", ".").toDoubleOrNull())) { step, fraction ->
                    state = RunState.Running(step, fraction?.takeIf { it.isFinite() }?.coerceIn(0f, 1f))
                }
                check(payload.result.isDemo == isDemo)
                state = RunState.Running(Step.SAVE)
                storageLock.withLock {
                    val saved = withContext(Dispatchers.IO) { history.add(input.name, conditions, payload) }
                    records = listOf(saved) + records.orEmpty()
                    state = RunState.Done(saved.id)
                    if (storageError != null) reload()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: AnalysisFailure) {
                state = RunState.Failed(e.code)
            } catch (_: Exception) {
                state = RunState.Failed(if ((state as? RunState.Running)?.step == Step.SAVE)
                    AnalysisErrorCode.STORAGE_ERROR
                else AnalysisErrorCode.UNKNOWN)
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
        } else if (state is RunState.Running) {
            task?.cancel()
            state = RunState.Ready
        }
    }

    fun delete(id: Long) {
        viewModelScope.launch {
            storageLock.withLock {
                try {
                    withContext(Dispatchers.IO) { history.remove(id) }
                    records = records?.filterNot { it.id == id }
                    if ((state as? RunState.Done)?.id == id) state = RunState.Ready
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
