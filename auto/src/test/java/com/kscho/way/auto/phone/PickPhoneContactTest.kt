package com.kscho.way.auto.phone

import org.junit.Assert.assertEquals
import org.junit.Test

class PickPhoneContactTest {
  @Test
  fun localNumber_keepsDigitsOnly_andTurnsTheKoreanCountryCodeIntoZero() {
    assertEquals("01012345678", PickPhoneContact.localNumber("010-1234-5678"))
    assertEquals("01012345678", PickPhoneContact.localNumber("+82 10-1234-5678"))
    assertEquals("01012345678", PickPhoneContact.localNumber("+82 010 1234 5678"))
    assertEquals("0212345678", PickPhoneContact.localNumber("02) 1234-5678"))
  }
}
