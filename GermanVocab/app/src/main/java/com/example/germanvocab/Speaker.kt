package com.example.germanvocab

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale

// 德語/中文/英文各用一個 TTS 實例,可分別指定引擎
object Speaker {
    private val map = HashMap<String, TextToSpeech?>()
    private val st = HashMap<String, Int>() // 0 載入中, 1 就緒, -1 失敗
    var done: (() -> Unit)? = null
    private val cands = mapOf(
        "de" to listOf(Locale("de", "DE"), Locale.GERMAN),
        "zh" to listOf(Locale.TRADITIONAL_CHINESE, Locale.SIMPLIFIED_CHINESE, Locale.CHINESE),
        "en" to listOf(Locale.US, Locale.ENGLISH))
    private val listener = object : UtteranceProgressListener() {
        override fun onStart(id: String?) {}
        override fun onDone(id: String?) { done?.invoke() }
        override fun onError(id: String?) { done?.invoke() }
    }

    fun init(c: Context, force: Boolean = false) {
        val app = c.applicationContext
        for (l in cands.keys) {
            if (map[l] != null && !force) continue
            map[l]?.shutdown()
            st[l] = 0
            val eng = Store.p.getString("eng_$l", "") ?: ""
            var t: TextToSpeech? = null
            val cb = TextToSpeech.OnInitListener { s ->
                if (s == TextToSpeech.SUCCESS) { st[l] = 1; t?.setOnUtteranceProgressListener(listener) } else st[l] = -1
            }
            t = if (eng.isEmpty()) TextToSpeech(app, cb) else TextToSpeech(app, cb, eng)
            map[l] = t
        }
    }

    private fun prep(l: String): TextToSpeech? {
        val t = map[l] ?: return null
        for (c in cands[l]!!) if (t.setLanguage(c) >= 0) { t.setSpeechRate(Store.p.getInt("rate", 85) / 100f); return t }
        return null
    }

    /** 1=已開始朗讀  0=引擎載入中  -1=缺語音資料或引擎失敗 */
    fun speak(l: String, text: String, add: Boolean = false): Int {
        if (st[l] == 0) return 0
        if (st[l] != 1) return -1
        val t = prep(l) ?: return -1
        t.speak(text, if (add) TextToSpeech.QUEUE_ADD else TextToSpeech.QUEUE_FLUSH, null, "u")
        return 1
    }

    fun state(l: String): Int = if (st[l] == 0) 0 else if (st[l] == 1 && prep(l) != null) 1 else -1
    fun stop() { map.values.forEach { it?.stop() } }
}
