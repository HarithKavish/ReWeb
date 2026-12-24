package com.reweb.browser.ui

import android.content.Context
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.appcompat.app.AppCompatDialog
import com.reweb.browser.R
import com.reweb.browser.databinding.ItemMenuTileBinding
import com.reweb.browser.databinding.SheetMenuBinding

/**
 * A panel that rises from the bottom edge, under the thumb that opened it.
 *
 * Its content must be inflated with [layoutInflater], which carries the solid colours: a
 * sheet lies over a page, not over the wallpaper, and stays readable in Glassy too.
 */
class Sheet(context: Context) : AppCompatDialog(context, R.style.ThemeOverlay_ReWeb_Sheet) {

    init {
        setCanceledOnTouchOutside(true)
    }

    override fun onStart() {
        super.onStart()
        val metrics = context.resources.displayMetrics
        val widest = (MAX_WIDTH_DP * metrics.density).toInt()
        window?.apply {
            setGravity(Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
            setLayout(
                if (metrics.widthPixels > widest) widest else ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
    }

    private companion object {
        const val MAX_WIDTH_DP = 560
    }
}

/** One thing the browser menu can do. [on] marks what is already in force for this page. */
data class MenuTile(val id: Int, val icon: Int, val label: Int, val on: Boolean = false)

/** The browser menu: what can be done with this page, and then where else to go. */
object MenuSheet {

    private const val COLUMNS = 4

    fun show(context: Context, page: List<MenuTile>, browser: List<MenuTile>, onChosen: (Int) -> Unit): Sheet {
        val sheet = Sheet(context)
        val binding = SheetMenuBinding.inflate(sheet.layoutInflater)
        val choose = { id: Int ->
            sheet.dismiss()
            onChosen(id)
        }
        if (page.isEmpty()) binding.pageTiles.visibility = View.GONE
        else fill(sheet.layoutInflater, binding.pageTiles, page, choose)
        fill(sheet.layoutInflater, binding.browserTiles, browser, choose)
        sheet.setContentView(binding.root)
        sheet.show()
        return sheet
    }

    private fun fill(
        inflater: LayoutInflater,
        card: LinearLayout,
        tiles: List<MenuTile>,
        onChosen: (Int) -> Unit
    ) {
        tiles.chunked(COLUMNS).forEach { rowTiles ->
            val row = LinearLayout(card.context)
            rowTiles.forEach { tile ->
                val binding = ItemMenuTileBinding.inflate(inflater, row, true)
                binding.root.id = tile.id
                binding.tileIcon.setImageResource(tile.icon)
                binding.tileLabel.setText(tile.label)
                if (tile.on) binding.tileIcon.setBackgroundResource(R.drawable.bg_badge)
                binding.root.isSelected = tile.on
                binding.root.setOnClickListener { onChosen(tile.id) }
            }
            // Keeps the tiles of a short row as wide as the others. As tall as the row, too:
            // the row takes its height from any child that sets one of its own.
            repeat(COLUMNS - rowTiles.size) {
                row.addView(View(card.context), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
            }
            card.addView(row)
        }
    }
}
