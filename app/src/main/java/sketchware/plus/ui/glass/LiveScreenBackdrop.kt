package sketchware.plus.ui.glass

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.util.Log
import android.view.View
import android.view.ViewTreeObserver
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView

internal class BackdropHolder {
    var bitmap: Bitmap? = null
    var frameCount: Long = 0
}

private const val TAG = "GlassLiveBackdrop"

@Composable
fun LiveScreenBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val activity = context as? Activity
    val backdropHolder = remember { BackdropHolder() }

    fun captureBackdrop() {
        val act = activity
        if (act == null) {
            Log.e(TAG, "captureBackdrop: activity is null")
            return
        }
        val rootView = act.window?.decorView?.rootView
        if (rootView == null) {
            Log.e(TAG, "captureBackdrop: rootView is null")
            return
        }
        val w = rootView.width
        val h = rootView.height
        if (w <= 0 || h <= 0) {
            Log.w(TAG, "captureBackdrop: invalid dimensions w=$w, h=$h")
            return
        }

        var bmp = backdropHolder.bitmap
        if (bmp == null || bmp.width != w || bmp.height != h) {
            Log.i(TAG, "Allocating new backdrop bitmap ${w}x${h}")
            bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            backdropHolder.bitmap = bmp
        }

        try {
            val canvas = Canvas(bmp)
            val oldVis = view.visibility
            view.visibility = View.INVISIBLE
            rootView.draw(canvas)
            view.visibility = oldVis
            backdropHolder.frameCount++
            if (backdropHolder.frameCount % 60 == 0L) {
                Log.d(TAG, "Captured backdrop frame ${backdropHolder.frameCount}")
            }
        } catch (t: Throwable) {
            Log.e(TAG, "Exception during rootView.draw(canvas)", t)
        }
    }

    DisposableEffect(view, activity) {
        Log.d(TAG, "LiveScreenBackdrop DisposableEffect attached")
        val act = activity
        if (act == null) {
            Log.e(TAG, "DisposableEffect: activity is null")
            return@DisposableEffect onDispose {}
        }
        val rootView = act.window?.decorView?.rootView
        if (rootView == null) {
            Log.e(TAG, "DisposableEffect: rootView is null")
            return@DisposableEffect onDispose {}
        }

        val onDrawListener = ViewTreeObserver.OnDrawListener {
            view.invalidate()
        }
        val onScrollListener = ViewTreeObserver.OnScrollChangedListener {
            view.invalidate()
        }

        rootView.viewTreeObserver.addOnDrawListener(onDrawListener)
        rootView.viewTreeObserver.addOnScrollChangedListener(onScrollListener)

        onDispose {
            Log.d(TAG, "LiveScreenBackdrop DisposableEffect disposed")
            rootView.viewTreeObserver.removeOnDrawListener(onDrawListener)
            rootView.viewTreeObserver.removeOnScrollChangedListener(onScrollListener)
            backdropHolder.bitmap?.recycle()
            backdropHolder.bitmap = null
        }
    }

    Box(
        modifier = modifier
            .drawWithContent {
                captureBackdrop()
                val bmp = backdropHolder.bitmap
                if (bmp != null && !bmp.isRecycled) {
                    val location = IntArray(2)
                    view.getLocationOnScreen(location)
                    val offsetX = -location[0].toFloat()
                    val offsetY = -location[1].toFloat()

                    drawIntoCanvas { canvas ->
                        canvas.nativeCanvas.drawBitmap(bmp, offsetX, offsetY, null)
                    }
                } else {
                    Log.w(TAG, "drawWithContent: bitmap is null or recycled")
                }
                drawContent()
            }
    ) {
        content()
    }
}
