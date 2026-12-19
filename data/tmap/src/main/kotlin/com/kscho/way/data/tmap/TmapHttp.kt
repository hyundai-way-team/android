package com.kscho.way.data.tmap

import java.io.IOException
import java.math.BigDecimal
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.Call
import okhttp3.Callback
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response

object TmapHttp {
  const val CONNECT_TIMEOUT_MILLIS = 2_000L
  const val CALL_TIMEOUT_MILLIS = 3_500L

  /** TMAP 용 OkHttp. [base] 를 주면 연결 풀을 같이 쓰고 시간 제한만 바꾼다. */
  fun client(base: OkHttpClient? = null): OkHttpClient =
    (base?.newBuilder() ?: OkHttpClient.Builder())
      .connectTimeout(CONNECT_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS)
      .readTimeout(CALL_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS)
      .writeTimeout(CALL_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS)
      .callTimeout(CALL_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS)
      .build()
}

/**
 * 경로 요청(POST) 본문을 싣는 방법. 지금 SK 문서는 JSON 이고, 예전 예제와 서버 TmapRouteClient 는 form 이다.
 * 실제 키로 확인한 뒤 바꿀 곳은 [DEFAULT] 한 곳이다.
 */
enum class RouteBodyEncoding {
  JSON,
  FORM;

  internal fun encode(fields: List<RouteField>): RequestBody =
    when (this) {
      JSON ->
        JsonObject(fields.associate { it.name to if (it.number) JsonPrimitive(BigDecimal(it.value)) else JsonPrimitive(it.value) })
          .toString()
          .toByteArray(Charsets.UTF_8)
          .toRequestBody(JSON_TYPE)
      FORM -> FormBody.Builder().apply { fields.forEach { add(it.name, it.value) } }.build()
    }

  companion object {
    val DEFAULT = JSON
    private val JSON_TYPE = "application/json".toMediaType()
  }
}

/**
 * 검색 중심이 있을 때 POI 를 고르는 순서. 중심만 주고 반경(radius)을 주지 않으면 반경이 0(전국)이라 먼 곳이 나올 수 있어서 늘 반경을 함께 준다.
 * 문서상 거리순(searchtypCd=R)은 centerLat·centerLon·radius 가 필수다. 정확도순(A)에 반경을 주면 그 안으로 좁히는지는 실제 키로 확인하지 못했다.
 * 실제 키로 확인한 뒤 바꿀 곳은 [DEFAULT] 한 곳이다(TmapLiveTest 가 두 순서를 다 찍는다). 중심이 없으면 늘 전국 정확도순이다.
 */
enum class PoiSearchOrder(internal val code: String) {
  /** 반경 안에서 가까운 순(searchtypCd=R). */
  DISTANCE("R"),

  /** 반경을 주고 정확도순(searchtypCd=A). */
  ACCURACY("A");

  companion object {
    val DEFAULT = DISTANCE
  }
}

/** 경로 요청 칸 하나. [number] 면 JSON 에 숫자로, 아니면 문자열로 싣는다. form 에는 둘 다 글자로 싣는다. */
internal class RouteField(val name: String, val value: String, val number: Boolean = false) {
  companion object {
    /** 소수 7자리, 나라 설정과 상관없이 점(.)을 쓴다. 서버 TmapRouteClient 와 같다. */
    fun coordinate(name: String, value: Double) = RouteField(name, String.format(Locale.ROOT, "%.7f", value), number = true)

    fun number(name: String, value: Int) = RouteField(name, value.toString(), number = true)
  }
}

/** 상태 코드와 본문만 남긴 답. 본문은 OkHttp 스레드에서 다 읽고 닫는다. */
internal class HttpReply(val status: Int, val body: String)

internal suspend fun Call.reply(): HttpReply = suspendCancellableCoroutine { continuation ->
  continuation.invokeOnCancellation { cancel() }
  enqueue(
    object : Callback {
      override fun onFailure(call: Call, e: IOException) {
        continuation.resumeWithException(e)
      }

      override fun onResponse(call: Call, response: Response) {
        val reply =
          try {
            response.use { HttpReply(it.code, it.body?.string().orEmpty()) }
          } catch (e: IOException) {
            continuation.resumeWithException(e)
            return
          }
        continuation.resume(reply)
      }
    }
  )
}
