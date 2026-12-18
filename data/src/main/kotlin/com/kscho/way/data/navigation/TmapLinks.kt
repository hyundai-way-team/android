package com.kscho.way.data.navigation

import com.kscho.way.domain.model.geo.LatLng
import java.math.BigDecimal
import java.math.RoundingMode

object TmapLinks {
  const val PACKAGE = "com.skt.tmap.ku"

  val PACKAGES = listOf(PACKAGE, "com.skt.skaf.l001mtm091")

  const val PLAY_STORE = "market://details?id=$PACKAGE"
  const val PLAY_STORE_WEB = "https://play.google.com/store/apps/details?id=$PACKAGE"
  const val APP_STORE = "https://apps.apple.com/kr/app/id431589174"

  const val SCHEME = "tmap"

  fun appRoute(appKey: String, name: String, destination: LatLng): String =
    "https://apis.openapi.sk.com/tmap/app/routes?appKey=${encode(appKey)}&goalname=${encode(name)}" +
      "&goalx=${coordinate(destination.longitude)}&goaly=${coordinate(destination.latitude)}"

  fun unofficialScheme(name: String, destination: LatLng, scheme: String = SCHEME): String =
    "$scheme://?rGoName=${encode(name)}&rGoX=${coordinate(destination.longitude)}&rGoY=${coordinate(destination.latitude)}"

  fun phoneRoute(appKey: String, name: String, destination: LatLng): String =
    if (appKey.isBlank()) unofficialScheme(name, destination) else appRoute(appKey.trim(), name, destination)

  fun coordinate(value: Double): String = BigDecimal(value).setScale(6, RoundingMode.HALF_EVEN).toPlainString()

  fun encode(text: String): String {
    val out = StringBuilder()
    for (byte in text.toByteArray(Charsets.UTF_8)) {
      val c = byte.toInt() and 0xFF
      val unreserved = c in 'a'.code..'z'.code || c in 'A'.code..'Z'.code || c in '0'.code..'9'.code || c == '-'.code || c == '.'.code || c == '_'.code || c == '~'.code
      if (unreserved) out.append(c.toChar()) else out.append('%').append(HEX[c shr 4]).append(HEX[c and 0xF])
    }
    return out.toString()
  }

  private const val HEX = "0123456789ABCDEF"
}
