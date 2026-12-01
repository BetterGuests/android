package com.betterguests.app.data

import java.io.IOException
import java.net.ServerSocket
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

private const val PHOTO = "jpeg-bytes"
private const val WAIT_MS = 5_000L

private class MapMemory : ScreenMemory {
    private val values = mutableMapOf<String, String>()

    override fun get(key: String): String? = values[key]

    override fun set(key: String, value: String?) {
        if (value == null) values.remove(key) else values[key] = value
    }
}

private class FakeFiles : PhotoFiles {
    val stored = mutableMapOf<String, String>()
    var broken: PhotoProblem? = null
    private var next = 0

    override fun newCapture(): String = "capture-${next++}".also { stored[it] = "" }

    override suspend fun prepare(source: String): String {
        broken?.let { throw it }
        return "prepared-${next++}".also { stored[it] = PHOTO }
    }

    override suspend fun read(path: String): ByteArray = stored.getValue(path).toByteArray()

    override fun exists(path: String): Boolean = !stored[path].isNullOrEmpty()

    override fun delete(path: String) {
        stored.remove(path)
    }
}

class ChorePhotosTest {
    private val server = StubServer()
    private val member = HttpMemberSource(ApiClient(server.url, { "t" }))
    private val memory = MapMemory()
    private val files = FakeFiles()
    private val ticket = """{"upload_url":"${server.url}/bucket/k.jpg?sig=1","photo_key":"cashback/b1/k.jpg"}"""

    @After
    fun stop() = server.close()

    private fun desk() = PhotoDesk(memory, files, CoroutineScope(Dispatchers.Unconfined)) { task, photo ->
        member.submitTaskPhoto("b1", task, photo)
    }

    private fun PhotoDesk.take(taskKey: String = "run_dishwasher") {
        val path = startCapture(taskKey)!!
        files.stored[path] = "raw"
        finishCapture(true)
    }

    private fun PhotoDesk.sendAndWait(onSent: suspend (PhotoDraft) -> Unit = {}) = runBlocking {
        send(onSent)
        withTimeout(WAIT_MS) { state.first { !it.sending } }
    }

    private fun uploadSucceeds() {
        server.reply(201, ticket)
        server.reply(200)
        server.reply(201, "{}")
    }

    @Test
    fun aPhotoAsksForATicketPutsTheBytesThenConfirmsTheKey() = runBlocking {
        uploadSucceeds()

        member.submitTaskPhoto("b1", "run_dishwasher", PHOTO.toByteArray())

        val asked = server.received()
        val body = JSONObject(asked.body)
        assertEquals("POST", asked.method)
        assertEquals("/api/v1/bookings/b1/cashback/tasks/run_dishwasher/photo-upload", asked.path)
        assertEquals(setOf("content_type", "size_bytes"), body.keys().asSequence().toSet())
        assertEquals("image/jpeg", body.getString("content_type"))
        assertEquals(PHOTO.length, body.getInt("size_bytes"))
        val put = server.received()
        assertEquals("PUT", put.method)
        assertEquals("/bucket/k.jpg?sig=1", put.path)
        assertEquals("image/jpeg", put.headers["content-type"])
        assertEquals(PHOTO.length.toString(), put.headers["content-length"])
        assertNull(put.headers["authorization"])
        assertEquals(PHOTO, put.body)
        val confirmed = server.received()
        assertEquals("/api/v1/bookings/b1/cashback/tasks/run_dishwasher/photo", confirmed.path)
        assertEquals("Bearer t", confirmed.headers["authorization"])
        assertEquals(setOf("photo_key"), JSONObject(confirmed.body).keys().asSequence().toSet())
        assertEquals("cashback/b1/k.jpg", JSONObject(confirmed.body).getString("photo_key"))
    }

    @Test
    fun aRefusedUploadIsNeverConfirmed() {
        server.reply(201, ticket)
        server.reply(403)

        val failure = assertThrows(ApiException::class.java) {
            runBlocking { member.submitTaskPhoto("b1", "k", PHOTO.toByteArray()) }
        }

        assertEquals("The upload was refused.", failure.message)
        server.received()
        server.received()
        assertEquals(0, server.pending)
    }

    @Test
    fun aDroppedUploadSaysItDidNotFinish() {
        val closed = ServerSocket(0).use { it.localPort }
        server.reply(201, """{"upload_url":"http://127.0.0.1:$closed/k","photo_key":"k"}""")

        val failure = assertThrows(ApiException::class.java) {
            runBlocking { member.submitTaskPhoto("b1", "k", PHOTO.toByteArray()) }
        }

        assertEquals(
            "The upload did not finish. Check your connection and try again.",
            describePhotoError(failure),
        )
    }

