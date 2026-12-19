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
