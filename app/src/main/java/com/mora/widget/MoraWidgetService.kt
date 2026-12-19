package com.mora.widget

import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import androidx.annotation.RequiresApi

/** Messages affichés par le widget. */
fun widgetMessages(context: Context): List<ChatMessage> =
    MoraStore.history(context).ifEmpty {
        listOf(ChatMessage(ChatMessage.ROLE_MORA, context.getString(R.string.welcome)))
    }

private fun bubbleViews(context: Context, message: ChatMessage): RemoteViews {
    val style = Appearance.widget(context)
    val views = RemoteViews(context.packageName, R.layout.widget_chat_item)

    if (message.isUser) {
        views.setViewVisibility(R.id.bubble_mora_container, View.GONE)
        views.setViewVisibility(R.id.bubble_user_container, View.VISIBLE)
        views.setTextViewText(R.id.bubble_user_text, message.text)
    } else {
        views.setViewVisibility(R.id.bubble_user_container, View.GONE)
        views.setViewVisibility(R.id.bubble_mora_container, View.VISIBLE)
        views.setTextViewText(R.id.bubble_mora_text, message.text)
    }

    views.tint(R.id.bubble_user_text, "setBackgroundTintList", style.userBubble ?: style.accent)
    views.tint(R.id.bubble_mora_text, "setBackgroundTintList", style.moraBubble)
    views.color(context, R.id.bubble_mora_text, "setTextColor", style.text, R.color.text_primary)

    // Permet de passer en mode plein texte au clic sur n'importe quelle bulle
    val fillInIntent = Intent().apply { action = MoraWidget.ACTION_EXPAND_TEXT }
    views.setOnClickFillInIntent(R.id.bubble_mora_container, fillInIntent)
    views.setOnClickFillInIntent(R.id.bubble_user_container, fillInIntent)
    return views
}

/** Android 12+ : les bulles voyagent avec le widget, sans service. */
@RequiresApi(31)
fun chatItems(context: Context, messages: List<ChatMessage>): RemoteViews.RemoteCollectionItems {
    val builder = RemoteViews.RemoteCollectionItems.Builder()
        .setViewTypeCount(1)
        .setHasStableIds(false)
    messages.forEachIndexed { index, message ->
        builder.addItem(index.toLong(), bubbleViews(context, message))
    }
    return builder.build()
}

/** Android 8 à 11. */
class MoraWidgetService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory {
        return MoraChatFactory(applicationContext)
    }
}

class MoraChatFactory(private val context: Context) : RemoteViewsService.RemoteViewsFactory {

    private var messages = emptyList<ChatMessage>()

    override fun onCreate() = onDataSetChanged()

    override fun onDataSetChanged() {
        messages = widgetMessages(context)
    }

    override fun onDestroy() {
        messages = emptyList()
    }

    override fun getCount(): Int = messages.size
    override fun getViewAt(position: Int): RemoteViews = bubbleViews(context, messages[position])
    override fun getLoadingView(): RemoteViews? = null
    override fun getViewTypeCount(): Int = 1
    override fun getItemId(position: Int): Long = position.toLong()
    override fun hasStableIds(): Boolean = false
}
