package com.kscho.way.data.phone.location

import android.Manifest
import android.app.Application
import android.location.Location
import android.location.LocationManager
import androidx.test.core.app.ApplicationProvider
import com.kscho.way.domain.model.geo.LatLng
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LocationManagerSourceTest {
  private val app = ApplicationProvider.getApplicationContext<Application>()

  @Test
  fun withoutPermission_givesNothing() = runTest {
    assertNull(LocationManagerSource(app).current())
  }

  @Test
  fun approximateLocationOnly_isNotPrecise() {
    shadowOf(app).grantPermissions(Manifest.permission.ACCESS_COARSE_LOCATION)
    val source = LocationManagerSource(app)
    assertTrue(source.granted)
    assertFalse(source.precise)

    shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
    assertTrue(source.precise)
  }

  @Test
  fun withPermission_givesThePhonePosition_andRemembersIt() = runTest {
    shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
    val manager = app.getSystemService(LocationManager::class.java)
    for (provider in manager.allProviders) {
      shadowOf(manager).setProviderEnabled(provider, true)
      shadowOf(manager).simulateLocation(
        Location(provider).apply {
          latitude = 37.5567
          longitude = 126.942
          time = System.currentTimeMillis()
        }
      )
    }

    val source = LocationManagerSource(app)
    assertEquals(LatLng(37.5567, 126.942), source.current())
    assertEquals(LatLng(37.5567, 126.942), source.last)
  }
}
