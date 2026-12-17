package com.brand.gamerec.recorder.trim

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.media.MediaMetadataRetriever
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import kotlin.math.roundToInt

/**
 * Pure Kotlin animated GIF89a exporter for short gameplay highlight clips.
 * Extracts frames over [startMs, endMs], downscales to [targetMaxWidth], quantizes to a 256-color
 * RGB332-ish palette, and writes LZW-compressed GIF blocks.
 */
object AnimatedGifExporter {

    private const val FRAME_DELAY_CS = 10 // 100ms = 10 FPS
    private const val MAX_GIF_FRAMES = 90

    fun exportGif(
        context: Context,
        sourceUri: Uri,
        outputFile: File,
        startMs: Long,
        endMs: Long,
        targetMaxWidth: Int = 420,
        onProgress: (Float) -> Unit,
        isCancelled: () -> Boolean
    ) {
        val spanMs = (endMs - startMs).coerceAtLeast(500L)
        val desiredFrames = (spanMs / (FRAME_DELAY_CS * 10L)).toInt().coerceIn(4, MAX_GIF_FRAMES)
        val stepMs = spanMs.toDouble() / desiredFrames.toDouble()

        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, sourceUri)
            val firstRaw = retriever.getFrameAtTime(startMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: throw IllegalStateException("Unable to decode video frame for GIF export.")

            val aspect = firstRaw.height.toFloat() / firstRaw.width.coerceAtLeast(1).toFloat()
            val outW = firstRaw.width.coerceAtMost(targetMaxWidth).coerceAtLeast(64)
            val outH = (outW * aspect).roundToInt().coerceAtLeast(64)
            firstRaw.recycle()

            FileOutputStream(outputFile).use { fos ->
                writeGifHeader(fos, outW, outH)
                writeNetscapeLoopExtension(fos)

                val palette = buildUniform256Palette()
                val pixels = IntArray(outW * outH)
                val indexed = ByteArray(outW * outH)

                for (i in 0 until desiredFrames) {
                    if (isCancelled()) throw InterruptedException("GIF export cancelled")
                    val timeUs = ((startMs + i * stepMs).toLong() * 1000L).coerceAtLeast(0L)
                    val frame = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST)
                        ?: continue
                    val scaled = if (frame.width != outW || frame.height != outH) {
                        Bitmap.createScaledBitmap(frame, outW, outH, true).also { frame.recycle() }
                    } else {
                        frame
                    }

                    scaled.getPixels(pixels, 0, outW, 0, 0, outW, outH)
                    scaled.recycle()

                    for (p in pixels.indices) {
                        indexed[p] = mapRgbToUniformPalette(pixels[p]).toByte()
                    }

                    writeGraphicControlExtension(fos, FRAME_DELAY_CS)
                    writeImageDescriptor(fos, outW, outH, palette)
                    writeLzwRasterData(fos, indexed)

                    onProgress(((i + 1).toFloat() / desiredFrames.toFloat()).coerceIn(0f, 1f))
                }

                fos.write(0x3B) // GIF Trailer
                fos.flush()
            }
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun writeGifHeader(out: OutputStream, width: Int, height: Int) {
        out.write("GIF89a".toByteArray(Charsets.US_ASCII))
        writeShortLE(out, width)
        writeShortLE(out, height)
        // Global color table flag = 0 (we emit local color table per frame for clean uniform palette)
        out.write(0x70)
        out.write(0x00)
        out.write(0x00)
    }

    private fun writeNetscapeLoopExtension(out: OutputStream) {
        out.write(0x21)
        out.write(0xFF)
        out.write(11)
        out.write("NETSCAPE2.0".toByteArray(Charsets.US_ASCII))
        out.write(3)
        out.write(1)
        writeShortLE(out, 0) // infinite loop
        out.write(0)
    }

    private fun writeGraphicControlExtension(out: OutputStream, delayCs: Int) {
        out.write(0x21)
        out.write(0xF9)
        out.write(4)
        out.write(0x00)
        writeShortLE(out, delayCs)
        out.write(0x00)
        out.write(0x00)
    }

