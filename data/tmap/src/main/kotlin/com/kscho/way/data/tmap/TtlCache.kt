package com.kscho.way.data.tmap

/**
 * 메모리에만 두는 작은 캐시. 디스크에 쓰지 않고 앱이 꺼지면 사라진다(TMAP 약관: 받은 데이터는 저장한 뒤 24시간 넘게 쓸 수 없다).
 * [ttlMillis] 가 지난 값은 돌려주지 않고, [maxEntries] 를 넘으면 가장 오래 쓰지 않은 것부터 버린다.
 */
class TtlCache<K : Any, V : Any>(private val ttlMillis: Long, private val maxEntries: Int = DEFAULT_MAX_ENTRIES, private val clock: () -> Long) {
  private class Entry<V>(val value: V, val expiresAt: Long)

  private val entries =
    object : LinkedHashMap<K, Entry<V>>(16, 0.75f, true) {
      override fun removeEldestEntry(eldest: MutableMap.MutableEntry<K, Entry<V>>): Boolean = size > maxEntries
    }

  init {
    require(ttlMillis > 0 && maxEntries > 0) { "유효 시간과 크기는 1 이상이어야 해요" }
  }

  @Synchronized
  operator fun get(key: K): V? {
    val entry = entries[key] ?: return null
    if (clock() >= entry.expiresAt) {
      entries.remove(key)
      return null
    }
    return entry.value
  }

  @Synchronized
  operator fun set(key: K, value: V) {
    entries[key] = Entry(value, clock() + ttlMillis)
  }

  val size: Int
    @Synchronized get() = entries.size

  @Synchronized
  fun clear() = entries.clear()

  companion object {
    const val DEFAULT_MAX_ENTRIES = 200
  }
}
