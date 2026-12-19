package com.kscho.way.domain.model.place

import com.kscho.way.domain.model.geo.LatLng

data class Place(val id: String, val name: String, val address: String, val location: LatLng)

data class LocationDescription(val title: String, val detail: String) {
  companion object {
    /** 둘레에서 길도 장소도 찾지 못했을 때의 제목. 다른 출처(TMAP 주소)가 있으면 그 이름으로 바꿔도 되는 자리다. */
    const val UNNAMED_TITLE = "지도에서 고른 위치"
  }
}
