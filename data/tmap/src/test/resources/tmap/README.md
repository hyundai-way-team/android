# TMAP 응답 본보기

`:data:tmap` 시험이 읽는 TMAP 응답입니다. iOS 저장소의 `WayKit/Tests/WayTmapTests/Fixtures/tmap/`에도 같은 이름으로 둡니다.

출처는 두 가지입니다.

- **recorded:** 실제 TMAP(`https://apis.openapi.sk.com`)에서 받은 본문입니다. 날짜를 함께 적습니다.
- **doc-derived:** 공식 문서(SK open API, tmapapi.tmapmobility.com)의 응답 모양과 오류 표를 보고 손으로 쓴 본문입니다. 칸 이름과 모양은 문서를 따랐고, 좌표·주소·코드 값은 보기로 넣은 값입니다.

| 파일 | 물음 | 출처 |
|---|---|---|
| `car-route-full.json` | 자동차 경로 `totalValue=1` | doc-derived. 서버 `route-full.json`을 옮김. 문서 예시(2536m, 787초)를 점 5개로 줄인 것 |
| `car-route-total-only.json` | 자동차 경로 `totalValue=2` | doc-derived. 서버 `route-total-only.json`을 옮김 |
| `pedestrian-route.json` | 보행자 경로 | doc-derived. 신촌역에서 연세대 정문까지 |
| `pois-sinchon.json` | POI 통합 검색 `신촌역` | doc-derived. 좌표를 문자열로 주는 모양 |
| `reverse-sinchon.json` | 역지오코딩 `addressType=A10` | doc-derived |
| `reverse-extended.json` | 역지오코딩 `addressType=A10`, 점에 도로명 주소가 없어 TMAP이 1km 안의 도로명 주소를 찾아 준 경우(`newAddressExtend` 기본값 Y) | doc-derived. iOS와 같은 파일. `mappingDistance`가 412m이고 이름과 번지는 지어낸 값 |
| `error-400-2902.json` | 경로 400, 서비스 지역 아님 | doc-derived. 서버에서 옮김. 오류 표의 2902 를 같은 오류 모양에 넣은 것 |
| `error-400-1009.json` | 경로 400, 좌표 범위 오류 | doc-derived. 오류 표의 1009 |
| `error-401-unauthorized.json` | 키 없이 부름 | doc-derived. 게이트웨이 오류 표 |
| `error-403-invalid-key.json` | 잘못된 키 | recorded 2026-12-18. 서버에서 옮김 |
| `error-429-quota-exceeded.json` | 하루 무료량 초과 | doc-derived. 게이트웨이 오류 표 |
| `error-429-throttled.json` | 초당 호출 초과 | doc-derived. 게이트웨이 오류 표 |

204(답 없음)는 본문이 없어서 파일 없이 시험합니다.

## 다시 받기

키가 생기면 `tools/tmap/record_fixtures.sh`로 다시 받습니다. 키는 환경 변수 `TMAP_APP_KEY`로만 받고 파일이나 로그에 남기지 않습니다.

```bash
TMAP_APP_KEY=<앱 키> tools/tmap/record_fixtures.sh
```

다시 받은 파일은 위 표의 출처를 `recorded <날짜>`로 고치고, `TmapParserTest`에서 본보기 값(이름, 좌표, 거리)을 비교하는 곳을 새 값에 맞춥니다. 429 두 파일과 `error-400-2902.json`은 일부러 만들 수 없어서 문서 본보기로 둡니다.

스크립트는 자동차 경로를 JSON 본문으로 먼저 묻고, 안 되면 form으로 다시 물어 어느 쪽이 되는지 알려 줍니다. form 만 되면 `RouteBodyEncoding.DEFAULT`를 `FORM`으로 바꿉니다.
