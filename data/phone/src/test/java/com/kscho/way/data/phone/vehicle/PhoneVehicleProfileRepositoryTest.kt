package com.kscho.way.data.phone.vehicle

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.kscho.way.domain.model.vehicle.MyVehicle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PhoneVehicleProfileRepositoryTest {
  private val app = ApplicationProvider.getApplicationContext<Application>()

  @Test
  fun startsWithTheDefaultCar_andKeepsWhatTheDriverSaved() = runTest {
    val repo = PhoneVehicleProfileRepository(app)
    assertEquals(PhoneVehicleProfileRepository.DEFAULT, repo.myVehicle())

    repo.save(MyVehicle("검은색 쏘나타", "34나 5678", "박지훈"))
    assertEquals(MyVehicle("검은색 쏘나타", "34나 5678", "박지훈"), PhoneVehicleProfileRepository(app).myVehicle())
  }
}
