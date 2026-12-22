package com.example.audio

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

data class WavHeader(
    val sampleRate: Int,
    val channels: Int,
    val bitsPerSample: Int,
    val dataOffset: Long,
    val dataSize: Long
) {
    val byteRate: Int get() = sampleRate * channels * (bitsPerSample / 8)
    val durationMs: Long
        get() = if (byteRate > 0) (dataSize * 1000L) / byteRate else 0L
}

object WavUtils {
    const val HEADER_SIZE = 44

    fun createHeaderBytes(
        dataSize: Long,
        sampleRate: Int,
        channels: Int,
        bitsPerSample: Int = 16
    ): ByteArray {
        val safeDataSize = dataSize.coerceIn(0L, 0xFFFFFFFFL - 36L)
        val totalDataLen = safeDataSize + 36L
        val byteRate = sampleRate.toLong() * channels.toLong() * (bitsPerSample / 8).toLong()
        val blockAlign = (channels * (bitsPerSample / 8)).toShort()

        val buffer = ByteBuffer.allocate(HEADER_SIZE).order(ByteOrder.LITTLE_ENDIAN)
        buffer.put('R'.code.toByte())
        buffer.put('I'.code.toByte())
        buffer.put('F'.code.toByte())
        buffer.put('F'.code.toByte())
        buffer.putInt(totalDataLen.toInt())
        buffer.put('W'.code.toByte())
        buffer.put('A'.code.toByte())
        buffer.put('V'.code.toByte())
        buffer.put('E'.code.toByte())
        buffer.put('f'.code.toByte())
        buffer.put('m'.code.toByte())
        buffer.put('t'.code.toByte())
        buffer.put(' '.code.toByte())
        buffer.putInt(16) // PCM fmt chunk size
        buffer.putShort(1) // PCM format = 1
        buffer.putShort(channels.toShort())
        buffer.putInt(sampleRate)
        buffer.putInt(byteRate.toInt())
        buffer.putShort(blockAlign)
        buffer.putShort(bitsPerSample.toShort())
        buffer.put('d'.code.toByte())
        buffer.put('a'.code.toByte())
        buffer.put('t'.code.toByte())
        buffer.put('a'.code.toByte())
        buffer.putInt(safeDataSize.toInt())
        return buffer.array()
    }

    fun writePlaceholderHeader(file: File, sampleRate: Int, channels: Int) {
        RandomAccessFile(file, "rw").use { raf ->
            raf.seek(0L)
            raf.write(createHeaderBytes(0L, sampleRate, channels, 16))
        }
    }

    fun finalizeHeader(file: File, totalPcmBytes: Long, sampleRate: Int, channels: Int) {
        if (!file.exists()) return
        RandomAccessFile(file, "rw").use { raf ->
            val actualDataBytes = if (totalPcmBytes > 0L) {
                totalPcmBytes
            } else {
                (raf.length() - HEADER_SIZE).coerceAtLeast(0L)
            }
            raf.seek(0L)
            raf.write(createHeaderBytes(actualDataBytes, sampleRate, channels, 16))
        }
    }

    fun parseHeader(file: File): WavHeader? {
        if (!file.exists() || file.length() < HEADER_SIZE) return null
        return runCatching {
            RandomAccessFile(file, "r").use { raf ->
                val riff = ByteArray(4)
                raf.readFully(riff)
                if (String(riff, Charsets.US_ASCII) != "RIFF") return null
                raf.skipBytes(4) // file size
                val wave = ByteArray(4)
                raf.readFully(wave)
                if (String(wave, Charsets.US_ASCII) != "WAVE") return null

                var sampleRate = 44100
                var channels = 1
                var bitsPerSample = 16
                var dataOffset = HEADER_SIZE.toLong()
                var dataSize = (file.length() - HEADER_SIZE).coerceAtLeast(0L)
                var pos = 12L

                while (pos + 8L <= raf.length()) {
                    raf.seek(pos)
                    val chunkIdBytes = ByteArray(4)
                    raf.readFully(chunkIdBytes)
                    val chunkId = String(chunkIdBytes, Charsets.US_ASCII)
                    val sizeBytes = ByteArray(4)
                    raf.readFully(sizeBytes)
                    val chunkSize = ByteBuffer.wrap(sizeBytes).order(ByteOrder.LITTLE_ENDIAN)
                        .int.toLong() and 0xFFFFFFFFL

                    if (chunkId == "fmt " && chunkSize >= 16) {
                        val fmt = ByteArray(16)
                        raf.readFully(fmt)
                        val bb = ByteBuffer.wrap(fmt).order(ByteOrder.LITTLE_ENDIAN)
                        bb.short // format tag
                        channels = bb.short.toInt().coerceAtLeast(1)
                        sampleRate = bb.int.coerceAtLeast(8000)
                        bb.int // byte rate
                        bb.short // block align
                        bitsPerSample = bb.short.toInt().coerceAtLeast(8)
                    } else if (chunkId == "data") {
                        dataOffset = pos + 8L
                        dataSize = chunkSize.coerceAtMost((raf.length() - dataOffset).coerceAtLeast(0L))
                        break
                    }
                    pos += 8L + chunkSize + (chunkSize % 2L)
                }

                WavHeader(
                    sampleRate = sampleRate,
                    channels = channels,
                    bitsPerSample = bitsPerSample,
                    dataOffset = dataOffset,
                    dataSize = dataSize
                )
            }
        }.getOrNull()
    }
}
