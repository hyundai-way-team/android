#!/usr/bin/env bash
# TMAP 응답 본보기(:data:tmap 시험이 읽는 파일)를 실제 TMAP 에서 다시 받는다.
#
#   TMAP_APP_KEY=<앱 키> tools/tmap/record_fixtures.sh
#
# 키는 환경 변수로만 받는다. curl 에는 프로세스 치환으로 헤더를 넘겨 명령줄(ps)과 디스크, 로그에 남지 않는다.
# 받는 것: 자동차 경로(전체, 합계만), 보행자 경로, POI 검색, 역지오코딩, 401·403·400(1009) 오류. 경로안내 3~4번, POI 1번, 지오코딩 1번을 쓴다.
# 자동차 경로를 JSON 본문으로 받지 못하면 form 으로 한 번 더 물어 어느 쪽이 되는지 알려 준다(RouteBodyEncoding.DEFAULT).
#
# 고를 수 있는 환경 변수
#   TMAP_BASE_URL  기본 https://apis.openapi.sk.com. 스크립트를 시험할 때 tools/tmap/stub_server.py 주소를 준다
#   OUT_DIR        기본은 저장소의 본보기 폴더(android: data/tmap/src/test/resources/tmap, ios: WayKit/Tests/WayTmapTests/Fixtures/tmap)
set -euo pipefail

if [[ -z "${TMAP_APP_KEY:-}" ]]; then
  echo "TMAP_APP_KEY 환경 변수에 앱 키를 넣어 주세요" >&2
  exit 1
fi
command -v curl >/dev/null || { echo "curl 이 필요해요" >&2; exit 1; }

here="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
root="$(cd "$here/../.." && pwd)"
base="${TMAP_BASE_URL:-https://apis.openapi.sk.com}"
base="${base%/}"
out="${OUT_DIR:-}"
if [[ -z "$out" ]]; then
  for dir in "$root/data/tmap/src/test/resources/tmap" "$root/WayKit/Tests/WayTmapTests/Fixtures/tmap"; do
    if [[ -d "$dir" ]]; then
      out="$dir"
      break
    fi
  done
fi
if [[ -z "$out" || ! -d "$out" ]]; then
  echo "본보기 폴더를 찾지 못했어요. OUT_DIR 로 알려 주세요" >&2
  exit 1
fi

tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT

# 키 헤더 한 줄. printf 는 셸 안 명령이라 프로세스 목록에 나오지 않는다
key_header() { printf 'appKey: %s\n' "$TMAP_APP_KEY"; }
key_pattern() { printf '%s\n' "$TMAP_APP_KEY"; }

recorded=()
skipped=()

# fetch <파일> <curl 인자...> : 임시 폴더에 받고 HTTP 상태를 돌려준다
fetch() {
  local name="$1"
  shift
  curl -sS -o "$tmp/$name" -w '%{http_code}' --max-time 15 -H 'Accept: application/json' "$@" || true
}

# keep <파일> <받은 상태> <기대 상태> : 기대한 상태면 본보기 폴더로 옮긴다
keep() {
  local name="$1" status="$2" want="$3"
  if [[ "$status" != "$want" ]]; then
    echo "건너뜀 $name: HTTP $status (기대 $want) $(head -c 200 "$tmp/$name" 2>/dev/null || true)" >&2
    skipped+=("$name")
    return 0
  fi
  # 혹시 응답에 키가 들어 있으면 쓰지 않는다(키는 grep 인자가 아니라 패턴 파일로 넘긴다)
  if grep -qF -f <(key_pattern) "$tmp/$name"; then
    echo "건너뜀 $name: 응답에 키가 들어 있어요" >&2
    skipped+=("$name")
    return 0
  fi
  mv "$tmp/$name" "$out/$name"
  recorded+=("$name")
  echo "받음 $name (HTTP $status, $(wc -c <"$out/$name" | tr -d ' ') bytes)"
}

# 서울시청 → 을지로입구(서버 본보기와 같은 좌표), 신촌역 → 연세대 정문
car='"startX":126.9821773,"startY":37.5646865,"endX":126.9877854,"endY":37.5659696,"reqCoordType":"WGS84GEO","resCoordType":"WGS84GEO","searchOption":0'
car_form='startX=126.9821773&startY=37.5646865&endX=126.9877854&endY=37.5659696&reqCoordType=WGS84GEO&resCoordType=WGS84GEO&searchOption=0'
sinchon_name='%EC%8B%A0%EC%B4%8C%EC%97%AD'
yonsei_name='%EC%97%B0%EC%84%B8%EB%8C%80%ED%95%99%EA%B5%90%20%EC%A0%95%EB%AC%B8'

# 1. 자동차 경로 전체. JSON 이 안 되면 form 으로 한 번 더
encoding=json
status="$(fetch car-route-full.json -X POST "$base/tmap/routes?version=1" -H @<(key_header) -H 'Content-Type: application/json' --data "{$car,\"totalValue\":1}")"
if [[ "$status" != "200" ]]; then
  echo "자동차 경로 JSON 본문: HTTP $status. form 으로 다시 물어요" >&2
  status="$(fetch car-route-full.json -X POST "$base/tmap/routes?version=1" -H @<(key_header) -H 'Content-Type: application/x-www-form-urlencoded' --data "$car_form&totalValue=1")"
  [[ "$status" == "200" ]] && encoding=form
