package com.moez.QKSMS.feature.demo

import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import androidx.recyclerview.widget.RecyclerView
import com.moez.QKSMS.R
import android.content.res.ColorStateList
import com.moez.QKSMS.common.base.QkThemedActivity
import com.moez.QKSMS.common.util.Colors
import com.moez.QKSMS.common.util.extensions.getColorCompat
import com.moez.QKSMS.common.util.extensions.setBackgroundTint
import com.moez.QKSMS.common.util.extensions.resolveThemeAttribute
import com.moez.QKSMS.common.util.extensions.resolveThemeColor
import com.moez.QKSMS.injection.appComponent

class DemoComposeActivity : QkThemedActivity() {

    companion object {
        const val EXTRA_CONVO_ID = "demo_convo_id"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        appComponent.inject(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_demo_compose)

        // These icons have no demo action: say so instead of doing nothing (item 4)
        listOf(R.id.demoSearch, R.id.demoMore).forEach { id ->
            findViewById<android.view.View>(id)?.setOnClickListener {
                android.widget.Toast.makeText(this, R.string.demo_not_available, android.widget.Toast.LENGTH_SHORT).show()
            }
        }
        val convoId = intent.getIntExtra(EXTRA_CONVO_ID, 1)
        val convo = DemoData.byId(convoId)

        findViewById<View>(R.id.demoBack).setOnClickListener { finish() }
        findViewById<ImageView>(R.id.demoAvatar).setImageResource(convo.avatarRes)
        findViewById<TextView>(R.id.demoTitle).text = convo.name

        val recycler = findViewById<RecyclerView>(R.id.demoMessages)
        val adapter = DemoMessagesAdapter(convo)
        recycler.adapter = adapter

        val input = findViewById<EditText>(R.id.demoInput)
        val demoSendView = findViewById<View>(R.id.demoSend)
        val plateAccent = getColorCompat(convo.plateColorRes)
        val activeT = Colors.Theme(plateAccent, colors)
        findViewById<View>(R.id.demoNameBadge).apply { setBackgroundResource(R.drawable.cz_9_slab_tintable); setBackgroundTint(activeT.theme) }
        findViewById<TextView>(R.id.demoTitle).setTextColor(activeT.textPrimary)
        findViewById<ImageView>(R.id.demoLock).setColorFilter(activeT.textPrimary)
        demoSendView.setBackgroundResource(R.drawable.cz_9_slab_tintable)
        demoSendView.setBackgroundTint(activeT.theme)
        demoSendView.setOnClickListener {
            val txt = input.text?.toString()?.trim().orEmpty()
            if (txt.isNotEmpty()) {
                convo.messages.add(DemoMessage(txt, true, "NOW"))
                adapter.notifyItemInserted(convo.messages.size - 1)
                recycler.scrollToPosition(convo.messages.size - 1)
                input.setText("")
            }
        }
    }

    private inner class DemoMessagesAdapter(
        private val convo: DemoConversation
    ) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

        private val labelFont by lazy { ResourcesCompat.getFont(this@DemoComposeActivity, R.font.zine_label) }
        private val bodyFont by lazy { ResourcesCompat.getFont(this@DemoComposeActivity, R.font.zine_body) }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val container = LinearLayout(parent.context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    topMargin = 10
                    bottomMargin = 14
                }
            }
            return object : RecyclerView.ViewHolder(container) {}
        }

        override fun getItemCount(): Int = convo.messages.size

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            val msg = convo.messages[position]
            val root = holder.itemView as LinearLayout
            root.removeAllViews()
            root.gravity = if (msg.isMe) Gravity.END else Gravity.START

            if (msg.imageRes != null) {
                val frame = LayoutInflater.from(root.context)
                    .inflate(R.layout.mms_preview_list_item, root, false) as FrameLayout
                val thumb = frame.findViewById<ImageView>(R.id.thumbnail)
                thumb.setImageResource(msg.imageRes)
                frame.findViewById<View>(R.id.video).visibility = View.GONE
                root.addView(frame)
            }

            if (msg.text.isNotEmpty()) {
                val bubble = TextView(root.context).apply {
                    text = msg.text
                    typeface = labelFont
                    textSize = 18f
                    setLineSpacing(4f, 1f)
                    val t = Colors.Theme(getColorCompat(convo.plateColorRes), colors)
                    setTextColor(if (msg.isMe) t.textPrimary else resolveThemeColor(R.attr.zineInk))
                    setBackgroundResource(if (msg.isMe) R.drawable.cz_9_slab_tintable else resolveThemeAttribute(R.attr.czCardBox))
                    backgroundTintList = if (msg.isMe) ColorStateList.valueOf(t.theme) else null
                    setPadding(42, 28, 42, 28)
                    maxWidth = (resources.displayMetrics.widthPixels * 0.78f).toInt()
                }
                root.addView(bubble)
            }

            if (msg.timestamp.isNotEmpty()) {
                val ts = TextView(root.context).apply {
                    text = msg.timestamp
                    typeface = bodyFont
                    textSize = 12f
                    setTextColor(resolveThemeColor(R.attr.zineInkSecondary))
                    setPadding(12, 6, 12, 0)
                }
                root.addView(ts)
            }
        }
    }
}
