package com.mora.widget

import android.content.Context
import android.content.res.ColorStateList
import android.os.Build
import android.widget.RemoteViews

/**
 * Applique une couleur choisie, ou celle du thème. La valeur est toujours écrite :
 * le lanceur réutilise les vues, une ancienne couleur resterait sinon.
 */
fun RemoteViews.color(context: Context, viewId: Int, method: String, custom: Int?, fallback: Int) {
    when {
        custom != null -> setInt(viewId, method, custom)
        // Android 12+ : la ressource suit le thème sans nouvelle mise à jour.
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> setColor(viewId, method, fallback)
        else -> setInt(viewId, method, context.getColor(fallback))
    }
}

/** Teinte d'un fond ou d'un indicateur : possible à partir d'Android 12 seulement. */
fun RemoteViews.tint(viewId: Int, method: String, custom: Int?, fallback: Int = 0) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    when {
        custom != null -> setColorStateList(viewId, method, ColorStateList.valueOf(custom))
        fallback != 0 -> setColorStateList(viewId, method, fallback)
        else -> setColorStateList(viewId, method, null as ColorStateList?)
    }
}
