package com.example.data.media

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.example.domain.model.StudyLanguage
import com.example.domain.model.TranscriptSegment
import com.example.domain.model.TranscriptToken
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

@Serializable
data class CachedLineInfo(
    val durationMs: Long,
    val speechStartMs: Long,
    val speechEndMs: Long
)

@Serializable
private data class CachedLessonManifest(
    val version: Int = 1,
    val languageCode: String,
    val lines: List<CachedLineInfo>
)

data class TtsPrepResult(
    val syncedAudioPath: String? = null,
    val lineInfos: List<CachedLineInfo> = emptyList(),
    val missingVoiceLanguage: StudyLanguage? = null
)

object WordTimingCalculator {

    private const val SMALL_KANA = "ゃゅょぁぃぅぇぉっャュョァィゥェォッ"
    private const val SHORT_PAUSE_PUNCT = ",，、;；:："

    fun assignTimedTokensForLine(
        tokens: List<TranscriptToken>,
        segmentStartMs: Long,
        speechStartOffsetMs: Long,
        speechEndOffsetMs: Long,
        language: StudyLanguage
    ): List<TranscriptToken> {
        if (tokens.isEmpty()) return tokens
        val spanMs = (speechEndOffsetMs - speechStartOffsetMs).coerceAtLeast(120L)

        val weights = tokens.map { token ->
            if (token.isPunctuation) {
                if (token.surface.any { it in SHORT_PAUSE_PUNCT }) 0.55 else 0.0
            } else {
                spokenWeight(token, language)
            }
        }
        val totalWeight = weights.sum().takeIf { it > 0.0 } ?: return tokens

        var cursor = segmentStartMs + speechStartOffsetMs
        val lastTokenEnd = segmentStartMs + speechStartOffsetMs + spanMs
        var consumedWeight = 0.0

        return tokens.mapIndexed { idx, token ->
            val w = weights[idx]
            consumedWeight += w
            val nextEnd = if (idx == tokens.lastIndex) {
                lastTokenEnd
            } else {
                segmentStartMs + speechStartOffsetMs + ((consumedWeight / totalWeight) * spanMs).toLong()
            }
            val clampedEnd = nextEnd.coerceAtLeast(cursor + if (token.isPunctuation) 0L else 40L)
            val result = if (token.isPunctuation) {
                token.copy(startMs = -1L, endMs = -1L)
            } else {
                token.copy(startMs = cursor, endMs = clampedEnd.coerceAtMost(lastTokenEnd + 40L))
            }
            cursor = nextEnd
            result
        }
    }

    fun assignProportionalTimings(
        segment: TranscriptSegment,
        language: StudyLanguage
    ): TranscriptSegment {
        val rawDuration = (segment.endMs - segment.startMs).coerceAtLeast(250L)
        val leadPad = min(60L, rawDuration / 8)
        val tailPad = min(60L, rawDuration / 8)
        val timedTokens = assignTimedTokensForLine(
            tokens = segment.tokens,
            segmentStartMs = segment.startMs,
            speechStartOffsetMs = leadPad,
            speechEndOffsetMs = (rawDuration - tailPad).coerceAtLeast(leadPad + 120L),
            language = language
        )
        return segment.copy(tokens = timedTokens)
    }

    fun findActiveTokenIndex(
        tokens: List<TranscriptToken>,
        adjustedPositionMs: Long
    ): Int {
        if (tokens.isEmpty()) return -1
        val exact = tokens.indexOfFirst { !it.isPunctuation && it.startMs >= 0L && adjustedPositionMs in it.startMs..it.endMs }
        if (exact >= 0) return exact

        val firstWordStart = tokens.firstOrNull { !it.isPunctuation && it.startMs >= 0L }?.startMs ?: return -1
        if (adjustedPositionMs < firstWordStart) return -1

        val passed = tokens.indexOfLast { !it.isPunctuation && it.startMs >= 0L && it.startMs <= adjustedPositionMs }
        return passed
    }

