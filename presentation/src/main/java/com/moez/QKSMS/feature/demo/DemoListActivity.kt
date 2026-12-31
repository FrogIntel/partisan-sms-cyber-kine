package com.moez.QKSMS.feature.demo

import android.os.Bundle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.moez.QKSMS.R
import com.moez.QKSMS.common.base.QkThemedActivity
import com.moez.QKSMS.common.util.extensions.setBackgroundTint
import com.moez.QKSMS.common.widget.ZineUi
import com.moez.QKSMS.injection.appComponent
import kotlinx.android.synthetic.main.container_activity.*

/** Demo Mode stand-in for the Blocked and Scheduled screens, filled with invented conversations. */
class DemoListActivity : QkThemedActivity() {

    companion object {
        const val EXTRA_FOLDER = "folder"
    }

    private val adapter by lazy { DemoConversationsAdapter(this) }
    private val folder by lazy { DemoFolder.valueOf(intent.getStringExtra(EXTRA_FOLDER) ?: DemoFolder.BLOCKED.name) }

    override fun onCreate(savedInstanceState: Bundle?) {
        appComponent.inject(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.container_activity)
        title = folder.name
        showBackButton(true)
        toolbarTitle.setBackgroundTint(colors.theme().theme)
        toolbarTitle.setTextColor(colors.theme().textPrimary)

        val ui = ZineUi(this, colors)
        container.addView(ui.column(
                ui.text(if (folder == DemoFolder.SCHEDULED) "Demo messages waiting to send" else "Demo senders on the block list", 14f)
                        .apply { setPadding(ui.dp(14), ui.dp(8), ui.dp(14), ui.dp(4)) },
                RecyclerView(this).apply {
                    layoutManager = LinearLayoutManager(this@DemoListActivity)
                    adapter = this@DemoListActivity.adapter
                    clipChildren = false
                }))
    }

    override fun onResume() {
        super.onResume()
        adapter.show(folder)
    }
}
