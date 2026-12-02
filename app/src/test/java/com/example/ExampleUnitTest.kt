package com.example

import org.junit.Assert.*
import org.junit.Test

/**
 * Example local unit test, which will execute on the development machine (host).
 *
 * See [testing documentation](http://d.android.com/tools/testing).
 */
class ExampleUnitTest {
  @Test
  fun addition_isCorrect() {
    assertEquals(4, 2 + 2)
  }

  @Test
  fun domain_and_invite_extraction_work() {
    assertEquals("wikipedia.org", com.example.utils.Formatters.extractDomain("https://www.wikipedia.org/wiki/GPS"))
    assertEquals("AB12CD", com.example.utils.QrCodeUtils.extractInviteCode("lifetrack://join?code=ab12cd"))
    assertEquals("XYZ987", com.example.utils.QrCodeUtils.extractInviteCode(" xyz987 "))
  }

  @Test
  fun duration_and_distance_formatting_work() {
    assertEquals("1h 5m", com.example.utils.Formatters.formatDuration(3_900_000L))
    assertEquals("2.50 km", com.example.utils.Formatters.formatDistanceMeters(2500f))
    assertEquals("350 m", com.example.utils.Formatters.formatDistanceMeters(350f))
  }
}
