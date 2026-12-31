package com.moez.QKSMS.common.widget

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.DialogInterface
import android.util.Base64
import android.view.LayoutInflater
import android.content.Context
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat.getSystemService
import com.moez.QKSMS.R
import kotlinx.android.synthetic.main.key_input_dialog.view.*
import javax.crypto.KeyGenerator


class KeyInputDialog(context: Activity, hint: String, val listener: (String) -> Unit) : AlertDialog(context) {

    private val layout = LayoutInflater.from(context).inflate(R.layout.key_input_dialog, null)

    init {
        layout.apply {
            field.hint = hint
            btnGenerateKey.setOnClickListener {
                generateKey()
            }
            btnCopyKey.setOnClickListener { copyKeyToClipboard(context, field) }
            // Accent slab, readable on light and dark themes
            val accent = android.util.TypedValue().let { a ->
                context.theme.resolveAttribute(android.R.attr.colorAccent, a, true)
                a.data
            }
            btnCopyKey.setBackgroundResource(R.drawable.cz_9_slab_tintable)
            btnCopyKey.backgroundTintList = android.content.res.ColorStateList.valueOf(accent)
            btnCopyKey.setTextColor(if (androidx.core.graphics.ColorUtils.calculateContrast(android.graphics.Color.WHITE,
                            androidx.core.graphics.ColorUtils.setAlphaComponent(accent, 255)) < 3.0) android.graphics.Color.BLACK else android.graphics.Color.WHITE)
            val ink = android.util.TypedValue().let { a ->
                context.theme.resolveAttribute(android.R.attr.textColorPrimary, a, true)
                if (a.resourceId != 0) androidx.core.content.ContextCompat.getColor(context, a.resourceId) else a.data
            }
            KeyHowTo.fill(keyHowBody, ink, accent)
            keyHowTitle.setOnClickListener {
                val open = keyHowBody.visibility != android.view.View.VISIBLE
                keyHowBody.visibility = if (open) android.view.View.VISIBLE else android.view.View.GONE
                keyHowTitle.setText(if (open) R.string.key_how_title_open else R.string.key_how_title)
            }
        }

        setView(layout)
        setButton(DialogInterface.BUTTON_NEGATIVE, context.getString(R.string.button_cancel), null as DialogInterface.OnClickListener?)
        setButton(DialogInterface.BUTTON_POSITIVE, context.getString(R.string.button_save), null as DialogInterface.OnClickListener?)
    }


    fun setText(text: String): KeyInputDialog {
        if (validate(text)) {
            layout.field.setText(text)
        } else {
            layout.field.setText(text)
            layout.field.error = context.resources.getString(R.string.invalid_key)
        }
        return this
    }

    companion object {
        /** Copies the key in [field]; says so, or says there is nothing to copy yet. */
        fun copyKeyToClipboard(context: Context, field: EditText) {
            val key = field.text.toString().trim()
            if (key.isEmpty()) {
                Toast.makeText(context, R.string.key_copy_empty, Toast.LENGTH_SHORT).show()
                return
            }
            val clipboard = getSystemService(context, ClipboardManager::class.java)
            if (clipboard == null) return
            com.moez.QKSMS.common.util.ClipboardUtils.copyKey(context, context.resources.getString(R.string.conversation_encryption_key_title), key.toString())
            field.selectAll()
            Toast.makeText(context, R.string.encryption_key_copied, Toast.LENGTH_SHORT).show()
        }
    }

    private fun EditText.copyToClipboard(): Boolean {
        val clipboard = getSystemService(context, ClipboardManager::class.java)
        return if (text.isNotBlank() && clipboard != null) {
            com.moez.QKSMS.common.util.ClipboardUtils.copyKey(context, resources.getString(R.string.conversation_encryption_key_title), text.toString())
            true
        } else false
    }

    private fun validate(text: String): Boolean {
        return try {
            if (text.isEmpty()) {
                return true
            }
            val data = Base64.decode(text, Base64.DEFAULT)
            data.size == 16 || data.size == 24 || data.size == 32
        } catch (ignored: IllegalArgumentException) {
            false
        }
    }

    private fun generateKey() {
        val keyGen = KeyGenerator.getInstance("AES")
        keyGen.init(256)
        val secretKey = keyGen.generateKey()
        layout.field.setText(Base64.encodeToString(secretKey.encoded, Base64.NO_WRAP))
    }

    /** Caps the scrolling content to the space left on screen, so nothing is cut off. */
    private fun fitToScreen() {
        val scroll = layout as? MaxHeightScrollView ?: return
        scroll.post {
            val screen = context.resources.displayMetrics.heightPixels
            val decor = window?.decorView ?: return@post
            // Everything in the dialog that is not the scrolling content (title, buttons, padding)
            val chrome = (decor.height - scroll.height).coerceAtLeast(0)
            val limit = (screen * 0.9f).toInt() - chrome - (decor.height - (window?.decorView?.height ?: 0))
            if (limit > 0) scroll.maxHeightPx = limit
        }
    }

    override fun show() {
        super.show()
        window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        fitToScreen()
        getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener {
            if (validate(layout.field.text.toString())) {
                listener(layout.field.text.toString())
                dismiss()
            } else {
                layout.field.error = context.resources.getString(R.string.invalid_key)
            }
        }
    }
}