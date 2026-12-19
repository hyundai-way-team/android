package com.kscho.way.data.tmap

/** test/resources/tmap 의 응답 본보기. 출처는 그 폴더의 README.md 에 있다. */
object TmapFixtures {
  val ALL =
    listOf(
      "car-route-full.json",
      "car-route-total-only.json",
      "pedestrian-route.json",
      "pois-sinchon.json",
      "reverse-sinchon.json",
      "reverse-extended.json",
      "error-400-1009.json",
      "error-400-2902.json",
      "error-401-unauthorized.json",
      "error-403-invalid-key.json",
      "error-429-quota-exceeded.json",
      "error-429-throttled.json",
    )

  fun read(name: String): String =
    requireNotNull(TmapFixtures::class.java.classLoader.getResource("tmap/$name")) { "tmap/$name 이 없어요" }.readText()
}
