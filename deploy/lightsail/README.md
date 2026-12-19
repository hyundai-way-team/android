# Way 임시 서버 — 포스크탑 Lightsail 에 함께 올리기

Way 서버(:server, Ktor)를 포스크탑 운영 서버(Lightsail 2GB, `13.124.198.66`)에 컨테이너 하나로 함께 띄운다.
HTTPS 는 포스크탑의 Caddy 가 붙여 준다(인증서 자동). 포스크탑 서버·DB 는 건드리지 않는다.

```
인터넷 ─443→ poketdesktop-caddy ─┬→ poketdesktop-server:8080   (posktop.duckdns.org)
                                  └→ way-server:8080            (way.posktop.duckdns.org)
```

- Way 서버는 맥(또는 GitHub Actions 러너)에서 빌드해 결과물만 올린다(서버에서 Gradle 을 돌리지 않음).
- 컨테이너 메모리 상한 420MB(JVM 힙 256MB). 띄우기 전에 서버 남은 메모리가 600MB 아래면 멈춘다.
- 운영에선 개발용 경로(`/dev/sms` 문자 사본 — 동승자 이름·링크가 있음)를 끈다(`WAY_DEV_ROUTES=0`). 상태 확인은 `/api/health`.

## 처음 한 번

1. **주소**: `way.posktop.duckdns.org` — DuckDNS 는 이름의 하위 이름도 같은 IP 로 답해서, 포스크탑 주소(`posktop.duckdns.org` → `13.124.198.66`) 아래에 계정 일 없이 쓴다. DuckDNS 는 공용 도메인 목록(PSL)에 있어 인증서 발급 한도를 남과 나눠 쓰지 않는다(11/13 Let's Encrypt 로 받음, Caddy 가 갱신). 계정 없는 sslip.io 는 한도를 여럿이 나눠 써서 쓰지 않기로.
2. **포스크탑 Caddy 가 저장소 밖 사이트 폴더를 읽게 하기**(11/13 끝남 — 포스크탑 main 1d0f646) — 포스크탑 저장소 두 줄(커밋해 둬야 포스크탑 `update.sh` 가 되돌리지 않는다):
   - `deploy/Caddyfile` 맨 끝에 `import /etc/caddy/sites/*.caddy`
   - `deploy/docker-compose.prod.yml` 의 `caddy.volumes` 에 `- /home/ubuntu/caddy-sites:/etc/caddy/sites:ro`
   - 서버에서는 **이 두 파일만** 받아 Caddy 만 다시 만든다(포스크탑 서버는 그대로, Caddy 몇 초 끊김):
     ```bash
     mkdir -p ~/caddy-sites && cd ~/poketdesktop && git fetch -q origin \
       && git checkout origin/main -- deploy/Caddyfile deploy/docker-compose.prod.yml \
       && docker compose -f deploy/docker-compose.prod.yml up -d --no-deps caddy
     ```
     `update.sh` 는 쓰지 않는다 — main 에 아직 안 낸 포스크탑 코드까지 같이 배포된다.

## 올리기(고칠 때마다)

```bash
WAY_DOMAIN=way.posktop.duckdns.org bash deploy/lightsail/deploy.sh
```

끝나면 앱 `WayConfig.SERVER_URL` 을 `https://<WAY_DOMAIN>` 으로.

저장소 변수 `WAY_CD_ENABLED` 가 `true` 이면, `main` 에 서버 쪽 변경이 들어갈 때 GitHub Actions(`.github/workflows/server.yml`)가 테스트 뒤 같은 스크립트로 올린다. 필요한 Secret·Variable 과 켜는 순서는 [README 의 CI/CD](../../README.md#cicd).

## 카카오 로컬 API 키(지정 주정차 금지구역)

키가 있으면 핀 화면 정차 금지 구간에 **지정 주정차 금지구역**(공공데이터, 시간대 규제)이 더해진다. 없으면 버스정류장 10m 만.
금지구역 데이터에는 좌표가 없어 끝점('○○약국 앞')을 그때그때 카카오 로컬 API 로 찾는다(카카오 정책상 찾은 좌표는 저장하지 않는다).

1. [카카오디벨로퍼스](https://developers.kakao.com) → 내 애플리케이션 → 앱 만들기 → **카카오맵 사용 설정 ON** → 앱 키의 **REST API 키**.
   무료량은 계정에서 카카오맵을 처음 켠 앱에만(주소·키워드 검색 각각 하루 10만 건).
2. 서버에만 넣는다(저장소·채팅에 붙이지 않는다). 아래는 키를 화면에 안 보이게 받아 `~/way/kakao.env` 에 쓰고 컨테이너를 다시 띄운다:
   ```bash
   ssh -t -i ~/.ssh/LightsailDefaultKey-ap-northeast-2.pem ubuntu@13.124.198.66 'read -rsp "REST API 키: " k; echo; umask 077; printf "KAKAO_REST_KEY=%s\n" "$k" > ~/way/kakao.env; cd ~/way && docker compose up -d && sleep 15 && docker logs --tail 20 way-server | grep "지정 금지구역"'
   ```
   `deploy.sh` 는 이 파일이 없을 때 빈 파일만 만들고 내용은 건드리지 않는다.
3. 로컬 서버는 `KAKAO_REST_KEY=… ./gradlew :server:run`.

데이터 다시 만들기: `python3 tools/data/build_no_parking_zones.py` (공공데이터포털 표준데이터 + OpenStreetMap 도로 선).

## TMAP 앱 키(휴대폰 앱 도착 시간)

키가 있으면 Android Auto·iPhone 앱이 묻는 `/api/routes/car`(차 → 픽업 위치 거리·시간)를 TMAP 자동차 경로로 답한다. 없으면 공개 OSRM, 그것도 안 되면 직선 어림.
Free 요금제는 자동차 경로가 하루 1,000건이라, 서버가 하루 900건(`TMAP_DAILY_LIMIT`)까지만 TMAP 에 묻고 같은 물음은 60초 동안 기억한다.
하루 몫은 하루 동안 고르게 다시 차서 한꺼번에는 60번까지만 쓰고, 접속 IP 하나는 1분에 10번까지, 한국 밖 좌표는 묻지 않는다.

1. [SK open API](https://openapi.sk.com) 가입 → TMAP 상품(Free) 구매 → 앱 키(appKey). 휴대폰 앱에 넣는 키와 따로 받는다.
2. 서버에만 넣는다. 카카오 키와 같은 방법으로 `~/way/tmap.env` 에 쓰고 컨테이너를 다시 띄운다:
   ```bash
   ssh -t -i ~/.ssh/LightsailDefaultKey-ap-northeast-2.pem ubuntu@13.124.198.66 'read -rsp "TMAP 앱 키: " k; echo; umask 077; printf "TMAP_APP_KEY=%s\n" "$k" > ~/way/tmap.env; cd ~/way && docker compose up -d && sleep 15 && docker logs --tail 20 way-server | grep "차 도착 시간"'
   ```
   `deploy.sh` 는 이 파일이 없을 때 빈 파일만 만들고 내용은 건드리지 않는다.
3. 로컬 서버는 `TMAP_APP_KEY=… ./gradlew :server:run`.

## 동승자 도착 알림(웹 푸시 키)

키가 있으면 동승자 웹에 "도착 알림 받기"가 보이고, 곧 도착·도착·도착 시간 변경 때 서버가 브라우저 푸시를 보낸다. 없으면 버튼을 숨긴다.
키 쌍은 서버에서 만들어 개인 키가 서버 밖으로 나가지 않게 한다. 한 번 정하면 바꾸지 않는다(바꾸면 이미 받은 구독이 모두 끊긴다).

1. 서버에서 만들고 `~/way/push.env` 에 쓴 뒤 컨테이너를 다시 띄운다(메일 주소는 푸시 서비스가 문제 있을 때 연락하는 곳):
   ```bash
   ssh -t -i ~/.ssh/LightsailDefaultKey-ap-northeast-2.pem ubuntu@13.124.198.66 'read -rp "연락받을 메일 주소: " m; cd ~/way && umask 077 && docker run --rm way-server:latest /app/bin/server vapid-keys | sed "s#^WAY_VAPID_SUBJECT=.*#WAY_VAPID_SUBJECT=mailto:$m#" > push.env && docker compose up -d && sleep 15 && docker logs --tail 20 way-server | grep "도착 알림"'
   ```
2. 로컬 서버는 `./gradlew :server:run --args=vapid-keys` 로 만든 세 줄을 환경 변수로 넣고 띄운다.

## iPhone App Clip 알림(APNs 키)

키가 있으면 App Clip 이 뒤에 있거나 꺼져 있어도 곧 도착·도착·도착 시간 변경 알림이 간다. 없으면 App Clip 은 화면이 앞에 있을 때만 알림을 띄운다.

1. [Apple Developer > Keys](https://developer.apple.com/account/resources/authkeys/list) 에서 Apple Push Notifications service(APNs)를 켠 키를 만들고 `AuthKey_<키 ID>.p8` 을 내려받는다. 파일은 한 번만 받을 수 있다.
2. 이 컴퓨터에서 서버의 `~/way/apns.env` 로 보내고 컨테이너를 다시 띄운다. 키는 가운데 base64 만 한 줄로 이어 넣는다:
   ```bash
   P8=~/Downloads/AuthKey_<키 ID>.p8; { echo "WAY_APNS_TEAM_ID=<팀 ID>"; echo "WAY_APNS_KEY_ID=<키 ID>"; printf 'WAY_APNS_PRIVATE_KEY=%s\n' "$(grep -v -- ----- "$P8" | tr -d '\n')"; } | ssh -i ~/.ssh/LightsailDefaultKey-ap-northeast-2.pem ubuntu@13.124.198.66 'umask 077; cat > ~/way/apns.env && cd ~/way && docker compose up -d && sleep 15 && docker logs --tail 20 way-server | grep "iPhone 알림"'
   ```
3. 로컬 서버는 같은 세 값을 환경 변수로 넣고 띄운다. 개발 서명한 빌드·시뮬레이터는 sandbox, TestFlight·App Store·Ad Hoc 빌드는 운영 APNs 로 간다. App Clip 이 서명 프로파일을 읽어 등록할 때 어느 쪽인지 알려 준다.
4. 로그에 `APNs 400 DeviceTokenNotForTopic` 이 보이면 `WAY_APNS_TOPIC` 이 App Clip 번들 ID 와 다르다(비워 두면 App Clip). `APNs 403` 은 팀 ID·키 ID·키가 서로 맞지 않는 것이다.

## iPhone App Clip 연결

App Clip 과 iPhone 앱이 `https://<도메인>/p/…` 링크를 열려면 서버가 `/.well-known/apple-app-site-association` 을 줘야 한다. 값이 없으면 404.
팀 ID 는 유료 Apple Developer Program 팀의 10자리 값이다. `~/way/apple.env` 에 쓰고 컨테이너를 다시 띄운다(비밀 값은 아니다):

```
WAY_APPLE_APPCLIP_IDS=<팀 ID>.com.kscho.way.ios.Clip
WAY_APPLE_APP_IDS=<팀 ID>.com.kscho.way.ios
WAY_APPLE_APPCLIP_BUNDLE_ID=com.kscho.way.ios.Clip
WAY_APPLE_APP_STORE_ID=<App Store Connect 의 앱 번호, 없으면 빈칸>
```

뒤의 두 값은 동승자 페이지에 Smart App Banner 와 링크 미리보기 그림(`og:image`, `https://<도메인>/web/icons/og-way.png`)을 넣는다. 메시지 앱은 이 두 태그를 보고 링크를 App Clip 카드로 띄운다.

## 내리기

```bash
ssh -i ~/.ssh/LightsailDefaultKey-ap-northeast-2.pem ubuntu@13.124.198.66 \
  'rm -f ~/caddy-sites/way.caddy && docker exec poketdesktop-caddy caddy reload --config /etc/caddy/Caddyfile --adapter caddyfile && cd ~/way && docker compose down'
```
