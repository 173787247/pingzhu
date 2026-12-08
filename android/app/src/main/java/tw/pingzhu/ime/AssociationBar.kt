package tw.pingzhu.ime

import android.content.Context
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView

/**
 * 联想词那一行。
 *
 * 和候选栏是**两件事**，所以分开：候选回答「这个读音有哪些字」，联想回答「接下来大概
 * 会写什么」。混在一起会让用户不知道按数字键是在选字还是在选词。
 *
 * 出现时机只有一个 —— **刚送出一个词之后**。开始打下一个词就隐藏；那个动作本身说明
 * 用户已经在写别的了。
 */
class AssociationBar(context: Context, attrs: AttributeSet? = null) :
    LinearLayout(context, attrs) {

    /** 用户点了第几个（从 1 开始）。 */
    var onSelect: ((Int) -> Unit)? = null

    private val row = LinearLayout(context).apply {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }

    private val prefixLabel = TextView(context).apply {
        text = context.getString(R.string.association_prefix)
        textSize = 13f
        setTextColor(0xFF808080.toInt())
        setPadding(8, 0, 8, 0)
    }

    init {
        /* 一行放完：联想是一次性的提示，不该占两行键盘高度。 */
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        addView(prefixLabel)
        addView(row)
        visibility = View.GONE
    }

    /** 没有词就自己隐藏 —— 空行比一行「（无）」干净。 */
    fun show(words: List<String>) {
        row.removeAllViews()
        if (words.isEmpty()) {
            visibility = View.GONE
            return
        }
        words.forEachIndexed { index, word ->
            val chip = TextView(context).apply {
                text = context.getString(R.string.association_chip, index + 1, word)
                textSize = 16f
                typeface = Typeface.DEFAULT
                setPadding(14, 8, 14, 8)
                setOnClickListener { onSelect?.invoke(index + 1) }
            }
            row.addView(chip)
        }
        visibility = View.VISIBLE
    }

    fun hide() {
        visibility = View.GONE
        row.removeAllViews()
    }
}
