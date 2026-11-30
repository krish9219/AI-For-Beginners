package com.pocketreo.app.core

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import com.pocketreo.app.R
import com.pocketreo.app.ui.MainActivity

/** Shows a system notification for a message from your pair when the app isn't on screen. */
class Notifier(private val ctx: Context) {
    init {
        if (Build.VERSION.SDK_INT >= 26) ctx.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Messages from your pair", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "When your pet receives a message while it's connected to this phone"
            })
    }

    val inForeground get() = ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)

    fun message(from: String, m: ChatMessage, faceName: String?) {
        if (inForeground) return
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val open = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java).putExtra("tab", "chat")
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(ctx, CHANNEL).setSmallIcon(R.drawable.ic_stat_pet)
            .setContentTitle(from).setContentText(if (m.isFace) "sent you a face: ${faceName ?: ""}" else m.text)
            .setContentIntent(open).setAutoCancel(true).setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setColor(0xFFE95A84.toInt()).build()
        runCatching { NotificationManagerCompat.from(ctx).notify((m.id and 0x7fffffff).toInt(), n) }
    }

    companion object { const val CHANNEL = "messages" }
}
