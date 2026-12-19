#!/usr/bin/env python3
"""
TMAP REST 흉내 서버(표준 라이브러리만 씀). 진짜 앱 키 없이 디버그 빌드의 TMAP 경로, 장소 검색, 주소를 확인한다.
android 와 ios 저장소에 같은 파일을 둔다.

  python3 tools/tmap/stub_server.py                          (127.0.0.1:8090)
  python3 tools/tmap/stub_server.py --port 9000 --key test-key --quota 50

앱은 디버그 빌드에서만 이 주소를 본다(릴리스는 늘 https://apis.openapi.sk.com).
  Android 에뮬레이터:   ./gradlew :app:assembleDebug -Ptmap.appKey=test-key -Ptmap.baseUrl=http://10.0.2.2:8090
  Android 휴대폰(USB):  adb reverse tcp:8090 tcp:8090 뒤 -Ptmap.baseUrl=http://127.0.0.1:8090
  iOS 시뮬레이터:       Debug 빌드 설정 TMAP_BASE_URL=http://127.0.0.1:8090

답하는 것:
  POST /tmap/routes, /tmap/routes/pedestrian  출발지와 도착지 사이를 직각으로 꺾는 길 몇 개로 만든 GeoJSON.
                                              꺾는 곳마다 turnType 12(좌)·13(우), 긴 구간 가운데 11(직진), 끝에 201(도착).
                                              totalValue=2 면 합계만 준다. 본문은 JSON 과 form 둘 다 받는다.
  GET  /tmap/pois                             searchtypCd·radius 를 따른다. 중심과 반경(km)이 있으면 그 안에서(R 이면 가까운 순), 반경이 없거나 0 이면
                                              전국(부산, 대구 등에 흩어 둔 POI). R 인데 중심이나 반경이 없으면 400(9401).
                                              검색어에 '신촌'이 있으면 본보기(pois-sinchon.json)를 반경으로 거른다.
                                              만든 POI 는 모두 스텁동에 있고, 세 곳 중 한 곳은 도로명 주소 없이 지번(firstNo-secondNo)만 준다.
  GET  /tmap/geo/reversegeocoding             본보기(reverse-sinchon.json) 모양의 주소. 신촌역 둘레가 아니면 '스텁로' 주소를 만든다.
                                              만든 주소 네 칸 중 한 칸은 점에 도로명 주소가 없어 TMAP 이 1km 안에서 찾아 준 것처럼
                                              mappingDistance 가 150m 넘는 도로명 주소를 준다. 나머지는 20m 안이다.

appKey 헤더가 없으면 TMAP 과 같은 401 을, --key 를 줬는데 다르면 403 을 준다. --quota N 이면 N 번 답한 뒤 429 QUOTA_EXCEEDED 를 준다.
검색어에 '없는'이 있거나 주소 좌표가 한국 밖이면 204(답 없음), 경로 좌표가 한국 밖이면 400(1009)을 준다.
요청마다 경로와 답한 상태를 한 줄씩 적는다. 키, 좌표, 검색어는 적지 않는다(칸 이름만 적는다).
"""

import argparse
import json
import math
import os
import sys
import threading
import zlib
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import parse_qs, urlencode, urlsplit

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(os.path.dirname(HERE))
FIXTURE_DIRS = [
    os.path.join(ROOT, "data", "tmap", "src", "test", "resources", "tmap"),  # android
    os.path.join(ROOT, "WayKit", "Tests", "WayTmapTests", "Fixtures", "tmap"),  # ios
]

CITY_HALL = (37.5662952, 126.9779451)
SINCHON = (37.5552756, 126.9367251)
CAR_SPEED = 30 / 3.6  # 도심 30km/h
WALK_SPEED = 4 / 3.6
CAR_ROADS = ["세종대로", "을지로", "퇴계로", "청계천로", "종로", "남대문로"]
# 반경 없이(전국) 찾을 때 장소를 흩어 두는 도시
CITIES = [
    ("부산", "동구", (35.1152, 129.0422)),
    ("대구", "중구", (35.8714, 128.6014)),
    ("광주", "동구", (35.1460, 126.9230)),
    ("서울", "중구", CITY_HALL),
    ("대전", "중구", (36.3251, 127.4213)),
]

