package com.example.picapp.ui.viewer

import android.annotation.SuppressLint
import android.app.Activity
import android.view.MotionEvent
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.MediaItem as Media3Item
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.example.picapp.MainActivity
import com.example.picapp.data.model.MediaItem

@Composable
fun ViewerScreen(
    startIndex: Int,
    onBack: () -> Unit
) {
    val viewModel: ViewerViewModel = viewModel()
    val currentIndex by viewModel.currentIndex.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = context as Activity

    LaunchedEffect(startIndex) {
        viewModel.initialize(startIndex)
    }

    // Fullscreen + max brightness + volume key navigation — all restored on exit
    DisposableEffect(Unit) {
        val window = activity.window
        val insetsController = WindowCompat.getInsetsController(window, window.decorView)

//        // Hide system bars
//        insetsController.hide(WindowInsetsCompat.Type.systemBars())
//        insetsController.systemBarsBehavior =
//            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE

        // Max brightness
        val originalBrightness = window.attributes.screenBrightness
        window.attributes = window.attributes.also {
            it.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_FULL
        }

        // Volume keys → navigation
        (activity as? MainActivity)?.volumeKeyHandler = { up ->
            if (up) viewModel.goToNext() else viewModel.goToPrevious()
        }

        onDispose {
            // Restore system bars
//            insetsController.show(WindowInsetsCompat.Type.systemBars())

            // Restore original brightness
            window.attributes = window.attributes.also {
                it.screenBrightness = originalBrightness
            }

            // Unregister volume key handler
            (activity as? MainActivity)?.volumeKeyHandler = null
        }
    }

    val item = viewModel.currentItem()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        if (item != null) {
            when (item.type) {
                MediaItem.MediaType.PHOTO -> ZoomableImage(
                    item = item,
                    onPrevious = { viewModel.goToPrevious() },
                    onNext = { viewModel.goToNext() }
                )

                MediaItem.MediaType.VIDEO,
                MediaItem.MediaType.ANIMATED_GIF -> VideoPlayer(
                    item = item,
                    onPrevious = { viewModel.goToPrevious() },
                    onNext = { viewModel.goToNext() }
                )
            }
        }

        // Overlay: back button + counter, padded for safe drawing area
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.align(Alignment.TopStart)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = Color.White
                )
            }

            if (viewModel.totalCount > 0) {
                Text(
                    text = "${currentIndex + 1} / ${viewModel.totalCount}",
                    color = Color.White,
                    fontSize = 14.sp,
                    modifier = Modifier.align(Alignment.TopEnd)
                )
            }
        }
    }
}

@Composable
private fun ZoomableImage(item: MediaItem, onPrevious: () -> Unit, onNext: () -> Unit) {
    var scale by remember(item.id) { mutableFloatStateOf(1f) }
    var offset by remember(item.id) { mutableStateOf(Offset.Zero) }

    val transformState = rememberTransformableState { zoomChange, panChange, _ ->
        scale = (scale * zoomChange).coerceIn(1f, 5f)
        if (scale > 1f) {
            offset += panChange
        } else {
            offset = Offset.Zero
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AsyncImage(
            model = item.thumbnailUrl,
            contentDescription = null,
            modifier = Modifier
                .fillMaxSize()
                .transformable(state = transformState)
                .graphicsLayer(
                    scaleX = scale,
                    scaleY = scale,
                    translationX = offset.x,
                    translationY = offset.y
                ),
            contentScale = ContentScale.Fit
        )

        // Navigation zones only active at 1× zoom
        if (scale <= 1f) {
            Row(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onPrevious
                        )
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onNext
                        )
                )
            }
        }
    }
}

@SuppressLint("ClickableViewAccessibility")
@Composable
private fun VideoPlayer(item: MediaItem, onPrevious: () -> Unit, onNext: () -> Unit) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val videoUrl = item.videoUrl
    var isPlaying by remember(item.id) { mutableStateOf(videoUrl != null) }

    if (!isPlaying || videoUrl == null) {
        Box(modifier = Modifier.fillMaxSize()) {
            AsyncImage(
                model = item.thumbnailUrl,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit
            )
            // Navigation zones behind the play button (drawn first = lower z-order)
            Row(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onPrevious
                        )
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onNext
                        )
                )
            }
            // Play button on top (drawn last = highest z-order), receives taps first
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .align(Alignment.Center)
                    .background(Color.Black.copy(alpha = 0.6f), CircleShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { isPlaying = true }
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = "Play",
                    tint = Color.White,
                    modifier = Modifier
                        .size(48.dp)
                        .align(Alignment.Center)
                )
            }
        }
    } else {
        val exoPlayer = remember(item.id) {
            ExoPlayer.Builder(context).build().also { player ->
                player.setMediaItem(Media3Item.fromUri(videoUrl))
                player.prepare()
                player.playWhenReady = true
                player.repeatMode = ExoPlayer.REPEAT_MODE_ALL
            }
        }

        DisposableEffect(item.id) {
            onDispose { exoPlayer.release() }
        }

        val stripPx = with(density) { 72.dp.toPx() }

        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = exoPlayer
                    useController = true
                    setOnTouchListener { view, event ->
                        if (event.action == MotionEvent.ACTION_UP) {
                            val x = event.x
                            val w = view.width.toFloat()
                            when {
                                x < stripPx -> {
                                    onPrevious(); true
                                }

                                x > w - stripPx -> {
                                    onNext(); true
                                }

                                else -> false
                            }
                        } else false
                    }
                }
            },
            update = { playerView ->
                playerView.setOnTouchListener { view, event ->
                    if (event.action == MotionEvent.ACTION_UP) {
                        val x = event.x
                        val w = view.width.toFloat()
                        when {
                            x < stripPx -> {
                                onPrevious(); true
                            }

                            x > w - stripPx -> {
                                onNext(); true
                            }

                            else -> false
                        }
                    } else false
                }
            },
            modifier = Modifier.fillMaxSize()
        )
    }
}
