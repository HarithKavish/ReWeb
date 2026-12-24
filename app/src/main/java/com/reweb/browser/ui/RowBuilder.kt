package com.reweb.browser.ui

import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import androidx.core.content.ContextCompat
import com.reweb.browser.R
import com.reweb.browser.databinding.ItemChoiceRowBinding
import com.reweb.browser.databinding.ItemSectionHeaderBinding
import com.reweb.browser.databinding.ItemSettingRowBinding

/**
 * Builds the settings and diagnostics screens row by row.
 *
 * These screens are long, mostly repetitive, and partly conditional — a WebView
 * fact that cannot be read on a given device should not leave a blank row.
 * Expressing them in code keeps that logic next to the data instead of spread
 * between a large XML file and the code that hides half of it.
 */
class RowBuilder(private val container: LinearLayout) {

    private val inflater: LayoutInflater = LayoutInflater.from(container.context)

    /** The rounded card the rows of the present section are going into. */
    private var card: LinearLayout? = null

    fun clear() {
        container.removeAllViews()
        card = null
    }

    fun header(title: CharSequence) {
        val binding = ItemSectionHeaderBinding.inflate(inflater, container, false)
        binding.sectionHeader.text = title
        container.addView(binding.root)
        card = null
    }

    private fun card(): LinearLayout = card ?: LinearLayout(container.context).also { made ->
        made.orientation = LinearLayout.VERTICAL
        made.setBackgroundResource(R.drawable.bg_card)
        // Rounds the press highlight of the first and last rows too.
        made.clipToOutline = true
        made.showDividers = LinearLayout.SHOW_DIVIDER_MIDDLE
        made.dividerDrawable = ContextCompat.getDrawable(container.context, R.drawable.divider_row)
        val side = container.resources.getDimensionPixelSize(R.dimen.screen_padding)
        container.addView(
            made,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(side, 0, side, 0) }
        )
        card = made
    }

    /** Two or three values, all in view on one pill. */
    fun choiceRow(
        title: CharSequence,
        labels: List<String>,
        selected: Int,
        summary: CharSequence? = null,
        onSelected: (Int) -> Unit
    ) {
        val binding = ItemChoiceRowBinding.inflate(inflater, card(), true)
        binding.choiceTitle.text = title
        if (!summary.isNullOrBlank()) {
            binding.choiceSummary.visibility = View.VISIBLE
            binding.choiceSummary.text = summary
        }
        binding.choicePill.setChoices(labels, selected, onSelected)
    }

    /** A tappable row with an optional summary line. */
    fun row(
        title: CharSequence,
        summary: CharSequence? = null,
        onClick: (() -> Unit)? = null
    ): ItemSettingRowBinding {
        val binding = ItemSettingRowBinding.inflate(inflater, card(), false)
        binding.settingTitle.text = title
        bindSummary(binding, summary)
        if (onClick == null) {
            binding.settingRow.isClickable = false
            binding.settingRow.background = null
        } else {
            binding.settingRow.setOnClickListener { onClick() }
        }
        card().addView(binding.root)
        return binding
    }

    /** A row whose trailing text is a read-only value, used by Diagnostics. */
    fun valueRow(title: CharSequence, value: CharSequence?, onClick: (() -> Unit)? = null) {
        val binding = row(title, null, onClick)
        binding.settingValue.visibility = View.VISIBLE
        binding.settingValue.text = value ?: ""
    }

    /**
     * A toggle. Tapping anywhere on the row flips it, which is a much easier
     * target than the switch itself on a small screen.
     */
    fun switchRow(
        title: CharSequence,
        summary: CharSequence? = null,
        checked: Boolean,
        onChanged: (Boolean) -> Unit
    ) {
        val binding = ItemSettingRowBinding.inflate(inflater, card(), false)
        binding.settingTitle.text = title
        bindSummary(binding, summary)
        binding.settingSwitch.visibility = View.VISIBLE
        binding.settingSwitch.isChecked = checked
        binding.settingRow.setOnClickListener {
            val next = !binding.settingSwitch.isChecked
            binding.settingSwitch.isChecked = next
            onChanged(next)
        }
        card().addView(binding.root)
    }

    fun note(text: CharSequence) {
        val binding = ItemSettingRowBinding.inflate(inflater, card(), false)
        binding.settingTitle.visibility = View.GONE
        binding.settingSummary.visibility = View.VISIBLE
        binding.settingSummary.text = text
        binding.settingRow.isClickable = false
        binding.settingRow.background = null
        card().addView(binding.root)
    }

    private fun bindSummary(binding: ItemSettingRowBinding, summary: CharSequence?) {
        if (summary.isNullOrBlank()) {
            binding.settingSummary.visibility = View.GONE
        } else {
            binding.settingSummary.visibility = View.VISIBLE
            binding.settingSummary.text = summary
        }
    }
}
