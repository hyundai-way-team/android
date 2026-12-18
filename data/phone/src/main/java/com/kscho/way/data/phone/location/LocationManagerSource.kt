package com.kscho.way.data.phone.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.kscho.way.domain.model.geo.LatLng
import java.util.concurrent.Executor
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

class LocationManagerSource(
  context: Context,
  private val timeoutMillis: Long = 5_000L,
) : PhoneLocationSource {
  private val appContext = context.applicationContext
  private val manager: LocationManager? = appContext.getSystemService(LocationManager::class.java)
  private val direct = Executor(Runnable::run)

  @Volatile
  override var last: LatLng? = null
    private set

  val granted: Boolean
    get() =
      listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION).any {
        ContextCompat.checkSelfPermission(appContext, it) == PackageManager.PERMISSION_GRANTED
      }

  val precise: Boolean
    get() = LocationPermission.precise(appContext)

  override suspend fun current(): LatLng? {
    val manager = manager ?: return last
    if (!granted) return last
    val provider = provider(manager) ?: return last
    val here = withTimeoutOrNull(timeoutMillis) { fix(manager, provider) } ?: lastKnown(manager, provider)
    here?.let { last = it }
    return here ?: last
  }

  private fun provider(manager: LocationManager): String? {
    val candidates = buildList {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(LocationManager.FUSED_PROVIDER)
      add(LocationManager.GPS_PROVIDER)
      add(LocationManager.NETWORK_PROVIDER)
    }
    val known = manager.allProviders.toSet()
    return candidates.firstOrNull { it in known && manager.isProviderEnabled(it) }
  }

  @SuppressLint("MissingPermission")
  private suspend fun fix(manager: LocationManager, provider: String): LatLng? =
    try {
      suspendCancellableCoroutine { cont ->
        val signal = CancellationSignal()
        cont.invokeOnCancellation { signal.cancel() }
        LocationManagerCompat.getCurrentLocation(manager, provider, signal, direct) { location: Location? ->
          if (cont.isActive) cont.resume(location?.toLatLng())
        }
      }
    } catch (_: SecurityException) {
      null
    }

  @SuppressLint("MissingPermission")
  private fun lastKnown(manager: LocationManager, provider: String): LatLng? =
    try {
      manager.getLastKnownLocation(provider)?.toLatLng()
    } catch (_: SecurityException) {
      null
    }

  private fun Location.toLatLng() = LatLng(latitude, longitude)
}
