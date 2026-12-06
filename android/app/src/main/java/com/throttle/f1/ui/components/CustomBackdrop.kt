package com.throttle.f1.ui.components

import android.net.Uri
import android.os.Build
import androidx.annotation.OptIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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

@Composable
fun CustomBackdrop(
    prefs: UserUiPreferences,
    modifier: Modifier = Modifier,
) {
    val hasCustom = prefs.bgTheme == "custom" && !prefs.customBgUri.isNullOrBlank()
    Box(modifier = modifier.fillMaxSize()) {
        when {
            hasCustom -> CustomMediaLayer(prefs)
            prefs.bgTheme == "white" -> WhiteBackdropLayer(prefs)
            else -> DarkBlackBackdropLayer(prefs)
        }
    }
}

@Composable
private fun DarkBlackBackdropLayer(prefs: UserUiPreferences) {
    val accent = parseHexColor(prefs.accentColor)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        if (!prefs.lowLagMode) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(accent.copy(alpha = 0.14f), Color.Transparent),
                        center = Offset(size.width * 0.82f, size.height * 0.10f),
                        radius = size.width * 0.72f,
                    ),
                    center = Offset(size.width * 0.82f, size.height * 0.10f),
                    radius = size.width * 0.72f,
                )
            }
        }
    }
}

@Composable
private fun WhiteBackdropLayer(prefs: UserUiPreferences) {
    val accent = parseHexColor(prefs.accentColor)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.White),
    ) {
        if (!prefs.lowLagMode) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(accent.copy(alpha = 0.08f), Color.Transparent),
                        center = Offset(size.width * 0.85f, size.height * 0.08f),
                        radius = size.width * 0.65f,
                    ),
                    center = Offset(size.width * 0.85f, size.height * 0.08f),
                    radius = size.width * 0.65f,
                )
            }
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

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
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

        val overlayColor = if (prefs.lightInkMode) Color.White else Color.Black
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(overlayColor.copy(alpha = prefs.customBgDim.coerceIn(0f, 0.85f)))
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