# 본보기 폴더를 찾지 못했을 때 쓰는 작은 본보기
FALLBACK_POIS = {
    "searchPoiInfo": {
        "totalCount": "1",
        "count": "1",
        "page": "1",
        "pois": {
            "poi": [
                {
                    "id": "1102539",
                    "name": "신촌역[2호선]",
                    "frontLat": "37.55527560",
                    "frontLon": "126.93672510",
                    "noorLat": "37.55505870",
                    "noorLon": "126.93683460",
                    "upperAddrName": "서울",
                    "middleAddrName": "마포구",
                    "lowerAddrName": "노고산동",
                    "roadName": "신촌로",
                    "firstBuildNo": "90",
                    "secondBuildNo": "0",
                    "newAddressList": {"newAddress": [{"fullAddressRoad": "서울 마포구 신촌로 지하 90"}]},
                }
            ]
        },
    }
}
FALLBACK_ADDRESS = {
    "addressInfo": {
        "fullAddress": "서울특별시 마포구 신촌동,서울특별시 마포구 노고산동 57-1,서울특별시 마포구 신촌로 지하 90",
        "addressType": "A10",
        "city_do": "서울특별시",
        "gu_gun": "마포구",
        "eup_myun": "",
        "adminDong": "신촌동",
        "legalDong": "노고산동",
        "ri": "",
        "bunji": "57-1",
        "roadName": "신촌로",
        "buildingIndex": "지하 90",
        "buildingName": "신촌역(2호선)",
        "mappingDistance": "0.0",
    }
}


# 로그에 값까지 적는 칸. 좌표(lat, lon, centerLat, centerLon)와 검색어는 칸 이름만, 키는 이름도 적지 않는다
LOGGED_PARAMS = {"version", "searchType", "searchtypCd", "radius", "page", "count", "reqCoordType", "resCoordType", "coordType", "addressType"}


def shown_query(query):
    parts = []
    for name, values in query.items():
        if name.lower() == "appkey":
            continue
        for value in values:
            parts.append(urlencode({name: value}) if name in LOGGED_PARAMS else f"{name}=…")
    return "&".join(parts)


def error_body(status, category, code, message):
    return {"error": {"id": str(status), "category": category, "code": code, "message": message}}


def number(value):
    if isinstance(value, list):
        value = value[0] if value else None
    try:
        result = float(value)
    except (TypeError, ValueError):
        return None
    return result if math.isfinite(result) else None


def poi_point(poi):
    lat, lon = number(poi.get("frontLat")), number(poi.get("frontLon"))
    if not lat or not lon:
        lat, lon = number(poi.get("noorLat")), number(poi.get("noorLon"))
    return (lat or 0.0, lon or 0.0)


def in_korea(lat, lng):
    return 33.0 <= lat <= 39.0 and 124.0 <= lng <= 132.0


def meters(a, b):
    lat1, lng1, lat2, lng2 = map(math.radians, (a[0], a[1], b[0], b[1]))
    h = math.sin((lat2 - lat1) / 2) ** 2 + math.cos(lat1) * math.cos(lat2) * math.sin((lng2 - lng1) / 2) ** 2
    return 2 * 6_371_000 * math.asin(math.sqrt(h))


def offset(origin, east, north):
    lat = origin[0] + math.degrees(north / 6_371_000)
    lng = origin[1] + math.degrees(east / (6_371_000 * math.cos(math.radians(origin[0]))))
    return (lat, lng)


def xy(p):
    return [round(p[1], 7), round(p[0], 7)]


def corners(start, end):
    """출발지에서 도착지까지 남북·동서로 번갈아 꺾는 꼭짓점. 길이가 거의 없는 구간은 뺀다."""
    d_lat = end[0] - start[0]
    d_lng = end[1] - start[1]
    points = [
        start,
        (start[0] + d_lat * 0.35, start[1]),
        (start[0] + d_lat * 0.35, start[1] + d_lng * 0.7),
        (end[0], start[1] + d_lng * 0.7),
        end,
    ]
    kept = [points[0]]
    for p in points[1:]:
        if meters(kept[-1], p) >= 1.0:
            kept.append(p)
    if kept[-1] != end:
        kept[-1] = end
    return kept


