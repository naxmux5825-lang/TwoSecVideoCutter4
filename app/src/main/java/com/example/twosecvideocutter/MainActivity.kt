package com.example.twosecvideocutter

import android.app.Activity
import android.content.ContentValues
import android.content.Intent
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.Gravity
import android.view.Window
import android.widget.VideoView
import android.widget.FrameLayout
import android.app.Dialog
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import java.nio.ByteBuffer
import java.util.ArrayDeque
import java.util.concurrent.Executors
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
    private lateinit var preview: VideoView
    private lateinit var start: Button
    private lateinit var pause: Button
    private lateinit var resume: Button
    private lateinit var stop: Button

    @Volatile private var paused = false
    @Volatile private var stopped = false
    @Volatile private var running = false
    private val pauseLock = Object()
    private var videoUri: Uri? = null
    @Volatile private var baseName = "video"

    private val clipDurationUs = 2_000_000L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("video_cutter_state", MODE_PRIVATE)
        val savedUri = prefs.getString("selected_video_uri", null)
        if (savedUri != null) {
            try { videoUri = Uri.parse(savedUri) } catch (_: Exception) { }
        }
        val scroll = ScrollView(this)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(24, 26, 24, 28)
        }
        scroll.addView(root)

        fun label(value: String, size: Float = 16f) = TextView(this).apply {
            text = value
            textSize = size
            gravity = Gravity.CENTER
            setPadding(0, 9, 0, 9)
        }

        root.addView(label("2 Sec Video Cutter", 27f))
        root.addView(label("৩–৪ ঘণ্টার ভিডিওও ২ সেকেন্ডের ক্লিপে ভাগ করুন", 15f))

        choose = Button(this).apply {
            text = "ভিডিও নির্বাচন করুন"
            setOnClickListener {
                val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "video/*"
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
                }
                startActivityForResult(intent, pickerRequest)
            }
        }
        root.addView(choose, fullWidth())
        details = label("এখনো কোনো ভিডিও নির্বাচন করা হয়নি।")
        root.addView(details)
        preview = VideoView(this).apply {
            setOnPreparedListener { player -> player.isLooping = true }
            setOnErrorListener { _, _, _ -> status.text = "এই ভিডিওটি Preview করা যাচ্ছে না।"; true }
            setOnClickListener { if (videoUri != null) showFullScreenPreview() }
        }
        root.addView(preview, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (220 * resources.displayMetrics.density).toInt()))
        root.addView(label("Preview দেখতে ভিডিওতে চাপ দিন।", 12f))
        root.addView(label("প্রতি ক্লিপের দৈর্ঘ্য: ২ সেকেন্ড", 18f))
        root.addView(label("ভিডিওর দৈর্ঘ্য অনুযায়ী ক্লিপের সংখ্যা নিজে হিসাব হবে।", 13f))

        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            visibility = View.GONE
        }
        root.addView(progress, fullWidth())
        progressLabel = label("0%  •  0 / 0 ক্লিপ", 14f)
        root.addView(progressLabel)
        status = label("ভিডিও নির্বাচন করে কাটিং শুরু করুন।", 15f)
        root.addView(status)

        start = Button(this).apply {
            text = "ক্লিপ কাটা শুরু করুন"
            isEnabled = false
            setOnClickListener { beginCutting() }
        }
        pause = Button(this).apply {
            text = "Pause"
            isEnabled = false
            setOnClickListener { pauseCutting() }
        }
        resume = Button(this).apply {
            text = "Resume"
            isEnabled = false
            setOnClickListener { resumeCutting() }
        }
        stop = Button(this).apply {
            text = "Stop"
            isEnabled = false
            setOnClickListener { stopCutting() }
        }
        listOf(start, pause, resume, stop).forEach { root.addView(it, fullWidth()) }
        root.addView(label("গুরুত্বপূর্ণ: কাজ চলার সময় অ্যাপটি খোলা রাখুন। ফোনের স্টোরেজে পর্যাপ্ত জায়গা থাকতে হবে।", 13f))
        setContentView(scroll)
        videoUri?.let { restoreSelectedVideo(it) }
    }

    private fun fullWidth() = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.WRAP_CONTENT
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
        getSharedPreferences("video_cutter_state", MODE_PRIVATE).edit().putString("selected_video_uri", uri.toString()).apply()
        baseName = displayName(uri).substringBeforeLast('.', "video").ifBlank { "video" }
        updateVideoInfo()
        preview.setVideoURI(uri)
        preview.start()
        start.isEnabled = true
    }

    private fun restoreSelectedVideo(uri: Uri) {
        try {
            contentResolver.openAssetFileDescriptor(uri, "r")?.close()
            updateVideoInfo()
            preview.setVideoURI(uri)
            preview.start()
            start.isEnabled = true
        } catch (_: Exception) {
            getSharedPreferences("video_cutter_state", MODE_PRIVATE).edit().remove("selected_video_uri").apply()
            videoUri = null
            details.text = "আগের ভিডিওটি পাওয়া যায়নি। আবার নির্বাচন করুন।"
        }
    }

    private fun showFullScreenPreview() {
        val uri = videoUri ?: return
        val dialog = Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        val fullVideo = VideoView(this)
        val close = Button(this).apply {
            text = "বন্ধ করুন"
            setOnClickListener { dialog.dismiss() }
        }
        val frame = FrameLayout(this)
        frame.addView(fullVideo, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        val closeParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.END)
        frame.addView(close, closeParams)
        dialog.setContentView(frame)
        fullVideo.setVideoURI(uri)
        fullVideo.setOnPreparedListener { it.isLooping = true; fullVideo.start() }
        dialog.show()
        dialog.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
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
            if (duration <= 0L) {
                status.text = "ভিডিওর দৈর্ঘ্য পড়া যায়নি। অন্য ভিডিও নির্বাচন করুন।"
                return
            }
            val total = ((duration + clipDurationUs - 1) / clipDurationUs).toInt()
            details.text = "ভিডিও: ${displayName(uri)}\nদৈর্ঘ্য: ${timeText(duration / 1_000_000.0)}\nতৈরি হবে: $total টি ২-সেকেন্ড ক্লিপ"
            status.text = "প্রস্তুত। শুরু করলে প্রথম কয়েকটি ক্লিপের পর আনুমানিক সময় দেখাবে।"
        } catch (error: Exception) {
            status.text = "ভিডিও পড়তে সমস্যা হয়েছে: ${error.message ?: "অজানা সমস্যা"}"
        }
    }

    private fun beginCutting() {
        val uri = videoUri ?: return
        if (running) return
        paused = false
        stopped = false
        running = true
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setBusy(true)
        progress.visibility = View.VISIBLE
        progress.progress = 0
        progressLabel.text = "0%  •  0 ক্লিপ"
        status.text = "ভিডিও বিশ্লেষণ করা হচ্ছে…"

        worker.execute {
            val startedAt = System.currentTimeMillis()
            val recentClipTimes = ArrayDeque<Long>()
            var made = 0
            var total = 0
            try {
                val duration = durationUs(uri)
                total = ((duration + clipDurationUs - 1) / clipDurationUs).toInt()
                check(total > 0) { "ভিডিওর দৈর্ঘ্য পাওয়া যায়নি" }

                for (index in 0 until total) {
                    waitWhilePaused()
                    if (stopped) break
                    val clipStartedAt = System.currentTimeMillis()
                    val from = index * clipDurationUs
                    val to = minOf(from + clipDurationUs, duration)
                    val completed = exportClip(uri, from, to, index + 1)
                    if (!completed) break
                    made++
                    val clipMillis = (System.currentTimeMillis() - clipStartedAt).coerceAtLeast(1L)
                    recentClipTimes.addLast(clipMillis)
                    while (recentClipTimes.size > 8) recentClipTimes.removeFirst()

                    val percent = (made * 100.0 / total).roundToInt().coerceIn(0, 100)
                    val elapsed = System.currentTimeMillis() - startedAt
                    val averageRecent = recentClipTimes.average()
                    val remainingMillis = averageRecent * (total - made)
                    val overallAverage = if (made > 0) elapsed.toDouble() / made else 0.0
                    val eta = if (made >= 1) remainingMillis else overallAverage * (total - made)

                    runOnUiThread {
                        progress.progress = percent
                        progressLabel.text = "$percent%  •  $made / $total ক্লিপ"
                        val etaText = if (made > 0) timeText(eta / 1000.0) else "হিসাব হচ্ছে…"
                        status.text = "তৈরি হয়েছে: $made টি\nবাকি: ${total - made} টি\nএখন পর্যন্ত সময়: ${timeText(elapsed / 1000.0)}\nআনুমানিক বাকি সময়: $etaText\n(ফোনের গতির কারণে সময় পরিবর্তিত হতে পারে)"
                    }
                }

                runOnUiThread {
                    when {
                        stopped -> status.text = "Stop করা হয়েছে। $made টি সম্পূর্ণ ক্লিপ সেভ হয়েছে।"
                        made == total -> {
                            progress.progress = 100
                            progressLabel.text = "100%  •  $made / $total ক্লিপ"
                            status.text = "সম্পন্ন! $made টি ক্লিপ Movies/2SecVideoCutter ফোল্ডারে সেভ হয়েছে।\nমোট সময়: ${timeText((System.currentTimeMillis() - startedAt) / 1000.0)}"
                        }
                        else -> status.text = "কাজ থেমেছে। $made টি সম্পূর্ণ ক্লিপ সেভ হয়েছে।"
                    }
                    finishJob()
                }
            } catch (error: Exception) {
                runOnUiThread {
                    status.text = "সমস্যা: ${error.message ?: "ভিডিও প্রসেস করা যায়নি"}\nআগে তৈরি হওয়া সম্পূর্ণ ক্লিপগুলো সেভ থাকবে।"
                    finishJob()
                }
            }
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
        pause.isEnabled = false
        resume.isEnabled = true
        status.text = "Pause করা হয়েছে। Resume চাপলে আবার চলবে।"
    }

    private fun resumeCutting() {
        if (!running) return
        synchronized(pauseLock) {
            paused = false
            pauseLock.notifyAll()
        }
        pause.isEnabled = true
        resume.isEnabled = false
    }

    private fun stopCutting() {
        if (!running) return
        stopped = true
        synchronized(pauseLock) {
            paused = false
            pauseLock.notifyAll()
        }
        stop.isEnabled = false
        status.text = "Stop করা হচ্ছে… অসম্পূর্ণ ক্লিপ বাদ দিয়ে থামবে।"
    }

    private fun setBusy(busy: Boolean) {
        choose.isEnabled = !busy
        start.isEnabled = !busy && videoUri != null
        pause.isEnabled = busy
        resume.isEnabled = false
        stop.isEnabled = busy
    }

    private fun finishJob() {
        running = false
        paused = false
        setBusy(false)
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    /** Returns false when the user stops; incomplete output is deleted. */
    private fun exportClip(uri: Uri, fromUs: Long, toUs: Long, number: Int): Boolean {
        val extractor = MediaExtractor()
        var outputUri: Uri? = null
        var pfd: android.os.ParcelFileDescriptor? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        var cancelled = false
        try {
            extractor.setDataSource(this, uri, null)
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, "${baseName}_${number.toString().padStart(5, '0')}.mp4")
                put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
                if (Build.VERSION.SDK_INT >= 29) put(MediaStore.MediaColumns.RELATIVE_PATH, "Movies/2SecVideoCutter")
            }
            outputUri = contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("আউটপুট ফাইল তৈরি করা যায়নি")
            pfd = contentResolver.openFileDescriptor(outputUri, "w") ?: error("আউটপুট ফাইল খোলা যায়নি")
            muxer = MediaMuxer(pfd.fileDescriptor, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

            val trackMap = mutableMapOf<Int, Int>()
            var orientationHint: Int? = null
            for (track in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(track)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("video/")) {
                    if (format.containsKey(MediaFormat.KEY_ROTATION)) {
                        orientationHint = try { format.getInteger(MediaFormat.KEY_ROTATION) } catch (_: Exception) { null }
                    }
                }
                if (mime.startsWith("video/") || mime.startsWith("audio/")) {
                    trackMap[track] = muxer.addTrack(format)
                    extractor.selectTrack(track)
                }
            }
            orientationHint?.let { muxer.setOrientationHint(it) }
            check(trackMap.isNotEmpty()) { "ভিডিও/অডিও ট্র্যাক পাওয়া যায়নি" }
            muxer.start()
            muxerStarted = true

            // Seeking to the previous sync frame avoids starting a compressed video stream mid-GOP.
            extractor.seekTo(fromUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            val firstPtsByTrack = mutableMapOf<Int, Long>()
            val buffer = ByteBuffer.allocate(16 * 1024 * 1024)
            val info = MediaCodec.BufferInfo()

            while (true) {
                waitWhilePaused()
                if (stopped) {
                    cancelled = true
                    break
                }
                val track = extractor.sampleTrackIndex
                if (track < 0) break
                val pts = extractor.sampleTime
                if (pts >= toUs) break
                if (trackMap.containsKey(track)) {
                    buffer.clear()
                    val size = extractor.readSampleData(buffer, 0)
                    if (size < 0) break
                    val firstPts = firstPtsByTrack.getOrPut(track) { pts }
                    info.set(0, size, max(0L, pts - firstPts), extractor.sampleFlags)
                    muxer.writeSampleData(trackMap[track]!!, buffer, info)
                }
                if (!extractor.advance()) break
            }
            muxer.stop()
            muxerStarted = false
            if (cancelled) {
                outputUri?.let { contentResolver.delete(it, null, null) }
                return false
            }
            return true
        } catch (error: Exception) {
            outputUri?.let { try { contentResolver.delete(it, null, null) } catch (_: Exception) { } }
            throw error
        } finally {
            if (muxerStarted) try { muxer?.stop() } catch (_: Exception) { }
            try { muxer?.release() } catch (_: Exception) { }
            try { pfd?.close() } catch (_: Exception) { }
            extractor.release()
        }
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
        super.onDestroy()
    }
}
