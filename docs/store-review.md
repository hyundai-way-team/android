# Android Auto · CarPlay 스토어 심사 정책

WAY 폰 앱을 Android Auto와 CarPlay에 올릴 때 걸리는 심사 규칙을 정리했습니다. 2026-12-18에 Google과 Apple 공식 문서를 다시 열어 대조했습니다. 정책은 자주 바뀝니다. 스토어에 내기 직전에 [참고 링크](#참고-링크)를 한 번 더 확인합니다.

- 대상은 Sprint 2의 네이티브 폰 앱입니다. Android Auto는 `:auto`(`com.kscho.way.auto`), CarPlay는 `ios/`의 iPhone 앱입니다.
- Pleos 앱(`:app`)은 AAOS 전용이라 이 문서의 대상이 아닙니다.
- "(확인 필요)"는 원문을 직접 열지 못했거나, 문서만으로는 알 수 없어 기기에서 시험해야 하는 내용입니다.
- 무엇을 직접 확인했는지는 [9. 확인 기록](#9-확인-기록)에 모았습니다.

## 한눈에 보기

| | Android Auto | CarPlay |
|---|---|---|
| 앱 종류 | POI(관심 장소) | Driving task(운전 작업) |
| 사전 승인 | 없습니다. Play에 낼 때 차량 품질 심사가 더 붙습니다. | 있습니다. CarPlay entitlement를 받아야 기기의 CarPlay에 앱이 뜹니다. |
| 승인 가능성 | 차 화면을 픽업 장소, 출발, 도착, 탑승에 묶으면 높습니다. 다만 POI 정의에 딱 맞지는 않습니다. | 장담할 수 없습니다. 거절되면 위젯과 Live Activity로 대신합니다. |
| 큰 걸림돌 | 템플릿 5개 제한, 차 화면에서 시작하는 위치 서비스, 미국 밖 앱의 심사용 모의 위치 | 템플릿 깊이 2, 10초 갱신 제한, CarPlay를 쓰는 동안 iPhone 조작 금지 |

WAY 설계는 다섯 가지로 심사 규칙에 맞춥니다.

1. **폰에서 준비하고 차에서 시작합니다.** 동승자 고르기와 약속 장소 검색은 폰 화면에서 합니다. 차 화면에는 준비해 둔 픽업과 최근 픽업 목록만 있습니다. 글자 입력과 검색은 없습니다.
2. **앱이 문자를 보내지 않습니다.** `SEND_SMS`를 선언하지 않습니다. 링크가 담긴 출발 문자는 폰의 문자 작성 화면을 열어 운전자가 직접 보냅니다. 운행 중 ETA 변경과 곧 도착은 문자가 아니라 서버 알림(`POST /api/pickups/{id}/notifications`)으로 동승자 웹 화면에 반영합니다.
3. **1분 대기는 끝나는 시각으로 보여 줍니다.** "12:03:30 까지 기다려요"처럼 쓰고, 매초 줄어드는 숫자는 쓰지 않습니다. 화면은 의미 있는 변화가 있을 때만, 10초에 한 번까지만 바꿉니다.
4. **탑승은 버튼으로 확인합니다.** 폰에는 문 센서가 없습니다. 차 화면의 "탑승 완료"를 누르면 `BoardingSource.MANUAL`로 탑승을 기록합니다. 5초 뒤 목적지 안내나 기본 내비로 넘어가며 픽업이 끝납니다. 도착도 "도착했어요"로 직접 알릴 수 있습니다.
5. **길 안내는 다른 내비에 넘깁니다.** WAY는 turn-by-turn 안내를 하지 않습니다. Android Auto는 `CarContext.startCarApp`, CarPlay는 `CPTemplateApplicationScene.open`으로 내비 앱을 엽니다.

## 1. 어디서 무엇을 하나

| 기능 | 폰 화면(주차 중) | Android Auto 차 화면 | CarPlay 차 화면 |
|---|---|---|---|
| 동승자 고르기 | 시스템 연락처 선택기. 연락처 권한을 받지 않습니다. | 없음 | 없음 |
| 약속 장소, 목적지 | 장소 검색과 정차 금지 판정. Android는 앱 안 장소 색인, iPhone은 `MKLocalSearch` | 없음 | 없음 |
| 픽업 고르기 | "준비한 픽업"으로 저장 | 목록: 준비한 픽업, 최근 픽업 | `CPListTemplate`: 같은 목록 |
| 출발 확인 | | 동승자 부르는 이름, 픽업 장소, 정차 금지 판정, 예상 시간, [출발] | `CPInformationTemplate`: 같은 내용 |
| 길 안내 | | `ACTION_NAVIGATE` + `geo:` | `scene.open`으로 Apple 지도 URL |
| 가는 중, 대기, 탑승 | 진행 중 픽업 보기 | 화면 하나를 제자리에서 갱신. 본문 버튼 2개, [픽업 취소]는 위쪽 `ActionStrip` | `CPInformationTemplate` 하나를 제자리에서 갱신 |
| 링크 문자 | "링크 문자 보내기" 버튼, 문자 작성 화면 | 없음 | 없음 |
| 전화 | | 대기가 15초 남으면 [전화하기], `ACTION_DIAL` | 같은 조건에 [전화하기], `scene.open(tel:)` |
| 음성 안내 | 폰 TTS(ko-KR)가 차 스피커로 나갑니다. | | |

## 2. Android Auto

### 2.1 앱 종류는 POI입니다

Android Auto는 정해진 종류의 앱만 받습니다. Car App Library로 만드는 앱은 `CarAppService`에 내비, POI, IoT, 날씨 같은 카테고리 하나를 답니다. 종류 밖 기능을 넣으면 안 됩니다(PC-1).

- **Navigation은 맞지 않습니다.** Google은 기사·배달 서비스도 이 종류에 넣습니다. 하지만 turn-by-turn 안내를 주는 앱이어야 합니다. WAY는 안내를 다른 내비에 맡깁니다.
- **메시징, 통화도 맞지 않습니다.** 실제 메신저·통화 앱용입니다.
- **POI가 가장 가깝습니다.** Google은 POI 앱을 관심 장소를 찾아 그곳으로 가고, 주차·충전·주유 같은 관련 행동을 하게 돕는 앱으로 설명합니다. WAY는 정해 둔 픽업 장소로 가서 서고 동승자를 태우는 일을 돕습니다.

다만 POI 정의는 주차장, 충전소, 주유소 찾기에 맞춰져 있습니다. 픽업 앱이 POI로 인정될지는 심사에서 갈립니다. 그래서 PF-1("운전과 관련된 의미 있는 기능")을 앞세웁니다. 차 화면은 픽업 장소, 출발, 도착, 대기, 탑승에만 씁니다. 스토어 설명과 심사 안내에도 "약속한 픽업 장소로 가서 정차하고 동승자를 태우는 일"이라고 적습니다.

### 2.2 매니페스트와 빌드

`:auto`는 Pleos 앱과 다른 폰 앱입니다. Pleos 앱은 `android.hardware.type.automotive`를 필수로 걸어 폰에 설치되지 않습니다. 그래서 Android Auto를 실을 수 없습니다.

| 항목 | 할 일 |
|---|---|
| Android Auto 선언 | `com.google.android.gms.car.application` 메타데이터와 `<uses name="template"/>`를 담은 `automotive_app_desc.xml`을 넣습니다. |
| 서비스 | `CarAppService`에 `androidx.car.app.CarAppService` 액션과 `androidx.car.app.category.POI`를 답니다. |
| `minCarApiLevel` | 꼭 넣습니다. 빠지면 호스트가 붙을 때 `IllegalArgumentException`이 납니다. `ListTemplate`·`PaneTemplate`의 `Header` setter를 쓰면 7로 둡니다. |
| 호스트 검증 | 디버그 빌드만 `ALLOW_ALL_HOSTS_VALIDATOR`를 씁니다. 릴리스는 `hosts_allowlist_sample` 허용 목록을 씁니다. |
| 지도 템플릿 | `PlaceListMapTemplate`이나 `MapWithContentTemplate`을 쓸 때만 `androidx.car.app.MAP_TEMPLATES`를 선언합니다. 지도 없이 목록과 Pane만 쓰면 지도 표면 권한과 MR-1(낮·밤 지도)이 빠져 심사 범위가 줄어듭니다. |
| 문자 권한 | `SEND_SMS`, `READ_SMS` 같은 SMS 권한을 넣지 않습니다(2.5). |
| 연락처 권한 | 시스템 연락처 선택기만 쓰므로 `READ_CONTACTS`를 선언하지 않습니다. |
| 위치 | `ACCESS_FINE_LOCATION`과 `ACCESS_COARSE_LOCATION`을 함께 선언하고 한 번에 요청합니다. FINE만 요청하면 일부 Android 12에서 요청이 무시되고, targetSdk 31 이상이면 Logcat에 오류가 남습니다. 사용자가 대략적인 위치만 주면 35m 도착 판정이 어려우니 "도착했어요"로 진행합니다. |
| 포그라운드 서비스 | `FOREGROUND_SERVICE`와 `FOREGROUND_SERVICE_LOCATION`을 선언하고 `location` 유형 서비스를 씁니다. `ACCESS_BACKGROUND_LOCATION`은 요청하지 않습니다(2.6). |
| 알림 | Android 13 이상을 위해 `POST_NOTIFICATIONS`를 선언하고 폰 화면에서 요청합니다. 출발 문자 알림에 씁니다. 거부하면 출발 문자는 폰 화면의 "링크 문자 보내기" 버튼으로만 보낼 수 있습니다. |

### 2.3 템플릿 5개와 새로고침

규칙은 다음과 같습니다.

- 한 작업에서 보낼 수 있는 템플릿은 5개까지입니다. 다섯 번째는 `NavigationTemplate`, `PaneTemplate`, `MessageTemplate`, `MediaPlaybackTemplate`, `SignInTemplate`, `LongMessageTemplate` 중 하나여야 합니다.
- 5개를 다 쓴 뒤 새 템플릿을 보내면 호스트가 오류를 띄우고 앱을 닫습니다.
- 같은 종류이고 주요 내용이 같으면 새로고침으로 보고 세지 않습니다. `PaneTemplate`은 이전 템플릿이 로딩 중이었거나, 제목과 행 개수와 각 행 제목이 그대로일 때 새로고침입니다. 행 본문과 버튼은 이 조건에 없습니다.
- 화면을 꺼내면(pop) 꺼낸 만큼 개수가 돌아옵니다. 돌아간 화면은 마지막에 보낸 것과 같은 종류의 템플릿을 보내야 합니다.
- 런처나 알림으로 앱을 열면 개수가 처음으로 돌아갑니다.
- 짧은 시간에 여러 번 갱신하면 호스트는 마지막 것만 보여 줍니다.
- 버튼 수에도 제한이 있습니다. `PaneTemplate` 본문 버튼은 2개까지이고, 그중 주 버튼(`FLAG_PRIMARY`)은 1개까지입니다. 위쪽 `ActionStrip`은 2개까지이고, 글자 버튼은 1개까지입니다. 넘치면 `build()`나 `setActionStrip()`이 `IllegalArgumentException`을 던집니다(car-app 1.8.0 `ActionsConstraints`).

WAY 흐름에 맞춘 권장 구성입니다.

| 단계 | 템플릿 | 개수 |
|---|---|---|
| 홈 | `ListTemplate`: 준비한 픽업, 최근 픽업 | 1 |
| 출발 확인 | `PaneTemplate`: 동승자, 장소, 정차 금지 판정, 예상 시간, [출발] | 2 |
| 픽업 | `PaneTemplate`: 가는 중, 대기, 탑승을 제자리에서 갱신 | 3 |

픽업 화면에서 단계가 바뀔 때 제목이나 행 제목까지 바꾸면 매번 한 개씩 셉니다. 가는 중 3, 대기 4, 탑승 5가 되어 여유가 없습니다. 취소 확인 화면을 띄우면 넘칩니다. 그래서 다음을 지킵니다.

1. 픽업 화면의 제목과 행 제목은 단계와 상관없이 고정합니다. 단계마다 행 본문과 버튼만 바꿉니다. 행 개수도 탑승 뒤까지 그대로 둡니다. 그러면 단계가 바뀌어도 새로고침입니다.
2. 버튼은 본문 2개와 `ActionStrip` 1개로 나눕니다. 가는 중에는 [도착했어요], [탑승 완료]를 본문에 둡니다. 대기 중에는 [탑승 완료]를 두고, 전화 제안 뒤 [전화하기]를 더합니다. 탑승 뒤에는 [목적지 안내], [끝내기]를 둡니다. [픽업 취소]는 탑승 전까지 `ActionStrip`에 둡니다. 버튼은 새로고침 판정에 들어가지 않으니 단계마다 바꿔도 됩니다.
3. [출발]을 누르면 출발 확인 화면을 꺼내고 픽업 화면을 넣습니다. 확인 화면 위에 쌓지 않으면 한 개를 아낍니다.
4. 서버 응답을 기다리지 않고 화면을 먼저 바꿉니다(DR-1, 2초). 기다려야 하면 로딩 상태(`setLoading`)를 보냅니다. 로딩 다음 템플릿은 새로고침으로 셉니다.
5. 개발 중에는 Android Auto 개발자 설정의 **Enable debug overlay**로 남은 개수를 보며 확인합니다.

1분 대기는 끝나는 시각을 행 본문에 한 번 적고 그대로 둡니다. 원형 타이머나 매초 바뀌는 숫자는 쓰지 않습니다(SA-1). 대기 끝을 차 화면에 알리려면 알림에 `CarAppExtender`를 달고 `CarNotificationManager`로 올립니다. 문서는 `NotificationManager`로 올리지 말라고 합니다. 확장이 없는 알림은 차 화면에 뜨지 않습니다. 알림으로 앱을 열면 템플릿 개수가 처음으로 돌아갑니다.

### 2.4 다른 앱 열기와 운전 중 제한

- **길 안내**: `Intent(CarContext.ACTION_NAVIGATE, Uri.parse("geo:..."))`를 `carContext.startCarApp`으로 보냅니다. `Intent.ACTION_VIEW`가 아닙니다.
  - 문서가 적은 `geo:` 형식은 `geo:위도,경도`, `geo:0,0?q=주소`, `geo:0,0?q=장소+이름` 세 가지입니다.
  - 설계의 `geo:위도,경도?q=위도,경도(이름)`은 이 목록에 없습니다. 받는 내비가 이 형식을 읽는지 DHU에서 확인하고, 안 되면 `geo:위도,경도`로 줄입니다(확인 필요).
- **어느 내비가 받나**: 사용자가 마지막으로 연 내비 앱이 받습니다. 특정 앱(예: TMAP)을 직접 지정하면 `SecurityException`이 납니다. 받을 앱이 없으면 `HostException`이 납니다. 잡아서 `CarToast`로 알립니다. `Session`이 `CREATED`가 되기 전에는 부르지 않습니다.
- **전화**: `ACTION_DIAL` + `tel:`도 `startCarApp`이 받는 인텐트입니다.
- **문자 작성 화면**: `ACTION_SENDTO smsto:`는 `startCarApp`이 받지 않습니다. 차 화면에서 열 수 없습니다.
- **입력**: 주행 중에는 키보드가 막힙니다. DHU의 `restrict all`로 확인합니다. WAY 차 화면에는 입력 칸이 없습니다.
- **권한**: `carContext.requestPermissions`는 `ParkedOnlyOnClickListener`에서 부릅니다. 운전 중이면 요청하지 않습니다. 권한은 되도록 폰 앱을 처음 열 때 받습니다. 차 화면에서 폰을 봐야 할 때는 "안전할 때만 폰 화면을 보세요" 같은 안내를 함께 띄웁니다(VI-1).

### 2.5 동승자 문자: SEND_SMS를 쓰지 않습니다

Google Play 정책은 이렇습니다.

- SMS·통화 기록 권한은 기본 SMS·전화·어시스턴트 앱만 쓸 수 있습니다.
- 예외로 "차량 핸즈프리·프로젝션 화면"이 있고 `SEND_SMS`도 들어 있습니다. 하지만 핵심 기능이 운전과 직접 관련돼야 하고, 권한 선언 양식과 별도 심사를 거쳐야 합니다.
- 같은 정책은 "콘텐츠 공유나 초대"를 허용하지 않는 사용 예로 듭니다. 링크를 보내는 WAY 문자는 초대로 볼 여지가 있습니다.
- 대신 쓸 방법으로 SMS 인텐트, 공유 인텐트, 전화 걸기 인텐트를 듭니다.
- 스팸 정책은 사용자가 내용과 받는 사람을 확인할 수 없게 사용자 대신 문자를 보내는 앱을 허용하지 않습니다.

WAY는 이렇게 합니다.

1. `SEND_SMS`를 선언하지 않습니다. 그래서 권한 선언 양식도 낼 필요가 없습니다.
2. 출발 문자(`PassengerText.Departure`)는 `PickupTexts` 문구 그대로 `ACTION_SENDTO smsto:` 작성 화면에 채웁니다. 운전자가 받는 사람과 내용을 보고 직접 보냅니다. Pleos 앱의 `PleosMessenger`도 같은 방식입니다.
3. 출발하면 폰에 알림을 띄우고, 누르면 작성 화면이 열립니다. 폰 화면에도 "링크 문자 보내기" 버튼이 있습니다.
4. 운전자가 폰을 봐야 하므로 [출발] 직후 차 화면에 "안전할 때 휴대폰 알림에서 링크 문자를 보내 주세요" 같은 `CarToast`를 띄웁니다(VI-1). 차 화면에는 문자 내용을 보이지 않습니다.
5. 이 알림에는 `CarAppExtender`를 달지 않습니다. `CarAppExtender`가 없는 알림은 차 화면에 뜨지 않습니다. 문자 내용이 차 화면에 나오지 않게 하기 위해서입니다.
6. ETA 변경(`EtaChanged`)과 곧 도착(`ArrivingSoon`)은 운전 중에 생깁니다. 작성 화면을 열지 않고 기록만 합니다. 동승자 웹 화면은 같은 시점에 서버 알림으로 이미 바뀝니다.
7. 서버는 문자를 보내지 않고 동승자 번호도 받지 않습니다(`server/src/main/kotlin/com/kscho/way/server/sms/TextLog.kt`). 서버 발송으로 바꾸려면 API에 번호를 더해야 합니다. 문자 대행 계약, 발신번호 등록, 개인정보 문서 변경도 따라옵니다. 지금 설계에서는 하지 않습니다.

### 2.6 위치 권한과 포그라운드 서비스

- 차 화면에 떠 있는 앱은 위치 목적상 포그라운드로 보지 않습니다. Google은 `CarAppService`와 같은 프로세스의 포그라운드 서비스로 위치를 받으라고 합니다. 배터리 세이버에서는 위치가 불안정할 수 있습니다.
- Android 14 이상에서 `location` 유형 포그라운드 서비스는 보이는 액티비티가 있을 때 시작해야 합니다. 백그라운드에서 만들면 `SecurityException`이 납니다.
- 예외 목록에는 시스템 구성요소, 위젯 조작, 알림 조작, 다른 보이는 앱이 보낸 `PendingIntent` 등이 있습니다. Android Auto 호스트가 붙어 있는 경우는 목록에 없습니다.
- 그래서 차 화면의 [출발]만으로 위치 서비스를 시작하면 막힐 수 있습니다(확인 필요). Android 14 이상 폰과 DHU에서 Logcat에 `Foreground service started from background can not have location` 경고가 뜨는지 먼저 봅니다. 막히면 둘 중 하나로 바꿉니다.
  - 폰 화면이 보일 때(픽업 준비, 출발 확인) 서비스를 시작합니다.
  - 알림 버튼으로 시작합니다. 알림 조작은 예외 목록에 있습니다. 다만 폰 알림을 누르는 일이라 VI-1 안내가 필요합니다. 차 화면 알림(`CarAppExtender`)의 버튼을 누른 경우도 예외에 드는지는 문서에 없습니다(확인 필요).
- targetSdk 34 이상이면 Play Console **앱 콘텐츠**에서 포그라운드 서비스 유형을 선언합니다. 기능 설명, 중단됐을 때 영향, 기능을 켜는 과정을 보여 주는 영상 링크를 냅니다. 모든 유형이 심사 대상입니다. `location` 유형의 사용 예에는 "주행 안내 또는 운행 추적"이 있습니다.
- 위치 정책은 포그라운드 서비스를 사용자가 시작한 일의 연장으로 시작하고, 그 일이 끝나면 바로 멈추라고 합니다. WAY는 [출발]에서 시작하고 픽업이 끝나거나 취소되면 멈춥니다.
- `ACCESS_BACKGROUND_LOCATION`은 요청하지 않습니다. 요청하면 위치 권한 선언 양식, 앱 안의 눈에 띄는 고지, 영상이 더 필요합니다.
- 모의 위치 앱을 막지 않습니다. 미국 밖 POI 앱은 심사자가 모의 GPS 앱을 쓸 수 있어야 합니다(2.7).

### 2.7 Play Console 절차와 심사

1. 차 앱은 폰 앱 안에 넣어 배포합니다. Play Console **고급 설정 > 폼 팩터**에서 **폼 팩터 추가 > Android Auto**를 고릅니다. 그다음 Android Auto를 담은 번들을 테스트 트랙에 올립니다.
2. 차량 품질 심사는 트랙마다 무게가 다릅니다.

   | 트랙 | 차량 심사 |
   |---|---|
   | 내부 앱 공유(Android Auto만) | 없음 |
   | 내부 테스트 | 없음 |
   | 비공개 테스트 | 받지만 막지 않습니다. 위반이면 알림만 옵니다. |
   | 공개 테스트 | 막습니다. |
   | 프로덕션 | 막습니다. |

3. 결과는 개발자 계정 이메일로 옵니다. 거절되면 고칠 항목이 적혀 옵니다. 고친 뒤 거절된 아티팩트를 빼고 다시 올립니다.
4. 차량 심사를 통과하기 전에는 그 뒤 업데이트도 배포되지 않습니다. 폰만 고친 급한 수정은 차 앱 변경과 따로 릴리스합니다. Google은 프로덕션 APK로 Android Auto 지원을 시험 삼아 만들지 말라고 합니다.
5. 2023-11-13 뒤에 만든 개인 개발자 계정은 프로덕션 신청 전에 비공개 테스트를 해야 합니다. 테스터 12명 이상이 14일 연속 참여해야 합니다.
6. 실제 차에서는 Google Play나 ONE store에서 설치한 앱만 돕니다. Android Auto 개발자 설정의 "알 수 없는 출처"는 Car App Library 앱에는 적용되지 않습니다. 내부 앱 공유나 내부 테스트 트랙을 쓰면 심사 없이 차에서 볼 수 있습니다.
7. 로그인이 있으면 Play Console '앱 액세스'에 테스트 계정을 넣어야 합니다. WAY는 로그인이 없습니다. 대신 심사 안내를 씁니다(5장).
8. 미국에서 서비스하지 않는 POI 앱은 심사자가 모의 GPS 앱을 쓸 수 있게 해야 합니다. WAY는 한국 전용이라 여기에 해당합니다.

### 2.8 품질 기준 중 WAY에 걸리는 것

POI 앱이 Play에 실리려면 'Car optimized' 단계 기준을 모두 맞춰야 합니다. "Android Automotive OS only" 항목(PE-1 등)은 Android Auto만 내면 빠집니다.

| ID | 요지 | WAY에서 할 일 |
|---|---|---|
| PC-1 | 차량용 종류 밖 기능을 넣지 않습니다. | 연락처, 문자 작성, 장소 검색, 설정을 차 화면에 두지 않습니다. |
| EP-1 | 스토어 설명대로 동작합니다. | 설명에 "차 화면에서는 폰에서 준비한 픽업을 시작합니다"처럼 범위를 적습니다. |
| EP-2 | 다시 열면 이전 상태에 최대한 가깝게 돌아갑니다. | 진행 중 픽업이 있으면 픽업 화면으로 바로 엽니다. |
| SA-1 | 움직이는 그래픽이나 영상을 보이지 않습니다. | 타이머 애니메이션 없이 끝나는 시각만 씁니다. |
| IU-1 | 이미지는 운전 판단에 도움이 될 때만 씁니다. | 연락처 사진을 보이지 않습니다. 정차 금지 표시 아이콘은 됩니다. |
| VI-1 | Android Auto 전용입니다. 폰 화면을 봐야 하면 "안전할 때만 폰을 보라"는 안내를 띄웁니다. | 권한 요청이 필요할 때, 그리고 [출발] 뒤 출발 문자를 보내야 할 때 차 화면에 띄웁니다(2.5). |
| AC-1 | 작업을 5화면 이내로 끝냅니다. | 2.3의 구성을 따릅니다. |
| ST-1 | 자동으로 흐르는 글자를 쓰지 않습니다. | 긴 장소 이름은 줄여 씁니다. |
| DR-1 | 앱 버튼은 2초 안에 반응합니다. | 서버를 기다리지 않고 화면을 먼저 바꿉니다. |
| DR-2, DR-3 | 실행과 콘텐츠 로딩이 각각 10초 이내입니다. | 목록은 폰에 저장한 데이터로 먼저 그립니다. |
| VD-1 | Android Auto 대비 기준에 맞는 아이콘과 색을 씁니다. | DHU `night`로 밤 모드를 봅니다. |
| IN-1 | 운전자에게 필요한 알림만 띄웁니다. | 차 화면 알림은 대기 끝 같은 픽업 알림만 씁니다. 홍보 알림은 없습니다. |
| PF-1 | POI 앱은 운전과 관련된 의미 있는 기능을 줍니다. | 차 화면을 픽업 장소, 출발, 도착, 대기, 탑승에 집중합니다. |
| AD-1, NA-1 | 광고 문구와 알림 광고를 쓰지 않습니다. | 해당 없음을 유지합니다. |
| DD-1 | 내비 오디오 채널은 내비 앱이 안내에만 씁니다. Navigation 카테고리 기준이지만 문구가 내비 앱만 쓸 수 있다고 하므로 POI 앱도 따르는 편이 안전합니다. | 음성 안내에 `USAGE_ASSISTANCE_NAVIGATION_GUIDANCE`를 쓰지 않습니다. |
| MR-1 | 지도를 직접 그리면 낮·밤 지도를 바꿉니다. | 직접 그린 지도를 쓸 때만 해당합니다. |
| TH-1 | Car App Library 1.9 이상에서 직접 테마를 넣으면 낮·밤 테마를 지원합니다. | 지금 쓰는 1.8.0에서는 해당 없습니다. |

### 2.9 DHU로 점검하기

1. SDK Manager > SDK Tools에서 **Android Auto Desktop Head Unit Emulator**를 받습니다. `SDK_LOCATION/extras/google/auto/`에 깔립니다.
2. 폰의 Android Auto 설정에서 **Version and permission info**를 10번 눌러 개발자 모드를 켭니다.
3. 메뉴에서 **Start head unit server**를 누릅니다. `adb forward tcp:5277 tcp:5277` 뒤 `./desktop-head-unit`을 실행합니다. USB로 바로 붙이려면 `./desktop-head-unit --usb`를 씁니다.
4. 심사 전에 볼 것은 다음과 같습니다.
   - `restrict all`(Shift+U): 주행 중 제한
   - `day`, `night`: 대비(VD-1)
   - `-i rotary`: 회전 다이얼 조작
   - 해상도 800x480, 1280x720, 1920x1080: DHU 설정 파일로 바꿉니다.
   - 개발자 설정의 debug overlay: 템플릿 개수
5. DHU의 `location` 명령은 차량 센서 값을 바꿉니다. `.ini`의 `[sensors]`에 `location = true`가 있어야 먹습니다. WAY는 폰 GPS를 읽으므로 이 명령이 반영되지 않을 수 있습니다(확인 필요). 폰 개발자 옵션의 모의 위치 앱으로도 시험합니다. 심사자도 이 방식을 씁니다.
6. 앱이 오류 화면을 띄우면 Logcat에서 `package:mine`으로 앱 예외를, `CarApp`으로 호스트 쪽 검증 오류를 봅니다.

### 2.10 거절될 만한 지점

Google은 거절 사유 목록을 따로 공개하지 않습니다. 아래는 품질 기준과 WAY 구조를 맞대어 본 예상입니다.

1. 픽업 앱이 POI가 아니라는 판단(PC-1, PF-1)
2. 단계가 바뀔 때마다 템플릿을 새로 세어 5개를 넘김(AC-1)
3. 권한 요청이나 출발 문자처럼 폰을 봐야 할 때 VI-1 안내가 없음
4. 심사자가 흐름을 끝까지 가지 못함. 한국 장소, 미국 심사자, 동승자 없음이 겹칩니다(5장).
5. 서버가 느리거나 꺼져 10초를 넘김(DR-2, DR-3). 지금 서버는 임시 도메인입니다.
6. 움직이는 요소(SA-1)

## 3. CarPlay

### 3.1 앱 종류는 driving task입니다

CarPlay 앱은 종류마다 entitlement가 따로 있습니다. 종류에 따라 쓸 수 있는 템플릿과 템플릿 깊이가 정해집니다.

| 종류 | WAY에 맞나 |
|---|---|
| Audio, Voice-based conversation | 아닙니다. |
| Communication | 아닙니다. 메시지·통화 앱용입니다. |
| EV charging, Fueling, Parking, Quick food ordering | 아닙니다. 충전·주유·주차·음식 주문 서비스용입니다. |
| Navigation | 아닙니다. turn-by-turn 안내를 직접 하는 앱입니다. |
| Public safety | 아닙니다. |
| **Driving task** | **유일한 후보입니다.** entitlement 키는 `com.apple.developer.carplay-driving-task`입니다. |

Apple 문서의 driving task 설명은 이렇습니다.

- 운전 중 해야 하는 일을 돕는 앱입니다. 차량 정보, 운행 체크리스트, 도로 정보처럼 자주 갱신할 필요가 없는 작업이 예입니다.
- 장소(POI)는 운전 경험과 관련되고 앱의 중심이 아닐 때만 보일 수 있습니다.
- 쓸 수 있는 템플릿은 `CPInformationTemplate`, `CPPointOfInterestTemplate`, `CPTabBarTemplate`, `CPListTemplate`, `CPGridTemplate`, `CPVoiceControlTemplate`, `CPActionSheetTemplate`, `CPAlertTemplate`입니다. 지도, 검색, 연락처 템플릿은 목록에 없습니다.

WWDC22 CarPlay 세션은 이렇게 덧붙입니다.

- 운전하면서 할 수 있는 일이 아니라 운전을 실제로 돕는 일이어야 합니다. 예로 차량 액세서리 제어, 도로 상태 정보, 운전 시작과 끝의 작업을 듭니다.
- 처음 설정, 로그인, 약관 읽기는 운전 전후에 할 일이라 CarPlay에 두지 않습니다.
- 몇 초 안에 끝나는 일만 두고, 한 화면짜리 앱을 먼저 고려하라고 합니다.

### 3.2 WAY 화면과 템플릿 깊이

driving task 앱의 push 스택은 루트를 포함해 iOS 26.4 이상에서 3개, iOS 26.3 이하에서 2개까지입니다. iOS 26.3 이하 iPhone도 지원하려면 루트 하나에 한 번만 push할 수 있습니다.

| 단계 | 템플릿 | 깊이 |
|---|---|---|
| 홈 | `CPListTemplate`(루트): 준비한 픽업, 최근 픽업 | 1 |
| 출발 확인 | `CPInformationTemplate`: 동승자, 장소, 정차 금지 판정, 예상 시간, [출발] | 2 |
| 픽업 | `CPInformationTemplate`: 출발 확인 자리를 바꿔 씁니다. | 2 |
| 취소 확인 | `CPAlertTemplate`: `presentTemplate`으로 띄웁니다. | 스택 밖 |

- 픽업 화면을 출발 확인 위에 쌓으면 깊이가 3이 되어 iOS 26.3 이하에서 막힙니다. 출발 확인을 꺼내고 넣거나, 같은 템플릿의 `items`와 `actions`를 바꿔 씁니다.
- `presentTemplate`은 템플릿을 스택 위에 모달로 띄웁니다. 그래서 `CPAlertTemplate`은 push 깊이에 들어가지 않습니다.
- `CPInformationTemplate`은 항목 10개, 버튼 3개까지입니다. 넘치면 앞의 것만 씁니다(iOS 26.2 SDK 헤더). WAY 버튼은 단계마다 3개 이하입니다.
  - 가는 중: 도착했어요, 탑승 완료, 픽업 취소
  - 대기(전화 제안 뒤): 전화하기, 탑승 완료, 픽업 취소
  - 탑승: 목적지 안내, 끝내기
  - 버튼을 하나 더 넣으면 잘립니다. 늘리지 않습니다.
- `CPListTemplate.maximumItemCount`는 차량마다 다릅니다. 준비한 픽업을 맨 위에 둡니다.

갱신 규칙은 이렇습니다.

- CarPlay Developer Guide는 화면의 데이터 항목을 10초에 한 번보다 자주 주기적으로 갱신하지 말라고 합니다. POI 템플릿의 장소는 60초에 한 번보다 자주 바꾸지 말라고 합니다(확인 필요: PDF 원문을 이번에 직접 열지 못했습니다).
- WAY는 단계, 동승자 상태, 도착 예정 분, 전화 제안이 바뀔 때만 갱신합니다. 단계 변화와 버튼 결과를 빼면 10초에 한 번까지만 바꿉니다. 대기는 끝나는 시각을 한 번 적고 매초 바꾸지 않습니다.

### 3.3 CarPlay를 쓰는 동안 iPhone을 만지지 않게

Human Interface Guidelines의 CarPlay 항목은 다음을 요구합니다.

- CarPlay가 켜져 있으면 iPhone에서 앱을 조작하지 않게 합니다. iPhone에서 할 설정은 차가 움직이기 전에 끝내게 합니다.
- iPhone이 입력을 기다린다는 이유로 CarPlay를 막지 않습니다. iPhone을 가방이나 트렁크에 둬도 앱이 돌아야 합니다.
- 오류는 CarPlay 화면에 알립니다. 오류를 읽거나 풀려고 iPhone을 집으라고 하지 않습니다.
- 대부분 iPhone이 잠긴 채로 CarPlay를 씁니다. 잠금 상태에서도 기능이 돌아야 합니다.

CarPlay Developer Guide는 모든 흐름을 iPhone 없이 끝낼 수 있어야 하고, 메시지 내용을 CarPlay 화면에 보이지 말라고 합니다(확인 필요: PDF 원문 미확인).

WAY는 이렇게 맞춥니다.

1. 차 화면 문구에 "iPhone에서" 같은 말을 쓰지 않습니다. 준비한 픽업이 없으면 "준비한 픽업이 없어요"처럼만 씁니다.
2. 출발 문자는 iPhone 로컬 알림을 누르면 `MFMessageComposeViewController`가 열리는 방식입니다. 설계는 iPhone 앱이 앞에 있으면 작성 화면을 바로 띄웁니다. 하지만 CarPlay의 [출발]과 함께 iPhone에 작성 화면이 뜨면 HIG의 iPhone 조작 금지와 더 크게 부딪칩니다. 그래서 CarPlay 씬이 연결돼 있을 때는 바로 띄우지 않고, 알림과 iPhone 화면의 "링크 문자 보내기" 버튼만 두기를 권합니다. 이 차이는 CarPlay 구현에서 정합니다.
3. 이 알림 카테고리에는 `.allowInCarPlay`를 달지 않습니다. 문자 내용이 CarPlay 화면에 나오지 않게 하기 위해서입니다.
4. 그래도 "CarPlay를 쓰는 중 iPhone에서 문자를 보낸다"는 점은 HIG와 부딪칠 수 있습니다. 출발은 보통 차가 서 있을 때 누르지만, 심사자가 다르게 볼 수 있습니다(확인 필요). 지적을 받으면 [출발]을 iPhone 화면으로 옮깁니다. 그러면 문자 작성은 iPhone을 쓰는 동안에만 일어나고, CarPlay는 가는 중부터 맡습니다.
5. 준비한 픽업과 지난 픽업 파일은 잠긴 iPhone에서도 읽혀야 합니다. 파일 보호 등급은 기본값(`completeUntilFirstUserAuthentication`)을 그대로 두고 `complete`로 올리지 않습니다. `complete`로 두면 잠긴 iPhone에서 CarPlay 홈 목록이 빕니다.

### 3.4 다른 앱 열기

- 길 안내나 전화를 위해 다른 앱을 열 때는 `CPTemplateApplicationScene`의 `open(_:options:completionHandler:)`에 URL을 넘깁니다. 그래야 CarPlay 화면에서 열립니다. `UIApplication.open`은 iPhone 화면에서 엽니다.
- Apple 지도는 `maps://?daddr=위도,경도&dirflg=d`로 엽니다. 전화는 `tel:`입니다.
- TMAP은 CarPlay를 지원합니다. 다만 공식 https 링크는 유니버설 링크가 아니라 브라우저로 열려 CarPlay에서 쓸 수 없습니다. 비공식 `tmap://` 스킴은 WAY-15에서 확인합니다.
- 한국에서 Apple 지도나 TMAP이 CarPlay 화면에서 길 안내까지 시작하는지는 실차나 CarPlay Simulator에서 확인해야 합니다(확인 필요).

### 3.5 위치와 알림

- 위치는 사용 중 권한(`requestWhenInUseAuthorization`)만 받습니다. `NSLocationWhenInUseUsageDescription` 문구는 픽업 기능을 기준으로 씁니다(5.1.1(ii), 5.1.5).
- CarPlay 씬이 연결돼 있을 때 iPhone이 잠겨 있어도 위치가 계속 들어오는지는 문서에 없습니다(확인 필요). 픽업 중에만 `location` 백그라운드 모드와 `CLBackgroundActivitySession`을 쓰는 안을 실기에서 확인합니다.
- CarPlay에 알림을 띄우려면 알림 권한에 `.carPlay` 옵션을 넣고 카테고리에 `.allowInCarPlay`를 답니다. 개발자 포럼의 Apple 답변은 driving task 알림이 iOS 18.4부터 뜨고, 앱 아이콘이 CarPlay 홈에 있어야 한다고 적습니다.
- 개발자 포럼에는 iOS 18.6과 iOS 27.3에서 driving task 알림이 CarPlay에 뜨지 않는다는 보고가 있습니다. 27.3 보고에는 아직 Apple 답변이 없습니다. 픽업 흐름이 CarPlay 알림에 기대지 않게 합니다.
- 푸시는 앱 동작에 필수가 아니어야 하고, 민감한 정보를 담지 않습니다(4.5.4). 알림에 전화번호를 넣지 않습니다.

### 3.6 entitlement 요청과 서명

요청 절차는 다음과 같습니다.

1. https://developer.apple.com/contact/carplay/ 에서 조직 정보를 넣고, 앱 종류(Driving task)를 고르고, 약관(Terms and Conditions)에 동의합니다.
2. Apple은 정해진 기준으로 요청을 검토합니다. 통과하면 개발자 계정에 entitlement를 추가합니다.
3. Certificates, Identifiers & Profiles > Identifiers에서 App ID를 고르고 Capabilities 탭에서 CarPlay capability를 켭니다.
4. Profiles에서 그 App ID로 프로비저닝 프로파일을 새로 만듭니다.
5. Xcode에서 그 프로파일로 수동 서명합니다. 자동 서명을 쓰거나 entitlements 파일이 없으면 iOS가 앱을 CarPlay에 설치하지 않습니다.

알아 둘 점은 다음과 같습니다.

- 처리 기간은 공개돼 있지 않습니다. 개발 초기에 요청합니다.
- 누가 요청해야 하는지는 문서에 없습니다. 약관 동의가 들어가므로 Account Holder가 내는 것을 권장합니다(확인 필요: 요청 폼은 로그인해야 보여 열지 못했습니다).
- 승인 전에는 entitlement 키가 프로파일에 없습니다. 키를 기기 빌드에 넣으면 서명 오류가 납니다. 승인 전에는 시뮬레이터 빌드에만 넣고, 승인 뒤 Release 구성을 수동 서명으로 바꿉니다.
- PR CI의 시뮬레이터 빌드와 테스트는 서명 없이 돌립니다. 기기 설치, 아카이브, TestFlight에는 CarPlay entitlement를 담은 프로파일과 인증서가 필요합니다.
- iOS 시뮬레이터의 CarPlay 외부 디스플레이 창에 승인 없이 앱이 뜨는지는 아직 확인하지 못했습니다. 가이드는 Xcode와 시뮬레이터에도 CarPlay를 지원하는 프로비저닝 프로파일이 필요하다고 적습니다(확인 필요).
- iOS 27부터 CarPlay 개발에는 Mac에 연결한 iPhone과 CarPlay Simulator 앱이 필요합니다. CI에서는 CarPlay 화면을 시험할 수 없습니다. 그래서 상태를 템플릿 내용으로 바꾸는 부분을 CarPlay 없이 테스트할 수 있는 Swift 타입으로 둡니다.
- 승인된 entitlement로 배포하면 모든 사용자의 CarPlay 홈에 앱 아이콘이 뜨고 숨길 수 없습니다(확인 필요: 가이드 원문 미확인).

### 3.7 App Review Guidelines 중 관련 항목

App Review Guidelines에는 CarPlay만 다루는 조항이 없습니다. 서문에서 CarPlay entitlement를 제한된 용도로 주는 기능으로 언급할 뿐입니다. WAY에 걸리는 조항은 다음과 같습니다.

| 조항 | 요지 | WAY에서 할 일 |
|---|---|---|
| 2.1(a) | 완성본을 냅니다. 로그인이 있으면 데모 계정을 주고 백엔드를 켜 둡니다. 데모 계정 대신 데모 모드를 쓰려면 Apple의 사전 승인이 필요합니다. | 로그인이 없어 데모 계정은 필요 없습니다. 심사 기간에 서버를 켜 둡니다. 심사 안내와 CarPlay 영상을 붙입니다(5장). |
| 2.5.1 | 공개 API만 쓰고, 프레임워크를 원래 목적에 맞게 쓰며, 그 연동을 앱 설명에 밝힙니다. | 앱 설명에 CarPlay 지원과 범위를 적습니다. |
| 5.1.1(i) | 개인정보처리방침 링크를 App Store Connect와 앱 안에 둡니다. | 4장의 데이터를 적은 방침을 만듭니다. |
| 5.1.1(ii) | 목적 문자열에 데이터 사용을 분명하고 빠짐없이 적습니다. | 위치 권한 문구를 픽업 기능 기준으로 씁니다. |
| 5.1.1(iv) | 동의하지 않은 사용자에게 대안을 줍니다. 위치를 거부하면 주소를 직접 넣게 하는 식입니다. | 위치를 거부해도 장소 검색으로 픽업을 준비할 수 있습니다. 도착은 "도착했어요"로 알립니다. |
| 5.1.2(v) | 연락처 정보로 연락할 때는 사용자가 한 사람씩 직접 시작해야 합니다. 전체 선택은 안 됩니다. 보내기 전에 받는 쪽에 어떻게 보이는지(내용, 보내는 사람) 알려야 합니다. | `MFMessageComposeViewController`가 받는 사람과 내용을 보여 주고, 운전자 번호로 한 사람에게만 보냅니다. |
| 5.1.5 | 위치는 기능과 직접 관련될 때만 씁니다. | 픽업 중에만 위치를 씁니다. |
| 4.5.4 | 푸시는 앱 동작에 필수가 아니어야 하고 민감한 정보를 담지 않습니다. | 알림을 꺼도 픽업이 됩니다. |
| 1.4.5 | 자신이나 남을 다치게 할 방식으로 기기를 쓰게 부추기지 않습니다. | 주행 중 iPhone 조작을 유도하는 문구를 쓰지 않습니다. |
| 2.5.16(a) | App Clip의 모든 기능은 본 앱에도 있어야 합니다. App Clip에는 광고를 넣을 수 없습니다. | 동승자 App Clip을 만들면 운전자 앱에도 동승자 화면을 넣습니다(WAY-12). |

App Clip은 Contacts, Messages, MessageUI가 동작하지 않습니다. 위치는 사용 중 권한만 되고 다음 날 오전 4시에 초기화됩니다. 백그라운드 네트워킹도 안 됩니다. 크기는 링크로만 여는 App Clip이 iOS 17 이상만 지원하면 100MB까지 됩니다.

### 3.8 driving task로 인정될까

유리한 점은 다음과 같습니다.

- 픽업은 운전의 끝(도착, 정차, 탑승)에 붙은 작업입니다. Apple이 든 "운전 시작과 끝의 작업"에 들어갈 수 있습니다.
- 정차 금지 판정은 도로 정보에 가깝습니다.
- 차 화면 흐름이 짧습니다. 목록에서 고르고, 출발하고, 도착해 탑승을 확인하면 끝납니다.

불리한 점은 다음과 같습니다.

- 핵심인 "약속 장소 정하기"는 장소 찾기에 가깝습니다. 그래서 iPhone으로만 뺐습니다.
- 동승자 문자는 커뮤니케이션 성격입니다. CarPlay에는 문자 화면이 없습니다.
- 심사 기준이 공개돼 있지 않습니다. 비슷한 픽업 앱이 승인된 공개 사례를 찾지 못했습니다.

판정은 "가능성은 있지만 장담할 수 없음"입니다. 요청서에는 다음을 분명히 씁니다.

- CarPlay에서 하는 일은 준비한 픽업을 골라 출발하고, 도착 지점에서 정차·대기하고, 탑승을 확인하는 것뿐입니다.
- 장소 검색, 연락처, 문자 작성은 CarPlay에 없습니다. 출발 전에 iPhone에서 합니다.
- 화면 갱신은 10초 간격을 지킵니다.

거절됐을 때 대안은 위젯과 Live Activity입니다.

- iOS 26부터 위젯과 Live Activity는 CarPlay 앱이 없어도 CarPlay에 나옵니다.
- Live Activity는 iPhone에서 시작하면 CarPlay 대시보드에 자동으로 뜹니다. 대시보드가 안 보일 때는 화면 아래 알림으로 뜹니다. small 크기로 그리며 조작할 수 없습니다.
- 위젯은 `systemSmall` 크기를 지원하면 대시보드 왼쪽에 나옵니다. 터치스크린 차에서는 조작할 수 있습니다.
- 앱이 백그라운드일 때 Live Activity를 갱신하려면 위치 백그라운드 모드로 앱이 살아 있거나, 서버가 ActivityKit 푸시(APNs)를 보내야 합니다. 푸시를 쓰면 APNs 키(.p8)가 서버 비밀값으로 새로 생깁니다.
- 픽업 상태와 끝나는 시각을 Live Activity로 만들면 승인과 상관없이 차 화면에 보낼 수 있습니다. 승인되더라도 함께 두는 편이 좋습니다.

## 4. 개인정보와 법

서버로 가는 데이터는 다음과 같습니다.

- 픽업을 만들 때(`CreatePickupRequest`): 동승자 이름과 부르는 이름, 픽업 장소 이름·좌표·설명, 도착 예정 시각, 차량 설명과 번호, 운전자 이름과 부르는 이름
- 운행 중: 운전자 위치와 도착 예정
- 도착할 때(`ArrivalRequest`): 도착 시각, 기다릴 시간
- 끝날 때(`CompletePickupRequest`): 탑승 여부, 탑승 시각, 기다린 시간, 픽업 장소를 바꾼 횟수, 탑승 확인 방법
- 동승자 전화번호는 서버로 가지 않습니다. 문자는 운전자 폰에서 나갑니다.
- 동승자가 웹 화면에서 위치 공유를 허용하면 동승자 위치가 서버로 갑니다. 이것은 앱이 아니라 웹에서 일어납니다.

서버가 따로 남기는 것도 있습니다.

- 서버는 동승자에게 갈 문구의 사본을 남깁니다. 동승자 이름과 본문(운전자 이름, 차량 번호, 실시간 위치 링크)이 들어 있습니다. 메모리에 최근 200개를 두고, 서버 로그(표준 출력)에도 `[문자 사본]`으로 찍습니다(`server/src/main/kotlin/com/kscho/way/server/sms/TextLog.kt`, `Main.kt`).
- `WAY_DEV_ROUTES=0`으로 띄우지 않으면 `/dev/sms`, `/api/dev/sms`에서 이 사본을 누구나 볼 수 있습니다. 링크로 운전자 위치까지 열 수 있습니다.

할 일은 다음과 같습니다.

- 개인정보처리방침 URL을 만듭니다. Play 스토어 등록 정보와 App Store Connect, 앱 안에 둡니다.
- Play 데이터 보안 양식과 App Store 개인정보 항목에 정확한 위치, 이름, 차량 번호를 적습니다. 운전자 위치가 동승자 화면에 보이는 점도 적습니다.
- 심사·운영 서버는 `WAY_DEV_ROUTES=0`으로 띄웁니다. 문자 사본이 남는 서버 로그의 보관 기간을 정해 개인정보처리방침에 적습니다.
- 운전자 실시간 위치를 서버를 거쳐 동승자에게 보여 주고, 동승자가 허용하면 동승자 위치도 서버로 받습니다. 국내 출시 전에 위치정보법을 검토합니다. 스토어 심사 항목은 아니지만 출시 조건입니다. 법률 검토가 필요합니다(확인 필요).
  - 제9조(위치기반서비스사업의 신고) 대상인지
  - 제18조(개인위치정보의 수집): 이용약관에 적고 동의를 받는 일
  - 제19조(개인위치정보의 이용 또는 제공): 운전자가 정한 동승자에게 위치를 줄 때의 동의, 그리고 줄 때마다 받는 사람·일시·목적을 알리는 일(제19조 제3항)
- 서버 주소를 팀 소유 도메인으로 옮길지 정합니다. 지금 `way.posktop.duckdns.org`는 임시 서버입니다. 심사 기간에 서버가 느리거나 꺼지면 DR-2, DR-3과 2.1에 걸립니다. App Clip을 만들면 도메인이 서명된 entitlement와 AASA 파일에 들어가 바꾸기 어렵습니다(WAY-12).

## 5. 심사 안내와 데모

두 스토어 모두 심사자가 흐름을 끝까지 가 볼 수 있어야 합니다. WAY는 로그인이 없고, 동승자가 링크를 열지 않아도 픽업이 끝납니다. 그래서 다음 안내를 붙입니다.

1. 폰 화면에서 연락처 하나를 동승자로 고르고, 장소를 검색해 픽업을 준비합니다(예: 서울역). 기기에 연락처가 없으면 하나 만들어 고릅니다. 정차 금지 판정 때문에 시작할 수 없는 장소면 다른 장소를 고릅니다.
2. Android는 모의 위치 앱으로 서울 안의 위치를 넣습니다. 미국 밖 POI 앱이라 심사자가 모의 GPS 앱을 쓸 수 있어야 합니다. iPhone 심사자는 모의 위치를 넣기 어렵습니다. 한국 밖에서는 예상 시간이 매우 길게 보이지만, 4번의 "도착했어요"로 그대로 진행할 수 있습니다.
3. 차 화면에서 준비한 픽업을 고르고 [출발]을 누릅니다. 내비 앱이 열립니다.
4. WAY로 돌아와 "도착했어요"를 누릅니다. 35m 원 안에 실제로 가지 않아도 도착으로 처리됩니다.
5. 끝나는 시각이 보입니다. "탑승 완료"를 누르면 5초 뒤 목적지 안내나 기본 내비로 넘어가며 픽업이 끝납니다. 그 전에 "끝내기"를 누르면 바로 넘어갑니다.
6. Play에는 포그라운드 서비스 영상을, App Store에는 CarPlay 사용 영상을 붙입니다.

데모 모드 빌드(Android `way.demo=true`, iOS `-WAYDemoMode YES`)는 개발과 DHU·시뮬레이터 시연용입니다. 심사 빌드는 실제 서버를 씁니다. App Store는 데모 계정 대신 데모 모드를 쓰려면 사전 승인이 필요하다고 적습니다(2.1(a)).

## 6. 체크리스트

### Android Auto

- [ ] `:auto`에 `automotive_app_desc`, `com.google.android.gms.car.application`, POI 카테고리 `CarAppService`, `minCarApiLevel`을 선언합니다.
- [ ] 릴리스 빌드의 `createHostValidator`는 허용 목록을 씁니다. 모든 호스트 허용은 디버그 빌드에만 둡니다.
- [ ] 지도 템플릿을 쓰면 `androidx.car.app.MAP_TEMPLATES`를 선언합니다. 직접 그린 지도면 MR-1도 챙깁니다.
- [ ] 홈 → 출발 확인 → 픽업으로 5개 안에 끝냅니다. 픽업 화면의 제목, 행 개수, 행 제목은 고정합니다. debug overlay로 확인합니다.
- [ ] 픽업 화면 본문 버튼은 2개(주 버튼 1개)까지 둡니다. [픽업 취소]는 `ActionStrip`에 두고, `ActionStrip`의 글자 버튼은 1개만 둡니다.
- [ ] 대기 화면은 끝나는 시각을 보이고 애니메이션이 없습니다.
- [ ] `startCarApp` + `ACTION_NAVIGATE` + `geo:`로 내비를 열고 `HostException`을 처리합니다. 이름표가 붙은 `geo:` 형식이 먹는지 DHU에서 봅니다.
- [ ] 전화는 `ACTION_DIAL` + `tel:`로 엽니다.
- [ ] 권한 요청이나 폰 확인이 필요할 때 VI-1 안내를 띄웁니다. 연락처 사진을 보이지 않습니다.
- [ ] [출발] 직후 차 화면에 "안전할 때 휴대폰 알림에서 링크 문자를 보내 주세요" 안내를 띄웁니다(VI-1). 문자 내용은 차 화면에 보이지 않습니다.
- [ ] `SEND_SMS`를 선언하지 않습니다. 출발 문자 알림에 `CarAppExtender`를 달지 않습니다.
- [ ] `ACCESS_FINE_LOCATION`과 `ACCESS_COARSE_LOCATION`을 함께 요청하고, Android 13 이상에서는 `POST_NOTIFICATIONS`를 요청합니다. 알림을 거부해도 폰 화면 버튼으로 출발 문자를 보낼 수 있습니다.
- [ ] 위치는 `location` 포그라운드 서비스로 받습니다. 차 화면에서 시작할 때 막히는지 Android 14 이상에서 봅니다.
- [ ] Play Console 앱 콘텐츠에 포그라운드 서비스 유형과 영상을 냅니다.
- [ ] 진행 중 픽업이 있으면 다시 열 때 픽업 화면으로 갑니다(EP-2).
- [ ] DHU에서 `restrict all`, `night`, 회전 다이얼, 800x480, 1280x720을 확인합니다.
- [ ] Play Console 폼 팩터에 Android Auto를 추가합니다. 내부 테스트 → 비공개 테스트(차량 심사 결과 미리 받기) → 프로덕션 순서로 냅니다.
- [ ] 개인 계정이면 테스터 12명, 14일 비공개 테스트를 먼저 돌립니다.

### CarPlay

- [ ] Driving task entitlement를 요청합니다. 3.8의 문구를 씁니다. 일정에 여유를 둡니다.
- [ ] 승인 전에는 entitlement 키를 시뮬레이터 빌드에만 넣습니다. 승인되면 App ID에 capability를 켜고 수동 프로파일로 서명합니다.
- [ ] 루트 `CPListTemplate` → `CPInformationTemplate`으로 깊이 2를 지킵니다. 픽업 화면은 출발 확인 자리를 바꿔 씁니다.
- [ ] `CPInformationTemplate` 버튼은 3개 이하로 둡니다.
- [ ] 화면 데이터는 10초보다 자주 주기적으로 바꾸지 않습니다.
- [ ] 장소 검색, 연락처, 문자 작성, 설정을 CarPlay에 두지 않습니다.
- [ ] CarPlay 문구에 "iPhone에서"를 쓰지 않습니다. 오류도 CarPlay 화면에 알립니다.
- [ ] 출발 문자 알림 카테고리에 `.allowInCarPlay`를 달지 않습니다. CarPlay 씬이 연결돼 있으면 작성 화면을 바로 띄우지 않습니다.
- [ ] 잠긴 iPhone에서도 준비한 픽업과 지난 픽업을 읽을 수 있게 파일 보호 등급을 기본값으로 둡니다.
- [ ] 길 안내와 전화는 `CPTemplateApplicationScene.open`으로 엽니다.
- [ ] App Store 설명에 CarPlay 지원과 범위를 적습니다(2.5.1).
- [ ] 심사 정보에 안내문과 CarPlay 사용 영상을 넣고 서버를 켜 둡니다(2.1).
- [ ] 픽업 상태와 끝나는 시각을 Live Activity로 만드는 안을 준비합니다.

### 공통

- [ ] 개인정보처리방침 URL을 만들고 두 스토어와 앱 안에 둡니다.
- [ ] 데이터 보안 양식과 App Store 개인정보 항목을 4장 기준으로 채웁니다.
- [ ] 심사·운영 서버는 `WAY_DEV_ROUTES=0`으로 띄웁니다. 문자 사본이 남는 서버 로그의 보관 기간을 개인정보처리방침에 적습니다.
- [ ] 위치정보법 법률 검토를 받습니다. 제9조 신고, 제18조 수집 동의, 제19조 제3자 제공 동의와 통보를 봅니다.
- [ ] 서버를 팀 소유 도메인으로 옮길지 정합니다.

## 7. 남은 위험

| 위험 | 스토어 | 대응 | 남는 불확실성 |
|---|---|---|---|
| 앱 종류 인정 | 둘 다 | 차 화면을 픽업 장소, 출발, 도착, 탑승으로 좁힙니다. | POI·driving task 정의에 딱 맞지 않습니다. CarPlay가 거절되면 Live Activity·위젯만 남습니다. |
| 템플릿 5개 | Android Auto | 픽업 화면 제목과 행 제목 고정, 출발 확인 바꿔 넣기 | 실제 개수는 debug overlay로 확인해야 합니다. |
| 차 화면에서 위치 서비스 시작 | Android Auto | 폰 화면이나 알림 버튼에서 시작하는 안 | Android 14 이상에서 막히는지 기기 확인이 필요합니다. |
| 운전 중 폰에서 문자 작성 | Android Auto | [출발] 뒤 차 화면 VI-1 안내, 출발 문자 알림은 차 화면에 안 띄움, 폰 화면 버튼 | 심사자가 운전 중 폰 조작 유도로 볼 수 있습니다. |
| CarPlay 중 iPhone 문자 작성 | CarPlay | 알림을 CarPlay에 띄우지 않음, CarPlay 연결 중에는 작성 화면을 바로 띄우지 않음, [출발]을 iPhone으로 옮기는 2안 | 심사자 판단에 달렸습니다. |
| 1분 대기 표시 | 둘 다 | 끝나는 시각, 10초 간격 | CarPlay 심사자가 대기 화면 자체를 "자주 갱신되는 정보"로 볼 수 있습니다. |
| entitlement 처리 기간 | CarPlay | 개발 초기에 요청 | 승인 전에는 기기에서 CarPlay를 볼 수 없습니다. |
| 다른 내비로 넘기기 | 둘 다 | Android Auto `ACTION_NAVIGATE`, CarPlay `scene.open` | TMAP·Apple 지도가 차 화면에서 길 안내까지 시작하는지 미확인입니다(WAY-15). |
| 탑승 확인 | 둘 다 | "탑승 완료" 버튼 | 문 센서가 없어 자동 탑승 감지가 안 됩니다. |
| 심사자 재현 | 둘 다 | 데모 순서, 모의 위치, 영상 | 미국 심사자가 한국 장소를 다루기 어렵습니다. |
| 차량 심사가 폰 업데이트를 막음 | Android Auto | 비공개 트랙으로 먼저 받기, 폰 수정은 따로 릴리스 | 처리 기간은 공개돼 있지 않습니다. |
| CarPlay 알림 | CarPlay | 흐름이 알림에 기대지 않게 함 | 포럼에 iOS 18.6, 27.3에서 안 뜬다는 보고가 있습니다. |
| 가이드 원문 | CarPlay | 제출 전에 PDF 원문 확인 | 10초·60초 규칙, 메시지 내용 금지는 이번에 원문으로 대조하지 못했습니다. |

## 8. 누가 할 일

| 할 일 | 담당 |
|---|---|
| Play 개발자 계정 종류(개인·조직) 확인, 앱 만들기, 폼 팩터에 Android Auto 추가 | Play 계정 소유자 또는 관리자 |
| 앱 콘텐츠 선언(데이터 보안, 포그라운드 서비스), 테스트 트랙 운영, 거절 메일 받기 | Play 계정 소유자 또는 관리자 |
| 개인 계정이면 테스터 12명 모으기 | 팀 전체 |
| CarPlay entitlement 요청과 약관 동의 | Apple Developer Program Account Holder(권장) |
| App ID capability, 프로비저닝 프로파일 | Account Holder 또는 Admin |
| App Store Connect 심사 정보, 앱 설명, 개인정보처리방침 URL | Account Holder 또는 App Manager |
| 위치정보법 검토, 개인정보처리방침 작성 | 팀 대표와 법률 자문 |
| 2.3, 3.2 설계 반영, DHU·CarPlay Simulator 확인 | 앱 개발 담당 |

계정 소유자 이름은 팀에서 정해 이 표에 적습니다.

## 9. 확인 기록

2026-12-18에 아래 출처를 직접 열어 본문과 대조했습니다.

| 내용 | 출처 | 결과 |
|---|---|---|
| Android 앱 종류와 POI·Navigation 설명 | 지원 카테고리, 프로젝트 설정 | 확인함 |
| 템플릿 5개, 새로고침, pop, 초기화 | 템플릿 제한, `Screen` | 확인함 |
| `PaneTemplate` 새로고침 조건 | `PaneTemplate` | 확인함 |
| `PaneTemplate` 버튼 수(본문 2개·주 버튼 1개, `ActionStrip` 2개·글자 버튼 1개), 넘치면 `IllegalArgumentException` | car-app 1.8.0 `ActionsConstraints`, `PaneTemplate.Builder` 바이트코드(`javap`) | 확인함 |
| 품질 기준 ID와 문구, 단계(Car optimized), VI-1은 Android Auto 전용, DD-1은 Navigation 카테고리 | 차량 앱 품질 | 확인함 |
| 트랙별 차량 심사, 이메일, 앱 액세스, 미국 밖 모의 GPS | 차량 앱 배포 | 확인함 |
| 심사 중 업데이트 보류, 프로덕션 APK 경고 | 차량 앱 품질 FAQ | 확인함 |
| `startCarApp` 인텐트, `geo:` 형식, 예외 | `CarContext` | 확인함 |
| 기본 내비는 마지막으로 연 내비 | 내비 앱 만들기 | 확인함 |
| 차 화면의 위치는 백그라운드 취급, 호스트 검증 예시 | `CarAppService` | 확인함 |
| Android 14 위치 포그라운드 서비스 제한과 예외 | 백그라운드 시작 제한 | 확인함 |
| `CarAppExtender` 없는 알림은 차 화면에 안 뜸, `CarNotificationManager`로 올림 | `CarAppExtender` | 확인함 |
| FINE과 COARSE 위치 권한을 함께 요청 | 런타임 위치 권한 | 확인함 |
| SMS 권한 정책, 차량 예외, 초대 금지, 대안 인텐트 | SMS·통화 기록 권한 | 확인함 |
| 내용·받는 사람 확인 없는 대리 발송 금지 | 스팸 정책 | 확인함 |
| 포그라운드 서비스 선언, 위치 권한 정책 | Play 고객센터 두 문서 | 확인함 |
| 개인 계정 12명·14일 | Play 고객센터 | 확인함 |
| 신뢰 스토어(Google Play, ONE store), 알 수 없는 출처 미적용 | Android Auto 개요, 테스트 | 확인함 |
| DHU 설치, 명령, 설정 파일 | DHU | 확인함 |
| Car App Library 1.8.0 안정판(2026-12-16) | 릴리스 노트 | 확인함 |
| driving task 설명, 템플릿 목록, entitlement 키 | Apple driving task 문서 | 확인함 |
| driving task 깊이 3(iOS 26.3 이하 2) | `pushTemplate` 문서 | 확인함 |
| `CPInformationTemplate` 10항목·3버튼, `presentTemplate` 모달 | iOS 26.2 SDK 헤더 | 확인함 |
| entitlement 요청 절차, 자동 서명 시 CarPlay 미설치 | CarPlay 개발 준비 | 확인함 |
| iOS 27 CarPlay 개발에 iPhone과 CarPlay Simulator 필요 | CarPlay Simulator 테스트 | 확인함 |
| iPhone 조작 금지, 잠금 상태 동작 | HIG CarPlay | 확인함 |
| 운전을 돕는 작업, 설정·로그인 제외, 한 화면 앱 | WWDC22 10016 | 확인함 |
| 위젯·Live Activity의 CarPlay 표시 | WWDC25 216 | 확인함 |
| App Review 2.1(a), 2.5.1, 5.1.1, 5.1.2(v), 5.1.5, 4.5.4, 1.4.5, 2.5.16(a) | App Review Guidelines | 확인함 |
| App Clip 크기, 쓸 수 없는 프레임워크 | App Clip 기능 고르기 | 확인함 |
| driving task 알림 미표시 보고 | 개발자 포럼 795990 | 확인함 |
| 서버가 문자를 보내지 않음, 번호를 받지 않음 | `TextLog.kt`, `PickupHub.kt`, `CreatePickupRequest.kt` | 저장소에서 확인함 |
| 서버로 가는 도착·완료 데이터, 문자 사본(최근 200개, 로그), `WAY_DEV_ROUTES` | `ArrivalRequest.kt`, `CompletePickupRequest.kt`, `TextLog.kt`, `Main.kt`, `WayServer.kt` | 저장소에서 확인함 |
| 탑승 5초 뒤 목적지 안내나 기본 내비로 넘어감, 탑승 뒤 "끝내기"도 바로 넘어감 | `PickupCoordinator.kt`, `PickupPolicy.kt` | 저장소에서 확인함 |
| 10초·60초 갱신, 메시지 내용 금지, 모든 흐름 iPhone 없이, 아이콘 숨김 불가, 시뮬레이터에도 프로파일 필요 | CarPlay Developer Guide PDF | 확인 필요. PDF가 10MB를 넘어 이번에 열지 못했습니다. 앞선 조사의 원문 발췌 기준입니다. |
| `scene.open`이 CarPlay 화면에서 연다 | CarPlay Developer Guide 30쪽 | 확인 필요. 같은 이유로 앞선 조사 기준입니다. |
| entitlement 요청 권한(Account Holder) | CarPlay 요청 폼 | 확인 필요. 로그인해야 보입니다. |
| 이름표 붙은 `geo:` 형식, 차 화면에서 시작하는 위치 서비스, DHU `location`의 반영 | DHU, 실기 | 확인 필요. 기기에서 시험해야 합니다. |
| 한국에서 CarPlay 길 안내 시작, CarPlay 중 위치 수신 | 실차, CarPlay Simulator | 확인 필요 |
| 위치정보법 제9조 | 국가법령정보센터 | 확인 필요. 조문 제목만 검색으로 확인했습니다. 법률 검토가 필요합니다. |
| 위치정보법 제18조(수집 동의), 제19조(이용·제3자 제공 동의, 제공마다 통보) | 찾기쉬운 생활법령정보 | 확인 필요. 법제처 안내 글로 내용을 확인했고 조문 원문은 열지 못했습니다. 법률 검토가 필요합니다. |

## 참고 링크

Android

- 지원 카테고리: https://developer.android.com/training/cars#supported-app-categories
- 프로젝트 설정(카테고리, minCarApiLevel): https://developer.android.com/training/cars/apps/library/set-up-project
- POI 앱: https://developer.android.com/training/cars/apps/poi
- 내비 앱(기본 내비): https://developer.android.com/training/cars/apps/navigation
- 품질 가이드라인: https://developer.android.com/docs/quality-guidelines/car-app-quality
- 배포와 심사: https://developer.android.com/training/cars/distribute
- 템플릿 제한: https://developer.android.com/training/cars/apps/library/template-restrictions
- Screen: https://developer.android.com/reference/androidx/car/app/Screen
- PaneTemplate: https://developer.android.com/reference/androidx/car/app/model/PaneTemplate
- 다른 차 앱 시작: https://developer.android.com/training/cars/apps/library/carcontext-class
- CarContext: https://developer.android.com/reference/androidx/car/app/CarContext
- CarAppService: https://developer.android.com/reference/androidx/car/app/CarAppService
- CarAppExtender: https://developer.android.com/reference/androidx/car/app/notification/CarAppExtender
- 런타임 위치 권한(FINE과 COARSE): https://developer.android.com/develop/sensors-and-location/location/permissions/runtime
- 백그라운드 포그라운드 서비스 시작 제한: https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start
- Android Auto 개요(신뢰 스토어): https://developer.android.com/training/cars/platforms/android-auto
- 차량 앱 테스트: https://developer.android.com/training/cars/testing
- DHU: https://developer.android.com/training/cars/testing/dhu
- Car App Library 릴리스: https://developer.android.com/jetpack/androidx/releases/car-app
- SMS·통화 기록 권한: https://support.google.com/googleplay/android-developer/answer/10208820
- 스팸 정책: https://support.google.com/googleplay/android-developer/answer/9899034
- 포그라운드 서비스 선언: https://support.google.com/googleplay/android-developer/answer/13392821
- 위치 권한 정책: https://support.google.com/googleplay/android-developer/answer/9799150
- 개인 계정 테스트 요건: https://support.google.com/googleplay/android-developer/answer/14151465

Apple

- Driving task: https://developer.apple.com/documentation/carplay/driving-task
- pushTemplate(템플릿 깊이): https://developer.apple.com/documentation/carplay/cpinterfacecontroller/pushtemplate(_:animated:completion:)
- CarPlay 개발 준비: https://developer.apple.com/documentation/carplay/preparing-your-ios-app-for-carplay-development
- CarPlay Simulator 테스트: https://developer.apple.com/documentation/carplay/testing-your-app-in-carplay-simulator
- CarPlay Developer Guide: https://developer.apple.com/download/files/CarPlay-Developer-Guide.pdf
- entitlement 요청 폼: https://developer.apple.com/contact/carplay/
- HIG CarPlay: https://developer.apple.com/design/human-interface-guidelines/carplay
- WWDC22 CarPlay: https://developer.apple.com/videos/play/wwdc2022/10016/
- WWDC25 CarPlay: https://developer.apple.com/videos/play/wwdc2025/216/
- App Review Guidelines: https://developer.apple.com/app-store/review/guidelines/
- App Clip 기능 고르기: https://developer.apple.com/documentation/appclip/choosing-the-right-functionality-for-your-app-clip
- UIScene.open: https://developer.apple.com/documentation/uikit/uiscene/open(_:options:completionhandler:)
- 포럼(driving task 알림): https://developer.apple.com/forums/thread/795990

국내

- 위치정보의 보호 및 이용 등에 관한 법률: https://www.law.go.kr/법령/위치정보의보호및이용등에관한법률
- 찾기쉬운 생활법령정보(개인위치정보 수집·이용·제공 동의): https://www.easylaw.go.kr/CSA/template/hwp/csm/1702/2-1-2-1/parsed/content.view.html
