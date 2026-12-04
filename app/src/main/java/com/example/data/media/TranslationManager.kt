package com.example.data.media

import com.example.data.local.dao.TranslationCacheDao
import com.example.data.local.entity.TranslationCacheEntity
import com.example.domain.model.StudyLanguage
import com.example.util.awaitResult
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder

data class MlKitModelStatus(
    val downloadedCodes: Set<String> = emptySet(),
    val downloadingLanguage: StudyLanguage? = null,
    val progressMessage: String = ""
)

data class TranslatedLine(
    val text: String,
    val tierUsed: String
)

class TranslationManager(
    private val cacheDao: TranslationCacheDao,
    private val okHttpClient: OkHttpClient
) {
    private val json = Json { ignoreUnknownKeys = true }

    private val _mlKitStatus = MutableStateFlow(MlKitModelStatus())
    val mlKitStatus: StateFlow<MlKitModelStatus> = _mlKitStatus.asStateFlow()

    suspend fun refreshDownloadedModels() = withContext(Dispatchers.IO) {
        val models = runCatching {
            RemoteModelManager.getInstance()
                .getDownloadedModels(TranslateRemoteModel::class.java)
                .awaitResult()
        }.onFailure {
            if (it is CancellationException) throw it
        }.getOrDefault(emptySet())
        _mlKitStatus.value = _mlKitStatus.value.copy(
            downloadedCodes = models.map { it.language }.toSet()
        )
    }

    suspend fun downloadModel(language: StudyLanguage): Result<Unit> = withContext(Dispatchers.IO) {
        val mlCode = toMlKitLang(language)
            ?: return@withContext Result.failure(IllegalArgumentException("Unsupported ML Kit language: ${language.displayName}"))
        _mlKitStatus.value = _mlKitStatus.value.copy(
            downloadingLanguage = language,
            progressMessage = "Downloading ~30 MB ${language.displayName} offline translation model..."
        )
        return@withContext runCatching {
            val model = TranslateRemoteModel.Builder(mlCode).build()
            RemoteModelManager.getInstance()
                .download(model, DownloadConditions.Builder().build())
                .awaitResult()
            refreshDownloadedModels()
            _mlKitStatus.value = _mlKitStatus.value.copy(
                downloadingLanguage = null,
                progressMessage = "${language.displayName} offline model ready."
            )
        }.onFailure { err ->
            if (err is CancellationException) {
                _mlKitStatus.value = _mlKitStatus.value.copy(
                    downloadingLanguage = null,
                    progressMessage = "Model download cancelled."
                )
                throw err
            }
            _mlKitStatus.value = _mlKitStatus.value.copy(
                downloadingLanguage = null,
                progressMessage = err.message ?: "Model download failed."
            )
        }
    }

    suspend fun deleteModel(language: StudyLanguage) = withContext(Dispatchers.IO) {
        val mlCode = toMlKitLang(language) ?: return@withContext
        val model = TranslateRemoteModel.Builder(mlCode).build()
        runCatching {
            RemoteModelManager.getInstance().deleteDownloadedModel(model).awaitResult()
            refreshDownloadedModels()
        }.onFailure {
            if (it is CancellationException) throw it
        }
    }

    suspend fun translateSegments(
        videoId: String,
        sourceLang: StudyLanguage,
        cues: List<RawCue>,
        englishTrackCues: List<RawCue>,
        preferOnlineTier: Boolean,
        onStatusUpdate: (String) -> Unit
    ): List<TranslatedLine> = withContext(Dispatchers.IO) {
        if (cues.isEmpty()) return@withContext emptyList()
        if (sourceLang == StudyLanguage.ENGLISH) {
            return@withContext cues.map { TranslatedLine(it.text, "SOURCE") }
        }

        val targetCode = "en"
        val cached = cacheDao.getCachedTranslations(videoId, sourceLang.code, targetCode)
            .associateBy { it.segmentIndex }

        if (cached.size == cues.size) {
            return@withContext cues.indices.map { idx ->
                val item = cached.getValue(idx)
                TranslatedLine(item.translatedText, item.tierUsed)
            }
        }

        val results = MutableList(cues.size) { TranslatedLine("", "") }
        val missingIndices = mutableListOf<Int>()

        // Check Room cache & Tier 1 (Existing English Caption Track alignment)
        for (i in cues.indices) {
            val cachedItem = cached[i]
            if (cachedItem != null) {
                results[i] = TranslatedLine(cachedItem.translatedText, cachedItem.tierUsed)
                continue
            }
            if (englishTrackCues.isNotEmpty()) {
                val aligned = alignEnglishTrackCue(cues[i], englishTrackCues)
                if (aligned.isNotBlank()) {
                    results[i] = TranslatedLine(aligned, "TRACK")
                    continue
                }
            }
            missingIndices.add(i)
        }

        if (missingIndices.isNotEmpty()) {
            if (preferOnlineTier) {
                onStatusUpdate("Translating online (Google GTX)...")
                val remaining = translateOnlineBatch(cues, missingIndices, sourceLang, results)
                if (remaining.isNotEmpty()) {
                    translateWithMlKitBatch(cues, remaining, sourceLang, results, onStatusUpdate)
                }
            } else {
                translateWithMlKitBatch(cues, missingIndices, sourceLang, results, onStatusUpdate)
            }
        }

        // Persist newly translated segments in Room
        val toPersist = cues.indices.mapNotNull { i ->
            val res = results[i]
            if (res.text.isNotBlank() && !cached.containsKey(i)) {
                TranslationCacheEntity(
                    videoId = videoId,
                    segmentIndex = i,
                    sourceLang = sourceLang.code,
                    targetLang = targetCode,
                    sourceText = cues[i].text,
                    translatedText = res.text,
                    tierUsed = res.tierUsed
                )
            } else null
        }
        if (toPersist.isNotEmpty()) {
            cacheDao.insertAll(toPersist)
        }

        results
    }

    private fun alignEnglishTrackCue(sourceCue: RawCue, englishCues: List<RawCue>): String {
        val windowStart = sourceCue.startMs - 500L
        val windowEnd = sourceCue.endMs + 500L
        val overlapping = englishCues.filter { eng ->
            eng.endMs >= windowStart && eng.startMs <= windowEnd
        }
        if (overlapping.isEmpty()) return ""
        val best = overlapping.maxByOrNull { eng ->
            val overlapStart = maxOf(sourceCue.startMs, eng.startMs)
            val overlapEnd = minOf(sourceCue.endMs, eng.endMs)
            overlapEnd - overlapStart
        }
        return best?.text.orEmpty()
    }

    private suspend fun translateWithMlKitBatch(
        cues: List<RawCue>,
        indices: List<Int>,
        sourceLang: StudyLanguage,
        results: MutableList<TranslatedLine>,
        onStatusUpdate: (String) -> Unit
    ) {
        val mlSource = toMlKitLang(sourceLang) ?: return
        onStatusUpdate("Preparing ${sourceLang.displayName} offline translation model...")
        val options = TranslatorOptions.Builder()
            .setSourceLanguage(mlSource)
            .setTargetLanguage(TranslateLanguage.ENGLISH)
            .build()
        val translator = Translation.getClient(options)
        try {
            _mlKitStatus.value = _mlKitStatus.value.copy(
                downloadingLanguage = sourceLang,
                progressMessage = "Downloading ${sourceLang.displayName} ML Kit model (~30 MB)..."
            )
            translator.downloadModelIfNeeded(DownloadConditions.Builder().build()).awaitResult()
            refreshDownloadedModels()
            _mlKitStatus.value = _mlKitStatus.value.copy(
                downloadingLanguage = null,
                progressMessage = "${sourceLang.displayName} offline model ready."
            )
            onStatusUpdate("Translating ${indices.size} captions offline...")
            for (idx in indices) {
                currentCoroutineContext().ensureActive()
                val translated = runCatching {
                    translator.translate(cues[idx].text).awaitResult()
                }.onFailure {
                    if (it is CancellationException) throw it
                }.getOrDefault("")
                if (translated.isNotBlank()) {
                    results[idx] = TranslatedLine(translated, "MLKIT")
                }
            }
        } catch (err: Exception) {
            if (err is CancellationException) throw err
            _mlKitStatus.value = _mlKitStatus.value.copy(
                downloadingLanguage = null,
                progressMessage = err.message ?: "Offline translation unavailable."
            )
            // Fallback attempt to GTX if ML Kit model download failed offline/unavailable
            val missing = indices.filter { results[it].text.isBlank() }
            if (missing.isNotEmpty()) {
                translateOnlineBatch(cues, missing, sourceLang, results)
            }
        } finally {
            translator.close()
        }
    }

    private suspend fun translateOnlineBatch(
        cues: List<RawCue>,
        indices: List<Int>,
        sourceLang: StudyLanguage,
        results: MutableList<TranslatedLine>
    ): List<Int> = coroutineScope {
        val remaining = mutableListOf<Int>()
        for (chunk in indices.chunked(4)) {
            val batchResults = chunk.map { idx ->
                async {
                    idx to translateOnlineGtx(cues[idx].text, sourceLang)
                }
            }.awaitAll()
            for ((idx, online) in batchResults) {
                if (online != null) {
                    results[idx] = TranslatedLine(online, "ONLINE_GTX")
                } else {
                    remaining.add(idx)
                }
            }
        }
        remaining
    }

    private fun translateOnlineGtx(text: String, sourceLang: StudyLanguage): String? {
        if (text.isBlank()) return null
        val sl = if (sourceLang == StudyLanguage.OTHER) "auto" else sourceLang.code
        val encoded = URLEncoder.encode(text, "UTF-8")
        val url = "https://translate.googleapis.com/translate_a/single?client=gtx&sl=$sl&tl=en&dt=t&q=$encoded"
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0")
            .build()

        return runCatching {
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val body = resp.body?.string() ?: return@use null
                val rootArray = json.parseToJsonElement(body).jsonArray
                val sentenceChunks = rootArray.firstOrNull()?.jsonArray ?: return@use null
                buildString {
                    for (chunk in sentenceChunks) {
                        val piece = chunk.jsonArray.firstOrNull()?.jsonPrimitive?.content.orEmpty()
                        append(piece)
                    }
                }.trim().ifBlank { null }
            }
        }.getOrNull()
    }

    fun toMlKitLang(language: StudyLanguage): String? = when (language) {
        StudyLanguage.JAPANESE -> TranslateLanguage.JAPANESE
        StudyLanguage.CHINESE -> TranslateLanguage.CHINESE
        StudyLanguage.FRENCH -> TranslateLanguage.FRENCH
        StudyLanguage.SPANISH -> TranslateLanguage.SPANISH
        StudyLanguage.GERMAN -> TranslateLanguage.GERMAN
        StudyLanguage.KOREAN -> TranslateLanguage.KOREAN
        else -> null
    }
}
