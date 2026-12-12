#!/usr/bin/env python3
"""Patch upstream Video2X to download the model bundle once, then work offline."""
from pathlib import Path
import sys

root = Path(sys.argv[1])
sha256 = sys.argv[2].strip().lower()
if len(sha256) != 64 or any(c not in "0123456789abcdef" for c in sha256):
    raise SystemExit("Expected a valid SHA-256 for the model bundle")

path = root / "app/src/main/java/com/video2x/android/ModelAssets.kt"
source = r'''package com.video2x.android

import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.zip.ZipInputStream

/** Download the model bundle once, verify it, then use it offline. */
object ModelAssets {
    private const val VERSION = "ai-models-v1"
    private const val MODEL_URL =
        "https://github.com/naxmux5825-lang/TwoSecVideoCutter4/releases/download/ai-models-v1/models.zip"
    private const val EXPECTED_SHA256 = "__MODEL_SHA256__"

    fun modelsDir(context: Context): File = File(context.filesDir, "models")

    fun hasBundledModels(context: Context): Boolean {
        val marker = File(modelsDir(context), ".version")
        return marker.isFile && runCatching { marker.readText().trim() == VERSION }.getOrDefault(false)
    }

    /** Must be called from an IO/background thread. */
    fun ensureExtracted(context: Context): File {
        val dest = modelsDir(context)
        if (hasBundledModels(context)) return dest
        val archive = File(context.cacheDir, "models-$VERSION.zip")
        val staging = File(context.filesDir, "models-staging")
        archive.delete()
        staging.deleteRecursively()
        try {
            downloadAndVerify(archive)
            staging.mkdirs()
            extractSafely(archive, staging)
            if (!File(staging, "realesrgan").isDirectory ||
                !File(staging, "libplacebo").isDirectory) {
                throw IllegalStateException("Model archive is incomplete")
            }
            File(staging, ".version").writeText(VERSION)
            dest.deleteRecursively()
            if (!staging.renameTo(dest)) {
                throw IllegalStateException("Could not install downloaded AI models")
            }
            return dest
        } catch (t: Throwable) {
            staging.deleteRecursively()
            throw IllegalStateException(
                "AI model download failed. Connect to Wi-Fi and retry. Details: \${t.message}", t
            )
        } finally {
            archive.delete()
        }
    }

    private fun downloadAndVerify(target: File) {
        val connection = (URL(MODEL_URL).openConnection() as HttpURLConnection).apply {
            connectTimeout = 20000
            readTimeout = 60000
            instanceFollowRedirects = true
            requestMethod = "GET"
        }
        try {
            val code = connection.responseCode
            if (code !in 200..299) throw IllegalStateException("HTTP $code")
            connection.inputStream.use { input ->
                target.outputStream().buffered().use { output -> input.copyTo(output, 1 shl 16) }
            }
        } finally {
            connection.disconnect()
        }
        val digest = MessageDigest.getInstance("SHA-256")
        target.inputStream().buffered().use { input ->
            val buffer = ByteArray(1 shl 16)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        val actual = digest.digest().joinToString("") { "%02x".format(it) }
        if (!actual.equals(EXPECTED_SHA256, ignoreCase = true)) {
            target.delete()
            throw IllegalStateException("Model archive checksum mismatch")
        }
    }

    private fun extractSafely(archive: File, destination: File) {
        val root = destination.canonicalFile
        ZipInputStream(archive.inputStream().buffered()).use { zip ->
            val buffer = ByteArray(1 shl 16)
            while (true) {
                val entry = zip.nextEntry ?: break
                try {
                    val name = entry.name.replace('\\', '/')
                    if (name.startsWith("/") || name.split('/').any { it == ".." }) {
                        throw IllegalStateException("Unsafe path in model archive")
                    }
                    val output = File(destination, name).canonicalFile
                    if (!output.toPath().startsWith(root.toPath())) {
                        throw IllegalStateException("Unsafe model archive entry")
                    }
                    if (entry.isDirectory) output.mkdirs() else {
                        output.parentFile?.mkdirs()
                        output.outputStream().buffered().use { out ->
                            while (true) {
                                val count = zip.read(buffer)
                                if (count < 0) break
                                out.write(buffer, 0, count)
                            }
                        }
                    }
                } finally {
                    zip.closeEntry()
                }
            }
        }
    }
}
'''
path.write_text(source.replace("__MODEL_SHA256__", sha256), encoding="utf-8")

main = root / "app/src/main/java/com/video2x/android/MainActivity.kt"
text = main.read_text(encoding="utf-8")
guard = """                    if (!ModelAssets.hasBundledModels(ctx)) {
                        return@withContext "未在 assets/models 中找到模型；请将模型放入 filesDir/models 后重启"
                    }
"""
if guard not in text:
    raise SystemExit("Could not find old bundled-model guard")
text = text.replace(guard, "", 1)
old = "            ready = true"
if old not in text:
    raise SystemExit("Could not find model preparation ready flag")
main.write_text(text.replace(old, "            ready = msg == null", 1), encoding="utf-8")
print("Installed first-launch model downloader and prevented ready state on download failure.")
