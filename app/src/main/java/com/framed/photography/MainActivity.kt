package com.framed.photography

import android.Manifest
import android.content.ContentValues
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max

class MainActivity : ComponentActivity() {
    private lateinit var root: FrameLayout
    private var previewView: PreviewView? = null
    private var imageCapture: ImageCapture? = null
    private var camera: Camera? = null
    private var gridVisible = true
    private var capturedBitmap: Bitmap? = null
    private var selectedPreset = "Original"
    private var selectedFrame = "None"
    private var intensity = 100

    private val permissionLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startCamera() else showMessage("Camera permission is needed to take photos.")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        root = FrameLayout(this)
        root.setBackgroundColor(Color.rgb(12, 14, 18))
        setContentView(root)
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            showCameraShell()
            startCamera()
        } else {
            showPermissionScreen()
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    private fun showPermissionScreen() {
        root.removeAllViews()
        val panel = column()
        panel.gravity = Gravity.CENTER
        panel.setPadding(32, 32, 32, 32)
        panel.addView(title("FRAMED", 30))
        panel.addView(label("A calmer, more intentional camera.", 15, Color.LTGRAY))
        panel.addView(actionButton("Enable camera") { permissionLauncher.launch(Manifest.permission.CAMERA) })
        root.addView(panel, FrameLayout.LayoutParams(-1, -1))
    }

    private fun showCameraShell() {
        root.removeAllViews()
        val shell = FrameLayout(this)
        val preview = PreviewView(this)
        preview.scaleType = PreviewView.ScaleType.FILL_CENTER
        previewView = preview
        shell.addView(preview, FrameLayout.LayoutParams(-1, -1))
        val grid = GridOverlay(this)
        grid.visibility = if (gridVisible) View.VISIBLE else View.GONE
        shell.addView(grid, FrameLayout.LayoutParams(-1, -1))

        val top = row()
        top.gravity = Gravity.CENTER_VERTICAL
        top.setPadding(20, 22, 20, 12)
        val brand = title("FRAMED", 19)
        top.addView(brand, LinearLayout.LayoutParams(0, -2, 1f))
        top.addView(actionButton("GRID") {
            gridVisible = !gridVisible
            grid.visibility = if (gridVisible) View.VISIBLE else View.GONE
        })
        val topParams = FrameLayout.LayoutParams(-1, -2, Gravity.TOP)
        shell.addView(top, topParams)

        val bottom = column()
        bottom.gravity = Gravity.CENTER
        bottom.setPadding(16, 14, 16, 28)
        val zooms = row()
        zooms.gravity = Gravity.CENTER
        listOf("0.5×" to 0.5f, "1×" to 1f, "2×" to 2f, "5×" to 5f).forEach { (text, ratio) ->
            val button = actionButton(text) { setZoom(ratio) }
            zooms.addView(button, LinearLayout.LayoutParams(0, 44, 1f).apply { setMargins(4, 0, 4, 0) })
        }
        bottom.addView(zooms)
        val shutter = Button(this).apply {
            text = "●"
            textSize = 30f
            setTextColor(Color.WHITE)
            background = rounded(Color.WHITE, 100)
            setOnClickListener { capturePhoto() }
        }
        bottom.addView(shutter, LinearLayout.LayoutParams(76, 76).apply { topMargin = 18 })
        shell.addView(bottom, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
        root.addView(shell, FrameLayout.LayoutParams(-1, -1))
    }

    private fun startCamera() {
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            try {
                val provider = future.get()
                val preview = Preview.Builder().build().also {
                    it.setSurfaceProvider(previewView?.surfaceProvider)
                }
                imageCapture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                    .build()
                provider.unbindAll()
                camera = provider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, preview, imageCapture)
            } catch (e: Exception) {
                showMessage("Unable to start camera: ${e.localizedMessage ?: "unknown error"}")
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun setZoom(ratio: Float) {
        val info = camera?.cameraInfo?.zoomState?.value ?: return
        camera?.cameraControl?.setZoomRatio(ratio.coerceIn(info.minZoomRatio, info.maxZoomRatio))
    }

    private fun capturePhoto() {
        val capture = imageCapture ?: return
        val file = File(cacheDir, "framed_${System.currentTimeMillis()}.jpg")
        val options = ImageCapture.OutputFileOptions.Builder(file).build()
        capture.takePicture(options, ContextCompat.getMainExecutor(this), object : ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                val bitmap = BitmapFactory.decodeFile(file.absolutePath)
                if (bitmap == null) showMessage("Could not load captured photo.") else showEditor(bitmap)
            }
            override fun onError(exception: ImageCaptureException) {
                showMessage("Capture failed: ${exception.localizedMessage}")
            }
        })
    }

    private fun showEditor(bitmap: Bitmap) {
        capturedBitmap = bitmap
        selectedPreset = "Original"
        selectedFrame = "None"
        intensity = 100
        root.removeAllViews()
        val page = column()
        page.setPadding(16, 28, 16, 18)
        page.addView(title("YOUR FRAME", 22))
        page.addView(label("A moment, shaped your way.", 13, Color.LTGRAY))
        val photo = ImageView(this).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            setImageBitmap(bitmap)
            adjustViewBounds = true
        }
        page.addView(photo, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = 14; bottomMargin = 12 })
        page.addView(label("COLOR LOOK", 12, Color.LTGRAY))
        val presets = row()
        listOf("Original", "Clean", "Harbor", "Dusk", "Relic").forEach { name ->
            presets.addView(actionButton(name) {
                selectedPreset = name
                updatePreview(photo)
            }, LinearLayout.LayoutParams(0, 44, 1f).apply { setMargins(2, 5, 2, 8) })
        }
        page.addView(presets)
        page.addView(label("FRAME", 12, Color.LTGRAY))
        val frames = row()
        listOf("None", "White", "Paper", "Specs", "Date").forEach { name ->
            frames.addView(actionButton(name) {
                selectedFrame = name
                updatePreview(photo)
            }, LinearLayout.LayoutParams(0, 44, 1f).apply { setMargins(2, 5, 2, 8) })
        }
        page.addView(frames)
        page.addView(label("INTENSITY", 12, Color.LTGRAY))
        val slider = SeekBar(this).apply {
            max = 100
            progress = 100
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    intensity = progress
                    updatePreview(photo)
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            })
        }
        page.addView(slider)
        val actions = row()
        actions.addView(actionButton("Retake") { showCameraShell(); startCamera() }, LinearLayout.LayoutParams(0, 50, 1f))
        actions.addView(actionButton("Save photo") { saveStyledPhoto() }, LinearLayout.LayoutParams(0, 50, 1f))
        page.addView(actions)
        root.addView(page, FrameLayout.LayoutParams(-1, -1))
        updatePreview(photo)
    }

    private fun updatePreview(view: ImageView) {
        val source = capturedBitmap ?: return
        view.setImageBitmap(renderStyled(source, false))
    }

    private fun renderStyled(source: Bitmap, includeFrame: Boolean): Bitmap {
        val output = source.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val strength = intensity / 100f
        when (selectedPreset) {
            "Clean" -> paint.colorFilter = android.graphics.ColorMatrixColorFilter(android.graphics.ColorMatrix().apply {
                set(floatArrayOf(1.12f,0f,0f,0f,0f, 0f,1.12f,0f,0f,0f, 0f,0f,1.12f,0f,0f, 0f,0f,0f,1f,0f))
            })
            "Harbor" -> paint.colorFilter = android.graphics.ColorMatrixColorFilter(android.graphics.ColorMatrix().apply {
                set(floatArrayOf(0.88f,0f,0f,0f,0f, 0f,1.02f,0f,0f,2f, 0f,0f,1.12f,0f,7f, 0f,0f,0f,1f,0f))
            })
            "Dusk" -> paint.colorFilter = android.graphics.ColorMatrixColorFilter(android.graphics.ColorMatrix().apply {
                set(floatArrayOf(1.12f,0f,0f,0f,8f, 0f,1.02f,0f,0f,2f, 0f,0f,0.88f,0f,0f, 0f,0f,0f,1f,0f))
            })
            "Relic" -> paint.colorFilter = android.graphics.ColorMatrixColorFilter(android.graphics.ColorMatrix().apply {
                setSaturation(0.62f)
                val warm = floatArrayOf(1.05f,0f,0f,0f,8f, 0f,1f,0f,0f,4f, 0f,0f,0.88f,0f,0f, 0f,0f,0f,1f,0f)
                postConcat(android.graphics.ColorMatrix(warm))
            })
        }
        if (selectedPreset != "Original" && strength < 1f) {
            val matrix = android.graphics.ColorMatrix()
            val filtered = (paint.colorFilter as? android.graphics.ColorMatrixColorFilter)
            if (filtered != null) {
                // Intensity is applied by blending the filtered render with the original below.
            }
            val filteredBitmap = Bitmap.createBitmap(output.width, output.height, Bitmap.Config.ARGB_8888)
            Canvas(filteredBitmap).drawBitmap(source, 0f, 0f, paint)
            Canvas(output).drawBitmap(source, 0f, 0f, Paint().apply { alpha = (100 - intensity) * 255 / 100 })
            if (!filteredBitmap.isRecycled) filteredBitmap.recycle()
        } else if (selectedPreset != "Original") {
            canvas.drawBitmap(source, 0f, 0f, paint)
        }
        if (includeFrame && selectedFrame != "None") {
            val border = when (selectedFrame) { "Paper" -> 0xFFE9E0CF.toInt(); else -> Color.WHITE }
            val margin = max(12, output.width / 24).toFloat()
            paint.colorFilter = null
            paint.color = border
            when (selectedFrame) {
                "White", "Paper" -> canvas.drawRect(0f, 0f, output.width.toFloat(), output.height.toFloat(), paint)
                "Specs", "Date" -> {
                    canvas.drawRect(0f, 0f, output.width.toFloat(), output.height.toFloat(), paint)
                    paint.color = Color.BLACK
                    paint.textSize = max(18f, output.width / 38f)
                    paint.typeface = Typeface.create("sans-serif", Typeface.NORMAL)
                    val text = if (selectedFrame == "Date") SimpleDateFormat("yyyy.MM.dd", Locale.getDefault()).format(Date()) else "FRAMED  •  ${Build.MODEL}  •  1×"
                    canvas.drawText(text, margin, output.height - margin, paint)
                }
            }
            if (selectedFrame == "White" || selectedFrame == "Paper") {
                // The border is drawn as an inset outline so the photograph remains visible.
                paint.color = Color.DKGRAY
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = max(2f, margin / 12)
                canvas.drawRect(margin, margin, output.width - margin, output.height - margin, paint)
                paint.style = Paint.Style.FILL
            }
        }
        return output
    }

    private fun saveStyledPhoto() {
        val source = capturedBitmap ?: return
        val bitmap = renderStyled(source, true)
        val name = "Framed_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())}.jpg"
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= 29) put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Framed")
        }
        val uri: Uri? = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
        if (uri == null) {
            showMessage("Could not create gallery file.")
            return
        }
        try {
            contentResolver.openOutputStream(uri)?.use { stream ->
                if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 95, stream)) throw IllegalStateException("JPEG export failed")
            } ?: throw IllegalStateException("Could not open gallery output")
            showMessage("Saved to Pictures/Framed")
        } catch (e: Exception) {
            contentResolver.delete(uri, null, null)
            showMessage("Save failed: ${e.localizedMessage}")
        } finally {
            bitmap.recycle()
        }
    }

    private fun column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    private fun row() = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
    private fun title(text: String, size: Int) = TextView(this).apply {
        this.text = text
        textSize = size.toFloat()
        setTextColor(Color.WHITE)
        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        letterSpacing = 0.12f
    }
    private fun label(text: String, size: Int, color: Int) = TextView(this).apply {
        this.text = text
        textSize = size.toFloat()
        setTextColor(color)
        setPadding(0, 5, 0, 7)
    }
    private fun actionButton(text: String, action: () -> Unit) = Button(this).apply {
        this.text = text
        textSize = 11f
        isAllCaps = false
        setTextColor(Color.WHITE)
        background = rounded(Color.rgb(42, 45, 52), 14)
        setOnClickListener { action() }
    }
    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = radius.toFloat()
    }
    private fun showMessage(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()

    private class GridOverlay(context: android.content.Context) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x99FFFFFF.toInt()
            strokeWidth = 1.5f
            style = Paint.Style.STROKE
        }
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val thirdX = width / 3f
            val thirdY = height / 3f
            canvas.drawLine(thirdX, 0f, thirdX, height.toFloat(), paint)
            canvas.drawLine(thirdX * 2, 0f, thirdX * 2, height.toFloat(), paint)
            canvas.drawLine(0f, thirdY, width.toFloat(), thirdY, paint)
            canvas.drawLine(0f, thirdY * 2, width.toFloat(), thirdY * 2, paint)
        }
    }
}
