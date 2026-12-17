package com.anidum.eraser.ui

import android.content.ContentValues
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.MediaStore
import android.widget.FrameLayout
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.anidum.eraser.processor.FrameInpainter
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
    var isAutoEnabled by remember { mutableStateOf(true) }
    var cleanedFrame by remember { mutableStateOf<Bitmap?>(null) }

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
            cleanedFrame = null
            exoPlayer.setMediaItem(MediaItem.fromUri(uri))
            exoPlayer.prepare()
            exoPlayer.play()
            statusText = "Playing video with auto detection & removal..."
            isAutoEnabled = true
        }
    }

    LaunchedEffect(videoUri, isAutoEnabled) {
        if (videoUri != null && isAutoEnabled) {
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
                                    if (objects.isNotEmpty()) {
                                        val boxes = objects.map { it.boundingBox }
                                        cleanedFrame = FrameInpainter.eraseBoxes(bitmap, boxes)
                                        val labels = objects.flatMap { it.labels }.map { it.text }.distinct()
                                        statusText = if (labels.isNotEmpty()) {
                                            "Auto-removed (${objects.size}): ${labels.joinToString(", ")}"
                                        } else {
                                            "Auto-removed ${objects.size} object(s)"
                                        }
                                    } else {
                                        cleanedFrame = bitmap
                                        statusText = "No object detected in this frame"
                                    }
                                }
                                .addOnFailureListener { e ->
                                    statusText = "Detection error: ${e.localizedMessage}"
                                }
                        }
                    }
                    delay(800L)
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
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "Anidum Auto Video Eraser",
            color = Color.White,
            style = MaterialTheme.typography.titleLarge
        )

        // Original Video Player
        Text(
            text = "Original Video",
            color = Color(0xFF94A3B8),
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.align(Alignment.Start)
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

        // Live Auto-Removed Preview
        Text(
            text = "Live Auto-Removed Output",
            color = Color(0xFF38BDF8),
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.align(Alignment.Start)
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            if (cleanedFrame != null) {
                Image(
                    bitmap = cleanedFrame!!.asImageBitmap(),
                    contentDescription = "Auto-Removed Frame",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit
                )
            } else {
                Text(
                    text = "Cleaned preview will appear here",
                    color = Color(0xFF64748B)
                )
            }
        }

        Text(
            text = statusText,
            color = Color(0xFF38BDF8),
            style = MaterialTheme.typography.bodyMedium
        )

        // Action Buttons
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
                    isAutoEnabled = !isAutoEnabled
                    statusText = if (isAutoEnabled) "Auto Detect & Remove: ON" else "Auto Detect & Remove: OFF"
                },
                enabled = videoUri != null,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isAutoEnabled) Color(0xFF22C55E) else Color(0xFF64748B)
                ),
                modifier = Modifier.weight(1f)
            ) {
                Text(if (isAutoEnabled) "Auto: ON" else "Auto: OFF")
            }
        }

        Button(
            onClick = {
                val bmp = cleanedFrame ?: return@Button
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, "Anidum_${System.currentTimeMillis()}.png")
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                }
                val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                uri?.let {
                    context.contentResolver.openOutputStream(it)?.use { out ->
                        bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
                    }
                    statusText = "Cleaned frame saved to Gallery!"
                }
            },
            enabled = cleanedFrame != null,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Save Cleaned Frame")
        }
    }
}
