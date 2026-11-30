package app.morphe.patches.vtmgo

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.fieldAccess
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode

/**
 * The player asks this factory whether the current video carries ad configuration.
 * Returning false makes ExoPlayerPlayer install no AdsProvider at all, which disables
 * FreeWheel client-side ads, MediaTailor SSAI and the ad tracking URL follow-up.
 */
internal object AdsProviderFactoryCanProvideForFingerprint : Fingerprint(
    definingClass = "Lnet/persgroep/popcorn/ads/AdsProviderFactoryImpl;",
    name = "canProvideFor",
    returnType = "Z",
    accessFlags = listOf(AccessFlags.PUBLIC),
    parameters = listOf(
        "Lnet/persgroep/popcorn/player/Player\$Video;",
        "Lnet/persgroep/popcorn/player/Player\$Video\$Stream;"
    )
)

/** DPG Snowplow tracking SDK entry point for every tracked event. */
internal object TrackingSdkTrackFingerprint : Fingerprint(
    definingClass = "Lbe/persgroep/tracking/TrackingSDK;",
    name = "track",
    returnType = "V",
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.FINAL),
    parameters = listOf("Lbe/persgroep/tracking/base/model/TrackingEvent;")
)

/** Mux core static dispatcher; all video analytics beacons leave through here. */
internal object MuxDispatchDataEventFingerprint : Fingerprint(
    definingClass = "Lcom/mux/stats/sdk/core/Core;",
    name = "dispatchDataEvent",
    returnType = "V",
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.STATIC),
    parameters = listOf("Lcom/mux/stats/sdk/core/events/data/DataEvent;")
)

/** Gemius audience / netpanel measurement events. */
internal object GemiusBaseEventSendEventFingerprint : Fingerprint(
    definingClass = "Lcom/gemius/sdk/audience/BaseEvent;",
    name = "sendEvent",
    returnType = "V",
    accessFlags = listOf(AccessFlags.PUBLIC),
    parameters = listOf()
)

/** Gemius in-stream measurement sender. */
internal object GemiusAudienceEventSenderFingerprint : Fingerprint(
    definingClass = "Lcom/gemius/sdk/stream/internal/AudienceEventSenderImpl;",
    name = "sendEvent",
    returnType = "V",
    accessFlags = listOf(AccessFlags.PUBLIC),
    parameters = listOf("Lcom/gemius/sdk/audience/AudienceEvent;")
)

/**
 * Compares the backend's minimum required version against the installed version and
 * raises LfvpError.ForcedUpdate when the backend version wins, which the startup
 * sequence turns into the blocking "update your app" screen.
 */
internal object ShouldForceUpdateShouldUpdateFingerprint : Fingerprint(
    definingClass =
        "Lbe/persgroep/lfvp/common/presentation/ShouldForceUpdateInteractorKt\$shouldForceUpdateInteractor\$1;",
    name = "shouldUpdate",
    returnType = "Ljava/lang/Object;",
    parameters = listOf("Lkotlin/coroutines/jvm/internal/ContinuationImpl;")
)

/**
 * DPG PrivacyGate SDK: called on every app start/resume. When the cached consent info
 * has no valid consent it opens the consent WebView modal and suspends until the user
 * answers. Returning immediately (Unit) skips the modal; the Privacy settings screen
 * still works because it goes through resurface() instead.
 */
internal object ConsentServiceCollectConsentFingerprint : Fingerprint(
    definingClass = "Lbe/dpgmedia/privacy/privacygatesdk/ConsentService;",
    name = "collectConsent",
    returnType = "Ljava/lang/Object;",
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.FINAL),
    parameters = listOf(
        "Landroid/app/Activity;",
        "Ljava/lang/String;",
        "Lbe/dpgmedia/privacy/privacygatesdk/OpenModalOptions;",
        "Ljava/lang/String;",
        "Lkotlin/coroutines/Continuation;"
    )
)

/** App-owned Firebase Analytics event logger; every tracked app event passes here. */
internal object FirebaseAnalyticsEventTrackerLogEventFingerprint : Fingerprint(
    definingClass = "Lbe/persgroep/lfvp/analytics/FirebaseAnalyticsEventTracker;",
    name = "logEvent",
    returnType = "V",
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.FINAL),
    parameters = listOf("Ldpgmedia/lfvp/analytics/AnalyticsEvent;")
)

/** GTM custom tag provider; forwards GTM-container tags into the DPG tracking SDK. */
internal object GtmTrackingEventsTransmitterExecuteFingerprint : Fingerprint(
    definingClass = "Lbe/persgroep/tracking/googletagmanager/TrackingEventsTransmitter;",
    name = "execute",
    returnType = "V",
    accessFlags = listOf(AccessFlags.PUBLIC),
    parameters = listOf("Ljava/util/Map;")
)

/**
 * Pauses ExoPlayer when the host activity pauses and destroys the player on resume
 * when it stayed in the background longer than maxPlayerInBackgroundTimeMs.
 */
internal object ExoPlayerPlayerSetActivityStateFingerprint : Fingerprint(
    definingClass = "Lnet/persgroep/popcorn/player/exoplayer/ExoPlayerPlayer;",
    name = "setActivityState",
    returnType = "V",
    accessFlags = listOf(AccessFlags.PUBLIC),
    parameters = listOf("Lnet/persgroep/popcorn/state/ActivityState;")
)

/**
 * Lifecycle listener registered by VideoPlayerActivity and LfvpVideoPlayerFragment;
 * fires the "player too long in background" callback (activity finish / player reload)
 * on resume. The LifecycleOwner parameter is obfuscated in release builds, so it is
 * deliberately not part of the fingerprint.
 */
internal object PlayerInBackgroundOnResumeFingerprint : Fingerprint(
    definingClass = "Lnet/persgroep/popcorn/listener/PlayerInBackgroundLifecycleListener;",
    name = "onResume",
    returnType = "V",
    accessFlags = listOf(AccessFlags.PUBLIC)
)
