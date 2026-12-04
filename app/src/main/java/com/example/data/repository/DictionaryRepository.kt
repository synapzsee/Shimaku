package com.example.data.repository

import android.content.Context
import android.util.JsonReader
import android.util.JsonToken
import android.util.Xml
import com.example.data.local.dao.ChineseTermTuple
import com.example.data.local.dao.DictionaryDao
import com.example.data.local.entity.DictionaryEntryEntity
import com.example.domain.model.DictionaryLookupResult
import com.example.domain.model.StudyLanguage
import com.example.util.JapaneseReadingConverter
import com.example.util.PinyinToneConverter
import com.example.util.awaitResult
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import org.xmlpull.v1.XmlPullParser
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.util.zip.GZIPInputStream
import java.util.zip.ZipInputStream

@Serializable
private data class StarterDictEntry(
    val language: String,
    val lemma: String,
    val reading: String,
    val romanization: String,
    val partOfSpeech: String,
    val glosses: String
)

data class DictionaryPackStatus(
    val jaCount: Int = 0,
    val zhCount: Int = 0,
    val frCount: Int = 0,
    val isDownloading: Boolean = false,
    val activeLanguage: StudyLanguage? = null,
    val progress: Float = 0f,
    val statusMessage: String = ""
)

class DictionaryRepository(
    private val context: Context,
    private val dictionaryDao: DictionaryDao,
    private val okHttpClient: OkHttpClient
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val seedMutex = Mutex()
    private var starterSeeded = false

    private val _packStatus = MutableStateFlow(DictionaryPackStatus())
    val packStatus: StateFlow<DictionaryPackStatus> = _packStatus.asStateFlow()

    @Volatile
    private var cachedChineseVocab: Map<String, ChineseTermTuple>? = null

    suspend fun ensureStarterSeeded() = withContext(Dispatchers.IO) {
        if (starterSeeded) return@withContext
        seedMutex.withLock {
            if (starterSeeded) return@withLock
            if (dictionaryDao.countAll() == 0) {
                val raw = context.assets.open("starter_dictionary.json")
                    .bufferedReader(Charsets.UTF_8)
                    .use { it.readText() }
                val items = json.decodeFromString<List<StarterDictEntry>>(raw)
                val entities = items.map {
                    DictionaryEntryEntity(
                        language = it.language,
                        lemma = it.lemma,
                        reading = it.reading,
                        romanization = it.romanization,
                        partOfSpeech = it.partOfSpeech,
                        glosses = it.glosses
                    )
                }
                dictionaryDao.insertAll(entities)
            }
            starterSeeded = true
            refreshCounts()
        }
    }

    suspend fun refreshCounts() = withContext(Dispatchers.IO) {
        _packStatus.value = _packStatus.value.copy(
            jaCount = dictionaryDao.countByLanguage("ja"),
            zhCount = dictionaryDao.countByLanguage("zh"),
            frCount = dictionaryDao.countByLanguage("fr")
        )
    }

    suspend fun getChineseVocabularyMap(): Map<String, ChineseTermTuple> = withContext(Dispatchers.IO) {
        ensureStarterSeeded()
        cachedChineseVocab?.let { return@withContext it }
        val loaded = dictionaryDao.getAllChineseTerms()
            .associateBy { it.lemma }
        cachedChineseVocab = loaded
        loaded
    }

    suspend fun lookupShortGloss(lemma: String, surface: String, language: StudyLanguage): String =
        withContext(Dispatchers.IO) {
            ensureStarterSeeded()
            val langCode = language.code
            val entries = dictionaryDao.findExact(langCode, lemma)
                .ifEmpty { if (surface != lemma) dictionaryDao.findExact(langCode, surface) else emptyList() }
            val first = entries.firstOrNull()?.glosses ?: return@withContext ""
            first.substringBefore(";").substringBefore(",").trim().take(24)
        }

    suspend fun lookupDetailed(
        surface: String,
        lemma: String,
        reading: String,
        romanization: String,
        partOfSpeech: String,
        language: StudyLanguage
    ): DictionaryLookupResult = withContext(Dispatchers.IO) {
        ensureStarterSeeded()
        val langCode = language.code
        val matches = buildList {
            addAll(dictionaryDao.findExact(langCode, lemma))
            if (surface != lemma) addAll(dictionaryDao.findExact(langCode, surface))
            if (reading.isNotBlank() && reading != lemma) addAll(dictionaryDao.findExact(langCode, reading))
            if (isEmpty() && lemma.length >= 2) {
                val safeFts = lemma.replace("\"", "")
                runCatching { dictionaryDao.searchFts(langCode, "\"$safeFts*\"") }
                    .onFailure { if (it is CancellationException) throw it }
                    .onSuccess { addAll(it) }
            }
        }.distinctBy { it.id }

        if (matches.isNotEmpty()) {
            val primary = matches.first()
            val allDefs = matches.flatMap { entry ->
                entry.glosses.split(";").map { it.trim() }.filter { it.isNotEmpty() }
            }.distinct()
            DictionaryLookupResult(
                word = surface,
                lemma = primary.lemma,
                reading = primary.reading.ifBlank { reading },
                romanization = primary.romanization.ifBlank { romanization },
                partOfSpeech = primary.partOfSpeech.ifBlank { partOfSpeech },
                definitions = allDefs,
                fromFallbackTranslator = false
            )
        } else {
            val fallbackTranslation = translateSingleWordFallback(surface, language)
            DictionaryLookupResult(
                word = surface,
                lemma = lemma,
                reading = reading,
                romanization = romanization,
                partOfSpeech = partOfSpeech.ifBlank { "WORD" },
                definitions = if (fallbackTranslation.isNotBlank()) {
                    listOf(fallbackTranslation)
                } else {
                    listOf("No offline entry found yet. Download the full dictionary pack in Settings.")
                },
                fromFallbackTranslator = fallbackTranslation.isNotBlank()
            )
        }
    }

    private suspend fun translateSingleWordFallback(word: String, language: StudyLanguage): String {
        val mlSource = toMlKitLang(language) ?: return ""
        return runCatching {
            val options = TranslatorOptions.Builder()
                .setSourceLanguage(mlSource)
                .setTargetLanguage(TranslateLanguage.ENGLISH)
                .build()
            val translator = Translation.getClient(options)
            try {
                translator.downloadModelIfNeeded(DownloadConditions.Builder().build()).awaitResult()
                translator.translate(word).awaitResult()
            } finally {
                translator.close()
            }
        }.onFailure {
            if (it is CancellationException) throw it
        }.getOrDefault("")
    }

    suspend fun downloadAndIndexPack(language: StudyLanguage): Result<Int> = withContext(Dispatchers.IO) {
        if (_packStatus.value.isDownloading) {
            return@withContext Result.failure(IllegalStateException("A dictionary download is already running."))
        }
        _packStatus.value = _packStatus.value.copy(
            isDownloading = true,
            activeLanguage = language,
            progress = 0.05f,
            statusMessage = "Connecting to open-source ${language.displayName} dictionary..."
        )
        return@withContext runCatching {
            val inserted = when (language) {
                StudyLanguage.JAPANESE -> downloadAndIndexJmdict()
                StudyLanguage.CHINESE -> downloadAndIndexCedict()
                StudyLanguage.FRENCH -> downloadAndIndexFreedict("fr", "fra-eng")
                StudyLanguage.SPANISH -> downloadAndIndexFreedict("es", "spa-eng")
                StudyLanguage.GERMAN -> downloadAndIndexFreedict("de", "deu-eng")
                else -> 0
            }
            cachedChineseVocab = null
            refreshCounts()
            _packStatus.value = _packStatus.value.copy(
                isDownloading = false,
                activeLanguage = null,
                progress = 1f,
                statusMessage = "Indexed $inserted ${language.displayName} entries."
            )
            inserted
        }.onFailure { err ->
            if (err is CancellationException) {
                _packStatus.value = _packStatus.value.copy(
                    isDownloading = false,
                    activeLanguage = null,
                    progress = 0f,
                    statusMessage = "Dictionary download cancelled."
                )
                throw err
            }
            _packStatus.value = _packStatus.value.copy(
                isDownloading = false,
                activeLanguage = null,
                progress = 0f,
                statusMessage = err.message ?: "Dictionary download failed."
            )
        }
    }

    private suspend fun downloadAndIndexJmdict(): Int {
        val releaseReq = Request.Builder()
            .url("https://api.github.com/repos/scriptin/jmdict-simplified/releases/latest")
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "Shimaku-Android")
            .build()
        val assetUrl = okHttpClient.newCall(releaseReq).execute().use { resp ->
            if (!resp.isSuccessful) error("JMdict release lookup failed (${resp.code})")
            val root = json.parseToJsonElement(resp.body?.string().orEmpty()).jsonObject
            val assets = root["assets"]?.jsonArray.orEmpty()
            assets.firstNotNullOfOrNull { element ->
                val obj = element.jsonObject
                val name = obj["name"]?.jsonPrimitive?.content.orEmpty()
                if (name.startsWith("jmdict-eng-common-") && name.endsWith(".json.zip")) {
                    obj["browser_download_url"]?.jsonPrimitive?.content
                } else null
            } ?: error("JMdict common JSON archive not found in latest release")
        }

        _packStatus.value = _packStatus.value.copy(progress = 0.2f, statusMessage = "Downloading JMdict archive...")
        val zipReq = Request.Builder().url(assetUrl).header("User-Agent", "Shimaku-Android").build()
        var totalInserted = 0
        okHttpClient.newCall(zipReq).execute().use { resp ->
            if (!resp.isSuccessful) error("JMdict download failed (${resp.code})")
            val bodyStream = resp.body?.byteStream() ?: error("Empty JMdict response")
            ZipInputStream(bodyStream).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    if (entry.name.endsWith(".json")) {
                        _packStatus.value = _packStatus.value.copy(
                            progress = 0.55f,
                            statusMessage = "Indexing JMdict entries into FTS4..."
                        )
                        totalInserted += parseJmdictJsonStream(zis)
                        break
                    }
                    entry = zis.nextEntry
                }
            }
        }
        return totalInserted
    }

    private suspend fun parseJmdictJsonStream(stream: InputStream): Int {
        val reader = JsonReader(InputStreamReader(stream, Charsets.UTF_8))
        val batch = ArrayList<DictionaryEntryEntity>(500)
        var count = 0

        reader.beginObject()
        while (reader.hasNext()) {
            val key = reader.nextName()
            if (key == "words") {
                reader.beginArray()
                while (reader.hasNext()) {
                    val entity = readJmdictWord(reader)
                    if (entity != null) {
                        batch.add(entity)
                        if (batch.size >= 500) {
                            dictionaryDao.insertAll(batch)
                            count += batch.size
                            batch.clear()
                        }
                    }
                }
                reader.endArray()
            } else {
                reader.skipValue()
            }
        }
        reader.endObject()
        if (batch.isNotEmpty()) {
            dictionaryDao.insertAll(batch)
            count += batch.size
        }
        return count
    }

    private fun readJmdictWord(reader: JsonReader): DictionaryEntryEntity? {
        var kanjiText = ""
        var kanaText = ""
        val glosses = mutableListOf<String>()
        val posTags = mutableListOf<String>()

        reader.beginObject()
        while (reader.hasNext()) {
            when (reader.nextName()) {
                "kanji" -> {
                    reader.beginArray()
                    while (reader.hasNext()) {
                        reader.beginObject()
                        while (reader.hasNext()) {
                            if (reader.nextName() == "text") {
                                val text = reader.nextString()
                                if (kanjiText.isEmpty()) kanjiText = text
                            } else {
                                reader.skipValue()
                            }
                        }
                        reader.endObject()
                    }
                    reader.endArray()
                }
                "kana" -> {
                    reader.beginArray()
                    while (reader.hasNext()) {
                        reader.beginObject()
                        while (reader.hasNext()) {
                            if (reader.nextName() == "text") {
                                val text = reader.nextString()
                                if (kanaText.isEmpty()) kanaText = text
                            } else {
                                reader.skipValue()
                            }
                        }
                        reader.endObject()
                    }
                    reader.endArray()
                }
                "sense" -> {
                    reader.beginArray()
                    while (reader.hasNext()) {
                        reader.beginObject()
                        while (reader.hasNext()) {
                            when (reader.nextName()) {
                                "partOfSpeech" -> {
                                    reader.beginArray()
                                    while (reader.hasNext()) {
                                        if (reader.peek() == JsonToken.STRING) {
                                            val tag = reader.nextString().uppercase()
                                            if (posTags.size < 3 && tag !in posTags) posTags.add(tag)
                                        } else {
                                            reader.skipValue()
                                        }
                                    }
                                    reader.endArray()
                                }
                                "gloss" -> {
                                    reader.beginArray()
                                    while (reader.hasNext()) {
                                        reader.beginObject()
                                        while (reader.hasNext()) {
                                            if (reader.nextName() == "text") {
                                                val text = reader.nextString()
                                                if (glosses.size < 6) glosses.add(text)
                                            } else {
                                                reader.skipValue()
                                            }
                                        }
                                        reader.endObject()
                                    }
                                    reader.endArray()
                                }
                                else -> reader.skipValue()
                            }
                        }
                        reader.endObject()
                    }
                    reader.endArray()
                }
                else -> reader.skipValue()
            }
        }
        reader.endObject()

        val lemma = kanjiText.ifBlank { kanaText }
        if (lemma.isBlank() || glosses.isEmpty()) return null
        val reading = kanaText.ifBlank { lemma }
        return DictionaryEntryEntity(
            language = "ja",
            lemma = lemma,
            reading = reading,
            romanization = JapaneseReadingConverter.toHepburnRomaji(reading),
            partOfSpeech = posTags.joinToString(", ").ifBlank { "WORD" },
            glosses = glosses.joinToString("; ")
        )
    }

    private suspend fun downloadAndIndexCedict(): Int {
        val urls = listOf(
            "https://www.mdbg.net/chinese/export/cedict/cedict_1_0_ts_utf-8_mdbg.txt.gz",
            "https://raw.githubusercontent.com/lemmih/cndict/master/data/cedict_1_0_ts_utf-8_mdbg.txt"
        )
        var lastError: Throwable? = null
        for (url in urls) {
            runCatching {
                _packStatus.value = _packStatus.value.copy(
                    progress = 0.25f,
                    statusMessage = "Downloading CC-CEDICT..."
                )
                val req = Request.Builder().url(url).header("User-Agent", "Shimaku-Android").build()
                okHttpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) error("CC-CEDICT HTTP ${resp.code}")
                    val rawStream = resp.body?.byteStream() ?: error("Empty response")
                    val stream = if (url.endsWith(".gz")) GZIPInputStream(rawStream) else rawStream
                    _packStatus.value = _packStatus.value.copy(
                        progress = 0.6f,
                        statusMessage = "Indexing CC-CEDICT entries..."
                    )
                    return parseCedictStream(stream)
                }
            }.onFailure {
                if (it is CancellationException) throw it
                lastError = it
            }
        }
        throw (lastError ?: IllegalStateException("Unable to download CC-CEDICT"))
    }

    private suspend fun parseCedictStream(stream: InputStream): Int {
        val lineRegex = Regex("""^(\S+)\s+(\S+)\s+\[([^\]]+)]\s+/(.+)/\s*$""")
        val batch = ArrayList<DictionaryEntryEntity>(1000)
        var count = 0

        BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).useLines { lines ->
            for (line in lines) {
                if (line.isBlank() || line.startsWith("#")) continue
                val match = lineRegex.matchEntire(line) ?: continue
                val trad = match.groupValues[1]
                val simp = match.groupValues[2]
                val rawPinyin = match.groupValues[3]
                val rawDefs = match.groupValues[4].split("/").filter { it.isNotBlank() }.take(5)
                if (rawDefs.isEmpty()) continue

                val pinyin = PinyinToneConverter.numberedToToneMarks(rawPinyin)
                batch.add(
                    DictionaryEntryEntity(
                        language = "zh",
                        lemma = simp,
                        reading = trad,
                        romanization = pinyin,
                        partOfSpeech = "WORD",
                        glosses = rawDefs.joinToString("; ")
                    )
                )
                if (batch.size >= 1000) {
                    dictionaryDao.insertAll(batch)
                    count += batch.size
                    batch.clear()
                }
            }
        }
        if (batch.isNotEmpty()) {
            dictionaryDao.insertAll(batch)
            count += batch.size
        }
        return count
    }

    private suspend fun downloadAndIndexFreedict(langCode: String, pairName: String): Int {
        val url = "https://raw.githubusercontent.com/freedict/fd-dictionaries/master/$pairName/$pairName.tei"
        _packStatus.value = _packStatus.value.copy(
            progress = 0.25f,
            statusMessage = "Downloading FreeDict $pairName..."
        )
        val req = Request.Builder().url(url).header("User-Agent", "Shimaku-Android").build()
        okHttpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("FreeDict HTTP ${resp.code}")
            val stream = resp.body?.byteStream() ?: error("Empty FreeDict response")
            _packStatus.value = _packStatus.value.copy(
                progress = 0.6f,
                statusMessage = "Indexing FreeDict entries..."
            )
            return parseFreedictTeiStream(langCode, stream)
        }
    }

    private suspend fun parseFreedictTeiStream(langCode: String, stream: InputStream): Int {
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(InputStreamReader(stream, Charsets.UTF_8))

        val batch = ArrayList<DictionaryEntryEntity>(800)
        var count = 0
        var inEntry = false
        var currentTag = ""
        var orth = ""
        var pron = ""
        var pos = ""
        val glosses = mutableListOf<String>()

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    currentTag = parser.name
                    if (currentTag == "entry") {
                        inEntry = true
                        orth = ""
                        pron = ""
                        pos = ""
                        glosses.clear()
                    }
                }
                XmlPullParser.TEXT -> if (inEntry) {
                    val text = parser.text.trim()
                    if (text.isNotEmpty()) {
                        when (currentTag) {
                            "orth" -> if (orth.isEmpty()) orth = text
                            "pron" -> if (pron.isEmpty()) pron = "/$text/"
                            "pos" -> if (pos.isEmpty()) pos = text.uppercase()
                            "quote" -> if (glosses.size < 5) glosses.add(text)
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name == "entry" && inEntry) {
                        inEntry = false
                        if (orth.isNotBlank() && glosses.isNotEmpty()) {
                            batch.add(
                                DictionaryEntryEntity(
                                    language = langCode,
                                    lemma = orth.lowercase(),
                                    reading = orth,
                                    romanization = pron,
                                    partOfSpeech = pos.ifBlank { "WORD" },
                                    glosses = glosses.joinToString("; ")
                                )
                            )
                            if (batch.size >= 800) {
                                dictionaryDao.insertAll(batch)
                                count += batch.size
                                batch.clear()
                            }
                        }
                    }
                    currentTag = ""
                }
            }
            eventType = parser.next()
        }
        if (batch.isNotEmpty()) {
            dictionaryDao.insertAll(batch)
            count += batch.size
        }
        return count
    }

    private fun toMlKitLang(language: StudyLanguage): String? = when (language) {
        StudyLanguage.JAPANESE -> TranslateLanguage.JAPANESE
        StudyLanguage.CHINESE -> TranslateLanguage.CHINESE
        StudyLanguage.FRENCH -> TranslateLanguage.FRENCH
        StudyLanguage.SPANISH -> TranslateLanguage.SPANISH
        StudyLanguage.GERMAN -> TranslateLanguage.GERMAN
        StudyLanguage.KOREAN -> TranslateLanguage.KOREAN
        else -> null
    }
}
