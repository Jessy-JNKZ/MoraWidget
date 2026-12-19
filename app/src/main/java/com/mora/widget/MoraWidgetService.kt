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

private fun bubbleViews(context: Context, message: ChatMessage, showImage: Boolean): RemoteViews {
    val style = Appearance.widget(context)
    val views = RemoteViews(context.packageName, R.layout.widget_chat_item)

    if (message.isUser) {
        views.setViewVisibility(R.id.bubble_mora_container, View.GONE)
        views.setViewVisibility(R.id.bubble_user_container, View.VISIBLE)
        // Vignette pour les images récentes, sinon une icône et le nom du fichier.
        val attachment = message.attachment
        val thumbnail = attachment?.takeIf { it.isImage && showImage }
            ?.let { Attachments.thumbnail(context, it.file, 240) }
        views.setViewVisibility(R.id.bubble_user_image, if (thumbnail != null) View.VISIBLE else View.GONE)
        thumbnail?.let { views.setImageViewBitmap(R.id.bubble_user_image, it) }

        val label = if (attachment != null && thumbnail == null) {
            listOf(attachment.name, message.text).filter { it.isNotEmpty() }.joinToString("\n")
        } else {
            message.text
        }
        views.setTextViewCompoundDrawablesRelative(
            R.id.bubble_user_text,
            if (attachment != null && thumbnail == null) R.drawable.ic_file else 0, 0, 0, 0
        )
        views.setViewVisibility(R.id.bubble_user_text, if (label.isEmpty()) View.GONE else View.VISIBLE)
        views.setTextViewText(R.id.bubble_user_text, label)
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
    views.setOnClickFillInIntent(R.id.bubble_user_image, fillInIntent)
    return views
}

private const val MAX_THUMBNAILS = 4

private fun recentImages(messages: List<ChatMessage>): Set<Int> =
    messages.indices.filter { messages[it].attachment?.isImage == true }.takeLast(MAX_THUMBNAILS).toSet()

/** Android 12+ : les bulles voyagent avec le widget, sans service. */
@RequiresApi(31)
fun chatItems(context: Context, messages: List<ChatMessage>): RemoteViews.RemoteCollectionItems {
    val builder = RemoteViews.RemoteCollectionItems.Builder()
        .setViewTypeCount(1)
        .setHasStableIds(false)
    val images = recentImages(messages)
    messages.forEachIndexed { index, message ->
        builder.addItem(index.toLong(), bubbleViews(context, message, index in images))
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
    override fun getViewAt(position: Int): RemoteViews = bubbleViews(context, messages[position], position in recentImages(messages))
    override fun getLoadingView(): RemoteViews? = null
    override fun getViewTypeCount(): Int = 1
    override fun getItemId(position: Int): Long = position.toLong()
    override fun hasStableIds(): Boolean = false
}
