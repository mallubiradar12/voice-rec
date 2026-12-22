package com.example.audio

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import kotlin.math.abs

object AudioDecoder {

    /**
     * Ensures a playable/editable 16-bit PCM WAV file exists for any recording format.
     * If source is already WAV, returns it directly. Otherwise decodes via MediaExtractor + MediaCodec.
     */
    suspend fun ensurePcmWav(source: File, tempCacheDir: File): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(source.exists()) { "Audio file not found." }
                if (source.extension.equals("wav", ignoreCase = true) && WavUtils.parseHeader(source) != null) {
                    return@runCatching source
                }
                if (!tempCacheDir.exists()) tempCacheDir.mkdirs()
                val outFile = File(tempCacheDir, "decoded_${source.nameWithoutExtension}_${source.length()}.wav")
                if (outFile.exists() && WavUtils.parseHeader(outFile) != null) {
                    return@runCatching outFile
                }
                decodeCompressedToWav(source, outFile)
                outFile
            }
        }

    private fun decodeCompressedToWav(source: File, destination: File) {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        var fos: BufferedOutputStream? = null
        try {
            extractor.setDataSource(source.absolutePath)
            var audioTrackIndex = -1
            var inputFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    inputFormat = fmt
                    break
                }
            }
            require(audioTrackIndex >= 0 && inputFormat != null) {
                "No supported audio track found in ${source.name}."
            }
            val mime = inputFormat.getString(MediaFormat.KEY_MIME) ?: error("Missing audio MIME type.")
            var sampleRate = inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 2)

            extractor.selectTrack(audioTrackIndex)
            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(inputFormat, null, null, 0)
            codec.start()

            WavUtils.writePlaceholderHeader(destination, sampleRate, channels)
            fos = BufferedOutputStream(FileOutputStream(destination, true), 32 * 1024)

            val bufferInfo = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var totalBytes = 0L

            while (!outputDone) {
                if (!inputDone) {
                    val inIndex = codec.dequeueInputBuffer(10_000L)
                    if (inIndex >= 0) {
                        val inBuf = codec.getInputBuffer(inIndex) ?: continue
                        val sampleSize = extractor.readSampleData(inBuf, 0)
                        if (sampleSize < 0) {
                            codec.queueInputBuffer(
                                inIndex,
                                0,
                                0,
                                0L,
                                MediaCodec.BUFFER_FLAG_END_OF_STREAM
                            )
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(
                                inIndex,
                                0,
                                sampleSize,
                                extractor.sampleTime,
                                0
                            )
                            extractor.advance()
                        }
                    }
                }

                val outIndex = codec.dequeueOutputBuffer(bufferInfo, 10_000L)
                when {
                    outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outFmt = codec.outputFormat
                        if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            sampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        }
                        if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            channels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 2)
                        }
                    }
                    outIndex >= 0 -> {
                        val outBuf = codec.getOutputBuffer(outIndex)
                        if (outBuf != null && bufferInfo.size > 0) {
                            val chunk = ByteArray(bufferInfo.size)
                            outBuf.position(bufferInfo.offset)
                            outBuf.limit(bufferInfo.offset + bufferInfo.size)
                            outBuf.get(chunk)
                            fos.write(chunk)
                            totalBytes += chunk.size
                        }
                        codec.releaseOutputBuffer(outIndex, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                }
            }

            fos.flush()
            fos.close()
            fos = null
            WavUtils.finalizeHeader(destination, totalBytes, sampleRate, channels)
        } finally {
            runCatching { fos?.close() }
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    /**
     * Streams a WAV file in chunks to compute normalized waveform peak buckets without loading into RAM.
     */
    suspend fun extractWavPeaks(wavFile: File, targetBuckets: Int = 96): List<Float> =
        withContext(Dispatchers.IO) {
            val header = WavUtils.parseHeader(wavFile) ?: return@withContext emptyList()
            val frameCount = (header.dataSize / (header.channels * 2L)).coerceAtLeast(1L)
            val framesPerBucket = (frameCount / targetBuckets).coerceAtLeast(1L)
            val peaks = ArrayList<Float>(targetBuckets)

            RandomAccessFile(wavFile, "r").use { raf ->
                raf.seek(header.dataOffset)
                val buf = ByteArray(16 * 1024)
                var currentBucketPeak = 0
                var framesInBucket = 0L
                var bytesRemaining = header.dataSize
                val bytesPerFrame = header.channels * 2

                while (bytesRemaining > 0L && peaks.size < targetBuckets) {
                    val toRead = minOf(buf.size.toLong(), bytesRemaining).toInt()
                    val aligned = (toRead / bytesPerFrame) * bytesPerFrame
                    if (aligned <= 0) break
                    val read = raf.read(buf, 0, aligned)
                    if (read <= 0) break
                    bytesRemaining -= read

                    var i = 0
                    while (i + 1 < read) {
                        val lo = buf[i].toInt() and 0xFF
                        val hi = buf[i + 1].toInt()
                        val sample = ((hi shl 8) or lo).toShort().toInt()
                        val absVal = abs(sample)
                        if (absVal > currentBucketPeak) currentBucketPeak = absVal

                        // Advance per frame
                        i += bytesPerFrame
                        framesInBucket++
                        if (framesInBucket >= framesPerBucket) {
                            peaks.add((currentBucketPeak / 32767f).coerceIn(0.03f, 1f))
                            currentBucketPeak = 0
                            framesInBucket = 0L
                            if (peaks.size >= targetBuckets) break
                        }
                    }
                }
                if (framesInBucket > 0L && peaks.size < targetBuckets) {
                    peaks.add((currentBucketPeak / 32767f).coerceIn(0.03f, 1f))
                }
            }
            while (peaks.size < targetBuckets) {
                peaks.add(0.03f)
            }
            peaks
        }
}
