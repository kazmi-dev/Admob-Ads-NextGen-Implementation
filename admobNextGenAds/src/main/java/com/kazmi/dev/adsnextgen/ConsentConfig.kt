package com.kazmi.dev.adsnextgen

/** Region the consent form should behave as. Only honored in debuggable builds. */
enum class ConsentGeography { DISABLED, EEA, REGULATED_US_STATE, OTHER }

/** Consent state reported by the UMP SDK. */
enum class ConsentStatus { UNKNOWN, NOT_REQUIRED, REQUIRED, OBTAINED }

/** A UMP failure. [code] is a `FormError.ErrorCode` value. */
data class ConsentError(val code: Int, val message: String)

/**
 * Created by Kazmi Dev.
 *
 * UMP (GDPR) consent settings. The defaults are the real production behavior.
 * [debugGeography], [testDeviceHashedIds], [forceTesting] and [resetOnStart] only work in a
 * debuggable build and are ignored otherwise, so they can never reach production users.
 *
 * @param enabled run the consent flow before the SDK starts.
 * @param debugGeography simulate a region (needs a registered test device or an emulator).
 * @param testDeviceHashedIds hashed ids printed in Logcat by the UMP SDK.
 * @param forceTesting treat every device as a test device.
 * @param resetOnStart clear saved consent so the form shows again on every start.
 * @param tagForUnderAgeOfConsent tag requests as coming from users under the age of consent.
 * @param adMobAppId optional AdMob app id passed to UMP.
 * @param consentSyncId optional id to sync consent across the app's platforms.
 * @param timeoutMillis longest wait for the consent info update (the form itself never times out).
 * @param onError called with every consent failure; ads still start after a failure.
 */
data class ConsentConfig(
    val enabled: Boolean = true,
    val debugGeography: ConsentGeography = ConsentGeography.DISABLED,
    val testDeviceHashedIds: List<String> = emptyList(),
    val forceTesting: Boolean = false,
    val resetOnStart: Boolean = false,
    val tagForUnderAgeOfConsent: Boolean = false,
    val adMobAppId: String? = null,
    val consentSyncId: String? = null,
    val timeoutMillis: Long = 15_000L,
    val onError: ((ConsentError) -> Unit)? = null
)
