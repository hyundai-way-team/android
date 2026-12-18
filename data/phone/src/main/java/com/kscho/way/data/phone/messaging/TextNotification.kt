package com.kscho.way.data.phone.messaging

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat

class TextNotification(context: Context) : TextNotifier {
  private val appContext = context.applicationContext
  private val manager = appContext.getSystemService(NotificationManager::class.java)

  override fun show(text: PendingText) {
    if (!allowed()) return
    manager.createNotificationChannel(NotificationChannel(CHANNEL, "링크 문자", NotificationManager.IMPORTANCE_HIGH))
    val open =
      PendingIntent.getActivity(
        appContext,
        ID,
        PhoneMessenger.composeIntent(text).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
      )
    val notification =
      NotificationCompat.Builder(appContext, CHANNEL)
        .setSmallIcon(android.R.drawable.sym_action_email)
        .setContentTitle("${text.to.callName} 님에게 링크 문자 보내기")
        .setContentText("누르면 문구가 채워진 문자 앱이 열려요. 차를 세운 뒤 보내 주세요.")
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setCategory(NotificationCompat.CATEGORY_MESSAGE)
        .setContentIntent(open)
        .addAction(0, "문자 보내기", open)
        .setAutoCancel(true)
        .build()
    manager.notify(ID, notification)
  }

  override fun clear() {
    manager.cancel(ID)
  }

  private fun allowed(): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
      ContextCompat.checkSelfPermission(appContext, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

  private companion object {
    const val CHANNEL = "pickup_text"
    const val ID = 2001
  }
}
