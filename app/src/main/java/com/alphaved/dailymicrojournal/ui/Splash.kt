package com.alphaved.dailymicrojournal.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.alphaved.dailymicrojournal.R
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

// The diary's size here must match res/drawable/splash_start.xml and splash_icon.xml.
private val DiaryWidth = 120.dp
private val DiaryHeight = 139.6.dp
private val NameWidth = 240.dp
private val NameHeight = NameWidth * (158f / 794f)
private val Gap = 18.dp

/**
 * The diary is on screen already, drawn by Android while the app loaded. Here it moves up with a
 * small bounce and the app's name rises under it, on the paper colour of the artwork in every
 * theme. It starts once [uncovered], when Android's start screen is off it. [onPlayed] is called once
 * it has played, to build the app behind: building it sooner would hold the animation back. [onDone]
 * follows when [ready] says the app behind can be shown.
 */
@Composable
fun SplashScreen(ready: Boolean, uncovered: Job, onPlayed: () -> Unit, onDone: () -> Unit) {
    // 0 is the middle of the screen, where Android drew the diary; 1 is its place above the name.
    val lift = remember { Animatable(0f) }
    val scale = remember { Animatable(1f) }
    val name = remember { Animatable(0f) }
    var played by remember { mutableStateOf(false) }
    val built by rememberUpdatedState(onPlayed)
    val done by rememberUpdatedState(onDone)

    LaunchedEffect(Unit) {
        // Anything played under the start screen would be missed. The timeout is for a phone that
        // never says it has gone.
        withTimeoutOrNull(1500) { uncovered.join() }
        // The first frames of a cold start are slow. Animating through them would jump straight to
        // the end.
        repeat(2) { withFrameNanos {} }
        // Soft springs: they go a little past their mark and settle back.
        launch { lift.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessLow)) }
        launch {
            scale.animateTo(1.1f, tween(durationMillis = 220))
            scale.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = Spring.StiffnessMediumLow))
        }
        delay(350)
        name.animateTo(1f, tween(durationMillis = 500))
        delay(500)
        built()
        played = true
    }
    LaunchedEffect(played, ready) {
        if (!played || !ready) return@LaunchedEffect
        // Lets the app behind draw before fading to it.
        repeat(2) { withFrameNanos {} }
        done()
    }

    Box(
        // The empty pointer input stops taps reaching the app hidden behind.
        Modifier.fillMaxSize().background(colorResource(R.color.splash_background)).pointerInput(Unit) {},
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painterResource(R.drawable.splash_diary),
            contentDescription = null,
            Modifier.size(DiaryWidth, DiaryHeight).graphicsLayer {
                translationY = -lift.value * (Gap + NameHeight).toPx() / 2
                scaleX = scale.value
                scaleY = scale.value
            },
        )
        Image(
            painterResource(R.drawable.wordmark),
            contentDescription = "Moment",
            Modifier.offset(y = (DiaryHeight + Gap) / 2).size(NameWidth, NameHeight).graphicsLayer {
                alpha = name.value
                translationY = (1f - name.value) * 24.dp.toPx()
            },
        )
    }
}
