package com.kscho.way.data.tmap

import com.kscho.way.domain.model.geo.LatLng
import com.kscho.way.domain.model.route.TurnKind
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TmapParserTest {
  @Test
  fun everyFixture_isListed_andParses() {
    val folder = File(requireNotNull(javaClass.classLoader.getResource("tmap")).toURI())
    assertEquals(folder.list()!!.filter { it.endsWith(".json") }.sorted(), TmapFixtures.ALL.sorted())

    for (name in TmapFixtures.ALL) {
      val body = TmapFixtures.read(name)
      val parsed: Any? =
        when {
          name.startsWith("error-") -> TmapParser.error(body)
          name.contains("route") -> TmapParser.route(body)
          name.startsWith("pois-") -> TmapParser.pois(body)?.takeIf { it.isNotEmpty() }
          name.startsWith("reverse-") -> TmapParser.address(body)
          else -> error("$name 을 어떻게 읽을지 몰라요")
        }
      assertNotNull(name, parsed)
    }
  }

  @Test
  fun carRouteFull_joinsThePath_andKeepsTurnsAfterTheStart() {
    val route = TmapParser.route(TmapFixtures.read("car-route-full.json"))!!

    assertEquals(2_536, route.meters)
    assertEquals(787, route.seconds)
    assertEquals(
      listOf(
        LatLng(37.56468648536046, 126.98217734415019),
        LatLng(37.56478090999186, 126.98218567722524),
        LatLng(37.56479758221437, 126.98238012895044),
        LatLng(37.56596961744713, 126.98778541668413),
      ),
      route.path,
    )
    assertEquals(listOf(12, 201), route.turns.map { it.turnType })
    assertEquals(listOf(TurnKind.LEFT, TurnKind.OTHER), route.turns.map { it.kind })
    assertEquals(listOf(2, 3), route.turns.map { it.pathIndex })
    assertEquals(listOf("좌회전", "도착"), route.turns.map { it.description })
    assertEquals(route.path[2], route.turns[0].location)
  }

  @Test
  fun carRouteTotalsOnly_hasNoPath() {
    assertEquals(TmapRoute(2_536, 787, emptyList(), emptyList()), TmapParser.route(TmapFixtures.read("car-route-total-only.json")))
  }

  @Test
  fun pedestrianRoute_readsTotalsFromSP() {
    val route = TmapParser.route(TmapFixtures.read("pedestrian-route.json"))!!

    assertEquals(1_052, route.meters)
    assertEquals(760, route.seconds)
    assertEquals(6, route.path.size)
    assertEquals(LatLng(37.55585, 126.93701), route.path.first())
    assertEquals(LatLng(37.56441, 126.93866), route.path.last())
    assertEquals(listOf(211, 11, 201), route.turns.map { it.turnType })
    assertEquals(listOf(TurnKind.OTHER, TurnKind.STRAIGHT, TurnKind.OTHER), route.turns.map { it.kind })
    assertEquals(listOf(2, 3, 5), route.turns.map { it.pathIndex })
  }

  @Test
  fun route_totals_preferTheStartPoint_overTheFirstFeature_andAcceptNumericStrings() {
    val body = """{"features":[{"properties":{"distance":32,"time":8}},{"properties":{"totalDistance":"1200","totalTime":300.4,"pointType":"S"}}]}"""
    assertEquals(TmapRoute(1_200, 300, emptyList(), emptyList()), TmapParser.route(body))
  }

  @Test
  fun route_missingOrBrokenTotals_isNull() {
    assertNull(TmapParser.route("""{"features":[]}"""))
    assertNull(TmapParser.route("""{"features":[{"properties":{"totalDistance":"많이","totalTime":10}}]}"""))
    assertNull(TmapParser.route("""{"features":[{"properties":{"totalDistance":-1,"totalTime":10}}]}"""))
    assertNull(TmapParser.route("<html>busy</html>"))
    assertNull(TmapParser.route(""))
  }

  @Test
  fun route_totalsThatAreNotFiniteOrTooLarge_areNull_soTheCallerFallsBack() {
    for (totals in
      listOf(
        """"totalDistance":"Infinity","totalTime":300""",
        """"totalDistance":1200,"totalTime":"inf"""",
        """"totalDistance":"1e400","totalTime":300""",
        """"totalDistance":"NaN","totalTime":300""",
        """"totalDistance":1e19,"totalTime":300""",
        """"totalDistance":1200,"totalTime":1e17""",
        """"totalDistance":5000000,"totalTime":300""",
        """"totalDistance":1200,"totalTime":864000""",
      )) {
      val body = """{"type":"FeatureCollection","features":[{"type":"Feature","properties":{$totals,"pointType":"S"}}]}"""
      assertNull(totals, TmapParser.route(body))
    }
    val longest = """{"type":"FeatureCollection","features":[{"type":"Feature","properties":{"totalDistance":"4999999","totalTime":863999,"pointType":"S"}}]}"""
    assertEquals(TmapRoute(4_999_999, 863_999, emptyList(), emptyList()), TmapParser.route(longest))
  }

  @Test
  fun route_coordinatesThatAreNotFiniteOrOutOfRange_areDropped() {
    val body =
      """
      {"type":"FeatureCollection","features":[
        {"type":"Feature","geometry":{"type":"Point","coordinates":[126.9,37.5]},"properties":{"totalDistance":1200,"totalTime":300,"pointType":"S","turnType":200}},
        {"type":"Feature","geometry":{"type":"LineString","coordinates":[[126.9,37.5],["Infinity","37.5"],[126.91,"nan"],[200.0,37.5],[126.91,37.51]]}},
        {"type":"Feature","geometry":{"type":"Point","coordinates":["inf",37.51]},"properties":{"turnType":13}},
        {"type":"Feature","geometry":{"type":"Point","coordinates":[126.91,37.51]},"properties":{"turnType":201}}
      ]}
      """
    val route = TmapParser.route(body)!!
    assertEquals(listOf(LatLng(37.5, 126.9), LatLng(37.51, 126.91)), route.path)
    assertEquals(listOf(201), route.turns.map { it.turnType })
  }

  @Test
  fun route_dropsConsecutiveDuplicates_andSilentTurns() {
    val body =
      """
      {"features":[
        {"geometry":{"type":"Point","coordinates":["127.0","37.0"]},"properties":{"totalDistance":100,"totalTime":20,"turnType":200,"pointType":"S"}},
        {"geometry":{"type":"LineString","coordinates":[[127.0,37.0],[127.0,37.0],[127.001,37.0]]},"properties":{}},
        {"geometry":{"type":"Point","coordinates":[127.001,37.0]},"properties":{"turnType":"5","description":"안내 없음"}},
        {"geometry":{"type":"Point","coordinates":[127.001,37.0]},"properties":{"turnType":18,"nextRoadName":"세종대로","name":"","description":"오른쪽 방향"}},
        {"geometry":{"type":"LineString","coordinates":[[127.001,37.0],[127.001,37.001]]},"properties":{}}
      ]}
      """
    val route = TmapParser.route(body)!!
    assertEquals(listOf(LatLng(37.0, 127.0), LatLng(37.0, 127.001), LatLng(37.001, 127.001)), route.path)
    assertEquals(listOf(TmapTurn(LatLng(37.0, 127.001), 1, 18, TurnKind.KEEP_RIGHT, "오른쪽 방향", "세종대로")), route.turns)
  }

  @Test
  fun route_turnWithoutARoadName_takesTheNameOfTheLineRightAfterIt() {
    val body =
      """
      {"features":[
        {"geometry":{"type":"Point","coordinates":[127.0,37.0]},"properties":{"totalDistance":300,"totalTime":60,"turnType":200,"pointType":"S"}},
        {"geometry":{"type":"LineString","coordinates":[[127.0,37.0],[127.001,37.0]]},"properties":{"name":"을지로"}},
        {"geometry":{"type":"Point","coordinates":[127.001,37.0]},"properties":{"turnType":12,"name":"","description":"좌회전"}},
        {"geometry":{"type":"LineString","coordinates":[[127.001,37.0],[127.001,37.001]]},"properties":{"name":"세종대로"}},
        {"geometry":{"type":"Point","coordinates":[127.001,37.001]},"properties":{"turnType":13,"description":"우회전"}},
        {"geometry":{"type":"Point","coordinates":[127.001,37.001]},"properties":{"turnType":5,"description":"안내 없음"}},
        {"geometry":{"type":"LineString","coordinates":[[127.001,37.001],[127.002,37.001]]},"properties":{"name":"종로"}},
        {"geometry":{"type":"Point","coordinates":[127.002,37.001]},"properties":{"turnType":201,"description":"도착"}}
      ]}
      """
    val route = TmapParser.route(body)!!
    assertEquals(listOf(12, 13, 201), route.turns.map { it.turnType })
    // 안내 없는 점(5)이 사이에 끼면 뒤 길 이름을 앞 안내점에 붙이지 않는다
    assertEquals(listOf("세종대로", "", ""), route.turns.map { it.road })
  }

  @Test
  fun turnTypes_mapToTurnKinds() {
    val kinds = listOf(11, 12, 13, 14, 16, 17, 18, 19, 125, 201, 211).associateWith(::turnKindOf)
    assertEquals(
      mapOf(
        11 to TurnKind.STRAIGHT,
        12 to TurnKind.LEFT,
        13 to TurnKind.RIGHT,
        14 to TurnKind.U_TURN,
        16 to TurnKind.LEFT,
        17 to TurnKind.KEEP_LEFT,
        18 to TurnKind.KEEP_RIGHT,
        19 to TurnKind.RIGHT,
        125 to TurnKind.OTHER,
        201 to TurnKind.OTHER,
        211 to TurnKind.OTHER,
      ),
      kinds,
    )
  }

  @Test
  fun pois_readStringCoordinates_andAddressParts() {
    val pois = TmapParser.pois(TmapFixtures.read("pois-sinchon.json"))!!

    assertEquals(listOf("신촌역[2호선]", "신촌역[경의중앙선]", "신촌역2번출구"), pois.map { it.name })
    val station = pois.first()
    assertEquals("1102539", station.id)
    assertEquals("서울 마포구 노고산동 57-1", station.address)
    assertEquals("서울 마포구 신촌로 지하 90", station.roadAddress)
    assertEquals(listOf("서울 마포구 노고산동 57-1", "서울 서대문구 대현동 37", "서울 마포구 노고산동 31"), pois.map { it.address })
    assertEquals(LatLng(37.5552756, 126.9367251), station.front)
    assertEquals(LatLng(37.5550587, 126.9368346), station.center)
    assertEquals(station.front, station.location)
    assertNull(pois.last().roadAddress)
  }

  @Test
  fun pois_withoutAFront_useTheCentre_andWithoutAnyCoordinate_areSkipped() {
    val body =
      """
      {"searchPoiInfo":{"pois":{"poi":[
        {"id":"1","name":"앞이 없음","frontLat":"0.0","frontLon":"0.0","noorLat":37.5,"noorLon":"127.0","upperAddrName":"서울","middleAddrName":"","lowerAddrName":"신촌동"},
        {"id":"2","name":"좌표 없음","upperAddrName":"서울"},
        {"id":"1","name":"같은 id","noorLat":"37.6","noorLon":"127.1"},
        {"id":"3","name":"도로명만","noorLat":"37.6","noorLon":"127.1","roadName":"연세로","firstBuildNo":"50","secondBuildNo":"1"}
      ]}}}
      """
    val pois = TmapParser.pois(body)!!
    assertEquals(listOf("1", "3"), pois.map { it.id })
    assertNull(pois[0].front)
    assertEquals(LatLng(37.5, 127.0), pois[0].location)
    assertEquals("서울 신촌동", pois[0].address)
    assertEquals("연세로 50-1", pois[1].roadAddress)
  }

  @Test
  fun poiLotAddress_carriesTheDetailAreaAndTheLotNumber() {
    fun address(fields: String): String =
      TmapParser.pois("""{"searchPoiInfo":{"pois":{"poi":[{"id":"1","name":"주차장","frontLat":"37.55","frontLon":"126.92","upperAddrName":"서울","middleAddrName":"마포구","lowerAddrName":"서교동",$fields}]}}}""")!!.single().address
    assertEquals("서울 마포구 서교동 395-166", address(""""detailAddrName":"","firstNo":"395","secondNo":"166""""))
    assertEquals("서울 마포구 서교동 395", address(""""firstNo":"395","secondNo":"0""""))
    assertEquals("서울 마포구 서교동 395", address(""""firstNo":395,"secondNo":"""""))
    assertEquals("서울 마포구 서교동", address(""""firstNo":"0","secondNo":"0""""))
    assertEquals("서울 마포구 서교동 1가 12-3", address(""""detailAddrName":"1가","firstNo":"12","secondNo":"3""""))
  }

  @Test
  fun poiRoadAddress_withoutTheListedOne_isBuiltWithTheCityAndDistrict() {
    val body = """{"searchPoiInfo":{"pois":{"poi":[{"id":"1","name":"연세대","noorLat":"37.56","noorLon":"126.93","upperAddrName":"서울","middleAddrName":"서대문구","lowerAddrName":"신촌동","roadName":"연세로","firstBuildNo":"50","secondBuildNo":"0","newAddressList":{"newAddress":[]}}]}}}"""
    assertEquals("서울 서대문구 연세로 50", TmapParser.pois(body)!!.single().roadAddress)
  }

  @Test
  fun pois_aSingleObjectInsteadOfAList_andNoList() {
    assertEquals(listOf("1"), TmapParser.pois("""{"searchPoiInfo":{"pois":{"poi":{"id":"1","name":"하나","noorLat":"37.5","noorLon":"127.0"}}}}""")!!.map { it.id })
    assertEquals(emptyList<TmapPoi>(), TmapParser.pois("""{"searchPoiInfo":{"totalCount":"0"}}"""))
    assertNull(TmapParser.pois("""{"other":1}"""))
  }

  @Test
  fun address_buildsRoadAndLotLines() {
    val address = TmapParser.address(TmapFixtures.read("reverse-sinchon.json"))!!

    assertEquals("마포구 신촌로 지하 90", address.roadAddress)
    assertEquals("마포구 노고산동 57-1", address.lotAddress)
    assertEquals("신촌역(2호선)", address.buildingName)
    assertEquals("서울특별시", address.city)
    assertNull(address.town)
    assertTrue(address.full.endsWith("신촌로 지하 90"))
  }

  @Test
  fun address_readsHowFarTheRoadAddressIs() {
    assertEquals(0.0, TmapParser.address(TmapFixtures.read("reverse-sinchon.json"))!!.mappingDistance)
    val far = TmapParser.address(TmapFixtures.read("reverse-extended.json"))!!
    assertEquals(412.0, far.mappingDistance)
    assertEquals("마포구 망원동 205-1", far.lotAddress)
    assertNull(TmapParser.address("""{"addressInfo":{"fullAddress":"서울특별시 마포구","mappingDistance":""}}""")!!.mappingDistance)
  }

  @Test
  fun address_withoutARoad_hasOnlyTheLotLine() {
    val address = TmapParser.address("""{"addressInfo":{"fullAddress":"경기도 성남시 수정구 시흥동 293","gu_gun":"성남시 수정구","legalDong":"시흥동","bunji":"293","roadName":"","buildingName":""}}""")!!
    assertNull(address.roadAddress)
    assertNull(address.buildingName)
    assertEquals("성남시 수정구 시흥동 293", address.lotAddress)
  }

  @Test
  fun errors_readTheCode_nestedOrFlat() {
    assertEquals("QUOTA_EXCEEDED", TmapParser.error(TmapFixtures.read("error-429-quota-exceeded.json"))?.code)
    assertEquals("THROTTLED", TmapParser.error(TmapFixtures.read("error-429-throttled.json"))?.code)
    assertEquals("INVALID_API_KEY", TmapParser.error(TmapFixtures.read("error-403-invalid-key.json"))?.code)
    assertEquals("UNAUTHORIZED", TmapParser.error(TmapFixtures.read("error-401-unauthorized.json"))?.code)
    assertEquals("2902", TmapParser.error(TmapFixtures.read("error-400-2902.json"))?.code)
    assertEquals(TmapError("400", "tmap", "1009"), TmapParser.error(TmapFixtures.read("error-400-1009.json")))
    assertEquals("1009", TmapParser.error("""{"id":"400","category":"tmap","code":1009}""")?.code)
    assertNull(TmapParser.error(""))
    assertNull(TmapParser.error("""{"error":{}}"""))
  }
}
