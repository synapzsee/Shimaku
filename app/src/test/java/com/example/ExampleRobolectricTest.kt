package com.example

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.entity.SavedWordEntity
import com.example.data.media.CaptionExtractor
import com.example.data.media.LanguageDetector
import com.example.data.media.WordTimingCalculator
import com.example.data.preferences.LearningAidMode
import com.example.data.repository.VocabularyRepository
import com.example.domain.model.DictionaryLookupResult
import com.example.domain.model.StudyLanguage
import com.example.domain.model.TranscriptSegment
import com.example.domain.model.TranscriptToken
import kotlinx.coroutines.runBlocking
import com.example.ui.components.MinimalTranscriptRail
import com.example.ui.components.PlayerThumbDock
import com.example.ui.components.SampleVideoStage
import com.example.ui.components.TranscriptCard
import com.example.ui.components.WordDefinitionSheet
import com.example.ui.screens.ShimakuStretchSwitch
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.ShimakuTheme
import com.example.ui.viewmodel.TokenInspectionState
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ExampleRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `read string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Shimaku", appName)
    }

    @Test
    fun `extract youtube video id handles standard, short, and shorts links`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val extractor = CaptionExtractor(context, OkHttpClient())
        assertEquals("dQw4w9WgXcQ", extractor.extractYouTubeVideoId("https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=12s"))
        assertEquals("dQw4w9WgXcQ", extractor.extractYouTubeVideoId("https://youtu.be/dQw4w9WgXcQ?si=abc"))
        assertEquals("dQw4w9WgXcQ", extractor.extractYouTubeVideoId("https://youtube.com/shorts/dQw4w9WgXcQ"))
        assertNull(extractor.extractYouTubeVideoId("https://example.com/not-youtube"))
    }

    @Test
    fun `parse srt and vtt cues cleanly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val extractor = CaptionExtractor(context, OkHttpClient())
        val srt = """
            1
            00:01:10,000 --> 00:01:12,500
            日本語を<i>勉強</i>します。

            2
            00:01:13,000 --> 00:01:15,000
            毎日練習します。
        """.trimIndent()
        val cues = extractor.parseSrtOrVtt(srt)
        assertEquals(2, cues.size)
        assertEquals(70_000L, cues[0].startMs)
        assertEquals(72_500L, cues[0].endMs)
        assertEquals("日本語を勉強します。", cues[0].text)
    }

    @Test
    fun `parse json3 events into unified cues`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val extractor = CaptionExtractor(context, OkHttpClient())
        val json3 = """
            {
              "events": [
                {
                  "tStartMs": 1200,
                  "dDurationMs": 2400,
                  "segs": [{"utf8": "Bonjour "}, {"utf8": "tout le monde"}]
                }
              ]
            }
        """.trimIndent()
        val cues = extractor.parseJson3(json3)
        assertEquals(1, cues.size)
        assertEquals(1200L, cues[0].startMs)
        assertEquals(3600L, cues[0].endMs)
        assertEquals("Bonjour tout le monde", cues[0].text)
    }

    @Test
    fun `word timing calculator weights morae and comma pauses cleanly`() {
        val tokens = listOf(
            TranscriptToken(surface = "おはようございます", lemma = "おはようございます", reading = "おはようございます"),
            TranscriptToken(surface = "、", lemma = "、", isPunctuation = true),
            TranscriptToken(surface = "今日", lemma = "今日", reading = "きょう"),
            TranscriptToken(surface = "。", lemma = "。", isPunctuation = true)
        )
        val timed = WordTimingCalculator.assignTimedTokensForLine(
            tokens = tokens,
            segmentStartMs = 1000L,
            speechStartOffsetMs = 100L,
            speechEndOffsetMs = 2100L,
            language = StudyLanguage.JAPANESE
        )

        assertEquals(1100L, timed[0].startMs)
        assertEquals(-1L, timed[1].startMs)
        assertEquals(-1L, timed[3].startMs)
        assertTrue(timed[2].startMs > timed[0].endMs)
        assertTrue((timed[0].endMs - timed[0].startMs) > (timed[2].endMs - timed[2].startMs))

        assertEquals(-1, WordTimingCalculator.findActiveTokenIndex(timed, 1050L))
        assertEquals(0, WordTimingCalculator.findActiveTokenIndex(timed, 1250L))
        assertEquals(2, WordTimingCalculator.findActiveTokenIndex(timed, 2950L))
    }

    @Test
    fun `proportional fallback timings fit within segment window`() {
        val segment = TranscriptSegment(
            index = 0,
            startMs = 2000L,
            endMs = 5000L,
            originalText = "Bonjour tout le monde",
            translatedText = "Hello everyone",
            tokens = listOf(
                TranscriptToken(surface = "Bonjour", lemma = "bonjour"),
                TranscriptToken(surface = "tout", lemma = "tout"),
                TranscriptToken(surface = "le", lemma = "le"),
                TranscriptToken(surface = "monde", lemma = "monde")
            )
        )
        val timed = WordTimingCalculator.assignProportionalTimings(segment, StudyLanguage.FRENCH)
        assertTrue(timed.tokens.first().startMs >= 2000L)
        assertTrue(timed.tokens.last().endMs <= 5050L)
        assertTrue(timed.tokens.first().endMs < timed.tokens.last().startMs)
    }

    @Test
    fun `transcript card renders FlowRow tokens cleanly with active word highlight`() {
        val segment = TranscriptSegment(
            index = 0,
            startMs = 0L,
            endMs = 3500L,
            originalText = "日本語を勉強します。",
            translatedText = "I study Japanese.",
            tokens = listOf(
                TranscriptToken(
                    surface = "日本語",
                    lemma = "日本語",
                    reading = "にほんご",
                    furigana = "にほんご",
                    romanization = "nihongo",
                    shortGloss = "Japanese",
                    hasKanji = true
                ),
                TranscriptToken(
                    surface = "。",
                    lemma = "。",
                    isPunctuation = true
                )
            )
        )

        composeTestRule.setContent {
            ShimakuTheme {
                TranscriptCard(
                    segment = segment,
                    isActive = true,
                    activeTokenIndex = 0,
                    isBookmarked = false,
                    learningAidMode = LearningAidMode.ALL_SHOWN,
                    onCardClick = {},
                    onTokenClick = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("transcript_card_0").assertIsDisplayed()
        composeTestRule.onNodeWithTag("token_0_0").assertIsDisplayed()
        composeTestRule.onNodeWithText("日本語").assertIsDisplayed()
        composeTestRule.onNodeWithText("I study Japanese.").assertIsDisplayed()
    }

    @Test
    fun `player thumb dock and minimal rail display labeled HCI controls and speed button`() {
        var replayClicked = false
        var speedClicked = false
        composeTestRule.setContent {
            ShimakuTheme {
                PlayerThumbDock(
                    isPlaying = true,
                    isShadowingActive = false,
                    learningAidMode = LearningAidMode.ALL_SHOWN,
                    playbackSpeed = 0.75f,
                    onTogglePlayPause = {},
                    onReplayLine = { replayClicked = true },
                    onCycleSpeed = { speedClicked = true },
                    onToggleShadowing = {},
                    onCycleLearningAids = {}
                )
                MinimalTranscriptRail(
                    isCurrentBookmarked = false,
                    onPreviousSegment = {},
                    onNextSegment = {},
                    onToggleBookmark = {},
                    onOpenSavedWords = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("dock_play_pause_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("dock_replay_button").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithTag("dock_speed_button").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithText("0.75x").assertIsDisplayed()
        composeTestRule.onNodeWithTag("dock_mic_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("dock_learning_aid_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("rail_prev_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("rail_bookmark_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("rail_next_button").assertIsDisplayed()
        assertEquals(true, replayClicked)
        assertEquals(true, speedClicked)
    }

    @Test
    fun `sample video stage renders mirrored word caption and triggers speed cycle`() {
        var speedCycles = 0
        val segments = listOf(
            TranscriptSegment(
                index = 0,
                startMs = 0L,
                endMs = 3000L,
                originalText = "東京駅へ行く。",
                translatedText = "Go to Tokyo Station.",
                tokens = listOf(
                    TranscriptToken(surface = "東京駅", lemma = "東京駅", startMs = 0L, endMs = 1200L),
                    TranscriptToken(surface = "へ", lemma = "へ", startMs = 1200L, endMs = 1700L),
                    TranscriptToken(surface = "行く", lemma = "行く", startMs = 1700L, endMs = 2800L),
                    TranscriptToken(surface = "。", lemma = "。", isPunctuation = true)
                )
            )
        )

        composeTestRule.setContent {
            ShimakuTheme {
                SampleVideoStage(
                    title = "Sample Lesson",
                    language = StudyLanguage.JAPANESE,
                    segments = segments,
                    activeSegmentIndex = 0,
                    activeTokenIndex = 0,
                    durationMs = 3000L,
                    syncedAudioPath = null,
                    playbackSpeed = 1.25f,
                    pendingSeekMs = null,
                    requestedPlayState = false,
                    onSeekConsumed = {},
                    onPlayStateConsumed = {},
                    onProgress = { _, _, _ -> },
                    onSpeakLine = {},
                    onCycleSpeed = { speedCycles++ }
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("sample_stage_caption_text").assertIsDisplayed()
        composeTestRule.onNodeWithTag("sample_stage_speed_button").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithText("1.25x").assertIsDisplayed()
        assertEquals(1, speedCycles)
    }

    @Test
    fun `word definition sheet triggers 1x and slow 0_75x pronunciation rates`() {
        var lastRate = 0f
        val inspection = TokenInspectionState(
            token = TranscriptToken(surface = "勉強", lemma = "勉強", reading = "べんきょう"),
            segment = TranscriptSegment(0, 0L, 2000L, "毎日勉強します。", "I study every day."),
            lookupResult = DictionaryLookupResult(
                word = "勉強",
                lemma = "勉強",
                reading = "べんきょう",
                romanization = "benkyou",
                partOfSpeech = "Noun",
                definitions = listOf("study")
            ),
            isLoading = false
        )

        composeTestRule.setContent {
            ShimakuTheme {
                WordDefinitionSheet(
                    inspection = inspection,
                    isSaved = false,
                    onSpeakWord = { _, rate -> lastRate = rate },
                    onToggleSave = {},
                    onDismiss = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("sheet_tts_button").performClick()
        assertEquals(1.0f, lastRate, 0.01f)
        composeTestRule.onNodeWithTag("sheet_tts_slow_button").performClick()
        assertEquals(0.75f, lastRate, 0.01f)
    }

    @Test
    fun `stretch switch toggles state cleanly even when reduce motion is enabled`() {
        var finalChecked = false
        composeTestRule.setContent {
            ShimakuTheme(reduceMotionPreference = true) {
                CompositionLocalProvider(LocalReduceMotion provides true) {
                    var checked by remember { mutableStateOf(false) }
                    ShimakuStretchSwitch(
                        checked = checked,
                        onCheckedChange = {
                            checked = it
                            finalChecked = it
                        },
                        modifier = Modifier.testTag("test_stretch_switch")
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("test_stretch_switch").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        assertTrue(finalChecked)
    }

    @Test
    fun `vocabulary repository persists words and builds escaped anki csv safely`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = VocabularyRepository(
                savedWordDao = db.savedWordDao(),
                bookmarkedSentenceDao = db.bookmarkedSentenceDao(),
                videoHistoryDao = db.videoHistoryDao()
            )
            val word = SavedWordEntity(
                word = "電車",
                lemma = "電車",
                reading = "でんしゃ",
                romanization = "densha",
                partOfSpeech = "NOUN",
                definition = "train; electric \"rail\"",
                sourceSentence = "電車に乗ります。",
                sourceTranslation = "I take the train.",
                videoId = "sample_1",
                language = "ja"
            )
            repo.saveWord(word)
            val csv = repo.buildAnkiCsv(listOf(word))
            assertTrue(csv.contains("Front,Reading,Romanization,PartOfSpeech,Definition,Sentence,Translation,Language"))
            assertTrue(csv.contains("\"電車\""))
            assertTrue(csv.contains("\"train; electric \"\"rail\"\"\""))
        } finally {
            db.close()
        }
    }

    @Test
    fun `language detector identifies japanese and chinese scripts via coroutines`() = runBlocking {
        val detector = LanguageDetector()
        assertEquals(StudyLanguage.JAPANESE, detector.detectLanguage("東京駅で電車に乗ります。"))
        assertEquals(StudyLanguage.CHINESE, detector.detectLanguage("今天早上我去图书馆学习中文。"))
        assertEquals(StudyLanguage.KOREAN, detector.detectLanguage("오늘 아침에 한국어를 공부해요."))
    }
}
