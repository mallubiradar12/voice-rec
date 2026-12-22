package com.example.audio

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile

/**
 * Non-destructive chunked PCM/WAV audio editor supporting Trim, Cut, Split, and Merge.
 * Automatically decodes M4A/AAC sources via MediaCodec into a temp PCM stream when needed.
 */
object AudioEditorEngine {

    suspend fun trim(
        source: File,
        destination: File,
        tempCacheDir: File,
        startMs: Long,
        endMs: Long
    ): Result<Pair<File, Long>> = withContext(Dispatchers.IO) {
        runCatching {
            val wav = AudioDecoder.ensurePcmWav(source, tempCacheDir).getOrThrow()
            val header = WavUtils.parseHeader(wav) ?: error("Could not read WAV header.")
            val bytesPerFrame = header.channels * 2
            val startByte = msToAlignedByte(startMs, header.byteRate, bytesPerFrame).coerceIn(0L, header.dataSize)
            val endByte = msToAlignedByte(endMs, header.byteRate, bytesPerFrame).coerceIn(startByte, header.dataSize)
            require(endByte - startByte > bytesPerFrame * 10L) { "Selected trim region is too short." }

            WavUtils.writePlaceholderHeader(destination, header.sampleRate, header.channels)
            var written = 0L
            RandomAccessFile(wav, "r").use { raf ->
                BufferedOutputStream(FileOutputStream(destination, true), 32 * 1024).use { out ->
                    written += copyRange(raf, header.dataOffset + startByte, endByte - startByte, out)
                    out.flush()
                }
            }
            WavUtils.finalizeHeader(destination, written, header.sampleRate, header.channels)
            val newDurationMs = if (header.byteRate > 0) (written * 1000L) / header.byteRate else 0L
            destination to newDurationMs
        }
    }

    suspend fun cutSection(
        source: File,
        destination: File,
        tempCacheDir: File,
        cutStartMs: Long,
        cutEndMs: Long
    ): Result<Pair<File, Long>> = withContext(Dispatchers.IO) {
        runCatching {
            val wav = AudioDecoder.ensurePcmWav(source, tempCacheDir).getOrThrow()
            val header = WavUtils.parseHeader(wav) ?: error("Could not read WAV header.")
            val bytesPerFrame = header.channels * 2
            val startByte = msToAlignedByte(cutStartMs, header.byteRate, bytesPerFrame).coerceIn(0L, header.dataSize)
            val endByte = msToAlignedByte(cutEndMs, header.byteRate, bytesPerFrame).coerceIn(startByte, header.dataSize)
            val remainingBytes = header.dataSize - (endByte - startByte)
            require(remainingBytes > bytesPerFrame * 10L) { "Cannot cut the entire recording." }

            WavUtils.writePlaceholderHeader(destination, header.sampleRate, header.channels)
            var written = 0L
            RandomAccessFile(wav, "r").use { raf ->
                BufferedOutputStream(FileOutputStream(destination, true), 32 * 1024).use { out ->
                    if (startByte > 0L) {
                        written += copyRange(raf, header.dataOffset, startByte, out)
                    }
                    if (endByte < header.dataSize) {
                        written += copyRange(raf, header.dataOffset + endByte, header.dataSize - endByte, out)
                    }
                    out.flush()
                }
            }
            WavUtils.finalizeHeader(destination, written, header.sampleRate, header.channels)
            val newDurationMs = if (header.byteRate > 0) (written * 1000L) / header.byteRate else 0L
            destination to newDurationMs
        }
    }

    suspend fun split(
        source: File,
        partOneDest: File,
        partTwoDest: File,
        tempCacheDir: File,
        splitMs: Long
    ): Result<Pair<Pair<File, Long>, Pair<File, Long>>> = withContext(Dispatchers.IO) {
        runCatching {
            val wav = AudioDecoder.ensurePcmWav(source, tempCacheDir).getOrThrow()
            val header = WavUtils.parseHeader(wav) ?: error("Could not read WAV header.")
            val bytesPerFrame = header.channels * 2
            val splitByte = msToAlignedByte(splitMs, header.byteRate, bytesPerFrame)
                .coerceIn(bytesPerFrame * 10L, (header.dataSize - bytesPerFrame * 10L).coerceAtLeast(bytesPerFrame * 10L))

            require(splitByte < header.dataSize) { "Move the split marker inside the recording." }

            WavUtils.writePlaceholderHeader(partOneDest, header.sampleRate, header.channels)
            WavUtils.writePlaceholderHeader(partTwoDest, header.sampleRate, header.channels)

            var written1 = 0L
            var written2 = 0L
            RandomAccessFile(wav, "r").use { raf ->
                BufferedOutputStream(FileOutputStream(partOneDest, true), 32 * 1024).use { out1 ->
                    written1 = copyRange(raf, header.dataOffset, splitByte, out1)
                    out1.flush()
                }
                BufferedOutputStream(FileOutputStream(partTwoDest, true), 32 * 1024).use { out2 ->
                    written2 = copyRange(raf, header.dataOffset + splitByte, header.dataSize - splitByte, out2)
                    out2.flush()
                }
            }
            WavUtils.finalizeHeader(partOneDest, written1, header.sampleRate, header.channels)
            WavUtils.finalizeHeader(partTwoDest, written2, header.sampleRate, header.channels)
            val d1 = if (header.byteRate > 0) (written1 * 1000L) / header.byteRate else 0L
            val d2 = if (header.byteRate > 0) (written2 * 1000L) / header.byteRate else 0L
            (partOneDest to d1) to (partTwoDest to d2)
        }
    }

