package com.gunnarss.kaleidoscope

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay

data class Controls(
    val mirrors: Mirrors = Mirrors.STAR,
    val theme: Theme = Theme.SNOW,
    val microphone: Boolean = true,
    val auto: Boolean = false,
)

/** The kaleidoscope, with controls that fade out a while after the last of the [touches]. */
@Composable
fun KaleidoscopeScreen(
    view: KaleidoscopeView,
    controls: Controls,
    touches: Int,
    onMirrors: () -> Unit,
    onPieces: () -> Unit,
    onPhotos: () -> Unit,
    onMicrophone: () -> Unit,
    onAuto: () -> Unit,
) {
    var visible by remember { mutableStateOf(true) }
    LaunchedEffect(touches) {
        visible = true
        delay(5_000)
        visible = false
    }

    Box(Modifier.fillMaxSize()) {
        AndroidView(factory = { view }, modifier = Modifier.fillMaxSize())
        AnimatedVisibility(
            visible = visible,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            FlowRow(
                modifier = Modifier.safeDrawingPadding().padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Pill(controls.mirrors.label, Modifier.clickable(role = Role.Button, onClickLabel = "Change mirrors", onClick = onMirrors))
                Pill(controls.theme.label, Modifier.clickable(role = Role.Button, onClickLabel = "Change pieces", onClick = onPieces))
                Pill("Pick photos", Modifier.clickable(role = Role.Button, onClick = onPhotos))
                TogglePill("Microphone", controls.microphone, onMicrophone)
                TogglePill("Auto", controls.auto, onAuto)
            }
        }
    }
}

@Composable
private fun TogglePill(label: String, on: Boolean, onToggle: () -> Unit) {
    Pill(
        label = label,
        modifier = Modifier.toggleable(value = on, role = Role.Switch, onValueChange = { onToggle() }),
        background = if (on) Color.White.copy(alpha = 0.9f) else PillBackground,
        color = if (on) Color.Black else Color.White.copy(alpha = 0.7f),
    )
}

@Composable
private fun Pill(
    label: String,
    modifier: Modifier,
    background: Color = PillBackground,
    color: Color = Color.White,
) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(background)
            .then(modifier)
            .heightIn(min = 48.dp)
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(label, style = TextStyle(color = color, fontSize = 15.sp))
    }
}

private val PillBackground = Color.Black.copy(alpha = 0.55f)
