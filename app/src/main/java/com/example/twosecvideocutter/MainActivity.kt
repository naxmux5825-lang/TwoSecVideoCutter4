package com.example.twosecvideocutter

import android.app.Activity
import android.content.ContentValues
import android.content.Intent
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.media3.common.MimeTypes
import androidx.media3.transformer.Composition
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import java.io.File
import java.io.FileInputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.roundToInt

class MainActivity : Activity() {
    private val pickerRequest = 41
    private val worker = Executors.newSingleThreadExecutor()
    private lateinit var status: TextView
    private lateinit var details: TextView
    private lateinit var progress: ProgressBar
    private lateinit var progressLabel: TextView
    private lateinit var choose: Button
    private lateinit var start: Button
    private lateinit var pause: Button
    private lateinit var resume: Button
    private lateinit var stop: Button
    private lateinit var trimTimeline: TrimRangeView
    private lateinit var previewPlayerView: PlayerView
    private var previewPlayer: ExoPlayer? = null
    private lateinit var trimSummary: TextView
    private var selectedDurationUs: Long = 0L
    private var selectedStartMs: Long = 0L
    private var selectedEndMs: Long = 0L

    @Volatile private var paused = false
    @Volatile private var stopped = false
    @Volatile private var running = false
    private val pauseLock = Object()
    private var videoUri: Uri? = null
    @Volatile private var baseName = "video"
    private val clipDurationUs = 2_000_000L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(20, 38, 92)
        window.navigationBarColor = Color.rgb(20, 38, 92)
        val scroll = ScrollView(this).apply { setBackgroundColor(Color.rgb(244, 247, 255)) }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(12), dp(18), dp(12), dp(24))
        }
        scroll.addView(root)

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(22, 26, 22, 24)
            background = rounded(intArrayOf(Color.rgb(26, 54, 130), Color.rgb(91, 64, 190)), 26)
        }
        val logo = TextView(this).apply {
            text = "2s"
            textSize = 34f
            setTextColor(Color.WHITE)
            typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
            gravity = Gravity.CENTER
            background = rounded(intArrayOf(Color.rgb(22, 190, 205), Color.rgb(71, 112, 245)), 22)
            layoutParams = LinearLayout.LayoutParams(88, 76).apply { bottomMargin = 12 }
        }
        header.addView(logo)
        header.addView(TextView(this).apply {
            text = "2 Sec Video Cutter"
            textSize = 26f
            setTextColor(Color.WHITE)
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            gravity = Gravity.CENTER
        })
        header.addView(TextView(this).apply {
            text = "Cut videos into 2-second clips"
            textSize = 15f
            setTextColor(Color.rgb(226, 233, 255))
            gravity = Gravity.CENTER
            setPadding(0, 8, 0, 0)
        })
        root.addView(header, fullWidth())

        choose = Button(this).apply {
            text = "▶  SELECT VIDEO"
            isAllCaps = false
            textSize = 17f
            setTextColor(Color.WHITE)
            background = rounded(intArrayOf(Color.rgb(17, 158, 184), Color.rgb(20, 119, 190)), 16)
            setPadding(12, 8, 12, 8)
            setOnClickListener {
                val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "video/*"
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
                }
                startActivityForResult(intent, pickerRequest)
            }
        }
        root.addView(choose, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(70)).apply { topMargin = dp(16) })

        val infoCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(18, 14, 18, 14)
            background = rounded(intArrayOf(Color.WHITE, Color.WHITE), 18, Color.rgb(222, 229, 245))
        }
        details = TextView(this).apply {
            text = "No video selected yet."
            textSize = 15f
            setTextColor(Color.rgb(44, 55, 82))
            gravity = Gravity.CENTER
            setPadding(0, 4, 0, 10)
        }
        infoCard.addView(details)
        infoCard.addView(TextView(this).apply {
            text = "⏱  CLIP LENGTH: 2.00 SECONDS\nIncomplete final segment will be skipped"
            textSize = 15f
            setTextColor(Color.rgb(38, 91, 160))
            gravity = Gravity.CENTER
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 8, 0, 4)
        })
        root.addView(infoCard, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = 14 })
        val previewCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(12, 12, 12, 12)
            background = rounded(intArrayOf(Color.WHITE, Color.WHITE), 18, Color.rgb(222, 229, 245))
        }
        previewCard.addView(TextView(this).apply {
            text = "▶  VIDEO PREVIEW"
            textSize = 17f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.rgb(35, 63, 119))
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(10))
        })
        previewPlayerView = PlayerView(this).apply {
            useController = true
            controllerAutoShow = true
            setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(230))
        }
        previewCard.addView(previewPlayerView)
        root.addView(previewCard, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(12) })
        previewPlayer = ExoPlayer.Builder(this).build().also { previewPlayerView.player = it }

        val trimCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(16, 14, 16, 14)
            background = rounded(intArrayOf(Color.WHITE, Color.WHITE), 18, Color.rgb(222, 229, 245))
        }
        trimCard.addView(TextView(this).apply {
            text = "✂  TRIM VIDEO RANGE"
            textSize = 17f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.rgb(35, 63, 119))
            gravity = Gravity.CENTER
        })
        trimCard.addView(TextView(this).apply {
            text = "Choose which part of the video to cut into 2-second clips."
            textSize = 13f
            setTextColor(Color.rgb(92, 103, 129))
            gravity = Gravity.CENTER
            setPadding(0, 6, 0, 12)
        })
        trimTimeline = TrimRangeView(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(92)).apply {
                topMargin = dp(12)
            }
            onRangeChanged = { startMs, endMs ->
                selectedStartMs = startMs
                selectedEndMs = endMs
                updateTrimSummary()
            }
        }
        trimCard.addView(trimTimeline)
        trimSummary = TextView(this).apply {
            textSize = 14f
            setTextColor(Color.rgb(38, 91, 160))
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, 0)
        }
        trimCard.addView(trimSummary)
        trimCard.addView(TextView(this).apply {
            text = "Drag the left and right handles to choose the section."
            textSize = 12f
            setTextColor(Color.rgb(112, 121, 145))
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, 0)
        })
        root.addView(trimCard, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(12) })

        val progressCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(16, 14, 16, 14)
            background = rounded(intArrayOf(Color.WHITE, Color.WHITE), 18, Color.rgb(222, 229, 245))
        }
        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progressTintList = android.content.res.ColorStateList.valueOf(Color.rgb(22, 166, 190))
            progressBackgroundTintList = android.content.res.ColorStateList.valueOf(Color.rgb(226, 233, 246))
            visibility = View.GONE
        }
        progressCard.addView(progress, fullWidth())
        progressLabel = TextView(this).apply {
            text = "0%  •  0 / 0 CLIPS"
            textSize = 14f
            setTextColor(Color.rgb(68, 80, 111))
            gravity = Gravity.CENTER
            setPadding(0, 8, 0, 4)
        }
        progressCard.addView(progressLabel)
        status = TextView(this).apply {
            text = "Select a video to get started."
            textSize = 14f
            setTextColor(Color.rgb(75, 87, 117))
            gravity = Gravity.CENTER
            setPadding(0, 8, 0, 2)
        }
        progressCard.addView(status)
        root.addView(progressCard, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = 14 })

        start = makeButton("✂  START CUTTING", intArrayOf(Color.rgb(38, 166, 112), Color.rgb(18, 139, 103)))
        start.isClickable = false
        start.setOnClickListener { beginCutting() }
        val controlRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        pause = makeButton("Ⅱ  PAUSE", intArrayOf(Color.rgb(239, 166, 52), Color.rgb(218, 126, 31)))
        pause.isClickable = false
        pause.setOnClickListener { pauseCutting() }
        resume = makeButton("▶  RESUME", intArrayOf(Color.rgb(65, 126, 225), Color.rgb(64, 88, 190)))
        resume.isClickable = false
        resume.setOnClickListener { resumeCutting() }
        controlRow.addView(pause, LinearLayout.LayoutParams(0, dp(70), 1f).apply { marginEnd = dp(6) })
        controlRow.addView(resume, LinearLayout.LayoutParams(0, dp(70), 1f).apply { marginStart = dp(6) })
        stop = makeButton("■  STOP", intArrayOf(Color.rgb(215, 65, 83), Color.rgb(174, 45, 73)))
        stop.isClickable = false
        stop.setOnClickListener { stopCutting() }
        root.addView(start, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(78)).apply { topMargin = dp(18) })
        root.addView(controlRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(70)).apply { topMargin = dp(10) })
        root.addView(stop, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 58).apply { topMargin = 10 })
        root.addView(TextView(this).apply {
            text = "Videos are re-encoded and may take time. Keep the app open and ensure enough free storage."
            textSize = 12f
            setTextColor(Color.rgb(112, 121, 145))
            gravity = Gravity.CENTER
            setPadding(8, 16, 8, 0)
        })
        setContentView(scroll)
    }

    private fun updateTrimSummary() {
        val count = if (selectedEndMs > selectedStartMs) ((selectedEndMs - selectedStartMs) / 2_000L) else 0L
        trimSummary.text = "Start: ${timeText(selectedStartMs / 1000.0)}    End: ${timeText(selectedEndMs / 1000.0)}\\nComplete 2-second clips: $count"
    }

    private inner class TrimRangeView(context: android.content.Context) : View(context) {
        private val trackPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(220, 228, 243)
            strokeWidth = dp(8).toFloat()
            strokeCap = android.graphics.Paint.Cap.ROUND
        }
        private val selectedPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(23, 160, 190)
            strokeWidth = dp(8).toFloat()
            strokeCap = android.graphics.Paint.Cap.ROUND
        }
        private val handlePaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(31, 91, 190)
            style = android.graphics.Paint.Style.FILL
        }
        private val textPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(73, 88, 120)
            textSize = dp(11).toFloat()
            textAlign = android.graphics.Paint.Align.CENTER
        }
        private var durationMs = 0L
        private var startMs = 0L
        private var endMs = 0L
        private var dragging = 0
        var onRangeChanged: ((Long, Long) -> Unit)? = null

        fun setDuration(duration: Long, start: Long, end: Long) {
            durationMs = duration.coerceAtLeast(1L)
            startMs = start.coerceIn(0L, durationMs)
            endMs = end.coerceIn(startMs, durationMs)
            invalidate()
        }

        private fun xFor(value: Long): Float {
            val left = dp(24).toFloat()
            val right = width - dp(24).toFloat()
            return left + (right - left) * (value.toFloat() / durationMs.coerceAtLeast(1L))
        }

        private fun valueFor(x: Float): Long {
            val left = dp(24).toFloat()
            val right = width - dp(24).toFloat()
            val fraction = ((x - left) / (right - left).coerceAtLeast(1f)).coerceIn(0f, 1f)
            return (fraction * durationMs).toLong()
        }

        override fun onDraw(canvas: android.graphics.Canvas) {
            super.onDraw(canvas)
            val y = height / 2f - dp(5)
            val left = dp(24).toFloat()
            val right = width - dp(24).toFloat()
            canvas.drawLine(left, y, right, y, trackPaint)
            canvas.drawLine(xFor(startMs), y, xFor(endMs), y, selectedPaint)
            canvas.drawCircle(xFor(startMs), y, dp(11).toFloat(), handlePaint)
            canvas.drawCircle(xFor(endMs), y, dp(11).toFloat(), handlePaint)
            canvas.drawText(timeText(startMs / 1000.0), xFor(startMs), height - dp(3).toFloat(), textPaint)
            canvas.drawText(timeText(endMs / 1000.0), xFor(endMs), height - dp(3).toFloat(), textPaint)
        }

        override fun onTouchEvent(event: android.view.MotionEvent): Boolean {
            if (durationMs <= 0L) return false
            when (event.action) {
                android.view.MotionEvent.ACTION_DOWN -> {
                    val sx = xFor(startMs)
                    val ex = xFor(endMs)
                    dragging = if (kotlin.math.abs(event.x - sx) <= kotlin.math.abs(event.x - ex)) 1 else 2
                    parent?.requestDisallowInterceptTouchEvent(true)
                    updateFromTouch(event.x)
                    return true
                }
                android.view.MotionEvent.ACTION_MOVE -> {
                    updateFromTouch(event.x)
                    return true
                }
                android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                    updateFromTouch(event.x)
                    dragging = 0
                    parent?.requestDisallowInterceptTouchEvent(false)
                    return true
                }
            }
            return true
        }

        private fun updateFromTouch(x: Float) {
            val value = valueFor(x)
            val minRange = 2_000L.coerceAtMost(durationMs)
            if (dragging == 1) startMs = value.coerceIn(0L, (endMs - minRange).coerceAtLeast(0L))
            if (dragging == 2) endMs = value.coerceIn((startMs + minRange).coerceAtMost(durationMs), durationMs)
            onRangeChanged?.invoke(startMs, endMs)
            invalidate()
        }
    }

    private fun rounded(colors: IntArray, radiusDp: Int, strokeColor: Int? = null): GradientDrawable =
        GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, colors).apply {
            cornerRadius = radiusDp * resources.displayMetrics.density
            if (strokeColor != null) setStroke((1 * resources.displayMetrics.density).toInt(), strokeColor)
        }

    private fun makeButton(title: String, colors: IntArray) = Button(this).apply {
        text = title
        isAllCaps = false
        textSize = 18f
        typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
        gravity = Gravity.CENTER
        includeFontPadding = true
        minHeight = dp(64)
        minimumHeight = dp(64)
        minWidth = 0
        minimumWidth = 0
        setPadding(dp(12), dp(12), dp(12), dp(12))
        setTextColor(android.content.res.ColorStateList.valueOf(Color.WHITE))
        backgroundTintList = null
        background = rounded(colors, 6)
        elevation = 3f * resources.displayMetrics.density
        alpha = 1f
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).roundToInt()

    private fun fullWidth() = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
    )

    @Deprecated("Kept for compatibility with the document picker")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != pickerRequest || resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        try {
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (_: Exception) { }
        videoUri = uri
        baseName = displayName(uri).substringBeforeLast('.', "video").ifBlank { "video" }
        previewPlayer?.apply { setMediaItem(MediaItem.fromUri(uri)); prepare(); pause(); seekTo(0) }
        updateVideoInfo()
        start.isClickable = true
    }

    private fun displayName(uri: Uri): String {
        contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) return it.getString(0) ?: "video"
        }
        return "video"
    }

    private fun durationUs(uri: Uri): Long {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(this, uri, null)
            (0 until extractor.trackCount).mapNotNull { index ->
                try { extractor.getTrackFormat(index).getLong(MediaFormat.KEY_DURATION) }
                catch (_: Exception) { null }
            }.maxOrNull() ?: 0L
        } finally {
            extractor.release()
        }
    }

    private fun updateVideoInfo() {
        val uri = videoUri ?: return
        try {
            val duration = durationUs(uri)
            selectedDurationUs = duration
            selectedStartMs = 0L
            selectedEndMs = duration / 1000L
            trimTimeline.setDuration(duration / 1000L, selectedStartMs, selectedEndMs)
            updateTrimSummary()
            val total = (duration / clipDurationUs).toInt()
            details.text = "Video: ${displayName(uri)}\nDuration: ${timeText(duration / 1_000_000.0)}\nClips to create: $total"
            status.text = if (total > 0) "Ready. Tap Start Cutting." else "Video is shorter than 2 seconds."
        } catch (e: Exception) {
            status.text = "Unable to read video: ${e.message}"
        }
    }

    private fun beginCutting() {
        val uri = videoUri ?: return
        if (running) return
        val startMs = selectedStartMs
        val endMs = selectedEndMs
        if (endMs <= startMs || endMs - startMs < 2_000L) {
            status.text = "Select a range of at least 2 seconds using the timeline handles."
            return
        }
        paused = false
        stopped = false
        running = true
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setBusy(true)
        progress.visibility = View.VISIBLE
        progress.progress = 0
        progressLabel.text = "0% • 0 ক্লিপ"
        status.text = "Preparing video..."
        worker.execute {
            val startedAt = System.currentTimeMillis()
            var made = 0
            var total = 0
            try {
                total = ((endMs - startMs) / 2_000L).toInt()
                check(total > 0) { "Selected range must be at least 2 seconds." }
                for (index in 0 until total) {
                    waitWhilePaused()
                    if (stopped) break
                    val fromMs = startMs + index * 2_000L
                    val toMs = fromMs + 2_000L
                    exportExactClip(uri, fromMs, toMs, index + 1)
                    made++
                    val percent = (made * 100.0 / total).roundToInt()
                    val elapsed = (System.currentTimeMillis() - startedAt) / 1000.0
                    runOnUiThread {
                        progress.progress = percent
                        progressLabel.text = "$percent% • $made / $total ক্লিপ"
                        status.text = "Created: $made\nRemaining: ${total - made}\nElapsed: ${timeText(elapsed)}"
                    }
                }
                runOnUiThread {
                    status.text = when {
                        stopped -> "Stopped. $made clips saved."
                        made == total -> "Complete! $made clips saved to Movies/2SecVideoCutter."
                        else -> "Not completed. $made clips saved."
                    }
                    finishJob()
                }
            } catch (e: Exception) {
                runOnUiThread {
                    status.text = "Error: ${e.message ?: "Unable to process video"}"
                    finishJob()
                }
            }
        }
    }

    private fun exportExactClip(uri: Uri, fromMs: Long, toMs: Long, number: Int) {
        val temp = File.createTempFile("clip_${number}_", ".mp4", cacheDir)
        temp.delete()
        val latch = CountDownLatch(1)
        var exportError: ExportException? = null
        val mediaItem = MediaItem.Builder()
            .setUri(uri)
            .setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(fromMs)
                    .setEndPositionMs(toMs)
                    .build()
            )
            .build()
        val startedLatch = CountDownLatch(1)
        val transformerRef = java.util.concurrent.atomic.AtomicReference<Transformer?>(null)
        var startError: Exception? = null
        try {
            // Media3 Transformer must be created and controlled on the app (main) thread.
            runOnUiThread {
                try {
                    val transformer = Transformer.Builder(this)
                        .setVideoMimeType(MimeTypes.VIDEO_H264)
                        .setAudioMimeType(MimeTypes.AUDIO_AAC)
                        .addListener(object : Transformer.Listener {
                            override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                                latch.countDown()
                            }
                            override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                                exportError = exportException
                                latch.countDown()
                            }
                        })
                        .build()
                    transformerRef.set(transformer)
                    transformer.start(mediaItem, temp.absolutePath)
                } catch (e: Exception) {
                    startError = e
                } finally {
                    startedLatch.countDown()
                }
            }
            check(startedLatch.await(30, TimeUnit.SECONDS)) { "Transformer শুরু হতে সময় শেষ হয়েছে" }
            startError?.let { throw it }
            while (!latch.await(500, TimeUnit.MILLISECONDS)) {
                if (stopped) {
                    runOnUiThread { transformerRef.get()?.cancel() }
                }
            }
            exportError?.let { throw IllegalStateException("Clip $number failed: ${it.message}", it) }
            check(temp.exists() && temp.length() > 0L) { "No output was created for clip $number" }
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, "${baseName}_${number.toString().padStart(5, '0')}.mp4")
                put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
                if (Build.VERSION.SDK_INT >= 29) put(MediaStore.MediaColumns.RELATIVE_PATH, "Movies/2SecVideoCutter")
            }
            val outputUri = contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("Could not create output file on this device")
            try {
                contentResolver.openOutputStream(outputUri, "w")!!.use { out ->
                    FileInputStream(temp).use { input -> input.copyTo(out) }
                }
            } catch (e: Exception) {
                contentResolver.delete(outputUri, null, null)
                throw e
            }
        } finally {
            temp.delete()
        }
    }

    private fun waitWhilePaused() {
        synchronized(pauseLock) {
            while (paused && !stopped) pauseLock.wait()
        }
    }

    private fun pauseCutting() {
        if (!running) return
        paused = true
        pause.isClickable = false
        resume.isClickable = true
        updateControlColors()
        status.text = "Pausing after the current clip..."
    }

    private fun resumeCutting() {
        synchronized(pauseLock) {
            paused = false
            pauseLock.notifyAll()
        }
        pause.isClickable = true
        resume.isClickable = false
        updateControlColors()
    }

    private fun stopCutting() {
        stopped = true
        synchronized(pauseLock) {
            paused = false
            pauseLock.notifyAll()
        }
        stop.isClickable = false
        status.text = "Stopping after the current clip..."
    }

    private fun setBusy(busy: Boolean) {
        choose.isClickable = !busy
        start.isClickable = !busy && videoUri != null
        pause.isClickable = busy && !paused
        resume.isClickable = busy && paused
        stop.isClickable = busy
        updateControlColors()
    }

    private fun updateControlColors() {
        fun paint(button: Button, enabled: Boolean, colors: IntArray) {
            button.background = rounded(
                if (enabled) colors else intArrayOf(Color.rgb(174, 181, 196), Color.rgb(145, 153, 170)),
                6
            )
            button.setTextColor(Color.WHITE)
            button.alpha = 1f
        }
        paint(choose, choose.isClickable, intArrayOf(Color.rgb(17, 158, 184), Color.rgb(20, 119, 190)))
        paint(start, start.isClickable, intArrayOf(Color.rgb(38, 166, 112), Color.rgb(18, 139, 103)))
        paint(pause, pause.isClickable, intArrayOf(Color.rgb(239, 166, 52), Color.rgb(218, 126, 31)))
        paint(resume, resume.isClickable, intArrayOf(Color.rgb(65, 126, 225), Color.rgb(64, 88, 190)))
        paint(stop, stop.isClickable, intArrayOf(Color.rgb(215, 65, 83), Color.rgb(174, 45, 73)))
    }

    private fun finishJob() {
        running = false
        paused = false
        setBusy(false)
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }


    private fun parseTimeMs(value: String): Long {
        val parts = value.trim().split(":")
        require(parts.size == 3) { "Use HH:MM:SS format for trim times." }
        val hours = parts[0].toLongOrNull() ?: error("Invalid start/end time.")
        val minutes = parts[1].toLongOrNull() ?: error("Invalid start/end time.")
        val seconds = parts[2].toLongOrNull() ?: error("Invalid start/end time.")
        require(hours >= 0 && minutes in 0..59 && seconds in 0..59) { "Invalid time. Use HH:MM:SS." }
        return (hours * 3600L + minutes * 60L + seconds) * 1000L
    }

    private fun timeText(seconds: Double): String {
        val value = max(0, seconds.roundToInt())
        val hours = value / 3600
        val minutes = (value % 3600) / 60
        val secs = value % 60
        return if (hours > 0) "%02d:%02d:%02d".format(hours, minutes, secs)
        else "%02d:%02d".format(minutes, secs)
    }

    override fun onDestroy() {
        synchronized(pauseLock) {
            stopped = true
            paused = false
            pauseLock.notifyAll()
        }
        worker.shutdownNow()
        previewPlayerView.player = null
        previewPlayer?.release()
        previewPlayer = null
        super.onDestroy()
    }
}
