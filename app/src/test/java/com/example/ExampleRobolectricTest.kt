package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("LifeTrack", appName)
  }

  @Test
  fun `pin hashing and verification works`() {
    val salt = com.example.utils.PinSecurityHelper.generateSalt()
    val hash = com.example.utils.PinSecurityHelper.hashPin("2580", salt)
    org.junit.Assert.assertTrue(com.example.utils.PinSecurityHelper.verifyPin("2580", salt, hash))
    org.junit.Assert.assertFalse(com.example.utils.PinSecurityHelper.verifyPin("0000", salt, hash))
  }

  @Test
  fun `domain and invite extraction work`() {
    assertEquals("wikipedia.org", com.example.utils.Formatters.extractDomain("https://www.wikipedia.org/wiki/GPS"))
    assertEquals("AB12CD", com.example.utils.QrCodeUtils.extractInviteCode("lifetrack://join?code=ab12cd"))
  }
}
