package com.example.data.repository

import com.example.data.local.dao.BookmarkedSentenceDao
import com.example.data.local.dao.SavedWordDao
import com.example.data.local.dao.VideoHistoryDao
import com.example.data.local.entity.BookmarkedSentenceEntity
import com.example.data.local.entity.SavedWordEntity
import com.example.data.local.entity.VideoHistoryEntity
import kotlinx.coroutines.flow.Flow

class VocabularyRepository(
    private val savedWordDao: SavedWordDao,
    private val bookmarkedSentenceDao: BookmarkedSentenceDao,
    private val videoHistoryDao: VideoHistoryDao
) {
    val recentVideos: Flow<List<VideoHistoryEntity>> = videoHistoryDao.observeRecentVideos()
    val allSavedWords: Flow<List<SavedWordEntity>> = savedWordDao.observeAll()
    val allBookmarkedSentences: Flow<List<BookmarkedSentenceEntity>> = bookmarkedSentenceDao.observeAll()

    fun searchSavedWords(query: String): Flow<List<SavedWordEntity>> {
        return if (query.isBlank()) allSavedWords else savedWordDao.search(query.trim())
    }

    fun observeIsWordSaved(word: String, language: String): Flow<Boolean> {
        return savedWordDao.observeIsSaved(word, language)
    }

    fun observeBookmarkedSegmentIndices(videoId: String): Flow<List<Int>> {
        return bookmarkedSentenceDao.observeBookmarkedIndices(videoId)
    }

    suspend fun saveWord(word: SavedWordEntity) {
        savedWordDao.upsert(word)
    }

    suspend fun removeWord(word: String, language: String) {
        savedWordDao.deleteByWord(word, language)
    }

    suspend fun deleteSavedWordById(id: Long) {
        savedWordDao.deleteById(id)
    }

    suspend fun restoreWord(word: SavedWordEntity) {
        savedWordDao.upsert(word)
    }

    suspend fun toggleSentenceBookmark(sentence: BookmarkedSentenceEntity, currentlyBookmarked: Boolean) {
        if (currentlyBookmarked) {
            bookmarkedSentenceDao.delete(sentence.videoId, sentence.segmentIndex)
        } else {
            bookmarkedSentenceDao.upsert(sentence)
        }
    }

    suspend fun deleteBookmarkById(id: Long) {
        bookmarkedSentenceDao.deleteById(id)
    }

    suspend fun restoreBookmark(sentence: BookmarkedSentenceEntity) {
        bookmarkedSentenceDao.upsert(sentence)
    }

    suspend fun upsertVideoHistory(entry: VideoHistoryEntity) {
        videoHistoryDao.upsert(entry)
    }

    suspend fun updatePlaybackPosition(videoId: String, positionMs: Long) {
        videoHistoryDao.updatePlaybackPosition(videoId, positionMs)
    }

    suspend fun deleteHistoryItem(videoId: String) {
        videoHistoryDao.deleteByVideoId(videoId)
    }

    suspend fun getHistoryItem(videoId: String): VideoHistoryEntity? {
        return videoHistoryDao.getByVideoId(videoId)
    }

    fun buildAnkiCsv(words: List<SavedWordEntity>): String {
        val sb = StringBuilder()
        sb.appendLine("Front,Reading,Romanization,PartOfSpeech,Definition,Sentence,Translation,Language")
        for (item in words) {
            sb.append(csvEscape(item.word)).append(',')
            sb.append(csvEscape(item.reading)).append(',')
            sb.append(csvEscape(item.romanization)).append(',')
            sb.append(csvEscape(item.partOfSpeech)).append(',')
            sb.append(csvEscape(item.definition)).append(',')
            sb.append(csvEscape(item.sourceSentence)).append(',')
            sb.append(csvEscape(item.sourceTranslation)).append(',')
            sb.appendLine(csvEscape(item.language))
        }
        return sb.toString()
    }

    private fun csvEscape(value: String): String {
        val clean = value.replace("\r", " ").replace("\n", " ")
        return "\"" + clean.replace("\"", "\"\"") + "\""
    }
}
