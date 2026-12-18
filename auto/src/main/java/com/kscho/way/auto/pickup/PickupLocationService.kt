package com.kscho.way.auto.pickup

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.kscho.way.auto.WayAutoApp
import com.kscho.way.auto.phone.MainActivity
import com.kscho.way.domain.pickup.PickupState
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class PickupLocationService : Service() {
  private val scope = MainScope()
  private var shown: Pair<String, String>? = null

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onCreate() {
    super.onCreate()
    val coordinator = (application as WayAutoApp).graph.coordinator
    val manager = getSystemService(NotificationManager::class.java)
    manager.createNotificationChannel(NotificationChannel(CHANNEL, "픽업 진행", NotificationManager.IMPORTANCE_LOW))
    try {
      ServiceCompat.startForeground(this, ID, notification(coordinator.state.value), ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
    } catch (e: RuntimeException) {
      Log.w(TAG, "위치 포그라운드 서비스를 시작하지 못함(권한 또는 앱이 보이지 않음)", e)
      stopSelf()
      return
    }
    scope.launch {
      coordinator.state.collect { state ->
        if (state == null) {
          stopSelf()
          return@collect
        }
        val now = state.plan.passenger.callName to state.plan.pickupPoint.description.title
        if (now != shown) {
          shown = now
          manager.notify(ID, notification(state))
        }
      }
    }
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_NOT_STICKY

  override fun onDestroy() {
    scope.cancel()
    super.onDestroy()
  }

  private fun notification(state: PickupState?) =
    NotificationCompat.Builder(this, CHANNEL)
      .setSmallIcon(android.R.drawable.ic_menu_mylocation)
      .setContentTitle(state?.let { "${it.plan.passenger.callName} 님 픽업 중" } ?: "픽업 중")
      .setContentText(state?.plan?.pickupPoint?.description?.title)
      .setContentIntent(PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE))
      .setOngoing(true)
      .setOnlyAlertOnce(true)
      .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
      .build()

  companion object {
    private const val TAG = "WayPickup"
    private const val CHANNEL = "pickup_ongoing"
    private const val ID = 1001

    fun start(context: Context): Boolean {
      val located =
        listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION).any {
          ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }
      if (!located) return false
      return try {
        ContextCompat.startForegroundService(context, Intent(context, PickupLocationService::class.java))
        true
      } catch (e: IllegalStateException) {
        Log.w(TAG, "픽업 서비스를 시작하지 못함(앱이 뒤에 있음)", e)
        false
      }
    }
  }
}
