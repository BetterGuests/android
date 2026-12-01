package com.betterguests.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val PHOTO_FOLDER = "chore-photos"
private val keptFor = TimeUnit.DAYS.toMillis(1)

class ChorePhotoProvider : FileProvider()

fun captureUri(context: Context, path: String): Uri =
    FileProvider.getUriForFile(context, "${context.packageName}.photos", File(path))

class AndroidPhotoFiles(private val context: Context) : PhotoFiles {
    private val folder: File get() = File(context.cacheDir, PHOTO_FOLDER).apply { mkdirs() }

    override fun newCapture(): String {
        removeStale()
        return File(folder, "${UUID.randomUUID()}-capture.jpg").apply { createNewFile() }.absolutePath
    }

    override suspend fun prepare(source: String): String = withContext(Dispatchers.IO) {
        if (File(source).length() == 0L) throw PhotoProblem(PHOTO_EMPTY)
        val bitmap = upright(Uri.fromFile(File(source)))
        val prepared = File(folder, "${UUID.randomUUID()}.jpg")
        try {
            val written = prepared.outputStream().use {
                bitmap.compress(Bitmap.CompressFormat.JPEG, PHOTO_QUALITY, it)
            }
            if (!written) throw PhotoProblem(PHOTO_UNPREPARED)
            if (prepared.length() > MAX_PHOTO_BYTES) throw PhotoProblem(PHOTO_TOO_BIG)
            prepared.absolutePath
        } catch (failure: IOException) {
            prepared.delete()
            throw failure as? PhotoProblem ?: PhotoProblem(PHOTO_UNPREPARED, failure)
        } finally {
            bitmap.recycle()
        }
    }

    override suspend fun read(path: String): ByteArray = withContext(Dispatchers.IO) { File(path).readBytes() }

    override fun exists(path: String): Boolean = File(path).length() > 0

    override fun delete(path: String) {
        File(path).delete()
    }

    private fun upright(uri: Uri): Bitmap = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) decode(uri) else decodeAndTurn(uri)
    } catch (failure: IOException) {
        throw PhotoProblem(PHOTO_UNREADABLE, failure)
    } catch (failure: SecurityException) {
        throw PhotoProblem(PHOTO_UNREADABLE, failure)
    } catch (failure: OutOfMemoryError) {
        throw PhotoProblem(PHOTO_TOO_BIG, failure)
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun decode(uri: Uri): Bitmap =
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
            val target = fittedSize(info.size.width, info.size.height)
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.setTargetSize(target.width, target.height)
        }

    private fun decodeAndTurn(uri: Uri): Bitmap {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open(uri) { BitmapFactory.decodeStream(it, null, bounds) }
        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSizeFor(bounds.outWidth, bounds.outHeight)
        }
        val sampled = open(uri) { BitmapFactory.decodeStream(it, null, options) }
            ?: throw PhotoProblem(PHOTO_UNREADABLE)
        val turn = uprightFor(
            open(uri) {
                ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            },
        )
        val scale = fittedSize(sampled.width, sampled.height).width.toFloat() / sampled.width
        val matrix = Matrix().apply {
            postScale(if (turn.mirrored) -scale else scale, scale)
            postRotate(turn.degrees.toFloat())
        }
        val result = Bitmap.createBitmap(sampled, 0, 0, sampled.width, sampled.height, matrix, true)
        if (result !== sampled) sampled.recycle()
        return result
    }

    private fun <T> open(uri: Uri, read: (java.io.InputStream) -> T): T {
        val stream = context.contentResolver.openInputStream(uri) ?: throw PhotoProblem(PHOTO_UNREADABLE)
        return stream.use(read)
    }

    private fun removeStale() {
        val cutoff = System.currentTimeMillis() - keptFor
        folder.listFiles()?.filter { it.lastModified() < cutoff }?.forEach { it.delete() }
    }
}
