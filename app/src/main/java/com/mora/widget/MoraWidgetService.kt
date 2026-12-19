package com.mora.widget

import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import android.widget.RemoteViewsService

class MoraWidgetService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory {
        return MoraChatFactory(applicationContext)
    }
}

class MoraChatFactory(private val context: Context) : RemoteViewsService.RemoteViewsFactory {

    private val messages = mutableListOf<ChatMessage>()

    override fun onCreate() {
        loadMessages()
    }

    override fun onDataSetChanged() {
        loadMessages()
    }

    private fun loadMessages() {
        messages.clear()
        messages.addAll(MoraStore.history(context))

        if (messages.isEmpty()) {
            messages.add(ChatMessage("mora", "Tout est en place, Commander."))
        }
    }

    override fun onDestroy() {
        messages.clear()
    }

    override fun getCount(): Int = messages.size

    override fun getViewAt(position: Int): RemoteViews {
        val msg = messages[position]
        val rv = RemoteViews(context.packageName, R.layout.widget_chat_item)

        if (msg.isUser) {
            rv.setViewVisibility(R.id.bubble_mora_container, View.GONE)
            rv.setViewVisibility(R.id.bubble_user_container, View.VISIBLE)
            rv.setTextViewText(R.id.bubble_user_text, msg.text)
        } else {
            rv.setViewVisibility(R.id.bubble_user_container, View.GONE)
            rv.setViewVisibility(R.id.bubble_mora_container, View.VISIBLE)
            rv.setTextViewText(R.id.bubble_mora_text, msg.text)
        }

        // Permet de passer en mode plein texte au clic sur n'importe quelle bulle
        val fillInIntent = Intent().apply {
            action = MoraWidget.ACTION_EXPAND_TEXT
        }
        rv.setOnClickFillInIntent(R.id.bubble_mora_container, fillInIntent)
        rv.setOnClickFillInIntent(R.id.bubble_user_container, fillInIntent)

        return rv
    }

    override fun getLoadingView(): RemoteViews? = null
    override fun getViewTypeCount(): Int = 1
    override fun getItemId(position: Int): Long = position.toLong()
    override fun hasStableIds(): Boolean = false
}