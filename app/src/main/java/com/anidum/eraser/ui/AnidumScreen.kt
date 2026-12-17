package com.anidum.eraser.ui

import android.content.ContentValues
import android.graphics.Bitmap
import android.graphics.Rect
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.anidum.eraser.processor.DetectedItem
import com.anidum.eraser.processor.FrameInpainter
import com.anidum.eraser.processor.ObjectDetectorHelper

@Composable
fun AnidumScreen() {
    val context = LocalContext.current
    val detector = remember { ObjectDetectorHelper() }

    var videoUri by remember { mutableStateOf<Uri?>(null) }
    var videoDurationMs by remember { mutableLongStateOf(0L) }
    var currentTimeMs by remember { mutableFloatStateOf(0f) }

    var currentFrame by remember { mutableStateOf<Bitmap?>(null) }
    var originalFrame by remember { mutableStateOf<Bitmap?>(null) }
    var detectedItems by remember { mutableStateOf<List<DetectedItem>>(emptyList()) }
    var brushPoints by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var statusText by remember { mutableStateOf("শুরু করতে একটি ভিডিও সিলেক্ট করুন।") }

    fun loadFrameAt(timeMs: Long) {
        val uri = videoUri ?: return
        val retriever = MediaMetadataRetriever()
        retriever.setDataSource(context, uri)
        val frame = retriever.getFrameAtTime(timeMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
        retriever.release()
        currentFrame = frame
        originalFrame = frame
        brushPoints = emptyList()
        detectedItems = emptyList()
    }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        uri?.let {
            videoUri = it
            val retriever = MediaMetadataRetriever()
            retriever.setDataSource(context, it)
            videoDurationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val frame = retriever.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            retriever.release()
            currentTimeMs = 0f
            currentFrame = frame
            originalFrame = frame
            brushPoints = emptyList()
            detectedItems = emptyList()
            statusText = "ভিডিও লোড হয়েছে! ব্রাশ করুন অথবা অটো ডিটেক্ট চালান।"
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0B0F19))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Anidum AI Video Eraser", style = MaterialTheme.typography.headlineSmall, color = Color(0xFF38BDF8))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(Color(0xFF111827))
                .onSizeChanged { canvasSize = it },
            contentAlignment = Alignment.Center
        ) {
            if (currentFrame != null) {
                Image(
                    bitmap = currentFrame!!.asImageBitmap(),
                    contentDescription = "Video Frame",
                    modifier = Modifier.fillMaxSize()
                )
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectDragGestures { change, _ ->
                                change.consume()
                                brushPoints = brushPoints + change.position
                            }
                        }
                ) {
                    for (i in 1 until brushPoints.size) {
                        drawLine(
                            color = Color(0xAAEF4444),
                            start = brushPoints[i - 1],
                            end = brushPoints[i],
                            strokeWidth = 36f,
                            cap = StrokeCap.Round
                        )
                    }
                }
            } else {
                Text("কোনো ভিডিও লোড করা হয়নি", color = Color(0xFF94A3B8))
            }
        }

        if (videoDurationMs > 0L) {
            Slider(
                value = currentTimeMs,
                onValueChange = { currentTimeMs = it },
                onValueChangeFinished = { loadFrameAt(currentTimeMs.toLong()) },
                valueRange = 0f..videoDurationMs.toFloat()
            )
        }

        Text(text = statusText, color = Color(0xFF38BDF8), style = MaterialTheme.typography.bodySmall)

        if (detectedItems.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(detectedItems) { item ->
                    Button(onClick = {
                        currentFrame?.let { bmp ->
                            currentFrame = FrameInpainter.eraseBoxes(bmp, listOf(item.bounds))
                            statusText = "${item.label} মুছে ফেলা হয়েছে!"
                        }
                    }) {
                        Text("${item.label} মুছুন")
                    }
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { videoPicker.launch("video/*") }, modifier = Modifier.weight(1f)) {
                Text("ভিডিও নিন")
            }
            Button(
                onClick = {
                    currentFrame?.let { bmp ->
                        statusText = "অবজেক্ট খোঁজা হচ্ছে..."
                        detector.detectObjects(bmp) { items ->
                            detectedItems = items
                            statusText = if (items.isEmpty()) "কোনো অবজেক্ট পাওয়া যায়নি।" else "${items.size}টি অবজেক্ট পাওয়া গেছে!"
                        }
                    }
                },
                enabled = currentFrame != null,
                modifier = Modifier.weight(1f)
            ) { Text("অটো ডিটেক্ট") }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    val bmp = currentFrame ?: return@Button
                    if (brushPoints.isNotEmpty() && canvasSize.width > 0 && canvasSize.height > 0) {
                        val scaleX = bmp.width.toFloat() / canvasSize.width
                        val scaleY = bmp.height.toFloat() / canvasSize.height
                        val boxes = brushPoints.map { pt ->
                            val cx = (pt.x * scaleX).toInt()
                            val cy = (pt.y * scaleY).toInt()
                            Rect(cx - 24, cy - 24, cx + 24, cy + 24)
                        }
                        currentFrame = FrameInpainter.eraseBoxes(bmp, boxes, padding = 4)
                        brushPoints = emptyList()
                        statusText = "ব্রাশ করা জায়গা মুছে ফেলা হয়েছে!"
                    }
                },
                enabled = brushPoints.isNotEmpty(),
                modifier = Modifier.weight(1f)
            ) { Text("ব্রাশ ইরেজ") }

            OutlinedButton(
                onClick = {
                    currentFrame = originalFrame
                    brushPoints = emptyList()
                    statusText = "মূল ফ্রেম ফিরিয়ে আনা হয়েছে।"
                },
                enabled = originalFrame != null,
                modifier = Modifier.weight(1f)
            ) { Text("রিস্টোর") }

            Button(
                onClick = {
                    currentFrame?.let { bmp ->
                        val values = ContentValues().apply {
                            put(MediaStore.Images.Media.DISPLAY_NAME, "Anidum_${System.currentTimeMillis()}.png")
                            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                        }
                        val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                        uri?.let {
                            context.contentResolver.openOutputStream(it)?.use { out ->
                                bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
                            }
                            statusText = "গ্যালারিতে সেভ হয়েছে!"
                        }
                    }
                },
                enabled = currentFrame != null,
                modifier = Modifier.weight(1f)
            ) { Text("সেভ করুন") }
        }
    }
}
