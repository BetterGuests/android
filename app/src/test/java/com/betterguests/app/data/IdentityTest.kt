package com.betterguests.app.data

import kotlin.math.abs
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val WIDTH = 320
private const val HEIGHT = 200

class IdentityTest {
    private val server = StubServer()
    private val identity = HttpIdentityGateway(ApiClient(server.url, { "t" }))

    @After
    fun stop() = server.close()

    private fun picture(card: Boolean): LumaFrame {
        val guide = idSampleGuide(WIDTH, HEIGHT)
        return LumaFrame(
            WIDTH,
            HEIGHT,
            IntArray(WIDTH * HEIGHT) { at ->
                val x = at % WIDTH
                val y = at / WIDTH
                val inside = x >= guide.x && x < guide.x + guide.width && y >= guide.y && y < guide.y + guide.height
                if (card && inside) 200 else 90
            },
        )
    }

    private fun placed(grow: Float = 1f, shift: Int = 0, noise: Int = 0, seed: Long = 1): LumaFrame {
        val guide = idSampleGuide(WIDTH, HEIGHT)
        val random = java.util.Random(seed)
        return LumaFrame(
            WIDTH,
            HEIGHT,
            IntArray(WIDTH * HEIGHT) { at ->
                val inside = abs(at % WIDTH - guide.x - guide.width / 2 - shift) <= guide.width * grow / 2 &&
                    abs(at / WIDTH - guide.y - guide.height / 2) <= guide.height * grow / 2
                val jitter = if (noise == 0) 0 else random.nextInt(noise * 2 + 1) - noise
                (if (inside) 180 else 70) + jitter
            },
        )
    }

    private fun found(grow: Float) = cardInFrame(placed(grow), idSampleGuide(WIDTH, HEIGHT))

    @Test
    fun aCardSittingALittleInsideTheFrameIsStillFound() {
        listOf(1.04f, 0.9f, 0.82f).forEach { assertTrue("$it", found(it)) }
    }

    @Test
    fun aCardThatSpillsWellPastTheFrameIsNotFound() {
        assertFalse(found(1.3f))
    }

    @Test
    fun cameraNoiseOnAHeldStillCardIsNotMovement() {
        val rules = IdAutoCapture(IdSide.Front)

        assertTrue((1..6).map { rules.see(placed(noise = 12, seed = it.toLong())) }.last())
    }

    @Test
    fun aRealMoveIsStillMovement() {
        val rules = IdAutoCapture(IdSide.Front)
        rules.see(placed())
        rules.see(placed(shift = 8))

        assertEquals(IdSighting.Moving, rules.sighting)
    }

    @Test
    fun aWobbleCostsOneStepNotAllOfThem() {
        val rules = IdAutoCapture(IdSide.Front)
        repeat(4) { rules.see(placed()) }
        assertFalse(rules.see(placed(shift = 8)))
        assertFalse(rules.see(placed(shift = 8)))

        assertFalse(rules.see(placed(shift = 8)))
        assertTrue(rules.see(placed(shift = 8)))
    }

    @Test
    fun losingTheCardStartsOver() {
        val rules = IdAutoCapture(IdSide.Front)
        repeat(5) { rules.see(placed()) }
        rules.see(picture(card = false))

        assertEquals(listOf(false, false, false, false, false, true), (1..6).map { rules.see(placed()) })
    }

    @Test
    fun aCardThatHoldsStillIsCaptured() {
        val rules = IdAutoCapture(IdSide.Front)
        val taken = (1..6).map { rules.see(picture(card = true)) }

        assertEquals(listOf(false, false, false, false, false, true), taken)
        assertEquals(IdSighting.Searching, rules.sighting)
    }

    private fun cardSetIn(gap: Float): LumaFrame {
        val guide = idSampleGuide(WIDTH, HEIGHT)
        val left = guide.x + guide.width * gap / 2
        val top = guide.y + guide.height * gap / 2
        val right = guide.x + guide.width * (1 - gap / 2)
        val bottom = guide.y + guide.height * (1 - gap / 2)
        return LumaFrame(
            WIDTH,
            HEIGHT,
            IntArray(WIDTH * HEIGHT) { at ->
                val x = at % WIDTH
                val y = at / WIDTH
                if (x >= left && x < right && y >= top && y < bottom) 200 else 90
            },
        )
    }

