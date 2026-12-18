package com.kscho.way.auto.car

import com.kscho.way.auto.Fixtures
import com.kscho.way.auto.Fixtures.AT_0900
import com.kscho.way.auto.pickup.PickupCandidate
import com.kscho.way.domain.pickup.PickupState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeItemsTest {
  private val day = 24 * 60 * 60 * 1000L
  private val prepared = PickupCandidate.prepared(Fixtures.MINJUN, Fixtures.VILLA, Fixtures.YONSEI)
  private val recent = listOf(Fixtures.record("r-1", Fixtures.SEOYEON, AT_0900 - day), Fixtures.record("r-2", Fixtures.MINJUN, AT_0900 - 3 * day))

  @Test
  fun preparedPickup_comesFirst_thenDemo_thenRecentHistory() {
    val items = HomeItems.of(active = null, prepared = prepared, demo = PickupCandidate.demo(), recent = recent, needsLocation = false)

    assertEquals(
      listOf(PickupCandidate.Source.PREPARED, PickupCandidate.Source.DEMO, PickupCandidate.Source.RECENT, PickupCandidate.Source.RECENT),
      items.map { (it as HomeItem.Start).candidate.source },
    )
    assertEquals("민준 님 · 신촌 XX 빌라", items[0].title)
    assertEquals("휴대폰에서 준비한 픽업 · 목적지 연세대학교 정문", items[0].text)
    assertEquals("지난 픽업 · 12월 17일", items[2].text)
    assertEquals("신촌 XX 빌라 골목 입구 앞", (items[2] as HomeItem.Start).candidate.pointTitle)
  }

  @Test
  fun activePickup_replacesTheChoices() {
    val active = PickupState("p-1", "https://way.test/p/1", Fixtures.plan(), AT_0900, AT_0900 + 600_000)

    val items = HomeItems.of(active, prepared, null, recent, needsLocation = false)

    assertEquals(listOf(HomeItem.Active("서연 님 픽업 중", "픽업 위치로 가는 중")), items)
  }

  @Test
  fun missingLocationPermission_isAskedFirst() {
    val items = HomeItems.of(null, null, null, recent, needsLocation = true)

    assertTrue(items.first() is HomeItem.LocationPermission)
    assertEquals(3, items.size)
  }

  @Test
  fun withoutMyCar_saysWhereToSaveIt_aboveThePickups() {
    val items = HomeItems.of(null, prepared, null, recent, needsLocation = false, needsVehicle = true)

    assertEquals(HomeItem.VehicleMissing, items.first())
    assertEquals("차를 세운 뒤 휴대폰 WAY 앱의 '내 차'에 저장해 주세요", items.first().text)
    assertEquals(4, items.size)
  }

  @Test
  fun list_isCutAtSixRows() {
    val many = (1..10).map { Fixtures.record("r-$it", Fixtures.SEOYEON, AT_0900 - it * day) }

    assertEquals(HomeItems.MAX, HomeItems.of(null, prepared, null, many, needsLocation = false).size)
  }
}