    @Test
    fun aFailedSendKeepsThePhotoAndTheRetryStartsWithAFreshTicket() {
        val desk = desk()
        desk.take()
        server.reply(201, ticket)
        server.reply(500)

        desk.sendAndWait()

        val kept = desk.state.value.draft!!
        assertEquals("Something went wrong. Try again.", desk.state.value.problem)
        assertTrue(files.exists(kept.path))
        uploadSucceeds()
        val sent = mutableListOf<String>()

        desk.sendAndWait { sent += it.taskKey }

        assertEquals(
            listOf("photo-upload", "k.jpg?sig=1", "photo-upload", "k.jpg?sig=1", "photo"),
            List(5) { server.received().path.substringAfterLast('/') },
        )
        assertEquals(listOf("run_dishwasher"), sent)
        assertNull(desk.state.value.draft)
    }

    @Test
    fun aSecondTapWhileSendingIsIgnored() = runBlocking {
        val desk = desk()
        desk.take()

        desk.send({})
        desk.send({})
        assertNull(desk.startCapture("other"))
        uploadSucceeds()
        withTimeout(WAIT_MS) { desk.state.first { !it.sending } }

        List(3) { server.received() }
        assertEquals(0, server.pending)
    }

    @Test
    fun theServerReasonIsShownWhenThePhotoWindowHasClosed() {
        val desk = desk()
        desk.take()
        server.reply(409, """{"error":"photos are closed for this stay"}""")

        desk.sendAndWait()

        assertEquals("photos are closed for this stay", desk.state.value.problem)
    }

    @Test
    fun uploadErrorsReadLikeTheWebsite() {
        fun words(status: Int, message: String = "detail") = describePhotoError(ApiException(status, message))

        assertEquals("Photo upload is not ready yet. Try again later.", words(503))
        assertEquals("Please sign in to see this.", words(401))
        assertEquals("We could not find this booking.", words(404))
        assertEquals("You do not have access to this.", words(403))
        assertEquals("Something went wrong. Try again.", words(502))
        assertEquals("Something went wrong. Try again.", words(400, ""))
        assertEquals("detail", words(400))
        assertEquals("We could not reach the server.", words(0, "We could not reach the server."))
        assertEquals("unreadable", describePhotoError(IOException("unreadable")))
    }

    @Test
    fun cancellingTheCameraDropsTheEmptyFileQuietly() {
        val desk = desk()
        val path = desk.startCapture("k")!!

        desk.finishCapture(false)

        assertFalse(path in files.stored)
        assertNull(desk.state.value.draft)
        assertNull(desk.state.value.problem)
    }

    @Test
    fun aCaptureThatReturnsAfterTheAppWasRestartedStillBecomesTheDraft() {
        val path = desk().startCapture("empty_fridge")!!
        files.stored[path] = "raw"

        val restored = desk()
        restored.finishCapture(true)

        assertEquals("empty_fridge", restored.state.value.draft?.taskKey)
        assertFalse(path in files.stored)
    }

    @Test
    fun aDraftSurvivesARestartOnlyWhileItsFileExists() {
        desk().take()
        val draft = desk().state.value.draft!!

        files.delete(draft.path)

        assertNull(desk().state.value.draft)
    }

    @Test
    fun anUnreadablePhotoIsReportedAndNothingIsKept() {
        val desk = desk()
        files.broken = PhotoProblem(PHOTO_UNREADABLE)

        desk.take()

        assertEquals(PHOTO_UNREADABLE, desk.state.value.problem)
        assertNull(desk.state.value.draft)
        assertTrue(files.stored.isEmpty())
    }

    @Test
    fun aClearedCacheIsReportedInsteadOfSendingNothing() {
        val desk = desk()
        desk.take()
        files.stored.clear()

        desk.sendAndWait()

        assertEquals(PHOTO_EMPTY, desk.state.value.problem)
        assertNull(desk.state.value.draft)
        assertEquals(0, server.pending)
    }

    @Test
    fun aMissingCameraDeletesTheFileAndSaysSo() {
        val desk = desk()
        desk.startCapture("k")

        desk.cameraFailed(CAMERA_MISSING)

        assertEquals(CAMERA_MISSING, desk.state.value.problem)
        assertTrue(files.stored.isEmpty())
    }

    @Test
    fun largePhotosShrinkToTheLongestEdgeAndSmallOnesStay() {
        assertEquals(PhotoSize(2560, 1920), fittedSize(4000, 3000))
        assertEquals(PhotoSize(1920, 2560), fittedSize(3000, 4000))
        assertEquals(PhotoSize(800, 600), fittedSize(800, 600))
        assertEquals(PhotoSize(2560, 1), fittedSize(20_000, 1))
        assertEquals(1, sampleSizeFor(4000, 3000))
        assertEquals(2, sampleSizeFor(8000, 6000))
        assertEquals(4, sampleSizeFor(12_000, 9000))
    }

    @Test
    fun everyCameraRotationIsTurnedUpright() {
        val turns = (1..8).map { uprightFor(it).let { turn -> turn.mirrored to turn.degrees } }

        assertEquals(
            listOf(
                false to 0, true to 0, false to 180, true to 180,
                true to 270, false to 90, true to 90, false to 270,
            ),
            turns,
        )
        assertEquals(Upright(false, 0), uprightFor(0))
    }
}
