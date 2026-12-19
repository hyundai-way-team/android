package com.kscho.way.data.tmap

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TtlCacheTest {
  private var now = 1_000L

  @Test
  fun values_expireAfterTheirTtl() {
    val cache = TtlCache<String, Int>(ttlMillis = 60_000, clock = { now })
    cache["a"] = 1
    now += 59_999
    assertEquals(1, cache["a"])
    now += 1
    assertNull(cache["a"])
    assertEquals(0, cache.size)
  }

  @Test
  fun puttingAgain_restartsTheTtl() {
    val cache = TtlCache<String, Int>(ttlMillis = 1_000, clock = { now })
    cache["a"] = 1
    now += 900
    cache["a"] = 2
    now += 900
    assertEquals(2, cache["a"])
  }

  @Test
  fun overTheLimit_dropsTheLeastRecentlyUsed() {
    val cache = TtlCache<String, Int>(ttlMillis = 60_000, maxEntries = 2, clock = { now })
    cache["a"] = 1
    cache["b"] = 2
    assertEquals(1, cache["a"])
    cache["c"] = 3

    assertEquals(2, cache.size)
    assertEquals(1, cache["a"])
    assertNull(cache["b"])
    assertEquals(3, cache["c"])
  }

  @Test
  fun defaultSize_is200() {
    val cache = TtlCache<Int, Int>(ttlMillis = 60_000, clock = { now })
    repeat(250) { cache[it] = it }
    assertEquals(200, cache.size)
    assertNull(cache[49])
    assertEquals(50, cache[50])
  }
}
