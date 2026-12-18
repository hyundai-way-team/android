package com.kscho.way.auto.phone

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.net.toUri
import com.kscho.way.auto.pickup.PickupCandidate
import com.kscho.way.data.navigation.TmapLinks
import com.kscho.way.domain.model.geo.LatLng
import com.kscho.way.domain.pickup.PickupState

data class TmapTarget(val name: String, val location: LatLng) {
  companion object {
    fun of(candidate: PickupCandidate) = TmapTarget(candidate.pointTitle, candidate.point)

    fun of(state: PickupState): TmapTarget? =
      if (!state.isBoarded) {
        TmapTarget(state.plan.pickupPoint.description.title, state.plan.pickupPoint.location)
      } else {
        state.plan.destination?.let { TmapTarget(it.name, it.location) }
      }
  }
}

class TmapLauncher(context: Context, private val appKey: String) {
  enum class Opened {
    TMAP,
    APP,
    STORE,
    NOTHING,
  }

  private val appContext = context.applicationContext

  fun installed(): Boolean = TmapLinks.PACKAGES.any(::installed)

  fun open(target: TmapTarget): Opened {
    if (installed()) {
      val links = listOf(TmapLinks.phoneRoute(appKey, target.name, target.location), TmapLinks.unofficialScheme(target.name, target.location)).distinct()
      if (links.any(::start)) return Opened.TMAP
      val launch = TmapLinks.PACKAGES.firstNotNullOfOrNull { appContext.packageManager.getLaunchIntentForPackage(it) }
      if (launch != null && start(launch)) return Opened.APP
    }
    if (start(TmapLinks.PLAY_STORE) || start(TmapLinks.PLAY_STORE_WEB)) return Opened.STORE
    return Opened.NOTHING
  }

  private fun installed(packageName: String): Boolean {
    val pm = appContext.packageManager
    return try {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        pm.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
      } else {
        @Suppress("DEPRECATION") pm.getPackageInfo(packageName, 0)
      }
      true
    } catch (e: PackageManager.NameNotFoundException) {
      false
    }
  }

  private fun start(uri: String): Boolean = start(Intent(Intent.ACTION_VIEW, uri.toUri()))

  private fun start(intent: Intent): Boolean =
    try {
      appContext.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
      true
    } catch (e: ActivityNotFoundException) {
      Log.w(TAG, "열 앱이 없음: ${intent.data?.scheme ?: intent.`package`}")
      false
    }

  private companion object {
    const val TAG = "WayTmap"
  }
}
