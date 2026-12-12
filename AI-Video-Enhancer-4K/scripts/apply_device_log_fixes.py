#!/usr/bin/env python3
"""Apply fixes confirmed by Android device logs to the pinned Video2X source."""
from pathlib import Path
import sys

root = Path(sys.argv[1])

# Keep the selected 720p/1080p ceiling, but actually scale small inputs up to it.
ui = root / "app/src/main/java/com/video2x/android/EnhancerScreen.kt"
s = ui.read_text(encoding="utf-8")
old = "val factor = min(boundW.toFloat() / rawW, boundH.toFloat() / rawH).coerceAtMost(1f)"
new = "val factor = min(boundW.toFloat() / rawW, boundH.toFloat() / rawH)"
if old in s:
    s = s.replace(old, new, 1)
elif new not in s:
    raise SystemExit("EnhancerScreen: output-resolution calculation not found")
ui.write_text(s, encoding="utf-8")

# Do not report the AI engine as ready when bundled model extraction failed.
vm = root / "app/src/main/java/com/video2x/android/MainActivity.kt"
s = vm.read_text(encoding="utf-8")
old = """            if (msg != null) prepareMessage = msg

            // 探测 ffmpeg 的 Vulkan 硬件上下文能否创建。失败仅表示要走内置"""
new = """            if (msg != null) prepareMessage = msg
            ready = (msg == null)

            // 探测 ffmpeg 的 Vulkan 硬件上下文能否创建。失败仅表示要走内置"""
if old in s:
    s = s.replace(old, new, 1)
    # Remove the unconditional ready=true at the end of prepare().
    tail = """            ready = true
        }
    }

    fun setInput(uri: Uri?)"""
    if tail not in s:
        raise SystemExit("MainViewModel: expected ready assignment not found")
    s = s.replace(tail, """        }
    }

    fun setInput(uri: Uri?)""", 1)
elif "ready = (msg == null)" not in s:
    raise SystemExit("MainViewModel: model preparation block not found")
vm.write_text(s, encoding="utf-8")

# FFmpeg's image2 muxer treats a literal .png filename as an image sequence unless
# update=1 is passed. The device logs show this warning on every single-image run.
native = root / "app/src/main/cpp/anime4k_jni.cpp"
s = native.read_text(encoding="utf-8")
if '#include <libavutil/dict.h>' not in s:
    s = s.replace('#include <libavutil/imgutils.h>', '#include <libavutil/imgutils.h>\n#include <libavutil/dict.h>', 1)
old = """        if (avformat_write_header(ofmt, nullptr) < 0) break;

        if (avcodec_send_frame(ctx, f) < 0) break;"""
new = """        AVDictionary* mux_opts = nullptr;
        av_dict_set(&mux_opts, "update", "1", 0);
        const int header_ret = avformat_write_header(ofmt, &mux_opts);
        av_dict_free(&mux_opts);
        if (header_ret < 0) break;

        if (avcodec_send_frame(ctx, f) < 0) break;"""
if old in s:
    s = s.replace(old, new, 1)
elif 'av_dict_set(&mux_opts, "update", "1", 0);' not in s:
    raise SystemExit("anime4k_jni: image2 output header not found")
native.write_text(s, encoding="utf-8")

print("Applied 720p/1080p scaling, model-readiness, and single-PNG muxer fixes.")
