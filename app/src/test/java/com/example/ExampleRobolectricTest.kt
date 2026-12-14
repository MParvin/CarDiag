package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.OfflineAssetRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `app name and offline Dena Plus assets load cleanly`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    assertEquals("Dena Diag", context.getString(R.string.app_name))

    val repo = OfflineAssetRepository(context)
    val profile = repo.loadDefaultDenaPlusProfile()
    assertEquals("دنا پلاس", profile.displayNameFa)
    assertEquals("ATSP0", profile.defaultProtocol)

    val dict = repo.loadDtcDictionary()
    assertTrue(dict.containsKey("P0300"))
    val resolved = repo.resolveDtc("P0115")
    assertTrue(resolved.isKnownInDictionary)
    assertTrue(resolved.titleFa.isNotBlank())
  }
}
