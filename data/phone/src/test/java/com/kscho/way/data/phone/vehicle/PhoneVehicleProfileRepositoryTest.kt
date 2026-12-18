package com.kscho.way.data.phone.vehicle

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.kscho.way.domain.model.vehicle.MyVehicle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PhoneVehicleProfileRepositoryTest {
  private val app = ApplicationProvider.getApplicationContext<Application>()
  private val sonata = MyVehicle("검은색 쏘나타", "34나 5678", "박지훈")

  @Test
  fun untilTheDriverSavesACar_thereIsNone_soNoMadeUpCarReachesThePassenger() = runTest {
    val repo = PhoneVehicleProfileRepository(app)

    assertNull(repo.current.value)
    val missing = runCatching { repo.myVehicle() }.exceptionOrNull()
    assertEquals("차를 세운 뒤 휴대폰에서 내 차 정보를 저장해 주세요", missing?.message)
  }

  @Test
  fun demoMode_usesTheExampleCar_untilTheDriverSavesTheirOwn() = runTest {
    val repo = PhoneVehicleProfileRepository(app, fallback = PhoneVehicleProfileRepository.DEMO)
    assertEquals(PhoneVehicleProfileRepository.DEMO, repo.myVehicle())

    repo.save(sonata)
    assertEquals(sonata, repo.current.value)
    assertEquals(sonata, PhoneVehicleProfileRepository(app, fallback = PhoneVehicleProfileRepository.DEMO).myVehicle())
  }

  @Test
  fun keepsWhatTheDriverSaved() = runTest {
    PhoneVehicleProfileRepository(app).save(sonata)

    assertEquals(sonata, PhoneVehicleProfileRepository(app).myVehicle())
  }
}
