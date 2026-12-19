#!/usr/bin/env bash
# TMAP 지도 SDK(TMap Vector Map SDK)를 이 저장소의 third_party/tmap 에 넣는다. 저장소에는 올리지 않는 폴더다(.gitignore).
#
#   tools/tmap/install_map_sdk.sh <받은 [Android]TMapVSMSDK_3.8.zip 경로>
#
# zip 은 tmapapi.tmapmobility.com 에서 각자 받는다. 배포 조건을 확인하지 못해 SDK 파일은 커밋하지 않는다.
# zip 안의 파일은 실행하지 않는다. 파이썬 zipfile 로 lib 폴더의 aar 두 개만 읽어 정해진 이름으로 복사한다.
#   lib/tmap-sdk-<버전>.aar            -> third_party/tmap/tmap-sdk.aar
#   lib/vsm-tmap-sdk-<버전>.aar        -> third_party/tmap/vsm-tmap-sdk.aar
# 원래 이름과 zip 의 sha256 은 third_party/tmap/SDK_VERSION 에 남긴다.
# 넣은 뒤 Gradle 이 :presentation:map-tmap 을 함께 빌드한다. 끄려면 -Pway.tmapMapSdk=false 를 주거나 이 폴더를 지운다.
set -euo pipefail

if [[ $# -ne 1 ]]; then
  echo "쓰는 법: $0 <[Android]TMapVSMSDK_3.8.zip 경로>" >&2
  exit 1
fi
zip_path="$1"
if [[ ! -f "$zip_path" ]]; then
  echo "zip 파일을 찾지 못했어요: $zip_path" >&2
  exit 1
fi
command -v python3 >/dev/null || { echo "python3 이 필요해요" >&2; exit 1; }

here="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
root="$(cd "$here/../.." && pwd)"
dest="$root/third_party/tmap"
mkdir -p "$dest"

# -I: 현재 폴더와 환경 변수의 파이썬 모듈을 읽지 않는다
python3 -I - "$zip_path" "$dest" <<'PY'
import hashlib
import pathlib
import re
import shutil
import sys
import zipfile

zip_path = pathlib.Path(sys.argv[1])
dest = pathlib.Path(sys.argv[2])

# zip 안 경로가 무엇이든 파일 이름만 보고, 정해진 두 이름으로만 쓴다
wanted = {
    "tmap-sdk.aar": re.compile(r"^tmap-sdk-[0-9][0-9A-Za-z._-]*\.aar$"),
    "vsm-tmap-sdk.aar": re.compile(r"^vsm-tmap-sdk-[0-9A-Za-z._-]+\.aar$"),
}
found = {}
with zipfile.ZipFile(zip_path) as z:
    for info in z.infolist():
        if info.is_dir():
            continue
        parts = info.filename.replace("\\", "/").split("/")
        # 예제 앱(sample/.../libs) 에도 같은 파일이 있어 SDK 의 lib 폴더 것만 쓴다
        if len(parts) < 2 or parts[-2] != "lib":
            continue
        for target, pattern in wanted.items():
            if pattern.match(parts[-1]):
                if target in found:
                    sys.exit(f"lib 폴더에 {target} 후보가 둘 이상이에요: {found[target].filename}, {info.filename}")
                found[target] = info
    missing = [t for t in wanted if t not in found]
    if missing:
        sys.exit("zip 의 lib 폴더에서 찾지 못했어요: " + ", ".join(missing))
    for target, info in found.items():
        if info.file_size > 64 * 1024 * 1024:
            sys.exit(f"{info.filename} 이 너무 커요({info.file_size} 바이트)")
        out = dest / target
        tmp = out.with_suffix(".part")
        with z.open(info) as src, open(tmp, "wb") as dst:
            shutil.copyfileobj(src, dst)
        # aar 도 zip 이라 여는지만 본다. 안의 파일은 풀거나 실행하지 않는다
        with zipfile.ZipFile(tmp) as aar:
            if "classes.jar" not in aar.namelist():
                tmp.unlink()
                sys.exit(f"{info.filename} 에 classes.jar 가 없어요")
        tmp.replace(out)

digest = hashlib.sha256()
with open(zip_path, "rb") as f:
    for block in iter(lambda: f.read(1 << 20), b""):
        digest.update(block)
lines = [f"zip: {zip_path.name}", f"zip sha256: {digest.hexdigest()}"]
for target, info in sorted(found.items()):
    lines.append(f"{target}: {info.filename}")
(dest / "SDK_VERSION").write_text("\n".join(lines) + "\n", encoding="utf-8")
print("\n".join(lines))
PY

echo "넣었어요: $dest"
echo "이제 ./gradlew :app:assembleDebug 가 TMAP 지도 엔진(:presentation:map-tmap)을 함께 빌드합니다. 앱 키(tmap.appKey)가 있어야 TMAP 지도를 그립니다."
