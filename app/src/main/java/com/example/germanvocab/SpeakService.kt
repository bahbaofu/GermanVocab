package com.example.germanvocab

import android.app.*
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.os.*
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale

class SpeakService : Service(), TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null
    private var ready = false
    private var playing = false
    private var i = 0
    private var s = 0
    private var segs = listOf<Pair<Locale, String>>()
    private val h = Handler(Looper.getMainLooper())
    private var wl: PowerManager.WakeLock? = null
    private val de: Locale = Locale.GERMAN
    private val zh: Locale = Locale.TRADITIONAL_CHINESE
    private val en: Locale = Locale.ENGLISH

    override fun onBind(p0: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Store.init(this)
        tts = TextToSpeech(this, this)
        wl = (getSystemService(POWER_SERVICE) as PowerManager).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "gv:tts")
        wl?.setReferenceCounted(false)
        if (Build.VERSION.SDK_INT >= 26)
            getSystemService(NotificationManager::class.java)
                .createNotificationChannel(NotificationChannel("r", "朗讀", NotificationManager.IMPORTANCE_LOW))
    }

    override fun onInit(status: Int) {
        ready = status == TextToSpeech.SUCCESS
        tts?.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
        tts?.setSpeechRate(0.85f)
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) {}
            override fun onDone(id: String?) { next() }
            override fun onError(id: String?) { next() }
        })
        if (playing) step()
    }

    private fun next() { h.postDelayed({ s++; step() }, 350) }

    override fun onStartCommand(it: Intent?, f: Int, id: Int): Int {
        when (it?.action) {
            "stop" -> { stopSelf(); return START_NOT_STICKY }
            "pause" -> {
                playing = !playing
                if (playing) { wl?.acquire(6 * 3600 * 1000L); step() } else tts?.stop()
                getSystemService(NotificationManager::class.java).notify(1, notif())
                return START_NOT_STICKY
            }
        }
        if (Store.play.isEmpty()) { stopSelf(); return START_NOT_STICKY }
        i = 0; s = 0; segs = build(Store.play[0]); playing = true
        wl?.acquire(6 * 3600 * 1000L)
        val n = notif()
        if (Build.VERSION.SDK_INT >= 29) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        else startForeground(1, n)
        if (ready) step()
        return START_NOT_STICKY
    }

    private fun step() {
        if (!playing || !ready) return
        if (s >= segs.size) {
            i = (i + 1) % Store.play.size
            segs = build(Store.play[i]); s = 0
            getSystemService(NotificationManager::class.java).notify(1, notif())
        }
        val (loc, t) = segs[s]
        if (tts!!.setLanguage(loc) < 0) { h.postDelayed({ s++; step() }, 300); return }
        tts!!.speak(t, TextToSpeech.QUEUE_FLUSH, null, "u")
    }

    // 順序:分類 → 德語 → 拼寫 → 中文 → 英文 → 德語例句
    private fun build(w: W): List<Pair<Locale, String>> {
        val d = w.de.replace(Regex("\\(.*?\\)"), "").trim()
        val spell = d.replace(Regex("^(der|die|das) "), "").replace(" ", "").toCharArray().joinToString(", ")
        return listOf(zh to "分類,${w.cat.substringBefore(" ")}", de to d, de to spell,
            zh to w.zh, en to w.en, de to w.ex).filter { it.second.isNotBlank() }
    }

    private fun notif(): Notification {
        fun pi(a: String) = PendingIntent.getService(this, a.hashCode(),
            Intent(this, SpeakService::class.java).setAction(a), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val w = Store.play.getOrNull(i)
        val b = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, "r") else Notification.Builder(this)
        return b.setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(w?.de ?: "").setContentText("${w?.zh ?: ""}  (${i + 1}/${Store.play.size})")
            .setOngoing(true)
            .addAction(Notification.Action.Builder(null, if (playing) "暫停" else "繼續", pi("pause")).build())
            .addAction(Notification.Action.Builder(null, "停止", pi("stop")).build()).build()
    }

    override fun onDestroy() {
        h.removeCallbacksAndMessages(null)
        tts?.shutdown()
        wl?.release()
        super.onDestroy()
    }
}
