# AI Video Enhancer 4K — প্রাথমিক Android প্রজেক্ট

এটি একটি **প্রোটোটাইপ/প্রথম ধাপ**। বর্তমান সংস্করণে ভিডিও বাছাই ও UI আছে; AI inference, ফ্রেম প্রসেসিং, অডিওসহ export এবং বাস্তব Pause/Resume/Stop এখনো সংযুক্ত নয়। এটিকে সম্পূর্ণ AI enhancer বা তৈরি APK বলা হচ্ছে না।

## ফোল্ডার
- `app/` — Android অ্যাপের সোর্স কোড
- `app/src/main/java/` — Kotlin অ্যাপ কোড
- `README_BN.md` — এই নির্দেশনা

## পরবর্তী বাস্তব উন্নয়ন
1. Android NDK দিয়ে ARM64 নেটিভ NCNN/Vulkan বা CPU inference সংযুক্ত করা।
2. উপযুক্ত Real-ESRGAN model format ও model license/notice যুক্ত করা।
3. Android MediaExtractor/MediaCodec/MediaMuxer দিয়ে frame pipeline ও audio passthrough করা।
4. WorkManager/foreground service-এ resumable job, progress, pause/cancel।
5. ঐচ্ছিক cloud endpoint — কেবল সত্যিকারের বিনামূল্যের সীমা ও গোপনীয়তা যাচাই করে; কোনো API key অ্যাপে hard-code নয়।

## APK build
এই repository-র Actions ট্যাবে **AI Video Enhancer APK** workflow চালানো যাবে। সফল হলে Artifacts থেকে `AI-Video-Enhancer-4K-debug` নামের artifact পাওয়া যাবে।

**গুরুত্বপূর্ণ:** প্রথম build শুধুই UI prototype; এটি এখনো ভিডিওর AI কোয়ালিটি বাড়ায় না। Debug APK পরীক্ষা করার জন্য, Play Store release-এর জন্য নয়।
