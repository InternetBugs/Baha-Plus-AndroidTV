package app.bahaplus.tv.ui

import android.app.Activity
import android.app.Application
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class TvStyleFocusTest {
    @Test fun restoresAnOffscreenEpisodeBeforeTheFirstDraw() = withList { list, manager ->
        TvStyle.focusRecyclerPosition(list, 43)

        layoutList(list)
        assertTrue(manager.findFirstVisibleItemPosition() > 0)
        val episode = checkNotNull(list.findViewHolderForAdapterPosition(43)).itemView
        list.viewTreeObserver.dispatchOnPreDraw()
        assertSame(episode, list.focusedChild)
    }

    @Test fun focusesAnAttachedEpisodeWithoutChangingScrollPosition() = withList { list, manager ->
        manager.scrollToPositionWithOffset(20, -15)
        layoutList(list)
        val episode = checkNotNull(list.findViewHolderForAdapterPosition(21)).itemView
        val firstRowTop = checkNotNull(manager.findViewByPosition(20)).top

        TvStyle.focusRecyclerPosition(list, 21)

        assertSame(episode, list.focusedChild)
        layoutList(list)
        assertSame(episode, list.focusedChild)
        assertEquals(firstRowTop, checkNotNull(manager.findViewByPosition(20)).top)
    }

    private fun withList(test: (RecyclerView, TvGridLayoutManager) -> Unit) {
        Robolectric.buildActivity(Activity::class.java).setup().use { controller ->
            val activity = controller.get()
            val manager = TvGridLayoutManager(activity, 1, lowResources = true)
            val list = RecyclerView(activity).apply {
                layoutManager = manager
                descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
                adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
                    override fun getItemCount() = 50
                    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
                        val row = TextView(parent.context).apply {
                            isFocusable = true
                            layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 50)
                        }
                        return object : RecyclerView.ViewHolder(row) {}
                    }
                    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) = Unit
                }
            }
            activity.setContentView(list)
            test(list, manager)
        }
    }

    private fun layoutList(list: RecyclerView) {
        list.measure(
            View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(200, View.MeasureSpec.EXACTLY)
        )
        list.layout(0, 0, 400, 200)
    }
}
