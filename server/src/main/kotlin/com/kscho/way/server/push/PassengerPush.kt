package com.kscho.way.server.push

import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** 픽업 상태가 바뀔 때 동승자 휴대폰에 알림을 보내는 곳. 웹 푸시가 꺼져 있으면 PickupHub 가 null 로 받는다. */
interface PassengerPush {
  /** 상태가 실제로 바뀐 순간 한 번만 부른다(PickupHub 가 상태를 바꾼 결과로 판단). 보내기는 뒤에서 한다. */
  fun send(token: String, note: PassengerNote)

  /** 링크가 끝났다(탑승·접음·오래돼 지움). 그 링크의 구독을 지운다. */
  fun forget(token: String)
}

enum class Urgency(val header: String) {
  NORMAL("normal"),
  HIGH("high"),
}

/**
 * 동승자에게 보낼 알림 하나. 문구는 문자(PickupTexts)가 이미 하는 말 안에서만 쓰고 이름·차 번호는 넣지 않는다.
 * 본문은 암호화돼 푸시 서비스가 읽지 못하지만, 잠금 화면에 보일 수 있다.
 */
data class PassengerNote(val kind: Kind, val title: String, val body: String, val url: String) {
  /** TTL 은 그 뒤엔 알려도 소용없는 시간. 곧 도착은 5분, 도착은 대기 1분에 여유를 둔 3분. */
  enum class Kind(val ttlSeconds: Int, val urgency: Urgency) {
    ETA_CHANGED(300, Urgency.NORMAL),
    ARRIVING_SOON(300, Urgency.HIGH),
    ARRIVED(180, Urgency.HIGH),
  }

  /** sw.js 가 읽는 모양. tag 를 하나로 둬 새 알림이 앞 알림을 바꿔 쓴다. */
  fun json(): String =
    buildJsonObject {
        put("kind", kind.name)
        put("title", title)
        put("body", body)
        put("url", url)
        put("tag", TAG)
      }
      .toString()

  companion object {
    const val TAG = "way-pickup"

    fun etaChanged(before: String, after: String, url: String) = PassengerNote(Kind.ETA_CHANGED, "도착 시간이 바뀌었어요", "$before → $after", url)

    fun arrivingSoon(url: String) = PassengerNote(Kind.ARRIVING_SOON, "곧 도착해요", "약 5분 뒤 픽업 위치에 도착해요. 지금 나와서 기다려 주세요.", url)

    fun arrived(waitSeconds: Int, url: String) = PassengerNote(Kind.ARRIVED, "차량이 픽업 위치에 도착했어요", "${waitText(waitSeconds)} 안에 탑승해 주세요.", url)

    /** 동승자 웹 P-05 와 같은 말: 60 → '1분', 90 → '1분 30초' */
    fun waitText(seconds: Int): String {
      val m = seconds / 60
      val s = seconds % 60
      return when {
        m == 0 -> "${s}초"
        s == 0 -> "${m}분"
        else -> "${m}분 ${s}초"
      }
    }
  }
}
