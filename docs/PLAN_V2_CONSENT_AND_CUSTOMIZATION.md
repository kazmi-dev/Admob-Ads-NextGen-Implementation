# Plan v2.1: Consent debugging and customization gaps

Status: **approved and implemented** (not released, not tested on a device).
Target release: `3.0.0` (`requestConsent` was removed instead of deprecated).

## Decisions taken
- Consent debug options exist but default to real behavior; they only work in debuggable builds.
- Deprecated SDK methods are not used: `TagForChildDirected` / `TagForUnderAgeOfConsent` are replaced by `ageRestriction`, and `DEBUG_GEOGRAPHY_NOT_EEA` is not exposed.
- Everything configurable at init, with Google defaults when unset.
- Debug panel is part of the library (`DebugPanelActivity`), enabled by `AdsConfig.debugPanel`.
- All ad callbacks are available per call and also through `AdsManager.events` (a `SharedFlow` of format, ad unit id and event).
- Not done: placeholder while loading, banner auto-refresh timer, orientation-specific inline sizes, per-call targeting, Ad Inspector, immersive mode and ad persistence (not verified in the SDK), native corner radius, `responseInfo` on loaded banner and native ads (not exposed by the SDK type).

Every API name below was checked against `reference/ads-mobile-sdk-1.7.0-api.txt` (Ads SDK) or `javap` of `user-messaging-platform:4.0.0` (UMP). Items marked **verify** could not be confirmed from the binaries and need a device or a second look before they ship.

---

## Part A. Consent (UMP / GDPR) controls

### A.1 The problem today
`ConsentManager.gather()` always builds `ConsentRequestParameters.Builder().build()`. So:
- there is no way to simulate the EEA or a US state, so the form never shows outside those regions;
- there is no way to reset consent, so once it is answered the form never shows again;
- there is no way to skip the form for a build, or to read the consent state;
- a failed form load is silently skipped, and the app cannot tell why;
- the under-age flag and the AdMob app id for consent are not settable.

### A.2 What UMP 4.0.0 offers (verified)
| Need | Exact API |
|---|---|
| Simulate a region | `ConsentDebugSettings.Builder(context).setDebugGeography(...)` with `DEBUG_GEOGRAPHY_DISABLED`, `_EEA`, `_NOT_EEA`, `_REGULATED_US_STATE`, `_OTHER` |
| Register a test device | `ConsentDebugSettings.Builder.addTestDeviceHashedId(hashedId)` |
| Force test behavior on any device | `ConsentDebugSettings.Builder.setForceTesting(boolean)` |
| Attach debug settings | `ConsentRequestParameters.Builder().setConsentDebugSettings(...)` |
| Under-age users | `ConsentRequestParameters.Builder().setTagForUnderAgeOfConsent(boolean)` |
| App id / sync id | `setAdMobAppId(...)`, `setConsentSyncId(...)` |
| Reset saved consent | `ConsentInformation.reset()` |
| Read state | `getConsentStatus()` (`UNKNOWN`, `NOT_REQUIRED`, `REQUIRED`, `OBTAINED`), `canRequestAds()`, `isConsentFormAvailable()`, `getPrivacyOptionsRequirementStatus()` |
| Error codes | `FormError.ErrorCode`: `INTERNAL_ERROR`, `INTERNET_ERROR`, `INVALID_OPERATION`, `TIME_OUT` |

Debug settings only take effect in a **debug build** or on a registered test device. The hashed test device id is printed in Logcat by UMP on the first request (tag `UserMessagingPlatform`).

