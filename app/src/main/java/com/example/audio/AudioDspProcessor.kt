package com.example.audio

import com.example.data.EnhancementSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Chunked real-time DSP audio enhancement processor for 16-bit PCM WAV streams.
 * Processes audio in bounded memory buffers and never overwrites the original recording.
 */
object AudioDspProcessor {

    private class BiquadFilter {
        var b0 = 1.0
        var b1 = 0.0
        var b2 = 0.0
        var a1 = 0.0
        var a2 = 0.0
        private var x1 = 0.0
        private var x2 = 0.0
        private var y1 = 0.0
        private var y2 = 0.0

        fun process(x: Double): Double {
            val y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
            x2 = x1
            x1 = x
            y2 = y1
            y1 = y
            return y
        }

        companion object {
            fun highPass(sampleRate: Double, freqHz: Double, q: Double = 0.707): BiquadFilter {
                val f = BiquadFilter()
                val w0 = 2.0 * PI * freqHz.coerceIn(20.0, sampleRate * 0.45) / sampleRate
                val cosW = cos(w0)
                val alpha = sin(w0) / (2.0 * q)
                val a0 = 1.0 + alpha
                f.b0 = ((1.0 + cosW) / 2.0) / a0
                f.b1 = (-(1.0 + cosW)) / a0
                f.b2 = ((1.0 + cosW) / 2.0) / a0
                f.a1 = (-2.0 * cosW) / a0
                f.a2 = (1.0 - alpha) / a0
                return f
            }

            fun lowShelf(sampleRate: Double, freqHz: Double, gainDb: Double): BiquadFilter {
                val f = BiquadFilter()
                val a = 10.0.pow(gainDb / 40.0)
                val w0 = 2.0 * PI * freqHz.coerceIn(30.0, sampleRate * 0.45) / sampleRate
                val cosW = cos(w0)
                val sinW = sin(w0)
                val alpha = sinW / 2.0 * sqrt(2.0)
                val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
                val a0 = (a + 1.0) + (a - 1.0) * cosW + twoSqrtAAlpha
                f.b0 = (a * ((a + 1.0) - (a - 1.0) * cosW + twoSqrtAAlpha)) / a0
                f.b1 = (2.0 * a * ((a - 1.0) - (a + 1.0) * cosW)) / a0
                f.b2 = (a * ((a + 1.0) - (a - 1.0) * cosW - twoSqrtAAlpha)) / a0
                f.a1 = (-2.0 * ((a - 1.0) + (a + 1.0) * cosW)) / a0
                f.a2 = ((a + 1.0) + (a - 1.0) * cosW - twoSqrtAAlpha) / a0
                return f
            }

            fun highShelf(sampleRate: Double, freqHz: Double, gainDb: Double): BiquadFilter {
                val f = BiquadFilter()
                val a = 10.0.pow(gainDb / 40.0)
                val w0 = 2.0 * PI * freqHz.coerceIn(500.0, sampleRate * 0.45) / sampleRate
                val cosW = cos(w0)
                val sinW = sin(w0)
                val alpha = sinW / 2.0 * sqrt(2.0)
                val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
                val a0 = (a + 1.0) - (a - 1.0) * cosW + twoSqrtAAlpha
                f.b0 = (a * ((a + 1.0) + (a - 1.0) * cosW + twoSqrtAAlpha)) / a0
                f.b1 = (-2.0 * a * ((a - 1.0) + (a + 1.0) * cosW)) / a0
                f.b2 = (a * ((a + 1.0) + (a - 1.0) * cosW - twoSqrtAAlpha)) / a0
                f.a1 = (2.0 * ((a - 1.0) - (a + 1.0) * cosW)) / a0
                f.a2 = ((a + 1.0) - (a - 1.0) * cosW - twoSqrtAAlpha) / a0
                return f
            }

            fun peaking(sampleRate: Double, freqHz: Double, gainDb: Double, q: Double = 1.2): BiquadFilter {
                val f = BiquadFilter()
                val a = 10.0.pow(gainDb / 40.0)
                val w0 = 2.0 * PI * freqHz.coerceIn(80.0, sampleRate * 0.45) / sampleRate
                val cosW = cos(w0)
                val alpha = sin(w0) / (2.0 * q)
                val a0 = 1.0 + alpha / a
                f.b0 = (1.0 + alpha * a) / a0
                f.b1 = (-2.0 * cosW) / a0
                f.b2 = (1.0 - alpha * a) / a0
                f.a1 = (-2.0 * cosW) / a0
                f.a2 = (1.0 - alpha / a) / a0
                return f
            }
        }
    }

