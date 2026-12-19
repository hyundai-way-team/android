package com.kscho.way.server

import com.kscho.way.data.dto.LatLngDto
import com.kscho.way.data.fake.FakeWayApi
import com.kscho.way.server.apple.AppleAppSite
import com.kscho.way.server.kakao.KakaoLocal
import com.kscho.way.server.pickup.PickupHub
import com.kscho.way.server.push.ApnsConfig
import com.kscho.way.server.push.ApnsEnvironment
import com.kscho.way.server.push.ApnsSender
import com.kscho.way.server.push.ApnsService
import com.kscho.way.server.push.PassengerPushes
import com.kscho.way.server.push.PushEndpoints
import com.kscho.way.server.push.VapidConfig
import com.kscho.way.server.push.WebPushSender
import com.kscho.way.server.push.WebPushService
import com.kscho.way.server.route.CarRoutes
import com.kscho.way.server.route.TmapAnswer
import com.kscho.way.server.route.TmapRouteClient
import com.kscho.way.server.sms.MacBrowserOpener
import com.kscho.way.server.sms.MacMessagesRelay
import com.kscho.way.server.sms.OutboxTextLog
import com.kscho.way.server.tls.LocalTls
import com.kscho.way.server.walk.OsmWalkRoutes
import com.kscho.way.server.walk.WalkAnswer
import com.kscho.way.server.zones.DesignatedZones
import com.kscho.way.server.zones.NoParkingRow
import com.kscho.way.server.zones.RoadIndex
import io.ktor.server.cio.CIO
import io.ktor.server.engine.connector
import io.ktor.server.engine.embeddedServer
import io.ktor.server.engine.sslConnector
import io.ktor.server.netty.Netty
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * 임시 로컬 서버.
 *
 *   ./gradlew :server:run
 *
 * - 차가 보낸 문자 사본(동승자 휴대폰 흉내): http://localhost:8080/dev/sms
 * - 에뮬레이터 앱 → 서버: http://10.0.2.2:8080 (에뮬레이터에서 본 이 컴퓨터)
 * - 같은 네트워크의 휴대폰으로 열려면 WAY_HOST=:: WAY_PUBLIC_URL=http://<이 맥 이름>.local:8080 으로 띄운다
 *   (단, 브라우저는 http 주소에선 위치 권한을 막는다 — 실제 위치 공유는 localhost 나 https 에서만)
 * - 휴대폰 실제 위치 공유(https): tools/dev/make_local_https.sh 로 인증서를 만들고 WAY_TLS_DIR=~/.way-dev-tls 로 띄운다.
 *   그러면 https 를 WAY_TLS_PORT(기본 8443)에 더 연다(http 8080 은 에뮬레이터용으로 그대로). WAY_PUBLIC_URL=https://<이 맥 이름>.local:8443
 *   아이폰은 사파리로 http://<이 맥 이름>.local:8080/dev/ca.mobileconfig 를 열어 프로파일 설치 → 인증서 신뢰 설정 켜기(외부 서비스 없음).
 * - 시연용 실제 문자: WAY_DEV_SMS_TO=<받을 휴대폰 번호> — 문자 사본을 이 맥의 '메시지' 앱으로 보낸다
 *   (기본 iMessage, WAY_DEV_SMS_VIA=sms 면 아이폰 문자 메시지 전달). 번호는 실행 설정에만 둔다(저장소에 넣지 않는다).
 * - 운영: WAY_DEV_ROUTES=0 — 개발용 경로(/dev/sms 문자 사본 등)를 끈다. 상태 확인은 /api/health.
 * - 시연용 맥에서 동승자 화면: WAY_DEV_OPEN=1 — 출발 문자의 링크를 이 맥 기본 브라우저로 바로 연다(앱 이름을 주면 그 브라우저, 예: Google Chrome).
 *   링크가 localhost 라 맥 브라우저에선 실제 위치 공유도 된다.
 * - 휴대폰 앱(Android Auto·iPhone) 도착 시간: TMAP_APP_KEY=<SK open API 앱 키> 면 TMAP 자동차 경로로 답한다(하루 상한 TMAP_DAILY_LIMIT, 기본 900).
 *   없으면 공개 OSRM, 그것도 안 되면 직선 어림. 키는 실행 설정에만 둔다.
 * - 동승자 '도착 알림 받기'(웹 푸시): WAY_VAPID_PUBLIC_KEY · WAY_VAPID_PRIVATE_KEY · WAY_VAPID_SUBJECT. 키 쌍은 `server vapid-keys` 로 만든다
 *   (`./gradlew :server:run --args=vapid-keys`). 없으면 웹이 버튼을 숨긴다.
 * - iPhone 동승자 App Clip 알림(APNs): WAY_APNS_TEAM_ID · WAY_APNS_KEY_ID · WAY_APNS_PRIVATE_KEY(.p8 내용), WAY_APNS_TOPIC(기본 App Clip 번들 ID).
 *   없으면 App Clip 은 화면이 앞에 있을 때만 알림을 띄운다.
 * - iPhone 동승자 App Clip·앱: WAY_APPLE_APPCLIP_IDS · WAY_APPLE_APP_IDS(/.well-known/apple-app-site-association),
 *   WAY_APPLE_APP_STORE_ID · WAY_APPLE_APPCLIP_BUNDLE_ID(동승자 페이지 Smart App Banner·미리보기 그림). 없으면 끈다.
 */
