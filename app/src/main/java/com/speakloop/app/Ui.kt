package com.speakloop.app

import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog

/**
 * 全部视觉参数只在这里定义一次，所有页面共用。
 *
 * 颜色是「两套调色板 + 一个全局开关」：Activity 启动时先调 [applyTheme]，
 * 之后 Ui.FG / Ui.SURFACE 这些读到的就是当前主题下的值。这样调用点完全不用关心主题，
 * 也不用把每个页面都改成传 Context 进去取色。
 *
 * 不用 Material 库：界面元素就卡片、按钮、图标三种，
 * 自己用 GradientDrawable + RippleDrawable 拼出来够用，少一个依赖少一份构建风险。
 *
 * ---------- 当前配色：柔和多彩，浅色为基准 ----------
 * 颜色承担语义，不做装饰：
 *   靛蓝 ACCENT → 短语、主操作、选中态
 *   橙   GOOD   → 复习、正在朗读、练习次数
 *   青绿 TEAL   → 统计、数据
 *   玫红 PINK   → 跟读、人声、对话 B
 *   琥珀 AMBER  → 连续打卡、成就
 * 彩色一律「同色相深字 + 淡底」，唯一满色块是主按钮。
 *
 * 旧的字段名（GOOD / ACCENT / HILITE / BUBBLE 等）全部保留，只换取值，
 * 页面代码不用改就能整体换肤。唯一删掉的是首字母方块的 BADGE —— 列表已经改成左缘色条。
 */
object Ui {

    private const val PREF = "speakloop"
    private const val KEY_THEME = "theme"

    /** 当前是否深色。由 [applyTheme] 决定。 */
    @Volatile
    private var dark = true

    val isDark: Boolean get() = dark

