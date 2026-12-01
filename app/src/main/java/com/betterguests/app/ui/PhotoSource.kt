package com.betterguests.app.ui

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.betterguests.app.data.CAMERA_BLOCKED
import com.betterguests.app.data.CAMERA_MISSING
import com.betterguests.app.data.PhotoDesk
import com.betterguests.app.data.captureUri

class PhotoSource(val camera: (taskKey: String) -> Unit)

@Composable
fun rememberPhotoSource(desk: PhotoDesk): PhotoSource {
    val context = LocalContext.current
    val take = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture(), desk::finishCapture)
    return remember(desk, take, context) {
        PhotoSource(
            camera = { taskKey ->
                desk.startCapture(taskKey)?.let { path ->
                    try {
                        take.launch(captureUri(context, path))
                    } catch (_: ActivityNotFoundException) {
                        desk.cameraFailed(CAMERA_MISSING)
                    } catch (_: SecurityException) {
                        desk.cameraFailed(CAMERA_BLOCKED)
                    }
                }
            },
        )
    }
}
