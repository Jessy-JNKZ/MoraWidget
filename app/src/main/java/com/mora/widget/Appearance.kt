package com.mora.widget

import android.content.Context
import androidx.core.graphics.toColorInt
import org.json.JSONObject

/** Personnalisation du widget. Une couleur nulle suit le thème clair/sombre. */
class WidgetStyle(
    val background: Int?,
    /** Opacité du fond, de 0 à 100. */
    val opacity: Int?,
    val text: Int?,
    val accent: Int?,
    val userBubble: Int?,
    val moraBubble: Int?,
    /** Vitesse d'animation en pourcentage. */
    val speed: Int,
    /** Secondes avant le retour au repos ; 0 = jamais. */
    val idleDelay: Int,
    val ring: Boolean,
    private val animations: JSONObject?,
) {
    fun animationId(slot: Slot): String =
        animations?.optString(slot.id)
            ?.takeIf { it.startsWith("custom_") || BuiltInAnimation.find(it) != null }
            ?: slot.fallback.id
}

/** La page de réglages enregistre tout l'aspect dans un seul objet JSON. */
object Appearance {
    private const val KEY = "appearance"

    fun json(context: Context): String = MoraStore.prefs(context).getString(KEY, null) ?: "{}"

    fun save(context: Context, json: JSONObject) {
        MoraStore.prefs(context).edit().putString(KEY, json.toString()).apply()
    }

    fun widget(context: Context): WidgetStyle {
        val w = try {
            JSONObject(json(context)).optJSONObject("widget")
        } catch (_: Exception) {
            null
        } ?: JSONObject()

        fun color(key: String): Int? = try {
            w.optString(key).takeIf { it.startsWith("#") }?.toColorInt()
        } catch (_: IllegalArgumentException) {
            null
        }

        return WidgetStyle(
            background = color("background"),
            opacity = if (w.isNull("opacity")) null else w.optInt("opacity").coerceIn(0, 100),
            text = color("text"),
            accent = color("accent"),
            userBubble = color("userBubble"),
            moraBubble = color("moraBubble"),
            speed = w.optInt("speed", 100).coerceIn(50, 200),
            idleDelay = w.optInt("idleDelay", 30).coerceAtLeast(0),
            ring = w.optBoolean("ring", true),
            animations = w.optJSONObject("anim"),
        )
    }
}
