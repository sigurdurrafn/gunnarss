package com.gunnarss.kaleidoscope

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickMultipleVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val scene = Scene()
    private val microphone = Microphone()
    private val sensors by lazy { MotionSensors(this, scene.motion) }
    private lateinit var view: KaleidoscopeView

    private var controls by mutableStateOf(Controls())

    /** Changes on every touch, which brings the controls back. */
    private var touches by mutableIntStateOf(0)

    private val askForMicrophone = registerForActivityResult(RequestPermission()) { granted -> listen(granted) }

    private val pickPhotos = registerForActivityResult(PickMultipleVisualMedia(MAX_PHOTOS)) { uris ->
        if (uris.isEmpty()) return@registerForActivityResult
        lifecycleScope.launch {
            view.photos = loadPhotoGrid(this@MainActivity, uris) ?: return@launch
            scene.theme = Theme.PHOTOS
            showSelection()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }

        view = KaleidoscopeView(this, scene, sound = microphone::sound, onTap = ::nextMirrors)
        scene.onAutoChange = { runOnUiThread(::showSelection) }
        setContent {
            KaleidoscopeScreen(
                view = view,
                controls = controls,
                touches = touches,
                onMirrors = ::nextMirrors,
                onPieces = ::nextPieces,
                onPhotos = { pickPhotos.launch(PickVisualMediaRequest(ImageOnly)) },
                onMicrophone = ::toggleMicrophone,
                onAuto = ::toggleAuto,
            )
        }

        if (savedInstanceState == null && !mayRecord()) askForMicrophone.launch(Manifest.permission.RECORD_AUDIO)
    }

    override fun onResume() {
        super.onResume()
        view.onResume()
        sensors.start()
        listen(controls.microphone)
    }

    override fun onPause() {
        microphone.stop()
        sensors.stop()
        view.onPause()
        super.onPause()
    }

    private fun nextMirrors() {
        scene.mirrors = scene.mirrors.next()
        showSelection()
    }

    private fun nextPieces() {
        scene.theme = scene.theme.next(hasPhotos = view.photos != null)
        showSelection()
    }

    private fun showSelection() {
        controls = controls.copy(mirrors = scene.mirrors, theme = scene.theme)
        touches++
    }

    private fun toggleAuto() {
        scene.auto = !scene.auto
        controls = controls.copy(auto = scene.auto)
        touches++
    }

    private fun toggleMicrophone() {
        touches++
        when {
            controls.microphone -> listen(false)
            mayRecord() -> listen(true)
            else -> askForMicrophone.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun listen(on: Boolean) {
        // Lint only recognizes the permission check when it is right here.
        if (on && checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            microphone.start()
            controls = controls.copy(microphone = true)
        } else {
            microphone.stop()
            controls = controls.copy(microphone = false)
        }
    }

    private fun mayRecord(): Boolean =
        checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
}