def turn_type(a, b, c):
    """a→b 에서 b→c 로 꺾을 때. 경도는 위도에 맞춰 줄인다. 왼쪽이 12, 오른쪽이 13, 거의 곧으면 11."""
    k = math.cos(math.radians(b[0]))
    ux, uy = (b[1] - a[1]) * k, b[0] - a[0]
    vx, vy = (c[1] - b[1]) * k, c[0] - b[0]
    cross = ux * vy - uy * vx
    size = math.hypot(ux, uy) * math.hypot(vx, vy)
    if size == 0 or abs(cross) / size < 0.2:
        return 11
    return 12 if cross > 0 else 13


def build_route(start, end, pedestrian, total_only):
    points = corners(start, end)
    legs = list(zip(points[:-1], points[1:]))
    # 가장 긴 구간을 반으로 나눠 가운데에 직진 안내를 둔다
    longest = max(range(len(legs)), key=lambda i: meters(*legs[i]))
    a, b = legs[longest]
    middle = ((a[0] + b[0]) / 2, (a[1] + b[1]) / 2)
    legs[longest : longest + 1] = [(a, middle), (middle, b)]

    speed = WALK_SPEED if pedestrian else CAR_SPEED
    lengths = [meters(a, b) for a, b in legs]
    total_distance = round(sum(lengths))
    total_time = round(sum(lengths) / speed)
    totals = {"totalDistance": total_distance, "totalTime": total_time}
    if not pedestrian:
        totals.update({"totalFare": 0, "taxiFare": 4_800 + 100 * (max(0, total_distance - 1_600) // 131)})
    if total_only:
        return {"type": "FeatureCollection", "features": [{"type": "Feature", "properties": totals}]}

    start_type, guide_type, end_type = ("SP", "GP", "EP") if pedestrian else ("S", "N", "E")
    features = []
    index = 0

    def point(p, point_index, turn, description, point_type, road, extra=None):
        nonlocal index
        properties = {
            "index": index,
            "pointIndex": point_index,
            "name": "",
            "description": description,
            "nextRoadName": road,
            "turnType": turn,
            "pointType": point_type,
        }
        properties.update(extra or {})
        features.append({"type": "Feature", "geometry": {"type": "Point", "coordinates": xy(p)}, "properties": properties})
        index += 1

    def line(a, b, line_index, road, length):
        nonlocal index
        steps = max(1, min(4, int(length // 150)))
        coordinates = [xy((a[0] + (b[0] - a[0]) * i / steps, a[1] + (b[1] - a[1]) * i / steps)) for i in range(steps + 1)]
        features.append(
            {
                "type": "Feature",
                "geometry": {"type": "LineString", "coordinates": coordinates},
                "properties": {
                    "index": index,
                    "lineIndex": line_index,
                    "name": road,
                    "description": f"{road}, {round(length)}m",
                    "distance": round(length),
                    "time": round(length / speed),
                    "roadType": 21 if pedestrian else 3,
                    "facilityType": "11",
                },
            }
        )
        index += 1

    roads = ["보행자도로"] * len(legs) if pedestrian else [CAR_ROADS[i % len(CAR_ROADS)] for i in range(len(legs))]
    point(start, 0, 200, f"{roads[0]} 을 따라 {round(lengths[0])}m 이동", start_type, roads[0], totals)
    for i, (a, b) in enumerate(legs):
        line(a, b, i, roads[i], lengths[i])
        if i + 1 < len(legs):
            turn = turn_type(a, b, legs[i + 1][1])
            label = {11: "직진", 12: "좌회전", 13: "우회전"}[turn]
            point(b, i + 1, turn, f"{label} 후 {roads[i + 1]} 을 따라 {round(lengths[i + 1])}m 이동", guide_type, roads[i + 1])
    point(end, len(legs), 201, "도착", end_type, "")
    return {"type": "FeatureCollection", "features": features}


class Stub:
    def __init__(self, fixtures, key, quota):
        self.fixtures = fixtures
        self.key = key
        self.quota = quota
        self.answered = 0
        self.lock = threading.Lock()

    def fixture(self, name, fallback):
        if self.fixtures:
            path = os.path.join(self.fixtures, name)
            if os.path.exists(path):
                with open(path, encoding="utf-8") as f:
                    return json.load(f)
        return json.loads(json.dumps(fallback))

    def take(self):
        with self.lock:
            if self.quota is not None and self.answered >= self.quota:
                return False
            self.answered += 1
            return True


class Handler(BaseHTTPRequestHandler):
    stub: Stub = None
    server_version = "TmapStub/1"

    def log_message(self, format, *args):  # 기본 로그 대신 아래 한 줄만 적는다
        pass

    def do_GET(self):
        self.handle_request("GET")

    def do_POST(self):
        self.handle_request("POST")

    def handle_request(self, method):
        url = urlsplit(self.path)
        query = parse_qs(url.query)
        length = int(self.headers.get("Content-Length") or 0)
        raw = self.rfile.read(length) if length > 0 else b""
        status, body, note = self.answer(method, url.path, query, raw)
        self.reply(status, body)
        shown = shown_query(query)
        target = url.path + ("?" + shown if shown else "")
        print(f"[stub] {method} {target} → {status} {note}", flush=True)

    def answer(self, method, path, query, raw):
        key = (self.headers.get("appKey") or "").strip()
        if not key:
            return 401, error_body(401, "gw", "UNAUTHORIZED", "Unauthorized"), "(appKey 헤더 없음)"
        if self.stub.key is not None and key != self.stub.key:
            return 403, error_body(403, "gw", "INVALID_API_KEY", "Forbidden"), "(키가 --key 와 다름)"
        routes = {"/tmap/routes": False, "/tmap/routes/pedestrian": True}
        known = (method == "POST" and path in routes) or (method == "GET" and path in ("/tmap/pois", "/tmap/geo/reversegeocoding"))
        if not known:
            return 403, error_body(403, "gw", "MISSING_AUTHENTICATION_TOKEN", "Missing Authentication Token"), "(없는 API)"
        if "version" not in query:
            return 400, error_body(400, "tmap", "9401", "필수 파라미터 version 이 없습니다."), "(version 없음)"
        if not self.stub.take():
            return 429, error_body(429, "gw", "QUOTA_EXCEEDED", "Limit Exceeded - SLA 초과"), f"(--quota {self.stub.quota} 다 씀)"
        if path in routes:
            return self.route(raw, routes[path])
        if path == "/tmap/pois":
            return self.pois(query)
        return self.reverse(query)

    def route(self, raw, pedestrian):
        content_type = (self.headers.get("Content-Type") or "").lower()
        text = raw.decode("utf-8", "replace")
        encoding = "json" if "json" in content_type else "form"
        try:
            fields = json.loads(text) if encoding == "json" else parse_qs(text)
        except ValueError:
            return 400, error_body(400, "tmap", "1101", "JSON 형식 오류"), f"({encoding} 본문을 읽지 못함)"
        start = (number(fields.get("startY")), number(fields.get("startX")))
        end = (number(fields.get("endY")), number(fields.get("endX")))
        if None in start or None in end:
            return 400, error_body(400, "tmap", "9401", "필수 파라미터가 없습니다."), "(좌표 없음)"
        if pedestrian and not (fields.get("startName") and fields.get("endName")):
            return 400, error_body(400, "tmap", "9401", "startName, endName 은 필수입니다."), "(보행자 이름 없음)"
        if not (in_korea(*start) and in_korea(*end)):
            return 400, error_body(400, "tmap", "1009", "좌표 범위를 벗어났습니다."), "(한국 밖 좌표)"
        if meters(start, end) < 1.0:
            return 204, None, "(출발지와 도착지가 같음)"
        total_only = str(number(fields.get("totalValue")) or 1).startswith("2")
        body = build_route(start, end, pedestrian, total_only)
        totals = body["features"][0]["properties"]
        kind = "보행자" if pedestrian else "자동차"
        shape = "합계만" if total_only else f"feature {len(body['features'])}개"
        return 200, body, f"({kind} {totals['totalDistance']}m {round(totals['totalTime'] / 60)}분, {shape}, {encoding})"

    def pois(self, query):
        keyword = (query.get("searchKeyword") or [""])[0].strip()
        if not keyword:
            return 400, error_body(400, "tmap", "9401", "searchKeyword 는 필수입니다."), "(검색어 없음)"
        count = int(number(query.get("count")) or 20)
        count = max(1, min(150, count))
        order = (query.get("searchtypCd") or ["A"])[0].strip().upper() or "A"
        center_lat, center_lon = number(query.get("centerLat")), number(query.get("centerLon"))
        center = (center_lat, center_lon) if center_lat is not None and center_lon is not None else None
        radius_km = number(query.get("radius")) or 0
        if order == "R" and (center is None or radius_km <= 0):
            return 400, error_body(400, "tmap", "9401", "searchtypCd=R 은 centerLat, centerLon, radius 가 필수입니다."), "(거리순인데 중심이나 반경 없음)"
        # 반경이 0(전국)이면 중심을 줘도 좁히지 않는다. 앱이 반경을 빠뜨리면 먼 도시의 장소가 나와서 흉내 서버로도 드러난다
        nearby = center is not None and radius_km > 0
        how = ("거리순" if order == "R" else "정확도순") + (f" {radius_km:g}km 안" if nearby else " 전국")
        if "없는" in keyword:
            return 204, None, f"({how}, 답 없음)"
        if "신촌" in keyword:
            body = self.stub.fixture("pois-sinchon.json", FALLBACK_POIS)
            info = body["searchPoiInfo"]
            found = info["pois"]["poi"]
            if nearby:
                found = [p for p in found if meters(center, poi_point(p)) <= radius_km * 1000]
                if order == "R":
                    found.sort(key=lambda p: meters(center, poi_point(p)))
            found = found[:count]
            if not found:
                return 204, None, f"({how}, 반경 안에 본보기 없음)"
            info["pois"]["poi"] = found
            info["count"] = str(len(found))
            return 200, body, f"({how}, 본보기 {info['count']}개)"
        pois = []
        for n in range(1, count + 1):
            if nearby:
                # 중심에서 나선으로 벌어지며 반경을 넘지 않는다(거리순이면 이미 가까운 순서다)
                distance = min(120 * math.sqrt(n), radius_km * 1000 * 0.9)
                angle = math.radians(n * 137.5)
                p = offset(center, east=distance * math.cos(angle), north=distance * math.sin(angle))
                city, district = "서울", "중구"
            else:
                city, district, at = CITIES[(n - 1) % len(CITIES)]
                p = offset(at, east=150 * n, north=-90 * n)
            front = offset(p, east=0, north=-12)
            poi_id = str(9_000_000 + zlib.crc32(f"{keyword}:{n}:{city}".encode()) % 1_000_000)
            # 세 곳 중 한 곳은 도로명 주소가 없다. 앱은 번지까지 적은 지번 주소로 같은 동의 장소를 가른다
            has_road = n % 3 != 0
            pois.append(
                {
                    "id": poi_id,
                    "pkey": poi_id + "01",
                    "navSeq": "1",
                    "collectionType": "poi",
                    "name": f"{keyword} {n}호점" if nearby else f"{keyword} {city}{n}호점",
                    "telNo": "",
                    "frontLat": f"{front[0]:.8f}",
                    "frontLon": f"{front[1]:.8f}",
                    "noorLat": f"{p[0]:.8f}",
                    "noorLon": f"{p[1]:.8f}",
                    "upperAddrName": city,
                    "middleAddrName": district,
                    "lowerAddrName": "스텁동",
                    "detailAddrName": "",
                    "firstNo": str(100 + n),
                    "secondNo": str(n % 4),
                    "roadName": "스텁로" if has_road else "",
                    "firstBuildNo": str(n * 10) if has_road else "",
                    "secondBuildNo": "0" if has_road else "",
                    "radius": f"{meters(center, p) / 1000:.2f}" if center else "",
                    "rpFlag": "16",
                    "newAddressList": {"newAddress": [{"fullAddressRoad": f"{city} {district} 스텁로 {n * 10}"}] if has_road else []},
                }
            )
        body = {"searchPoiInfo": {"totalCount": str(count), "count": str(count), "page": "1", "pois": {"poi": pois}}}
        return 200, body, f"({how}, 만든 POI {count}개)"

    def reverse(self, query):
        lat, lon = number(query.get("lat")), number(query.get("lon"))
        if lat is None or lon is None:
            return 400, error_body(400, "tmap", "9401", "lat, lon 은 필수입니다."), "(좌표 없음)"
        if not in_korea(lat, lon):
            return 204, None, "(한국 밖 좌표)"
        body = self.stub.fixture("reverse-sinchon.json", FALLBACK_ADDRESS)
        if meters((lat, lon), SINCHON) <= 150:
            return 200, body, "(본보기 주소)"
        info = body["addressInfo"]
        building = 1 + int(abs(lat * 1e4) * 7 + abs(lon * 1e4) * 3) % 199
        bunji = f"{1 + int(abs(lat * 1e4)) % 300}-{1 + int(abs(lon * 1e4)) % 20}"
        far = (int(abs(lat * 1e4)) + int(abs(lon * 1e4))) % 4 == 0
        mapping_distance = 150 + building * 7 % 600 if far else building % 20
        info.update(
            {
                "fullAddress": f"서울특별시 중구 스텁동,서울특별시 중구 스텁동 {bunji},서울특별시 중구 스텁로 {building}",
                "city_do": "서울특별시",
                "gu_gun": "중구",
                "eup_myun": "",
                "adminDong": "스텁동",
                "adminDongCode": "",
                "legalDong": "스텁동",
                "legalDongCode": "",
                "roadCode": "",
                "ri": "",
                "bunji": bunji,
                "roadName": "스텁로",
                "buildingIndex": str(building),
                "buildingName": "" if building % 3 else f"스텁빌딩 {building}",
                "mappingDistance": f"{mapping_distance:.1f}",
            }
        )
        return 200, body, f"(스텁로 {building}" + (f", 도로명 주소 {mapping_distance}m 밖)" if far else ")")

    def reply(self, status, body):
        self.send_response(status)
        if status == 204 or body is None:
            self.send_header("Content-Length", "0")
            self.end_headers()
            return
        data = json.dumps(body, ensure_ascii=False).encode("utf-8")
        self.send_header("Content-Type", "application/json;charset=UTF-8")
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)


def main():
    parser = argparse.ArgumentParser(description="TMAP REST 흉내 서버")
    parser.add_argument("--host", default="127.0.0.1", help="기본 127.0.0.1 (에뮬레이터는 10.0.2.2 로 닿는다)")
    parser.add_argument("--port", type=int, default=8090)
    parser.add_argument("--key", default=None, help="이 키만 받는다. 주지 않으면 비어 있지 않은 키는 다 받는다")
    parser.add_argument("--quota", type=int, default=None, help="이만큼 답한 뒤 429 QUOTA_EXCEEDED")
    parser.add_argument("--fixtures", default=None, help="본보기 폴더. 주지 않으면 저장소 안에서 찾는다")
    args = parser.parse_args()

    fixtures = args.fixtures or next((d for d in FIXTURE_DIRS if os.path.isdir(d)), None)
    if args.fixtures and not os.path.isdir(args.fixtures):
        sys.exit(f"본보기 폴더가 없어요: {args.fixtures}")
    Handler.stub = Stub(fixtures, args.key, args.quota)
    server = ThreadingHTTPServer((args.host, args.port), Handler)
    print(f"[stub] TMAP 흉내 서버 http://{args.host}:{args.port} (본보기: {fixtures or '파일 안 작은 본보기'})", flush=True)
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        pass
    finally:
        server.server_close()


if __name__ == "__main__":
    main()
