package com.kscho.way.server.pickup

import com.kscho.way.data.dto.LatLngDto
import com.kscho.way.data.fake.FakeWorld
import com.kscho.way.data.request.ArrivalRequest
import com.kscho.way.data.request.CreatePickupRequest
import com.kscho.way.data.request.DriverStatusRequest
import com.kscho.way.data.request.NotificationRequest
import com.kscho.way.data.request.NotificationType
import com.kscho.way.data.response.WalkRouteResponse
import com.kscho.way.server.WayJson
import com.kscho.way.server.sms.OutboxTextLog
import com.kscho.way.server.walk.WalkAnswer
import java.io.File
import java.time.LocalDateTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * iPhone App Clip·앱(WayKit `PassengerView`)이 읽는 동승자 화면 상태 JSON 본보기가 서버가 실제로 내는 것과 같은지 본다.
 * 본보기는 ios/WayKit/Tests/WayPassengerTests/Fixtures 에 있고 Swift 시험이 같은 파일을 푼다.
 * 서버 모양을 바꿨으면 `WAY_WRITE_FIXTURES=1 ./gradlew :server:test --tests '*PassengerViewFixtureTest*'` 로 다시 쓴다.
 */
class PassengerViewFixtureTest {
  private val dir = File(System.getProperty("way.passengerFixtures") ?: error("way.passengerFixtures 가 없어요"))
  private val pretty = Json {
    prettyPrint = true
    encodeDefaults = true
  }

  private fun epoch(text: String) = LocalDateTime.parse(text).atZone(FakeWorld.ZONE).toInstant().toEpochMilli()

  private var now = epoch("2026-11-09T09:30:00")
  private val pickupPoint = LatLngDto(37.5567, 126.942)
  private val car = LatLngDto(37.5590, 126.9460)
  private val hub =
    PickupHub(
      clock = { now },
      texts = OutboxTextLog(clock = { now }),
      linkBase = "https://way.example",
      walkRoute = { from, to -> WalkAnswer.Found(WalkRouteResponse(listOf(from, LatLngDto(37.5572, 126.9421), to), meters = 120, seconds = 107)) },
      carRoute = { from, to -> WalkAnswer.Found(WalkRouteResponse(listOf(from, LatLngDto(37.5580, 126.9440), to), meters = 900, seconds = 180)) },
      scope = CoroutineScope(Dispatchers.Unconfined),
    )

  private val request =
    CreatePickupRequest(
      passengerName = "이서연",
      passengerCallName = "서연",
      placeName = "신촌 XX 빌라",
      pickupPoint = pickupPoint,
      pickupTitle = "신촌 XX 빌라 골목 입구 앞",
      pickupDetail = "신촌로 · 도로 북쪽(빌라 쪽) 인도",
      arrivalAtEpochMillis = epoch("2026-11-09T09:50:00"),
      vehicleDescription = "흰색 아반떼",
      plateNumber = "12가 3456",
      driverName = "김도윤",
      driverCallName = "도윤",
    )

  private fun check(name: String, view: PassengerViewDto) {
    val file = dir.resolve(name)
    val actual = pretty.encodeToString(view)
    if (System.getenv("WAY_WRITE_FIXTURES") == "1") file.writeText(actual + "\n")
    assertEquals("$name 이 서버 응답과 달라요", Json.parseToJsonElement(actual), Json.parseToJsonElement(file.readText()))
    // 앱·웹이 실제로 받는 WayJson 과도 같은 값
    assertEquals(Json.parseToJsonElement(WayJson.encodeToString(view)), Json.parseToJsonElement(file.readText()))
  }

  @Test
  fun fixtures_matchWhatTheServerSends() {
    val created = hub.create(request)
    val token = created.shareUrl.substringAfterLast("/p/")
    check("passenger-view-new.json", hub.view(token))

    now = epoch("2026-11-09T09:38:00")
    hub.reportDriver(created.pickupId, DriverStatusRequest(car, remainingSeconds = 720, remainingMeters = 3_200, arrivalAtEpochMillis = epoch("2026-11-09T09:52:00")))
    hub.notify(created.pickupId, NotificationRequest(NotificationType.ETA_CHANGED, epoch("2026-11-09T09:55:00"), epoch("2026-11-09T09:50:00")))
    hub.openLink(token)
    hub.setSharing(token, allow = true)
    hub.updateLocation(token, LatLngDto(37.5577, 126.9422))
    check("passenger-view-en-route.json", hub.view(token))

    now = epoch("2026-11-09T09:55:10")
    hub.markLate(token)
    hub.arrival(created.pickupId, ArrivalRequest(arrivedAtEpochMillis = now, waitSeconds = 60))
    check("passenger-view-arrived.json", hub.view(token))
  }
}
