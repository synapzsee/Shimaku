package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.data.media.CaptionExtractor
import com.example.data.preferences.LearningAidMode
import com.example.domain.model.DictionaryLookupResult
import com.example.domain.model.TranscriptSegment
import com.example.domain.model.TranscriptToken
import com.example.ui.components.MinimalTranscriptRail
import com.example.ui.components.PlayerThumbDock
import com.example.ui.components.TranscriptCard
import com.example.ui.components.WordDefinitionSheet
import com.example.ui.theme.ShimakuTheme
import com.example.ui.viewmodel.TokenInspectionState
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
    fun `transcript card renders FlowRow tokens cleanly at runtime`() {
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
    fun `player thumb dock and minimal rail display labeled HCI controls`() {
        var replayClicked = false
        composeTestRule.setContent {
            ShimakuTheme {
                PlayerThumbDock(
                    isPlaying = true,
                    isShadowingActive = false,
                    learningAidMode = LearningAidMode.ALL_SHOWN,
                    onTogglePlayPause = {},
                    onReplayLine = { replayClicked = true },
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
        composeTestRule.onNodeWithTag("dock_mic_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("dock_learning_aid_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("rail_prev_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("rail_bookmark_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("rail_next_button").assertIsDisplayed()
        assertEquals(true, replayClicked)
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
}
