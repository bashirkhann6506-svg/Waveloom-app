package com.waveloom.studio.ui.components

import android.graphics.Bitmap
import android.opengl.GLSurfaceView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.waveloom.studio.core.model.AnalysisFrame
import com.waveloom.studio.core.model.ProjectState
import com.waveloom.studio.core.render.SceneRenderer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

private data class RenderSnapshot(
    val project: ProjectState,
    val analysis: AnalysisFrame,
    val trackTitle: String,
    val trackArtist: String,
    val trackAlbumArt: Bitmap?,
    val timeSec: Float
)

@Composable
fun GlPreviewSurface(
    project: ProjectState,
    analysis: AnalysisFrame,
    trackTitle: String,
    trackArtist: String,
    trackAlbumArt: Bitmap?,
    timeSec: Float,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    val holder = remember {
        object {
            @Volatile
            var snapshot = RenderSnapshot(
                project = project,
                analysis = analysis,
                trackTitle = trackTitle,
                trackArtist = trackArtist,
                trackAlbumArt = trackAlbumArt,
                timeSec = timeSec
            )
            val renderer = SceneRenderer(context.applicationContext)
        }
    }

    SideEffect {
        holder.snapshot = RenderSnapshot(
            project = project,
            analysis = analysis,
            trackTitle = trackTitle,
            trackArtist = trackArtist,
            trackAlbumArt = trackAlbumArt,
            timeSec = timeSec
        )
    }

    val glView = remember {
        GLSurfaceView(context).apply {
            setEGLContextClientVersion(3)
            setEGLConfigChooser(8, 8, 8, 8, 0, 0)
            preserveEGLContextOnPause = true
            setRenderer(object : GLSurfaceView.Renderer {
                override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
                    holder.renderer.onSurfaceCreated()
                }

                override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
                    holder.renderer.onSurfaceChanged(width, height)
                }

                override fun onDrawFrame(gl: GL10?) {
                    val snap = holder.snapshot
                    holder.renderer.renderFrame(
                        project = snap.project,
                        analysis = snap.analysis,
                        trackTitle = snap.trackTitle,
                        trackArtist = snap.trackArtist,
                        trackAlbumArt = snap.trackAlbumArt,
                        timeSec = snap.timeSec
                    )
                }
            })
            renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
        }
    }

    DisposableEffect(glView) {
        glView.onResume()
        onDispose {
            glView.queueEvent { holder.renderer.release() }
            glView.onPause()
        }
    }

    AndroidView(
        factory = { glView },
        modifier = modifier
    )
}
