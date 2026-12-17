package com.anidum.eraser.processor

import android.graphics.Bitmap
import android.graphics.Rect
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.objects.ObjectDetection
import com.google.mlkit.vision.objects.defaults.ObjectDetectorOptions

data class DetectedItem(
    val id: Int,
    val label: String,
    val bounds: Rect
)

class ObjectDetectorHelper {
    private val options = ObjectDetectorOptions.Builder()
        .setDetectorMode(ObjectDetectorOptions.SINGLE_IMAGE_MODE)
        .enableMultipleObjects()
        .enableClassification()
        .build()

    private val detector = ObjectDetection.getClient(options)

    fun detectObjects(bitmap: Bitmap, onResult: (List<DetectedItem>) -> Unit) {
        val image = InputImage.fromBitmap(bitmap, 0)
        detector.process(image)
            .addOnSuccessListener { objects ->
                val list = objects.mapIndexed { index, obj ->
                    val label = obj.labels.firstOrNull()?.text ?: "Object ${index + 1}"
                    DetectedItem(id = index, label = label, bounds = obj.boundingBox)
                }
                onResult(list)
            }
            .addOnFailureListener {
                onResult(emptyList())
            }
    }
}
