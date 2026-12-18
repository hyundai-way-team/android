package com.kscho.way.data.phone.navigation

import com.kscho.way.domain.model.geo.LatLng
import java.net.URLEncoder

interface NavigationHandoff {
  fun navigateTo(destination: LatLng, name: String): Boolean

  fun openMaps(): Boolean
}

object NavigationUris {
  fun geo(destination: LatLng, name: String): String {
    val at = "${destination.latitude},${destination.longitude}"
    return "geo:$at?q=$at(${URLEncoder.encode(name, "UTF-8").replace("+", "%20")})"
  }
}
