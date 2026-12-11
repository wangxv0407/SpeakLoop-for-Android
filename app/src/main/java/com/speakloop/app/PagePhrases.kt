package com.speakloop.app

import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.RelativeSizeSpan
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.appcompat.app.AlertDialog
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/**
 * 第一屏：短语库。
 *
 * 顺序是「今天练得怎么样 → 有哪些短语」，所以顶部先放今日进度卡，
 * 下面才按日期分组。分组的意义是回看「我哪天加了什么」，
 * 所以默认只收「本周更早」和「更早」，今天和昨天不用点开就能看到。
 */
class PagePhrases(private val host: MainActivity) {

    private class Bucket(
        val key: String,
        val title: String,
        val subtitle: String,
        val items: List<Phrase>
    )

    val view: View

    private lateinit var scroll: ScrollView
    private lateinit var body: LinearLayout
    private val collapsed = mutableSetOf("week", "older")

    /** 列表筛选：0 全部 / 1 没练过 / 2 已练 */
    private var filter = 0

    private fun dp(v: Int) = host.dp(v)

    init {
        scroll = ScrollView(host).apply {
            isVerticalScrollBarEnabled = false
            clipToPadding = false
        }
        body = LinearLayout(host).apply {
            orientation = LinearLayout.VERTICAL
            // 底部留出 FAB 的高度：滚到底时最后一条不能被「加短语」压住
            setPadding(dp(16), dp(12), dp(16), dp(92))
        }
        scroll.addView(body)

        // 悬浮按钮必须盖在滚动区之上，所以整页包一层 FrameLayout。
        // 原来把「＋」塞在标题行右侧（38dp），一是小、二是单手够不到屏幕右上角。
        val wrap = FrameLayout(host).apply {
            addView(
                scroll,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            )
            addView(buildFab())
        }
        view = wrap
        refresh()
    }

    fun refresh() {
        val keepY = if (::body.isInitialized) scroll.scrollY else 0
        val db = Db(host)
        val phrases: List<Phrase>
        val todayCount: Int
        val goal: Int
        val total: Int
        try {
            phrases = db.all()
            todayCount = db.playedCountOn(Fmt.key(Fmt.today()))
            goal = host.prefs.getInt("dailyGoal", 5)
            total = phrases.size
        } finally {
            db.close()
        }

        body.removeAllViews()
        body.addView(buildHeader())
        body.addView(buildProgressCard(todayCount, goal, phrases), W.margin(host, top = 14))

        if (phrases.isEmpty()) {
            body.addView(buildEmpty(), W.margin(host, top = 60))
        } else {
            body.addView(buildFilterRow(), W.margin(host, top = 14))
            val shown = when (filter) {
                1 -> phrases.filter { it.playCount == 0 }
                2 -> phrases.filter { it.playCount > 0 }
                else -> phrases
            }
            if (shown.isEmpty()) {
                body.addView(
                    Ui.text(
                        host,
                        if (filter == 1) "没有没练过的了，去「复习」走一轮" else "还没有练过的",
                        Ui.T.SUB, Ui.MUTED
                    ).apply { gravity = Gravity.CENTER },
                    W.margin(host, top = 24)
                )
            } else {
                body.addView(
                    buildLibraryLabel(shown.size),
                    W.margin(host, top = 18)
                )
                renderGroups(shown)
                body.addView(
                    Ui.text(host, "点开可跟读 · 长按可改可删", Ui.T.CAP, Ui.MUTED).apply {
                        gravity = Gravity.CENTER
                    },
                    W.margin(host, top = 14)
                )
            }
        }
        // 恢复滚动位置时必须按新内容高度夹一下：页面切走期间复习会改 play_count，
        // 列表按次数重排、总高度变了，旧的 scrollY 可能已经落在内容之外 —— 那一片就是空白。
        scroll.post {
            val max = (body.height - scroll.height).coerceAtLeast(0)
            scroll.scrollTo(0, if (keepY > 0) keepY.coerceAtMost(max) else 0)
        }
    }

    // ---------- 顶部 ----------

    private fun buildHeader(): View {
        val col = LinearLayout(host).apply { orientation = LinearLayout.VERTICAL }
        col.addView(
            Ui.text(host, Fmt.textWithWeek(Fmt.today()), Ui.T.SUB, Ui.DIM)
        )
        col.addView(
            Ui.text(host, "短语库", Ui.T.H1, Ui.FG, true)
                .apply { letterSpacing = -0.01f },
            W.margin(host, top = 2)
        )
        return col
    }

