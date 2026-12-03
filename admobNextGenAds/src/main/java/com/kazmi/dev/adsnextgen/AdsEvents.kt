package com.kazmi.dev.adsnextgen

import android.util.Log
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

enum class AdFormat { INTERSTITIAL, REWARDED, REWARDED_INTERSTITIAL, APP_OPEN, BANNER, NATIVE }

/**
 * Created by Kazmi Dev.
 *
 * One event from any ad of the app, with its format and ad unit id. Collect
 * [AdsManager.events] once (analytics, revenue logging) instead of wiring every ad.
 */
data class AdsEvent(val format: AdFormat, val adUnitId: String, val event: AdEvent)

internal object AdsLog {
    fun d(message: String) {
        if (AdsManager.config.logging) Log.d("KazmiAds", message)
    }
}

internal object AdsEvents {

    private const val RECENT_LIMIT = 50

    private val mutableFlow = MutableSharedFlow<AdsEvent>(
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    private val history = ArrayDeque<AdsEvent>()

    val flow: SharedFlow<AdsEvent> = mutableFlow.asSharedFlow()
    val recent: List<AdsEvent> get() = history.toList()

    fun emit(format: AdFormat, adUnitId: String, event: AdEvent) {
        val item = AdsEvent(format, adUnitId, event)
        if (history.size == RECENT_LIMIT) history.removeFirst()
        history.addLast(item)
        mutableFlow.tryEmit(item)
        AdsLog.d("$format ${adUnitId.substringAfterLast('/')} -> $event")
    }
}
