package com.throttle.f1.ui.components

import android.net.Uri
import android.os.Build
import androidx.annotation.OptIn
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import com.throttle.f1.data.prefs.UserUiPreferences
import com.throttle.f1.ui.theme.parseHexColor
import kotlin.math.PI
import kotlin.math.sin

@Composable
fun CustomBackdrop(
    prefs: UserUiPreferences,
    modifier: Modifier = Modifier,
) {
    val hasCustom = prefs.bgTheme == "custom" && !prefs.customBgUri.isNullOrBlank()
    Box(modifier = modifier.fillMaxSize()) {
        if (hasCustom) {
            CustomMediaLayer(prefs)
        } else {
            ThemeBackdropLayer(prefs)
        }
    }
}

@Composable
private fun CustomMediaLayer(prefs: UserUiPreferences) {
    val context = LocalContext.current
    val uriString = prefs.customBgUri ?: return
    val blurDp = if (prefs.lowLagMode) 0.dp else prefs.customBgBlur.dp
    val mediaMod = if (blurDp > 0.dp && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        Modifier.fillMaxSize().blur(blurDp)
    } else {
        Modifier.fillMaxSize()
    }

    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF05070C))) {
        if (prefs.customBgKind == "video") {
            CustomVideoBackdrop(
                uri = Uri.parse(uriString),
                fit = prefs.customBgFit,
                play = prefs.bgMotion,
                playbackRate = prefs.customBgPlaybackRate,
                modifier = mediaMod,
            )
        } else {
            val imageLoader = remember(context) {
                ImageLoader.Builder(context)
                    .components {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                            add(ImageDecoderDecoder.Factory())
                        } else {
                            add(GifDecoder.Factory())
                        }
                    }
                    .build()
            }
            AsyncImage(
                model = Uri.parse(uriString),
                imageLoader = imageLoader,
                contentDescription = null,
                contentScale = if (prefs.customBgFit == "contain") ContentScale.Fit else ContentScale.Crop,
                modifier = mediaMod,
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF05070C).copy(alpha = prefs.customBgDim.coerceIn(0f, 0.85f)))
        )
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun CustomVideoBackdrop(
    uri: Uri,
    fit: String,
    play: Boolean,
    playbackRate: Float,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val player = remember(uri) {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_ALL
            volume = 0f
            setMediaItem(MediaItem.fromUri(uri))
            prepare()
        }
    }

    LaunchedEffect(play, playbackRate) {
        player.setPlaybackSpeed(playbackRate.coerceIn(0.25f, 2.0f))
        player.playWhenReady = play
    }

    DisposableEffect(player) {
        onDispose {
            player.release()
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            PlayerView(ctx).apply {
                useController = false
                this.player = player
                resizeMode = if (fit == "contain") {
                    AspectRatioFrameLayout.RESIZE_MODE_FIT
                } else {
                    AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                }
            }
        },
        update = { view ->
            view.resizeMode = if (fit == "contain") {
                AspectRatioFrameLayout.RESIZE_MODE_FIT
            } else {
                AspectRatioFrameLayout.RESIZE_MODE_ZOOM
            }
        },
    )
}

@Composable
private fun ThemeBackdropLayer(prefs: UserUiPreferences) {
    val accent = parseHexColor(prefs.accentColor)
    val gradient = when (prefs.bgTheme) {
        "manga_morning" -> Brush.linearGradient(
            listOf(Color(0xFFD7ECFF), Color(0xFFFAF2DE), Color(0xFFC8E4FF))
        )
        "washi_papercraft" -> Brush.linearGradient(
            listOf(Color(0xFF31141E), Color(0xFF1D182A), Color(0xFF0D0C16))
        )
        "monza_crimson" -> Brush.radialGradient(
            listOf(Color(0xFF33080F), Color(0xFF12060B), Color(0xFF050508))
        )
        else -> Brush.radialGradient(
            listOf(Color(0xFF18080E), Color(0xFF080B13), Color(0xFF040508))
        )
    }

    Box(modifier = Modifier.fillMaxSize().background(gradient)) {
        if (!prefs.lowLagMode && prefs.bgMotion && prefs.bgTheme != "manga_morning") {
            val transition = rememberInfiniteTransition(label = "bg_ribbon")
            val phase by transition.animateFloat(
                initialValue = 0f,
                targetValue = (2.0 * PI).toFloat(),
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 12000, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart,
                ),
                label = "phase",
            )
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                for (r in 0..2) {
                    val path = Path()
                    val baseY = h * (0.28f + r * 0.22f)
                    var x = 0f
                    while (x <= w) {
                        val y = baseY + sin(x * 0.005f + phase + r * 1.1f) * 42f
                        if (x == 0f) path.moveTo(x, y) else path.lineTo(x, y)
                        x += 24f
                    }
                    drawPath(
                        path = path,
                        color = accent.copy(alpha = 0.14f - r * 0.03f),
                        style = Stroke(width = 3f),
                    )
                }
                drawCircle(
                    color = accent.copy(alpha = 0.08f),
                    radius = w * 0.42f,
                    center = Offset(w * 0.8f, h * 0.18f),
                )
            }
        }
    }
}