fun main(args: Array<String>) {
  if (args.firstOrNull() == "vapid-keys") {
    // push.env 에 그대로 붙여 넣는 모양. 개인 키는 서버에만 둔다(저장소·채팅에 남기지 않는다)
    val (publicKey, privateKey) = VapidConfig.generate()
    println("WAY_VAPID_PUBLIC_KEY=$publicKey")
    println("WAY_VAPID_PRIVATE_KEY=$privateKey")
    println("WAY_VAPID_SUBJECT=mailto:<연락받을 주소>")
    return
  }
  val port = setting("way.port", "WAY_PORT")?.toIntOrNull() ?: 8080
  val host = setting("way.host", "WAY_HOST") ?: "127.0.0.1"
  val publicUrl = setting("way.publicUrl", "WAY_PUBLIC_URL") ?: "http://localhost:$port"
  val mapDir = setting("way.mapDir", "WAY_MAP_DIR")?.let(::File)?.takeIf { it.isDirectory }
  val webDir = setting("way.webDir", "WAY_WEB_DIR")?.let(::File)?.takeIf { it.isDirectory }
  val tls = setting("way.tlsDir", "WAY_TLS_DIR")?.takeIf { it.isNotBlank() }?.let { LocalTls.load(File(it.replaceFirst("~", System.getProperty("user.home")))) }
  val tlsPort = setting("way.tlsPort", "WAY_TLS_PORT")?.toIntOrNull() ?: 8443
  val relay = setting("way.devSmsTo", "WAY_DEV_SMS_TO")?.takeIf { it.isNotBlank() }?.let {
      MacMessagesRelay(it, via = MacMessagesRelay.Via.of(setting("way.devSmsVia", "WAY_DEV_SMS_VIA")), log = { m -> println("[메시지 앱] $m") })
    }
  val opener = setting("way.devOpen", "WAY_DEV_OPEN")?.takeIf { it.isNotBlank() }?.let {
      MacBrowserOpener(MacBrowserOpener.appOf(it), log = { m -> println("[브라우저] $m") })
    }

  val devRoutes = setting("way.devRoutes", "WAY_DEV_ROUTES")?.trim() != "0"
  // 지정 주정차 금지구역: 카카오 로컬 API REST 키가 있을 때만(키는 환경 변수로만 — 저장소·로그에 남기지 않는다)
  val designated =
    setting("way.kakaoRestKey", "KAKAO_REST_KEY")?.trim()?.takeIf { it.isNotEmpty() }?.let { key ->
      DesignatedZones(NoParkingRow.bundled(), RoadIndex.bundled(), KakaoLocal(key, log = { m -> println("[카카오] $m") }))
    }
  // TMAP 자동차 경로: 휴대폰 앱의 도착 예정 시간. 키는 환경 변수로만 받고 로그에는 켜졌는지만 남긴다
  val tmapLimit = setting("way.tmapDailyLimit", "TMAP_DAILY_LIMIT")?.trim()?.toIntOrNull() ?: TmapRouteClient.DAILY_LIMIT
  val tmap =
    setting("way.tmapAppKey", "TMAP_APP_KEY")?.trim()?.takeIf { it.isNotEmpty() }?.let { key ->
      TmapRouteClient(key, dailyLimit = tmapLimit, log = { m -> println("[TMAP] $m") })
    }
  // 웹 푸시 키는 환경 변수로만 받고 로그에는 켜졌는지만 남긴다
  val vapid =
    runCatching {
        VapidConfig.from(setting("way.vapidPublicKey", "WAY_VAPID_PUBLIC_KEY"), setting("way.vapidPrivateKey", "WAY_VAPID_PRIVATE_KEY"), setting("way.vapidSubject", "WAY_VAPID_SUBJECT"))
      }
      .onFailure { println("[웹 푸시] 끔 — ${it.message}") }
      .getOrNull()
  // APNs 키도 환경 변수로만 받고 로그에는 켜졌는지만 남긴다
  val apns =
    runCatching {
        ApnsConfig.from(
          setting("way.apnsTeamId", "WAY_APNS_TEAM_ID"),
          setting("way.apnsKeyId", "WAY_APNS_KEY_ID"),
          setting("way.apnsPrivateKey", "WAY_APNS_PRIVATE_KEY"),
          setting("way.apnsTopic", "WAY_APNS_TOPIC"),
        )
      }
      .onFailure { println("[APNs] 끔 — ${it.message}") }
      .getOrNull()
  val apple =
    AppleAppSite.from(
      setting("way.appleAppClipIds", "WAY_APPLE_APPCLIP_IDS"),
      setting("way.appleAppIds", "WAY_APPLE_APP_IDS"),
      setting("way.appleAppStoreId", "WAY_APPLE_APP_STORE_ID"),
      setting("way.appleAppClipBundleId", "WAY_APPLE_APPCLIP_BUNDLE_ID"),
      publicUrl = publicUrl,
      log = { m -> println("[App Clip] $m") },
    )
  val deps =
    createDeps(
      publicUrl,
      mapDir,
      webDir = webDir,
      log = ::println,
      relay = relay,
      opener = opener,
      caCert = tls?.caCert,
      devRoutes = devRoutes,
      walkRoute = OsmWalkRoutes()::route,
      carRoute = OsmWalkRoutes(OsmWalkRoutes.CAR_BASE_URL)::route,
      designated = designated,
      tmapRoute = tmap?.let { it::route },
      vapid = vapid,
      apns = apns,
      apple = apple,
    )
  println(
    """
    |
    |  WAY 로컬 서버  http://localhost:$port  (bind $host)
    |  · 문자 사본     ${if (devRoutes) "http://localhost:$port/dev/sms  (문자는 차가 운전자 번호로 보낸다)" else "끔 — 운영(WAY_DEV_ROUTES=0)"}
    |  · 에뮬레이터    http://10.0.2.2:$port
    |  · 참여 링크     $publicUrl/p/…
    |  · 지도 파일     ${mapDir ?: "없음 — way.mapDir 를 앱 assets/map 으로"}
    |  · https         ${tls?.let { "https://localhost:$tlsPort (아이폰 인증서: http://<이 맥 이름>.local:$port/dev/ca.mobileconfig)" } ?: "끔 — WAY_TLS_DIR 로 켠다"}
    |  · 실제 문자     ${relay?.let { "메시지 앱 → ${it.maskedNumber} (시연용)" } ?: "끔 — WAY_DEV_SMS_TO 로 켠다"}
    |  · 지정 금지구역 ${designated?.let { "켬 — 끝점은 카카오 로컬 API 로 실시간(수도권 ${it.size}곳)" } ?: "끔 — KAKAO_REST_KEY 로 켠다(버스정류장 10m 만)"}
    |  · 차 도착 시간  ${tmap?.let { "TMAP 자동차 경로(하루 ${tmapLimit}건까지) → OSRM → 직선 어림" } ?: "TMAP 끔 — TMAP_APP_KEY 로 켠다(OSRM → 직선 어림)"}
    |  · 맥에서 열기   ${opener?.let { "출발 문자 링크를 이 맥 브라우저로 (시연용)" } ?: "끔 — WAY_DEV_OPEN=1 로 켠다"}
    |  · 도착 알림     ${if (vapid != null) "웹 푸시 켬(곧 도착·도착·도착 시간 변경)" else "끔 — WAY_VAPID_* 로 켠다(server vapid-keys)"}
    |  · iPhone 알림   ${apns?.let { "APNs 켬(${it.topic}) — App Clip 이 뒤에 있어도 곧 도착·도착·도착 시간 변경" } ?: "끔 — WAY_APNS_* 로 켠다(App Clip 은 앞에 있을 때만)"}
    |  · App Clip      ${if (apple.hasAssociation) "apple-app-site-association 켬(App Clip ${apple.appClipIds.size} · 앱 ${apple.appIds.size})" else "끔 — WAY_APPLE_APPCLIP_IDS·WAY_APPLE_APP_IDS 로 켠다"}${apple.bannerMeta()?.let { " · Smart App Banner 켬" } ?: ""}
    |
    """
      .trimMargin()
  )
  if (tls == null) {
    embeddedServer(CIO, port = port, host = host) { wayModule(deps) }.start(wait = true)
  } else {
    // CIO 는 서버 TLS 를 못 연다 — https 를 켤 때만 Netty 로 http·https 둘 다
    embeddedServer(
        Netty,
        configure = {
          connector {
            this.port = port
            this.host = host
          }
          sslConnector(tls.keyStore, LocalTls.KEY_ALIAS, { tls.password }, { tls.password }) {
            this.port = tlsPort
            this.host = host
          }
        },
        module = { wayModule(deps) },
      )
      .start(wait = true)
  }
}

