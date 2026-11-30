package com.example.germanvocab

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.provider.Settings
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.*

class MainActivity : Activity() {
    private lateinit var root: LinearLayout
    private lateinit var info: TextView
    private lateinit var box: LinearLayout
    private lateinit var sp: Spinner
    private lateinit var shuf: CheckBox
    private lateinit var prev: TextView

    private fun btn(t: String, f: () -> Unit) = Button(this).apply { text = t; setOnClickListener { f() } }
    private fun tv(t: String, sz: Float = 18f) = TextView(this).apply { text = t; textSize = sz; setPadding(0, 12, 0, 12) }
    private fun row(vararg b: View) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        b.forEach { addView(it, LinearLayout.LayoutParams(0, -2, 1f)) }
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

    private fun preview() {
        if (!::prev.isInitialized) return
        prev.setTextColor(Color.rgb(Store.p.getInt("cr", 255), Store.p.getInt("cg", 235), Store.p.getInt("cb", 59)))
        prev.textSize = Store.p.getInt("size", 22).toFloat()
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        Store.init(this)
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 1)
        root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(32, 48, 32, 32) }
        setContentView(ScrollView(this).apply { addView(root) })
        sp = Spinner(this)
        shuf = CheckBox(this).apply { text = "亂序" }
        info = tv("", 14f)
        box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(btn("匯入詞表 (CSV)") {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply { type = "*/*"; addCategory(Intent.CATEGORY_OPENABLE) }, 1)
        })
        root.addView(tv("朗讀/學習範圍:"))
        root.addView(sp); root.addView(shuf)
        root.addView(row(btn("▶ 朗讀") { play() }, btn("■ 停止") { stopService(Intent(this, SpeakService::class.java)) }))
        root.addView(row(btn("單字卡") { cards() }, btn("測驗") { quiz() }))
        root.addView(seek("語速 %", "rate", 50, 150, 85))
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
        root.addView(info); root.addView(box)
        refresh()
    }

    override fun onActivityResult(rc: Int, res: Int, d: Intent?) {
        val u: Uri = d?.data ?: return
        val txt = contentResolver.openInputStream(u)!!.bufferedReader().use { it.readText() }
        val et = EditText(this).apply { setText("A1") }
        AlertDialog.Builder(this).setTitle("這份詞表屬於哪個等級?(如 A1、A2)").setView(et)
            .setPositiveButton("匯入") { _, _ ->
                val n = Store.importCsv(txt, et.text.toString().trim().ifEmpty { "A1" })
                toast("已匯入 $n 個詞"); refresh()
            }.show()
    }

    private fun pool(): List<W> {
        val l = sp.selectedItem as? String ?: "全部"
        return if (l == "全部") Store.words.toList() else Store.words.filter { it.level == l }
    }

    private fun refresh() {
        val keep = sp.selectedItemPosition.coerceAtLeast(0)
        val lv = Store.words.map { it.level }.distinct()
        sp.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, listOf("全部") + lv)
        sp.setSelection(keep.coerceAtMost(lv.size))
        val now = System.currentTimeMillis()
        info.text = if (lv.isEmpty()) "尚未匯入詞表" else lv.joinToString("\n") { l ->
            val x = Store.words.filter { it.level == l }
            "$l:${x.size} 詞,平均熟練度 ${x.sumOf { Store.score(it) } / x.size}%,待複習 ${x.count { it.due <= now }}"
        }
        box.removeAllViews()
    }

    private fun play() {
        val p = pool()
        if (p.isEmpty()) { toast("請先匯入詞表"); return }
        if (Store.p.getBoolean("ov", true) && !Settings.canDrawOverlays(this)) {
            toast("請開啟「顯示在其他應用上層」權限,然後回來再按朗讀")
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            return
        }
        Store.play = if (shuf.isChecked) p.shuffled() else p
        val i = Intent(this, SpeakService::class.java)
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(i) else startService(i)
    }

    private fun cards() {
        val now = System.currentTimeMillis()
        card(pool().sortedWith(compareBy<W>({ if (it.due <= now) 0 else 1 }, { it.box })).take(20), 0)
    }

    private fun card(q: List<W>, i: Int) {
        box.removeAllViews()
        if (i >= q.size) { refresh(); toast("本輪完成"); return }
        val w = q[i]
        box.addView(tv("${i + 1}/${q.size}  [${w.level}] ${w.cat}", 12f))
        box.addView(tv(w.de, 30f)); box.addView(tv(w.pr, 14f))
        box.addView(btn("顯示答案") {
            box.removeViewAt(box.childCount - 1)
            box.addView(tv("${w.zh}\n${w.en}\n\n${w.ex}\n${w.exEn}"))
            box.addView(row(btn("不認識") { Store.rate(w, false); card(q, i + 1) }, btn("認識") { Store.rate(w, true); card(q, i + 1) }))
        })
    }

    private fun quiz() = quizStep(pool().shuffled().take(10), 0, 0)

    private fun quizStep(q: List<W>, i: Int, ok: Int) {
        box.removeAllViews()
        if (i >= q.size) { refresh(); Toast.makeText(this, "得分 $ok / ${q.size}", Toast.LENGTH_LONG).show(); return }
        val w = q[i]
        val opts = Store.words.filter { it.zh != w.zh }.shuffled().take(3) + w
        box.addView(tv("${i + 1}/${q.size}", 12f)); box.addView(tv(w.de, 30f))
        opts.shuffled().forEach { o ->
            box.addView(btn(o.zh) {
                val c = o === w
                Store.rate(w, c)
                toast(if (c) "✔ 正確" else "✘ 正確答案:${w.zh}")
                quizStep(q, i + 1, if (c) ok + 1 else ok)
            })
        }
    }
}
