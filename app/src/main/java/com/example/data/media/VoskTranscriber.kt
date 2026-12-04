package com.example.data.media

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import com.example.domain.model.StudyLanguage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import org.vosk.Model
import org.vosk.Recognizer
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipInputStream

data class VoskModelSpec(
    val language: StudyLanguage,
    val folderName: String,
    val downloadUrl: String,
    val sizeLabel: String
)

data class VoskUiState(
    val installedLanguages: Set<StudyLanguage> = emptySet(),
    val downloadingLanguage: StudyLanguage? = null,
    val progress: Float = 0f,
    val statusMessage: String = ""
)

class VoskTranscriber(
    private val context: Context,
    private val okHttpClient: OkHttpClient
) {
    private val json = Json { ignoreUnknownKeys = true }

    private val modelsRoot: File
        get() = File(context.filesDir, "vosk_models").apply { mkdirs() }

    val supportedSpecs = listOf(
        VoskModelSpec(
            language = StudyLanguage.JAPANESE,
            folderName = "vosk-model-small-ja-0.22",
            downloadUrl = "https://alphacephei.com/vosk/models/vosk-model-small-ja-0.22.zip",
            sizeLabel = "~48 MB"
        ),
        VoskModelSpec(
            language = StudyLanguage.CHINESE,
            folderName = "vosk-model-small-cn-0.22",
            downloadUrl = "https://alphacephei.com/vosk/models/vosk-model-small-cn-0.22.zip",
            sizeLabel = "~42 MB"
        ),
        VoskModelSpec(
            language = StudyLanguage.FRENCH,
            folderName = "vosk-model-small-fr-0.22",
            downloadUrl = "https://alphacephei.com/vosk/models/vosk-model-small-fr-0.22.zip",
            sizeLabel = "~41 MB"
        ),
        VoskModelSpec(
            language = StudyLanguage.ENGLISH,
            folderName = "vosk-model-small-en-us-0.15",
            downloadUrl = "https://alphacephei.com/vosk/models/vosk-model-small-en-us-0.15.zip",
            sizeLabel = "~40 MB"
        )
    )

    private val _state = MutableStateFlow(VoskUiState())
    val state: StateFlow<VoskUiState> = _state.asStateFlow()

    suspend fun refreshInstalled() = withContext(Dispatchers.IO) {
        _state.value = _state.value.copy(installedLanguages = scanInstalled())
    }

    private fun scanInstalled(): Set<StudyLanguage> {
        return supportedSpecs.filter { spec ->
            val dir = File(modelsRoot, spec.folderName)
            dir.exists() && dir.isDirectory && (dir.listFiles()?.isNotEmpty() == true)
        }.map { it.language }.toSet()
    }

    suspend fun downloadModel(language: StudyLanguage): Result<Unit> = withContext(Dispatchers.IO) {
        val spec = supportedSpecs.firstOrNull { it.language == language }
            ?: return@withContext Result.failure(IllegalArgumentException("No Vosk model configured for ${language.displayName}"))

        _state.value = _state.value.copy(
            downloadingLanguage = language,
            progress = 0.05f,
            statusMessage = "Downloading ${language.displayName} Vosk model (${spec.sizeLabel})..."
        )

        return@withContext runCatching {
            val req = Request.Builder().url(spec.downloadUrl).header("User-Agent", "Shimaku-Android").build()
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("Vosk download failed (${resp.code})")
                val body = resp.body ?: error("Empty response")
                val totalBytes = body.contentLength().coerceAtLeast(1L)
                var readBytes = 0L

                val zipFile = File(context.cacheDir, "${spec.folderName}.zip")
                body.byteStream().use { input ->
                    FileOutputStream(zipFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            coroutineContext.ensureActive()
                            val n = input.read(buffer)
                            if (n <= 0) break
                            output.write(buffer, 0, n)
                            readBytes += n
                            if (totalBytes > 1L) {
                                val pct = (readBytes.toFloat() / totalBytes).coerceIn(0.05f, 0.8f)
                                _state.value = _state.value.copy(progress = pct)
                            }
                        }
                    }
                }

                _state.value = _state.value.copy(
                    progress = 0.85f,
                    statusMessage = "Extracting ${language.displayName} speech model..."
                )
                unzipModel(zipFile, modelsRoot)
                zipFile.delete()
            }

            refreshInstalled()
            _state.value = _state.value.copy(
                downloadingLanguage = null,
                progress = 1f,
                statusMessage = "${language.displayName} offline speech model ready."
            )
        }.onFailure { err ->
            if (err is CancellationException) {
                _state.value = _state.value.copy(
                    downloadingLanguage = null,
                    progress = 0f,
                    statusMessage = "Model download cancelled."
                )
                throw err
            }
            _state.value = _state.value.copy(
                downloadingLanguage = null,
                progress = 0f,
                statusMessage = err.message ?: "Vosk model download failed."
            )
        }
    }

    suspend fun deleteModel(language: StudyLanguage) = withContext(Dispatchers.IO) {
        val spec = supportedSpecs.firstOrNull { it.language == language } ?: return@withContext
        File(modelsRoot, spec.folderName).deleteRecursively()
        refreshInstalled()
    }

    suspend fun transcribeLocalVideo(
        videoUri: Uri,
        language: StudyLanguage,
        onStatus: (String) -> Unit
    ): List<RawCue> = withContext(Dispatchers.IO) {
        val spec = supportedSpecs.firstOrNull { it.language == language }
            ?: supportedSpecs.first()
        val modelDir = File(modelsRoot, spec.folderName)
        if (!modelDir.exists()) {
            error("Please download the ${language.displayName} Vosk model in Settings first.")
        }

        onStatus("Decoding audio track for offline recognition...")
        val pcm16k = extractMono16kPcm(videoUri)
        if (pcm16k.isEmpty()) return@withContext emptyList()

        onStatus("Transcribing speech offline with Vosk...")
        val cues = mutableListOf<RawCue>()
        val model = Model(modelDir.absolutePath)
        model.use { voskModel ->
            Recognizer(voskModel, 16000.0f).use { recognizer ->
                recognizer.setWords(true)
                val chunkSize = 4096
                var offset = 0
                while (offset < pcm16k.size) {
                    coroutineContext.ensureActive()
                    val len = minOf(chunkSize, pcm16k.size - offset)
                    if (recognizer.acceptWaveForm(pcm16k.copyOfRange(offset, offset + len), len)) {
                        parseVoskJsonToCues(recognizer.result, cues)
                    }
                    offset += len
                }
                parseVoskJsonToCues(recognizer.finalResult, cues)
            }
        }
        cues
    }

    private fun parseVoskJsonToCues(jsonString: String, out: MutableList<RawCue>) {
        val root = runCatching { json.parseToJsonElement(jsonString).jsonObject }.getOrNull() ?: return
        val wordsArray = root["result"]?.jsonArray
        if (wordsArray != null && wordsArray.isNotEmpty()) {
            // Group words into ~8-word or ~4-second subtitle segments
            var chunkWords = mutableListOf<String>()
            var chunkStartMs = -1L
            var chunkEndMs = 0L

            for (wordEl in wordsArray) {
                val obj = wordEl.jsonObject
                val word = obj["word"]?.jsonPrimitive?.content.orEmpty()
                val startSec = obj["start"]?.jsonPrimitive?.doubleOrNull ?: continue
                val endSec = obj["end"]?.jsonPrimitive?.doubleOrNull ?: (startSec + 0.4)
                val startMs = (startSec * 1000.0).toLong()
                val endMs = (endSec * 1000.0).toLong()

                if (chunkStartMs < 0) chunkStartMs = startMs
                chunkWords.add(word)
                chunkEndMs = endMs

                if (chunkWords.size >= 8 || (chunkEndMs - chunkStartMs) >= 4000L) {
                    out.add(RawCue(chunkStartMs, chunkEndMs, chunkWords.joinToString(" ")))
                    chunkWords = mutableListOf()
                    chunkStartMs = -1L
                }
            }
            if (chunkWords.isNotEmpty() && chunkStartMs >= 0) {
                out.add(RawCue(chunkStartMs, chunkEndMs, chunkWords.joinToString(" ")))
            }
        } else {
            val text = root["text"]?.jsonPrimitive?.content.orEmpty().trim()
            if (text.isNotEmpty()) {
                val prevEnd = out.lastOrNull()?.endMs ?: 0L
                out.add(RawCue(prevEnd, prevEnd + 3000L, text))
            }
        }
    }

    private fun extractMono16kPcm(uri: Uri): ByteArray {
        val extractor = MediaExtractor()
        val output = ByteArrayOutputStream()
        try {
            extractor.setDataSource(context, uri, null)
            var audioTrackIndex = -1
            var audioFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    audioFormat = format
                    break
                }
            }
            if (audioTrackIndex < 0 || audioFormat == null) return ByteArray(0)

            extractor.selectTrack(audioTrackIndex)
            val mime = audioFormat.getString(MediaFormat.KEY_MIME)!!
            val sampleRate = audioFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            val channels = audioFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)

            val codec = MediaCodec.createDecoderByType(mime)
            codec.configure(audioFormat, null, null, 0)
            codec.start()

            val bufferInfo = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false

            while (!outputDone) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(10_000)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)!!
                        val sampleSize = extractor.readSampleData(inBuf, 0)
                        if (sampleSize < 0) {
                            codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(inIdx, 0, sampleSize, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(bufferInfo, 10_000)
                if (outIdx >= 0) {
                    val outBuf = codec.getOutputBuffer(outIdx)
                    if (outBuf != null && bufferInfo.size > 0) {
                        val rawBytes = ByteArray(bufferInfo.size)
                        outBuf.position(bufferInfo.offset)
                        outBuf.get(rawBytes)
                        val resampled = downsampleTo16kMono(rawBytes, sampleRate, channels)
                        output.write(resampled)
                    }
                    codec.releaseOutputBuffer(outIdx, false)
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        outputDone = true
                    }
                }
            }

            codec.stop()
            codec.release()
        } finally {
            extractor.release()
        }
        return output.toByteArray()
    }

    private fun downsampleTo16kMono(pcmBytes: ByteArray, srcRate: Int, channels: Int): ByteArray {
        val shortBuffer = ByteBuffer.wrap(pcmBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        val totalShorts = shortBuffer.remaining()
        val frameCount = totalShorts / channels.coerceAtLeast(1)
        if (frameCount <= 0) return ByteArray(0)

        val mono = ShortArray(frameCount)
        for (i in 0 until frameCount) {
            var sum = 0
            for (c in 0 until channels) {
                sum += shortBuffer.get(i * channels + c).toInt()
            }
            mono[i] = (sum / channels).toShort()
        }

        if (srcRate == 16000) {
            val out = ByteBuffer.allocate(mono.size * 2).order(ByteOrder.LITTLE_ENDIAN)
            mono.forEach { out.putShort(it) }
            return out.array()
        }

        val ratio = srcRate.toDouble() / 16000.0
        val targetLength = (mono.size / ratio).toInt().coerceAtLeast(1)
        val out = ByteBuffer.allocate(targetLength * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until targetLength) {
            val srcIdx = (i * ratio).toInt().coerceIn(0, mono.lastIndex)
            out.putShort(mono[srcIdx])
        }
        return out.array()
    }

    private fun unzipModel(zipFile: File, targetRoot: File) {
        val canonicalRoot = targetRoot.canonicalPath
        ZipInputStream(zipFile.inputStream()).use { zis ->
            var entry = zis.nextEntry
            val buffer = ByteArray(16 * 1024)
            while (entry != null) {
                val destFile = File(targetRoot, entry.name)
                if (!destFile.canonicalPath.startsWith(canonicalRoot + File.separator)) {
                    throw SecurityException("Blocked unsafe zip entry path")
                }
                if (entry.isDirectory) {
                    destFile.mkdirs()
                } else {
                    destFile.parentFile?.mkdirs()
                    FileOutputStream(destFile).use { fos ->
                        while (true) {
                            val count = zis.read(buffer)
                            if (count <= 0) break
                            fos.write(buffer, 0, count)
                        }
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
    }
}