### A.3 Proposed public API
New data class passed through `AdsConfig` (one new field, default keeps today's behavior):

```kotlin
data class ConsentConfig(
    val enabled: Boolean = true,                 // replaces AdsConfig.requestConsent
    val debugGeography: ConsentGeography = ConsentGeography.DISABLED,
    val testDeviceHashedIds: List<String> = emptyList(),
    val forceTesting: Boolean = false,
    val resetOnStart: Boolean = false,           // calls ConsentInformation.reset() before the request
    val tagForUnderAgeOfConsent: Boolean = false,
    val onError: ((ConsentError) -> Unit)? = null // optional, so failures are visible
)

enum class ConsentGeography { DISABLED, EEA, NOT_EEA, REGULATED_US_STATE, OTHER }
```

`AdsConfig.requestConsent` stays (deprecated, maps to `consent.enabled`) so existing apps compile.

Runtime functions on `AdsManager`, usable from a debug/settings screen:

| Function | Purpose |
|---|---|
| `consentStatus(context): ConsentStatus` | `UNKNOWN / NOT_REQUIRED / REQUIRED / OBTAINED` |
| `canRequestAds(context): Boolean` | Same value the SDK start is gated on |
| `resetConsent(context)` | `ConsentInformation.reset()`; the form shows again at the next start |
| `showConsentForm(activity, onDone)` | Re-run the consent flow on demand (debug button) |
| `isPrivacyOptionsRequired` / `showPrivacyOptions` | Already exist, unchanged |

Typical use:
```kotlin
AdsConfig(
    consent = ConsentConfig(
        debugGeography = if (BuildConfig.DEBUG) ConsentGeography.EEA else ConsentGeography.DISABLED,
        testDeviceHashedIds = listOf("YOUR_HASHED_ID"),
        resetOnStart = BuildConfig.DEBUG
    )
)
```
Safety rule inside the library: debug geography, `forceTesting` and `resetOnStart` are **ignored when the host app is not debuggable** (`ApplicationInfo.FLAG_DEBUGGABLE`), so a forgotten flag can never ship to production users.

### A.4 Behavior fixes bundled in
1. **Retry:** if the consent info update fails (`INTERNET_ERROR`, `TIME_OUT`), ads still start only when `canRequestAds()` is true from an earlier session; otherwise start as today. The failure is reported through `onError` and logged.
2. **No hang:** wrap the whole consent step in an overall timeout (default 15 s, configurable) so a stuck form can never block ads or `awaitInitialized`.
3. **State flow:** expose `consentState: StateFlow<ConsentState>` so UI can react (hide an "Ads settings" row when not required).

### A.5 Risks
- GDPR/UMP behavior with debug geography needs a **real device or emulator test**; I cannot run it here.
- Under-age tagging has policy impact (Families / COPPA). It will be opt-in with a README warning, never defaulted.

---

## Part B. Research: what else can be customized (gaps in what we built)

Ranked by value. "Have" means already in the library.

### B.1 Global request configuration (`RequestConfiguration.Builder`) — biggest gap
We only pass `setTestDeviceIds`. The SDK also supports:

| Option | Exact API | Why it matters |
|---|---|---|
| Child-directed | `setTagForChildDirectedTreatment(TAG_FOR_CHILD_DIRECTED_TREATMENT_TRUE/FALSE/UNSPECIFIED)` | COPPA compliance for kids apps |
| Under age of consent | `setTagForUnderAgeOfConsent(...)` | GDPR under-age |
| Age restricted | `setAgeRestrictedTreatment(AgeRestrictedTreatment.CHILD / TEEN / UNSPECIFIED)` | New in Next-Gen |
| Max content rating | `setMaxAdContentRating(MAX_AD_CONTENT_RATING_G / PG / T / MA)` | Filter mature ads |
| Personalization | `setPublisherPrivacyPersonalizationState(DEFAULT / ENABLED / DISABLED)` | Publisher-level personalized-ads switch |
| Coarse location | `setCoarseLocationCollectionEnabled(boolean)` | Privacy |

Plan: add `RequestOptions` to `AdsConfig` with these fields, plus `AdsManager.updateRequestOptions(...)` for runtime changes.

### B.2 Initialization options
- `InitializationConfig.Builder.setExtras(Bundle)` and `disableSdkCrashReporting()` (privacy-minded teams).
- `disableMediationAdapterInitialization` (listed in plan v5 section 13): useful for AdMob-only apps that want faster start. Add as `AdsConfig.disableMediation`.

### B.3 Banner customization (answers "what else can banner do")
| Gap | Exact API | Plan |
|---|---|---|
| **Auto-refresh events** | `BannerAdRefreshCallback.onAdRefreshed / onAdFailedToRefresh` | Add `BannerEvent.Refreshed` and `RefreshFailed(error)` (today a failed refresh is invisible) |
| **Manual reload** | `AdView.loadAd` again | Public `reload()` plus optional `refreshIntervalSeconds` driven by our own timer (policy: not below 30 s) |
| **Orientation-specific sizes** | `getPortrait/LandscapeAnchoredAdaptiveBannerAdSize`, `getLargePortrait/LandscapeAnchoredAdaptiveBannerAdSize`, `getPortrait/LandscapeInlineAdaptiveBannerAdSize` | Add `BannerSize.ANCHORED_ADAPTIVE_PORTRAIT/LANDSCAPE` (+ large variants) so apps can lock an orientation |
| **Inline adaptive max height** | `getInlineAdaptiveBannerAdSize(width, maxHeight)` | New attribute `adsMaxHeightDp`; today the height is Google's default |
| **Large anchored adaptive** | `getLargeAnchoredAdaptiveBannerAdSize` | Have (this is the default anchored size). Expose a normal vs large choice |
| **Multiple sizes in one request** | `BannerAdRequest.Builder(adUnitId, List<AdSize>)` | `sizes: List<BannerSize>` for apps that allow several |
| **Video options** | `setVideoOptions(VideoOptions)` with `setStartMuted`, `setCustomControlsRequested` | Add `startMuted` |
| **Manual impression** | `setManualImpressionEnabled(true)` plus `BannerAd.recordManualImpression()` | Advanced; add `manualImpression` flag |
| **Collapsible check** | `BannerAd.isCollapsible()` | Use it to log/emit whether the collapsible request was honored, which also **verifies** our `collapsible` extra on a device |
| **Placeholder while loading** | n/a (view-level) | Optional `adsShowPlaceholder` (reserve the height so the layout does not jump; shimmer optional) |
| **Content hints** | `setContentUrl`, `setNeighboringContentUrls`, `addKeyword`, `putCustomTargeting`, `setPublisherProvidedId`, `setPlacementId` | See B.4 |
| **App events** | `BannerAdEventCallback.onAppEvent(name, data)` | Add `BannerEvent.AppEvent(name, data)` |
| **Response info** | `BannerAd.getResponseInfo()` | Add `responseInfo` to `Loaded` for debugging (which network served) |

### B.4 Request-level targeting (applies to every format)
Add one shared `AdTargeting` object, usable in config (global) and per call (override):
`keywords`, `contentUrl`, `neighboringContentUrls`, `categoryExclusions`, `customTargeting`, `publisherProvidedId`, `placementId`, `requestAgent`. All exist on `BaseRequestBuilder` (verified), so one helper applies them to Interstitial, Rewarded, Rewarded Interstitial, App Open, Banner and Native with no per-format duplication.

### B.5 Native
| Gap | Exact API | Plan |
|---|---|---|
| Media aspect ratio | `setMediaAspectRatio(ANY / LANDSCAPE / PORTRAIT / SQUARE)` | Per-template default plus override |
| AdChoices corner | `setAdChoicesPlacement(TOP_LEFT / TOP_RIGHT / BOTTOM_LEFT / BOTTOM_RIGHT)` | Attribute `adsAdChoicesPlacement` |
| Video options | `setVideoOptions(startMuted, customControls)` | `startMuted` |
| Image downloading | `disableImageDownloading()` | Advanced |
| Ad persistence | `setAdPersistenceEnabled()` (native and App Open) | **verify** semantics before exposing |
| Click gesture | `enableCustomClickGestureDirection(direction, tapsAllowed)` | Skip for now (rarely used, policy-sensitive) |
| Theming | Colors only today | Add `adsNativeCornerRadius`, button color attributes in XML and parameters in Compose |

### B.6 Full-screen formats
- **Immersive mode:** `setImmersiveMode(boolean)` exists on the full-screen ads (seen in the dump). Add `immersiveMode` to show calls. **verify** which classes expose it.
- **Persistence:** `AppOpenAdRequest.Builder.setAdPersistenceEnabled()` exists; evaluate for App Open cold starts. **verify**.
- **Preload buffer size:** `preloadX(count)` exists. Add `preloadCallback` events (`onAdPreloaded`, `onAdsExhausted`, `onAdFailedToPreload`) as an optional listener so apps can see the buffer state.
- **Server-side verification for rewarded** (`userId`, `customData`): no matching method found in the dump, so **not planned** until confirmed.

### B.7 Developer tooling
- **Ad Inspector:** the SDK has `OnAdInspectorClosedListener` / `AdInspectorError` (`NOT_IN_TEST_MODE`, `ALREADY_OPEN`, ...), but the opener method was not found in the dump. **verify** the exact entry point, then expose `AdsManager.openAdInspector(activity)`.
- **Debug logger:** `AdsConfig.logging: Boolean` printing every request, result, timeout and consent step with one tag (`KazmiAds`). It helps a lot now that on-device testing is the main risk.
- **Debug panel (optional, stretch):** a small activity listing consent status, SDK state, preload counts. Only if you want it.

---

## Part C. Implementation phases

| Phase | Work | Files (new or changed) | Done when |
|---|---|---|---|
| 10 | `ConsentConfig`, debug geography, test devices, force testing, reset, debuggable-only guard, timeout, `consentStatus / resetConsent / showConsentForm`, `consentState` | `ConsentManager.kt`, `ConsentConfig.kt` (new), `AdsConfig.kt`, `AdsManager.kt` | Builds; guard unit-tested; README section "Testing consent" |
| 11 | `RequestOptions` (B.1) and init options (B.2) | `AdsConfig.kt`, `AdsManager.kt` | Builds; applied at `initialize` |
| 12 | Shared `AdTargeting` (B.4) applied to all request builders | `AdTargeting.kt` (new), the six managers/views | One helper, no duplicated builder code |
| 13 | Banner upgrades: refresh callback and reload, orientation/large sizes, max height, multiple sizes, startMuted, collapsible verification, app events, placeholder (B.3) | `AdsBannerView.kt`, `BannerTypes.kt`, `attrs.xml`, Compose `BannerAd` | Builds in XML and Compose |
| 14 | Native upgrades (B.5) | `AdsNativeView.kt`, `NativeAdManager.kt`, `NativeTypes.kt`, `attrs.xml`, Compose | Builds |
| 15 | Full-screen extras (B.6) and tooling: logger, Ad Inspector, preload callback (B.7) | managers, `AdsManager.kt` | Builds |
| 16 | Unit tests (consent guard, config mapping, timeout, priority) + README/doc update, version `2.1.0`, release and JitPack check | tests, `README.md`, `gradle.properties` | `assembleRelease` and the JitPack command pass |

Order matters: Phase 10 first (your blocker), then the rest in order. Each phase is a separate commit on one branch and one PR per two phases at most, so you can review in small pieces.

## Part D. Decisions needed from you

1. **Consent API:** approve `ConsentConfig` as designed in A.3 (including the debuggable-only guard)? Alternatively a flat set of `AdsConfig` fields.
2. **Scope:** do all of Parts B.1–B.7, or only a subset? Suggested minimum: Phase 10, 11, 12 and the banner items **refresh events, orientation sizes, max height, collapsible check**.
3. **Debug panel (B.7):** include the optional activity, or skip it?
4. **Deprecating `requestConsent`:** keep it working with `@Deprecated`, or remove it (breaking, would be `3.0.0`)? Recommended: keep and deprecate.
5. **Device testing:** you will need to test Phase 10 on a phone or emulator with a hashed test device id. I can write the exact steps in the README.

## What I could not verify
- Collapsible banner behavior with the `collapsible` extra (will be checked through `isCollapsible()` on a device).
- The Ad Inspector opener name, immersive-mode availability per format, and ad persistence semantics.
- Everything in Part A at runtime: I can compile it, but the consent form itself needs a device.
