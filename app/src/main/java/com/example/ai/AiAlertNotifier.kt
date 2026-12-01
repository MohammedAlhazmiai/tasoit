package com.example.ai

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

object AiAlertNotifier {
  private const val CHANNEL_ID = "ai_spam_alerts"
  private const val CHANNEL_NAME = "تنبيهات المراقب الذكي للرشق"

  fun showSpamAlertNotification(
    context: Context,
    contestantName: String,
    contestantNumber: Int,
    removedCount: Int,
    attackType: String,
  ) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      val granted =
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
          PackageManager.PERMISSION_GRANTED
      if (!granted) return
    }

    val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val channel =
        NotificationChannel(CHANNEL_ID, CHANNEL_NAME, NotificationManager.IMPORTANCE_HIGH).apply {
          description = "إشعارات رصد وحذف التصويت الوهمي تلقائياً"
        }
      manager.createNotificationChannel(channel)
    }

    val openIntent =
      Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
      }
    val pendingIntent =
      PendingIntent.getActivity(
        context,
        contestantNumber,
        openIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val notification =
      NotificationCompat.Builder(context, CHANNEL_ID)
        .setSmallIcon(R.mipmap.ic_launcher)
        .setContentTitle("⚠️ رشق وهمي على المتسابق [ $contestantNumber ] $contestantName")
        .setContentText("تم حذف $removedCount صوت وهمي ($attackType). اضغط لاتخاذ قرار الإبقاء أو الإزالة.")
        .setStyle(
          NotificationCompat.BigTextStyle()
            .bigText(
              "رصد المراقب الذكي Gemini ($attackType) على المتسابق رقم [ $contestantNumber ] $contestantName وحذف $removedCount صوتاً وهمياً تلقائياً. افتح التطبيق لاختيار إزالة المتسابق أو إبقائه أو إبلاغ المشرف عبر واتساب."
            )
        )
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setContentIntent(pendingIntent)
        .setAutoCancel(true)
        .build()

    NotificationManagerCompat.from(context).notify(1000 + contestantNumber, notification)
  }
}