    /** 每个 Activity 在 setContentView 之前调一次。 */
    fun applyTheme(c: Context) {
        val mode = c.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .getString(KEY_THEME, "system") ?: "system"
        dark = when (mode) {
            "light" -> false
            "dark" -> true
            else -> (c.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
        }
    }

    /**
     * 状态栏、导航栏跟着主题走。
     *
     * 浅色底要开 LIGHT_* 让系统图标变深；深色底必须**清掉**这两个 flag 让图标变亮。
     * 原来深色主题下也一直留着 LIGHT_NAVIGATION_BAR，导航栏图标是黑的压在黑底上。
     */
    fun decorateWindow(a: Activity) {
        val w = a.window
        w.statusBarColor = BG
        w.navigationBarColor = BG
        @Suppress("DEPRECATION")
        w.decorView.systemUiVisibility = if (dark) {
            0
        } else {
            View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        }
        w.decorView.setBackgroundColor(BG)
    }

    // ---------- 调色板 ----------

    private fun pick(lightColor: String, darkColor: String): Int =
        Color.parseColor(if (dark) darkColor else lightColor)

    /** 页面底色。浅色是暖米白，比纯白柔和；深色近黑但不死黑。 */
    val BG: Int get() = pick("#F5F4F1", "#101114")

    /** 卡片 / 对话框 / 悬浮导航。 */
    val SURFACE: Int get() = pick("#FFFFFF", "#1A1B1F")

    /** 卡片上的次级块：输入框、未选中胶囊、KPI 底。 */
    val SURFACE_2: Int get() = pick("#F2F1ED", "#24252A")

    /** 情景对话里 B 说话人的气泡。 */
    val BUBBLE: Int get() = pick("#FCE8F1", "#3A1526")

    /** 1dp 描边。浅色下没有它卡片会糊在底色里。 */
    val STROKE: Int get() = pick("#E8E7E3", "#303138")

    val FG: Int get() = pick("#191B20", "#F0F1F4")

    /**
     * 次要文字。对比度按 WCAG AA 校过：
     * 浅色 #5B616B 对白底 6.6:1，深色 #A6ABB3 对 #1A1B1F 约 7.2:1。
     */
    val DIM: Int get() = pick("#5B616B", "#A6ABB3")

    /**
     * 辅助文字。浅色 #6F757F 对白底 4.6:1，深色 #7F858E 对卡片约 4.3:1。
     * 设计稿里的浅灰 #A0A4AB 在白底上只有 2.6:1 —— 11sp 小字根本读不出来，
     * 这里按可读性把档位压深了半档，视觉上仍比正文淡一截。
     */
    val MUTED: Int get() = pick("#6F757F", "#7F858E")

    /** 主色：靛蓝。短语、主操作、选中态。 */
    val ACCENT: Int get() = pick("#4F46E5", "#8B85F0")

    /** 强调色底上的文字。深色主题下亮紫配白字不足 4.5:1，改配近黑。 */
    val ON_ACCENT: Int get() = pick("#FFFFFF", "#14122B")

    /** 主色的浅底，用于选中态胶囊、KPI 块。 */
    val ACCENT_SOFT: Int get() = pick("#EEEDFD", "#262244")

    /** 练习色：橙。复习、正在朗读、练习次数、达成。用作**填充、色条、圆点**。 */
    val GOOD: Int get() = pick("#F97316", "#FF8A3D")

    /**
     * 小字用的橙。
     *
     * 填充用的 #F97316 在白底上只有 2.5:1，11sp 的「播过 3 次」、朗读高亮那一句会糊成一团。
     * 凡是橙当文字用（含 [HILITE]）就换成这个深一档的（白底 4.7:1），填充仍用亮橙，
     * 两者放在一起是同一个色相，看不出是两种颜色。
     */
    val GOOD_INK: Int get() = pick("#C2410C", "#FF9E58")

    /** 橙的浅底。 */
    val GOOD_SOFT: Int get() = pick("#FFF1E6", "#3A2414")

    /** 橙底上的文字。橙底白字只有 2.9:1，用深褐。 */
    val ON_PLAY: Int get() = Color.parseColor("#2A1200")

    /** 播到哪一句的高亮色。和练习同一个语义，直接用橙的小字版。 */
    val HILITE: Int get() = GOOD_INK

    val BAD: Int get() = pick("#DC2626", "#FF6B6B")
    val WARN: Int get() = pick("#B45309", "#FBBF24")

    /** 统计色：青绿。数据类信息专用。压到 teal-700，11sp 小字压在淡底上才够 4.9:1。 */
    val TEAL: Int get() = pick("#0F766E", "#2DD4BF")
    val TEAL_SOFT: Int get() = pick("#E6F5F3", "#10302D")

    /** 人声色：玫红。跟读、录音、对话 B。压到 pink-700，白字实心按钮 6:1、淡底小字 5:1。 */
    val PINK: Int get() = pick("#BE185D", "#F472B6")
    val PINK_SOFT: Int get() = pick("#FCE8F1", "#3A1526")

    /**
     * 玫红实心块上的文字。
     *
     * 浅色 #BE185D 配白字 6:1；深色底下的亮粉 #F472B6 配白字只有 2.7:1，
     * 得翻过来用近黑（6.6:1）。所以这一个值不能和 [ON_PLAY] 合并。
     */
    val ON_PINK: Int get() = pick("#FFFFFF", "#2A0A19")

    /** 成就色：琥珀。连续打卡这类「坚持了多久」的数据。 */
    val AMBER: Int get() = pick("#B45309", "#FBBF24")
    val AMBER_SOFT: Int get() = pick("#FEF3E2", "#38270C")

    /** 实心主按钮（近黑 / 近白）。 */
    val SOLID: Int get() = pick("#191B20", "#F0F1F4")
    val ON_SOLID: Int get() = pick("#FFFFFF", "#101114")

    private val RIPPLE_SOFT: Int get() = if (dark) 0x30FFFFFF else 0x12000000
    private val RIPPLE_ON_SOLID: Int get() = if (dark) 0x50000000 else 0x33FFFFFF

    // ---------- 字号 ----------

    /**
     * 只有五档。11sp 是下限（户外强光下 9/10sp 等于不可读），
     * 正文主档 16sp，靠 20/30 拉开卡片标题和页面标题。
     */
    object T {
        /** 辅助信息：计数、提示、标签 */
        const val CAP = 11f
        /** 次要正文：释义、说明 */
        const val SUB = 13f
        /** 主正文：短语、例句、设置项 */
        const val BODY = 16f
        /** 卡片标题 / 大数字 */
        const val TITLE = 20f
        /** 页面标题 */
        const val H1 = 30f
    }

    // ---------- 圆角与间距 ----------

    /** 小元素：徽标、输入框 */
    const val R_S = 10
    /** 列表卡 */
    const val R_M = 16
    /** 内容卡、弹层 */
    const val R_L = 20

    /** 8pt 栅格的半档，只用于图标与文字之间的贴合微调 */
    const val SP_1 = 4
    const val SP_2 = 8
    const val SP_3 = 12
    const val SP_4 = 16
    const val SP_5 = 20
    const val SP_6 = 24
    const val SP_8 = 32

    // ---------- 尺寸 ----------

    fun dp(c: Context, v: Int): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), c.resources.displayMetrics
    ).toInt()

    // ---------- 背景 ----------

    fun shape(
        c: Context,
        radiusDp: Int,
        fill: Int,
        strokeDp: Int = 0,
        strokeColor: Int = STROKE
    ): GradientDrawable = GradientDrawable().apply {
        cornerRadius = dp(c, radiusDp).toFloat()
        setColor(fill)
        if (strokeDp > 0) setStroke(dp(c, strokeDp), strokeColor)
    }

    /** 带触摸水波纹的圆角背景，水纹跟着圆角裁切。 */
    fun ripple(
        c: Context,
        radiusDp: Int,
        fill: Int,
        strokeDp: Int = 0,
        strokeColor: Int = STROKE,
        rippleColor: Int = RIPPLE_SOFT
    ): Drawable {
        val content = shape(c, radiusDp, fill, strokeDp, strokeColor)
        val mask = GradientDrawable().apply {
            cornerRadius = dp(c, radiusDp).toFloat()
            setColor(Color.WHITE)
        }
        return RippleDrawable(ColorStateList.valueOf(rippleColor), content, mask)
    }

    /** 白底卡片：圆角 + 细描边，不加阴影。 */
    fun card(c: Context, radiusDp: Int = 20, fill: Int = SURFACE): GradientDrawable =
        shape(c, radiusDp, fill, 1, STROKE)

    /**
     * 卡片左缘那道 3dp 色条（短语卡、列表行的「分类标记」）。
     *
     * 用 View 贴在行的左边而不是给卡片描边：LinearLayout 里没法绝对定位，
     * 单独一条 View 比嵌套 FrameLayout 便宜得多。
     * 两端做成圆角（半径 = 宽度的一半）——直角的短线在圆角卡片里看着像没对齐。
     */
    fun edgeBar(c: Context, color: Int, heightDp: Int = 0): View = View(c).apply {
        background = shape(c, 2, color)
        layoutParams = LinearLayout.LayoutParams(dp(c, 3), if (heightDp > 0) dp(c, heightDp) else 0)
    }

    // ---------- 文本与图标 ----------

    /**
     * 中等字重是 Medium(500)，不是 Bold(700)。深色界面用 Bold 会糊成一团，
     * 而浅色卡片风靠字重只区分「标题 / 正文」两档，靠字号拉层级。
     */
    private val medium: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)

    fun text(c: Context, s: CharSequence, size: Float, color: Int, bold: Boolean = false): TextView =
        TextView(c).apply {
            text = s
            setTextColor(color)
            textSize = size
            // 关掉默认的字体上下留白，标题才不会看起来偏高
            includeFontPadding = false
            if (bold) setTypeface(medium)
        }

    /** 小圆角标签，用来显示「播过 3 次」「4 句对话」这类元信息。 */
    fun chip(c: Context, label: String, fg: Int = MUTED, fill: Int = SURFACE_2): TextView =
        text(c, label, T.CAP, fg).apply {
            setPadding(dp(c, 9), dp(c, 4), dp(c, 9), dp(c, 4))
            background = shape(c, R_S, fill)
        }

    /** 可点的胶囊标签，选中时换成强调色浅底 + 强调色文字。 */
    fun pill(
        c: Context,
        label: String,
        on: Boolean,
        onClick: (() -> Unit)? = null
    ): TextView = text(c, label, T.SUB, if (on) ACCENT else DIM, on).apply {
        gravity = Gravity.CENTER
        // 32dp 是这枚胶囊的触摸下限，再小戴手套点不准
        minHeight = dp(c, 32)
        setPadding(dp(c, 14), dp(c, 7), dp(c, 14), dp(c, 7))
        background = ripple(c, 16, if (on) ACCENT_SOFT else SURFACE_2, 0, STROKE)
        if (onClick != null) {
            isClickable = true
            setOnClickListener { onClick() }
        }
    }

    fun icon(c: Context, res: Int, tint: Int, sizeDp: Int): ImageView =
        ImageView(c).apply {
            setImageResource(res)
            imageTintList = ColorStateList.valueOf(tint)
            scaleType = ImageView.ScaleType.FIT_CENTER
            layoutParams = LinearLayout.LayoutParams(dp(c, sizeDp), dp(c, sizeDp))
        }

    /** 圆形图标按钮。 */
    fun iconButton(
        c: Context,
        res: Int,
        tint: Int = FG,
        sizeDp: Int = 44,
        fill: Int = SURFACE,
        onClick: () -> Unit
    ): ImageView = ImageView(c).apply {
        setImageResource(res)
        imageTintList = ColorStateList.valueOf(tint)
        scaleType = ImageView.ScaleType.CENTER_INSIDE
        val pad = dp(c, if (sizeDp >= 46) 12 else 10)
        setPadding(pad, pad, pad, pad)
        background = ripple(c, sizeDp / 2, fill, 1, STROKE, RIPPLE_SOFT)
        layoutParams = LinearLayout.LayoutParams(dp(c, sizeDp), dp(c, sizeDp))
        isClickable = true
        setOnClickListener { onClick() }
    }

    /** 胶囊按钮：primary 是实心强调色，否则是白底描边。 */
    fun button(
        c: Context,
        label: String,
        iconRes: Int?,
        primary: Boolean,
        onClick: () -> Unit
    ): LinearLayout {
        val fill = if (primary) ACCENT else SURFACE
        val fg = if (primary) ON_ACCENT else FG
        val row = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(c, 18), dp(c, 13), dp(c, 18), dp(c, 13))
            background = ripple(
                c, 16, fill,
                if (primary) 0 else 1,
                STROKE,
                if (primary) RIPPLE_ON_SOLID else RIPPLE_SOFT
            )
            isClickable = true
            setOnClickListener { onClick() }
        }
        if (iconRes != null) {
            row.addView(icon(c, iconRes, fg, 16).apply {
                layoutParams = LinearLayout.LayoutParams(dp(c, 16), dp(c, 16)).apply {
                    rightMargin = dp(c, 7)
                }
            })
        }
        row.addView(text(c, label, T.BODY, fg, true))
        return row
    }

    /**
     * 小节标题：一行小字，左边不留竖线（浅色卡片风里竖线显得重）。
     *
     * [color] 默认正文色；需要标明「这一块属于哪个语义」（比如跟读结果用玫红）时才传。
     */
    fun sectionLabel(c: Context, label: String, color: Int = FG): TextView =
        text(c, label, T.SUB, color, true)

    /** 卡片里的一行「左标题 + 右值」，用于设置页。 */
    fun rowKV(c: Context, k: String, v: String): LinearLayout =
        LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            // 52dp 是设置行的触摸下限，跟原型里的规格一致
            minimumHeight = dp(c, 52)
            setPadding(dp(c, 2), dp(c, 12), dp(c, 2), dp(c, 12))
            addView(
                text(c, k, T.BODY, FG),
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            )
            addView(text(c, v, T.SUB, MUTED))
        }

    /** 1dp 分隔线，左边缩进对齐文字起始位置。 */
    fun divider(c: Context, insetDp: Int): View = View(c).apply {
        setBackgroundColor(STROKE)
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 1
        ).apply { leftMargin = dp(c, insetDp) }
    }

    /**
     * 把对话框默认的方块灰底换成本项目的圆角卡片，并把文字色拉回当前主题。
     *
     * 系统对话框的标题走 android:textColorPrimary、按钮走 accent，都按**浅色主题**画的；
     * 深色主题下我们会把背景换成深色卡片，黑字就糊在上面看不见了。
     */
    fun roundDialog(dialog: AlertDialog, c: Context, radiusDp: Int = 24) {
        dialog.window?.setBackgroundDrawable(shape(c, radiusDp, SURFACE))
        dialog.window?.decorView?.let { root ->
            // alertTitle 是 AppCompat 自己声明的 id（android.R.id 里只有 message，没有它）
            root.findViewById<TextView>(androidx.appcompat.R.id.alertTitle)?.setTextColor(FG)
            root.findViewById<TextView>(android.R.id.message)?.setTextColor(DIM)
        }
        dialog.getButton(AlertDialog.BUTTON_POSITIVE)?.setTextColor(ACCENT)
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE)?.setTextColor(ACCENT)
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL)?.setTextColor(ACCENT)
    }

    /**
     * 单选 / 列表对话框的文字项。
     *
     * AppTheme 继承的是 Theme.AppCompat（深色基底），列表行文字走的是
     * textColorAlertDialogListItem，默认浅色；而 [roundDialog] 又把对话框背景换成了白色卡片，
     * 结果就是白底白字——语速和日期选择框看起来一片空白只留几个圆点。
     * 这里给每一项套一个 ForegroundColorSpan，颜色跟着 Ui.FG 走，深浅主题都不会瞎。
     */
    fun dialogItems(labels: List<String>): Array<CharSequence> =
        labels.map { s ->
            SpannableString(s).apply {
                setSpan(ForegroundColorSpan(FG), 0, s.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }.toTypedArray()
}
