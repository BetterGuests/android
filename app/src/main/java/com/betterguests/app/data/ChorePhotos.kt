package com.betterguests.app.data

import java.io.IOException
import java.net.HttpURLConnection
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

const val PHOTO_CONTENT_TYPE = "image/jpeg"
const val PHOTO_QUALITY = 86
const val MAX_PHOTO_BYTES = 10L * 1024 * 1024
const val MAX_PHOTO_EDGE = 2560

const val PHOTO_UNREADABLE = "We could not read that photo. Take another."
const val PHOTO_UNPREPARED = "We could not prepare that photo. Take another."
const val PHOTO_TOO_BIG = "That photo is too big. Take another."
const val PHOTO_EMPTY = "That photo is empty. Take another."
const val CAMERA_MISSING = "Camera did not open. Check this phone has a camera app."
const val CAMERA_BLOCKED = "Camera access is off. Allow it in Settings."

private const val PENDING_TASK = "photo_pending_task"
private const val PENDING_PATH = "photo_pending_path"
private const val DRAFT_TASK = "photo_draft_task"
private const val DRAFT_PATH = "photo_draft_path"

class PhotoProblem(message: String, cause: Throwable? = null) : IOException(message, cause)

data class PhotoSize(val width: Int, val height: Int)

fun fittedSize(width: Int, height: Int): PhotoSize {
    val scale = minOf(1.0, MAX_PHOTO_EDGE.toDouble() / max(max(width, height), 1))
    return PhotoSize(max((width * scale).roundToInt(), 1), max((height * scale).roundToInt(), 1))
}

fun sampleSizeFor(width: Int, height: Int): Int {
    var sample = 1
    while (max(width, height) / (sample * 2) >= MAX_PHOTO_EDGE) sample *= 2
    return sample
}

data class Upright(val mirrored: Boolean, val degrees: Int)

fun uprightFor(exifOrientation: Int): Upright = when (exifOrientation) {
    2 -> Upright(true, 0)
    3 -> Upright(false, 180)
    4 -> Upright(true, 180)
    5 -> Upright(true, 270)
    6 -> Upright(false, 90)
    7 -> Upright(true, 90)
    8 -> Upright(false, 270)
    else -> Upright(false, 0)
}

fun describePhotoError(failure: IOException): String {
    val status = (failure as? ApiException)?.status
    val message = failure.message.orEmpty()
    return when {
        status == HttpURLConnection.HTTP_UNAVAILABLE -> "Photo upload is not ready yet. Try again later."
        status == HttpURLConnection.HTTP_UNAUTHORIZED -> "Please sign in to see this."
        status == HttpURLConnection.HTTP_NOT_FOUND -> "We could not find this booking."
        status == HttpURLConnection.HTTP_FORBIDDEN -> "You do not have access to this."
        message.isEmpty() || (status ?: 0) >= HttpURLConnection.HTTP_INTERNAL_ERROR ->
            "Something went wrong. Try again."
        else -> message
    }
}

interface ScreenMemory {
    operator fun get(key: String): String?

    operator fun set(key: String, value: String?)
}

interface PhotoFiles {
    fun newCapture(): String

    suspend fun prepare(source: String): String

    suspend fun read(path: String): ByteArray

    fun exists(path: String): Boolean

    fun delete(path: String)
}

data class PhotoDraft(val taskKey: String, val path: String)

data class PhotoDeskState(
    val draft: PhotoDraft? = null,
    val preparing: Boolean = false,
    val sending: Boolean = false,
    val problem: String? = null,
) {
    val busy: Boolean get() = preparing || sending

    fun draftFor(taskKey: String): PhotoDraft? = draft?.takeIf { it.taskKey == taskKey }
}

class PhotoDesk(
    private val memory: ScreenMemory,
    private val files: PhotoFiles,
    private val scope: CoroutineScope,
    private val upload: suspend (taskKey: String, photo: ByteArray) -> Unit,
) {
    private val mutableState = MutableStateFlow(PhotoDeskState(draft = rememberedDraft()))
    val state: StateFlow<PhotoDeskState> = mutableState

    fun startCapture(taskKey: String): String? {
        if (mutableState.value.busy) return null
        val path = files.newCapture()
        memory[PENDING_TASK] = taskKey
        memory[PENDING_PATH] = path
        return path
    }

    fun finishCapture(saved: Boolean) {
        val taskKey = memory[PENDING_TASK] ?: return
        val path = memory[PENDING_PATH] ?: return
        forgetPending()
        if (saved) prepare(taskKey, path) else files.delete(path)
    }

    fun cameraFailed(message: String) {
        memory[PENDING_PATH]?.let(files::delete)
        forgetPending()
        mutableState.update { it.copy(problem = message) }
    }

    fun discard() {
        if (mutableState.value.sending) return
        mutableState.value.draft?.let { files.delete(it.path) }
        keepDraft(null)
    }

    fun send(onSent: suspend (PhotoDraft) -> Unit) {
        val draft = mutableState.value.draft ?: return
        if (mutableState.value.busy) return
        if (!files.exists(draft.path)) {
            keepDraft(null)
            mutableState.update { it.copy(problem = PHOTO_EMPTY) }
            return
        }
        mutableState.update { it.copy(sending = true) }
        scope.launch {
            withContext(NonCancellable) {
                try {
                    upload(draft.taskKey, files.read(draft.path))
                    onSent(draft)
                    keepDraft(null)
                } catch (failure: IOException) {
                    mutableState.update { it.copy(problem = describePhotoError(failure)) }
                } finally {
                    mutableState.update { it.copy(sending = false) }
                }
            }
        }
    }

    fun problemShown() {
        mutableState.update { it.copy(problem = null) }
    }

    private fun prepare(taskKey: String, source: String) {
        mutableState.update { it.copy(preparing = true) }
        scope.launch {
            try {
                val path = files.prepare(source)
                mutableState.value.draft?.let { files.delete(it.path) }
                keepDraft(PhotoDraft(taskKey, path))
            } catch (failure: IOException) {
                mutableState.value.draft?.let { files.delete(it.path) }
                keepDraft(null)
                mutableState.update { it.copy(problem = (failure as? PhotoProblem)?.message ?: PHOTO_UNREADABLE) }
            } finally {
                files.delete(source)
                mutableState.update { it.copy(preparing = false) }
            }
        }
    }

    private fun forgetPending() {
        memory[PENDING_TASK] = null
        memory[PENDING_PATH] = null
    }

    private fun keepDraft(draft: PhotoDraft?) {
        memory[DRAFT_TASK] = draft?.taskKey
        memory[DRAFT_PATH] = draft?.path
        mutableState.update { it.copy(draft = draft) }
    }

    private fun rememberedDraft(): PhotoDraft? {
        val taskKey = memory[DRAFT_TASK] ?: return null
        val path = memory[DRAFT_PATH]?.takeIf(files::exists) ?: return null
        return PhotoDraft(taskKey, path)
    }
}
