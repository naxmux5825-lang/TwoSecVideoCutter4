#!/usr/bin/env python3
"""Add selectable fast Anime4K and quality Real-ESRGAN modes to the generated UI."""
from pathlib import Path
import sys

screen = Path(sys.argv[1]) / "app/src/main/java/com/video2x/android/EnhancerScreen.kt"
s = screen.read_text(encoding="utf-8")

s = s.replace(
    '    var resolution by remember { mutableStateOf(1080) }',
    '    var resolution by remember { mutableStateOf(1080) }\n    var qualityMode by remember { mutableStateOf(false) }',
    1,
)
needle = '''        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (english) "2. Output resolution" else "২. আউটপুট রেজুলেশন", style = MaterialTheme.typography.titleMedium)'''
replacement = '''        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (english) "2. Processing mode" else "২. প্রসেসিং মোড", style = MaterialTheme.typography.titleMedium)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = !qualityMode, onClick = { qualityMode = false })
                    Column {
                        Text(if (english) "Fast mode (GPU)" else "দ্রুত মোড (GPU)")
                        Text(if (english) "Anime4K; faster, best for animation and clean sources." else "Anime4K; দ্রুত, অ্যানিমেশন ও পরিষ্কার ভিডিওতে ভালো।", style = MaterialTheme.typography.bodySmall)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = qualityMode, onClick = { qualityMode = true })
                    Column {
                        Text(if (english) "AI quality mode" else "AI ভালো কোয়ালিটি মোড")
                        Text(if (english) "Real-ESRGAN; slower, aims for stronger detail recovery." else "Real-ESRGAN; ধীর, ডিটেইল উন্নত করার চেষ্টা করে।", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (english) "3. Output resolution" else "৩. আউটপুট রেজুলেশন", style = MaterialTheme.typography.titleMedium)'''
if needle not in s:
    raise SystemExit("Could not find resolution card insertion point")
s = s.replace(needle, replacement, 1)
s = s.replace(
    '                vm.algo = Algo.ANIME4K\n                vm.outWidth',
    '                vm.algo = if (qualityMode) Algo.REALESRGAN else Algo.ANIME4K\n                if (qualityMode) vm.esrganScale = 2\n                vm.outWidth',
    1,
)
s = s.replace(
    'Anime4K Vulkan processing. Output is fitted within the selected 720p/1080p bounds.',
    'Fast mode uses Anime4K Vulkan; AI quality mode uses Real-ESRGAN. Output is fitted within the selected 720p/1080p bounds.',
    1,
).replace(
    'Anime4K Vulkan প্রসেসিং। আউটপুট নির্বাচিত 720p/1080p সীমার মধ্যে রাখা হয়।',
    'দ্রুত মোডে Anime4K Vulkan এবং ভালো কোয়ালিটি মোডে Real-ESRGAN ব্যবহৃত হয়। আউটপুট নির্বাচিত 720p/1080p সীমার মধ্যে রাখা হয়।',
    1,
)
screen.write_text(s, encoding="utf-8")
print("Added Fast GPU and Real-ESRGAN quality mode selection.")
