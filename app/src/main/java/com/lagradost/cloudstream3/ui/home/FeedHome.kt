package com.lagradost.cloudstream3.ui.home

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.lagradost.cloudstream3.R
import com.lagradost.cloudstream3.SearchResponse
import com.lagradost.cloudstream3.TvType
import com.lagradost.cloudstream3.mvvm.Resource
import com.lagradost.cloudstream3.ui.quicksearch.QuickSearchFragment
import com.lagradost.cloudstream3.utils.AppContextUtils.loadSearchResult
import com.lagradost.cloudstream3.utils.ImageLoader.loadImage
import com.lagradost.cloudstream3.utils.UIHelper.toPx

/** The new phone Home: top bar, chips and one big card per title. Drawn over the old Home. */
object FeedHome {
    private val chips = listOf(
        "All" to null,
        "Movies" to setOf(TvType.Movie, TvType.AnimeMovie),
        "Series" to setOf(TvType.TvSeries, TvType.Cartoon, TvType.AsianDrama),
        "Anime" to setOf(TvType.Anime, TvType.AnimeMovie, TvType.OVA),
    )
    private var selectedChip = 0

    fun attach(fragment: Fragment, root: ViewGroup, model: HomeViewModel) {
        val ctx = root.context
        fun themeColor(attr: Int) = android.util.TypedValue()
            .also { ctx.theme.resolveAttribute(attr, it, true) }.data
        val back = themeColor(R.attr.primaryBlackBackground)
        val text = themeColor(R.attr.textColor)
        val feed = FeedAdapter(fragment, text) { model.apiName.value ?: "" }

        fun label(value: String, size: Float) = TextView(ctx).apply {
            this.text = value
            textSize = size
            setTextColor(text)
            setPadding(12.toPx, 8.toPx, 12.toPx, 8.toPx)
        }

        val title = label("CloudStream", 20f)
        val topBar = LinearLayout(ctx).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(title, LinearLayout.LayoutParams(0, -2, 1f))
            fun icon(res: Int, action: () -> Unit) = addView(ImageView(ctx).apply {
                setImageResource(res)
                setColorFilter(text)
                setPadding(10.toPx, 10.toPx, 10.toPx, 10.toPx)
                setOnClickListener { action() }
            }, LinearLayout.LayoutParams(48.toPx, 48.toPx))
            icon(R.drawable.library_icon_selector) {
                fragment.findNavController().navigate(R.id.navigation_library)
            }
            icon(R.drawable.netflix_download) {
                fragment.findNavController().navigate(R.id.navigation_downloads)
            }
            // Searches only the selected source
            icon(R.drawable.search_icon) {
                model.apiName.value?.let {
                    QuickSearchFragment.pushSearch(fragment.activity, null, arrayOf(it))
                }
            }
        }

        var resume: List<SearchResponse> = emptyList()
        var sections: List<SearchResponse> = emptyList()
        var message = "Loading…"
        val status = label(message, 16f).apply {
            gravity = Gravity.CENTER
            setOnClickListener { model.loadAndCancel(model.apiName.value, true) }
        }
        fun refresh() {
            val types = chips[selectedChip].second
            val items = (resume + sections).distinctBy { it.url }
                .filter { types == null || it.type in types }
            feed.submit(items)
            status.text = if (items.isEmpty()) message else ""
            status.visibility = if (items.isEmpty()) View.VISIBLE else View.GONE
        }

        val chipRow = LinearLayout(ctx).apply { setPadding(8.toPx, 4.toPx, 8.toPx, 8.toPx) }
        fun drawChips() {
            chipRow.removeAllViews()
            chips.forEachIndexed { index, chip ->
                val on = index == selectedChip
                chipRow.addView(label(chip.first, 14f).apply {
                    setTextColor(if (on) back else text)
                    background = GradientDrawable().apply {
                        cornerRadius = 8.toPx.toFloat()
                        setColor(if (on) text else (text and 0x00FFFFFF) or 0x1F000000)
                    }
                    setOnClickListener {
                        selectedChip = index
                        drawChips()
                        refresh()
                    }
                }, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = 8.toPx })
            }
        }
        drawChips()

        val list = RecyclerView(ctx).apply {
            layoutManager = LinearLayoutManager(ctx)
            adapter = feed
        }
        val statusBar = ctx.resources.getIdentifier("status_bar_height", "dimen", "android")
        root.addView(LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(back)
            isClickable = true
            elevation = 20.toPx.toFloat()
            if (statusBar > 0) setPadding(0, ctx.resources.getDimensionPixelSize(statusBar), 0, 0)
            addView(topBar)
            addView(chipRow)
            addView(status, LinearLayout.LayoutParams(-1, -2))
            addView(list, LinearLayout.LayoutParams(-1, 0, 1f))
        }, FrameLayout.LayoutParams(-1, -1))

        val owner = fragment.viewLifecycleOwner
        model.apiName.observe(owner) { title.text = it }
        model.resumeWatching.observe(owner) {
            resume = it ?: emptyList()
            refresh()
        }
        model.page.observe(owner) { data ->
            sections = (data as? Resource.Success)?.value?.values?.flatMap { it.list.list }
                ?: emptyList()
            message = when (data) {
                is Resource.Loading -> "Loading…"
                is Resource.Failure -> "Could not load. Tap to retry."
                else -> "Nothing here"
            }
            refresh()
        }
        model.reloadStored()
    }

    private class FeedAdapter(
        val fragment: Fragment,
        val textColor: Int,
        val source: () -> String,
    ) : RecyclerView.Adapter<Card>() {
        private var items: List<SearchResponse> = emptyList()

        fun submit(new: List<SearchResponse>) {
            if (new == items) return
            items = new
            notifyDataSetChanged()
        }

        override fun getItemCount() = items.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Card {
            val ctx = parent.context
            val width = ctx.resources.displayMetrics.widthPixels
            val blurred = ImageView(ctx).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                alpha = 0.6f
            }
            val poster = ImageView(ctx).apply { scaleType = ImageView.ScaleType.FIT_CENTER }
            val title = TextView(ctx).apply {
                textSize = 16f
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
                setTextColor(textColor)
                setPadding(12.toPx, 10.toPx, 12.toPx, 20.toPx)
            }
            val picture = FrameLayout(ctx).apply {
                setBackgroundColor(Color.BLACK)
                addView(blurred, -1, -1)
                addView(poster, -1, -1)
            }
            val card = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = RecyclerView.LayoutParams(-1, -2)
                addView(picture, LinearLayout.LayoutParams(-1, width * 9 / 16))
                addView(title)
            }
            return Card(card, blurred, poster, title)
        }

        override fun onBindViewHolder(holder: Card, position: Int) {
            val item = items[position]
            holder.title.text = item.name
            holder.poster.loadImage(item.posterUrl, item.posterHeaders)
            // A tiny copy stretched to full width looks blurred, on every Android version
            holder.blurred.loadImage(item.posterUrl, item.posterHeaders) { size(24) }
            holder.itemView.setOnClickListener { fragment.activity.loadSearchResult(item) }
        }
    }

    private class Card(
        view: View,
        val blurred: ImageView,
        val poster: ImageView,
        val title: TextView,
    ) : RecyclerView.ViewHolder(view)
}
