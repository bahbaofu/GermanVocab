package com.example.germanvocab

import android.app.Activity
import android.app.AlertDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.view.View
import android.widget.*
import java.util.Locale

class MainActivity : Activity() {
    private lateinit var info: TextView
    private lateinit var sp: Spinner
    private lateinit var shuf: CheckBox
    private lateinit var prev: TextView
    private var tts: TextToSpeech? = null
    private var inSub = false
    private val h = Handler(Looper.getMainLooper())

    private fun btn(t: String, f: () -> Unit) = Button(this).apply { text = t; setOnClickListener { f() } }
    private fun tv(t: String, sz: Float = 18f) = TextView(this).apply { text = t; textSize = sz; setPadding(0, 12, 0, 12) }
    private fun row(vararg b: View) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        b.forEach { addView(it, LinearLayout.LayoutParams(0, -2, 1f)) }
    }
    private fun page() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(48, 64, 48, 48) }
    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        Store.init(this)
        tts = TextToSpeech(this) {}
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 1)
        ReminderReceiver.schedule(this)
        home()
        if (intent.getBooleanExtra("review", false)) session("複習", reviewQ())
    }

    override fun onDestroy() { tts?.shutdown(); super.onDestroy() }
    @Deprecated("") override fun onBackPressed() { if (inSub) home() else super.onBackPressed() }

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

    private fun preview() {
        if (!::prev.isInitialized) return
        prev.setTextColor(Color.rgb(Store.p.getInt("cr", 255), Store.p.getInt("cg", 235), Store.p.getInt("cb", 59)))
        prev.textSize = Store.p.getInt("size", 22).toFloat()
    }

    private fun pool(): List<W> {
        val l = sp.selectedItem as? String ?: "全部"
        return if (l == "全部") Store.words.toList() else Store.words.filter { it.level == l }
    }

    // ---------- 主畫面 ----------
    private fun home() {
        inSub = false
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(32, 48, 32, 32) }
        setContentView(ScrollView(this).apply { addView(root) })
        sp = Spinner(this)
        shuf = CheckBox(this).apply { text = "亂序(不勾選則接著上次的位置)" }
        info = tv("", 14f)
        val lv = Store.words.map { it.level }.distinct()
        val items = listOf("全部") + lv
        sp.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, items)
        sp.setSelection(items.indexOf(Store.p.getString("lvl", "全部")).coerceAtLeast(0))
        sp.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(a: AdapterView<*>?, v: View?, pos: Int, id: Long) { Store.p.edit().putString("lvl", items[pos]).apply() }
            override fun onNothingSelected(a: AdapterView<*>?) {}
        }
        root.addView(btn("匯入詞表 (CSV)") {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply { type = "*/*"; addCategory(Intent.CATEGORY_OPENABLE) }, 1)
        })
        root.addView(tv("範圍(朗讀/學習/測驗):")); root.addView(sp); root.addView(shuf)
        root.addView(row(btn("▶ 朗讀") { play() }, btn("■ 停止") { stopService(Intent(this, SpeakService::class.java)) },
            btn("↺ 從頭") { Store.p.edit().remove("pos_" + (sp.selectedItem as? String ?: "全部")).apply(); toast("朗讀進度已重置") }))
        root.addView(row(btn("學新詞") { session("學新詞", newQ()) }, btn("複習") { session("複習", reviewQ()) }))
        root.addView(row(btn("測驗") { quiz() }, btn("熟練度列表") { listPage() }))
        root.addView(seek("語速 %", "rate", 50, 150, 85))
        root.addView(seek("每次學新詞數", "newn", 5, 30, 10))
        root.addView(CheckBox(this).apply {
            text = "每日複習提醒"; isChecked = Store.p.getBoolean("rem", false)
            setOnCheckedChangeListener { _, c -> Store.p.edit().putBoolean("rem", c).apply(); ReminderReceiver.schedule(this@MainActivity) }
        })
        root.addView(btn("提醒時間: " + String.format("%02d:%02d", Store.p.getInt("rh", 20), Store.p.getInt("rm", 0))) {
            TimePickerDialog(this, { _, hh, mm ->
                Store.p.edit().putInt("rh", hh).putInt("rm", mm).apply(); ReminderReceiver.schedule(this); home()
            }, Store.p.getInt("rh", 20), Store.p.getInt("rm", 0), true).show()
        })
        root.addView(CheckBox(this).apply {
            text = "懸浮窗(亮屏時顯示在其他 App 上)"; isChecked = Store.p.getBoolean("ov", true)
            setOnCheckedChangeListener { _, c -> Store.p.edit().putBoolean("ov", c).apply() }
        })
        root.addView(seek("懸浮字體大小", "size", 12, 40, 22))
        root.addView(seek("字體顏色 紅", "cr", 0, 255, 255))
        root.addView(seek("字體顏色 綠", "cg", 0, 255, 235))
        root.addView(seek("字體顏色 藍", "cb", 0, 255, 59))
        prev = tv("Beispiel 範例 example", 22f).apply { setBackgroundColor(Color.parseColor("#555555")) }
        root.addView(prev); preview()
        val now = System.currentTimeMillis()
        info.text = if (lv.isEmpty()) "尚未匯入詞表" else lv.joinToString("\n") { l ->
            val x = Store.words.filter { it.level == l }
            "$l:共 ${x.size} 詞,已學 ${x.count { it.n > 0 }},平均熟練度 ${x.sumOf { Store.score(it) } / x.size}%,待複習 ${x.count { it.n > 0 && it.due <= now }}"
        }
        root.addView(info)
    }

    override fun onActivityResult(rc: Int, res: Int, d: Intent?) {
        val u: Uri = d?.data ?: return
        val txt = contentResolver.openInputStream(u)!!.bufferedReader().use { it.readText() }
        val et = EditText(this).apply { setText("A1") }
        AlertDialog.Builder(this).setTitle("這份詞表屬於哪個等級?(如 A1、A2)").setView(et)
            .setPositiveButton("匯入") { _, _ ->
                val n = Store.importCsv(txt, et.text.toString().trim().ifEmpty { "A1" })
                toast("已匯入 $n 個詞"); home()
            }.show()
    }

    // ---------- 熄屏朗讀 ----------
    private fun play() {
        val p = pool()
        if (p.isEmpty()) { toast("請先匯入詞表"); return }
        if (Store.p.getBoolean("ov", true) && !Settings.canDrawOverlays(this)) {
            toast("請開啟「顯示在其他應用上層」權限,然後回來再按朗讀")
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            return
        }
        val sc = sp.selectedItem as? String ?: "全部"
        Store.scope = sc; Store.shuffled = shuf.isChecked
        Store.play = if (shuf.isChecked) p.shuffled() else p
        Store.start = if (shuf.isChecked) 0 else Store.p.getInt("pos_$sc", 0).coerceIn(0, p.size - 1)
        val i = Intent(this, SpeakService::class.java)
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(i) else startService(i)
    }

    // ---------- 單字卡(學新詞 / 複習) ----------
    private fun newQ() = pool().filter { it.n == 0 }.take(Store.p.getInt("newn", 10)).toMutableList()
    private fun reviewQ(): MutableList<W> {
        val now = System.currentTimeMillis()
        return pool().filter { it.n > 0 && it.due <= now }.sortedBy { it.box }.take(30).toMutableList()
    }

    private fun say(w: W, ex: Boolean = true) {
        val t = tts ?: return
        t.language = Locale.GERMAN
        t.setSpeechRate(Store.p.getInt("rate", 85) / 100f)
        t.speak(w.de.replace(Regex("\\(.*?\\)"), "").trim(), TextToSpeech.QUEUE_FLUSH, null, "a")
        if (ex) t.speak(w.ex, TextToSpeech.QUEUE_ADD, null, "b")
    }

    private fun session(title: String, q: MutableList<W>) {
        if (q.isEmpty()) { toast("目前沒有可學習的單字"); return }
        stopService(Intent(this, SpeakService::class.java))
        card(title, q, 0)
    }

    private fun card(title: String, q: MutableList<W>, i: Int) {
        inSub = true
        if (i >= q.size) { toast("本輪完成!"); home(); return }
        val w = q[i]
        val l = page().apply { gravity = Gravity.CENTER_HORIZONTAL }
        l.addView(tv("$title  ${i + 1}/${q.size}\n${w.cat}", 13f))
        l.addView(tv(w.de, 38f).apply { gravity = Gravity.CENTER; setPadding(0, 80, 0, 40) })
        l.addView(btn("🔊 再聽一次") { say(w) })
        val ans = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fun rate(r: Int) { Store.rate(w, r); if (r == 0) q.add(w); card(title, q, i + 1) }
        l.addView(btn("顯示答案") {
            ans.removeAllViews()
            ans.addView(tv("${w.zh}\n${w.en}\n\n${w.ex}\n${w.exZh}", 20f))
            ans.addView(row(btn("不認識") { rate(0) }, btn("認識") { rate(1) }, btn("熟悉") { rate(2) }))
        })
        l.addView(ans)
        l.addView(btn("← 返回") { home() })
        setContentView(ScrollView(this).apply { addView(l) })
        h.postDelayed({ say(w) }, 400)
    }

    // ---------- 測驗 ----------
    private fun quiz() {
        val q = pool().shuffled().take(10)
        if (q.isEmpty()) { toast("請先匯入詞表"); return }
        stopService(Intent(this, SpeakService::class.java))
        quizStep(q, 0, 0)
    }

    private fun quizStep(q: List<W>, i: Int, ok: Int) {
        inSub = true
        if (i >= q.size) { toast("得分 $ok / ${q.size}"); home(); return }
        val w = q[i]
        val opts = (Store.words.filter { it.zh != w.zh }.shuffled().take(3) + w).shuffled()
        val l = page()
        l.addView(tv("測驗 ${i + 1}/${q.size}", 13f)); l.addView(tv(w.de, 34f))
        opts.forEach { o ->
            l.addView(btn(o.zh) {
                val c = o === w
                Store.rate(w, if (c) 1 else 0)
                toast(if (c) "✔ 正確" else "✘ 正確答案:${w.zh}")
                quizStep(q, i + 1, if (c) ok + 1 else ok)
            })
        }
        l.addView(btn("← 返回") { home() })
        setContentView(ScrollView(this).apply { addView(l) })
        h.postDelayed({ say(w, false) }, 300)
    }

    // ---------- 熟練度列表(弱→強) ----------
    private fun listPage() {
        inSub = true
        val items = pool().sortedBy { it.box }
        val lv = ListView(this)
        lv.adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, items.map {
            "${"■".repeat(it.box)}${"□".repeat(6 - it.box)} ${Store.score(it)}%  ${it.de} — ${it.zh}  (學過 ${it.n} 次)"
        })
        val l = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(24, 48, 24, 24) }
        l.addView(btn("← 返回") { home() })
        l.addView(tv("熟練度列表(由弱到強),共 ${items.size} 詞", 14f))
        l.addView(lv, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(l)
    }
}
