package com.moez.QKSMS.feature.demo

import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import com.moez.QKSMS.R
import com.moez.QKSMS.common.util.TopicRules
import com.moez.QKSMS.common.util.extensions.getColorCompat

class DemoConversationsAdapter(
    private val context: Context
) : RecyclerView.Adapter<DemoConversationsAdapter.VH>() {

    private var folder = DemoFolder.INBOX
    private var filter = "DEFAULT"
    private var items = DemoData.inFolder(folder)

    /** Which demo mailbox to show, narrowed by the Inbox filter chips. */
    fun show(folder: DemoFolder = this.folder, filter: String = this.filter) {
        this.folder = folder
        this.filter = filter
        val all = DemoData.inFolder(folder)
        items = when (filter) {
            "UNREAD" -> all.filter { it.unread }
            "UNKNOWN" -> all.filter { it.name.none { c -> c.isLetter() } }
            "CONTACTS" -> all.filter { it.name.any { c -> c.isLetter() } }
            "ENCRYPTED" -> DemoData.inFolder(DemoFolder.LOCKED)
            else -> TopicRules.Topic.values().find { it.name == filter }
                    ?.let { topic -> all.filter { topicOf(it) == topic } } ?: all
        }
        notifyDataSetChanged()
    }

    fun count(topic: TopicRules.Topic): Int = DemoData.inFolder(folder).count { topicOf(it) == topic }

    private fun topicOf(c: DemoConversation) = TopicRules.topicOf(c.id.toLong(), TopicRules.senderLabel(c.name, listOf(c.address)), c.snippet,
            DemoData.markedSpam, DemoData.notSpam, TopicRules.enabledSpamRules(context))

    fun hasUnread(): Boolean = DemoData.inFolder(DemoFolder.INBOX).any { it.unread }

    class VH(view: View) : RecyclerView.ViewHolder(view) {
        val avatarContainer: ViewGroup = view.findViewById(R.id.avatars)
        val title: TextView = view.findViewById(R.id.title)
        val snippet: TextView = view.findViewById(R.id.snippet)
        val date: TextView = view.findViewById(R.id.date)
        val unread: ImageView = view.findViewById(R.id.unread)
        val pinned: ImageView = view.findViewById(R.id.pinned)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context)
            .inflate(R.layout.conversation_list_item, parent, false)
        return VH(v)
    }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        val item = items[position]
        // Render exact untinted manga avatar inside the GroupAvatarView slot
        holder.avatarContainer.removeAllViews()
        val iv = ImageView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            scaleType = ImageView.ScaleType.CENTER_CROP
            setImageResource(item.avatarRes)
        }
        holder.avatarContainer.addView(iv)

        holder.title.text = item.name
        holder.title.backgroundTintList = ColorStateList.valueOf(context.getColorCompat(item.plateColorRes))
        holder.snippet.text = item.snippet
        holder.date.text = item.time
        holder.unread.isVisible = item.unread
        holder.unread.clearColorFilter()
        holder.unread.imageTintList = null
        holder.pinned.isVisible = false

        holder.itemView.setOnClickListener {
            val intent = Intent(context, DemoComposeActivity::class.java)
            intent.putExtra(DemoComposeActivity.EXTRA_CONVO_ID, item.id)
            context.startActivity(intent)
        }
    }
}
