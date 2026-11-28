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

/** Detail model constructor that stores the episode/movie download entitlement flag. */
internal object DetailConstructorFingerprint : Fingerprint(
    definingClass = "Lbe/persgroep/lfvp/detail/domain/Detail;",
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.CONSTRUCTOR),
    filters = listOf(
        fieldAccess(
            opcode = Opcode.IPUT_BOOLEAN,
            smali = "Lbe/persgroep/lfvp/detail/domain/Detail;->downloadAllowed:Z"
        )
    )
)

/** Episode model constructor that stores the per-episode download entitlement flag. */
internal object DetailEpisodeConstructorFingerprint : Fingerprint(
    definingClass = "Lbe/persgroep/lfvp/detail/domain/Detail${'$'}Season${'$'}Episode;",
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.CONSTRUCTOR),
    filters = listOf(
        fieldAccess(
            opcode = Opcode.IPUT_BOOLEAN,
            smali = "Lbe/persgroep/lfvp/detail/domain/Detail${'$'}Season${'$'}Episode;->downloadAllowed:Z"
        )
    )
)

/**
 * Backend eligibility response ("downloadAllowed" + upsell payload). Forcing the parsed
 * value to true makes every eligibility check pass regardless of the backend answer.
 */
internal object DownloadsEligibilityResponseConstructorFingerprint : Fingerprint(
    definingClass = "Ldpgmedia/lfvp/api/features/download/DownloadsEligibilityResponse;",
    // The constructor is synthetic (kotlinx-serialization generated); do not match on flags.
    filters = listOf(
        fieldAccess(
            opcode = Opcode.IPUT_BOOLEAN,
            smali = "Ldpgmedia/lfvp/api/features/download/DownloadsEligibilityResponse;->downloadAllowed:Z"
        )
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

/** Wrapper exception carrying the server-side LfvpError; ctor sees every API failure. */
internal object LfvpErrorExceptionCtorFingerprint : Fingerprint(
    definingClass = "Ldpgmedia/lfvp/api/LfvpErrorException;",
    name = "<init>",
    returnType = "V",
    parameters = listOf("Ldpgmedia/lfvp/api/LfvpError;")
)
