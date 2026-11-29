package com.framed.photography

import android.Manifest
import android.content.ContentValues
import android.content.pm.PackageManager
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.*
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max

class MainActivity : ComponentActivity() {
    private lateinit var root: FrameLayout
    private var previewView: PreviewView? = null
    private var imageCapture: ImageCapture? = null
    private var camera: androidx.camera.core.Camera? = null
    private var gridVisible = true
    private var capturedBitmap: Bitmap? = null
    private var selectedPreset = "Original"
    private var selectedFrame = "None"
    private var intensity = 100
    private var captureButton: View? = null

    private val permissionLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) { showCameraShell(); startCamera() } else showPermissionScreen()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.rgb(8, 10, 14)
        if (Build.VERSION.SDK_INT >= 29) {
            window.isNavigationBarContrastEnforced = false
            window.isStatusBarContrastEnforced = false
        }
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING)
        root = FrameLayout(this).apply { setBackgroundColor(INK) }
        setContentView(root)
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            showCameraShell(); startCamera()
        } else showPermissionScreen()
    }

    private fun showPermissionScreen() {
        root.removeAllViews()
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(30), dp(30), dp(30), dp(30))
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(0xFF101923.toInt(), INK))
        }
        page.addView(brandMark(), LinearLayout.LayoutParams(-2, -2).apply { bottomMargin = dp(28) })
        page.addView(text("MAKE EVERY FRAME", 25, Color.WHITE, true), centered())
        page.addView(text("A thoughtful camera for the moments\nworth keeping.", 15, MUTED, false).apply { gravity = Gravity.CENTER; setLineSpacing(dp(5).toFloat(), 1f) }, centered().apply { topMargin = dp(12) })
        page.addView(glassButton("Allow camera access", true) { permissionLauncher.launch(Manifest.permission.CAMERA) },
            LinearLayout.LayoutParams(-1, dp(54)).apply { topMargin = dp(34) })
        root.addView(page, FrameLayout.LayoutParams(-1, -1))
    }

    private fun showCameraShell() {
        root.removeAllViews()
        val shell = FrameLayout(this)
        val preview = PreviewView(this).apply { scaleType = PreviewView.ScaleType.FILL_CENTER; implementationMode = PreviewView.ImplementationMode.COMPATIBLE }
        previewView = preview
        shell.addView(preview, FrameLayout.LayoutParams(-1, -1))
        val shade = View(this).apply {
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(0x99060A10.toInt(), 0x00000000, 0x00000000, 0xCC060A10.toInt()))
        }
        shell.addView(shade, FrameLayout.LayoutParams(-1, -1))
        val grid = GridOverlay(this)
        grid.visibility = if (gridVisible) View.VISIBLE else View.GONE
        shell.addView(grid, FrameLayout.LayoutParams(-1, -1))

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20), dp(18), dp(20), dp(10))
        }
        header.addView(brandMark(), LinearLayout.LayoutParams(0, dp(48), 1f))
        header.addView(glassButton(if (gridVisible) "▦  GRID" else "▦  GRID OFF", false) {
            gridVisible = !gridVisible
            grid.visibility = if (gridVisible) View.VISIBLE else View.GONE
        })
        shell.addView(header, FrameLayout.LayoutParams(-1, -2, Gravity.TOP))

        val bottom = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(20), dp(18), dp(20), dp(22))
        }
        val zoomPanel = glassPanel().apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(6), dp(5), dp(6), dp(5))
        }
        listOf("0.5×" to .5f, "1×" to 1f, "2×" to 2f, "5×" to 5f).forEach { (label, ratio) ->
            val item = TextView(this).apply {
                text = label; gravity = Gravity.CENTER; textSize = 13f
                setTextColor(Color.WHITE); typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                setPadding(dp(13), dp(10), dp(13), dp(10))
                background = if (ratio == 1f) rounded(0x55FFFFFF, 30, 0x66FFFFFF) else transparentRounded(30)
                setOnClickListener { setZoom(ratio); zoomPanel.tag = ratio }
            }
            zoomPanel.addView(item, LinearLayout.LayoutParams(0, dp(40), 1f).apply { setMargins(dp(2), 0, dp(2), 0) })
        }
        bottom.addView(zoomPanel, LinearLayout.LayoutParams(-2, -2))
        val controls = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(18), 0, 0) }
        val gallery = glassButton("RECENT", false) { showMessage("Your Framed shots are saved in Pictures/Framed.") }
        controls.addView(gallery, LinearLayout.LayoutParams(dp(86), dp(44)))
        val shutterWrap = FrameLayout(this)
        val shutter = FrameLayout(this).apply {
            background = rounded(Color.WHITE, 100, 0x99FFFFFF.toInt())
            elevation = dp(8).toFloat()
            setOnClickListener { capturePhoto() }
        }
        shutter.addView(View(this).apply { background = rounded(0xFF171B22.toInt(), 100, Color.TRANSPARENT) },
            FrameLayout.LayoutParams(dp(57), dp(57), Gravity.CENTER))
        shutterWrap.addView(shutter, FrameLayout.LayoutParams(dp(76), dp(76), Gravity.CENTER))
        controls.addView(shutterWrap, LinearLayout.LayoutParams(dp(104), dp(80)))
        controls.addView(glassButton("FLIP", false) { flipCamera() }, LinearLayout.LayoutParams(dp(86), dp(44)))
        bottom.addView(controls)
        bottom.addView(text("FIND YOUR FRAME  ·  TAP TO CAPTURE", 10, 0xCCFFFFFF.toInt(), true).apply {
            gravity = Gravity.CENTER; letterSpacing = .16f
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
        shell.addView(bottom, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
        root.addView(shell, FrameLayout.LayoutParams(-1, -1))
    }

    private var lensFacing = CameraSelector.LENS_FACING_BACK
    private fun flipCamera() {
        lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK) CameraSelector.LENS_FACING_FRONT else CameraSelector.LENS_FACING_BACK
        startCamera()
    }

    private fun startCamera() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) return
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            try {
                val provider = future.get()
                val selector = CameraSelector.Builder().requireLensFacing(lensFacing).build()
                val preview = Preview.Builder().build().also { it.setSurfaceProvider(previewView?.surfaceProvider) }
                imageCapture = ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build()
                provider.unbindAll()
                camera = provider.bindToLifecycle(this, selector, preview, imageCapture)
            } catch (e: Exception) { showMessage("Camera unavailable: ${e.localizedMessage ?: "please try again"}") }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun setZoom(ratio: Float) {
        val state = camera?.cameraInfo?.zoomState?.value ?: return
        camera?.cameraControl?.setZoomRatio(ratio.coerceIn(state.minZoomRatio, state.maxZoomRatio))
    }

    private fun capturePhoto() {
        val capture = imageCapture ?: run { showMessage("Camera is getting ready."); return }
        captureButton?.isEnabled = false
        val file = File(cacheDir, "framed_${System.currentTimeMillis()}.jpg")
        capture.takePicture(ImageCapture.OutputFileOptions.Builder(file).build(), ContextCompat.getMainExecutor(this),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                    captureButton?.isEnabled = true
                    val bitmap = BitmapFactory.decodeFile(file.absolutePath)
                    if (bitmap == null) showMessage("Couldn't open that photo.") else showEditor(bitmap)
                    file.delete()
                }
                override fun onError(exception: ImageCaptureException) {
                    captureButton?.isEnabled = true
                    showMessage("Capture failed. Please try again.")
                }
            })
    }

    private fun showEditor(bitmap: Bitmap) {
        capturedBitmap?.takeIf { it !== bitmap && !it.isRecycled }?.recycle()
        capturedBitmap = bitmap
        selectedPreset = "Original"; selectedFrame = "None"; intensity = 100
        root.removeAllViews()
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(14))
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(0xFF17212B.toInt(), INK))
        }
        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        header.addView(text("THE EDIT SUITE", 19, Color.WHITE, true), LinearLayout.LayoutParams(0, dp(42), 1f))
        header.addView(glassButton("✕  CLOSE", false) { showCameraShell(); startCamera() })
        page.addView(header)
        page.addView(text("Give the moment your signature.", 13, MUTED, false))
        val imageFrame = FrameLayout(this).apply {
            background = rounded(0xFF202B35.toInt(), 22, 0x44FFFFFF)
            setPadding(dp(7), dp(7), dp(7), dp(7))
            clipToPadding = true
            clipChildren = true
        }
        val photo = ImageView(this).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            adjustViewBounds = true
            setImageBitmap(bitmap)
            background = rounded(Color.BLACK, 16, Color.TRANSPARENT)
            clipToOutline = true
        }
        imageFrame.addView(photo, FrameLayout.LayoutParams(-1, -1))
        page.addView(imageFrame, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = dp(14); bottomMargin = dp(12) })

        page.addView(sectionLabel("01  /  COLOR PROFILE"))
        val presets = horizontalOptions(listOf("Original", "Clean", "Harbor", "Dusk", "Relic")) { choice ->
            selectedPreset = choice; updatePreview(photo)
        }
        page.addView(presets)
        page.addView(sectionLabel("02  /  FRAME FINISH"))
        page.addView(horizontalOptions(listOf("None", "White", "Paper", "Specs", "Date")) { choice ->
            selectedFrame = choice; updatePreview(photo)
        })
        val intensityRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        intensityRow.addView(sectionLabel("03  /  STRENGTH"), LinearLayout.LayoutParams(0, dp(30), 1f))
        val value = text("100%", 12, Color.WHITE, true)
        intensityRow.addView(value)
        page.addView(intensityRow)
        val slider = SeekBar(this).apply {
            max = 100; progress = 100
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    intensity = progress; value.text = "${progress}%"; updatePreview(photo)
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            })
        }
        page.addView(slider)
        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        actions.addView(glassButton("RETAKE", false) { showCameraShell(); startCamera() }, LinearLayout.LayoutParams(0, dp(52), 1f).apply { setMargins(0, dp(8), dp(6), 0) })
        actions.addView(glassButton("SAVE IMAGE  ↗", true) { saveStyledPhoto() }, LinearLayout.LayoutParams(0, dp(52), 1f).apply { setMargins(dp(6), dp(8), 0, 0) })
        page.addView(actions)
        root.addView(page, FrameLayout.LayoutParams(-1, -1))
        updatePreview(photo)
    }

    private fun horizontalOptions(items: List<String>, action: (String) -> Unit): HorizontalScrollView {
        val scroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; clipToPadding = false }
        val strip = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        items.forEach { item ->
            strip.addView(glassButton(item, false) { action(item) },
                LinearLayout.LayoutParams(-2, dp(42)).apply { setMargins(0, 0, dp(7), dp(4)) })
        }
        scroll.addView(strip)
        return scroll
    }

    private fun updatePreview(view: ImageView) {
        val source = capturedBitmap ?: return
        val maxSide = 1500
        val scale = minOf(1f, maxSide.toFloat() / max(source.width, source.height))
        val preview = if (scale < 1f) Bitmap.createScaledBitmap(source, (source.width * scale).toInt(), (source.height * scale).toInt(), true) else source
        val result = renderStyled(preview, false)
        view.setImageBitmap(result)
        if (preview !== source) preview.recycle()
    }

    private fun presetMatrix(name: String): ColorMatrix {
        val matrix = when (name) {
            "Clean" -> ColorMatrix(floatArrayOf(1.08f,0f,0f,0f,3f, 0f,1.08f,0f,0f,3f, 0f,0f,1.08f,0f,3f, 0f,0f,0f,1f,0f))
            "Harbor" -> ColorMatrix(floatArrayOf(.92f,0f,0f,0f,0f, 0f,1.02f,0f,0f,3f, 0f,0f,1.12f,0f,7f, 0f,0f,0f,1f,0f))
            "Dusk" -> ColorMatrix(floatArrayOf(1.10f,0f,0f,0f,8f, 0f,1.02f,0f,0f,2f, 0f,0f,.90f,0f,0f, 0f,0f,0f,1f,0f))
            "Relic" -> ColorMatrix().apply { setSaturation(.58f); postConcat(ColorMatrix(floatArrayOf(1.08f,0f,0f,0f,8f, 0f,1f,0f,0f,4f, 0f,0f,.88f,0f,0f, 0f,0f,0f,1f,0f))) }
            else -> ColorMatrix()
        }
        val blend = intensity / 100f
        val identity = ColorMatrix()
        val a = matrix.array; val b = identity.array
        for (i in a.indices) a[i] = b[i] + (a[i] - b[i]) * blend
        return ColorMatrix(a)
    }

    private fun renderStyled(source: Bitmap, includeFrame: Boolean): Bitmap {
        val margin = if (includeFrame && selectedFrame != "None") max(22, source.width / 28) else 0
        val caption = if (includeFrame && (selectedFrame == "Specs" || selectedFrame == "Date")) max(72, source.width / 12) else 0
        val out = Bitmap.createBitmap(source.width + margin * 2, source.height + margin * 2 + caption, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paper = if (selectedFrame == "Paper") 0xFFECE4D5.toInt() else Color.WHITE
        canvas.drawColor(if (margin > 0) paper else Color.BLACK)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        paint.colorFilter = ColorMatrixColorFilter(presetMatrix(selectedPreset))
        val dst = RectF(margin.toFloat(), margin.toFloat(), (margin + source.width).toFloat(), (margin + source.height).toFloat())
        canvas.drawBitmap(source, null, dst, paint)
        if (caption > 0) {
            paint.colorFilter = null; paint.color = Color.BLACK
            paint.textSize = max(18f, source.width / 42f)
            paint.typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            val captionText = if (selectedFrame == "Date") SimpleDateFormat("yyyy.MM.dd", Locale.getDefault()).format(Date()) else "FRAMED  /  ${Build.MODEL}"
            canvas.drawText(captionText, margin.toFloat(), (margin + source.height + caption * .62f).toFloat(), paint)
        }
        return out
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
        try {
            if (uri == null) throw IllegalStateException("Gallery location unavailable")
            contentResolver.openOutputStream(uri)?.use { if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 94, it)) throw IllegalStateException("Export failed") }
                ?: throw IllegalStateException("Couldn't open gallery")
            showMessage("Saved to Pictures / Framed")
        } catch (e: Exception) {
            uri?.let { contentResolver.delete(it, null, null) }
            showMessage("Couldn't save image. Please try again.")
        } finally { bitmap.recycle() }
    }

    private fun brandMark(): View {
        val wrap = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val mark = TextView(this).apply {
            text = "F"; gravity = Gravity.CENTER; textSize = 17f; typeface = Typeface.create("serif", Typeface.BOLD)
            setTextColor(Color.WHITE); background = rounded(0x44FFFFFF, 14, 0x66FFFFFF)
        }
        wrap.addView(mark, LinearLayout.LayoutParams(dp(42), dp(42)).apply { rightMargin = dp(10) })
        val labels = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        labels.addView(text("FRAMED", 16, Color.WHITE, true))
        labels.addView(text("MOMENTS, INTENTIONALLY.", 8, 0xCCFFFFFF.toInt(), true))
        wrap.addView(labels)
        return wrap
    }

    private fun glassPanel() = LinearLayout(this).apply {
        background = rounded(0x55232E3B, 24, 0x66FFFFFF)
        elevation = dp(8).toFloat()
    }
    private fun glassButton(label: String, primary: Boolean, action: () -> Unit) = TextView(this).apply {
        text = label; gravity = Gravity.CENTER; textSize = 11f; letterSpacing = .07f
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        setTextColor(if (primary) 0xFF111820.toInt() else Color.WHITE)
        setPadding(dp(14), 0, dp(14), 0)
        background = if (primary) rounded(0xFFE8EDF2.toInt(), 18, 0xFFFFFFFF.toInt()) else rounded(0x55232E3B, 18, 0x77FFFFFF)
        elevation = dp(5).toFloat()
        isClickable = true; isFocusable = true
        setOnClickListener { action() }
    }
    private fun sectionLabel(value: String) = text(value, 10, MUTED, true).apply { letterSpacing = .14f; setPadding(0, dp(8), 0, dp(5)) }
    private fun text(value: String, size: Int, color: Int, bold: Boolean) = TextView(this).apply {
        text = value; textSize = size.toFloat(); setTextColor(color)
        typeface = Typeface.create("sans-serif" , if (bold) Typeface.BOLD else Typeface.NORMAL)
    }
    private fun rounded(color: Int, radius: Int, stroke: Int) = GradientDrawable().apply {
        setColor(color); cornerRadius = dp(radius).toFloat()
        if (stroke != Color.TRANSPARENT) setStroke(dp(1), stroke)
    }
    private fun transparentRounded(radius: Int) = GradientDrawable().apply { setColor(0x22323D49); cornerRadius = dp(radius).toFloat() }
    private fun centered() = LinearLayout.LayoutParams(-1, -2)
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
    private fun showMessage(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()

    private class GridOverlay(context: android.content.Context) : View(context) {
        private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x88FFFFFF.toInt(); strokeWidth = 1.2f; style = Paint.Style.STROKE }
        private val center = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x55FFFFFF.toInt(); strokeWidth = 1f; style = Paint.Style.STROKE }
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val x = width / 3f; val y = height / 3f
            canvas.drawLine(x, 0f, x, height.toFloat(), line); canvas.drawLine(x * 2, 0f, x * 2, height.toFloat(), line)
            canvas.drawLine(0f, y, width.toFloat(), y, line); canvas.drawLine(0f, y * 2, width.toFloat(), y * 2, line)
            canvas.drawCircle(width / 2f, height / 2f, dpLocal(4), center)
        }
        private fun dpLocal(v: Int) = v * resources.displayMetrics.density
    }

    companion object {
        private val INK = 0xFF0B1017.toInt()
        private val MUTED = 0xFF9EACB9.toInt()
    }
}
