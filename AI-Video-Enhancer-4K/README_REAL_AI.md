# AI Video Enhancer 4K — Real AI engine build

This folder contains the build entry point for an Android video-enhancement app
using a real on-device AI inference engine.

## Engine and upstream source

The build uses the Android port of Video2X by peanutandwine, pinned to commit
`3226b39902914002aeba3ea050cab0e4a8b3d8a0`.

- Real-ESRGAN and Real-CUGAN neural upscaling via NCNN/Vulkan
- Anime4K shader-based enhancement
- RIFE AI frame interpolation
- FFmpeg video decode/encode and audio stream handling
- Android foreground processing service with progress and abort controls

The upstream source is fetched at build time by
`.github/workflows/ai-video-enhancer-real-ai.yml`; it is not falsely represented
as code already copied into this directory.

## Build an APK

Open the repository's **Actions** tab and run
**Build AI Video Enhancer 4K (Real AI)**. A push affecting this folder also starts
the workflow. When successful, download the artifact named
`AI-Video-Enhancer-4K-Real-AI-APK`.

The build compiles native libraries and model assets, so it is large and can take
a long time. A failed or incomplete run does not produce an installable APK.

## Device compatibility

The upstream app currently targets 64-bit ARM Android 8.0+ devices with Vulkan
support. Actual performance depends heavily on the phone's GPU, memory, cooling,
and video resolution. Neural enhancement can estimate details rather than recover
information that was never present in the source.

## License

The upstream Video2X Android port is distributed under **GNU AGPL-3.0**.
The build also uses third-party components with their own licenses. The complete
upstream source, license files, and notices are included as a separate workflow
artifact. Any redistribution or modification must comply with applicable licenses,
including AGPL-3.0 source-availability requirements.

Upstream project: https://github.com/peanutandwine/video2x-android