    private fun writeImageDescriptor(out: OutputStream, width: Int, height: Int, palette: ByteArray) {
        out.write(0x2C)
        writeShortLE(out, 0)
        writeShortLE(out, 0)
        writeShortLE(out, width)
        writeShortLE(out, height)
        out.write(0x87) // Local color table flag + 256 colors (2^(7+1))
        out.write(palette)
    }

    // 6x6x6 color cube (216 colors) + 40 grayscale levels = 256 entries
    private fun buildUniform256Palette(): ByteArray {
        val table = ByteArray(256 * 3)
        var idx = 0
        for (r in 0..5) {
            for (g in 0..5) {
                for (b in 0..5) {
                    table[idx++] = (r * 51).toByte()
                    table[idx++] = (g * 51).toByte()
                    table[idx++] = (b * 51).toByte()
                }
            }
        }
        for (i in 0 until 40) {
            val gray = ((i * 255) / 39).toByte()
            table[idx++] = gray
            table[idx++] = gray
            table[idx++] = gray
        }
        return table
    }

    private fun mapRgbToUniformPalette(argb: Int): Int {
        val r = Color.red(argb)
        val g = Color.green(argb)
        val b = Color.blue(argb)
        val ri = (r * 5 + 127) / 255
        val gi = (g * 5 + 127) / 255
        val bi = (b * 5 + 127) / 255
        return ri * 36 + gi * 6 + bi
    }

    private fun writeLzwRasterData(out: OutputStream, indices: ByteArray) {
        val minCodeSize = 8
        out.write(minCodeSize)

        val clearCode = 1 shl minCodeSize
        val endCode = clearCode + 1

        val bitStream = GifBitWriter(out)
        var codeSize = minCodeSize + 1
        var nextCode = endCode + 1
        val dict = HashMap<Long, Int>(4096)

        bitStream.writeBits(clearCode, codeSize)
        if (indices.isEmpty()) {
            bitStream.writeBits(endCode, codeSize)
            bitStream.flush()
            out.write(0x00)
            return
        }

        var prefix = indices[0].toInt() and 0xFF
        for (i in 1 until indices.size) {
            val k = indices[i].toInt() and 0xFF
            val key = (prefix.toLong() shl 12) or k.toLong()
            val existing = dict[key]
            if (existing != null) {
                prefix = existing
            } else {
                bitStream.writeBits(prefix, codeSize)
                if (nextCode < 4096) {
                    dict[key] = nextCode++
                    if (nextCode > (1 shl codeSize) && codeSize < 12) {
                        codeSize++
                    }
                } else {
                    bitStream.writeBits(clearCode, codeSize)
                    dict.clear()
                    codeSize = minCodeSize + 1
                    nextCode = endCode + 1
                }
                prefix = k
            }
        }
        bitStream.writeBits(prefix, codeSize)
        bitStream.writeBits(endCode, codeSize)
        bitStream.flush()
        out.write(0x00)
    }

    private fun writeShortLE(out: OutputStream, value: Int) {
        out.write(value and 0xFF)
        out.write((value ushr 8) and 0xFF)
    }

    private class GifBitWriter(private val out: OutputStream) {
        private var bitBuf = 0
        private var bitCount = 0
        private val block = ByteArrayOutputStream(255)

        fun writeBits(code: Int, length: Int) {
            bitBuf = bitBuf or (code shl bitCount)
            bitCount += length
            while (bitCount >= 8) {
                block.write(bitBuf and 0xFF)
                if (block.size() >= 254) {
                    flushBlock()
                }
                bitBuf = bitBuf ushr 8
                bitCount -= 8
            }
        }

        fun flush() {
            if (bitCount > 0) {
                block.write(bitBuf and 0xFF)
                bitBuf = 0
                bitCount = 0
            }
            flushBlock()
        }

        private fun flushBlock() {
            val bytes = block.toByteArray()
            if (bytes.isNotEmpty()) {
                out.write(bytes.size)
                out.write(bytes)
                block.reset()
            }
        }
    }
}