    private fun spokenWeight(token: TranscriptToken, language: StudyLanguage): Double {
        val sample = when (language) {
            StudyLanguage.JAPANESE -> token.reading.ifBlank { token.surface }
            StudyLanguage.CHINESE -> token.surface
            else -> token.surface
        }
        return when (language) {
            StudyLanguage.JAPANESE -> {
                var morae = 0.0
                for (ch in sample) {
                    if (ch.isWhitespace()) continue
                    morae += if (ch in SMALL_KANA) 0.35 else 1.0
                }
                max(1.0, morae)
            }
            StudyLanguage.CHINESE -> {
                val chars = sample.count { !it.isWhitespace() }
                max(1.0, chars * 1.15)
            }
            else -> {
                val syllables = countLatinSyllables(sample)
                max(1.0, syllables.toDouble())
            }
        }
    }

    private fun countLatinSyllables(word: String): Int {
        val clean = word.lowercase(Locale.ROOT).filter { it.isLetter() }
        if (clean.isEmpty()) return 1
        val vowels = "aeiouyàâäéèêëîïôöùûüáíóúñ"
        var count = 0
        var prevVowel = false
        for (ch in clean) {
            val isVowel = ch in vowels
            if (isVowel && !prevVowel) count++
            prevVowel = isVowel
        }
        return max(1, count)
    }
}

