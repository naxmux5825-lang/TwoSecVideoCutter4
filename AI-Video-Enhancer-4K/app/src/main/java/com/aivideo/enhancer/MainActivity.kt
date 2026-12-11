package com.aivideo.enhancer

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

private enum class AppLanguage { BN, EN }

private data class AppText(
    val language: String,
    val notSelected: String,
    val selected: String,
    val subtitle: String,
    val stepVideo: String,
    val chooseVideo: String,
    val stepQuality: String,
    val stepAi: String,
    val aiDescription: String,
    val processingMode: String,
    val enhance: String,
    val pause: String,
    val resume: String,
    val stop: String,
    val chooseFirst: String,
    val prototypeStatus: String,
    val pauseStatus: String,
    val resumeStatus: String,
    val stopStatus: String,
    val prototypeNote: String,
    val languageLabel: String
)

private fun strings(language: AppLanguage) = if (language == AppLanguage.BN) AppText(
    language = "বাংলা", notSelected = "কোনো ভিডিও নির্বাচন করা হয়নি",
    selected = "ভিডিও নির্বাচিত", subtitle = "AI দিয়ে ভিডিওর ডিটেইল ও রেজুলেশন উন্নত করার অ্যাপ",
    stepVideo = "১. ভিডিও নির্বাচন", chooseVideo = "ভিডিও নির্বাচন করুন",
    stepQuality = "২. আউটপুট কোয়ালিটি", stepAi = "৩. AI Enhancement",
    aiDescription = "Real-ESRGAN মডেল, Denoise এবং ভিডিও রি-এনকোডিং ইঞ্জিন সংযুক্তির কাজ চলমান।",
    processingMode = "প্রসেসিং মোড: Hybrid (ফোন + ঐচ্ছিক ক্লাউড)",
    enhance = "ভিডিও উন্নত করুন", pause = "বিরতি", resume = "আবার শুরু", stop = "বন্ধ",
    chooseFirst = "প্রথমে একটি ভিডিও নির্বাচন করুন।",
    prototypeStatus = "এই প্রোটোটাইপ সংস্করণে AI প্রসেসিং ইঞ্জিন এখনো সক্রিয় নয়।",
    pauseStatus = "AI প্রসেসিং চালু হলে বিরতি সুবিধা কাজ করবে।",
    resumeStatus = "AI প্রসেসিং চালু হলে আবার শুরু সুবিধা কাজ করবে।",
    stopStatus = "AI প্রসেসিং চালু হলে বন্ধ সুবিধা কাজ করবে।",
    prototypeNote = "প্রোটোটাইপ সংস্করণ 0.1.0 — AI ভিডিও প্রসেসিং এখনো সম্পূর্ণ নয়।",
    languageLabel = "ভাষা"
) else AppText(
    language = "English", notSelected = "No video selected",
    selected = "Video selected", subtitle = "Improve video detail and resolution with AI",
    stepVideo = "1. Select video", chooseVideo = "Choose video",
    stepQuality = "2. Output quality", stepAi = "3. AI Enhancement",
    aiDescription = "Real-ESRGAN model, denoising and video re-encoding integration is in progress.",
    processingMode = "Processing mode: Hybrid (device + optional cloud)",
    enhance = "Enhance Video", pause = "Pause", resume = "Resume", stop = "Stop",
    chooseFirst = "Please select a video first.",
    prototypeStatus = "The AI processing engine is not active in this prototype build yet.",
    pauseStatus = "Pause will work when AI processing is integrated.",
    resumeStatus = "Resume will work when AI processing is integrated.",
    stopStatus = "Stop will work when AI processing is integrated.",
    prototypeNote = "Prototype version 0.1.0 — AI video processing is not complete yet.",
    languageLabel = "Language"
)

class MainActivity : ComponentActivity() {
    private var selectedName by mutableStateOf("")
    private var appLanguage by mutableStateOf(AppLanguage.BN)

    private val videoPicker = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            contentResolver.takePersistableUriPermission(
                uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
            selectedName = uri.lastPathSegment ?: strings(appLanguage).selected
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("app_settings", MODE_PRIVATE)
        appLanguage = if (prefs.getString("language", "bn") == "en") AppLanguage.EN else AppLanguage.BN
        setContent {
            MaterialTheme {
                EnhancerHome(
                    selectedName = selectedName,
                    language = appLanguage,
                    onLanguageChange = { next ->
                        appLanguage = next
                        prefs.edit().putString("language", if (next == AppLanguage.BN) "bn" else "en").apply()
                    },
                    onPick = { videoPicker.launch(arrayOf("video/*")) }
                )
            }
        }
    }
}

@Composable
private fun EnhancerHome(
    selectedName: String,
    language: AppLanguage,
    onLanguageChange: (AppLanguage) -> Unit,
    onPick: () -> Unit
) {
    var resolution by remember { mutableStateOf("1080p Full HD") }
    var status by remember { mutableStateOf("") }
    var languageMenu by remember { mutableStateOf(false) }
    val t = strings(language)
    val resolutions = listOf("720p HD", "1080p Full HD", "2K", "4K")

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("AI Video Enhancer 4K", style = MaterialTheme.typography.headlineSmall)
            Box {
                OutlinedButton(onClick = { languageMenu = true }) { Text(t.language) }
                DropdownMenu(expanded = languageMenu, onDismissRequest = { languageMenu = false }) {
                    DropdownMenuItem(text = { Text("বাংলা") }, onClick = {
                        onLanguageChange(AppLanguage.BN); languageMenu = false
                    })
                    DropdownMenuItem(text = { Text("English") }, onClick = {
                        onLanguageChange(AppLanguage.EN); languageMenu = false
                    })
                }
            }
        }
        Text(t.subtitle)
        Card {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(t.stepVideo, style = MaterialTheme.typography.titleMedium)
                Text(selectedName.ifBlank { t.notSelected })
                Button(onClick = onPick, modifier = Modifier.fillMaxWidth()) { Text(t.chooseVideo) }
            }
        }
        Card {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(t.stepQuality, style = MaterialTheme.typography.titleMedium)
                resolutions.forEach { item ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = resolution == item, onClick = { resolution = item })
                        Text(item)
                    }
                }
            }
        }
        Card {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(t.stepAi, style = MaterialTheme.typography.titleMedium)
                Text(t.aiDescription)
                Text(t.processingMode)
            }
        }
        Button(onClick = {
            status = if (selectedName.isBlank()) t.chooseFirst else t.prototypeStatus
        }, modifier = Modifier.fillMaxWidth()) { Text(t.enhance) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { status = t.pauseStatus }) { Text(t.pause) }
            OutlinedButton(onClick = { status = t.resumeStatus }) { Text(t.resume) }
            OutlinedButton(onClick = { status = t.stopStatus }) { Text(t.stop) }
        }
        Text(status, style = MaterialTheme.typography.bodyMedium)
        Text(t.prototypeNote, style = MaterialTheme.typography.bodySmall)
    }
}
