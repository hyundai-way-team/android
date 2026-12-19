# WAY

**도착하면 바로 타고 출발하는 1분 픽업 서비스.** way-point 팀이 만든 Pleos Connect용 차량 앱으로, 현대자동차그룹 차량용 앱 개발 공모전 출품작입니다.

운전자는 차 화면에서 동승자를 태울 자리를 도로의 어느 쪽 인도인지까지 정합니다. 동승자는 문자로 받은 링크 하나로 그 자리와 다가오는 차를 봅니다.

![WAY 소개: 도착하면 바로 타고 출발하는 1분 픽업 서비스. 1분 대기 타이머가 15초 남은 차 화면(D-09)과 핀이 정차 금지 구간에 걸려 경고가 뜬 핀 맞추기 화면(D-04)](docs/readme/hero.jpg)

## APK

- 파일: `way-point_way_release.apk` (release 빌드, 약 115MB)
- 위치: [GitHub Release v1.0](https://github.com/hyundai-way-team/front/releases/tag/v1.0) ([바로 받기](https://github.com/hyundai-way-team/front/releases/download/v1.0/way-point_way_release.apk))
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

- **인터넷:** 동승자 링크, 실시간 위치, 정차 금지 구간을 임시 서버에서 받습니다. 지도와 장소 검색은 앱 안에 있어서 인터넷 없이도 됩니다.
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
| 앱 안에 넣은 장소 색인으로 찾습니다. 인터넷 지도 API를 부르지 않습니다. | 지도를 움직여 핀을 정차할 자리에 맞춥니다. 버스정류장 둘레나 지정 주정차 금지구역에 걸리면 정차 금지 구간이라고 알려 줍니다. 정차 금지 구간은 핀 둘레 300m만 그립니다(홈 지도엔 그리지 않습니다). |

| D-05 픽업 후 목적지 | D-05 출발 확인 |
|---|---|
| ![목적지 검색과 지도 위 목적지 핀](docs/readme/d05-destination.jpg) | ![동승자, 픽업 위치, 도착 예정, 내 차, 목적지를 모은 확인 카드](docs/readme/d05-confirm.jpg) |
| 건너뛰어도 됩니다. 정해 두면 탑승한 뒤 그곳으로 안내합니다. | 동승자 번호는 가운데를 가립니다. 출발을 누르면 Way 주행 화면으로 넘어가고 동승자에게 문자가 갑니다. |

### 가는 길

![D-06 주행 화면: 남은 시간과 도착 예정 시각, 단계 목록, 픽업 위치까지 지도](docs/readme/d06-driving.jpg)

출발해도 Way 화면이 그대로 앞에 있습니다. Pleos 내비로는 탑승한 뒤에야 넘어갑니다. 왼쪽 위 카드의 앞 글자는 5초마다 '픽업 위치까지 N분'과 '도착 예정 시간'을 번갈아 보여 주고, 그 옆 남은 거리는 그대로 있습니다. 남은 길은 Pleos 내비에 화면 없이 계산만 맡겨 15초마다 새로 받고, 차 위치는 3초마다 묻습니다. 지도는 차를 카드 오른쪽 가운데에 두고, 카드의 남은 거리가 500m 이하가 되면 한 번 확대합니다. 정차 금지 구간은 픽업 위치 둘레 300m만 그립니다. 지도는 손으로 옮기거나 확대해 볼 수 있고, 손을 뗀 지 10초가 지나면 다시 차를 따라갑니다. 아래 네 단계는 일이 일어날 때마다 완료로 바뀝니다.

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
    participant S as Way 서버
    participant P as 동승자 (휴대폰 웹)
    D->>S: 픽업 만들기
    S-->>D: 참여 링크
    D->>P: 출발 문자 (운전자 번호로)
    P->>S: 링크 열기, 위치 공유
    N-->>D: 차 위치, 남은 거리와 시간 (화면 없이 계산만)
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

- **지도와 장소 검색은 앱 안에 둡니다.** 공모전에서 쓸 수 있는 Pleos SDK에 지도가 없어서 MapLibre에 오프라인 지도 파일(OpenStreetMap, `app/src/main/assets/map/way.pmtiles`)과 오프라인 장소 색인(`assets/places/way-places.dat`)을 넣었습니다. 실행 중 외부 지도 API를 부르지 않습니다. Pleos 내비게이션 SDK가 열리면 그쪽으로 옮길 계획입니다.
- **정차 금지 구간은 공공데이터로 판단합니다.** 국토교통부 전국 버스정류장 위치정보에서 수도권 74,726곳을 뽑아 정류장 둘레 10m를 금지 구간으로 봅니다. 지정 주정차 금지구역은 행정안전부 표준데이터(수도권 10,264곳)를 씁니다. 이 데이터엔 좌표가 없고 '○○약국 앞 ~ ○○사거리' 같은 글만 있어서, 서버가 그때그때 카카오 로컬 API로 두 끝을 찾고 그 사이를 OpenStreetMap 도로 선을 따라 잘라 냅니다. 카카오 정책에 따라 찾은 결과는 저장하지 않습니다. 서버가 구간을 내려 주고, 도착 예정 시각 기준의 판단은 앱이 합니다.
- **탑승은 도어 센서로 판정합니다.** Vehicle SDK로 앞 오른쪽 문이 열렸다 닫히는 것을 봅니다. 도어 정보를 쓸 수 없으면 화면 버튼이나 Gleo에게 "탑승 완료"라고 말해서 알립니다.
- **동승자 지도의 길은 공개 경로 서버로 찾습니다.** Pleos 내비는 남은 거리와 시간만 주고 경로 모양은 주지 않습니다. 그래서 서버가 차 위치(차 길, 파란 선)와 동승자 위치(걷는 길, 주황 선)에서 픽업 위치까지의 길을 무료 공개 OSRM(FOSSGIS `routing.openstreetmap.de`, OpenStreetMap)에 묻습니다. 좌표 두 점만 보내고, 차 길은 차가 길에서 40m 넘게 벗어날 때만 10초에 한 번까지 다시 묻습니다.
- **픽업까지는 Way 화면이 앞에 있습니다.** Pleos 내비는 경로를 걸면(requestRoute) 화면 앞으로 나와 다른 앱을 가립니다. 그래서 픽업 구간에는 경로를 걸지 않고, 화면 없는 길 계산(requestTrip)과 차 위치만 묻습니다. 탑승 뒤 5초가 지나거나 운전자가 버튼을 누르면 그때 목적지를 내비에 넘기고 내비가 앞으로 나옵니다. 픽업 구간에는 내비의 회전 안내가 없습니다.

## 구조

클린 아키텍처로 나눴습니다. 화면은 domain 의 UseCase 만 보고, 구현(서버·기기 연동)은 Hilt 가 주입합니다.

```
presentation ─▶ domain ◀─ data ◀─ data:device
      ▲                              ▲
      └────────────── app ───────────┘

                domain ◀─ data ◀─ data:phone ◀─ auto
```

아래 줄은 Android Auto 앱입니다. 화면 모듈 없이 `:auto`가 차 화면과 휴대폰 화면을 함께 갖고, `:data:phone`을 거쳐 같은 domain·data 를 씁니다(Hilt 대신 `AutoGraph`에서 손으로 묶음).

| 모듈 | 하는 일 |
|---|---|
| `:domain` | 순수 Kotlin. 기능별 `model`·`repository`·`usecase`, 바깥 장치 인터페이스(`gateway`: 내비, 도어, 문자, 시계), 픽업 규칙(`PickupRules`)과 픽업 진행(`PickupCoordinator`), 결과 타입 `ApiState` |
| `:data` | 순수 Kotlin. Retrofit `WayApi`, `request`·`response`·`mapper`, 원격·로컬 데이터 소스(동승자 상태 WebSocket, 지난 픽업 파일, 오프라인 장소 색인), 저장소 구현, 서버 없이 쓰는 `fake` |
| `:data:device` | Android. Pleos SDK 연동(내비 `PleosNavigator`, 도어 `PleosBoardingSensor`, 문자 `PleosMessenger`), 기기 연락처, 내 차 정보 |
| `:data:phone` | Android. Pleos 없는 휴대폰용 구현. 휴대폰 위치로 픽업을 따라가는 `PhoneNavigator`(길 안내는 운전자가 고른 내비 앱에 넘김), 버튼으로만 받는 탑승 `ManualBoardingSensor`, 문구를 채운 문자 앱을 여는 `PhoneMessenger`, 내 차 정보 |
| `:presentation:component` | 테마, 공용 컴포넌트, `BaseViewModel<UiState, UiEvent>` |
| `:presentation:map` | MapLibre 오프라인 지도(`WayMap`)와 마커 |
| `:presentation:home` · `:plan` · `:drive` | 화면별 `ViewModel`·`Route`·`Screen`. 홈(D-01), 출발 전(D-02~D-05), 주행·대기·탑승(D-06~D-11) |
| `:presentation` | 화면 이동(Navigation3) |
| `:app` | `Application`, `MainActivity`, Hilt 모듈(`di`), 포그라운드 서비스와 음성 안내, Gleo |
| `:auto` | Android Auto 앱. 차 화면(`car`, Car App Library 템플릿), 픽업을 준비하는 휴대폰 화면(`phone`), 위치 포그라운드 서비스와 음성 안내. `:domain`·`:data`·`:data:phone`을 Hilt 없이 `AutoGraph`에서 묶습니다 |
| `:server` | Ktor 임시 서버. 픽업 세션과 참여 링크, 차와 동승자 웹을 잇는 WebSocket, 동승자 웹(`/p/{token}`), 정차 금지 구간 API |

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
| `SERVER_URL` | Way 서버 주소. 지금은 임시 서버 `https://way.posktop.duckdns.org`, 로컬 서버는 `http://10.0.2.2:8080`, `null`이면 앱 안 가짜 서버(`FakeWayApi`) |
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

차례대로 출발, 정차, 탑승, 픽업 지우기입니다. 에뮬레이터의 차 위치는 한곳에 고정돼 있어서, 주행 장면은 `DEMO_ROUTE`로 실제 차도 경로(`위도,경도;…`)를 빠르게 달리게 해 봅니다. 쓰는 법은 `app/src/debug/java/com/kscho/way/debug/DebugPickupReceiver.kt` 주석에 있습니다. 실제 도어로 시험하려면 에뮬레이터 Virtual Console(`adb forward tcp:8088 tcp:8088` 뒤 http://127.0.0.1:8088)에서 앞 오른쪽 문을 열었다 닫습니다.

### Android Auto

`:auto`는 Pleos 차가 아닌 일반 차에서 Android Auto로 쓰는 앱입니다. 휴대폰에 설치하고, 차(또는 DHU)에 연결하면 차 화면에 WAY가 뜹니다.

```bash
./gradlew :auto:assembleDebug
```

```bash
adb install -r auto/build/outputs/apk/debug/auto-debug.apk
```

서버 주소와 시연 모드는 `local.properties`의 `way.serverUrl`·`way.demo`나 `-Pway.serverUrl=…`·`-Pway.demo=true`로 바꿉니다. 기본은 임시 서버 `https://way.posktop.duckdns.org`입니다. 디버그 빌드는 `10.0.2.2`·`127.0.0.1`의 http 서버도 받으므로, 에뮬레이터에서는 `-Pway.serverUrl=http://10.0.2.2:8080`으로 로컬 서버에 붙습니다. DHU 시험은 실제 휴대폰에서 돌아 `10.0.2.2`가 닿지 않으니, 기본 임시 서버를 쓰거나 `adb reverse tcp:8080 tcp:8080` 뒤 `http://127.0.0.1:8080`을 씁니다. `way.demo=true`면 앱 안 가짜 서버와 20배속 모의 주행으로 움직이고, 차 화면 첫 줄에 시연용 픽업이 나옵니다.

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

### 서버

```bash
./gradlew :server:installDist
```

```bash
WAY_MAP_DIR=app/src/main/assets/map server/build/install/server/bin/server
```

`WAY_MAP_DIR`는 동승자 웹이 앱과 같은 오프라인 지도를 쓰게 합니다. 서버는 8080 포트로 뜨며, 앱의 `SERVER_URL`을 `http://10.0.2.2:8080`으로 바꾸면 에뮬레이터 앱이 붙습니다. 동승자 웹 주소 끝에 `?demo`를 붙이면 휴대폰 없이 가상 위치로 걸어오는 동승자를 흉내 냅니다. 운영에서는 `WAY_DEV_ROUTES=0`으로 개발용 경로를 끕니다. 임시 서버에 손으로 올리는 방법은 [deploy/lightsail/README.md](deploy/lightsail/README.md)에, GitHub Actions로 올리는 방법은 아래 「CI/CD」에 있습니다.

### CI/CD

GitHub Actions 워크플로는 `.github/workflows`에 있습니다. `develop`·`main`으로 가는 PR과 두 브랜치에 push할 때 실행되고, Actions 탭에서 손으로도 실행할 수 있습니다.

| 워크플로 | 하는 일 |
|---|---|
| `android.yml` | `./gradlew test assembleDebug`. 서버를 포함한 모든 모듈의 단위 테스트를 하고 디버그 APK를 만듭니다. 모듈 이름을 적지 않아서 새 모듈도 함께 실행됩니다. APK는 실행 결과의 Artifacts(`debug-apks`)에 14일 남습니다. iOS·문서·배포·`tools`·`apk` 파일만 바뀌면 실행되지 않습니다 |
| `server.yml` | `./gradlew :domain:test :data:test :server:test :server:installDist`. 서버와 서버가 쓰는 domain·data를 테스트하고 서버 실행 파일을 만들어 봅니다. `main`에서는 이어서 Lightsail에 배포할 수 있습니다(아래). 서버·domain·data·지도·배포 파일, 서버 시험이 읽는 iOS 동승자 화면 본보기나 Gradle 설정이 바뀔 때만 실행되고, `deploy/lightsail`의 문서만 바뀌면 실행되지 않습니다 |

배포는 `server.yml`이 테스트를 통과한 뒤 `deploy/lightsail/deploy.sh`로 합니다. 다음 두 경우에만 배포합니다.

- `main`에 push되었고 저장소 변수 `WAY_CD_ENABLED`가 `true`일 때
- `main`에서 손으로 실행(Run workflow)하면서 `deploy`를 체크했을 때. 이때는 `WAY_CD_ENABLED`를 보지 않습니다

배포는 `production` 환경을 거칩니다. 저장소 Settings > Environments에서 `production`을 만들고 아래 값을 넣습니다.

| 이름 | 종류 | 값 |
|---|---|---|
| `LIGHTSAIL_SSH_KEY` | Secret | Lightsail SSH 키(`.pem`) 파일 내용 전체 |
| `LIGHTSAIL_HOST` | Secret | 서버 주소 `13.124.198.66`. `@`가 없으면 `ubuntu@`를 붙입니다 |
| `LIGHTSAIL_KNOWN_HOSTS` | Secret | `ssh-keyscan -t ed25519 13.124.198.66` 출력. 맥의 `~/.ssh/known_hosts`에 있는 키와 같은지 보고 넣습니다. 이 키가 아닌 서버에는 붙지 않습니다 |
| `WAY_DOMAIN` | Variable | `way.posktop.duckdns.org` |

push 배포는 이 순서로 켭니다.

1. 맥에서 `deploy.sh`를 한 번 실행해 `https://<WAY_DOMAIN>/api/health`가 열리는지 확인합니다.
2. `main`에서 Run workflow를 누르고 `deploy`를 체크해 Actions에서도 배포되는지 봅니다.
3. 저장소 Settings > Secrets and variables > Actions > Variables에 `WAY_CD_ENABLED`를 `true`로 넣습니다. `production` 환경이 아니라 저장소에 넣어야 합니다. 배포 job을 실행할지는 환경에 들어가기 전에 정하기 때문입니다.

- 같은 환경에 Required reviewers와 Deployment branches(`main`)를 걸어 두면 배포 전에 승인을 받고, `main`이 아닌 브랜치는 배포하지 못합니다.
- 손으로 실행하는 버튼(Run workflow)은 워크플로 파일이 기본 브랜치 `main`에 들어간 뒤에 보입니다. 그 전에는 PR과 push에서만 실행됩니다.
- Lightsail 방화벽이 22번 포트를 특정 IP에만 열어 두었다면 GitHub 러너가 붙지 못합니다.
- 배포하면 `way-server` 컨테이너가 새로 뜹니다. 서버는 픽업을 메모리에만 두어서, 그때 진행 중이던 픽업은 사라집니다.
- Gradle 캐시는 MIT 라이선스인 `cache-provider: basic`을 씁니다. 캐시는 `develop`·`main`의 `android.yml`만 저장하고, PR과 `server.yml`은 읽기만 합니다.
- Gradle은 Maven Central보다 Google Cloud Storage에 있는 Maven Central 미러(`maven-central.storage-download.googleapis.com`)를 먼저 봅니다(`settings.gradle.kts`). GitHub 러너는 여러 사람이 IP를 같이 써서 Maven Central이 `429 Too Many Requests`로 막는 일이 잦고, 그러면 캐시가 없는 빌드가 Maven Central에만 있는 Hilt 플러그인을 받지 못해 실패했습니다. 미러에 없는 플러그인은 Gradle Plugin Portal에서, 나머지는 Maven Central에서 받습니다. Pleos SDK(`ai.pleos.*`)는 Pleos 저장소에서만 찾습니다.

### TMAP

TMAP 키가 없어도 모든 기능이 돌아갑니다. 남은 시간은 서버가 공개 OSRM이나 직선 어림으로 계산하고, TMAP 링크는 키 없이 여는 스킴을 씁니다.

- **남은 시간은 서버가 계산합니다.** Android Auto와 iPhone 앱은 픽업 위치까지 남은 거리와 시간을 서버 `GET /api/routes/car`에 60초마다 묻고, 그 사이에는 다가간 만큼 줄여서 씁니다. 서버는 `TMAP_APP_KEY`가 있으면 TMAP 자동차 경로로 답하고, 키가 없거나 실패하면 공개 OSRM으로, 그것도 안 되면 직선거리의 1.3배를 초속 7m로 달린다고 어림합니다. 응답의 `source`(`tmap`, `osrm`, `estimate`)로 어느 쪽이 답했는지 알 수 있습니다. 휴대폰이 서버에 닿지 않거나 8초 넘게 기다리면 휴대폰이 직선 어림을 씁니다.
- **무료량은 서버 한곳에서 지킵니다.** TMAP Free 요금제는 자동차 경로가 하루 1,000건입니다. 서버는 한국 날짜로 하루 900건(`TMAP_DAILY_LIMIT`)까지만 TMAP에 묻고, 429를 받으면 그날은 묻지 않습니다. 하루 몫은 하루 동안 고르게 다시 차서 한꺼번에는 60번까지만 씁니다. 그래서 한 사람이 몇 분 만에 하루 몫을 다 쓰지 못합니다. 같은 물음(약 50m 칸)은 60초 동안 기억하고, 접속 IP 하나가 1분에 10번 넘게 물으면 기억한 답이나 직선 어림만 줍니다. 한국 밖 좌표는 TMAP과 OSRM에 묻지 않고, 공개 OSRM은 이 경로 전체에서 1분에 60번까지만 부릅니다. 키는 서버에만 두고 로그에는 켜졌는지만 남깁니다.
- **Android 휴대폰 화면:** 준비한 픽업과 진행 중인 픽업에 "TMAP으로 안내" 버튼이 있습니다. TMAP이 깔려 있으면 길안내 링크를 열고, 링크를 받는 앱이 없으면 TMAP만 열어 목적지를 직접 고르게 합니다. TMAP이 없으면 Play 스토어의 TMAP을 엽니다. 앱 키를 넣으면 공식 링크를 열고, 이 링크는 브라우저를 거쳐 TMAP으로 넘어갑니다. 그래서 키가 틀렸거나 상품을 사지 않았으면 브라우저에 403 오류가 남습니다. 차 화면에서는 TMAP을 직접 고를 수 없습니다. Android Auto는 `ACTION_NAVIGATE`를 운전자가 차에서 마지막에 쓴 내비 앱에 넘기므로, 차 화면에서 TMAP을 한 번 열어 두면 TMAP이 받습니다.
- **iPhone · CarPlay:** 휴대폰 화면의 "길 안내"에서 TMAP과 지도(Apple 지도)를 고릅니다. 처음에는 지도입니다. TMAP을 골랐고 TMAP이 깔려 있으면 CarPlay에서 출발할 때 TMAP 스킴을 차 화면에 엽니다. 없으면 Apple 지도로 엽니다.
- **링크 두 가지:** 공식 링크 `https://apis.openapi.sk.com/tmap/app/routes`는 앱 키가 필요하고 브라우저를 거쳐 열려서 휴대폰 화면에서만 씁니다. 키가 없거나 CarPlay에서는 `tmap://?rGoName=…&rGoX=<경도>&rGoY=<위도>`를 씁니다. 이 스킴은 공식 문서에 없고 블로그와 커뮤니티에 나오는 방식입니다. 주소는 `:data`와 WayKit의 `TmapLinks`가 만들고, 두 쪽이 같은 글자를 만드는지 시험합니다.

키는 커밋하지 않습니다.

| 어디 | 넣는 곳 |
|---|---|
| 서버 | 환경 변수 `TMAP_APP_KEY`. Lightsail은 `~/way/tmap.env`([deploy/lightsail/README.md](deploy/lightsail/README.md)) |
| Android `:auto` | `local.properties`의 `tmap.appKey`. `BuildConfig.TMAP_APP_KEY`로 들어갑니다 |
| iPhone | `ios/Config/Secrets.example.xcconfig`를 같은 폴더에 `Secrets.xcconfig`로 복사하고 `TMAP_APP_KEY`를 채웁니다 |

서버 시험은 TMAP 대신 이 컴퓨터 안의 작은 HTTP 서버와 응답 본보기(`server/src/test/resources/tmap`)로 돌아서 키가 필요 없습니다.

사람이 해야 하는 일:

1. SK open API(https://openapi.sk.com)에 가입하고 약관에 동의한 뒤 TMAP 상품(Free)을 구매해 앱 키를 받습니다. 서버용과 앱용 키를 따로 받는 것이 좋습니다.
2. 서버 키는 Lightsail `tmap.env`에, 앱 키는 각자 `local.properties`와 `Secrets.xcconfig`에 넣습니다.
3. 약관에서 경로 응답을 잠깐 저장해도 되는지(서버가 60초 기억합니다) 확인합니다.
4. 실제 기기에서 확인합니다. TMAP이 깔린 Android 휴대폰에서 "TMAP으로 안내"가 길안내를 여는지, DHU나 차에서 TMAP을 한 번 연 뒤 WAY 출발이 TMAP으로 가는지, iPhone과 CarPlay에서 `tmap://` 스킴이 TMAP 길안내를 여는지 봅니다. 셋 다 TMAP 앱이 있어야 해서 아직 확인하지 못했습니다.

### App Clip · 웹 푸시

동승자는 여전히 아무것도 깔지 않습니다. 링크를 연 휴대폰에 따라 알림을 받는 길을 하나씩 더했습니다.

- **Android 웹 푸시:** 동승자 웹의 대기 화면과 곧 도착 화면에 "도착 알림 받기" 버튼이 있습니다. 누르고 알림을 허용하면 차가 곧 도착할 때, 도착했을 때, 도착 예정 시간이 바뀌었을 때 브라우저를 닫아 두어도 알림이 옵니다. 서버가 JDK만으로 RFC 8291(aes128gcm) 암호화와 VAPID(RFC 8292) 서명을 해서 푸시 서비스에 보냅니다. 같은 소식은 픽업 상태가 실제로 바뀐 순간 한 번만 보냅니다. 구독은 서버 메모리에 링크마다 3개까지 두고, 타거나 픽업이 끝나거나 12시간 정리 때, 또는 푸시 서비스가 404·410으로 답하면 지웁니다. 구독 주소는 알려진 푸시 서비스(FCM, Mozilla, Windows, Apple)만 받습니다. 링크 토큰은 푸시 서비스가 읽을 수 있는 `Topic` 머리글에 넣지 않고 `status`로 고정합니다. 키가 없으면 버튼을 숨깁니다. iPhone Safari는 홈 화면에 추가한 웹 앱만 웹 푸시를 받아서, iPhone 동승자에게는 App Clip을 씁니다.
- **iPhone App Clip(`WayClip`):** 링크를 누르면 설치 없이 동승자 화면(지도, 남은 거리와 시간, 차량, 픽업 위치, 대기 타이머)이 뜹니다. App Clip은 뒤에서 일할 수 없어서 화면이 앞에 있을 때만 실시간 연결을 열고, 곧 도착이나 도착으로 바뀌는 순간 지역 알림을 띄웁니다. Info.plist의 `NSAppClipRequestEphemeralUserNotification` 덕분에 8시간 동안은 묻지 않고 알림을 받습니다. 열면 운전자 화면에 "링크 확인"이 뜨고(`POST /api/p/{token}/open`), 알림이나 앱 전환기로 다시 열면 주소 없이 뜨므로 마지막 링크를 12시간 기억합니다. 앱을 깔면 링크가 App Clip 대신 앱으로 오기 때문에 WAY 앱도 같은 화면을 시트로 엽니다(App Review 2.5.16). 화면과 서버 연결은 WayKit `WayPassenger`·`WayPassengerUI`에 있고 App Clip과 앱이 함께 씁니다. 동승자 화면 상태 JSON 본보기(`ios/WayKit/Tests/WayPassengerTests/Fixtures`)는 서버 시험이 서버 응답과 같은지 보고, Swift 시험이 같은 파일을 읽습니다.
- **iPhone 백그라운드 알림(APNs):** App Clip은 열릴 때마다 APNs 기기 토큰을 받아 `POST /api/p/{token}/apns`로 서버에 등록합니다. 서버는 곧 도착, 도착, 도착 예정 시간 변경 때 웹 푸시와 같은 문구를 APNs로도 보내서, App Clip이 뒤에 있거나 꺼져 있어도 알림이 뜹니다. 서버가 JDK만으로 `.p8` 키의 ES256 토큰을 만들어 HTTP/2로 보내고, 토큰은 50분 동안 다시 씁니다. APNs 본문은 Apple이 읽을 수 있어서 링크와 이름은 넣지 않습니다. 알림을 누르면 App Clip이 기억해 둔 링크를 엽니다. 기기 토큰은 웹 푸시 구독처럼 서버 메모리에 링크마다 3개까지 두고, 타거나 픽업이 끝나거나 APNs가 410, `BadDeviceToken`, `DeviceTokenNotForTopic`으로 답하면 지웁니다. 뒤의 둘은 `WAY_APNS_TOPIC`이나 빌드 환경이 틀려도 오는 답이라 로그에 남깁니다. 등록이 네트워크 문제로 실패하면 2초, 5초, 10초, 30초 간격으로 다시 보냅니다. 서버를 다시 켜면 토큰이 없어지지만 App Clip을 다시 열 때 또 등록합니다. 화면이 앞에 있을 때는 같은 소식의 지역 알림과 원격 알림 중 먼저 온 것 하나만 보여 줍니다. Xcode로 개발 서명한 빌드와 시뮬레이터는 sandbox로, TestFlight, App Store, Ad Hoc 빌드는 운영 APNs로 보냅니다. App Clip이 서명 프로파일의 `aps-environment`를 읽어 등록할 때 알려 줍니다. 키가 없으면 App Clip은 화면이 앞에 있을 때만 알림을 띄웁니다. WAY 앱이 깔린 휴대폰은 링크가 앱으로 열리는데, 앱은 아직 토큰을 등록하지 않습니다.
- **연결 파일과 배너:** 서버의 `GET /.well-known/apple-app-site-association`이 App Clip(`appclips`)과 앱의 `/p/*` 유니버설 링크(`applinks`)를 알립니다. 값이 없으면 404입니다. App Store 번호나 App Clip 번들 ID가 있으면 동승자 페이지에 Smart App Banner(`apple-itunes-app`, `app-clip-display=card`)와 링크 미리보기 그림(`og:image`, `/web/icons/og-way.png`)을 함께 넣습니다. 메시지 앱은 이 두 태그를 보고 링크를 App Clip 카드로 보여 줍니다. 그림 주소는 `WAY_PUBLIC_URL`로 만듭니다.

| 서버 환경 변수 | 뜻 |
|---|---|
| `WAY_VAPID_PUBLIC_KEY` · `WAY_VAPID_PRIVATE_KEY` | 웹 푸시 키 쌍(base64url). `./gradlew :server:run --args=vapid-keys`가 새로 만들어 세 줄로 찍습니다. 한 번 정하면 바꾸지 않습니다(바꾸면 받은 구독이 모두 끊깁니다) |
| `WAY_VAPID_SUBJECT` | 푸시 서비스가 연락할 곳. `mailto:` 또는 `https://`로 시작합니다. 세 값이 모두 없으면 웹 푸시를 끄고, 하나라도 빠지거나 틀리면 이유를 로그에 남기고 끕니다 |
| `WAY_APNS_TEAM_ID` · `WAY_APNS_KEY_ID` | 유료 Apple Developer Program 팀 ID와 APNs 키 ID. 둘 다 대문자·숫자 10자리입니다 |
| `WAY_APNS_PRIVATE_KEY` | APNs 키 파일(`AuthKey_<키 ID>.p8`) 내용. 셸 환경 변수로 줄 때는 PEM 그대로(`"$(cat AuthKey_….p8)"`) 넣어도 됩니다. `apns.env` 같은 env 파일에는 여러 줄을 넣을 수 없어서 가운데 base64를 한 줄로 이어 넣습니다. 세 값이 모두 없으면 APNs를 끄고, 하나라도 빠지거나 틀리면 이유를 로그에 남기고 끕니다 |
| `WAY_APNS_TOPIC` | 알림을 받을 번들 ID. 없으면 `com.kscho.way.ios.Clip` |
| `WAY_APPLE_APPCLIP_IDS` | `<팀 ID>.com.kscho.way.ios.Clip`. 쉼표로 여럿 |
| `WAY_APPLE_APP_IDS` | `<팀 ID>.com.kscho.way.ios`. 쉼표로 여럿 |
| `WAY_APPLE_APP_STORE_ID` · `WAY_APPLE_APPCLIP_BUNDLE_ID` | Smart App Banner의 `app-id`(숫자)와 `app-clip-bundle-id` |

Lightsail에서는 `~/way/push.env`, `~/way/apple.env`, `~/way/apns.env`에 넣습니다([deploy/lightsail/README.md](deploy/lightsail/README.md)). App Clip과 앱이 여는 도메인은 `ios/Config/Way.xcconfig`의 `WAY_LINK_DOMAIN`입니다.

로컬에서 해 보기:

1. **데스크톱 Chrome:** `./gradlew :server:run --args=vapid-keys`가 찍은 세 줄을 환경 변수로 넣고 `./gradlew :server:run`으로 띄웁니다. 앱이나 `POST /api/pickups`로 픽업을 만들고 `http://localhost:8080/p/<토큰>`을 엽니다. localhost는 https가 아니어도 서비스 워커와 푸시를 씁니다. "도착 알림 받기"를 누르고 허용한 뒤 `POST /api/pickups/<픽업 ID>/notifications`에 `{"type":"ARRIVING_SOON","arrivalAtEpochMillis":…}`를 보내면 알림이 옵니다.
2. **Android 에뮬레이터:** Google Play가 든 시스템 이미지를 씁니다(Chrome과 FCM이 있어야 합니다). `adb reverse tcp:8080 tcp:8080`을 한 뒤 에뮬레이터 Chrome에서 `http://localhost:8080/p/<토큰>`을 엽니다. `10.0.2.2`는 보안 출처가 아니라서 버튼이 숨습니다.
3. **iPhone 시뮬레이터:** `WayClip` 스킴의 Run > Arguments > Environment Variables에 꺼 둔 `_XCAppClipURL`을 켜고 값을 `http://localhost:8080/p/<토큰>`으로 바꿔 iPhone 17에서 실행합니다. Xcode 없이 띄우려면:
   ```bash
   xcodebuild -project ios/Way.xcodeproj -scheme WayClip -destination 'platform=iOS Simulator,name=iPhone 17' -derivedDataPath /tmp/way-clip build
   xcrun simctl install booted /tmp/way-clip/Build/Products/Debug-iphonesimulator/WayClip.app
   SIMCTL_CHILD__XCAppClipURL=http://localhost:8080/p/<토큰> xcrun simctl launch booted com.kscho.way.ios.Clip
   ```
   `simctl`은 이 값을 링크로 넘기지 않고 환경 변수로만 넘겨서, 디버그 빌드의 App Clip이 직접 읽습니다. 이렇게 설치한 App Clip은 8시간 알림을 받지 못해 알림 허용을 묻습니다.
4. **iPhone 시뮬레이터 APNs:** Apple 실리콘 맥의 시뮬레이터도 실제 기기 토큰을 받습니다. 유료 팀 키가 없으면 임시 키로 서버를 띄웁니다. 등록은 되고(`POST /api/p/<토큰>/apns → 204`), 실제로 보내면 Apple이 `403 InvalidProviderToken`으로 거절합니다(키가 없으면 등록이 404):
   ```bash
   WAY_APNS_TEAM_ID=ABCDE12345 WAY_APNS_KEY_ID=KEY1234567 WAY_APNS_PRIVATE_KEY="$(openssl genpkey -algorithm EC -pkeyopt ec_paramgen_curve:P-256)" ./gradlew :server:run
   ```
   3번처럼 App Clip을 띄우면 토큰을 등록합니다. 알림이 뜨는 모습은 서버가 보내는 것과 같은 본문을 `simctl push`로 넣어 봅니다. App Clip을 홈으로 내리거나 종료한 뒤에도 뜹니다:
   ```bash
   printf '%s' '{"aps":{"alert":{"title":"차량이 픽업 위치에 도착했어요","body":"1분 30초 안에 탑승해 주세요."},"sound":"default","thread-id":"way-pickup"},"kind":"ARRIVED"}' > /tmp/way-arrived.json
   xcrun simctl push booted com.kscho.way.ios.Clip /tmp/way-arrived.json
   ```

이 컴퓨터에서 확인한 것: 서버 시험(웹 푸시 암호화는 RFC 8291 예시와 바이트까지 같고, 가짜 푸시 서비스로 보낸 알림을 풀어 봅니다), 데스크톱 Chrome(헤드리스)에서 "도착 알림 받기"를 눌러 FCM 구독을 서버에 등록한 것, 시뮬레이터 App Clip이 링크로 열려 "링크 확인"을 보내고 곧 도착 → 도착 타이머 → 탑승 완료로 실시간으로 바뀌는 것. APNs는 서버 시험(가짜 APNs로 경로, 머리글, 본문, 실패 처리), JDK 17이 Apple sandbox와 HTTP/2로 연결되는 것(임시 키라 `403 InvalidProviderToken`), 시뮬레이터 App Clip이 기기 토큰을 받아 서버에 등록하는 것, `simctl push`로 넣은 알림이 App Clip이 앞에 있을 때와 뒤에 있을 때와 종료됐을 때 뜨고 누르면 마지막 링크로 열리는 것까지 확인했습니다. 실제 키로 Apple을 거쳐 기기에 가는 것과 실제 기기는 확인하지 못했습니다.

사람이 해야 하는 일:

1. **Apple Developer Program(유료) 팀:** 팀 ID와 `com.kscho.way.ios`, `com.kscho.way.ios.Clip` App ID, Associated Domains와 On Demand Install Capable 기능. App Clip App ID에는 Push Notifications도 켭니다. 무료 계정은 App Clip을 기기용으로 서명할 수 없습니다.
2. **팀이 생긴 뒤 Xcode에서:** 두 타깃에 팀을 고르고, `CODE_SIGN_ENTITLEMENTS[sdk=iphonesimulator*]` 조건을 기기 빌드에도 적용합니다(`Way`는 CarPlay 승인 전이면 CarPlay 키를 뺀 파일로). 그리고 `Way` 타깃 Build Phases에 "Embed App Clips"(WayClip.app)를 더합니다. `WayClip.entitlements`의 `aps-environment`는 `development`이고, TestFlight나 App Store로 내보낼 때 Xcode가 `production`으로 바꿉니다. 지금은 무료 계정으로도 `Way`를 기기에 빌드할 수 있게 App Clip을 앱에 넣지 않았고, 권한(entitlement)도 시뮬레이터 빌드에만 붙습니다.
3. **서버:** VAPID 키를 `push.env`에, App ID를 `apple.env`에 넣습니다. 도메인이 리다이렉트 없이 https로 연결 파일을 줘야 합니다. 도메인은 App Clip 권한, 연결 파일, App Store Connect에 함께 들어가서 바꾸면 새 빌드와 심사가 필요합니다. 임시 도메인(`way.posktop.duckdns.org`)을 계속 쓸지 첫 업로드 전에 정합니다.
4. **APNs 키:** Certificates, Identifiers & Profiles > Keys에서 Apple Push Notifications service(APNs)를 켠 키를 만들고 `.p8`을 내려받습니다(한 번만 받을 수 있습니다). 환경을 고르게 되어 있으면 Sandbox & Production을 고릅니다. 서버는 키 하나로 두 환경에 보냅니다. 팀 ID, 키 ID, 키 내용을 서버 `apns.env`에 넣습니다([deploy/lightsail/README.md](deploy/lightsail/README.md)).
5. **실제 기기:** Android 휴대폰 Chrome에서 실제 도메인으로 알림 받기를 해 봅니다. iPhone(iOS 17 이상, 개발자 모드)에는 개발 서명한 App Clip을 한 번 실행해 두고, 설정 > 개발자 > Local Experiences에 `https://way.posktop.duckdns.org/p/`를 등록한 뒤 실제 픽업 링크의 QR 코드로 엽니다. 메시지 앱의 App Clip 카드와 Safari 배너는 App Store에 낸 뒤에야 뜹니다.
6. **App Store Connect:** 앱 레코드(App Store 번호), TestFlight 업로드, App Clip 경험 등록. App Clip 카드 그림을 정하면 보통 링크 미리보기 그림도 같은 그림으로 씁니다. 그때 `server/src/main/resources/web/icons/og-way.png`를 바꿉니다.

### 테스트

```bash
./gradlew :domain:test :data:test :data:phone:testDebugUnitTest :presentation:map:testDebugUnitTest :presentation:drive:testDebugUnitTest :app:testDebugUnitTest :auto:testDebugUnitTest :server:test
```

`:data:phone`과 `:auto` 시험은 Robolectric(Android 15, SDK 35)으로 JVM에서 돌고, 차 화면은 Car App Library `app-testing`으로 시험합니다. 시험용 호스트는 한 작업에 템플릿 5개라는 한도를 세지 않아서, `:auto` 시험의 `HostQuota`가 실제 호스트처럼 세어 홈부터 탑승·취소까지 5개를 넘지 않는지 봅니다.

## iPhone · CarPlay

`ios/`에는 같은 픽업 흐름을 iPhone과 CarPlay로 옮긴 네이티브 앱이 있습니다. 픽업 규칙과 서버 연결은 Swift 패키지 `ios/WayKit`에 있고, 앱 프로젝트 `ios/Way.xcodeproj`는 화면과 기기 연동만 맡습니다.

| 위치 | 하는 일 |
|---|---|
| `WayKit` `WayDomain` | `:domain`을 Swift로 옮긴 것. 픽업 규칙(`PickupRules`)과 진행(`PickupCoordinator`), 안내 문구, 정차 금지 판단 |
| `WayKit` `WayData` | URLSession 서버 API, 동승자 상태 WebSocket, 지난 픽업 파일, 휴대폰 위치로 남은 시간을 어림하는 `PhoneNavigator`, 데모용 가짜 서버와 모의 주행 |
| `WayKit` `WayCarScreens` | 차 화면 흐름(첫 화면 → 확인 → 출발 → 픽업 화면)과 다시 그리기 규칙. CarPlay 없이 테스트합니다 |
| `WayKit` `WayPassenger` · `WayPassengerUI` | 동승자 링크 읽기, 동승자 화면 상태와 실시간 연결, 곧 도착·도착 알림, SwiftUI 동승자 화면. App Clip과 앱이 함께 씁니다 |
| `WayClip` | 동승자 App Clip([App Clip · 웹 푸시](#app-clip--웹-푸시)) |
| `Way/CarPlay` | 위 화면 내용을 CarPlay 템플릿(목록·정보·알림)으로 보여 줍니다 |
| `Way/Phone` · `Way/Platform` | 연락처 고르기, Apple 지도 장소 검색, 픽업 준비, 위치·알림 권한, 문자 작성 화면, 한국어 음성 안내 |

Xcode 26.2 이상이 필요합니다. 휴대폰에서 동승자와 픽업 장소(목적지는 고르지 않아도 됩니다)를 골라 "준비한 픽업"으로 저장하면 CarPlay 첫 화면에 나옵니다(진행 중인 픽업이 있으면 그 아래). 출발 문자에 차 설명과 번호가 들어가므로, 데모 모드가 아니면 "내 차" 정보를 먼저 저장해야 픽업을 준비할 수 있습니다. 차에서는 고르고 출발만 누릅니다. 출발하면 서버에 픽업을 만든 뒤 고른 길 안내 앱(처음에는 Apple 지도, TMAP도 고를 수 있음)에 길안내를 넘깁니다. iOS는 앱이 문자를 대신 보낼 수 없어서, 출발 문자는 휴대폰 화면이 앞에 있으면 작성 화면을 띄우고 아니면(차 화면에서 출발했을 때) 알림을 띄워 운전자가 보내게 합니다. 도착 시간 변경과 곧 도착 소식은 동승자 웹이 실시간으로 받으므로 문자를 보내지 않습니다. 진행 중인 픽업은 휴대폰에서도 취소하거나 끝낼 수 있어서, CarPlay가 끊겨도 위치 추적을 멈출 수 있습니다.

```bash
open ios/Way.xcodeproj
```

시뮬레이터에서 `Way` 스킴을 iPhone 17로 실행한 뒤, Simulator 메뉴 I/O > External Displays > CarPlay로 CarPlay 창을 엽니다.

- **CarPlay 권한(entitlement):** `com.apple.developer.carplay-driving-task`는 Apple 승인을 받아야 실제 기기 서명에 넣을 수 있습니다. 승인 전에 기기 빌드가 서명에서 막히지 않도록 `Config/Way.entitlements`는 시뮬레이터 빌드에만 붙습니다(`CODE_SIGN_ENTITLEMENTS[sdk=iphonesimulator*]`). 시뮬레이터 빌드에 이 권한이 들어가는 것까지는 확인했습니다. 다만 Apple 안내서는 시뮬레이터에서도 CarPlay를 지원하는 프로비저닝 프로파일이 필요하다고 해서, 승인 전에 CarPlay 창에 WAY가 나오는지는 아직 확인하지 못했습니다. 승인을 받으면 조건을 빼고 CarPlay 권한이 든 프로파일로 서명합니다.
- **서버 주소:** 기본값은 `Config/Way.xcconfig`의 임시 서버 `https://way.posktop.duckdns.org`입니다. 바꾸려면 git에 올라가지 않는 `ios/Config/Local.xcconfig`에 `WAY_SERVER_URL = http:/$()/localhost:8080`처럼 적습니다(`//`는 xcconfig에서 주석이라 `/$()/`로 씁니다). 실행 인자 `-WAYServerURL <주소>`가 이보다 먼저입니다.
- **데모 모드:** 실행 인자 `-WAYDemoMode YES`(스킴의 Arguments에 꺼진 채로 들어 있습니다)나 `Local.xcconfig`의 `WAY_DEMO_MODE = YES`로 켭니다. 서버와 GPS 대신 앱 안 가짜 서버와 신촌 모의 주행을 쓰고, CarPlay 첫 화면에 데모 픽업과 지난 픽업 두 건이 나옵니다. 데모 모드에서는 지도 앱을 열지 않습니다.

### iOS 테스트

```bash
(cd ios/WayKit && swift test)
```

```bash
xcodebuild -project ios/Way.xcodeproj -scheme Way -destination 'platform=iOS Simulator,name=iPhone 17' test
```

```bash
xcodebuild -project ios/Way.xcodeproj -scheme WayClip -destination 'platform=iOS Simulator,name=iPhone 17' build
```

처음 것은 맥에서 WayKit만, 두 번째 것은 시뮬레이터에서 앱 테스트와 WayKit 테스트를 함께 돌리고, 세 번째 것은 App Clip을 빌드합니다. GitHub Actions(`.github/workflows/ios.yml`)는 `ios/` 아래가 바뀔 때 셋 다 돌립니다.

## 데이터와 라이선스

- 지도: © OpenMapTiles © OpenStreetMap contributors (ODbL). 타일은 OpenFreeMap에서 한 번 받아 `tools/map/build_offline_map.py`로 만듭니다.
- 장소 색인: OpenStreetMap, `tools/map/build_places_index.py`
- 버스정류장: 국토교통부 전국 버스정류장 위치정보(공공데이터포털 15067528, 이용허락범위 제한 없음), `tools/data/build_bus_stops.py`
- 지정 주정차 금지구역: 전국주정차금지(지정)구역표준데이터(공공데이터포털 15034542)와 그 도로의 OpenStreetMap 선, `tools/data/build_no_parking_zones.py`. 구역 끝 위치는 카카오 로컬 API로 그때그때 찾습니다.
- 길 찾기: FOSSGIS 공개 OSRM(`routing.openstreetmap.de`, OpenStreetMap)
- 휴대폰 앱 도착 시간: 서버에 키가 있으면 TMAP 자동차 경로 API(SK open API)
- 글꼴: Pretendard (SIL Open Font License, `app/src/main/assets/licenses/Pretendard-OFL.txt`)
- 지도 그리기: MapLibre Native Android, MapLibre GL JS
