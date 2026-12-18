package com.kscho.way.auto.pickup

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.ceil

object WayFormat {
  val ZONE: ZoneId = ZoneId.of("Asia/Seoul")
  private val hhmm = DateTimeFormatter.ofPattern("HH:mm").withZone(ZONE)
  private val hhmmss = DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZONE)
  private val monthDay = DateTimeFormatter.ofPattern("M월 d일").withZone(ZONE)

  fun clock(epochMillis: Long): String = hhmm.format(Instant.ofEpochMilli(epochMillis))

  fun clockWithSeconds(epochMillis: Long): String = hhmmss.format(Instant.ofEpochMilli(epochMillis))

  fun day(epochMillis: Long): String = monthDay.format(Instant.ofEpochMilli(epochMillis))

  fun minutes(seconds: Int): Int = ceil(seconds / 60.0).toInt().coerceAtLeast(1)

  fun duration(seconds: Int): String {
    val total = minutes(seconds)
    return if (total < 60) "약 ${total}분" else "약 ${total / 60}시간" + if (total % 60 > 0) " ${total % 60}분" else ""
  }
}
