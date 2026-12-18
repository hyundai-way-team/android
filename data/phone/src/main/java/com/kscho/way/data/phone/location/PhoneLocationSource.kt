package com.kscho.way.data.phone.location

import com.kscho.way.domain.model.geo.LatLng

interface PhoneLocationSource {
  val last: LatLng?

  suspend fun current(): LatLng?
}
