package com.mora.widget

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.Toast
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

class InputActivity : Activity() {

    companion object {
        const val EXTRA_VOICE = "voice"
        private const val REQUEST_SPEECH = 1
        private const val STATE_LISTENING = "listening"
    }

    // La fenêtre de dictée masque le clavier : il ne faut pas fermer la saisie alors.
    private var listening = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setBackgroundDrawableResource(android.R.color.transparent)
        setContentView(R.layout.activity_input)

        val rootView = findViewById<View>(R.id.input_overlay_root)
        val input = findViewById<EditText>(R.id.quick_input)
        val sendBtn = findViewById<View>(R.id.quick_send)

        // Ferme la barre dès que le clavier est masqué + la place exactement au-dessus du clavier
        var keyboardWasVisible = false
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
            } else if (keyboardWasVisible && !listening) {
                finish()
            }
            insets
        }

        // Ferme aussi si tu tapes dans la zone grisée au-dessus
        rootView.setOnClickListener { finish() }

        findViewById<View>(R.id.quick_mic).setOnClickListener { listen() }

        listening = savedInstanceState?.getBoolean(STATE_LISTENING) == true
        if (intent.getBooleanExtra(EXTRA_VOICE, false)) {
            // Ouvert par le micro du widget : la dictée d'abord, sans clavier.
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN)
            if (savedInstanceState == null) listen()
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
            message.isEmpty() -> finish()
            MoraChat.send(this, message, fromWidget = true) -> finish()
            // La saisie reste ouverte pour ne pas perdre le texte.
            else -> Toast.makeText(this, R.string.busy, Toast.LENGTH_SHORT).show()
        }
    }

    private fun listen() {
        listening = Speech.start(this, REQUEST_SPEECH)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQUEST_SPEECH) return
        listening = false
        val spoken = Speech.result(resultCode, data)
        if (spoken != null) {
            findViewById<EditText>(R.id.quick_input).setText(spoken)
            send()
        } else if (intent.getBooleanExtra(EXTRA_VOICE, false)) {
            finish()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(STATE_LISTENING, listening)
    }
}
