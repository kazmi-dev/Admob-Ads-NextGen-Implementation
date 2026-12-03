package com.kazmi.dev.adsnextgen

import android.app.Activity
import android.content.Context
import android.content.pm.ApplicationInfo
import com.google.android.ump.ConsentDebugSettings
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.FormError
import com.google.android.ump.UserMessagingPlatform
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * Created by Kazmi Dev.
 *
 * UMP consent flow. [gather] returns true when ads may be initialized. A consent failure is
 * reported and skipped so ads still initialize; only a refused consent returns false.
 */
internal object ConsentManager {

    private class Update(val error: ConsentError?)

    suspend fun gather(activity: Activity, config: ConsentConfig): Boolean {
        val information = UserMessagingPlatform.getConsentInformation(activity)
        val debuggable = activity.isDebuggable()
        if (debuggable && config.resetOnStart) information.reset()

        val update = withTimeoutOrNull(config.timeoutMillis) {
            requestUpdate(activity, information, config, debuggable)
        }
        if (update == null) return skip(config, ConsentError(FormError.ErrorCode.TIME_OUT, "Consent info update timed out"))
        update.error?.let { return skip(config, it) }
        return showFormIfRequired(activity, information, config)
    }

    fun status(context: Context): ConsentStatus =
        when (UserMessagingPlatform.getConsentInformation(context).consentStatus) {
            ConsentInformation.ConsentStatus.NOT_REQUIRED -> ConsentStatus.NOT_REQUIRED
            ConsentInformation.ConsentStatus.REQUIRED -> ConsentStatus.REQUIRED
            ConsentInformation.ConsentStatus.OBTAINED -> ConsentStatus.OBTAINED
            else -> ConsentStatus.UNKNOWN
        }

    fun canRequestAds(context: Context): Boolean =
        UserMessagingPlatform.getConsentInformation(context).canRequestAds()

    fun reset(context: Context) = UserMessagingPlatform.getConsentInformation(context).reset()

    fun isPrivacyOptionsRequired(context: Context): Boolean =
        UserMessagingPlatform.getConsentInformation(context).privacyOptionsRequirementStatus ==
            ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED

    fun showPrivacyOptions(activity: Activity, onDismissed: () -> Unit) {
        UserMessagingPlatform.showPrivacyOptionsForm(activity) { onDismissed() }
    }

    private suspend fun requestUpdate(
        activity: Activity,
        information: ConsentInformation,
        config: ConsentConfig,
        debuggable: Boolean
    ): Update = suspendCancellableCoroutine { continuation ->
        information.requestConsentInfoUpdate(
            activity,
            buildParameters(activity, config, debuggable),
            { continuation.resume(Update(null)) },
            { continuation.resume(Update(it.toConsentError())) }
        )
    }

    private suspend fun showFormIfRequired(
        activity: Activity,
        information: ConsentInformation,
        config: ConsentConfig
    ): Boolean = suspendCancellableCoroutine { continuation ->
        UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { error ->
            error?.let { report(config, it.toConsentError()) }
            continuation.resume(error != null || information.canRequestAds())
        }
    }

    private fun buildParameters(activity: Activity, config: ConsentConfig, debuggable: Boolean): ConsentRequestParameters {
        val builder = ConsentRequestParameters.Builder()
            .setTagForUnderAgeOfConsent(config.tagForUnderAgeOfConsent)
        config.adMobAppId?.let(builder::setAdMobAppId)
        config.consentSyncId?.let(builder::setConsentSyncId)

        val useDebug = debuggable && (config.debugGeography != ConsentGeography.DISABLED ||
            config.testDeviceHashedIds.isNotEmpty() || config.forceTesting)
        if (useDebug) {
            val debug = ConsentDebugSettings.Builder(activity)
                .setDebugGeography(config.debugGeography.toUmp())
                .setForceTesting(config.forceTesting)
            config.testDeviceHashedIds.forEach { debug.addTestDeviceHashedId(it) }
            builder.setConsentDebugSettings(debug.build())
        }
        return builder.build()
    }

    private fun skip(config: ConsentConfig, error: ConsentError): Boolean {
        report(config, error)
        return true
    }

    private fun report(config: ConsentConfig, error: ConsentError) {
        AdsLog.d("Consent error ${error.code}: ${error.message}")
        config.onError?.invoke(error)
    }

    private fun Activity.isDebuggable() = applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0

    private fun FormError.toConsentError() = ConsentError(errorCode, message)

    private fun ConsentGeography.toUmp() = when (this) {
        ConsentGeography.DISABLED -> ConsentDebugSettings.DebugGeography.DEBUG_GEOGRAPHY_DISABLED
        ConsentGeography.EEA -> ConsentDebugSettings.DebugGeography.DEBUG_GEOGRAPHY_EEA
        ConsentGeography.REGULATED_US_STATE -> ConsentDebugSettings.DebugGeography.DEBUG_GEOGRAPHY_REGULATED_US_STATE
        ConsentGeography.OTHER -> ConsentDebugSettings.DebugGeography.DEBUG_GEOGRAPHY_OTHER
    }
}
