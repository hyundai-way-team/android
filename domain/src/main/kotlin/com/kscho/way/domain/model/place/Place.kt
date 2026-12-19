package com.kscho.way.domain.model.place

import com.kscho.way.domain.model.geo.LatLng

data class Place(val id: String, val name: String, val address: String, val location: LatLng) {
  /** TMAP POI 검색에서 온 장소. 이 장소를 지도에 그릴 때 TMAP 출처를 적는다. */
  val fromTmap: Boolean
    get() = id.startsWith(TMAP_ID_PREFIX)

  companion object {
    const val TMAP_ID_PREFIX = "tmap:"

    /** TMAP 약관: 받은 데이터를 저장한 뒤 24시간 넘게 쓰지 못한다. 디스크에 남긴 TMAP 장소는 이만큼 지나면 지운다. */
    const val TMAP_KEEP_MILLIS = 24 * 60 * 60 * 1000L
  }
}

/**
 * 핀 자리 설명. TMAP 역지오코딩 주소를 섞은 설명에는 [withoutTmap] 에 앱 안 색인으로만 만든 문구를 같이 둔다.
 * 지난 픽업 기록처럼 디스크에 오래 남기는 곳은 [durable] 을 쓴다(TMAP 약관: 받은 데이터를 저장한 뒤 24시간 넘게 쓰지 못함).
 */
data class LocationDescription(val title: String, val detail: String, val withoutTmap: LocationDescription? = null) {
  /** TMAP 주소를 섞었는지. */
  val fromTmap: Boolean
    get() = withoutTmap != null

  /** 제목까지 TMAP 주소로 지었는지(앱 안 색인이 둘레에서 아무것도 찾지 못했을 때). 이 제목을 보이는 지도에는 TMAP 출처를 적는다. */
  val titleFromTmap: Boolean
    get() = withoutTmap != null && withoutTmap.title != title

  /** 디스크에 남길 문구. TMAP 주소를 섞었으면 앱 안 색인 문구다. */
  val durable: LocationDescription
    get() = withoutTmap ?: this

  companion object {
    /** 둘레에서 길도 장소도 찾지 못했을 때의 제목. 다른 출처(TMAP 주소)가 있으면 그 이름으로 바꿔도 되는 자리다. */
    const val UNNAMED_TITLE = "지도에서 고른 위치"
  }
}
