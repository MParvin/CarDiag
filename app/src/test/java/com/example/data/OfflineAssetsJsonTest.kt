package com.example.data

import com.example.model.DtcDictionaryFile
import com.example.model.VehicleProfile
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineAssetsJsonTest {

  private val moshi = Moshi.Builder()
    .addLast(KotlinJsonAdapterFactory())
    .build()

  private fun resolveAssetFile(name: String): File {
    val direct = File("src/main/assets/$name")
    if (direct.exists()) return direct
    return File("app/src/main/assets/$name")
  }

  @Test
  fun `dena_plus_profile json parses cleanly`() {
    val file = resolveAssetFile("dena_plus_profile.json")
    assertTrue("Expected dena_plus_profile.json at ${file.path}", file.exists())

    val profile = moshi.adapter(VehicleProfile::class.java).fromJson(file.readText())
    assertNotNull(profile)
    assertEquals("دنا پلاس", profile!!.displayNameFa)
    assertEquals("ATSP0", profile.defaultProtocol)
    assertTrue(profile.supportedProtocols.any { it.code == "ATSP6" })
    assertTrue(profile.customPids.isNotEmpty())
  }

  @Test
  fun `dtc_dictionary json parses cleanly and covers key codes`() {
    val file = resolveAssetFile("dtc_dictionary.json")
    assertTrue("Expected dtc_dictionary.json at ${file.path}", file.exists())

    val dictFile = moshi.adapter(DtcDictionaryFile::class.java).fromJson(file.readText())
    assertNotNull(dictFile)
    val codes = dictFile!!.codes.associateBy { it.code }
    assertTrue(codes.containsKey("P0300"))
    assertTrue(codes.containsKey("P0115"))
    assertTrue(codes.containsKey("U0100"))
    assertTrue(codes["P0300"]!!.titleFa.isNotBlank())
  }
}
