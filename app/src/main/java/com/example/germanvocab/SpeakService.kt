package com.example.germanvocab

import android.app.*
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.*
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.TextView
import android.widget.Toast

class SpeakService : Service() {
    private var playing = false
    private var i = 0
    private var s = 0
    private var segs = listOf<Pair<String, String>>()
    private val warned = HashSet<String>()
    private val h = Handler(Looper.getMainLooper())
    private var wl: PowerManager.WakeLock? = null
    private var tvO: TextView? = null
    private var wm: WindowManager? = null

    override fun onBind(p0: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Store.init(this); Speaker.init(this)
        wl = (getSystemService(POWER_SERVICE) as PowerManager).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "gv:tts")
        wl?.setReferenceCounted(false)
        if (Build.VERSION.SDK_INT >= 26)
            getSystemService(NotificationManager::class.java)
                .createNotificationChannel(NotificationChannel("r", "朗讀", NotificationManager.IMPORTANCE_LOW))
    }

    override fun onStartCommand(it: Intent?, f: Int, id: Int): Int {
        when (it?.action) {
            "stop" -> { stopSelf(); return START_NOT_STICKY }
            "pause" -> {
                playing = !playing
                h.removeCallbacksAndMessages(null)
                if (playing) { wl?.acquire(6 * 3600 * 1000L); step() } else Speaker.stop()
                getSystemService(NotificationManager::class.java).notify(1, notif())
                return START_NOT_STICKY
            }
        }
        if (Store.play.isEmpty()) { stopSelf(); return START_NOT_STICKY }
        i = Store.start.coerceIn(0, Store.play.size - 1); s = 0; segs = build(Store.play[i]); playing = true
        savePos(); warned.clear()
        Speaker.done = { h.postDelayed({ s++; step() }, 350) }
        wl?.acquire(6 * 3600 * 1000L)
        val n = notif()
        if (Build.VERSION.SDK_INT >= 29) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        else startForeground(1, n)
        step()
        return START_NOT_STICKY
    }

    // 順序朗讀時記住目前位置
    private fun savePos() { if (!Store.shuffled) Store.p.edit().putInt("pos_" + Store.scope, i).apply() }

    private fun step() {
        if (!playing) return
        if (s >= segs.size) {
            i = (i + 1) % Store.play.size; segs = build(Store.play[i]); s = 0; savePos()
            getSystemService(NotificationManager::class.java).notify(1, notif())
        }
        if (segs.isEmpty()) { Toast.makeText(this, "所有朗讀項目的次數都是 0", Toast.LENGTH_LONG).show(); stopSelf(); return }
        overlay(Store.play[i])
        val (l, t) = segs[s]
        when (Speaker.speak(l, t)) {
            1 -> {}
            0 -> h.postDelayed({ step() }, 500)
            else -> {
                if (warned.add(l)) Toast.makeText(this, "${mapOf("de" to "德語", "zh" to "中文", "en" to "英文")[l]}語音不可用,請到 App「設定」選擇支援的引擎", Toast.LENGTH_LONG).show()
                h.postDelayed({ s++; step() }, 300)
            }
        }
    }

    // 每個項目依設定的次數重複朗讀(0 = 不唸)
    private fun build(w: W): List<Pair<String, String>> {
        val d = w.de.replace(Regex("\\(.*?\\)"), "").trim()
        val sp = d.replace(Regex("^(der|die|das) "), "").replace(" ", "").toCharArray().joinToString(", ")
        val r = mutableListOf<Pair<String, String>>()
        fun add(k: String, def: Int, l: String, t: String) { if (t.isNotBlank()) repeat(Store.p.getInt(k, def)) { r.add(l to t) } }
        add("n_cat", 1, "zh", "分類,${w.cat.substringBefore(" ")}")
        add("n_de", 1, "de", d); add("n_sp", 1, "de", sp); add("n_zh", 1, "zh", w.zh); add("n_en", 1, "en", w.en)
        add("n_ex", 1, "de", w.ex); add("n_exzh", 1, "zh", w.exZh); add("n_exen", 0, "en", w.exEn)
        return r
    }

    private fun overlay(w: W?) {
        if (w == null || !Store.p.getBoolean("ov", true) || !Settings.canDrawOverlays(this)) { hideOv(); return }
        if (tvO == null) {
            val m = getSystemService(WINDOW_SERVICE) as WindowManager
            val t = TextView(this)
            @Suppress("DEPRECATION")
            val type = if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE
            val lp = WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT, type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.TRANSLUCENT)
            lp.gravity = Gravity.TOP or Gravity.START; lp.x = 40; lp.y = 200
            var sx = 0; var sy = 0; var dx = 0f; var dy = 0f
            t.setOnTouchListener { _, e ->
                when (e.action) {
                    MotionEvent.ACTION_DOWN -> { sx = lp.x; sy = lp.y; dx = e.rawX; dy = e.rawY }
                    MotionEvent.ACTION_MOVE -> { lp.x = sx + (e.rawX - dx).toInt(); lp.y = sy + (e.rawY - dy).toInt(); m.updateViewLayout(t, lp) }
                }
                true
            }
            t.maxWidth = 900
            m.addView(t, lp); wm = m; tvO = t
        }
        tvO!!.apply {
            text = "${w.de}\n${w.zh}\n${w.ex}\n${w.exZh}"
            setTextColor(Color.rgb(Store.p.getInt("cr", 255), Store.p.getInt("cg", 235), Store.p.getInt("cb", 59)))
            textSize = Store.p.getInt("size", 22).toFloat()
            setShadowLayer(8f, 0f, 0f, Color.BLACK)
        }
    }

    private fun hideOv() { tvO?.let { try { wm?.removeView(it) } catch (_: Exception) {} }; tvO = null }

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
        playing = false
        h.removeCallbacksAndMessages(null)
        Speaker.done = null; Speaker.stop()
        hideOv(); wl?.release()
        super.onDestroy()
    }
}
