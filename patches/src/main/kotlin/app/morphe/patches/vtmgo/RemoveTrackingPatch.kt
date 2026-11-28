package app.morphe.patches.vtmgo

import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.patch.patch

@Suppress("unused")
val removeTrackingPatch = patch(
    name = "Remove tracking",
    description = "Disables the DPG Snowplow tracking SDK, Mux video analytics and " +
            "Gemius audience measurement. Playback heartbeat requests to the video " +
            "backend are kept, because playback would otherwise break."
) {
    compatibleWith(Constants.COMPATIBILITY_VTM_GO)

    execute {
        // DPG tracking module (tracking-module.api.dpgmedia.cloud, Snowplow).
        TrackingSdkTrackFingerprint.method.addInstruction(0, "return-void")

        // Mux video analytics beacons.
        MuxDispatchDataEventFingerprint.method.addInstruction(0, "return-void")

        // Gemius audience / netpanel and in-stream measurement.
        GemiusBaseEventSendEventFingerprint.method.addInstruction(0, "return-void")
        GemiusAudienceEventSenderFingerprint.method.addInstruction(0, "return-void")
    }
}
