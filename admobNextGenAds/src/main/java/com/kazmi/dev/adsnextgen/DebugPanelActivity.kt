package com.kazmi.dev.adsnextgen

import android.app.Activity
import android.os.Bundle
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * Created by Kazmi Dev.
 *
 * Built-in debug screen: SDK and consent state, ad ids, the latest ad events and buttons to
 * reset consent or show the consent and privacy forms. Open it with [AdsManager.openDebugPanel]
 * after setting [AdsConfig.debugPanel] to true.
 */
class DebugPanelActivity : Activity() {

    private lateinit var report: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (16 * resources.displayMetrics.density).toInt()
        report = TextView(this).apply { setTextIsSelectable(true) }

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
            addView(button("Refresh") { refresh() })
            addView(button("Reset consent") { AdsManager.resetConsent(this@DebugPanelActivity); refresh() })
            addView(button("Show consent form") { AdsManager.showConsentForm(this@DebugPanelActivity) { refresh() } })
            addView(button("Show privacy options") {
                if (AdsManager.isPrivacyOptionsRequired(this@DebugPanelActivity)) {
                    AdsManager.showPrivacyOptions(this@DebugPanelActivity) { refresh() }
                }
            })
            addView(report)
        }
        setContentView(ScrollView(this).apply {
            fitsSystemWindows = true
            addView(content, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        })
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun button(label: String, onClick: () -> Unit) = Button(this).apply {
        text = label
        setOnClickListener { onClick() }
    }

    private fun refresh() {
        val config = AdsManager.config
        report.text = buildString {
            appendLine("SDK initialized: ${AdsManager.isInitialized.value}")
            appendLine("Ads enabled: ${AdsManager.isAdsEnabled}")
            appendLine("Internet: ${Connectivity.isConnected}")
            appendLine("Full-screen showing: ${AdsManager.isFullScreenAdShowing}")
            appendLine("Consent status: ${AdsManager.consentStatus(this@DebugPanelActivity)}")
            appendLine("Can request ads: ${AdsManager.canRequestAds(this@DebugPanelActivity)}")
            appendLine("Privacy options required: ${AdsManager.isPrivacyOptionsRequired(this@DebugPanelActivity)}")
            appendLine("Consent debug geography: ${config.consent.debugGeography}")
            appendLine()
            appendLine("App id: ${config.appId}")
            appendLine("Interstitial: ${config.interstitialId}")
            appendLine("Rewarded: ${config.rewardedId}")
            appendLine("Rewarded interstitial: ${config.rewardedInterstitialId}")
            appendLine("App open: ${config.appOpenId}")
            appendLine("Banner: ${config.bannerId}")
            appendLine("Native: ${config.nativeId}")
            appendLine()
            appendLine("Latest events (newest first):")
            AdsEvents.recent.asReversed().forEach {
                appendLine("${it.format} ${it.adUnitId.substringAfterLast('/')} ${it.event}")
            }
        }
    }
}
