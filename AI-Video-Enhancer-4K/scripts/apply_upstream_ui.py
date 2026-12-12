#!/usr/bin/env python3
from pathlib import Path
import sys
root = Path(sys.argv[1])
main = root / "app/src/main/java/com/video2x/android/MainActivity.kt"
source = main.read_text(encoding="utf-8")
old = "                    MainScreen()"
if old not in source: raise SystemExit("MainScreen entry point not found")
main.write_text(source.replace(old, "                    EnhancerScreen()", 1), encoding="utf-8")
screen = root / "app/src/main/java/com/video2x/android/EnhancerScreen.kt"
screen.write_text(r'''package com.video2x.android
import android.media.MediaMetadataRetriever
import android.graphics.BitmapFactory
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlin.math.min

@Composable
fun EnhancerScreen(vm: MainViewModel = viewModel()) {
    val context = LocalContext.current
    val process by vm.status.collectAsState()
    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    var selectedName by remember { mutableStateOf("") }
    var resolution by remember { mutableStateOf(1080) }
    var english by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) { }
            selectedUri = uri
            selectedName = FileBridge.displayName(context, uri) ?: "media"
            vm.setInput(uri)
            message = ""
        }
    }
    val title = if (english) "AI Video Enhancer" else "AI ভিডিও এনহ্যান্সার"
    val choose = if (english) "Choose photo or video" else "ছবি অথবা ভিডিও নির্বাচন"
    val enhance = if (english) "Enhance photo / video" else "ছবি / ভিডিও HD করুন"
    val wait = if (english) "Preparing AI engine…" else "AI ইঞ্জিন প্রস্তুত হচ্ছে…"
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text(title, style = MaterialTheme.typography.headlineSmall)
            OutlinedButton(onClick = { english = !english }) { Text(if (english) "বাংলা" else "English") }
        }
        Text(if (english) "AI enhancement for photos and videos." else "AI দিয়ে ছবি ও ভিডিওর মান উন্নত করুন।")
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(if (english) "1. Choose photo or video" else "১. ছবি অথবা ভিডিও নির্বাচন", style = MaterialTheme.typography.titleMedium)
                Text(selectedName.ifBlank { if (english) "No media selected" else "কোনো ছবি বা ভিডিও নির্বাচন করা হয়নি" })
                Button(onClick = { picker.launch(arrayOf("video/*", "image/*")) }, modifier = Modifier.fillMaxWidth()) { Text(choose) }
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (english) "2. Output resolution" else "২. আউটপুট রেজুলেশন", style = MaterialTheme.typography.titleMedium)
                Row(verticalAlignment = Alignment.CenterVertically) { RadioButton(selected = resolution == 720, onClick = { resolution = 720 }); Text("720p HD") }
                Row(verticalAlignment = Alignment.CenterVertically) { RadioButton(selected = resolution == 1080, onClick = { resolution = 1080 }); Text("1080p Full HD") }
            }
        }
        Text(if (vm.ready) if (english) "AI engine ready" else "AI ইঞ্জিন প্রস্তুত" else vm.prepareMessage.ifBlank { wait })
        if (!vm.ready) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (!vm.permGranted) {
            Text(if (english) "Allow file access to save results." else "ফলাফল সংরক্ষণ করতে ফাইল অ্যাক্সেস অনুমতি দিন।", color = MaterialTheme.colorScheme.error)
            OutlinedButton(onClick = { FileBridge.permissionIntent(context)?.let { context.startActivity(it) } }) { Text(if (english) "Grant access" else "অনুমতি দিন") }
        }
        Button(onClick = {
            val uri = selectedUri
            if (uri == null) message = if (english) "Choose a photo or video first." else "আগে একটি ছবি অথবা ভিডিও নির্বাচন করুন।"
            else if (!vm.ready) message = wait
            else if (!vm.permGranted) message = if (english) "Grant file access first." else "আগে ফাইল অ্যাক্সেস অনুমতি দিন।"
            else try {
                val rawW: Int
                val rawH: Int
                if (vm.isImageInput) {
                    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    context.contentResolver.openInputStream(uri)?.use {
                        BitmapFactory.decodeStream(it, null, options)
                    }
                    rawW = options.outWidth.takeIf { it > 0 } ?: 1920
                    rawH = options.outHeight.takeIf { it > 0 } ?: 1080
                } else {
                    val retriever = MediaMetadataRetriever()
                    retriever.setDataSource(context, uri)
                    rawW = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 1920
                    rawH = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 1080
                    retriever.release()
                }
                val boundW = if (resolution == 1080) 1920 else 1280
                val boundH = if (resolution == 1080) 1080 else 720
                val factor = min(boundW.toFloat() / rawW, boundH.toFloat() / rawH).coerceAtMost(1f)
                vm.algo = Algo.ANIME4K
                vm.outWidth = (((rawW * factor).toInt() / 2) * 2).toString()
                vm.outHeight = (((rawH * factor).toInt() / 2) * 2).toString()
                vm.anime4kScale = 1
                vm.start(vm.outputPathFor(selectedName))
                message = if (english) "Processing started. Output folder: /storage/emulated/0/Video2x" else "প্রসেসিং শুরু হয়েছে। আউটপুট: /storage/emulated/0/Video2x"
            } catch (t: Throwable) { message = t.message ?: (if (english) "Could not start processing." else "প্রসেসিং শুরু করা যায়নি।") }
        }, enabled = vm.ready && !process.running, modifier = Modifier.fillMaxWidth()) { Text(enhance) }
        if (process.running) {
            LinearProgressIndicator(progress = process.progress.coerceIn(0f, 1f), modifier = Modifier.fillMaxWidth())
            Text(process.message)
            Text("\${(process.progress * 100).toInt()}%")
            OutlinedButton(onClick = { vm.abort() }, modifier = Modifier.fillMaxWidth()) { Text(if (english) "Stop" else "বন্ধ করুন") }
        } else if (process.done) Text(process.message)
        OutlinedButton(onClick = { message = if (english) "Pause/Resume are not supported by this engine build yet." else "এই ইঞ্জিন সংস্করণে বিরতি/আবার শুরু সুবিধা এখনো নেই।" }, enabled = false, modifier = Modifier.fillMaxWidth()) {
            Text(if (english) "Pause / Resume unavailable" else "বিরতি / আবার শুরু (এখনো নেই)")
        }
        if (message.isNotBlank()) Text(message, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(8.dp))
        Text(if (english) "Anime4K Vulkan processing. Output is fitted within the selected 720p/1080p bounds." else "Anime4K Vulkan প্রসেসিং। আউটপুট নির্বাচিত 720p/1080p সীমার মধ্যে রাখা হয়।", style = MaterialTheme.typography.bodySmall)
    }
}
''', encoding="utf-8")
print("Patched app entry point and added bilingual AI screen.")