    /**
     * 「加短语」用扩展状态悬浮按钮（56dp 高、图标 + 文字），放在右下角。
     *
     * 它做两件原来那个 38dp 白圆没做到的事：
     * 1. 高度 56dp 落在右手拇指自然扫过的区域，单手就能按到，不用够屏幕右上角；
     * 2. 带「加短语」三个字，不靠一个孤零零的加号让人猜。
     *
     * 这是本页唯一的主操作，所以它是整页唯一一块满色（靛蓝实心），
     * 其余彩色都收在淡底里 —— 一屏只能有一个视觉焦点。
     */
    private fun buildFab(): View {
        val row = LinearLayout(host).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(20), dp(16), dp(22), dp(16))
            background = Ui.ripple(
                host, 18, Ui.ACCENT, 0, Ui.STROKE, 0x40FFFFFF
            )
            // 浮起来才像「浮」在上面；阴影只有这一层，不做叠加
            elevation = dp(6).toFloat()
            isClickable = true
            contentDescription = "添加短语"
            setOnClickListener { host.showAddDialog() }
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(56)
            ).apply {
                gravity = Gravity.END or Gravity.BOTTOM
                rightMargin = dp(18)
                // 底栏是悬空胶囊，按钮再压上去会挤成一团，往上让出一点
                bottomMargin = dp(18)
            }
        }
        row.addView(Ui.icon(host, R.drawable.ic_add, Ui.ON_ACCENT, 20).apply {
            layoutParams = LinearLayout.LayoutParams(dp(20), dp(20)).apply {
                rightMargin = dp(8)
            }
        })
        row.addView(Ui.text(host, "加短语", 15f, Ui.ON_ACCENT, true))
        return row
    }

    // ---------- 今日进度卡 ----------

    /**
     * 今日进度：三格彩色 KPI（今日 / 连续 / 总数）+ 一行「还差几条 · 去复习」。
     *
     * 原来是大数字 + 进度条 + 分隔线 + 三行小字，占了小半屏；现在压成三格并排，
     * 颜色分别对应「练习 / 成就 / 数据」三个语义，一眼能分出哪格是什么。
     */
    private fun buildProgressCard(todayCount: Int, goal: Int, phrases: List<Phrase>): View {
        val today = Fmt.today()
        val weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val thisWeek = phrases.count {
            val d = dateOf(it)
            !d.isBefore(weekStart) && !d.isAfter(today)
        }

        val col = LinearLayout(host).apply { orientation = LinearLayout.VERTICAL }
        val row = LinearLayout(host).apply { orientation = LinearLayout.HORIZONTAL }
        row.addView(
            kpiCell("今日", "$todayCount", "/$goal", Ui.ACCENT, Ui.ACCENT_SOFT),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )
        row.addView(
            kpiCell("连续", "${streakOf(phrases)}", "天", Ui.AMBER, Ui.AMBER_SOFT),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(8)
            }
        )
        row.addView(
            kpiCell("总数", "${phrases.size}", "条", Ui.TEAL, Ui.TEAL_SOFT),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(8)
            }
        )
        col.addView(row)

        val left = (goal - todayCount).coerceAtLeast(0)
        val foot = LinearLayout(host).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        foot.addView(
            Ui.text(
                host,
                if (left > 0) "还差 $left 条 · 本周 +$thisWeek" else "今天已达成 · 本周 +$thisWeek",
                Ui.T.CAP, if (left > 0) Ui.MUTED else Ui.GOOD_INK
            ),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )
        foot.addView(
            Ui.text(host, "去复习 →", Ui.T.CAP, Ui.ACCENT, true).apply {
                isClickable = true
                setOnClickListener { host.goTab(2) }
            }
        )
        col.addView(foot, W.margin(host, top = 10))
        return col
    }

    /** 一格彩色 KPI：淡底 + 小标签 + 大数字（单位降一号）。 */
    private fun kpiCell(label: String, value: String, unit: String, color: Int, fill: Int): View {
        val box = LinearLayout(host).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(11), dp(12), dp(11))
            background = Ui.shape(host, 14, fill)
        }
        box.addView(Ui.text(host, label, Ui.T.CAP, color))
        val sb = SpannableStringBuilder(value)
        val start = sb.length
        sb.append(unit)
        sb.setSpan(
            RelativeSizeSpan(0.6f), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        )
        box.addView(
            Ui.text(host, sb, 19f, color, true).apply {
                setPadding(0, dp(5), 0, 0)
                letterSpacing = -0.02f
            }
        )
        return box
    }

    /** 筛选胶囊：0 全部 / 1 没练过 / 2 已练。短语过百之后靠它找人。 */
    private fun buildFilterRow(): View {
        val row = LinearLayout(host).apply { orientation = LinearLayout.HORIZONTAL }
        listOf("全部", "没练过", "已练").forEachIndexed { i, label ->
            val pill = Ui.pill(host, label, filter == i) {
                if (filter != i) {
                    filter = i
                    refresh()
                }
            }
            if (i > 0) row.addView(pill, W.margin(host, left = 8)) else row.addView(pill)
        }
        return row
    }

    private fun cellParams(weight: Float) = LinearLayout.LayoutParams(
        0, ViewGroup.LayoutParams.WRAP_CONTENT, weight
    )

    private fun statCell(k: String, v: String): View {
        val col = LinearLayout(host).apply { orientation = LinearLayout.VERTICAL }
        col.addView(Ui.text(host, k, Ui.T.CAP, Ui.MUTED))
        col.addView(
            Ui.text(host, v, Ui.T.BODY, Ui.FG, true).apply { setPadding(0, dp(2), 0, 0) }
        )
        return col
    }

    /** 连续记录天数按「加短语的日期」算，和统计页按练习算的口径不同。 */
    private fun streakOf(phrases: List<Phrase>): Int {
        val days = phrases.map { dateOf(it) }.toSet()
        if (days.isEmpty()) return 0
        val today = Fmt.today()
        var cursor = if (days.contains(today)) today else today.minusDays(1)
        var n = 0
        while (days.contains(cursor)) {
            n++
            cursor = cursor.minusDays(1)
        }
        return n
    }

    // ---------- 分组 ----------

    private fun buildLibraryLabel(total: Int): View {
        val row = LinearLayout(host).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        row.addView(
            Ui.text(host, "短语库", Ui.T.SUB, Ui.FG, true),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )
        row.addView(Ui.text(host, "$total 条", Ui.T.CAP, Ui.MUTED))
        return row
    }

    private fun renderGroups(phrases: List<Phrase>) {
        val buckets = buildBuckets(phrases)
        buckets.forEachIndexed { i, b ->
            val open = !collapsed.contains(b.key)
            body.addView(groupHeader(b, open), W.margin(host, top = if (i == 0) 12 else 16))
            if (!open) return@forEachIndexed

            val card = W.card(host)
            b.items.forEachIndexed { idx, p ->
                if (idx > 0) card.addView(Ui.divider(host, 28))
                card.addView(phraseRow(p))
            }
            body.addView(card, W.margin(host, top = 8))
        }
    }

    private fun groupHeader(b: Bucket, open: Boolean): View {
        val row = LinearLayout(host).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), 0, dp(4), 0)
            isClickable = true
            setOnClickListener {
                if (!collapsed.remove(b.key)) collapsed.add(b.key)
                refresh()
            }
        }
        row.addView(Ui.text(host, b.title, Ui.T.SUB, Ui.FG, true))
        row.addView(
            Ui.text(host, b.subtitle, Ui.T.CAP, Ui.MUTED).apply { setPadding(dp(8), 0, 0, 0) }
        )
        row.addView(View(host), LinearLayout.LayoutParams(0, 1, 1f))
        row.addView(Ui.text(host, "${b.items.size} 条", Ui.T.CAP, Ui.MUTED))
        row.addView(
            Ui.icon(
                host,
                if (open) R.drawable.ic_chevron_down else R.drawable.ic_chevron,
                Ui.MUTED,
                12
            ),
            LinearLayout.LayoutParams(dp(12), dp(12)).apply { leftMargin = dp(5) }
        )
        return row
    }

    private fun phraseRow(p: Phrase): View {
        val row = LinearLayout(host).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(12), dp(12), dp(12))
            background = Ui.ripple(host, 16, Ui.SURFACE, 0, Ui.STROKE)
            isClickable = true
            setOnClickListener { host.openDetail(p.id) }
            setOnLongClickListener {
                showRowMenu(p)
                true
            }
        }

        // 左缘一道 3dp 色条代替原来的首字母方块：不占横向宽度，颜色直接表达练习量
        row.addView(Ui.edgeBar(host, countColor(p.playCount), 34))

        val col = LinearLayout(host).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(11), 0, dp(10), 0)
        }
        col.addView(Ui.text(host, p.phrase, Ui.T.BODY, Ui.FG, true))
        if (p.meaning.isNotBlank()) {
            col.addView(
                Ui.text(host, p.meaning, Ui.T.SUB, Ui.DIM).apply {
                    setPadding(0, dp(3), 0, 0)
                    maxLines = 1
                    ellipsize = android.text.TextUtils.TruncateAt.END
                }
            )
        }
        row.addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        val chip = countChipColors(p.playCount)
        row.addView(
            Ui.chip(host, if (p.playCount > 0) "${p.playCount} 次" else "未练", chip.first, chip.second)
        )
        return row
    }

    /**
     * 左缘色条：练过就是橙，没练过是描边灰。
     *
     * 早先是「练得越多换一种颜色」（琥珀→青绿），但颜色一旦表达数量，一屏二十行就成了
     * 调色盘，也说不清哪个色到底代表几次。现在只回答一个问题：练过没有。
     * 次数交给右边那枚胶囊，那里有数字，不需要再用颜色说一遍。
     */
    private fun countColor(n: Int): Int = if (n <= 0) Ui.STROKE else Ui.GOOD

    private fun countChipColors(n: Int): Pair<Int, Int> =
        if (n <= 0) Ui.MUTED to Ui.SURFACE_2 else Ui.GOOD_INK to Ui.GOOD_SOFT

    private fun buildEmpty(): View {
        val col = LinearLayout(host).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }
        col.addView(
            Ui.text(host, "还没有短语", Ui.T.TITLE, Ui.FG, true).apply { gravity = Gravity.CENTER }
        )
        col.addView(
            Ui.text(host, "点右下角「加短语」\nAI 会顺手补上释义、例句和情景对话", Ui.T.SUB, Ui.MUTED)
                .apply {
                    gravity = Gravity.CENTER
                    setPadding(0, dp(8), 0, 0)
                    setLineSpacing(dp(5).toFloat(), 1f)
                }
        )
        return col
    }

    // ---------- 分组计算 ----------

    private fun dateOf(p: Phrase): LocalDate =
        Instant.ofEpochMilli(if (p.createdAt > 0L) p.createdAt else 0L)
            .atZone(Fmt.zone())
            .toLocalDate()

    /**
     * 分桶只比日期，不比时间戳：跨时区、夏令时交给 java.time 处理。
     * 用 SQL 的 date(...,'unixepoch','localtime') 在边界上会偏一天。
     */
    private fun buildBuckets(phrases: List<Phrase>): List<Bucket> {
        val today = Fmt.today()
        val yesterday = today.minusDays(1)
        val weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

        val groups = LinkedHashMap<String, MutableList<Phrase>>()
        val days = HashMap<String, MutableList<LocalDate>>()
        for (p in phrases.sortedByDescending { it.createdAt }) {
            val d = dateOf(p)
            val key = when {
                d.isEqual(today) -> "today"
                d.isEqual(yesterday) -> "yesterday"
                !d.isBefore(weekStart) -> "week"
                else -> "older"
            }
            groups.getOrPut(key) { ArrayList() }.add(p)
            days.getOrPut(key) { ArrayList() }.add(d)
        }

        val out = ArrayList<Bucket>()
        for (key in listOf("today", "yesterday", "week", "older")) {
            val items = groups[key] ?: continue
            val ds = days[key] ?: continue
            val sorted = ds.sorted()
            val title = when (key) {
                "today" -> "今天"
                "yesterday" -> "昨天"
                "week" -> "本周更早"
                else -> "更早"
            }
            val sub = when (key) {
                "today" -> Fmt.text(today)
                "yesterday" -> Fmt.text(yesterday)
                "week" -> Fmt.range(sorted.first(), sorted.last())
                else -> "${Fmt.text(sorted.first())}之前"
            }
            out.add(Bucket(key, title, sub, items))
        }
        return out
    }

    /**
     * 长按列表项：改 / 删。
     * 原来是长按直接问「删除吗」，输错一个字只有重加一条路，练习记录也跟着丢。
     */
    private fun showRowMenu(p: Phrase) {
        val dialog = AlertDialog.Builder(host)
            .setTitle(p.phrase)
            .setItems(arrayOf("改原文和释义", "删除")) { _, which ->
                if (which == 0) {
                    W.editPhraseDialog(host, p) {
                        // 改过内容就允许详情页再自动补全一次（清空释义后尤其需要）
                        DetailActivity.forgetAutoTranslate(p.id)
                        refresh()
                    }
                } else {
                    confirmDelete(p)
                }
            }
            .setNegativeButton("取消", null)
            .create()
        dialog.show()
        Ui.roundDialog(dialog, host)
    }

    private fun confirmDelete(p: Phrase) {
        val dialog = AlertDialog.Builder(host)
            .setTitle("删除「${p.phrase}」？")
            .setMessage("删掉就找不回来了，练习记录也会一起清掉。")
            .setPositiveButton("删除") { _, _ ->
                val db = Db(host)
                try {
                    db.delete(p.id)
                } finally {
                    db.close()
                }
                // 短语没了，它那几条录音也没人再引用，一起清掉
                FollowReader.purge(host, p.id)
                refresh()
            }
            .setNegativeButton("取消", null)
            .create()
        dialog.show()
        Ui.roundDialog(dialog, host)
    }
}
