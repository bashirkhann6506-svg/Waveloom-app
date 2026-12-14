package com.waveloom.studio

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.ui.Modifier
import com.waveloom.studio.core.audio.AudioPlayerController
import com.waveloom.studio.ui.EditorScreen
import com.waveloom.studio.ui.editor.EditorController
import com.waveloom.studio.ui.theme.WaveLoomTheme

class MainActivity : ComponentActivity() {

    private lateinit var audioController: AudioPlayerController
    private lateinit var editorController: EditorController

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        audioController = AudioPlayerController(applicationContext)
        editorController = EditorController(audioController)

        setContent {
            WaveLoomTheme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .navigationBarsPadding()
                ) {
                    EditorScreen(editor = editorController)
                }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        audioController.release()
    }
}
