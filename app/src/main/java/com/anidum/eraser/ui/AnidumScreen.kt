package com.anidum.eraser.ui

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.widget.FrameLayout
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.objects.ObjectDetection
import com.google.mlkit.vision.objects.defaults.ObjectDetectorOptions
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

@Composable
fun AnidumScreen() {
    val context = LocalContext.current

    var videoUri by remember { mutableStateOf<Uri?>(null) }
    var statusText by remember { mutableStateOf("Select a video to start") }
    var isDetecting by remember { mutableStateOf(false) }

    val exoPlayer = remember {
        ExoPlayer.Builder(context).build().apply {
            playWhenReady = true
        }
    }

    val objectDetector = remember {
        val options = ObjectDetectorOptions.Builder()
            .setDetectorMode(ObjectDetectorOptions.SINGLE_IMAGE_MODE)
            .enableMultipleObjects()
            .enableClassification()
            .build()
        ObjectDetection.getClient(options)
    }

    DisposableEffect(Unit) {
        onDispose {
            exoPlayer.release()
            objectDetector.close()
        }
    }

    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            videoUri = uri
            exoPlayer.setMediaItem(MediaItem.fromUri(uri))
            exoPlayer.prepare()
            exoPlayer.play()
            statusText = "Video playing..."
            isDetecting = true
        }
    }

    LaunchedEffect(videoUri, isDetecting) {
        if (videoUri != null && isDetecting) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, videoUri)
                while (isActive) {
                    if (exoPlayer.isPlaying) {
                        val currentPosUs = exoPlayer.currentPosition * 1000L
                        val bitmap: Bitmap? = retriever.getFrameAtTime(
                            currentPosUs,
                            MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                        )
                        if (bitmap != null) {
                            val image = InputImage.fromBitmap(bitmap, 0)
                            objectDetector.process(image)
                                .addOnSuccessListener { objects ->
                                    statusText = if (objects.isNotEmpty()) {
                                        val labels = objects.flatMap { it.labels }.map { it.text }.distinct()
                                        if (labels.isNotEmpty()) {
                                            "Detected (${objects.size}): ${labels.joinToString(", ")}"
                                        } else {
                                            "Objects detected: ${objects.size}"
                                        }
                                    } else {
                                        "No object detected in this frame"
                                    }
                                }
                                .addOnFailureListener { e ->
                                    statusText = "Detection error: ${e.localizedMessage}"
                                }
                        }
                    }
                    delay(1000L)
                }
            } catch (e: Exception) {
                statusText = "Frame error: ${e.localizedMessage}"
            } finally {
                try {
                    retriever.release()
                } catch (_: Exception) {}
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0F172A))
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Anidum Video Detector",
            color = Color.White,
            style = MaterialTheme.typography.titleLarge
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            if (videoUri != null) {
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            player = exoPlayer
                            useController = true
                            layoutParams = FrameLayout.LayoutParams(
                                FrameLayout.LayoutParams.MATCH_PARENT,
                                FrameLayout.LayoutParams.MATCH_PARENT
                            )
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Text(
                    text = "No video selected",
                    color = Color(0xFF94A3B8)
                )
            }
        }

        Text(
            text = statusText,
            color = Color(0xFF38BDF8),
            style = MaterialTheme.typography.bodyMedium
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { videoPickerLauncher.launch("video/*") },
                modifier = Modifier.weight(1f)
            ) {
                Text("Select Video")
            }

            Button(
                onClick = {
                    isDetecting = !isDetecting
                    statusText = if (isDetecting) "Detection started..." else "Detection stopped"
                },
                enabled = videoUri != null,
                modifier = Modifier.weight(1f)
            ) {
                Text(if (isDetecting) "Stop Detect" else "Start Detect")
            }
        }
    }
}
