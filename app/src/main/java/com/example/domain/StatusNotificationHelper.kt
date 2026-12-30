package com.example.domain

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
import com.example.MainActivity
import com.example.R

class StatusNotificationHelper(private val context: Context) {

    fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                context.getString(R.string.notification_channel_id),
                context.getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = context.getString(R.string.notification_channel_desc)
                setShowBadge(false)
            }
            val manager = context.getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    fun hasPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun showAssistantStatus(enabled: Boolean, allowedCount: Int, hasApiKey: Boolean) {
        if (!enabled || !hasPermission()) {
            cancelStatus()
            return
        }
        val statusText = when {
            !hasApiKey -> "Chưa cấu hình Groq API Key — chạm để cài đặt."
            allowedCount == 0 -> "Chưa có số SIM 1 được phép — chạm để thêm."
            else -> "Sẵn sàng lọc $allowedCount số SIM 1 • Giới hạn 170 ký tự."
        }
        postNotification(
            id = NOTIFICATION_ID_STATUS,
            title = "SMS AI Assistant đang hoạt động",
            body = statusText,
            ongoing = false
        )
    }

    fun showReplyReady(senderDisplay: String, replyPreview: String) {
        if (!hasPermission()) return
        postNotification(
            id = NOTIFICATION_ID_REPLY,
            title = "Đã soạn trả lời cho $senderDisplay",
            body = replyPreview,
            ongoing = false
        )
    }

    fun cancelStatus() {
        runCatching {
            NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID_STATUS)
        }
    }

    private fun postNotification(id: Int, title: String, body: String, ongoing: Boolean) {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(
            context,
            context.getString(R.string.notification_channel_id)
        )
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setAutoCancel(!ongoing)
            .setOngoing(ongoing)
            .setContentIntent(pendingIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(id, notification)
        }
    }

    companion object {
        private const val NOTIFICATION_ID_STATUS = 1001
        private const val NOTIFICATION_ID_REPLY = 1002
    }
}
