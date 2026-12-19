package com.kscho.way.data.tmap

/**
 * TMAP 경고 로그. 같은 까닭은 1분에 한 번만 적는다. 문구에는 키와 좌표를 넣지 않고, 혹시 키가 섞여 들어와도 가려서 적는다.
 */
internal class TmapLog(private val appKey: String, private val clock: () -> Long, private val sink: (String) -> Unit) {
  private val lastLogged = HashMap<String, Long>()

  fun warn(reason: String, message: String) {
    val now = clock()
    synchronized(lastLogged) {
      val last = lastLogged[reason]
      if (last != null && now - last < INTERVAL_MILLIS) return
      lastLogged[reason] = now
    }
    sink(if (appKey.isBlank()) message else message.replace(appKey, "***"))
  }

  companion object {
    const val INTERVAL_MILLIS = 60_000L
  }
}
