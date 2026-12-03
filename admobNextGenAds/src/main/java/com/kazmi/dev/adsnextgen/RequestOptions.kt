package com.kazmi.dev.adsnextgen

import com.google.android.libraries.ads.mobile.sdk.common.AgeRestrictedTreatment
import com.google.android.libraries.ads.mobile.sdk.common.BaseRequestBuilder
import com.google.android.libraries.ads.mobile.sdk.common.RequestConfiguration

enum class AgeRestriction { CHILD, TEEN }
enum class ContentRating { G, PG, T, MA }
enum class Personalization { ENABLED, DISABLED }

/**
 * Created by Kazmi Dev.
 *
 * Global request settings. Every field is null by default, which leaves the Google default
 * untouched; only the fields you set are sent to the SDK.
 */
data class RequestOptions(
    val ageRestriction: AgeRestriction? = null,
    val maxContentRating: ContentRating? = null,
    val personalization: Personalization? = null,
    val coarseLocation: Boolean? = null
)

/**
 * Created by Kazmi Dev.
 *
 * Targeting added to every ad request of every format. Empty by default. Change it at runtime
 * through [AdsManager.targeting]; it applies to requests made afterwards.
 */
data class AdTargeting(
    val keywords: Set<String> = emptySet(),
    val contentUrl: String? = null,
    val neighboringContentUrls: Set<String> = emptySet(),
    val categoryExclusions: Set<String> = emptySet(),
    val customTargeting: Map<String, String> = emptyMap(),
    val publisherProvidedId: String? = null,
    val placementId: Long? = null,
    val requestAgent: String? = null
)

internal fun RequestOptions.applyTo(builder: RequestConfiguration.Builder) {
    ageRestriction?.let {
        builder.setAgeRestrictedTreatment(
            if (it == AgeRestriction.CHILD) AgeRestrictedTreatment.CHILD else AgeRestrictedTreatment.TEEN
        )
    }
    maxContentRating?.let {
        builder.setMaxAdContentRating(
            when (it) {
                ContentRating.G -> RequestConfiguration.MaxAdContentRating.MAX_AD_CONTENT_RATING_G
                ContentRating.PG -> RequestConfiguration.MaxAdContentRating.MAX_AD_CONTENT_RATING_PG
                ContentRating.T -> RequestConfiguration.MaxAdContentRating.MAX_AD_CONTENT_RATING_T
                ContentRating.MA -> RequestConfiguration.MaxAdContentRating.MAX_AD_CONTENT_RATING_MA
            }
        )
    }
    personalization?.let {
        builder.setPublisherPrivacyPersonalizationState(
            if (it == Personalization.ENABLED) RequestConfiguration.PublisherPrivacyPersonalizationState.ENABLED
            else RequestConfiguration.PublisherPrivacyPersonalizationState.DISABLED
        )
    }
    coarseLocation?.let(builder::setCoarseLocationCollectionEnabled)
}

internal fun <B : BaseRequestBuilder<B>> B.applyTargeting(targeting: AdTargeting = AdsManager.targeting): B {
    targeting.keywords.forEach { addKeyword(it) }
    targeting.contentUrl?.let { setContentUrl(it) }
    if (targeting.neighboringContentUrls.isNotEmpty()) setNeighboringContentUrls(targeting.neighboringContentUrls)
    targeting.categoryExclusions.forEach { addCategoryExclusion(it) }
    targeting.customTargeting.forEach { (key, value) -> putCustomTargeting(key, value) }
    targeting.publisherProvidedId?.let { setPublisherProvidedId(it) }
    targeting.placementId?.let { setPlacementId(it) }
    targeting.requestAgent?.let { setRequestAgent(it) }
    return this
}