    suspend fun processWav(
        inputFile: File,
        outputFile: File,
        tempCacheDir: File,
        settings: EnhancementSettings,
        onProgress: (Float) -> Unit = {}
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val wavSource = AudioDecoder.ensurePcmWav(inputFile, tempCacheDir).getOrThrow()
            val header = WavUtils.parseHeader(wavSource) ?: error("Invalid audio stream header.")
            val sr = header.sampleRate.toDouble()
            val ch = header.channels
            val bytesPerFrame = ch * 2
            val totalFrames = (header.dataSize / bytesPerFrame).coerceAtLeast(1L)

            // Pass 1: Estimate noise floor & initial RMS/peak for gentle adaptive attenuation
            val frameRmsSamples = ArrayList<Double>(256)
            RandomAccessFile(wavSource, "r").use { raf ->
                raf.seek(header.dataOffset)
                val buf = ByteArray(16 * 1024)
                var remaining = header.dataSize
                var chunkCount = 0
                while (remaining > 0L) {
                    val toRead = minOf(buf.size.toLong(), remaining).toInt()
                    val aligned = (toRead / bytesPerFrame) * bytesPerFrame
                    if (aligned <= 0) break
                    val read = raf.read(buf, 0, aligned)
                    if (read <= 0) break
                    remaining -= read
                    if (chunkCount % 2 == 0) {
                        var sumSq = 0.0
                        var samples = 0
                        var i = 0
                        while (i + 1 < read) {
                            val s = (((buf[i + 1].toInt()) shl 8) or (buf[i].toInt() and 0xFF)).toShort().toDouble() / 32768.0
                            sumSq += s * s
                            samples++
                            i += 2
                        }
                        if (samples > 0) frameRmsSamples.add(sqrt(sumSq / samples))
                    }
                    chunkCount++
                }
            }
            onProgress(0.2f)

            frameRmsSamples.sort()
            val floorIdx = (frameRmsSamples.size * 0.12).toInt().coerceIn(0, (frameRmsSamples.size - 1).coerceAtLeast(0))
            val estimatedNoiseFloor = if (frameRmsSamples.isNotEmpty()) {
                (frameRmsSamples[floorIdx] * 1.45).coerceIn(0.002, 0.06)
            } else {
                0.01
            }

            // Build per-channel filter banks
            val hpf = Array(ch) { BiquadFilter.highPass(sr, settings.highPassHz.toDouble()) }
            val bass = Array(ch) { BiquadFilter.lowShelf(sr, 120.0, settings.bassGainDb.toDouble()) }
            val lowMid = Array(ch) { BiquadFilter.peaking(sr, 400.0, settings.eqLowMidDb.toDouble(), 1.1) }
            val mid = Array(ch) { BiquadFilter.peaking(sr, 1200.0, settings.eqMidDb.toDouble(), 1.0) }
            val presence = Array(ch) {
                val combinedDb = settings.eqPresenceDb + (settings.voiceEnhancement * 4.5f)
                BiquadFilter.peaking(sr, 2800.0, combinedDb.toDouble(), 1.25)
            }
            val treble = Array(ch) { BiquadFilter.highShelf(sr, 7000.0, settings.trebleGainDb.toDouble()) }

            val nrAmount = settings.noiseReductionAmount.coerceIn(0f, 1f).toDouble()
            val compAmount = settings.compressorAmount.coerceIn(0f, 1f).toDouble()
            val compThreshold = 0.25 - (compAmount * 0.12)
            val compRatio = 1.0 + (compAmount * 3.5)
            val compMakeup = 1.0 + (compAmount * 0.55)
            val fadeInFrames = ((settings.fadeInMs / 1000.0) * sr).toLong().coerceAtLeast(0L)
            val fadeOutFrames = ((settings.fadeOutMs / 1000.0) * sr).toLong().coerceAtLeast(0L)

            val intermediateFile = File(tempCacheDir, "dsp_pass1_${System.nanoTime()}.wav")
            WavUtils.writePlaceholderHeader(intermediateFile, header.sampleRate, ch)

            var maxPeak = 0.001
            var gateGain = 1.0
            var compEnv = 0.0
            var processedFrames = 0L
            var totalBytesWritten = 0L

            RandomAccessFile(wavSource, "r").use { raf ->
                BufferedOutputStream(FileOutputStream(intermediateFile, true), 32 * 1024).use { out ->
                    raf.seek(header.dataOffset)
                    val inBuf = ByteArray(16 * 1024)
                    val outBuf = ByteArray(16 * 1024)
                    var remaining = header.dataSize

                    while (remaining > 0L) {
                        val toRead = minOf(inBuf.size.toLong(), remaining).toInt()
                        val aligned = (toRead / bytesPerFrame) * bytesPerFrame
                        if (aligned <= 0) break
                        val read = raf.read(inBuf, 0, aligned)
                        if (read <= 0) break
                        remaining -= read

                        var offset = 0
                        while (offset + bytesPerFrame <= read) {
                            var frameAbsMax = 0.0
                            val frameSamples = DoubleArray(ch)

                            for (c in 0 until ch) {
                                val bi = offset + c * 2
                                var x = (((inBuf[bi + 1].toInt()) shl 8) or (inBuf[bi].toInt() and 0xFF))
                                    .toShort().toDouble() / 32768.0
                                if (settings.highPassEnabled) x = hpf[c].process(x)
                                if (abs(settings.bassGainDb) > 0.05f) x = bass[c].process(x)
                                if (abs(settings.eqLowMidDb) > 0.05f) x = lowMid[c].process(x)
                                if (abs(settings.eqMidDb) > 0.05f) x = mid[c].process(x)
                                if (abs(settings.eqPresenceDb) > 0.05f || settings.voiceEnhancement > 0.02f) {
                                    x = presence[c].process(x)
                                }
                                if (abs(settings.trebleGainDb) > 0.05f) x = treble[c].process(x)
                                frameSamples[c] = x
                                val ax = abs(x)
                                if (ax > frameAbsMax) frameAbsMax = ax
                            }

                            // Soft noise-floor downward expander (gentle to avoid removing quiet speech)
                            if (nrAmount > 0.02) {
                                val targetGate = if (frameAbsMax < estimatedNoiseFloor) {
                                    1.0 - (nrAmount * 0.72)
                                } else {
                                    1.0
                                }
                                val coeff = if (targetGate > gateGain) 0.04 else 0.008
                                gateGain += (targetGate - gateGain) * coeff
                            } else {
                                gateGain = 1.0
                            }

                            // Dynamic compressor
                            var compGain = 1.0
                            if (settings.compressorEnabled && compAmount > 0.02) {
                                val envCoeff = if (frameAbsMax > compEnv) 0.025 else 0.0012
                                compEnv += (frameAbsMax - compEnv) * envCoeff
                                if (compEnv > compThreshold) {
                                    val over = compEnv / compThreshold
                                    val compressed = over.pow(1.0 / compRatio)
                                    compGain = (compressed / over) * compMakeup
                                } else {
                                    compGain = compMakeup
                                }
                            }

                            // Fade in / out envelope
                            var fadeGain = 1.0
                            if (fadeInFrames > 0L && processedFrames < fadeInFrames) {
                                fadeGain *= processedFrames.toDouble() / fadeInFrames.toDouble()
                            }
                            val framesFromEnd = totalFrames - processedFrames
                            if (fadeOutFrames > 0L && framesFromEnd < fadeOutFrames) {
                                fadeGain *= (framesFromEnd.toDouble() / fadeOutFrames.toDouble()).coerceIn(0.0, 1.0)
                            }

                            val combinedGain = gateGain * compGain * fadeGain

                            for (c in 0 until ch) {
                                var y = frameSamples[c] * combinedGain
                                if (settings.limiterEnabled) {
                                    y = softLimit(y, 0.94)
                                }
                                y = y.coerceIn(-0.999, 0.999)
                                val ay = abs(y)
                                if (ay > maxPeak) maxPeak = ay
                                val pcm16 = (y * 32767.0).toInt().coerceIn(-32768, 32767)
                                val bi = offset + c * 2
                                outBuf[bi] = (pcm16 and 0xFF).toByte()
                                outBuf[bi + 1] = ((pcm16 shr 8) and 0xFF).toByte()
                            }
                            offset += bytesPerFrame
                            processedFrames++
                        }

                        out.write(outBuf, 0, read)
                        totalBytesWritten += read
                        onProgress(0.2f + (processedFrames.toFloat() / totalFrames.toFloat()) * 0.55f)
                    }
                    out.flush()
                }
            }
            WavUtils.finalizeHeader(intermediateFile, totalBytesWritten, header.sampleRate, ch)

            // Pass 2: Peak normalization (optional, capped to prevent boosting pure silence/hiss)
            val normGain = if (settings.normalizeEnabled && maxPeak > 0.015) {
                (0.88 / maxPeak).coerceIn(0.5, 4.5)
            } else {
                1.0
            }

            if (abs(normGain - 1.0) < 0.03) {
                intermediateFile.copyTo(outputFile, overwrite = true)
            } else {
                WavUtils.writePlaceholderHeader(outputFile, header.sampleRate, ch)
                var finalBytes = 0L
                RandomAccessFile(intermediateFile, "r").use { raf ->
                    BufferedOutputStream(FileOutputStream(outputFile, true), 32 * 1024).use { out ->
                        raf.seek(WavUtils.HEADER_SIZE.toLong())
                        val buf = ByteArray(16 * 1024)
                        var remaining = totalBytesWritten
                        var done = 0L
                        while (remaining > 0L) {
                            val toRead = minOf(buf.size.toLong(), remaining).toInt()
                            val aligned = (toRead / 2) * 2
                            if (aligned <= 0) break
                            val read = raf.read(buf, 0, aligned)
                            if (read <= 0) break
                            remaining -= read
                            var i = 0
                            while (i + 1 < read) {
                                val s = (((buf[i + 1].toInt()) shl 8) or (buf[i].toInt() and 0xFF)).toShort().toDouble() / 32768.0
                                var y = s * normGain
                                if (settings.limiterEnabled) y = softLimit(y, 0.94)
                                val pcm16 = (y.coerceIn(-0.999, 0.999) * 32767.0).toInt()
                                buf[i] = (pcm16 and 0xFF).toByte()
                                buf[i + 1] = ((pcm16 shr 8) and 0xFF).toByte()
                                i += 2
                            }
                            out.write(buf, 0, read)
                            finalBytes += read
                            done += read
                            onProgress(0.75f + (done.toFloat() / totalBytesWritten.coerceAtLeast(1L).toFloat()) * 0.25f)
                        }
                        out.flush()
                    }
                }
                WavUtils.finalizeHeader(outputFile, finalBytes, header.sampleRate, ch)
            }

            runCatching { intermediateFile.delete() }
            onProgress(1f)
            outputFile
        }
    }

    private fun softLimit(x: Double, ceiling: Double): Double {
        val threshold = ceiling * 0.85
        val ax = abs(x)
        if (ax <= threshold) return x
        val sign = if (x >= 0) 1.0 else -1.0
        val excess = (ax - threshold) / (ceiling - threshold)
        return sign * (threshold + (ceiling - threshold) * tanh(excess))
    }
}
