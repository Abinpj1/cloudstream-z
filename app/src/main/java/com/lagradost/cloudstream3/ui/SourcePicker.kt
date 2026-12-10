package com.lagradost.cloudstream3.ui

import android.app.Activity
import android.app.Dialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.OvershootInterpolator
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.navigation.NavController
import com.lagradost.cloudstream3.MainActivity
import com.lagradost.cloudstream3.R
import com.lagradost.cloudstream3.utils.AppContextUtils.filterProviderByPreferredMedia
import com.lagradost.cloudstream3.utils.DataStoreHelper
import com.lagradost.cloudstream3.utils.UIHelper.toPx

/** The animated list of sources that opens from the Source button. */
object SourcePicker {
    fun show(activity: Activity, navController: NavController) {
        val dialog = Dialog(activity, android.R.style.Theme_Translucent_NoTitleBar)
        val column = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.END
            setPadding(16.toPx, 48.toPx, 16.toPx, 72.toPx)
        }
        val pills = mutableListOf<View>()
        var closing = false

        // Everything except the chosen pill folds back into the Source button
        fun close(chosen: View?, after: () -> Unit = {}) {
            if (closing) return
            closing = true
            pills.filter { it != chosen }.forEach {
                it.animate().translationY(300.toPx.toFloat()).translationX(80.toPx.toFloat())
                    .scaleX(0f).scaleY(0f).alpha(0f).setDuration(260).start()
            }
            chosen?.animate()?.scaleX(1.12f)?.scaleY(1.12f)?.setDuration(200)?.start()
            column.postDelayed({
                dialog.dismiss()
                after()
            }, 320)
        }

        fun pill(label: String, selected: Boolean, action: () -> Unit) {
            val view = TextView(activity).apply {
                text = label
                textSize = 16f
                setTextColor(if (selected) Color.BLACK else Color.WHITE)
                setPadding(20.toPx, 12.toPx, 20.toPx, 12.toPx)
                background = GradientDrawable().apply {
                    cornerRadius = 24.toPx.toFloat()
                    setColor(if (selected) Color.WHITE else Color.rgb(39, 39, 39))
                }
            }
            view.setOnClickListener { close(view, action) }
            column.addView(view, LinearLayout.LayoutParams(-2, -2).apply { topMargin = 8.toPx })
            pills.add(view)
        }

        val current = DataStoreHelper.currentHomePage
        activity.filterProviderByPreferredMedia().sortedBy { it.name }.forEach { api ->
            pill(api.name, api.name == current) {
                DataStoreHelper.currentHomePage = api.name
                MainActivity.reloadHomeEvent.invoke(true)
                navController.navigate(R.id.navigation_home)
            }
        }
        // Temporary home for these two, until the new Home top bar is built
        pill("📚 Library", false) { navController.navigate(R.id.navigation_library) }
        pill("⬇ Downloads", false) { navController.navigate(R.id.navigation_downloads) }

        val scroll = ScrollView(activity).apply {
            isFillViewport = true
            setBackgroundColor(Color.argb(190, 0, 0, 0))
            addView(column, ViewGroup.LayoutParams(-1, -2))
        }
        column.gravity = Gravity.END or Gravity.BOTTOM
        column.setOnClickListener { close(null) }
        dialog.setContentView(scroll)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.window?.setLayout(-1, -1)
        dialog.show()

        scroll.post {
            scroll.fullScroll(View.FOCUS_DOWN)
            pills.reversed().forEachIndexed { i, view ->
                view.translationY = 200.toPx.toFloat()
                view.scaleX = 0f
                view.scaleY = 0f
                view.alpha = 0f
                view.animate().translationY(0f).scaleX(1f).scaleY(1f).alpha(1f)
                    .setStartDelay(minOf(i, 12) * 40L).setDuration(300)
                    .setInterpolator(OvershootInterpolator()).start()
            }
        }
    }
}
