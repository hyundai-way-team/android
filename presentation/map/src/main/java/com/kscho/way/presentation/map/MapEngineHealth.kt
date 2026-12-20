package com.kscho.way.presentation.map

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 바깥 지도 엔진(TMAP 지도)을 이 실행에서 쓸 수 있는지 기억한다.
 *
 * 지도 뷰를 하나 만들 때마다 [begin] 으로 시도를 열고, 그 뷰가 인증에 실패하거나 [readyTimeoutMillis] 안에 준비되지 않으면 실패로 바꾼다.
 * 실패는 프로세스가 끝날 때까지 남는다. 그래서 뒤의 화면은 지도 뷰를 다시 만들지 않고(지도보기 몫도 쓰지 않음) 앱 안 지도를 그린다.
 * 한 번 준비됐더라도 뒤에 만든 뷰가 실패하면 실패로 바뀐다. 결과를 보기 전에 화면을 떠난 시도는 실패로 치지 않는다.
 * 엔진 SDK 의 콜백은 다른 스레드에서 올 수 있어 상태는 잠그고 바꾼다.
 */
class MapEngineHealth(val readyTimeoutMillis: Long = DEFAULT_READY_TIMEOUT_MILLIS) {
  sealed interface State {
    /** 아직 준비된 지도 뷰가 없음(처음이거나 기다리는 중) */
    data object Unknown : State

    /** 지도 뷰가 한 번 이상 준비됨 */
    data object Ready : State

    /** 이 실행 동안 앱 안 지도를 씀. [detail] 은 SDK 가 준 문구(인증 실패일 때) */
    data class Failed(val reason: FailReason, val detail: String? = null) : State
  }

  enum class FailReason {
    /** SDK 가 앱 키 인증에 실패했다고 알림 */
    AUTH_FAILED,

    /** [readyTimeoutMillis] 안에 지도가 준비되지 않음(연결 실패도 SDK 가 알리지 않아 여기로 옴) */
    TIMED_OUT,

    /** 지도 뷰를 만들다 SDK 가 예외를 냄(네이티브 라이브러리를 읽지 못함 등) */
    ERROR,
  }

  private val lock = Any()
  private val _state = MutableStateFlow<State>(State.Unknown)
  val state: StateFlow<State> = _state.asStateFlow()

  val failed: Boolean
    get() = _state.value is State.Failed

  /** 지도 뷰를 하나 만들기 전에 부른다. 이미 실패했으면 null 이라 뷰를 만들지 않는다. */
  fun begin(): Attempt? = synchronized(lock) { if (failed) null else Attempt() }

  /** 지도 뷰 하나의 결과. 처음 온 결과 하나만 보고, 그 뒤에 온 결과는 버린다. */
  inner class Attempt internal constructor() {
    private var done = false

    /** 결과가 이미 났는지(준비, 실패, 떠남) */
    val settled: Boolean
      get() = synchronized(lock) { done }

    /** 지도가 준비됨. 이 결과로 상태가 바뀌었으면 true */
    fun ready(): Boolean = finish(State.Ready)

    fun authFailed(detail: String?): Boolean = finish(State.Failed(FailReason.AUTH_FAILED, detail))

    fun timedOut(): Boolean = finish(State.Failed(FailReason.TIMED_OUT))

    fun error(detail: String?): Boolean = finish(State.Failed(FailReason.ERROR, detail))

    /** 결과를 보기 전에 화면을 떠남. 실패로 치지 않는다. */
    fun cancel() {
      synchronized(lock) { done = true }
    }

    private fun finish(to: State): Boolean =
      synchronized(lock) {
        if (done) return@synchronized false
        done = true
        val now = _state.value
        if (now is State.Failed || now == to) return@synchronized false
        _state.value = to
        true
      }
  }

  companion object {
    /** 인증(연결 한 번)과 지도 설정·첫 타일을 받는 데 넉넉히 잡은 시간 */
    const val DEFAULT_READY_TIMEOUT_MILLIS = 8_000L
  }
}