fun createDeps(
  publicUrl: String,
  mapDir: File?,
  webDir: File? = null,
  clock: () -> Long = System::currentTimeMillis,
  scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
  log: (String) -> Unit = {},
  /** 시연용: 문자 사본을 맥 메시지 앱으로 실제 휴대폰에 보낸다 */
  relay: MacMessagesRelay? = null,
  /** 시연용: 출발 문자 링크를 이 맥 브라우저로 연다 */
  opener: MacBrowserOpener? = null,
  /** 시연용 로컬 https 의 CA 공개 인증서(/dev/ca.cer) */
  caCert: File? = null,
  /** 개발용 경로(/dev/sms 등). 운영에선 false */
  devRoutes: Boolean = true,
  /** 동승자 → 픽업 위치 걷는 길(walk.OsmWalkRoutes — 무료 공개 보행 경로 서버) */
  walkRoute: (suspend (LatLngDto, LatLngDto) -> WalkAnswer)? = null,
  /** 차 → 픽업 위치 차 길(같은 공개 OSRM 의 차 프로필) — 동승자 웹 파란 선, 그리고 TMAP 다음의 휴대폰 앱 도착 시간 */
  carRoute: (suspend (LatLngDto, LatLngDto) -> WalkAnswer)? = null,
  /** 지정 주정차 금지구역(카카오 키가 있을 때) */
  designated: DesignatedZones? = null,
  /** 지정 금지구역 계산 IP 별 제한 */
  designatedGate: RateGate = RateGate(60, 60_000),
  /** 휴대폰 앱의 차 길 거리·시간을 TMAP 에 묻기(키가 있을 때). 없으면 [carRoute](OSRM) → 직선 어림 */
  tmapRoute: (suspend (LatLngDto, LatLngDto) -> TmapAnswer)? = null,
  /** 차 길 물음 IP 별 제한. 휴대폰은 1분에 한 번 묻는다 */
  routeGate: RateGate = RateGate(ROUTE_PER_IP_PER_MINUTE, 60_000),
  /** 웹 푸시 서버 키. 없으면 푸시를 끈다 */
  vapid: VapidConfig? = null,
  /** 웹 푸시를 보낼 수 있는 푸시 서비스 주소(SSRF 막기). 시험만 이 컴퓨터 주소를 연다 */
  pushEndpoints: PushEndpoints = PushEndpoints(),
  /** App Clip APNs 서버 키. 없으면 끈다 */
  apns: ApnsConfig? = null,
  /** APNs 주소. 시험만 이 컴퓨터 안의 가짜 APNs 로 바꾼다 */
  apnsOrigin: (ApnsEnvironment) -> String = ApnsEnvironment::origin,
  /** App Clip·유니버설 링크 연결과 Smart App Banner */
  apple: AppleAppSite = AppleAppSite(),
): ServerDeps {
  // 시연 동네 데이터(장소 검색·역지오코딩·정차 금지 구간)는 앱 mock 과 같은 것을 쓴다. 지난 픽업 기록은 앱에 있다
  val places = FakeWayApi(scope, clock)
  val outbox = OutboxTextLog(clock, log = { log("[문자 사본] $it") }, onRecorded = {
      relay?.send(it.text)
      opener?.onText(it)
    })
  val push = vapid?.let { WebPushService(it, pushEndpoints, WebPushSender(it, pushEndpoints, clock = clock, log = { m -> log("[웹 푸시] $m") }), scope) }
  val apnsService = apns?.let { ApnsService(it, ApnsSender(it, origin = apnsOrigin, clock = clock, log = { m -> log("[APNs] $m") }), scope) }
  val hub = PickupHub(clock, outbox, publicUrl, walkRoute = walkRoute, carRoute = carRoute, scope = scope, push = PassengerPushes.of(push, apnsService))
  val carRoutes = CarRoutes(tmap = tmapRoute, osrm = carRoute, clock = clock)
  return ServerDeps(
    hub,
    places,
    outbox,
    mapDir,
    webDir,
    caCert,
    designated = designated,
    designatedGate = designatedGate,
    devRoutes = devRoutes,
    carRoutes = carRoutes,
    routeGate = routeGate,
    push = push,
    apns = apnsService,
    apple = apple,
  )
}

private fun setting(property: String, env: String): String? = System.getProperty(property) ?: System.getenv(env)
