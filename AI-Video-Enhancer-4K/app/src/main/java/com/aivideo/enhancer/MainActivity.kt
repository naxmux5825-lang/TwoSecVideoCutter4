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
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    private var selectedVideo by mutableStateOf<Uri?>(null)
    private var selectedName by mutableStateOf("কোনো ভিডিও নির্বাচন করা হয়নি")

    private val videoPicker = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            contentResolver.takePersistableUriPermission(
                uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
            selectedVideo = uri
            selectedName = uri.lastPathSegment ?: "ভিডিও নির্বাচিত"
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                EnhancerHome(
                    selectedName = selectedName,
                    onPick = { videoPicker.launch(arrayOf("video/*")) }
                )
            }
        }
    }
}

@Composable
private fun EnhancerHome(selectedName: String, onPick: () -> Unit) {
    var resolution by remember { mutableStateOf("1080p Full HD") }
    var status by remember { mutableStateOf("ভিডিও নির্বাচন করে সেটিংস ঠিক করুন।") }
    var processing by remember { mutableStateOf(false) }

    val resolutions = listOf("720p HD", "1080p Full HD", "2K", "4K")
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("AI Video Enhancer 4K", style = MaterialTheme.typography.headlineMedium)
        Text("AI দিয়ে ভিডিওর ডিটেইল ও রেজুলেশন উন্নত করার অ্যাপ")
        Card {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("১. ভিডিও নির্বাচন", style = MaterialTheme.typography.titleMedium)
                Text(selectedName)
                Button(onClick = onPick, modifier = Modifier.fillMaxWidth()) {
                    Text("ভিডিও নির্বাচন করুন")
                }
            }
        }
        Card {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("২. আউটপুট কোয়ালিটি", style = MaterialTheme.typography.titleMedium)
                resolutions.forEach { item ->
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        RadioButton(selected = resolution == item, onClick = { resolution = item })
                        Text(item)
                    }
                }
            }
        }
        Card {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("৩. AI Enhancement", style = MaterialTheme.typography.titleMedium)
                Text("পরবর্তী ধাপে Real-ESRGAN মডেল, Denoise এবং ভিডিও রি-এনকোডিং যুক্ত হবে।")
                Text("প্রসেসিং মোড: Hybrid (ফোন + ঐচ্ছিক ফ্রি ক্লাউড)")
            }
        }
        Button(
            onClick = {
                status = "প্রাথমিক সংস্করণ: AI প্রসেসিং ইঞ্জিন এখনো সংযুক্ত হয়নি।"
                processing = false
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Enhance Video") }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { status = "Pause সুবিধা AI ইঞ্জিন সংযুক্ত হলে চালু হবে।" }) { Text("Pause") }
            OutlinedButton(onClick = { status = "Resume সুবিধা AI ইঞ্জিন সংযুক্ত হলে চালু হবে।" }) { Text("Resume") }
            OutlinedButton(onClick = { status = "Stop সুবিধা AI ইঞ্জিন সংযুক্ত হলে চালু হবে।" }) { Text("Stop") }
        }
        LinearProgressIndicator(progress = { if (processing) 0.1f else 0f }, modifier = Modifier.fillMaxWidth())
        Text(status, style = MaterialTheme.typography.bodyMedium)
        Text(
            "প্রোটোটাইপ সংস্করণ 0.1.0 — এটি এখনো ভিডিওর AI কোয়ালিটি বাড়ায় না।",
            style = MaterialTheme.typography.bodySmall
        )
    }
}