fi
keep car-route-full.json "$status" 200

# 2. 자동차 경로 합계만(위에서 된 본문 방식으로)
if [[ "$encoding" == json ]]; then
  status="$(fetch car-route-total-only.json -X POST "$base/tmap/routes?version=1" -H @<(key_header) -H 'Content-Type: application/json' --data "{$car,\"totalValue\":2}")"
else
  status="$(fetch car-route-total-only.json -X POST "$base/tmap/routes?version=1" -H @<(key_header) -H 'Content-Type: application/x-www-form-urlencoded' --data "$car_form&totalValue=2")"
fi
keep car-route-total-only.json "$status" 200

# 3. 보행자 경로. 이름은 문서대로 퍼센트 인코딩한 글자를 값으로 싣는다
if [[ "$encoding" == json ]]; then
  status="$(fetch pedestrian-route.json -X POST "$base/tmap/routes/pedestrian?version=1" -H @<(key_header) -H 'Content-Type: application/json' \
    --data "{\"startX\":126.9367251,\"startY\":37.5552756,\"endX\":126.9386600,\"endY\":37.5644100,\"startName\":\"$sinchon_name\",\"endName\":\"$yonsei_name\",\"reqCoordType\":\"WGS84GEO\",\"resCoordType\":\"WGS84GEO\",\"searchOption\":0}")"
else
  status="$(fetch pedestrian-route.json -X POST "$base/tmap/routes/pedestrian?version=1" -H @<(key_header) -H 'Content-Type: application/x-www-form-urlencoded' \
    --data-urlencode "startName=$sinchon_name" --data-urlencode "endName=$yonsei_name" \
    --data 'startX=126.9367251&startY=37.5552756&endX=126.9386600&endY=37.5644100&reqCoordType=WGS84GEO&resCoordType=WGS84GEO&searchOption=0')"
fi
keep pedestrian-route.json "$status" 200

# 4. POI 검색(앱과 같은 물음: 중심 둘레 10km 거리순, 본보기를 작게 두려고 3개만)
status="$(fetch pois-sinchon.json -G "$base/tmap/pois" -H @<(key_header) \
  --data-urlencode version=1 --data-urlencode searchKeyword=신촌역 --data-urlencode searchType=all --data-urlencode searchtypCd=R \
  --data-urlencode centerLat=37.5567000 --data-urlencode centerLon=126.9420000 --data-urlencode radius=10 --data-urlencode page=1 --data-urlencode count=3 \
  --data-urlencode reqCoordType=WGS84GEO --data-urlencode resCoordType=WGS84GEO)"
keep pois-sinchon.json "$status" 200

# 5. 역지오코딩(신촌역)
status="$(fetch reverse-sinchon.json -G "$base/tmap/geo/reversegeocoding" -H @<(key_header) \
  --data-urlencode version=1 --data-urlencode lat=37.5552756 --data-urlencode lon=126.9367251 --data-urlencode coordType=WGS84GEO --data-urlencode addressType=A10)"
keep reverse-sinchon.json "$status" 200

# 6. 오류: 키 없이(401), 일부러 틀린 키로(403), 위도·경도를 바꿔서(400)
status="$(fetch error-401-unauthorized.json -X POST "$base/tmap/routes?version=1" -H 'Content-Type: application/x-www-form-urlencoded' --data "$car_form&totalValue=2")"
keep error-401-unauthorized.json "$status" 401
status="$(fetch error-403-invalid-key.json -X POST "$base/tmap/routes?version=1" -H 'appKey: not-a-real-key' -H 'Content-Type: application/x-www-form-urlencoded' --data "$car_form&totalValue=2")"
keep error-403-invalid-key.json "$status" 403
status="$(fetch error-400-1009.json -X POST "$base/tmap/routes?version=1" -H @<(key_header) -H 'Content-Type: application/x-www-form-urlencoded' \
  --data 'startX=37.5646865&startY=126.9821773&endX=126.9877854&endY=37.5659696&reqCoordType=WGS84GEO&resCoordType=WGS84GEO&totalValue=2')"
if [[ "$status" == "400" ]] && ! grep -q '"1009"' "$tmp/error-400-1009.json"; then
  echo "error-400-1009.json: 400 이지만 코드가 1009 가 아니에요. 파일 이름과 시험을 확인해 주세요" >&2
fi
keep error-400-1009.json "$status" 400

echo
echo "자동차 경로 본문: $encoding$([[ "$encoding" == form ]] && echo " (RouteBodyEncoding.DEFAULT 를 FORM 으로 바꿔 주세요)")"
echo "받음 ${#recorded[@]}개, 건너뜀 ${#skipped[@]}개 → $out"
if [[ ${#recorded[@]} -gt 0 ]]; then
  echo "README.md 의 출처를 'recorded $(date +%F)' 로 고치고, TmapParserTest 의 값 비교를 새 본보기에 맞춰 주세요."
fi
