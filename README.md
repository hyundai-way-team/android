# WAY

**도착하면 바로 타고 출발하는 1분 픽업 서비스.** way-point 팀이 만든 Pleos Connect용 차량 앱으로, 현대자동차그룹 차량용 앱 개발 공모전 출품작입니다.

운전자는 차 화면에서 동승자를 태울 자리를 도로의 어느 쪽 인도인지까지 정합니다. 동승자는 문자로 받은 링크 하나로 그 자리와 다가오는 차를 봅니다.

이 저장소에는 Android 앱(Pleos 차량 앱과 Android Auto)이 있습니다. iPhone · CarPlay 앱과 동승자 App Clip은 [hyundai-way-team/ios](https://github.com/hyundai-way-team/ios)로 옮겼습니다. 서버는 이 저장소에서 뺐습니다(서버가 마지막으로 들어 있던 커밋은 `e0a67dd`입니다).

![WAY 소개: 도착하면 바로 타고 출발하는 1분 픽업 서비스. 1분 대기 타이머가 15초 남은 차 화면(D-09)과 핀이 정차 금지 구간에 걸려 경고가 뜬 핀 맞추기 화면(D-04)](docs/readme/hero.jpg)

## APK

- 파일: `way-point_way_release.apk` (release 빌드, 약 115MB)
- 위치: [GitHub Release v1.0](https://github.com/hyundai-way-team/android/releases/tag/v1.0) ([바로 받기](https://github.com/hyundai-way-team/android/releases/download/v1.0/way-point_way_release.apk))
- GitHub 저장소에 올릴 수 있는 파일 크기(100MB)를 넘어서 Release에 올렸습니다. [`apk/`](apk/) 폴더에도 같은 안내가 있습니다.

## 실행 방법

1. Pleos Connect 에뮬레이터를 켭니다(아래 [테스트 환경](#테스트-환경과-설정)).
2. APK를 설치합니다.

   ```bash
   adb install -r way-point_way_release.apk
   ```

3. 아래 바나 앱 목록에서 **Way**를 엽니다. 명령으로 열려면 다음을 실행합니다. 에뮬레이터의 앱 사용자는 10번입니다.

   ```bash
   adb shell am start --user 10 -n com.kscho.way/.MainActivity
   ```

4. 처음 열 때 알림 권한을, 동승자를 고를 때 연락처 권한을 허용합니다.
5. 픽업 만들기 → 동승자 → 약속 장소 → 핀 맞추기 → 목적지(건너뛰어도 됨) → 출발 순서로 진행합니다. 출발하면 동승자에게 링크가 담긴 문자가 나가고 주행 화면(D-06)으로 넘어갑니다.

앱은 임시 서버(`https://way.posktop.duckdns.org`)에 붙어 있어서 서버를 따로 띄우지 않아도 됩니다.

## 테스트 환경과 설정

| 항목 | 내용 |
|---|---|
| 에뮬레이터 | Pleos Connect v2.1.0 시스템 이미지(Android 14 · API 34, Automotive, arm64-v8a, 42dot), Android Emulator 37.1.11 |
| 화면 규격 | 2560 × 1440, 160dpi, 가로. Way 화면은 왼쪽 계기 영역과 위아래 바를 뺀 앱 영역(약 1680 × 1210)에 뜹니다. |
| AVD | RAM 4GB, CPU 4코어, 데이터 6GB |
| 개발 PC | macOS 26, Apple M1 · 16GB |
| 빌드 | JDK 17, Android Gradle Plugin 9.0.1, Gradle 9.1, Kotlin 2.3.20 |
| 앱 | 패키지 `com.kscho.way`, minSdk 28, targetSdk 36, ABI arm64-v8a · x86_64 |

필요한 설정입니다.

- **인터넷:** 동승자 링크, 실시간 위치, 정차 금지 구간을 임시 서버에서 받습니다. 지도와 장소 검색은 앱 안에 있어서 인터넷 없이도 됩니다. TMAP 키를 넣은 빌드는 장소 검색, 주소, 픽업 위치까지의 경로를 TMAP에서 먼저 받습니다. TMAP에 닿지 않으면 앱 안 색인과 Pleos 내비로 돌아갑니다.
- **권한:** 알림(헤드업 알림)과 연락처(동승자 고르기)를 허용합니다. Pleos 권한(문 상태, 내비 경로)은 매니페스트에 선언돼 있어서 따로 켤 것이 없습니다.
- **연락처:** 에뮬레이터 주소록에 동승자로 고를 연락처를 한 명 이상 넣어 둡니다.
- **문자:** 동승자 문자는 차에 블루투스로 연결된 운전자 휴대폰에서 Pleos 메시지로 나갑니다. 에뮬레이터엔 휴대폰이 없어서 출발할 때 Pleos 문자 화면이 '기기를 연결하세요'로 뜹니다. Way로 돌아오면 주행 화면이 이어집니다. 문자 내용과 동승자 링크는 `adb logcat -s WayText`로 볼 수 있습니다.
- **탑승:** 에뮬레이터 Virtual Console(`adb forward tcp:8088 tcp:8088` 뒤 http://127.0.0.1:8088)에서 앞 오른쪽 문을 열었다 닫으면 탑승으로 처리됩니다.
- **차 위치:** 에뮬레이터의 Pleos 내비 위치는 한곳(성남시 수정구 시흥동)에 고정돼 있어 실제로 달리지 않습니다. 도착과 1분 대기까지 화면으로 보려면 [소스에서 빌드하기](#소스에서-빌드하기)의 디버그 빌드에서 시연 주행(`DEMO_ROUTE`)이나 정차 명령(`ARRIVE`)을 씁니다.

## 무엇을 해결하나요

픽업할 때마다 "어디쯤이야?", "길 건너편이야?" 하는 통화가 오갑니다. WAY는 약속 장소를 핀으로 정하고, 동승자 화면에도 같은 좌표를 그대로 보여 줍니다. 차가 서면 1분 대기 타이머가 양쪽에서 함께 돕니다. 1분은 불법 주정차 단속의 예외 시간입니다. 문이 열렸다 닫히면 탑승으로 보고 픽업을 끝냅니다. 운전 중에 화면을 만질 일은 음성 안내와 헤드업 알림으로 줄였습니다.

## 픽업 한 번의 흐름

화면 이름(D-01~D-11, P-01~P-06)은 피그마 와이어프레임 v2의 프레임 이름과 같습니다. 캡처는 모두 Pleos Connect 에뮬레이터와 임시 서버에서 실제 데이터로 찍었습니다. 연락처와 차량 번호만 시연용 값입니다. 에뮬레이터의 차 위치는 한곳에 고정돼 있어서, 주행 장면은 디버그 빌드의 시연 주행(실제 차도 경로를 빠르게 달림)으로 찍었습니다.

### 출발 전

| D-01 홈 | D-02 누구를 태우러 가나요 |
|---|---|
| ![홈 화면, 최근 픽업 세 건](docs/readme/d01-home.jpg) | ![기기 연락처 목록에서 동승자 고르기](docs/readme/d02-passenger.jpg) |
| 최근 픽업을 누르면 같은 사람, 같은 장소로 바로 이어집니다. | 기기 연락처에서 고르며, 최근에 태운 사람이 먼저 나옵니다. |

| D-03 약속 장소 | D-04 핀 맞추기 |
|---|---|
| ![장소 검색 결과](docs/readme/d03-search.jpg) | ![핀이 버스정류장 앞이라 정차 금지 경고가 뜬 화면](docs/readme/d04-pin.jpg) |
| 앱 안에 넣은 장소 색인으로 찾습니다. TMAP 키를 넣은 빌드는 TMAP 장소 검색을 먼저 씁니다([TMAP](#tmap)). | 지도를 움직여 핀을 정차할 자리에 맞춥니다. 버스정류장 둘레나 지정 주정차 금지구역에 걸리면 정차 금지 구간이라고 알려 줍니다. 정차 금지 구간은 핀 둘레 300m만 그립니다(홈 지도엔 그리지 않습니다). |

| D-05 픽업 후 목적지 | D-05 출발 확인 |
|---|---|
| ![목적지 검색과 지도 위 목적지 핀](docs/readme/d05-destination.jpg) | ![동승자, 픽업 위치, 도착 예정, 내 차, 목적지를 모은 확인 카드](docs/readme/d05-confirm.jpg) |
| 건너뛰어도 됩니다. 정해 두면 탑승한 뒤 그곳으로 안내합니다. | 동승자 번호는 가운데를 가립니다. 지도에는 차에서 픽업 위치까지 길을 그립니다. TMAP 키를 넣은 빌드는 TMAP 경로를, 키가 없으면 직선을 그립니다. 출발을 누르면 Way 주행 화면으로 넘어가고 동승자에게 문자가 갑니다. |

### 가는 길

![D-06 주행 화면: 남은 시간과 도착 예정 시각, 단계 목록, 픽업 위치까지 지도](docs/readme/d06-driving.jpg)

출발해도 Way 화면이 그대로 앞에 있습니다. Pleos 내비로는 탑승한 뒤에야 넘어갑니다. 왼쪽 위 카드의 앞 글자는 5초마다 '픽업 위치까지 N분'과 '도착 예정 시간'을 번갈아 보여 주고, 그 옆 남은 거리는 그대로 있습니다. 남은 길은 Pleos 내비에 화면 없이 계산만 맡겨 15초마다 새로 받고, 차 위치는 3초마다 묻습니다. TMAP 키를 넣은 빌드는 남은 길과 경로선을 TMAP에서 받고, 오른쪽 위에 "300m 앞 우회전" 같은 회전 안내 카드를 띄웁니다([TMAP](#tmap)). 지도는 차를 카드 오른쪽 가운데에 두고, 카드의 남은 거리가 500m 이하가 되면 한 번 확대합니다. 정차 금지 구간은 픽업 위치 둘레 300m만 그립니다. 지도는 손으로 옮기거나 확대해 볼 수 있고, 손을 뗀 지 10초가 지나면 다시 차를 따라갑니다. 아래 네 단계는 일이 일어날 때마다 완료로 바뀝니다.

동승자에게 가는 문자는 세 가지입니다. 출발할 때, 도착 5분 전, 도착 예정이 3분 넘게 바뀌었을 때입니다. 세 문자 모두 차에서 운전자 번호로 보냅니다(Pleos 메시지, 블루투스로 연결된 휴대폰). 서버는 동승자 번호를 받지 않습니다.

### 도착해서

| D-08 정차, 1분 대기 | D-09 15초 남았는데 아직 안 탐 |
|---|---|
| ![정차 카드, 동승자 도보 거리, 1분 타이머](docs/readme/d08-waiting.jpg) | ![전화할지 묻는 음성 안내와 빨간 전화하기 버튼](docs/readme/d09-call.jpg) |
| 픽업 위치 35m 안에 들어오면 도착으로 보고 타이머가 시작됩니다. 동승자가 위치를 공유했으면 걸어올 길(주황 선)과 도보 거리가 보입니다. | "전화를 걸까요?" 하고 물어 '응'이라고 답하면 전화를 겁니다. 손으로 누르는 전화하기 버튼도 있습니다. |

| D-11 탑승, 다음 목적지 연결 | 5초 뒤 |
|---|---|
| ![탑승을 확인하고 3초 뒤 공덕역 안내를 시작한다는 창](docs/readme/d11-next.jpg) | ![Pleos 내비가 공덕역까지 길을 안내하는 화면](docs/readme/d11-navi.jpg) |
| 앞 오른쪽 문이 열렸다 닫히면 탑승으로 봅니다. 5초를 센 뒤 정해 둔 목적지 안내를 Pleos 내비에 넘깁니다. '안내 시작'을 누르면 바로 넘어가고, '취소'를 누르면 D-10 탑승 완료 화면에 남습니다. | 이때 처음으로 Pleos 내비가 앞으로 나와 목적지까지 안내합니다. 목적지가 없으면 기본 내비 화면을 엽니다. |

### 동승자 화면

동승자는 문자 속 링크를 엽니다. 설치도 로그인도 없이 휴대폰 브라우저에서 끝납니다.

<table>
  <tr>
    <td width="20%"><img src="docs/readme/p01.jpg" alt="누가 언제 오는지, 탈 차와 픽업 위치"></td>
    <td width="20%"><img src="docs/readme/p02.jpg" alt="위치를 공유할지 묻는 화면"></td>
    <td width="20%"><img src="docs/readme/p04.jpg" alt="곧 도착해요 카드와 차가 오는 파란 길"></td>
    <td width="20%"><img src="docs/readme/p05.jpg" alt="차가 도착했다는 파란 카드와 1분 타이머, 걸어갈 주황 길"></td>
    <td width="20%"><img src="docs/readme/p06.jpg" alt="탑승 완료, 링크 만료"></td>
  </tr>
  <tr>
    <td>P-01. 누가 언제 오는지, 어떤 차를 타는지, 어디서 기다리는지 봅니다.</td>
    <td>P-02. 위치를 공유할지 고릅니다. 허용하지 않아도 차 위치와 도착 예정 시각은 보입니다.</td>
    <td>P-04. 차와 내 위치를 함께 봅니다. 차가 오는 길은 파란 선입니다. 아래 시트를 끌어 올리면 경로 안내가 나옵니다.</td>
    <td>P-05. 차가 서면 차 화면과 같은 1분 타이머가 뜨고, 걸어갈 길이 주황 선으로 나옵니다. 시간이 줄수록 카드가 파랑에서 빨강으로 바뀝니다.</td>
    <td>P-06. 타면 위치 공유가 끝나고 링크는 만료됩니다.</td>
  </tr>
</table>

## 어떻게 이어지나요

```mermaid
sequenceDiagram
    participant D as 운전자 (Way 앱)
    participant N as Pleos 내비
    participant T as TMAP (키가 있을 때)
    participant S as Way 서버
    participant P as 동승자 (휴대폰 웹)
    D->>S: 픽업 만들기
    S-->>D: 참여 링크
    D->>P: 출발 문자 (운전자 번호로)
    P->>S: 링크 열기, 위치 공유
    N-->>D: 차 위치, 남은 거리와 시간 (화면 없이 계산만)
    T-->>D: 경로선, 남은 거리와 시간, 회전 안내 (2분마다)
    D->>S: 차 위치, 도착 예정
    S-->>P: 차 위치, 도착 예정 (실시간)
    S-->>D: 동승자 위치
    Note over D: 픽업 위치 35m 안 = 도착
    D->>S: 정차, 1분 타이머 시작
    S-->>P: 같은 1분 타이머
    Note over D: 도어 열림 후 닫힘 = 탑승
    D->>S: 탑승 완료, 링크 만료
    D->>N: 5초 뒤 목적지 안내 (이때 내비가 앞으로)
```

정해 둔 것들입니다.

- **지도와 장소 검색은 앱 안에 둡니다.** 공모전에서 쓸 수 있는 Pleos SDK에 지도가 없어서 MapLibre에 오프라인 지도 파일(OpenStreetMap, `app/src/main/assets/map/way.pmtiles`)과 오프라인 장소 색인(`assets/places/way-places.dat`)을 넣었습니다. TMAP 키가 없으면 실행 중 외부 지도 API를 부르지 않습니다. 키가 있으면 장소 검색, 주소, 경로를 TMAP에서 먼저 받고, 앱 안 색인과 Pleos 내비는 대안으로 남습니다. 지도 그림은 TMAP 지도 SDK를 넣어 빌드하고 키가 있을 때만 TMAP 지도로 바뀌고, 그 밖에는 앱 안 지도 위에 TMAP 데이터를 그립니다. Pleos 내비게이션 SDK가 열리면 그쪽으로 옮길 계획입니다.
- **정차 금지 구간은 공공데이터로 판단합니다.** 버스정류장 둘레와 지정 주정차 금지구역을 서버가 공공데이터로 만들어 내려 주고, 도착 예정 시각 기준의 판단은 앱이 합니다.
- **탑승은 도어 센서로 판정합니다.** Vehicle SDK로 앞 오른쪽 문이 열렸다 닫히는 것을 봅니다. 도어 정보를 쓸 수 없으면 화면 버튼이나 Gleo에게 "탑승 완료"라고 말해서 알립니다.
- **픽업까지는 Way 화면이 앞에 있습니다.** Pleos 내비는 경로를 걸면(requestRoute) 화면 앞으로 나와 다른 앱을 가립니다. 그래서 픽업 구간에는 경로를 걸지 않고, 화면 없는 길 계산(requestTrip)과 차 위치만 묻습니다. 탑승 뒤 5초가 지나거나 운전자가 버튼을 누르면 그때 목적지를 내비에 넘기고 내비가 앞으로 나옵니다. 픽업 구간에는 Pleos 내비의 회전 안내가 없습니다. TMAP 키를 넣은 빌드는 TMAP 경로의 안내점으로 Way 화면에 회전 안내 카드를 띄웁니다.

## 구조

클린 아키텍처로 나눴습니다. 화면은 domain 의 UseCase 만 보고, 구현(서버·기기 연동)은 Hilt 가 주입합니다.

```
presentation ─▶ domain ◀─ data ◀─ data:device
      ▲                              ▲
      └────────────── app ───────────┘

                domain ◀─ data ◀─ data:phone ◀─ auto
```

아래 줄은 Android Auto 앱입니다. 화면 모듈 없이 `:auto`가 차 화면과 휴대폰 화면을 함께 갖고, `:data:phone`을 거쳐 같은 domain·data 를 씁니다(Hilt 대신 `AutoGraph`에서 손으로 묶음). TMAP REST 클라이언트 `:data:tmap`은 `:domain`만 보고, `:app`과 `:data:phone`(그래서 `:auto`)이 같이 씁니다.

| 모듈 | 하는 일 |
|---|---|
| `:domain` | 순수 Kotlin. 기능별 `model`·`repository`·`usecase`, 바깥 장치 인터페이스(`gateway`: 내비, 도어, 문자, 시계), 픽업 규칙(`PickupRules`)과 픽업 진행(`PickupCoordinator`), 결과 타입 `ApiState` |
| `:data` | 순수 Kotlin. Retrofit `WayApi`, `request`·`response`·`mapper`, 원격·로컬 데이터 소스(동승자 상태 WebSocket, 지난 픽업 파일, 오프라인 장소 색인), 저장소 구현, 서버 없이 쓰는 `fake` |
| `:data:device` | Android. Pleos SDK 연동(내비 `PleosNavigator`, 도어 `PleosBoardingSensor`, 문자 `PleosMessenger`), 기기 연락처, 내 차 정보 |
| `:data:phone` | Android. Pleos 없는 휴대폰용 구현. 휴대폰 위치로 픽업을 따라가는 `PhoneNavigator`(길 안내는 운전자가 고른 내비 앱에 넘김), 버튼으로만 받는 탑승 `ManualBoardingSensor`, 문구를 채운 문자 앱을 여는 `PhoneMessenger`, TMAP, 서버, 직선 어림 순서로 남은 시간을 묻는 `TmapRouteEstimator`, 내 차 정보 |
| `:data:tmap` | 순수 Kotlin. TMAP REST 클라이언트 `TmapClient`(자동차·보행자 경로, POI 검색, 역지오코딩), 기기 하루 몫과 메모리 캐시, TMAP을 먼저 보고 앱 안 색인으로 넘어가는 `TmapPlaceRepository`, Pleos 내비를 감싸 경로선과 남은 시간, 회전 안내를 TMAP으로 바꾸는 `TmapRouteNavigator`와 다음 안내점을 찾는 `TurnGuide` |
| `:presentation:component` | 테마, 공용 컴포넌트, `BaseViewModel<UiState, UiEvent>` |
| `:presentation:map` | 지도(`WayMap`)와 마커, 지도 출처 표시. 기본 엔진은 MapLibre 오프라인 지도이고, 앱이 준 엔진(`LocalWayMapEngine`)이 실패하면 그쪽으로 돌아갑니다 |
| `:presentation:map-tmap` | TMAP 지도 SDK로 `WayMap`을 그리는 엔진. `third_party/tmap`에 SDK가 있을 때만 빌드에 들어갑니다 |
| `:presentation:home` · `:plan` · `:drive` | 화면별 `ViewModel`·`Route`·`Screen`. 홈(D-01), 출발 전(D-02~D-05), 주행·대기·탑승(D-06~D-11) |
| `:presentation` | 화면 이동(Navigation3) |
| `:app` | `Application`, `MainActivity`, Hilt 모듈(`di`), 포그라운드 서비스와 음성 안내, Gleo |
| `:auto` | Android Auto 앱. 차 화면(`car`, Car App Library 템플릿), 픽업을 준비하는 휴대폰 화면(`phone`), 위치 포그라운드 서비스와 음성 안내. `:domain`·`:data`·`:data:phone`을 Hilt 없이 `AutoGraph`에서 묶습니다 |

## 소스에서 빌드하기

JDK 17과 Pleos Connect 에뮬레이터가 필요합니다. 에뮬레이터의 앱 사용자는 10번이라 `adb` 명령에 `--user 10`을 붙입니다.

```bash
./gradlew :app:assembleDebug
```

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

릴리스 APK는 `./gradlew :app:assembleRelease`로 만듭니다. 릴리스 빌드에는 아래 디버그 명령과 시연 주행이 들어가지 않습니다. 저장소엔 서명 설정이 없어서 `app-release-unsigned.apk`가 나오고, Release의 `way-point_way_release.apk`는 이것을 `apksigner`로 서명한 것입니다.

16GB 맥에서 에뮬레이터를 켠 채 Gradle 데몬으로 빌드하면 에뮬레이터가 죽을 수 있습니다. 그럴 땐 `--no-daemon -Pkotlin.compiler.execution.strategy=in-process`를 붙입니다.

시연할 때 쓰는 스위치는 `app/src/main/java/com/kscho/way/di/WayConfig.kt`에 있습니다.

| 값 | 뜻 |
|---|---|
| `SERVER_URL` | Way 서버 주소. 지금은 임시 서버 `https://way.posktop.duckdns.org`, `null`이면 앱 안 가짜 서버(`FakeWayApi`) |
| `SIMULATED_DRIVE` | `true`면 Pleos 내비 대신 20배속 모의 주행이라 D-06~D-10이 Way 화면에 그대로 보입니다 |
| `TEXTS_VIA_PLEOS` | `false`면 문자 화면을 띄우지 않고 로그(`WayText`)만 남깁니다. 휴대폰을 연결할 수 없는 에뮬레이터에서 화면을 녹화할 때 씁니다 |
| `DEMO_HISTORY` | `true`면 처음 설치할 때 지난 픽업 두 건을 넣어 둡니다 |

디버그 빌드에서는 화면을 거치지 않고 픽업을 움직일 수 있습니다.

```bash
adb shell am broadcast --user 10 -a com.kscho.way.debug.START_MOCK_PICKUP -p com.kscho.way
```

```bash
adb shell am broadcast --user 10 -a com.kscho.way.debug.ARRIVE -p com.kscho.way
```

```bash
adb shell am broadcast --user 10 -a com.kscho.way.debug.BOARD -p com.kscho.way
```

```bash
adb shell am broadcast --user 10 -a com.kscho.way.debug.CLEAR_PICKUP -p com.kscho.way
```

차례대로 출발, 정차, 탑승, 픽업 지우기입니다. 에뮬레이터의 차 위치는 한곳에 고정돼 있어서, 주행 장면은 `DEMO_ROUTE`로 실제 차도 경로를 빠르게 달리게 해 봅니다. `path`는 `위도,경도`를 `;`로 이은 점 두 개 이상, `speedup`은 배속(기본 6), `speed`는 초속 몇 m로 달릴지(기본 8)입니다. `DEMO_CLEAR`로 끕니다.

```bash
adb shell am broadcast --user 10 -a com.kscho.way.debug.DEMO_ROUTE -p com.kscho.way --es path '<위도,경도;위도,경도;…>' --ei speedup 6 --ef speed 8
```

실제 도어로 시험하려면 에뮬레이터 Virtual Console(`adb forward tcp:8088 tcp:8088` 뒤 http://127.0.0.1:8088)에서 앞 오른쪽 문을 열었다 닫습니다.

### Android Auto

`:auto`는 Pleos 차가 아닌 일반 차에서 Android Auto로 쓰는 앱입니다. 휴대폰에 설치하고, 차(또는 DHU)에 연결하면 차 화면에 WAY가 뜹니다.

```bash
./gradlew :auto:assembleDebug
```

```bash
adb install -r auto/build/outputs/apk/debug/auto-debug.apk
```

서버 주소와 시연 모드는 `local.properties`의 `way.serverUrl`·`way.demo`나 `-Pway.serverUrl=…`·`-Pway.demo=true`로 바꿉니다. 기본은 임시 서버 `https://way.posktop.duckdns.org`입니다. 디버그 빌드는 `10.0.2.2`·`localhost`·`127.0.0.1`의 http 주소도 받습니다. `way.demo=true`면 앱 안 가짜 서버와 20배속 모의 주행으로 움직이고, 차 화면 첫 줄에 시연용 픽업이 나옵니다.

- **픽업 준비는 휴대폰에서 합니다.** 차 화면에서는 글자를 칠 수 없어서, 휴대폰 앱에서 연락처(시스템 선택 화면이라 연락처 권한이 필요 없음)와 픽업 장소, 목적지를 골라 "차 화면에 올려두기"를 누릅니다. 차 화면 홈에는 준비한 픽업, 지난 픽업 순으로 나옵니다.
- **"내 차"를 먼저 저장합니다.** 색과 차종, 차 번호, 운전자 이름이 동승자 링크와 출발 문자에 나갑니다. 저장하기 전에는 차 화면에서 출발할 수 없습니다. 시연 모드만 예시 차를 씁니다.
- **길 안내는 운전자가 쓰는 내비 앱이 합니다.** 서버에 픽업이 만들어지면 `geo:` 목적지를 Android Auto에 넘깁니다. TMAP으로 안내받는 방법은 아래 [TMAP](#tmap)에 있습니다. 도착은 위치가 픽업 위치 35m 안에 들어올 때나 "도착했어요"를 누를 때로 봅니다. 탑승은 "탑승 완료" 버튼으로만 받습니다.
- **위치는 차가 주는 것을 먼저 씁니다.** 차 화면에 떠 있는 앱은 위치에 대해 백그라운드로 취급돼, Android 14부터는 차에서 시작한 픽업의 위치 서비스가 막힐 수 있습니다. 그래서 차 화면이 떠 있는 동안은 Android Auto가 주는 차 위치(CarSensors)를 먼저 쓰고, 없으면 휴대폰 위치를 씁니다. 위치를 하나도 받지 못하면 차 화면에 "도착했어요"를 누르라고 나옵니다. 휴대폰에서 정확한 위치를 허용해야 합니다.
- **링크 문자는 운전자가 직접 보냅니다.** 앱이 문자를 몰래 보내지 않습니다. 출발하면 알림이 뜨고, 알림이나 휴대폰 화면의 "링크 문자 보내기"를 누르면 문구가 채워진 문자 앱이 열립니다.

차 없이 시험할 때는 Desktop Head Unit(DHU)을 씁니다.

1. SDK Manager의 SDK Tools에서 "Android Auto Desktop Head Unit Emulator"를 설치합니다.
2. 휴대폰 Android Auto 설정에서 버전을 열 번 눌러 개발자 모드를 켜고, 개발자 설정의 "알 수 없는 출처"를 켠 뒤 메뉴에서 "헤드 유닛 서버 시작"을 누릅니다.
3. 휴대폰을 USB로 연결하고 DHU를 띄웁니다.

```bash
adb forward tcp:5277 tcp:5277
```

```bash
$ANDROID_HOME/extras/google/auto/desktop-head-unit
```

디버그 빌드는 DHU를 포함한 모든 호스트를 받고, 릴리스 빌드는 Android Auto 같은 알려진 호스트만 받습니다.

### CI/CD

GitHub Actions 워크플로는 `.github/workflows/android.yml`입니다. `develop`·`main`으로 가는 PR과 두 브랜치에 push할 때 실행되고, Actions 탭에서 손으로도 실행할 수 있습니다.

- `./gradlew test assembleDebug`로 모든 모듈의 단위 테스트를 하고 디버그 APK를 만듭니다. 모듈 이름을 적지 않아서 새 모듈도 함께 실행됩니다. APK는 실행 결과의 Artifacts(`debug-apks`)에 14일 남습니다. 문서·`tools`·`apk` 파일만 바뀌면 실행되지 않습니다.
- 손으로 실행하는 버튼(Run workflow)은 워크플로 파일이 기본 브랜치 `main`에 들어간 뒤에 보입니다. 그 전에는 PR과 push에서만 실행됩니다.
- Gradle 캐시는 MIT 라이선스인 `cache-provider: basic`을 씁니다. 캐시는 `develop`·`main`에서만 저장하고, PR은 읽기만 합니다.
- Gradle은 Maven Central보다 Google Cloud Storage에 있는 Maven Central 미러(`maven-central.storage-download.googleapis.com`)를 먼저 봅니다(`settings.gradle.kts`). GitHub 러너는 여러 사람이 IP를 같이 써서 Maven Central이 `429 Too Many Requests`로 막는 일이 잦고, 그러면 캐시가 없는 빌드가 Maven Central에만 있는 Hilt 플러그인을 받지 못해 실패했습니다. 미러에 없는 플러그인은 Gradle Plugin Portal에서, 나머지는 Maven Central에서 받습니다. Pleos SDK(`ai.pleos.*`)는 Pleos 저장소에서만 찾습니다.

### TMAP

TMAP 키가 없어도 모든 기능이 지금처럼 돌아갑니다. 키를 넣으면 두 앱이 장소 검색, 주소, 차 경로를 TMAP에서 먼저 받습니다. TMAP이 답하지 못하면 원래 쓰던 방법으로 넘어갑니다. 지도 그림은 앱 안 오프라인 지도(MapLibre)이고, TMAP 데이터는 그 위에 그립니다. TMAP 지도 SDK를 넣어 빌드하면 Pleos 앱의 지도 그림도 TMAP 지도로 바뀝니다(아래 [TMAP 지도 SDK](#tmap-지도-sdk)).

| 하는 일 | 키가 있을 때 | TMAP이 답하지 못할 때 |
|---|---|---|
| 장소 검색(Pleos 앱 D-03·D-05, Android Auto 휴대폰 화면) | TMAP POI 검색 8곳 | 앱 안 장소 색인 |
| 핀 자리 설명의 둘째 줄 | TMAP 역지오코딩 주소 | 앱 안 색인 문구 |
| Pleos 앱 경로선(D-05 출발 확인, D-06 주행) | TMAP 자동차 경로 | 차에서 픽업 위치까지 직선 |
| Pleos 앱 남은 거리와 시간 | TMAP 경로에서 남은 길이만큼 | Pleos 내비 requestTrip, 그다음 직선 어림 |
| Pleos 앱 회전 안내 카드(D-06) | 차 앞의 첫 TMAP 안내점 | 없음 |
| Android Auto 남은 거리와 시간 | TMAP 자동차 경로의 합계 | 서버 `GET /api/routes/car`, 그다음 직선 어림 |

"TMAP이 답하지 못할 때"는 결과 없음, 키 오류, 하루 몫 소진, 연결 실패, 3.5초 넘김을 모두 말합니다.

- **장소 검색:** 검색어가 두 글자 이상이면 TMAP POI 검색으로 8곳을 찾습니다. 검색 중심 둘레 10km 안에서 가까운 순서로 찾습니다. 둘레에 맞는 곳이 없으면 전국에서 정확도 순서로 한 번 더 찾습니다. 검색 중심은 Pleos 앱이 핀을 맞춘 자리, 고른 장소, 차 위치 순서로 잡고, Android Auto 앱은 마지막으로 받은 위치로 잡습니다. 한 글자 검색어는 앱 안 장소 색인으로 찾습니다. 목록의 주소는 도로명 주소이고, 도로명 주소가 없는 곳은 번지까지 적은 지번 주소(`서울 마포구 노고산동 31-10`)입니다. 그래서 같은 동의 장소도 주소로 가를 수 있습니다.
- **주소:** 핀 자리 설명의 제목("<장소> 앞", "<도로> 근처")은 앱 안 색인으로 만듭니다. 둘째 줄은 TMAP 역지오코딩 주소(도로명 주소와 건물 이름)로 바꿉니다. 색인이 둘레에서 아무것도 찾지 못하면 제목도 TMAP 주소로 씁니다. 핀 자리에 도로명 주소가 없으면 TMAP은 1km 안의 가까운 도로명 주소를 찾아 주고 그 거리(`mappingDistance`)를 적습니다. 그 거리가 30m를 넘으면 그 건물과 도로 이름은 쓰지 않고 핀 자리의 지번(`망원동 205-1`)으로 부릅니다. 먼 건물 이름을 보고 동승자가 엉뚱한 곳으로 가지 않게 하려는 것입니다.
- **Pleos 앱 경로:** 핀을 맞추면(D-04) 차 위치부터 그 자리까지 TMAP 자동차 경로(경로선과 안내점)를 묻고, 출발 확인 지도에 그 경로를 그립니다. Pleos requestTrip에도 같이 물어 두고, TMAP이 답하지 못하면 그 답을 씁니다. 출발한 뒤에도 Pleos 내비에 경로를 걸지 않습니다. 차 위치는 지금처럼 3초마다 Pleos 내비에 묻고, TMAP 경로는 2분에 한 번만 새로 묻습니다. 핀을 맞춘 뒤 2분이 넘어 출발해도 첫 진행부터 그때 받은 TMAP 경로로 남은 시간을 셈하고, 그 자리에서 바로 새로 묻습니다. 그래서 출발 직후 남은 시간이 Pleos 값으로 바뀌었다 돌아오지 않습니다. 차가 경로선에서 40m 넘게 30초 동안 떨어져 있으면 그 자리에서 길을 다시 찾습니다. 다시 찾기는 픽업 한 번에 5번까지입니다. 몫이 모자라 TMAP에 묻지 못한 다시 찾기는 세지 않습니다. 그 사이 남은 거리와 시간은 차를 경로선에 내려 남은 길이의 비율로 줄입니다. 회전 안내 카드는 차 앞의 첫 안내점을 보여 주고, 마지막으로 꺾은 뒤에는 픽업 위치까지 "직진"을 보여 줍니다.
- **Android Auto 남은 시간:** 픽업 위치까지 남은 거리와 시간을 TMAP에 먼저 묻습니다. 차 화면과 휴대폰 화면에 지도가 없어서 경로선 없이 합계만 받습니다. TMAP이 답하지 못하면 서버 `GET /api/routes/car`(8초)에, 그것도 안 되면 휴대폰의 직선 어림을 씁니다. 가는 길에는 TMAP이 답하는 동안 2분에 한 번 묻고, 그 사이에는 다가간 만큼 줄여서 씁니다. TMAP이 답하지 못해 서버가 답하는 동안은 키가 없을 때처럼 1분에 한 번 묻습니다.
- **아껴 씁니다.** 무료 요금제의 하루 몫은 키 하나를 모든 기기가 나눠 씁니다. 그래서 기기 한 대는 하루(한국 날짜)에 경로 300번, POI 검색 2,000번, 주소 2,000번까지만 부릅니다. 짧은 사이에 몰아서 부르는 것도 막습니다(경로는 30번까지). 401·403을 받으면 앱을 다시 켤 때까지, 429 QUOTA_EXCEEDED를 받으면 그 묶음(경로, 검색, 주소)을 한국 시각 자정까지 부르지 않습니다. 429 THROTTLED는 2초 쉽니다. 픽업 한 번에 경로는 핀을 옮겨 멈출 때마다 1번, 가는 길에 2분마다 1번, 목적지를 정했으면 탑승 뒤 1번을 씁니다. 경로는 차 위치를 약 50m, 핀을 약 5m 칸으로 묶고 경로 옵션(`searchOption`)까지 같을 때 60초 동안 기억한 답을 씁니다. 핀을 5m 넘게 옮기면 옛 핀에서 끝나는 경로선을 그리지 않도록 새로 묻습니다. 예전처럼 50m 칸으로 묶을 때보다 핀을 조금씩 옮기는 동안 경로를 더 물을 수 있습니다. 많아야 핀을 옮겨 멈춘 횟수만큼이고, 아래 몫과 남겨 두는 10번은 그대로입니다. 핀을 맞출 때와 탑승 뒤의 미리 보기는 경로 몫 30번 가운데 10번을 남겨 두고 씁니다. 핀을 여러 번 옮겨도 가는 길의 새로 묻기와 다시 찾기는 TMAP에 물을 수 있습니다.
- **오래 남기지 않습니다.** TMAP 약관은 받은 데이터를 저장한 뒤 24시간 넘게 쓰지 못하게 합니다. TMAP 답은 메모리에만 잠깐 기억합니다(경로 60초, 검색과 주소 10분, 200개까지). 로그에는 키와 좌표를 적지 않습니다. 디스크와 서버에 남는 TMAP 데이터는 아래와 같습니다.
  - 지난 픽업 기록(`pickup_history.json`, 두 앱): 핀 자리 설명은 TMAP 주소를 빼고 앱 안 색인 문구만 남깁니다. TMAP 검색으로 고른 장소(이름, 주소, 좌표)는 픽업을 마친 지 24시간이 지나면 기록을 읽을 때 지웁니다. 운전자가 맞춘 핀 좌표와 동승자는 남습니다.
  - Android Auto의 준비한 픽업(`prepared_pickup.json`): TMAP 검색으로 고른 장소는 저장한 지 24시간이 지나면 앱을 켤 때 지웁니다. 픽업 장소가 TMAP 장소면 준비한 픽업을 지우고, 목적지만 TMAP 장소면 목적지만 뺍니다. 앱이 켜진 채 24시간을 넘기면 다시 켤 때까지 남습니다.
  - Way 서버: 픽업을 만들 때 장소 이름(`placeName`)과 핀 자리 설명(`pickupTitle`, `pickupDetail`)을 보냅니다. 동승자 화면에 운전자와 같은 글자를 보여 주려고 TMAP 이름과 주소를 그대로 보냅니다. 이 저장소에서 빼기 전의 서버는 픽업을 메모리에만 두고, 새 픽업을 만들 때 12시간 지난 픽업을 지웠습니다. 옮긴 서버도 24시간 안에 지우는지 확인해야 합니다.
- **출처를 적습니다.** 화면에 TMAP 데이터가 보이면 지도 오른쪽 아래 지도 출처 옆에 TMAP 출처를 붙입니다. TMAP 경로선이나 그 경로로 셈한 길이 있으면 "경로 TMAP", TMAP 검색으로 고른 장소나 TMAP 주소로 지은 핀 자리 이름이 있으면 "장소 TMAP", 둘 다 있으면 "경로·장소 TMAP"입니다. 장소 검색, 핀 맞추기, 목적지, 출발 확인, 주행 화면이 보이는 데이터에 맞춰 고릅니다. TMAP 데이터가 없으면 지도 출처만 남습니다. TMAP 지도로 그릴 때는 OpenStreetMap 출처를 빼고, SDK가 오른쪽 아래에 그리는 TMAP 로고 위에 TMAP 데이터 출처만 붙입니다.
- **Android 휴대폰 화면:** 준비한 픽업과 진행 중인 픽업에 "TMAP으로 안내" 버튼이 있습니다. TMAP이 깔려 있으면 길안내 링크를 열고, 링크를 받는 앱이 없으면 TMAP만 열어 목적지를 직접 고르게 합니다. TMAP이 없으면 Play 스토어의 TMAP을 엽니다. 앱 키를 넣으면 공식 링크를 열고, 이 링크는 브라우저를 거쳐 TMAP으로 넘어갑니다. 그래서 키가 틀렸거나 상품을 사지 않았으면 브라우저에 403 오류가 남습니다. 차 화면에서는 TMAP을 직접 고를 수 없습니다. Android Auto는 `ACTION_NAVIGATE`를 운전자가 차에서 마지막에 쓴 내비 앱에 넘기므로, 차 화면에서 TMAP을 한 번 열어 두면 TMAP이 받습니다.
- **링크 두 가지:** 공식 링크 `https://apis.openapi.sk.com/tmap/app/routes`는 앱 키가 필요하고 브라우저를 거쳐 열립니다. 키가 없으면 `tmap://?rGoName=…&rGoX=<경도>&rGoY=<위도>`를 씁니다. 이 스킴은 공식 문서에 없고 블로그와 커뮤니티에 나오는 방식입니다. 주소는 `:data`의 `TmapLinks`가 만들고, iPhone 앱과 같은 글자를 만들도록 같은 예시로 시험합니다.

앱 키는 `local.properties`의 `tmap.appKey`에 넣습니다. `-Ptmap.appKey=…`나 환경 변수 `TMAP_APP_KEY`로도 줄 수 있고, 여럿 있으면 `-P`, 환경 변수, `local.properties` 순서로 씁니다. Pleos 앱과 Android Auto 앱이 같은 키를 `BuildConfig.TMAP_APP_KEY`로 받습니다. 키는 커밋하지 않습니다.

#### TMAP 지도 SDK

Pleos 앱(`:app`)의 지도 화면 여섯 개(홈, 장소 검색, 핀 맞추기, 출발 확인, 목적지, 주행)는 모두 `WayMap`으로 그립니다. TMAP 지도 SDK(TMap Vector Map SDK)를 넣고 앱 키를 주면 `WayMap`이 같은 내용(경로선과 남은 길, 정차 금지 구간, 핀, 카메라 이동, 핀 맞추기의 멈춘 가운데 읽기, 출처)을 TMAP 지도로 그립니다. Android Auto 앱은 지도가 없어서 바뀌지 않습니다.

SDK 파일은 저장소에 올리지 않습니다. 내려받은 zip에서 배포 조건을 찾지 못했기 때문입니다. 그래서 각자 받아서 넣습니다.

1. TMAP API 사이트(https://tmapapi.tmapmobility.com)의 Android Vector Map SDK에서 SDK zip을 내려받습니다. zip 안의 `lib/tmap-sdk-<판>.aar`와 `lib/vsm-tmap-sdk-<판>.aar`를 씁니다. 지금 코드는 3.8로 맞췄습니다.
2. 설치 스크립트로 aar 두 개만 `third_party/tmap/`에 옮깁니다. 스크립트는 zip을 풀지 않고 이름이 맞는 aar 두 개만 읽어서 `tmap-sdk.aar`, `vsm-tmap-sdk.aar`로 씁니다. 받은 zip의 sha256은 `third_party/tmap/SDK_VERSION`에 남깁니다. 이 폴더는 `.gitignore`에 있습니다.

   ```bash
   tools/tmap/install_map_sdk.sh ~/Downloads/sdk.zip
   ```

3. 평소처럼 빌드합니다. `settings.gradle.kts`가 aar 두 개를 보면 `:presentation:map-tmap`을 넣고 `:app`이 그 모듈에 기댑니다. SDK가 쓰는 FlatBuffers(`flatbuffers-java` 24.3.25)는 처음 한 번 Maven Central에서 받습니다.

   ```bash
   ./gradlew :presentation:map-tmap:assembleDebug :app:assembleDebug
   ```

SDK를 넣었어도 빼고 빌드하려면 `way.tmapMapSdk=false`를 줍니다. `-Pway.tmapMapSdk=false`, 환경 변수 `WAY_TMAP_MAP_SDK=false`, `local.properties`의 `way.tmapMapSdk=false` 순서로 봅니다. SDK가 없는 빌드(CI, SDK를 받지 않은 사람)는 `:presentation:map-tmap`을 아예 모르고, APK에 `libvsmsdk_jni.so`가 들어가지 않으며, 지금처럼 앱 안 지도만 그립니다.

어느 지도를 그리는지는 이렇게 정합니다. 앱을 켤 때 고른 것은 `adb logcat -s WayMap`에 `지도 엔진: TMAP (…)`처럼 남습니다.

| 경우 | 그리는 지도 |
|---|---|
| SDK를 넣지 않았거나 `way.tmapMapSdk=false` | 앱 안 지도 |
| SDK는 있고 앱 키가 비어 있음 | 앱 안 지도 |
| SDK와 앱 키가 있음 | TMAP 지도 |
| TMAP 지도가 키 인증에 실패함 | 그 화면부터 앱 안 지도 |
| TMAP 지도가 8초 안에 준비되지 않음(연결 실패 포함) | 그 화면부터 앱 안 지도 |
| TMAP 지도 뷰를 만들다 오류가 남(네이티브 라이브러리 등) | 그 화면부터 앱 안 지도 |

실행 중 실패는 앱을 다시 켤 때까지 기억합니다. 그래서 뒤의 화면은 TMAP 지도를 다시 만들지 않고 바로 앱 안 지도를 그립니다. SDK는 연결에 실패하면 아무것도 알리지 않아서 8초를 기다려 실패로 봅니다.

- **몫:** 무료 요금제의 지도 보기는 하루 100,000번입니다. TMAP 지도는 지도 화면에 들어갈 때마다 지도 뷰를 새로 만들고, 그때마다 SDK가 앱 키 인증을 한 번 합니다. 지도 보기를 이 단위로 세는지 타일 단위로 세는지는 SK open API에서 확인해야 합니다. 몫을 넘겨 인증이 실패하면 위 표처럼 앱 안 지도로 돌아갑니다.
- **바깥 연결:** SDK의 인증 주소(`apis.openapi.sk.com`)와 지도 설정, 타일 주소는 SDK 안에 박혀 있어서 `tmap.baseUrl`(흉내 서버)을 따르지 않습니다. 디버그 빌드에 아무 키나 넣어도 SDK를 넣은 빌드는 TMAP 인증 서버에 한 번 묻고, 실패하면 앱 안 지도로 돌아갑니다.
- **앱 안 지도와 다른 점:** TMAP 지도는 정수 레벨만 받아서 같은 화면이 앱 안 지도보다 많아야 약 1.4배 크거나 작게 보입니다. 카메라 여백(주행 화면의 왼쪽 판)은 지도 가운데를 옮겨서 맞춥니다. 정차 금지 띠는 굵기를 미터로 줄 수 없어 길 둘레의 면으로 그립니다. 회전과 기울이기는 끕니다.
- **차 위치가 없을 때:** 홈과 장소 검색(장소를 고르기 전)의 지도는 차 위치를 알아야 그립니다. 차 위치는 Pleos 내비에서만 받기 때문에, 휴대폰 에뮬레이터처럼 Pleos 내비가 없는 기기에서는 `adb emu geo fix`로 위치를 줘도 지도 자리가 빈 배경으로 남습니다. 두 화면은 위치를 알 때까지 3초마다 다시 묻습니다. 디버그 빌드에서 시연 주행(`DEMO_ROUTE`)을 걸면 몇 초 안에 그 출발 지점에 지도가 뜹니다. 휴대폰 에뮬레이터에는 `--user 10` 없이 보냅니다.
- **확인한 것:** 실제 키로 만든 빌드를 휴대폰 에뮬레이터(Pixel, arm64)에서 켜서 홈, 장소 검색, 핀 맞추기가 TMAP 지도로 그려지는 것을 봤습니다. 키 인증은 지도 뷰 하나에 한 번이고, 같은 화면에서 장소를 고르거나 지도를 옮겨도 뷰를 다시 만들지 않습니다. 가짜 키는 인증 실패(`Forbidden`)로, 네트워크를 끈 에뮬레이터는 8초 뒤에 앱 안 지도로 돌아갑니다. Pleos 에뮬레이터에서 여섯 화면의 축척, 선 굵기, 핀 자리, 로고 위치를 앱 안 지도와 견줘 보는 일은 남았습니다.

#### 키 없이 화면 확인

진짜 키 없이 TMAP 화면을 보려면 TMAP 흉내 서버 `tools/tmap/stub_server.py`를 씁니다. 디버그 빌드만 `tmap.baseUrl`을 보고, 릴리스 빌드는 늘 `https://apis.openapi.sk.com`을 부릅니다. 디버그 빌드는 `10.0.2.2`·`localhost`·`127.0.0.1`에 http로 붙을 수 있습니다(`src/debug/res/xml/network_security_config.xml`).

1. 흉내 서버를 띄웁니다. 파이썬 표준 라이브러리만 써서 따로 설치할 것이 없습니다.

   ```bash
   python3 tools/tmap/stub_server.py
   ```

2. 아무 글자나 키로 넣고 흉내 서버 주소로 디버그 빌드를 만들어 설치합니다. 에뮬레이터에서 PC는 `10.0.2.2`입니다.

   ```bash
   ./gradlew :app:assembleDebug -Ptmap.appKey=test-key -Ptmap.baseUrl=http://10.0.2.2:8090
   ```

   ```bash
   adb install -r app/build/outputs/apk/debug/app-debug.apk
   ```

3. 화면에서 확인합니다.
   - D-03에서 "신촌"을 찾으면 본보기 장소 3곳(신촌역[2호선] 등)이 나오고, 지도 오른쪽 아래에 "장소 TMAP"이 붙습니다. 다른 검색어는 검색 중심 둘레 10km 안에 만든 장소가 나오고, 세 곳 중 한 곳은 도로명 주소 없이 `서울 중구 스텁동 103-3`처럼 지번으로 나옵니다.
   - D-04에서 핀을 놓고 D-05 출발 확인으로 가면 지도에 직각으로 꺾는 경로선이 그려지고 "경로 TMAP"이 붙습니다. 흉내 서버가 차 위치와 핀 사이에 만든 길입니다.
   - 출발하면 D-06 오른쪽 위에 회전 안내 카드가 뜹니다. 에뮬레이터의 차 위치는 한곳에 고정돼 있어서 첫 안내에 머뭅니다.
   - 흉내 서버 창에는 요청마다 경로와 상태가 한 줄씩 찍힙니다. 키, 좌표, 검색어는 찍히지 않고 칸 이름만 찍힙니다. 앱 쪽 로그는 `adb logcat -s WayTmap`으로 봅니다.

4. 대안으로 넘어가는지도 봅니다. 흉내 서버를 끄면 장소 검색은 앱 안 색인으로, 경로는 Pleos requestTrip과 직선으로 돌아갑니다. `--quota 3`을 붙여 띄우면 세 번 답한 뒤 429 QUOTA_EXCEEDED를 줍니다. 그러면 앱은 그 묶음을 한국 시각 자정까지(앱을 다시 켤 때까지) 부르지 않습니다.

시연 주행(`DEMO_ROUTE`)을 걸면 그 길을 달리고 TMAP 경로는 묻지 않습니다. Android Auto 앱은 USB로 연결한 휴대폰에서 `adb reverse tcp:8090 tcp:8090` 뒤 `./gradlew :auto:assembleDebug -Ptmap.appKey=test-key -Ptmap.baseUrl=http://127.0.0.1:8090`으로 빌드합니다. 차 화면의 도착 예정이 흉내 서버가 준 합계로 바뀝니다.

흉내 서버는 출발지와 도착지 사이에 직각으로 꺾는 길을 만들고, 꺾는 곳마다 좌회전(12)·우회전(13)·직진(11), 끝에 도착(201) 안내점을 둡니다. 주소는 신촌역 둘레면 본보기, 그 밖이면 만든 '스텁로' 주소를 줍니다. 만든 주소 네 칸 중 한 칸은 `mappingDistance`가 150m를 넘는 먼 도로명 주소라서, 앱 안 색인이 이름을 짓지 못하는 자리에서는 핀 자리 이름이 `스텁동 57-3` 같은 지번으로 나옵니다. 장소 검색은 `searchtypCd`와 `radius`를 따릅니다. 반경 없이 찾으면 부산, 대구 같은 다른 도시에 흩어 둔 장소를 줍니다. 그래서 반경을 빠뜨린 요청이 흉내 서버에서도 드러납니다. appKey 헤더가 없으면 TMAP과 같은 401을 줍니다.

#### 응답 본보기와 사람이 해야 하는 일

시험이 읽는 TMAP 응답 본보기는 `data/tmap/src/test/resources/tmap/`에 있습니다. 지금은 대부분 공식 문서를 보고 쓴 것입니다(같은 폴더의 README). `TMAP_LIVE=1 TMAP_APP_KEY=<키> ./gradlew :data:tmap:test --tests '*TmapLiveTest' --rerun`을 돌리면 실제 TMAP에 경로 4번, 검색 4번, 주소 1번을 묻습니다. `TMAP_BASE_URL=http://127.0.0.1:8090`을 같이 주면 흉내 서버에 묻고, 흉내 서버에서만 도는 경우(먼 도로명 주소, 지번만 있는 장소 목록)도 같이 돕니다. 평소 `./gradlew test`와 CI에서는 건너뜁니다.

사람이 해야 하는 일:

1. SK open API(https://openapi.sk.com)에 가입하고 약관에 동의한 뒤 TMAP 상품(Free)을 구매해 앱 키를 받습니다.
2. 앱 키를 각자 `local.properties`에 넣습니다.
3. `TMAP_APP_KEY=<키> tools/tmap/record_fixtures.sh`로 응답 본보기를 실제 응답으로 바꿉니다. 경로 요청 본문은 지금 문서대로 JSON으로 보냅니다. 스크립트가 form만 된다고 알려 주면 `RouteBodyEncoding.DEFAULT`를 `FORM`으로 바꿉니다. 요청 모양이 틀리면 `adb logcat -s WayTmap`에 `TMAP 경로 400(1101)`처럼 코드가 남습니다.
   장소 검색 순서도 확인합니다. `TmapLiveTest`가 "스타벅스"를 반경 10km 거리순(R)과 반경을 준 정확도순(A)으로 찾아 결과와 가장 먼 곳까지의 거리를 찍습니다. 정확도순도 반경 안의 장소만 주고 더 맞는 곳을 먼저 주면 `PoiSearchOrder.DEFAULT`를 `ACCURACY`로 바꿉니다.
4. 실제 기기에서 확인합니다. Pleos 에뮬레이터에서 출발 확인의 TMAP 경로선과 주행 화면의 회전 안내 카드를 봅니다. TMAP이 깔린 Android 휴대폰에서 "TMAP으로 안내"가 길안내를 여는지, DHU나 차에서 TMAP을 한 번 연 뒤 WAY 출발이 TMAP으로 가는지 봅니다. 실제 키와 TMAP 앱이 있어야 해서 아직 확인하지 못했습니다.
5. 스토어에 내기 전에 SK open API 1:1 문의로 확인합니다. OpenStreetMap 지도 위에 TMAP 데이터를 그려도 되는지, 기기에 24시간까지 남기는 TMAP 장소와 서버로 보내는 TMAP 이름·주소가 약관에 맞는지, 상업적으로 써도 되는지입니다.

### 테스트

```bash
./gradlew :domain:test :data:test :data:tmap:test :data:phone:testDebugUnitTest :presentation:map:testDebugUnitTest :presentation:drive:testDebugUnitTest :app:testDebugUnitTest :auto:testDebugUnitTest
```

TMAP 지도 SDK를 넣었으면 `:presentation:map-tmap:testDebugUnitTest`로 TMAP 지도의 레벨, 카메라 여백, 정차 금지 띠 계산을 시험합니다. 엔진 고르기와 실패를 기억하는 시험은 SDK 없이도 `:presentation:map`에서 돕니다.

`:data:phone`과 `:auto` 시험은 Robolectric(Android 15, SDK 35)으로 JVM에서 돌고, 차 화면은 Car App Library `app-testing`으로 시험합니다. 시험용 호스트는 한 작업에 템플릿 5개라는 한도를 세지 않아서, `:auto` 시험의 `HostQuota`가 실제 호스트처럼 세어 홈부터 탑승·취소까지 5개를 넘지 않는지 봅니다.

## 데이터와 라이선스

- 지도: © OpenMapTiles © OpenStreetMap contributors (ODbL). 타일은 OpenFreeMap에서 한 번 받아 `tools/map/build_offline_map.py`로 만듭니다.
- 장소 색인: OpenStreetMap, `tools/map/build_places_index.py`
- 장소 검색, 주소, 차 경로와 회전 안내(TMAP 키가 있을 때): TMAP, SK open API. TMAP 데이터를 보이는 지도에는 "경로 TMAP", "장소 TMAP", "경로·장소 TMAP" 가운데 맞는 것을 적습니다.
- 정차 금지 구간(서버가 내려 줌): 국토교통부 전국 버스정류장 위치정보(공공데이터포털 15067528), 전국주정차금지(지정)구역표준데이터(공공데이터포털 15034542)와 그 도로의 OpenStreetMap 선
- 차 길과 걷는 길(서버가 내려 줌): FOSSGIS 공개 OSRM(`routing.openstreetmap.de`, OpenStreetMap)
- 글꼴: Pretendard (SIL Open Font License, `app/src/main/assets/licenses/Pretendard-OFL.txt`)
- 지도 그리기: MapLibre Native Android. TMAP 지도 SDK를 넣은 빌드는 TMAP 지도(SK open API, TMap Vector Map SDK)로 그리고, SDK가 그리는 TMAP 로고를 지도 출처로 둡니다. SDK 파일은 저장소에 넣지 않습니다.
