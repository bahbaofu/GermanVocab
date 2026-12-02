package com.example.germanvocab

import android.app.Activity
import android.app.AlertDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.*

object C {
    var dark = false
    val bg get() = if (dark) 0xFF121218.toInt() else 0xFFF3F5FB.toInt()
    val card get() = if (dark) 0xFF1E1F2B.toInt() else Color.WHITE
    val text get() = if (dark) 0xFFECECF4.toInt() else 0xFF1B1D2A.toInt()
    val sub get() = if (dark) 0xFF9A9CB4.toInt() else 0xFF6B6F85.toInt()
    val ACC = 0xFF5B6CFF.toInt()
    val GREEN = 0xFF2EBD85.toInt()
    val ORANGE = 0xFFFF8A3D.toInt()
    val PURPLE = 0xFF8B5CF6.toInt()
    val BLUE = 0xFF3B82F6.toInt()
    val RED = 0xFFEF4444.toInt()
    val PINK = 0xFFEC4899.toInt()
}

class MainActivity : Activity() {
    private lateinit var prev: TextView
    private var tab = 0
    private var inSub = false
    private val h = Handler(Looper.getMainLooper())
    private val langs = listOf("de" to "德語", "zh" to "中文", "en" to "英文")

    // ---------- 小工具 ----------
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun bg(color: Int, r: Int = 16) = GradientDrawable().apply { setColor(color); cornerRadius = dp(r).toFloat() }
    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
    private fun tv(t: String, sz: Float = 16f, col: Int = C.text, bold: Boolean = false) = TextView(this).apply {
        text = t; textSize = sz; setTextColor(col); if (bold) typeface = Typeface.DEFAULT_BOLD
    }
    private fun vbox(pad: Int = 16) = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(pad), dp(pad), dp(pad), dp(pad)) }
    private fun card(vararg v: View) = vbox(16).apply {
        background = bg(C.card, 18); elevation = dp(2).toFloat()
        v.forEach { addView(it) }
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, dp(6), 0, dp(6)) }
    }
    private fun btn(t: String, color: Int = C.ACC, f: () -> Unit) = TextView(this).apply {
        text = t; gravity = Gravity.CENTER; setTextColor(Color.WHITE); textSize = 15f; typeface = Typeface.DEFAULT_BOLD
        setPadding(dp(14), dp(12), dp(14), dp(12)); background = bg(color, 14); setOnClickListener { f() }
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, dp(4), 0, dp(4)) }
    }
    private fun row(vararg v: View) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        v.forEach { addView(it, LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(4), dp(4), dp(4), dp(4)) }) }
    }
    private fun tile(t: String, sub: String, color: Int, f: () -> Unit) = vbox(16).apply {
        background = bg(color, 20); minimumHeight = dp(110)
        addView(tv(t, 20f, Color.WHITE, true)); addView(tv(sub, 13f, 0xCCFFFFFF.toInt()))
        setOnClickListener { f() }
    }
    private fun bar(pct: Int, color: Int) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        background = bg(if (C.dark) 0xFF33354A.toInt() else 0xFFE3E6F0.toInt(), 6)
        val p = pct.coerceIn(0, 100)
        addView(View(context).apply { background = bg(color, 6) }, LinearLayout.LayoutParams(0, dp(8), p.toFloat()))
        addView(View(context), LinearLayout.LayoutParams(0, dp(8), (100 - p).toFloat()))
        layoutParams = LinearLayout.LayoutParams(-1, dp(8)).apply { setMargins(0, dp(8), 0, dp(8)) }
    }
    private fun sw(t: String, key: String, def: Boolean) = Switch(this).apply {
        text = t; setTextColor(C.text); isChecked = Store.p.getBoolean(key, def)
        setOnCheckedChangeListener { _, c -> Store.p.edit().putBoolean(key, c).apply() }
    }
    private fun seek(label: String, key: String, min: Int, max: Int, def: Int): View {
        val t = tv("$label: ${Store.p.getInt(key, def)}", 14f)
        val s = SeekBar(this).apply {
            this.max = max - min
            progress = Store.p.getInt(key, def) - min
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, v: Int, u: Boolean) {
                    Store.p.edit().putInt(key, v + min).apply(); t.text = "$label: ${v + min}"; preview()
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }
        return LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; addView(t); addView(s) }
    }
    private fun counter(label: String, key: String, def: Int): View {
        val c = tv("${Store.p.getInt(key, def)}", 18f, bold = true).apply { gravity = Gravity.CENTER; minWidth = dp(40) }
        fun set(d: Int) { val v = (Store.p.getInt(key, def) + d).coerceIn(0, 5); Store.p.edit().putInt(key, v).apply(); c.text = "$v" }
        fun small(t: String, col: Int, d: Int) = btn(t, col) { set(d) }.apply {
            setPadding(dp(16), dp(6), dp(16), dp(6)); layoutParams = LinearLayout.LayoutParams(-2, -2)
        }
        return LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(tv(label, 15f), LinearLayout.LayoutParams(0, -2, 1f))
            addView(small("−", C.sub, -1)); addView(c); addView(small("+", C.ACC, 1))
        }
    }
    private fun preview() {
        if (!::prev.isInitialized) return
        prev.setTextColor(Color.rgb(Store.p.getInt("cr", 255), Store.p.getInt("cg", 235), Store.p.getInt("cb", 59)))
        prev.textSize = Store.p.getInt("size", 22).toFloat()
    }

    // ---------- 生命週期 / 外觀 ----------
    private fun isDark() = when (Store.p.getInt("theme", 0)) {
        1 -> false
        2 -> true
        else -> (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    }

    @Suppress("DEPRECATION")
    private fun skin() {
        window.statusBarColor = C.bg; window.navigationBarColor = C.card
        val f = window.decorView.systemUiVisibility
        window.decorView.systemUiVisibility = if (C.dark) f and View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR.inv() else f or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        Store.init(this); Speaker.init(this); C.dark = isDark()
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 1)
        ReminderReceiver.schedule(this)
        show(0)
        if (intent.getBooleanExtra("review", false)) session("複習", reviewQ())
    }

    @Deprecated("") override fun onBackPressed() { if (inSub) show(tab) else super.onBackPressed() }

    private fun level() = Store.p.getString("lvl", "全部") ?: "全部"
    private fun pool(): List<W> = if (level() == "全部") Store.words.toList() else Store.words.filter { it.level == level() }

    private fun show(t: Int) {
        tab = t; inSub = false; h.removeCallbacksAndMessages(null)
        val body = when (t) { 0 -> homeTab(); 1 -> readTab(); 2 -> libTab(); else -> setTab() }
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(C.bg) }
        root.addView(ScrollView(this).apply { addView(body) }, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(nav())
        setContentView(root); skin()
    }

    private fun sub(v: View) { inSub = true; setContentView(ScrollView(this).apply { setBackgroundColor(C.bg); addView(v) }); skin() }

    private fun nav() = LinearLayout(this).apply {
        background = bg(C.card, 0)
        listOf("📚 學習", "🔊 朗讀", "🗂 詞庫", "⚙ 設定").forEachIndexed { i, t ->
            addView(tv(t, 13f, if (i == tab) C.ACC else C.sub, i == tab).apply {
                gravity = Gravity.CENTER; setPadding(0, dp(14), 0, dp(14)); setOnClickListener { show(i) }
            }, LinearLayout.LayoutParams(0, -2, 1f))
        }
    }

    private fun chips(after: () -> Unit): View {
        val items = listOf("全部") + Store.words.map { it.level }.distinct()
        val r = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(10), 0, dp(6)) }
        items.forEach { l ->
            val sel = l == level()
            r.addView(tv(l, 14f, if (sel) Color.WHITE else C.text, sel).apply {
                setPadding(dp(18), dp(8), dp(18), dp(8)); background = bg(if (sel) C.ACC else C.card, 20)
                setOnClickListener { Store.p.edit().putString("lvl", l).apply(); after() }
                layoutParams = LinearLayout.LayoutParams(-2, -2).apply { setMargins(0, 0, dp(8), 0) }
            })
        }
        return HorizontalScrollView(this).apply { addView(r); isHorizontalScrollBarEnabled = false }
    }

    // ---------- 分頁:學習 ----------
    private fun homeTab(): View {
        val b = vbox(20)
        b.addView(tv("德語單字", 30f, bold = true)); b.addView(tv("跟著莉娜在柏林學德語", 14f, C.sub))
        b.addView(chips { show(0) })
        val p = pool(); val now = System.currentTimeMillis()
        if (p.isEmpty()) {
            b.addView(card(tv("還沒有單字", 18f, bold = true), tv("請到「🗂 詞庫」分頁匯入 CSV 詞表。", 14f, C.sub))); return b
        }
        val learned = p.count { it.n > 0 }; val due = p.count { it.n > 0 && it.due <= now }; val avg = p.sumOf { Store.score(it) } / p.size
        b.addView(card(tv("學習進度", 13f, C.sub), tv("已學 $learned / ${p.size}　待複習 $due", 18f, bold = true),
            bar(learned * 100 / p.size, C.GREEN), tv("平均熟練度 $avg%", 13f, C.sub)))
        b.addView(row(tile("🌱 學新詞", "每次 ${Store.p.getInt("newn", 10)} 個", C.GREEN) { session("學新詞", newQ()) },
            tile("🔁 複習", "$due 個待複習", C.ORANGE) { session("複習", reviewQ()) }))
        b.addView(row(tile("📝 測驗", "10 題選擇", C.PURPLE) { quiz() }, tile("📊 熟練度", "由弱到強", C.BLUE) { listPage() }))
        return b
    }

    // ---------- 分頁:朗讀 ----------
    private fun readTab(): View {
        val b = vbox(20)
        b.addView(tv("朗讀", 30f, bold = true)); b.addView(tv("熄屏也能繼續念,接著上次的位置", 14f, C.sub))
        b.addView(chips { show(1) })
        val sc = level()
        b.addView(card(tv("範圍:$sc　接續位置:第 ${Store.p.getInt("pos_$sc", 0) + 1} 個", 14f, C.sub),
            btn("▶ 開始朗讀", C.GREEN) { play() },
            row(btn("■ 停止", C.RED) { stopService(Intent(this, SpeakService::class.java)) },
                btn("↺ 從頭", C.ORANGE) { Store.p.edit().remove("pos_$sc").apply(); show(1) }),
            sw("亂序(不開則接著上次位置)", "shuf", false)))
        b.addView(card(tv("朗讀內容與次數(0 = 不唸)", 14f, C.sub),
            counter("分類(章節名)", "n_cat", 1), counter("德語單字", "n_de", 1), counter("德語拼寫", "n_sp", 1),
            counter("中文意思", "n_zh", 1), counter("英文意思", "n_en", 1), counter("德語例句", "n_ex", 1),
            counter("例句中文", "n_exzh", 1), counter("例句英文", "n_exen", 0)))
        b.addView(card(seek("語速 %", "rate", 50, 150, 85)))
        return b
    }

    private fun play() {
        val p = pool()
        if (p.isEmpty()) { toast("請先匯入詞表"); return }
        if (Store.p.getBoolean("ov", true) && !Settings.canDrawOverlays(this)) {
            toast("請開啟「顯示在其他應用上層」權限,然後回來再按朗讀")
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            return
        }
        val sh = Store.p.getBoolean("shuf", false)
        Store.scope = level(); Store.shuffled = sh
        Store.play = if (sh) p.shuffled() else p
        Store.start = if (sh) 0 else Store.p.getInt("pos_${level()}", 0).coerceIn(0, p.size - 1)
        val i = Intent(this, SpeakService::class.java)
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(i) else startService(i)
    }

    // ---------- 分頁:詞庫 ----------
    private fun libTab(): View {
        val b = vbox(20)
        b.addView(tv("詞庫", 30f, bold = true)); b.addView(tv("匯入詞表,查看每個等級的進度", 14f, C.sub))
        b.addView(btn("📥 匯入詞表 (CSV)", C.ACC) {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply { type = "*/*"; addCategory(Intent.CATEGORY_OPENABLE) }, 1)
        })
        val now = System.currentTimeMillis()
        Store.words.map { it.level }.distinct().forEach { l ->
            val x = Store.words.filter { it.level == l }; val avg = x.sumOf { Store.score(it) } / x.size
            b.addView(card(tv(l, 18f, bold = true),
                tv("共 ${x.size} 詞　已學 ${x.count { it.n > 0 }}　待複習 ${x.count { it.n > 0 && it.due <= now }}", 13f, C.sub),
                bar(avg, C.BLUE), tv("平均熟練度 $avg%", 13f, C.sub)))
        }
        b.addView(btn("📊 熟練度列表(範圍:${level()})", C.PURPLE) { listPage() })
        return b
    }

    override fun onActivityResult(rc: Int, res: Int, d: Intent?) {
        val u: Uri = d?.data ?: return
        val txt = contentResolver.openInputStream(u)!!.bufferedReader().use { it.readText() }
        val et = EditText(this).apply { setText("A1") }
        AlertDialog.Builder(this).setTitle("這份詞表屬於哪個等級?(如 A1、A2)").setView(et)
            .setPositiveButton("匯入") { _, _ ->
                val n = Store.importCsv(txt, et.text.toString().trim().ifEmpty { "A1" })
                toast("已匯入 $n 個詞"); show(2)
            }.show()
    }

    // ---------- 分頁:設定 ----------
    private fun engLabel(l: String): String {
        val p = Store.p.getString("eng_$l", "") ?: ""
        if (p.isEmpty()) return "系統預設"
        val ri = packageManager.queryIntentServices(Intent("android.intent.action.TTS_SERVICE"), 0).firstOrNull { it.serviceInfo.packageName == p }
        return ri?.loadLabel(packageManager)?.toString() ?: p
    }

    private fun pickEngine(l: String) {
        val list = packageManager.queryIntentServices(Intent("android.intent.action.TTS_SERVICE"), 0)
        val pk = listOf("") + list.map { it.serviceInfo.packageName }
        val names = listOf("系統預設") + list.map { it.loadLabel(packageManager).toString() }
        AlertDialog.Builder(this).setTitle("選擇語音引擎").setItems(names.toTypedArray()) { _, w ->
            Store.p.edit().putString("eng_$l", pk[w]).apply(); Speaker.init(this, true); show(3)
        }.show()
    }

    private fun testVoice(l: String) {
        Speaker.done = null
        val t = mapOf("de" to "Guten Tag, ich bin Lena.", "zh" to "你好,我是莉娜。", "en" to "Hello, I am Lena.")[l]!!
        when (Speaker.speak(l, t)) {
            1 -> {}
            0 -> toast("引擎載入中,請稍後再按")
            else -> toast("這個引擎沒有${langs.first { it.first == l }.second}語音資料")
        }
    }

    private fun checkVoices() {
        val s = langs.joinToString("\n") { (l, n) ->
            "$n:" + when (Speaker.state(l)) { 1 -> "✔ 可用"; 0 -> "⏳ 載入中,請稍後再查"; else -> "✘ 缺少語音資料,或引擎不支援" }
        }
        AlertDialog.Builder(this).setTitle("語音檢查").setMessage(s).setPositiveButton("好", null).show()
    }

    private fun openTts() {
        try { startActivity(Intent("com.android.settings.TTS_SETTINGS")) } catch (e: Exception) { startActivity(Intent(Settings.ACTION_SETTINGS)) }
    }

    private fun setTab(): View {
        val b = vbox(20)
        b.addView(tv("設定", 30f, bold = true))
        val eng = card(tv("語音引擎(每種語言可分開選)", 14f, C.sub))
        langs.forEach { (l, n) -> eng.addView(row(btn("$n:${engLabel(l)}", C.ACC) { pickEngine(l) }, btn("🔊 測試", C.PINK) { testVoice(l) })) }
        eng.addView(btn("🔎 檢查語音是否可用", C.BLUE) { checkVoices() })
        eng.addView(btn("⚙ 開啟系統文字轉語音設定", C.sub) { openTts() })
        b.addView(eng)
        b.addView(card(tv("學習", 14f, C.sub), seek("每次學新詞數", "newn", 5, 30, 10)))
        b.addView(card(tv("每日複習提醒", 14f, C.sub),
            Switch(this).apply {
                text = "開啟提醒"; setTextColor(C.text); isChecked = Store.p.getBoolean("rem", false)
                setOnCheckedChangeListener { _, c -> Store.p.edit().putBoolean("rem", c).apply(); ReminderReceiver.schedule(this@MainActivity) }
            },
            btn("⏰ 提醒時間 " + String.format("%02d:%02d", Store.p.getInt("rh", 20), Store.p.getInt("rm", 0)), C.ORANGE) {
                TimePickerDialog(this, { _, hh, mm ->
                    Store.p.edit().putInt("rh", hh).putInt("rm", mm).apply(); ReminderReceiver.schedule(this); show(3)
                }, Store.p.getInt("rh", 20), Store.p.getInt("rm", 0), true).show()
            }))
        prev = tv("Beispiel 範例 example", 22f).apply { setBackgroundColor(Color.parseColor("#555555")); setPadding(dp(12), dp(10), dp(12), dp(10)) }
        b.addView(card(tv("懸浮窗(亮屏時顯示在其他 App 上)", 14f, C.sub), sw("開啟懸浮窗", "ov", true),
            seek("字體大小", "size", 12, 40, 22), seek("顏色 紅", "cr", 0, 255, 255),
            seek("顏色 綠", "cg", 0, 255, 235), seek("顏色 藍", "cb", 0, 255, 59), prev))
        preview()
        val names = listOf("跟隨系統", "淺色", "深色")
        b.addView(card(tv("外觀", 14f, C.sub), btn("🌓 模式:${names[Store.p.getInt("theme", 0)]}(點擊切換)", C.PURPLE) {
            Store.p.edit().putInt("theme", (Store.p.getInt("theme", 0) + 1) % 3).apply(); C.dark = isDark(); show(3)
        }))
        return b
    }

    // ---------- 單字卡(學新詞 / 複習) ----------
    private fun newQ() = pool().filter { it.n == 0 }.take(Store.p.getInt("newn", 10)).toMutableList()
    private fun reviewQ(): MutableList<W> {
        val now = System.currentTimeMillis()
        return pool().filter { it.n > 0 && it.due <= now }.sortedBy { it.box }.take(30).toMutableList()
    }

    private fun say(w: W, ex: Boolean = true, tries: Int = 0) {
        Speaker.done = null
        val d = w.de.replace(Regex("\\(.*?\\)"), "").trim()
        when (Speaker.speak("de", d)) {
            1 -> if (ex) Speaker.speak("de", w.ex, true)
            0 -> if (tries < 6) h.postDelayed({ say(w, ex, tries + 1) }, 500)
            else -> toast("德語語音不可用:請到「設定」選擇支援德語的引擎")
        }
    }

    private fun session(title: String, q: MutableList<W>) {
        if (q.isEmpty()) { toast("目前沒有可學習的單字"); return }
        stopService(Intent(this, SpeakService::class.java))
        cardPage(title, q, 0)
    }

    private fun cardPage(title: String, q: MutableList<W>, i: Int) {
        h.removeCallbacksAndMessages(null)
        if (i >= q.size) { toast("本輪完成!"); show(tab); return }
        val w = q[i]
        val b = vbox(20)
        b.addView(btn("← 返回", C.sub) { show(tab) })
        b.addView(tv("$title  ${i + 1}/${q.size}", 13f, C.sub)); b.addView(bar(i * 100 / q.size, C.GREEN))
        val ans = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fun rate(r: Int) { Store.rate(w, r); if (r == 0) q.add(w); cardPage(title, q, i + 1) }
        b.addView(card(tv(w.cat, 12f, C.sub), tv(w.de, 40f, bold = true).apply { gravity = Gravity.CENTER; setPadding(0, dp(40), 0, dp(24)) },
            btn("🔊 再聽一次", C.PINK) { say(w) }))
        b.addView(btn("顯示答案", C.ACC) {
            ans.removeAllViews()
            ans.addView(card(tv(w.zh, 24f, C.ACC, true), tv(w.en, 15f, C.sub), tv("\n" + w.ex, 17f), tv(w.exZh, 15f, C.sub), tv(w.exEn, 13f, C.sub)))
            ans.addView(row(btn("不認識", C.RED) { rate(0) }, btn("認識", C.BLUE) { rate(1) }, btn("熟悉", C.GREEN) { rate(2) }))
        })
        b.addView(ans)
        sub(b)
        h.postDelayed({ say(w) }, 300)
    }

    // ---------- 測驗 ----------
    private fun quiz() {
        val q = pool().shuffled().take(10)
        if (q.isEmpty()) { toast("請先匯入詞表"); return }
        stopService(Intent(this, SpeakService::class.java))
        quizStep(q, 0, 0)
    }

    private fun quizStep(q: List<W>, i: Int, ok: Int) {
        h.removeCallbacksAndMessages(null)
        if (i >= q.size) { toast("得分 $ok / ${q.size}"); show(tab); return }
        val w = q[i]
        val opts = (Store.words.filter { it.zh != w.zh }.shuffled().take(3) + w).shuffled()
        val b = vbox(20)
        b.addView(btn("← 返回", C.sub) { show(tab) })
        b.addView(tv("測驗 ${i + 1}/${q.size}", 13f, C.sub)); b.addView(bar(i * 100 / q.size, C.PURPLE))
        b.addView(card(tv(w.de, 36f, bold = true).apply { gravity = Gravity.CENTER; setPadding(0, dp(30), 0, dp(30)) }))
        opts.forEach { o ->
            b.addView(btn(o.zh, C.ACC) {
                val c = o === w
                Store.rate(w, if (c) 1 else 0)
                toast(if (c) "✔ 正確" else "✘ 正確答案:${w.zh}")
                quizStep(q, i + 1, if (c) ok + 1 else ok)
            })
        }
        sub(b)
        h.postDelayed({ say(w, false) }, 300)
    }

    // ---------- 熟練度列表(弱→強) ----------
    private fun listPage() {
        inSub = true
        val items = pool().sortedBy { it.box }
        val data = items.map { "${"■".repeat(it.box)}${"□".repeat(6 - it.box)} ${Store.score(it)}%  ${it.de} — ${it.zh}  (學過 ${it.n} 次)" }
        val lv = ListView(this).apply {
            setBackgroundColor(C.bg)
            adapter = object : ArrayAdapter<String>(this@MainActivity, android.R.layout.simple_list_item_1, data) {
                override fun getView(p: Int, v: View?, g: android.view.ViewGroup): View =
                    (super.getView(p, v, g) as TextView).apply { setTextColor(C.text); textSize = 14f }
            }
        }
        val l = vbox(16).apply { setBackgroundColor(C.bg) }
        l.addView(btn("← 返回", C.sub) { show(tab) })
        l.addView(tv("熟練度列表(弱→強)　${items.size} 詞", 14f, C.sub))
        l.addView(lv, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(l); skin()
    }
}
