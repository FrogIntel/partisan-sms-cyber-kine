package com.moez.QKSMS.feature.demo

import android.content.Context
import android.content.Intent
import android.text.SpannableString
import android.text.Spanned
import android.text.style.BackgroundColorSpan
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.ImageView
import com.moez.QKSMS.R
import com.moez.QKSMS.common.base.QkAdapter
import com.moez.QKSMS.common.base.QkViewHolder
import com.moez.QKSMS.common.util.Colors
import com.moez.QKSMS.common.util.SearchHighlight
import com.moez.QKSMS.common.util.extensions.setVisible
import kotlinx.android.synthetic.main.search_list_item.view.*
import javax.inject.Inject

/** Search results in Demo Mode: demo rows only, and a tap opens the demo conversation. */
class DemoSearchAdapter @Inject constructor(
    colors: Colors,
    private val context: Context
) : QkAdapter<DemoSearchResult>() {

    private val highlightColor: Int by lazy { colors.theme().highlight }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): QkViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.search_list_item, parent, false)
        return QkViewHolder(view).apply {
            view.setOnClickListener {
                val result = getItem(adapterPosition)
                context.startActivity(Intent(context, DemoComposeActivity::class.java)
                        .putExtra(DemoComposeActivity.EXTRA_CONVO_ID, result.conversation.id))
            }
        }
    }

    override fun onBindViewHolder(holder: QkViewHolder, position: Int) {
        val view = holder.containerView
        val previous = data.getOrNull(position - 1)
        val result = getItem(position)
        val item = result.conversation

        view.resultsHeader.setVisible(result.messages > 0 && previous?.messages == 0)

        val title = SpannableString(item.name)
        SearchHighlight.ranges(title, result.query).forEach { range ->
            title.setSpan(BackgroundColorSpan(highlightColor), range.first, range.last + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        view.title.text = title

        view.avatars.removeAllViews()
        view.avatars.addView(ImageView(context).apply {
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            scaleType = ImageView.ScaleType.CENTER_CROP
            setImageResource(item.avatarRes)
        })

        if (result.messages == 0) {
            view.date.setVisible(true)
            view.date.text = item.time
            view.snippet.text = item.snippet
        } else {
            view.date.setVisible(false)
            view.snippet.text = context.getString(R.string.main_message_results, result.messages)
        }
    }

    override fun areItemsTheSame(old: DemoSearchResult, new: DemoSearchResult): Boolean =
            old.conversation.id == new.conversation.id && old.messages > 0 == new.messages > 0

    override fun areContentsTheSame(old: DemoSearchResult, new: DemoSearchResult): Boolean =
            old.query == new.query && old.conversation.id == new.conversation.id && old.messages == new.messages
}
