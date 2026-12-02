package com.example.germanvocab

import android.content.Context
import android.content.SharedPreferences
import java.io.File

// box 0-6 = Leitner 熟練度等級;due = 下次複習時間
data class W(val level: String, val cat: String, val de: String, val pr: String, val zh: String,
             val en: String, val ex: String, val exEn: String, var box: Int = 0, var due: Long = 0L, val exZh: String = "", var n: Int = 0, var last: Long = 0L)

object Store {
    val words = mutableListOf<W>()
    var play: List<W> = emptyList()
    var scope = "全部"
    var shuffled = false
    var start = 0
    private var f: File? = null
    lateinit var p: SharedPreferences
    private val days = intArrayOf(0, 1, 2, 4, 8, 16, 32)

    fun init(c: Context) {
        if (f != null) return
        p = c.getSharedPreferences("gv", 0)
        f = File(c.filesDir, "words.tsv")
        f!!.takeIf { it.exists() }?.readLines()?.forEach {
            val p = it.split("\t")
            if (p.size >= 10) words.add(W(p[0], p[1], p[2], p[3], p[4], p[5], p[6], p[7], p[8].toInt(), p[9].toLong(), p.getOrElse(10) { "" }, p.getOrNull(11)?.toIntOrNull() ?: 0, p.getOrNull(12)?.toLongOrNull() ?: 0L))
        }
    }

    fun save() {
        f?.writeText(words.joinToString("\n") {
            listOf(it.level, it.cat, it.de, it.pr, it.zh, it.en, it.ex, it.exEn, it.box, it.due, it.exZh, it.n, it.last).joinToString("\t")
        })
    }

    fun score(w: W) = w.box * 100 / 6

    // 答對升一級,間隔 1/2/4/8/16/32 天;答錯降兩級並立刻再出現
    // r: 0=不認識(降兩級) 1=認識(升一級) 2=熟悉(升兩級)
    fun rate(w: W, r: Int) {
        w.box = when (r) { 0 -> maxOf(w.box - 2, 0); 1 -> minOf(w.box + 1, 6); else -> minOf(w.box + 2, 6) }
        w.due = if (r == 0) 0L else System.currentTimeMillis() + days[w.box] * 86400000L
        w.n++; w.last = System.currentTimeMillis()
        save()
    }

    private fun parse(t: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val sb = StringBuilder()
        var q = false
        var i = 0
        val s = t.trimStart('\uFEFF')
        while (i < s.length) {
            val ch = s[i]
            when {
                q && ch == '"' && i + 1 < s.length && s[i + 1] == '"' -> { sb.append('"'); i++ }
                ch == '"' -> q = !q
                !q && ch == ',' -> { row.add(sb.toString()); sb.clear() }
                !q && ch == '\n' -> { row.add(sb.toString().trimEnd('\r')); sb.clear(); rows.add(row); row = mutableListOf() }
                else -> sb.append(ch)
            }
            i++
        }
        if (sb.isNotEmpty() || row.isNotEmpty()) { row.add(sb.toString()); rows.add(row) }
        return rows
    }

    // CSV 欄位順序:德語,讀音,中文,英文,例句,例句英文翻譯,分類,例句中文翻譯(可省略)
    fun importCsv(text: String, level: String): Int {
        val old = words.filter { it.level == level }.associateBy { it.de }
        words.removeAll { it.level == level }
        var n = 0
        for (r in parse(text)) {
            if (r.size < 6) continue
            fun c(i: Int) = r.getOrElse(i) { "" }.replace("\t", " ").replace("\n", " ").trim()
            val o = old[c(0)]
            words.add(W(level, c(6), c(0), c(1), c(2), c(3), c(4), c(5), o?.box ?: 0, o?.due ?: 0L, c(7), o?.n ?: 0, o?.last ?: 0L))
            n++
        }
        save()
        return n
    }
}
