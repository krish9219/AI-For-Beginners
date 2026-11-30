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
            NotificationChannel(CHANNEL, ctx.getString(R.string.notif_channel), NotificationManager.IMPORTANCE_HIGH).apply {
                description = ctx.getString(R.string.notif_channel_desc)
            })
        if (Build.VERSION.SDK_INT >= 26) ctx.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL_FIND, ctx.getString(R.string.find_channel), NotificationManager.IMPORTANCE_HIGH).apply {
                description = ctx.getString(R.string.find_channel_desc)
            })
    }

    /** "Did you leave Reo behind?" (background watch). Tapping opens Find my Reo. */
    fun leftBehind(petName: String, minutesAgo: Int) {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val open = PendingIntent.getActivity(ctx, 1, Intent(ctx, MainActivity::class.java).putExtra("tab", "find")
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(ctx, CHANNEL_FIND).setSmallIcon(R.drawable.ic_stat_pet)
            .setContentTitle(ctx.getString(R.string.find_left_title, petName))
            .setContentText(ctx.resources.getQuantityString(R.plurals.find_left_body, minutesAgo, minutesAgo))
            .setContentIntent(open).setAutoCancel(true).setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setColor(0xFFE95A84.toInt()).build()
        runCatching { NotificationManagerCompat.from(ctx).notify(LEFT_BEHIND_ID, n) }
    }

    val inForeground get() = ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)

    fun message(from: String, m: ChatMessage, faceName: String?) {
        if (inForeground) return
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val open = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java).putExtra("tab", "chat")
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(ctx, CHANNEL).setSmallIcon(R.drawable.ic_stat_pet)
            .setContentTitle(from).setContentText(if (m.isFace) ctx.getString(R.string.notif_face, faceName ?: "") else m.text)
            .setContentIntent(open).setAutoCancel(true).setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setColor(0xFFE95A84.toInt()).build()
        runCatching { NotificationManagerCompat.from(ctx).notify((m.id and 0x7fffffff).toInt(), n) }
    }

    companion object { const val CHANNEL = "messages"; const val CHANNEL_FIND = "find"; const val LEFT_BEHIND_ID = 7001 }
}