    suspend fun merge(
        first: File,
        second: File,
        destination: File,
        tempCacheDir: File
    ): Result<Triple<File, Long, Int>> = withContext(Dispatchers.IO) {
        runCatching {
            val wav1 = AudioDecoder.ensurePcmWav(first, tempCacheDir).getOrThrow()
            val wav2 = AudioDecoder.ensurePcmWav(second, tempCacheDir).getOrThrow()
            val h1 = WavUtils.parseHeader(wav1) ?: error("Invalid first recording.")
            val h2 = WavUtils.parseHeader(wav2) ?: error("Invalid second recording.")

            val targetRate = h1.sampleRate
            val targetChannels = h1.channels
            WavUtils.writePlaceholderHeader(destination, targetRate, targetChannels)

            var written = 0L
            BufferedOutputStream(FileOutputStream(destination, true), 32 * 1024).use { out ->
                RandomAccessFile(wav1, "r").use { raf1 ->
                    written += copyRange(raf1, h1.dataOffset, h1.dataSize, out)
                }
                RandomAccessFile(wav2, "r").use { raf2 ->
                    if (h2.sampleRate == targetRate && h2.channels == targetChannels) {
                        written += copyRange(raf2, h2.dataOffset, h2.dataSize, out)
                    } else {
                        written += copyResampled(raf2, h2, targetRate, targetChannels, out)
                    }
                }
                out.flush()
            }
            WavUtils.finalizeHeader(destination, written, targetRate, targetChannels)
            val byteRate = targetRate * targetChannels * 2
            val newDuration = if (byteRate > 0) (written * 1000L) / byteRate else 0L
            Triple(destination, newDuration, targetRate)
        }
    }

    private fun copyRange(
        raf: RandomAccessFile,
        offset: Long,
        length: Long,
        out: BufferedOutputStream
    ): Long {
        raf.seek(offset)
        val buf = ByteArray(16 * 1024)
        var remaining = length
        var total = 0L
        while (remaining > 0L) {
            val read = raf.read(buf, 0, minOf(buf.size.toLong(), remaining).toInt())
            if (read <= 0) break
            out.write(buf, 0, read)
            remaining -= read
            total += read
        }
        return total
    }

    /**
     * Lightweight linear-interpolation resampler & channel mapper for merging mismatched streams.
     */
    private fun copyResampled(
        raf: RandomAccessFile,
        src: WavHeader,
        targetRate: Int,
        targetChannels: Int,
        out: BufferedOutputStream
    ): Long {
        raf.seek(src.dataOffset)
        val srcFrameBytes = src.channels * 2
        val totalSrcFrames = (src.dataSize / srcFrameBytes).coerceAtLeast(1L)
        val ratio = src.sampleRate.toDouble() / targetRate.toDouble()
        val totalDstFrames = (totalSrcFrames / ratio).toLong().coerceAtLeast(1L)

        val chunkSrc = ByteArray(srcFrameBytes * 4096)
        val dstBuf = ByteArray(targetChannels * 2 * 1024)
        var dstBufIdx = 0
        var srcFrameStart = 0L
        var srcFramesInBuf = 0
        var totalWritten = 0L

        fun loadChunk(frameIdx: Long) {
            val bytePos = src.dataOffset + frameIdx * srcFrameBytes
            val maxBytes = ((totalSrcFrames - frameIdx) * srcFrameBytes).coerceAtMost(chunkSrc.size.toLong()).toInt()
            if (maxBytes <= 0) {
                srcFramesInBuf = 0
                return
            }
            raf.seek(bytePos)
            val r = raf.read(chunkSrc, 0, maxBytes)
            srcFrameStart = frameIdx
            srcFramesInBuf = (r / srcFrameBytes).coerceAtLeast(0)
        }

        fun getMonoSample(frameIdx: Long): Short {
            val clamped = frameIdx.coerceIn(0L, totalSrcFrames - 1L)
            if (clamped < srcFrameStart || clamped >= srcFrameStart + srcFramesInBuf) {
                loadChunk(clamped)
            }
            val rel = (clamped - srcFrameStart).toInt()
            if (rel !in 0 until srcFramesInBuf) return 0
            val bi = rel * srcFrameBytes
            var sum = 0
            for (c in 0 until src.channels) {
                val off = bi + c * 2
                sum += (((chunkSrc[off + 1].toInt()) shl 8) or (chunkSrc[off].toInt() and 0xFF)).toShort().toInt()
            }
            return (sum / src.channels).toShort()
        }

        for (df in 0L until totalDstFrames) {
            val srcPos = df * ratio
            val f0 = srcPos.toLong()
            val frac = srcPos - f0
            val s0 = getMonoSample(f0).toDouble()
            val s1 = getMonoSample(f0 + 1L).toDouble()
            val outSample = (s0 + (s1 - s0) * frac).toInt().coerceIn(-32768, 32767)
            for (c in 0 until targetChannels) {
                dstBuf[dstBufIdx++] = (outSample and 0xFF).toByte()
                dstBuf[dstBufIdx++] = ((outSample shr 8) and 0xFF).toByte()
            }
            if (dstBufIdx >= dstBuf.size) {
                out.write(dstBuf, 0, dstBufIdx)
                totalWritten += dstBufIdx
                dstBufIdx = 0
            }
        }
        if (dstBufIdx > 0) {
            out.write(dstBuf, 0, dstBufIdx)
            totalWritten += dstBufIdx
        }
        return totalWritten
    }

    private fun msToAlignedByte(ms: Long, byteRate: Int, bytesPerFrame: Int): Long {
        val raw = (ms.coerceAtLeast(0L) * byteRate) / 1000L
        return (raw / bytesPerFrame) * bytesPerFrame
    }
}