    @Test
    fun aCardSittingAFairWayInsideTheFrameIsStillCaptured() {
        val rules = IdAutoCapture(IdSide.Front)
        val taken = (1..6).map { rules.see(cardSetIn(gap = 0.3f)) }

        assertTrue(taken.last())
    }

    @Test
    fun oneWobbleCostsOneFrameNotAll() {
        val rules = IdAutoCapture(IdSide.Front)
        repeat(4) { rules.see(picture(card = true)) }
        rules.see(cardSetIn(gap = 0.3f))
        assertEquals(IdSighting.Moving, rules.sighting)

        rules.see(picture(card = true))
        val rest = (1..4).map { rules.see(picture(card = true)) }
        assertEquals(listOf(false, false, false, true), rest)
    }

    @Test
    fun theFrameIsFoundWhereThePreviewShowsIt() {
        val tall = idGuideInPicture(300f, 500f, 480f, 640f, IdSide.Front)
        val wide = idGuide(480f, 640f, IdSide.Front)

        assertTrue(tall.width < wide.width)
        assertEquals(240f, tall.x + tall.width / 2, 0.01f)
        assertEquals(320f, tall.y + tall.height / 2, 0.01f)
        assertEquals(wide.width, idGuideInPicture(480f, 640f, 480f, 640f, IdSide.Front).width, 0.01f)
    }

    @Test
    fun anEmptyOrDarkPictureIsNeverCaptured() {
        val rules = IdAutoCapture(IdSide.Front)
        repeat(20) { assertFalse(rules.see(picture(card = false))) }
        assertEquals(IdSighting.Searching, rules.sighting)

        rules.see(LumaFrame(WIDTH, HEIGHT, IntArray(WIDTH * HEIGHT) { 10 }))
        assertEquals(IdSighting.Dark, rules.sighting)
    }

    @Test
    fun aFlatDarkPhotoIsBlurryAndDark() {
        val flat = LumaFrame(100, 100, IntArray(10_000) { 20 })

        assertEquals(listOf("blurry", "too_dark"), photoProblems(flat))
    }

    @Test
    fun theGuideKeepsTheCardShapeInsideTheStage() {
        val guide = idGuide(1000f, 1600f, IdSide.Front)

        assertEquals(500f, guide.x + guide.width / 2, 0.01f)
        assertEquals(85.6f / 54f, guide.width / guide.height, 0.001f)
        assertTrue(guide.x >= 0 && guide.width <= 1000f)
    }

    @Test
    fun theStepsFollowTheDocumentAndBarcode() {
        assertEquals(listOf(IdSide.Front, IdSide.Back), idSides(IdDocument.DriversLicense))
        assertEquals(listOf(IdSide.Passport), idSides(IdDocument.Passport))
        assertEquals(listOf(IdSide.Front), idSides(IdDocument.StateId, frontOnly = true))
        assertFalse(readsBarcode("TX", skip = false))
        assertTrue(passportOnly("NH"))
        assertEquals(IdStep.Review, nextOpenStep(listOf(IdSide.Front), listOf(IdSide.Front)))
        assertNotNull(idTermsFor(ID_POLICY_VERSION))
    }

    @Test
    fun anUnknownStateCountsAsEnded() {
        assertEquals(IdState.Expired, parseIdSession(JSONObject("""{"id":"s","state":"brand_new"}""")).state)
        assertEquals(IdState.NotStarted, parseIdSession(JSONObject("{}")).state)
    }

    @Test
    fun aPhotoIsPostedAsBytesWithItsSideInTheQuery() = runBlocking {
        server.reply(
            200,
            """{"session":{"id":"s1","state":"document_received","sides_uploaded":["front"]},""" +
                """"quality":{"Problems":["glare"]}}""",
        )

        val upload = identity.upload(
            "s1",
            IdDocument.DriversLicense,
            IdSide.Front,
            "CA",
            false,
            "photo".toByteArray(),
        )

        val sent = server.received()
        assertEquals("POST", sent.method)
        assertEquals(
            "/api/v1/identity/sessions/s1/upload?side=front&document_type=drivers_license&issuing_region=CA",
            sent.path,
        )
        assertEquals("image/jpeg", sent.headers["content-type"])
        assertEquals("photo", sent.body)
        assertEquals(listOf("glare"), upload.problems)
        assertEquals(listOf(IdSide.Front), upload.session.uploaded)
    }
}
