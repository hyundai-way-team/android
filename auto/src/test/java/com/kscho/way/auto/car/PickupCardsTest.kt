package com.kscho.way.auto.car

import com.kscho.way.auto.Fixtures
import com.kscho.way.auto.Fixtures.AT_0900
import com.kscho.way.domain.model.geo.LatLng
import com.kscho.way.domain.model.passenger.LocationSharing
import com.kscho.way.domain.model.passenger.PassengerStatus
import com.kscho.way.domain.model.passenger.WalkRoute
import com.kscho.way.domain.pickup.PickupPhase
import com.kscho.way.domain.pickup.PickupState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PickupCardsTest {
  private val driving = PickupState("p-1", "https://way.test/p/1", Fixtures.plan(), startedAtMillis = AT_0900, arrivalAtMillis = AT_0900 + 600_000)
  private val waiting = driving.copy(phase = PickupPhase.WAITING, arrivedAtMillis = AT_0900 + 540_000)
  private val boarded = waiting.copy(phase = PickupPhase.BOARDED, boardedAtMillis = AT_0900 + 560_000, destinationArrivalAtMillis = AT_0900 + 1_500_000)

  @Test
  fun driving_showsRemainingTime_arrivalClock_andPassengerStatus() {
    val card = PickupCards.of(driving.copy(carLocation = Fixtures.CAR))

    assertEquals("서연 님 픽업", card.title)
    assertEquals(PickupCard.Line("픽업 위치로 가는 중", "약 10분 · 09:10 도착 예정"), card.lines[0])
    assertEquals(PickupCard.Line("서연 님", "아직 링크를 열지 않았어요"), card.lines[1])
    assertEquals("신촌 XX 빌라 골목 입구 앞", card.lines[2].title)
    assertEquals(listOf(PickupAction.ARRIVED, PickupAction.BOARDED), card.actions)
    assertEquals(PickupAction.CANCEL, card.stripAction)
  }

  @Test
  fun beforeTheFirstLocation_theDriverIsToldToTapArrived() {
    assertEquals("위치를 아직 받지 못했어요. 도착하면 '도착했어요'를 눌러 주세요", PickupCards.of(driving).lines[0].note)
    assertNull(PickupCards.of(driving.copy(carLocation = Fixtures.CAR)).lines[0].note)
  }

  @Test
  fun secondsWithinTheSameMinute_giveTheSameCard_soTheCarScreenIsNotRedrawn() {
    assertEquals(PickupCards.of(driving.copy(remainingSeconds = 590)), PickupCards.of(driving.copy(remainingSeconds = 581)))
  }

  @Test
  fun withinAPhase_titleAndRowTitlesNeverChange_soEveryUpdateIsARefresh() {
    val drivingStates =
      listOf(
        driving,
        driving.copy(remainingSeconds = 1_234, arrivalAtMillis = AT_0900 + 1_234_000, carLocation = Fixtures.CAR),
        driving.copy(remainingSeconds = 61, remainingMeters = 400, carLocation = Fixtures.ALLEY),
        driving.copy(remainingSeconds = null),
        driving.copy(passenger = PassengerStatus(linkOpened = true, sharing = LocationSharing.SHARING, late = true)),
      )
    val waitingStates = listOf(waiting, waiting.copy(callOffered = true), waiting.copy(passenger = PassengerStatus(linkOpened = true, sharing = LocationSharing.ENDED)))
    val boardedStates = listOf(boarded, boarded.copy(destinationArrivalAtMillis = null), boarded.copy(nextCanceled = true))
    val noDestination = boarded.copy(plan = Fixtures.plan(destination = null))
    val boardedWithoutDestination = listOf(noDestination, noDestination.copy(nextCanceled = true))

    listOf(drivingStates, waitingStates, boardedStates, boardedWithoutDestination).forEach { states ->
      assertEquals(1, states.map { PickupCards.of(it).layout }.distinct().size)
    }
  }

  @Test
  fun waiting_showsTheEndTimeOfTheWait_notACountdown() {
    val card = PickupCards.of(waiting)

    assertEquals(PickupCard.Line("픽업 위치에 도착했어요", "09:10:00 까지 기다려요"), card.lines[0])
    assertEquals(listOf(PickupAction.BOARDED), card.actions)
    assertEquals(PickupAction.CANCEL, card.stripAction)
  }

  @Test
  fun waiting_afterTheCallOffer_putsCallFirst() {
    val card = PickupCards.of(waiting.copy(callOffered = true))

    assertEquals(listOf(PickupAction.CALL, PickupAction.BOARDED), card.actions)
  }

  @Test
  fun boarded_withDestination_offersGuidanceThere_andFinish() {
    val card = PickupCards.of(boarded)

    assertEquals("탑승 완료", card.title)
    assertEquals(PickupCard.Line("목적지 · 연세대학교 정문", "09:25 도착 예정"), card.lines[1])
    assertEquals(listOf(PickupAction.TO_DESTINATION, PickupAction.FINISH), card.actions)
    assertNull(card.stripAction)
  }

  @Test
  fun boarded_withoutDestination_doesNotPromiseAMapApp() {
    val card = PickupCards.of(boarded.copy(plan = Fixtures.plan(destination = null)))

    assertEquals(listOf(PickupCard.Line("서연 님이 탑승했어요", "곧 픽업을 마쳐요"), PickupCard.Line("목적지 없음", "안내를 마쳤어요")), card.lines)
  }

  @Test
  fun boarded_withoutDestination_orAfterCancelingTheNextLeg_onlyFinishes() {
    assertEquals(listOf(PickupAction.FINISH), PickupCards.of(boarded.copy(plan = Fixtures.plan(destination = null))).actions)
    assertEquals(listOf(PickupAction.FINISH), PickupCards.of(boarded.copy(nextCanceled = true)).actions)
  }

  @Test
  fun passengerLine_followsWhatThePassengerDid() {
    assertEquals("링크를 확인했어요", PickupCards.passengerLine(PassengerStatus(linkOpened = true)))
    assertEquals("위치를 공유하고 있어요", PickupCards.passengerLine(PassengerStatus(linkOpened = true, sharing = LocationSharing.SHARING)))
    assertEquals("링크를 확인했어요 · 위치는 공유하지 않아요", PickupCards.passengerLine(PassengerStatus(linkOpened = true, sharing = LocationSharing.DECLINED)))
    assertEquals(
      "걸어오는 중 · 도보 약 2분 · 조금 늦는대요",
      PickupCards.passengerLine(
        PassengerStatus(linkOpened = true, sharing = LocationSharing.SHARING, late = true, walk = WalkRoute(listOf(LatLng(37.0, 127.0)), 120, 100))
      ),
    )
  }
}