class TtsAudioPrepManager(
    private val context: Context
) {
    private val cacheRoot = File(context.cacheDir, "tts_lessons")
    private val json = Json { ignoreUnknownKeys = true }
    private val prepMutex = Mutex()
    private val ttsMutex = Mutex()

    private var tts: TextToSpeech? = null
    private var initDeferred = CompletableDeferred<Boolean>()
    private val utteranceWaiters = mutableMapOf<String, CompletableDeferred<Boolean>>()

    companion object {
        const val GAP_BETWEEN_LINES_MS = 350L
        private const val MAX_CACHED_LESSONS = 10
        private const val MAX_CACHE_BYTES = 36L * 1024L * 1024L
    }

    private suspend fun ensureTtsStarted() = withContext(Dispatchers.Main) {
        if (tts != null) return@withContext
        val deferred = CompletableDeferred<Boolean>()
        initDeferred = deferred
        val instance = TextToSpeech(context.applicationContext) { status ->
            deferred.complete(status == TextToSpeech.SUCCESS)
        }
        instance.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) {
                utteranceId?.let { utteranceWaiters.remove(it)?.complete(true) }
            }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                utteranceId?.let { utteranceWaiters.remove(it)?.complete(false) }
            }
            override fun onError(utteranceId: String?, errorCode: Int) {
                utteranceId?.let { utteranceWaiters.remove(it)?.complete(false) }
            }
        })
        tts = instance
    }

    suspend fun awaitReady(timeoutMs: Long = 4500L): Boolean {
        ensureTtsStarted()
        return withTimeoutOrNull(timeoutMs) { initDeferred.await() } == true
    }

    suspend fun speakWord(text: String, language: StudyLanguage, speechRate: Float = 1.0f) {
        if (text.isBlank()) return
        if (!awaitReady(2500L)) return
        ttsMutex.withLock {
            val engine = tts ?: return@withLock
            engine.language = Locale.forLanguageTag(language.bcp47Tag)
            engine.setSpeechRate(speechRate.coerceIn(0.5f, 1.5f))
            engine.setPitch(1.0f)
            engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "shimaku_word_${System.nanoTime()}")
        }
    }

    suspend fun prepareLessonAudio(
        lessonId: String,
        language: StudyLanguage,
        lines: List<String>,
        onLineProgress: (completed: Int, total: Int) -> Unit
    ): TtsPrepResult = withContext(Dispatchers.IO) {
        prepMutex.withLock {
            if (lines.isEmpty()) return@withLock TtsPrepResult()

            val lessonHash = sha256Short("${lessonId}_${language.code}_${lines.joinToString("|")}")
            val lessonDir = File(cacheRoot, "${sanitizeFileName(lessonId)}_$lessonHash")
            val combinedFile = File(lessonDir, "lesson_synced.wav")
            val manifestFile = File(lessonDir, "manifest.json")

            val cached = if (combinedFile.exists() && combinedFile.length() > 44L && manifestFile.exists()) {
                runCatching {
                    val manifest = json.decodeFromString<CachedLessonManifest>(manifestFile.readText())
                    if (manifest.lines.size == lines.size) {
                        lessonDir.setLastModified(System.currentTimeMillis())
                        TtsPrepResult(
                            syncedAudioPath = combinedFile.absolutePath,
                            lineInfos = manifest.lines
                        )
                    } else null
                }.getOrNull()
            } else null

            if (cached != null) {
                onLineProgress(lines.size, lines.size)
                return@withLock cached
            }

            if (!awaitReady()) {
                return@withLock TtsPrepResult(missingVoiceLanguage = language)
            }

            val locale = Locale.forLanguageTag(language.bcp47Tag)
            val availability = withContext(Dispatchers.Main) {
                tts?.isLanguageAvailable(locale) ?: TextToSpeech.LANG_NOT_SUPPORTED
            }
            if (availability == TextToSpeech.LANG_MISSING_DATA || availability == TextToSpeech.LANG_NOT_SUPPORTED) {
                return@withLock TtsPrepResult(missingVoiceLanguage = language)
            }

            if (!lessonDir.exists()) lessonDir.mkdirs()

            val parsedLines = ArrayList<Pair<WavPcmData, CachedLineInfo>>(lines.size)

            val okAll = ttsMutex.withLock {
                val engine = tts ?: return@withLock false
                engine.language = locale
                engine.setSpeechRate(1.0f)
                engine.setPitch(1.0f)

                for ((idx, text) in lines.withIndex()) {
                    coroutineContext.ensureActive()
                    val lineFile = File(lessonDir, "line_$idx.wav")
                    if (!lineFile.exists() || lineFile.length() <= 44L) {
                        val uttId = "prep_${lessonHash}_$idx"
                        val waiter = CompletableDeferred<Boolean>()
                        utteranceWaiters[uttId] = waiter
                        val synthOk = try {
                            val code = engine.synthesizeToFile(text, Bundle(), lineFile, uttId)
                            if (code == TextToSpeech.SUCCESS) {
                                withTimeoutOrNull(8000L) { waiter.await() } == true
                            } else {
                                false
                            }
                        } catch (cancel: CancellationException) {
                            engine.stop()
                            throw cancel
                        } finally {
                            utteranceWaiters.remove(uttId)
                        }
                        if (!synthOk || !lineFile.exists() || lineFile.length() <= 44L) {
                            return@withLock false
                        }
                    }
                    val parsed = readAndInspectWav(lineFile) ?: return@withLock false
                    parsedLines.add(parsed)
                    lineFile.delete()
                    onLineProgress(idx + 1, lines.size)
                }
                true
            }

            if (!okAll || parsedLines.size != lines.size) {
                lessonDir.deleteRecursively()
                return@withLock TtsPrepResult(missingVoiceLanguage = language)
            }

            val perLineInfos = parsedLines.map { it.second }
            val wavDataList = parsedLines.map { it.first }
            val mergedOk = writeConcatenatedWavWithGaps(wavDataList, combinedFile, GAP_BETWEEN_LINES_MS)
            if (mergedOk) {
                val manifest = CachedLessonManifest(
                    languageCode = language.code,
                    lines = perLineInfos
                )
                manifestFile.writeText(json.encodeToString(manifest))
                pruneOldCaches()
            }

            if (mergedOk && combinedFile.exists()) {
                TtsPrepResult(
                    syncedAudioPath = combinedFile.absolutePath,
                    lineInfos = perLineInfos,
                    missingVoiceLanguage = null
                )
            } else {
                TtsPrepResult()
            }
        }
    }

    private fun pruneOldCaches() {
        val dirs = cacheRoot.listFiles()?.filter { it.isDirectory }?.sortedBy { it.lastModified() } ?: return
        var totalSize = dirs.sumOf { dirSize(it) }
        var remaining = dirs.toMutableList()
        while (remaining.size > MAX_CACHED_LESSONS || totalSize > MAX_CACHE_BYTES) {
            val oldest = remaining.firstOrNull() ?: break
            val size = dirSize(oldest)
            oldest.deleteRecursively()
            remaining.removeAt(0)
            totalSize = (totalSize - size).coerceAtLeast(0L)
        }
    }

    private fun dirSize(dir: File): Long {
        return dir.listFiles()?.sumOf { if (it.isDirectory) dirSize(it) else it.length() } ?: 0L
    }

    fun release() {
        utteranceWaiters.values.forEach { it.cancel() }
        utteranceWaiters.clear()
        tts?.stop()
        tts?.shutdown()
        tts = null
    }

    private fun sha256Short(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return bytes.take(6).joinToString("") { "%02x".format(it) }
    }

    private fun sanitizeFileName(raw: String): String {
        return raw.replace(Regex("[^A-Za-z0-9_-]"), "_").take(24)
    }

    private data class WavPcmData(
        val sampleRate: Int,
        val channels: Int,
        val bitsPerSample: Int,
        val pcmBytes: ByteArray
    )

    private fun readWavPcm(file: File): WavPcmData? {
        if (!file.exists() || file.length() < 44L) return null
        val bytes = FileInputStream(file).use { it.readBytes() }
        if (bytes.size < 44) return null
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        if (bytes[0] != 'R'.code.toByte() || bytes[1] != 'I'.code.toByte() || bytes[2] != 'F'.code.toByte() || bytes[3] != 'F'.code.toByte()) {
            return null
        }

        var offset = 12
        var sampleRate = 22050
        var channels = 1
        var bitsPerSample = 16
        var audioFormat = 1
        var dataOffset = -1
        var dataSize = 0

        while (offset + 8 <= bytes.size) {
            val chunkId = String(bytes, offset, 4, Charsets.US_ASCII)
            val chunkSize = buf.getInt(offset + 4)
            val payloadStart = offset + 8
            if (chunkSize < 0 || payloadStart + chunkSize > bytes.size) break
            when (chunkId) {
                "fmt " -> if (chunkSize >= 16) {
                    audioFormat = buf.getShort(payloadStart).toInt() and 0xFFFF
                    channels = buf.getShort(payloadStart + 2).toInt() and 0xFFFF
                    sampleRate = buf.getInt(payloadStart + 4)
                    bitsPerSample = buf.getShort(payloadStart + 14).toInt() and 0xFFFF
                }
                "data" -> {
                    dataOffset = payloadStart
                    dataSize = chunkSize
                    break
                }
            }
            offset = payloadStart + chunkSize + (chunkSize and 1)
        }

        if (audioFormat != 1 || bitsPerSample != 16 || dataOffset < 0 || dataSize <= 0) return null
        val pcm = bytes.copyOfRange(dataOffset, min(bytes.size, dataOffset + dataSize))
        return WavPcmData(sampleRate, channels, bitsPerSample, pcm)
    }

    private fun readAndInspectWav(file: File): Pair<WavPcmData, CachedLineInfo>? {
        val wav = readWavPcm(file) ?: return null
        val bytesPerFrame = wav.channels * (wav.bitsPerSample / 8)
        if (bytesPerFrame <= 0 || wav.sampleRate <= 0) return null
        val totalFrames = wav.pcmBytes.size / bytesPerFrame
        val durationMs = (totalFrames * 1000L) / wav.sampleRate
        if (durationMs <= 0L) return null

        val windowFrames = max(1, (wav.sampleRate * 10) / 1000)
        val totalWindows = totalFrames / windowFrames
        if (totalWindows <= 0) {
            return wav to CachedLineInfo(durationMs, 0L, durationMs)
        }

        val sampleBuf = ByteBuffer.wrap(wav.pcmBytes).order(ByteOrder.LITTLE_ENDIAN)
        var firstActiveWindow = -1
        var lastActiveWindow = -1

        for (w in 0 until totalWindows) {
            var sumSq = 0.0
            val startSampleIdx = w * windowFrames * wav.channels
            val sampleCount = windowFrames * wav.channels
            for (s in 0 until sampleCount) {
                val byteIdx = (startSampleIdx + s) * 2
                if (byteIdx + 1 >= wav.pcmBytes.size) break
                val v = sampleBuf.getShort(byteIdx).toDouble()
                sumSq += v * v
            }
            val rms = sqrt(sumSq / sampleCount)
            if (rms > 180.0) {
                if (firstActiveWindow < 0) firstActiveWindow = w
                lastActiveWindow = w
            }
        }

        val info = if (firstActiveWindow in 0..lastActiveWindow) {
            val startMs = ((firstActiveWindow * 10L) - 15L).coerceAtLeast(0L)
            val endMs = (((lastActiveWindow + 1) * 10L) + 25L).coerceAtMost(durationMs)
            CachedLineInfo(
                durationMs = durationMs,
                speechStartMs = startMs,
                speechEndMs = max(startMs + 80L, endMs)
            )
        } else {
            CachedLineInfo(durationMs, 0L, durationMs)
        }
        return wav to info
    }

    private fun writeConcatenatedWavWithGaps(
        parsed: List<WavPcmData>,
        output: File,
        gapMs: Long
    ): Boolean {
        if (parsed.isEmpty()) return false
        val targetRate = parsed.first().sampleRate
        val targetChannels = parsed.first().channels

        val gapFrames = ((targetRate * gapMs) / 1000L).toInt().coerceAtLeast(0)
        val silenceBytes = ByteArray(gapFrames * targetChannels * 2)
        val normalizedChunks = ArrayList<ByteArray>(parsed.size)
        var dataSize = 0
        parsed.forEachIndexed { idx, wav ->
            val chunk = normalizePcm(wav, targetRate, targetChannels)
            normalizedChunks.add(chunk)
            dataSize += chunk.size
            if (idx < parsed.lastIndex) dataSize += silenceBytes.size
        }

        val byteRate = targetRate * targetChannels * 2
        val blockAlign = (targetChannels * 2).toShort()

        BufferedOutputStream(FileOutputStream(output), 32 * 1024).use { bos ->
            val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
            header.put("RIFF".toByteArray(Charsets.US_ASCII))
            header.putInt(36 + dataSize)
            header.put("WAVE".toByteArray(Charsets.US_ASCII))
            header.put("fmt ".toByteArray(Charsets.US_ASCII))
            header.putInt(16)
            header.putShort(1.toShort())
            header.putShort(targetChannels.toShort())
            header.putInt(targetRate)
            header.putInt(byteRate)
            header.putShort(blockAlign)
            header.putShort(16.toShort())
            header.put("data".toByteArray(Charsets.US_ASCII))
            header.putInt(dataSize)
            bos.write(header.array())

            normalizedChunks.forEachIndexed { idx, chunk ->
                bos.write(chunk)
                if (idx < normalizedChunks.lastIndex && silenceBytes.isNotEmpty()) {
                    bos.write(silenceBytes)
                }
            }
            bos.flush()
        }
        return true
    }

    private fun normalizePcm(wav: WavPcmData, targetRate: Int, targetChannels: Int): ByteArray {
        if (wav.sampleRate == targetRate && wav.channels == targetChannels) {
            return wav.pcmBytes
        }
        val srcBuf = ByteBuffer.wrap(wav.pcmBytes).order(ByteOrder.LITTLE_ENDIAN)
        val srcFrames = wav.pcmBytes.size / (wav.channels * 2)
        if (srcFrames <= 1) return ByteArray(0)
        val dstFrames = ((srcFrames.toLong() * targetRate) / wav.sampleRate).toInt().coerceAtLeast(1)
        val out = ByteBuffer.allocate(dstFrames * targetChannels * 2).order(ByteOrder.LITTLE_ENDIAN)

        for (df in 0 until dstFrames) {
            val srcPos = (df.toDouble() * wav.sampleRate) / targetRate
            val idx0 = srcPos.toInt().coerceIn(0, srcFrames - 1)
            val idx1 = (idx0 + 1).coerceIn(0, srcFrames - 1)
            val frac = srcPos - idx0
            for (ch in 0 until targetChannels) {
                val srcCh = min(ch, wav.channels - 1)
                val s0 = srcBuf.getShort((idx0 * wav.channels + srcCh) * 2).toDouble()
                val s1 = srcBuf.getShort((idx1 * wav.channels + srcCh) * 2).toDouble()
                val interp = (s0 + (s1 - s0) * frac).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                out.putShort(interp.toShort())
            }
        }
        return out.array()
    }
}
