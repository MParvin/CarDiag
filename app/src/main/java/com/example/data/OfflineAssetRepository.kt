package com.example.data

import android.content.Context
import com.example.model.DtcDictionaryEntry
import com.example.model.DtcDictionaryFile
import com.example.model.ResolvedDtc
import com.example.model.VehicleProfile
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class OfflineAssetRepository(private val context: Context) {

  private val moshi: Moshi = Moshi.Builder()
    .addLast(KotlinJsonAdapterFactory())
    .build()

  @Volatile
  private var cachedProfile: VehicleProfile? = null

  @Volatile
  private var cachedDtcMap: Map<String, DtcDictionaryEntry>? = null

  suspend fun loadDefaultDenaPlusProfile(): VehicleProfile = withContext(Dispatchers.IO) {
    cachedProfile?.let { return@withContext it }
    val json = context.assets.open("dena_plus_profile.json").bufferedReader().use { it.readText() }
    val adapter = moshi.adapter(VehicleProfile::class.java)
    val parsed = adapter.fromJson(json)
      ?: error("Failed to parse bundled dena_plus_profile.json")
    cachedProfile = parsed
    parsed
  }

  suspend fun loadDtcDictionary(): Map<String, DtcDictionaryEntry> = withContext(Dispatchers.IO) {
    cachedDtcMap?.let { return@withContext it }
    val json = context.assets.open("dtc_dictionary.json").bufferedReader().use { it.readText() }
    val adapter = moshi.adapter(DtcDictionaryFile::class.java)
    val parsed = adapter.fromJson(json)
      ?: error("Failed to parse bundled dtc_dictionary.json")
    val map = parsed.codes.associateBy { it.code.uppercase() }
    cachedDtcMap = map
    map
  }

  suspend fun resolveDtc(code: String): ResolvedDtc {
    val normalized = code.trim().uppercase()
    val dictionary = loadDtcDictionary()
    val entry = dictionary[normalized]
    return if (entry != null) {
      ResolvedDtc(
        code = normalized,
        system = entry.system,
        severity = entry.severity,
        titleEn = entry.titleEn,
        titleFa = entry.titleFa,
        hintFa = entry.hintFa,
        isKnownInDictionary = true
      )
    } else {
      val systemGuess = when (normalized.firstOrNull()) {
        'P' -> "Powertrain (Generic/Manufacturer)"
        'C' -> "Chassis"
        'B' -> "Body"
        'U' -> "Network / CAN Bus"
        else -> "OBD-II Fault"
      }
      ResolvedDtc(
        code = normalized,
        system = systemGuess,
        severity = "UNKNOWN",
        titleEn = "Code not in bundled offline dictionary",
        titleFa = "کد خطا در دیتابیس آفلاین نسخه اول ثبت نشده است",
        hintFa = "برای بررسی دقیق‌تر می‌توانید کد $normalized را در ترمینال یا دفترچه سرویس دنا پلاس چک کنید.",
        isKnownInDictionary = false
      )
    }
  }
}
