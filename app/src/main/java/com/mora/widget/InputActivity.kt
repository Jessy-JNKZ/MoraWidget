package com.mora.widget

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.ImageView
import android.widget.TextView
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import org.json.JSONObject

class InputActivity : Activity() {

    companion object {
        const val EXTRA_VOICE = "voice"
        const val EXTRA_ATTACH = "attach"
        private const val STATE_ATTACHMENT = "attachment"
        private const val REQUEST_SPEECH = 1
        private const val STATE_LISTENING = "listening"
    }

    // Une autre fenêtre (dictée, choix d'un fichier) masque le clavier : ne pas fermer alors.
    private var listening = false
    private var picking = false
    private var keyboardWasVisible = false
    private var attachment: Attachment? = null
    private val picker = AttachmentPicker(this) { chosen ->
        picking = false
        if (chosen != null) showAttachment(chosen)
        showKeyboard()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setBackgroundDrawableResource(android.R.color.transparent)
        setContentView(R.layout.activity_input)

        val rootView = findViewById<View>(R.id.input_overlay_root)
        val input = findViewById<EditText>(R.id.quick_input)
        val sendBtn = findViewById<View>(R.id.quick_send)

        // Ferme la barre dès que le clavier est masqué + la place exactement au-dessus du clavier
        val extraMarginPx = (8 * resources.displayMetrics.density).toInt()

        ViewCompat.setOnApplyWindowInsetsListener(rootView) { view, insets ->
            val imeInsets = insets.getInsets(WindowInsetsCompat.Type.ime())
            val navInsets = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val isKeyboardVisible = insets.isVisible(WindowInsetsCompat.Type.ime())

            val bottomPadding = if (isKeyboardVisible) {
                imeInsets.bottom + extraMarginPx
            } else {
                navInsets.bottom + extraMarginPx
            }

            view.setPadding(view.paddingLeft, view.paddingTop, view.paddingRight, bottomPadding)

            if (isKeyboardVisible) {
                keyboardWasVisible = true
            } else if (keyboardWasVisible && !listening && !picking) {
                finish()
            }
            insets
        }

        // Ferme aussi si tu tapes dans la zone grisée au-dessus
        rootView.setOnClickListener { finish() }

        findViewById<View>(R.id.quick_mic).setOnClickListener { listen() }

        findViewById<View>(R.id.quick_attach).setOnClickListener { attach() }
        findViewById<View>(R.id.quick_attachment_remove).setOnClickListener {
            attachment?.let { Attachments.discard(this, it) }
            showAttachment(null)
        }
        picker.restore(savedInstanceState)
        savedInstanceState?.getString(STATE_ATTACHMENT)?.let { showAttachment(Attachment.from(JSONObject(it))) }
        picking = savedInstanceState?.getBoolean("picking") == true

        listening = savedInstanceState?.getBoolean(STATE_LISTENING) == true
        if (intent.getBooleanExtra(EXTRA_VOICE, false)) {
            // Ouvert par le micro du widget : la dictée d'abord, sans clavier.
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN)
            if (savedInstanceState == null) listen()
        } else if (intent.getBooleanExtra(EXTRA_ATTACH, false)) {
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN)
            if (savedInstanceState == null) attach()
        } else {
            input.requestFocus()
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE)
        }

        sendBtn.setOnClickListener { send() }
        input.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                send()
                true
            } else false
        }
    }

    private fun send() {
        val message = findViewById<EditText>(R.id.quick_input).text.toString().trim()
        when {
            message.isEmpty() && attachment == null -> finish()
            MoraChat.send(this, message, fromWidget = true, attachment) -> finish()
            // La saisie reste ouverte pour ne pas perdre le texte.
            else -> Toast.makeText(this, R.string.busy, Toast.LENGTH_SHORT).show()
        }
    }

    private fun attach() {
        picking = true
        picker.show()
    }

    private fun showAttachment(chosen: Attachment?) {
        attachment = chosen
        findViewById<View>(R.id.quick_attachment).visibility = if (chosen == null) View.GONE else View.VISIBLE
        if (chosen == null) return
        findViewById<TextView>(R.id.quick_attachment_name).text = chosen.name
        val image = findViewById<ImageView>(R.id.quick_attachment_image)
        val thumbnail = if (chosen.isImage) Attachments.thumbnail(this, chosen.file, 160) else null
        if (thumbnail != null) image.setImageBitmap(thumbnail) else image.setImageResource(R.drawable.ic_file)
    }

    private fun showKeyboard() {
        keyboardWasVisible = false
        val input = findViewById<EditText>(R.id.quick_input)
        input.requestFocus()
        input.postDelayed({
            getSystemService(InputMethodManager::class.java).showSoftInput(input, 0)
        }, 200)
    }

    private fun listen() {
        listening = Speech.start(this, REQUEST_SPEECH)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (picker.onActivityResult(requestCode, resultCode, data)) return
        if (requestCode != REQUEST_SPEECH) return
        listening = false
        val spoken = Speech.result(resultCode, data)
        if (spoken != null) {
            findViewById<EditText>(R.id.quick_input).setText(spoken)
            send()
        } else if (intent.getBooleanExtra(EXTRA_VOICE, false)) {
            finish()
        } else {
            showKeyboard()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(STATE_LISTENING, listening)
        outState.putBoolean("picking", picking)
        attachment?.let { outState.putString(STATE_ATTACHMENT, it.toJson().toString()) }
        picker.save(outState)
    }
}
