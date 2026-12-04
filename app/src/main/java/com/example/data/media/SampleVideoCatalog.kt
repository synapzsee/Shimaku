package com.example.data.media

import com.example.domain.model.StudyLanguage
import com.example.domain.model.VideoSource

data class SampleVideoItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val scriptWatermark: String,
    val language: StudyLanguage,
    val durationLabel: String,
    val isYouTube: Boolean = false,
    val youTubeUrl: String? = null,
    val cues: List<RawCue>,
    val englishCues: List<RawCue>
) {
    fun toVideoSource(): VideoSource {
        return if (isYouTube && youTubeUrl != null) {
            VideoSource.YouTube(
                videoId = id,
                originalUrl = youTubeUrl,
                title = title
            )
        } else {
            VideoSource.Sample(
                sampleId = id,
                title = title
            )
        }
    }
}

object SampleVideoCatalog {

    val samples: List<SampleVideoItem> = listOf(
        SampleVideoItem(
            id = "sample_ja_morning",
            title = "Morning Study Routine",
            subtitle = "Everyday Japanese with Kanji & particles",
            scriptWatermark = "あ",
            language = StudyLanguage.JAPANESE,
            durationLabel = "0:24",
            cues = listOf(
                RawCue(0L, 4000L, "こんにちは、私は毎日日本語を勉強します。"),
                RawCue(4000L, 8000L, "朝は友達と一緒に駅でコーヒーを飲みます。"),
                RawCue(8000L, 12000L, "新しい言葉を覚えるのはとても楽しいです。"),
                RawCue(12000L, 16000L, "字幕を見ながら動画を聞く練習をします。"),
                RawCue(16000L, 20000L, "最初は難しいですが、毎日使えば分かります。"),
                RawCue(20000L, 24000L, "明日も映画を見て日本語を話しましょう。")
            ),
            englishCues = listOf(
                RawCue(0L, 4000L, "Hello, I study Japanese every day."),
                RawCue(4000L, 8000L, "In the morning, I drink coffee at the station with my friend."),
                RawCue(8000L, 12000L, "Memorizing new words is very enjoyable."),
                RawCue(12000L, 16000L, "I practice listening to videos while watching subtitles."),
                RawCue(16000L, 20000L, "It is difficult at first, but if you use it daily you understand."),
                RawCue(20000L, 24000L, "Let's watch movies and speak Japanese tomorrow too.")
            )
        ),
        SampleVideoItem(
            id = "sample_zh_cafe",
            title = "Studying Chinese Together",
            subtitle = "HSK 1-2 Mandarin with toned Pinyin",
            scriptWatermark = "字",
            language = StudyLanguage.CHINESE,
            durationLabel = "0:24",
            cues = listOf(
                RawCue(0L, 4000L, "你好，今天我们一起学习中文。"),
                RawCue(4000L, 8000L, "我喜欢看有字幕的视频，也很喜欢听音乐。"),
                RawCue(8000L, 12000L, "每天练习说中文，我觉得很有意思。"),
                RawCue(12000L, 16000L, "老师说多听多读可以记住很多新朋友。"),
                RawCue(16000L, 20000L, "现在我们去喝水，明天再看新的问题。"),
                RawCue(20000L, 24000L, "谢谢你的时间，明天见！")
            ),
            englishCues = listOf(
                RawCue(0L, 4000L, "Hello, today let's study Chinese together."),
                RawCue(4000L, 8000L, "I like watching videos with subtitles, and I also like listening to music."),
                RawCue(8000L, 12000L, "Practicing speaking Chinese every day feels very interesting to me."),
                RawCue(12000L, 16000L, "The teacher says listening and reading more helps remember a lot."),
                RawCue(16000L, 20000L, "Now let's go drink water and look at new questions tomorrow."),
                RawCue(20000L, 24000L, "Thank you for your time, see you tomorrow!")
            )
        ),
        SampleVideoItem(
            id = "sample_fr_paris",
            title = "Café Chat in French",
            subtitle = "Conversational French with elisions",
            scriptWatermark = "É",
            language = StudyLanguage.FRENCH,
            durationLabel = "0:24",
            cues = listOf(
                RawCue(0L, 4000L, "Bonjour ! Aujourd'hui j'apprends une nouvelle langue."),
                RawCue(4000L, 8000L, "J'aime écouter des vidéos avec l'audio clair."),
                RawCue(8000L, 12000L, "C'est toujours bien de parler avec un ami."),
                RawCue(12000L, 16000L, "Nous allons boire un café et comprendre chaque mot."),
                RawCue(16000L, 20000L, "Qu'est-ce que vous voulez faire demain ?"),
                RawCue(20000L, 24000L, "Merci beaucoup, je peux parler français maintenant !")
            ),
            englishCues = listOf(
                RawCue(0L, 4000L, "Hello! Today I am learning a new language."),
                RawCue(4000L, 8000L, "I like listening to videos with clear audio."),
                RawCue(8000L, 12000L, "It is always good to speak with a friend."),
                RawCue(12000L, 16000L, "We are going to have a coffee and understand every word."),
                RawCue(16000L, 20000L, "What do you want to do tomorrow?"),
                RawCue(20000L, 24000L, "Thank you very much, I can speak French now!")
            )
        ),
        SampleVideoItem(
            id = "xbCR8YGW0so",
            title = "YouTube HSK1 Dialogues",
            subtitle = "Live YouTube clip with online captions",
            scriptWatermark = "YT",
            language = StudyLanguage.CHINESE,
            durationLabel = "Live",
            isYouTube = true,
            youTubeUrl = "https://www.youtube.com/watch?v=xbCR8YGW0so",
            cues = listOf(
                RawCue(0L, 4000L, "你好，今天我们一起学习中文。"),
                RawCue(4000L, 8000L, "我喜欢看有字幕的视频。")
            ),
            englishCues = listOf(
                RawCue(0L, 4000L, "Hello, today let's study Chinese together."),
                RawCue(4000L, 8000L, "I like watching videos with subtitles.")
            )
        )
    )

    fun findById(id: String): SampleVideoItem? = samples.firstOrNull { it.id == id }
}
