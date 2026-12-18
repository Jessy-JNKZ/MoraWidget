package com.mora.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Shader
import android.net.Uri
import android.view.View
import android.widget.RemoteViews

class MoraWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        updateAllWidgets(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val prefs = context.getSharedPreferences("mora_prefs", Context.MODE_PRIVATE)

        when (intent.action) {
            ACTION_TOGGLE_MODE -> {
                val currentMode = prefs.getInt("widget_mode", MODE_SPLIT)
                val nextMode = when (currentMode) {
                    MODE_IDLE -> MODE_SPLIT
                    MODE_SPLIT -> MODE_IDLE
                    MODE_FULL_TEXT -> MODE_SPLIT
                    else -> MODE_SPLIT
                }
                prefs.edit().putInt("widget_mode", nextMode).apply()
                if (nextMode != MODE_IDLE) {
                    scheduleIdleReset(context)
                } else {
                    cancelIdleReset(context)
                }
                updateAllWidgets(context)
            }
            ACTION_EXPAND_TEXT -> {
                prefs.edit().putInt("widget_mode", MODE_FULL_TEXT).apply()
                scheduleIdleReset(context)
                updateAllWidgets(context)
            }
            ACTION_AUTO_IDLE -> {
                val isThinking = prefs.getBoolean("is_thinking", false)
                if (!isThinking) {
                    prefs.edit().putInt("widget_mode", MODE_IDLE).apply()
                    updateAllWidgets(context)
                }
            }
        }
    }

    companion object {
        const val ACTION_TOGGLE_MODE = "com.mora.widget.ACTION_TOGGLE_MODE"
        const val ACTION_EXPAND_TEXT = "com.mora.widget.ACTION_EXPAND_TEXT"
        const val ACTION_AUTO_IDLE = "com.mora.widget.ACTION_AUTO_IDLE"

        const val MODE_IDLE = 0       // Mora centrée seule
        const val MODE_SPLIT = 1      // Mora à gauche + bulles à droite
        const val MODE_FULL_TEXT = 2  // Bulles pleine largeur

        private const val IDLE_TIMEOUT_MS = 30_000L // 30 secondes

        fun resolveAvatarRes(name: String?): Int {
            return when (name) {
                "travail" -> R.drawable.mora_travail
                "idle" -> R.drawable.mora_idle
                "celebration" -> R.drawable.mora_celebration
                else -> R.drawable.mora_celebration
            }
        }

        fun createSoftEdgeBitmap(context: Context, resId: Int): Bitmap {
            val src = BitmapFactory.decodeResource(context.resources, resId)
            val width = src.width
            val height = src.height

            val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(output)
            canvas.drawBitmap(src, 0f, 0f, null)

            // Masque radial en vraie transparence (alpha) : aucune bordure nette
            val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
                shader = RadialGradient(
                    width / 2f,
                    height / 2f,
                    minOf(width, height) * 0.50f,
                    intArrayOf(Color.BLACK, Color.BLACK, Color.TRANSPARENT),
                    floatArrayOf(0f, 0.62f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), maskPaint)
            return output
        }

        fun scheduleIdleReset(context: Context) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val intent = Intent(context, MoraWidget::class.java).apply {
                action = ACTION_AUTO_IDLE
            }
            val pending = PendingIntent.getBroadcast(
                context, 99, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            alarmManager.cancel(pending)
            alarmManager.set(
                AlarmManager.RTC,
                System.currentTimeMillis() + IDLE_TIMEOUT_MS,
                pending
            )
        }

        fun cancelIdleReset(context: Context) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val intent = Intent(context, MoraWidget::class.java).apply {
                action = ACTION_AUTO_IDLE
            }
            val pending = PendingIntent.getBroadcast(
                context, 99, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            alarmManager.cancel(pending)
        }

        fun updateAllWidgets(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, MoraWidget::class.java))
            val prefs = context.getSharedPreferences("mora_prefs", Context.MODE_PRIVATE)
            val mode = prefs.getInt("widget_mode", MODE_SPLIT)
            val isThinking = prefs.getBoolean("is_thinking", false)

            // Résolution par nom (String) et non plus par ID numérique Int
            val avatarName = prefs.getString("current_avatar_name", "celebration")
            val avatarResId = resolveAvatarRes(avatarName)
            val softBitmap = createSoftEdgeBitmap(context, avatarResId)

            val inputPending = PendingIntent.getActivity(
                context, 1,
                Intent(context, InputActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val appPending = PendingIntent.getActivity(
                context, 2,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val settingsPending = PendingIntent.getActivity(
                context, 3,
                Intent(context, MainActivity::class.java).apply {
                    putExtra("open_settings", true)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val togglePending = PendingIntent.getBroadcast(
                context, 4,
                Intent(context, MoraWidget::class.java).apply { action = ACTION_TOGGLE_MODE },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val expandTemplatePending = PendingIntent.getBroadcast(
                context, 5,
                Intent(context, MoraWidget::class.java).apply { action = ACTION_EXPAND_TEXT },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            )

            for (id in ids) {
                val serviceIntent = Intent(context, MoraWidgetService::class.java).apply {
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                    data = Uri.parse(toUri(Intent.URI_INTENT_SCHEME))
                }

                val views = RemoteViews(context.packageName, R.layout.mora_widget).apply {
                    setImageViewBitmap(R.id.mora_widget_avatar, softBitmap)
                    setRemoteAdapter(R.id.mora_widget_list, serviceIntent)
                    setPendingIntentTemplate(R.id.mora_widget_list, expandTemplatePending)

                    setViewVisibility(
                        R.id.mora_thinking_ring,
                        if (isThinking) View.VISIBLE else View.GONE
                    )

                    when (mode) {
                        MODE_IDLE -> {
                            setViewVisibility(R.id.mora_widget_avatar_wrap, View.VISIBLE)
                            setViewVisibility(R.id.mora_widget_history_wrap, View.GONE)
                        }
                        MODE_SPLIT -> {
                            setViewVisibility(R.id.mora_widget_avatar_wrap, View.VISIBLE)
                            setViewVisibility(R.id.mora_widget_history_wrap, View.VISIBLE)
                        }
                        MODE_FULL_TEXT -> {
                            setViewVisibility(R.id.mora_widget_avatar_wrap, View.GONE)
                            setViewVisibility(R.id.mora_widget_history_wrap, View.VISIBLE)
                        }
                    }

                    setOnClickPendingIntent(R.id.mora_widget_input_bar, inputPending)
                    setOnClickPendingIntent(R.id.mora_widget_avatar, appPending)
                    setOnClickPendingIntent(R.id.mora_widget_settings, settingsPending)
                    setOnClickPendingIntent(R.id.mora_widget_toggle, togglePending)
                }

                manager.updateAppWidget(id, views)
                manager.notifyAppWidgetViewDataChanged(id, R.id.mora_widget_list)
            }
        }
    }
}