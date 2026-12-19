package com.kscho.way.data.tmap

/**
 * TMAP 물음 하나의 답. [Found] 가 아니면 부르는 쪽은 지금까지 쓰던 길(오프라인 색인, 서버, 직선 어림)로 넘어간다.
 */
sealed interface TmapResult<out T> {
  data class Found<out T>(val value: T) : TmapResult<T>

  /** 204 이거나 맞는 답이 하나도 없다. */
  data object Empty : TmapResult<Nothing>

  /** 경로 400(지원하지 않는 구간, 좌표 범위 등). 같은 물음을 다시 해도 길이 없다. */
  data object NoRoute : TmapResult<Nothing>

  /** 키, 무료량, 연결, TMAP 서버 문제로 지금은 답을 받지 못한다. */
  data class Unavailable(val why: TmapFailure) : TmapResult<Nothing>
}

/** TMAP 답을 받지 못한 까닭. */
enum class TmapFailure {
  /** 401·403. 이 실행이 끝날 때까지 다시 부르지 않는다. */
  BAD_KEY,

  /** 429 QUOTA_EXCEEDED 이거나 기기 하루 몫을 다 씀. 한국 시각 자정까지 그 API 묶음을 부르지 않는다. */
  QUOTA,

  /** 429 THROTTLED 이거나 짧은 사이에 너무 많이 부름. 잠시 쉰다. */
  THROTTLED,

  /** 연결 실패. */
  NETWORK,

  /** 연결 2초 또는 전체 3.5초를 넘김. */
  TIMEOUT,

  /** 5xx. */
  SERVER,

  /** 경로가 아닌 API 의 400, 경로의 요청 모양 오류 400(1100·1101·9401·1006·1007), 그 밖의 4xx. */
  BAD_REQUEST,

  /** 200 인데 본문을 읽지 못함. */
  PARSE,
}

fun <T> TmapResult<T>.valueOrNull(): T? = (this as? TmapResult.Found<T>)?.value
