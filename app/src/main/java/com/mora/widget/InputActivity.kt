package com.mora.widget

import android.app.Activity
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

class InputActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setBackgroundDrawableResource(android.R.color.transparent)
        setContentView(R.layout.activity_input)

        val rootView = findViewById<View>(R.id.input_overlay_root)
        val input = findViewById<EditText>(R.id.quick_input)
        val sendBtn = findViewById<TextView>(R.id.quick_send)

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
            } else if (keyboardWasVisible) {
                finish()
            }
            insets
        }

        // Ferme aussi si tu tapes dans la zone grisée au-dessus
        rootView.setOnClickListener { finish() }

        input.requestFocus()
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE)

        val sendAction = {
            val message = input.text.toString().trim()
            when {
                message.isEmpty() -> finish()
                MoraChat.send(this, message, fromWidget = true) -> finish()
                // La saisie reste ouverte pour ne pas perdre le texte.
                else -> Toast.makeText(this, "Mora répond déjà, Commander.", Toast.LENGTH_SHORT).show()
            }
        }

        sendBtn.setOnClickListener { sendAction() }
        input.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                sendAction()
                true
            } else false
        }
    }
}
