package com.betterguests.app.data

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class IdRect(val x: Float, val y: Float, val width: Float, val height: Float) {
    fun grown(margin: Float): IdRect =
        IdRect(x - width * margin, y - height * margin, width * (1 + margin * 2), height * (1 + margin * 2))

    fun within(maxWidth: Float, maxHeight: Float): IdRect {
        val left = x.coerceIn(0f, maxWidth)
        val top = y.coerceIn(0f, maxHeight)
        return IdRect(left, top, min(width, maxWidth - left), min(height, maxHeight - top))
    }
}

private const val GUIDE_MAX_WIDTH = 0.92f
private const val GUIDE_MAX_HEIGHT = 0.86f

fun idAspect(side: IdSide): Float = when (side) {
    IdSide.Selfie -> 3f / 4f
    IdSide.Passport -> 125f / 88f
    IdSide.Front, IdSide.Back -> 85.6f / 54f
}

fun idGuide(width: Float, height: Float, side: IdSide): IdRect {
    val aspect = idAspect(side)
    val wide = min(width * GUIDE_MAX_WIDTH, height * GUIDE_MAX_HEIGHT * aspect)
    val tall = wide / aspect
    return IdRect((width - wide) / 2, (height - tall) / 2, wide, tall)
}

fun idGuideInPicture(stageWidth: Float, stageHeight: Float, pictureWidth: Float, pictureHeight: Float, side: IdSide): IdRect {
    if (stageWidth <= 0f || stageHeight <= 0f) return idGuide(pictureWidth, pictureHeight, side)
    val scale = max(stageWidth / pictureWidth, stageHeight / pictureHeight)
    val hiddenX = (pictureWidth * scale - stageWidth) / 2
    val hiddenY = (pictureHeight * scale - stageHeight) / 2
    val guide = idGuide(stageWidth, stageHeight, side)
    return IdRect((guide.x + hiddenX) / scale, (guide.y + hiddenY) / scale, guide.width / scale, guide.height / scale)
}

const val OUTSIDE_PICTURE = -1

class LumaFrame(val width: Int, val height: Int, val luma: IntArray) {
    operator fun get(x: Int, y: Int): Int = luma[y * width + x]
}

private const val EDGE_INSIDE = 0.18f
private const val EDGE_OUTSIDE = 0.06f
private const val EDGE_STEP = 18
private const val EDGE_COVERAGE = 0.5f
private const val SIDES_NEEDED = 3
private const val CORNER_SKIP = 0.1f
private val TILTS = floatArrayOf(-0.12f, -0.09f, -0.06f, -0.03f, 0f, 0.03f, 0.06f, 0.09f, 0.12f)
private const val MOTION_BLOCK = 8
private const val MOTION_LIMIT = 4.5f
private const val DARK_MEAN_LUMA = 60
private const val GLARE_LUMA = 250
private const val MAX_GLARE_FRACTION = 0.08f
private const val MIN_SHARPNESS = 40f
private const val DETAIL_STEP = 4
private const val SUBJECT_DETAIL = 0.02f

private class Edge(
    val from: Int,
    val to: Int,
    val first: Int,
    val last: Int,
    val depth: Int,
    val step: (Int, Int) -> Int,
)

private fun contrast(first: Int, second: Int): Int =
    if (first == OUTSIDE_PICTURE || second == OUTSIDE_PICTURE) 0 else abs(first - second)

private fun coverage(edge: Edge, offset: Int, tilt: Float): Float {
    val middle = (edge.from + edge.to) / 2f
    var hits = 0
    for (along in edge.from until edge.to) {
        val across = (offset + tilt * (along - middle)).roundToInt()
        val found = (across - 1..across + 1).any { near ->
            near >= 1 && near < edge.depth - 1 && edge.step(along, near) >= EDGE_STEP
        }
        if (found) hits += 1
    }
    return hits.toFloat() / max(1, edge.to - edge.from)
}

private fun hasEdge(edge: Edge): Boolean =
    (edge.first..edge.last step 2).any { offset ->
        TILTS.any { coverage(edge, offset, it) >= EDGE_COVERAGE }
    }

fun cardInFrame(frame: LumaFrame, guide: IdRect): Boolean {
    fun across(line: Float, inward: Int): Edge {
        val inside = guide.height * EDGE_INSIDE
        val outside = guide.height * EDGE_OUTSIDE
        return Edge(
            (guide.x + guide.width * CORNER_SKIP).roundToInt(),
            (guide.x + guide.width * (1 - CORNER_SKIP)).roundToInt(),
            (if (inward == 1) line - outside else line - inside).roundToInt(),
            (if (inward == 1) line + inside else line + outside).roundToInt(),
            frame.height,
        ) { x, y -> contrast(frame[x, y - 1], frame[x, y + 1]) }
    }

    fun down(line: Float, inward: Int): Edge {
        val inside = guide.width * EDGE_INSIDE
        val outside = guide.width * EDGE_OUTSIDE
        return Edge(
            (guide.y + guide.height * CORNER_SKIP).roundToInt(),
            (guide.y + guide.height * (1 - CORNER_SKIP)).roundToInt(),
            (if (inward == 1) line - outside else line - inside).roundToInt(),
            (if (inward == 1) line + inside else line + outside).roundToInt(),
            frame.width,
        ) { y, x -> contrast(frame[x - 1, y], frame[x + 1, y]) }
    }

    val edges = listOf(
        across(guide.y, 1),
        across(guide.y + guide.height, -1),
        down(guide.x, 1),
        down(guide.x + guide.width, -1),
    )
    return edges.count(::hasEdge) >= SIDES_NEEDED
}

