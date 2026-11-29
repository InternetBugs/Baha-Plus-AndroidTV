package app.bahaplus.tv.ui

import android.annotation.SuppressLint
import android.content.Context
import android.view.Gravity
import android.widget.LinearLayout
import app.bahaplus.tv.core.AppStrings
import app.bahaplus.tv.core.RatingSummary
import java.util.Locale

/** Static native views: no web content, animation, image requests, or focus stops. */
@SuppressLint("ViewConstructor")
internal class AnimeRatingView(context: Context, private val traditional: Boolean) : LinearLayout(context) {

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        background = TvStyle.shape(context, TvStyle.surface)
        setPadding(dp(16), dp(10), dp(16), dp(10))
        minimumHeight = dp(94)
    }

    fun bind(score: Double?, rating: RatingSummary?, loading: Boolean) {
        removeAllViews()
        val average = rating?.average ?: score
        val summary = TvStyle.vertical(context).apply {
            addView(TvStyle.label(context, text("官方评分", "官方評分"), 12f, TvStyle.muted))
            addView(TvStyle.label(context,
                if (average == null || average == 0.0) "—" else String.format(Locale.US, "%.1f", average),
                34f, TvStyle.focus, true).apply { setPadding(0, dp(2), 0, dp(2)) })
            addView(TvStyle.label(context,
                if (rating == null) text("满分 5 分", "滿分 5 分")
                else text("${rating.count} 人评价", "${rating.count} 人評價"), 12f, TvStyle.muted))
        }
        addView(summary, LayoutParams(dp(112), -2).apply { rightMargin = dp(14) })
        val chart = TvStyle.vertical(context)
        addView(chart, LayoutParams(0, -2, 1f))
        if (rating == null) {
            chart.addView(TvStyle.label(context, if (loading) text("正在读取评分分布…", "正在讀取評分分布…")
                else text("评分分布暂不可用", "評分分布暫不可用"), 14f, TvStyle.muted))
            return
        }
        for (stars in 5 downTo 1) {
            val count = rating.distribution[stars - 1]
            val row = TvStyle.horizontal(context).apply { gravity = Gravity.CENTER_VERTICAL }
            row.addView(TvStyle.label(context, "★".repeat(stars), 12f, TvStyle.warning).apply {
                gravity = Gravity.END or Gravity.CENTER_VERTICAL
            }, LayoutParams(dp(70), -2).apply { rightMargin = dp(10) })
            val progress = TvStyle.progressBar(context, max = 10000, trackColor = TvStyle.rail).apply {
                progress = if (rating.count == 0) 0 else (count.toLong() * max / rating.count).toInt()
                importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
            }
            row.addView(progress, LayoutParams(0, dp(4), 1f))
            row.addView(TvStyle.label(context, count.toString(), 12f, TvStyle.muted).apply {
                gravity = Gravity.END or Gravity.CENTER_VERTICAL
            }, LayoutParams(dp(56), -2).apply { leftMargin = dp(10) })
            row.contentDescription = "$stars 星，$count 人"
            chart.addView(row, LayoutParams(-1, dp(15)))
        }
    }

    private fun dp(value: Int) = TvStyle.dp(context, value)
    private fun text(simplified: String, traditional: String) = AppStrings.tr(this.traditional, simplified, traditional)
}