fun subjectInOval(frame: LumaFrame, guide: IdRect): Boolean {
    var detailed = 0
    var count = 0
    for (y in 1 until frame.height - 1) {
        for (x in 1 until frame.width - 1) {
            val across = (x - guide.x - guide.width / 2) / (guide.width / 2)
            val down = (y - guide.y - guide.height / 2) / (guide.height / 2)
            if (across * across + down * down > 1) continue
            val sideways = contrast(frame[x - 1, y], frame[x + 1, y])
            val upright = contrast(frame[x, y - 1], frame[x, y + 1])
            if (max(sideways, upright) >= EDGE_STEP) detailed += 1
            count += 1
        }
    }
    return count > 0 && detailed.toFloat() / count >= SUBJECT_DETAIL
}

private fun meanLuma(frame: LumaFrame): Float {
    var sum = 0L
    var count = 0
    for (value in frame.luma) {
        if (value == OUTSIDE_PICTURE) continue
        sum += value
        count += 1
    }
    return if (count == 0) 0f else sum.toFloat() / count
}

private fun blockMean(frame: LumaFrame, left: Int, top: Int): Float? {
    var sum = 0
    for (y in top until top + MOTION_BLOCK) {
        for (x in left until left + MOTION_BLOCK) {
            val value = frame[x, y]
            if (value == OUTSIDE_PICTURE) return null
            sum += value
        }
    }
    return sum.toFloat() / (MOTION_BLOCK * MOTION_BLOCK)
}

private fun movement(previous: LumaFrame, next: LumaFrame): Float {
    if (previous.width != next.width || previous.height != next.height) return Float.MAX_VALUE
    var sum = 0f
    var count = 0
    for (top in 0..next.height - MOTION_BLOCK step MOTION_BLOCK) {
        for (left in 0..next.width - MOTION_BLOCK step MOTION_BLOCK) {
            val before = blockMean(previous, left, top) ?: continue
            val after = blockMean(next, left, top) ?: continue
            sum += abs(after - before)
            count += 1
        }
    }
    return if (count == 0) Float.MAX_VALUE else sum / count
}

fun photoProblems(photo: LumaFrame): List<String> {
    var sum = 0L
    var glare = 0
    var edgeSum = 0.0
    var edgeSquares = 0.0
    var count = 0
    for (y in DETAIL_STEP until photo.height - DETAIL_STEP step DETAIL_STEP) {
        for (x in DETAIL_STEP until photo.width - DETAIL_STEP step DETAIL_STEP) {
            val center = photo[x, y]
            sum += center
            if (center >= GLARE_LUMA) glare += 1
            val edge = photo[x - DETAIL_STEP, y] + photo[x + DETAIL_STEP, y] +
                photo[x, y - DETAIL_STEP] + photo[x, y + DETAIL_STEP] - 4 * center
            edgeSum += edge
            edgeSquares += edge.toDouble() * edge
            count += 1
        }
    }
    if (count == 0) return listOf("blurry")
    val mean = edgeSum / count
    return listOfNotNull(
        "blurry".takeIf { edgeSquares / count - mean * mean < MIN_SHARPNESS },
        "glare".takeIf { glare.toFloat() / count > MAX_GLARE_FRACTION },
        "too_dark".takeIf { sum.toFloat() / count < DARK_MEAN_LUMA },
    )
}

const val ID_SAMPLE_MARGIN = 0.1f

fun idSampleGuide(width: Int, height: Int): IdRect {
    val inset = ID_SAMPLE_MARGIN / (1 + ID_SAMPLE_MARGIN * 2)
    return IdRect(width * inset, height * inset, width * (1 - inset * 2), height * (1 - inset * 2))
}

enum class IdSighting { Dark, Searching, Moving, Steady }

private const val CARD_STEADY_FRAMES = 5
private const val SELFIE_COUNTDOWN = 3
private const val FRAMES_PER_COUNT = 5

class IdAutoCapture(private val side: IdSide) {
    var sighting = IdSighting.Searching
        private set
    private var previous: LumaFrame? = null
    private var steadyFrames = 0

    private val selfie = side == IdSide.Selfie
    private val framesNeeded = if (selfie) SELFIE_COUNTDOWN * FRAMES_PER_COUNT else CARD_STEADY_FRAMES

    fun see(frame: LumaFrame): Boolean {
        sighting = judge(frame)
        previous = frame
        steadyFrames = when (sighting) {
            IdSighting.Steady -> steadyFrames + 1
            IdSighting.Moving -> max(0, steadyFrames - 1)
            IdSighting.Dark, IdSighting.Searching -> 0
        }
        if (steadyFrames < framesNeeded) return false
        reset()
        return true
    }

    fun reset() {
        sighting = IdSighting.Searching
        previous = null
        steadyFrames = 0
    }

    val hint: String
        get() = when (sighting) {
            IdSighting.Dark -> "It’s a bit dark. Try somewhere brighter."
            IdSighting.Searching -> if (selfie) "Fit your face inside the outline" else "Fit your ID inside the frame"
            IdSighting.Moving -> if (selfie) "Look at the camera and hold still" else "Hold still"
            IdSighting.Steady -> if (selfie) {
                "Hold still… ${max(1, SELFIE_COUNTDOWN - steadyFrames / FRAMES_PER_COUNT)}"
            } else {
                "Hold still"
            }
        }

    private fun judge(frame: LumaFrame): IdSighting {
        if (meanLuma(frame) < DARK_MEAN_LUMA) return IdSighting.Dark
        val guide = idSampleGuide(frame.width, frame.height)
        val present = if (selfie) subjectInOval(frame, guide) else cardInFrame(frame, guide)
        if (!present) return IdSighting.Searching
        val last = previous ?: return IdSighting.Moving
        return if (movement(last, frame) > MOTION_LIMIT) IdSighting.Moving else IdSighting.Steady
    }
}
