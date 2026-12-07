package app.morphe.patches.vtmgo

import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.patch.patch

@Suppress("unused")
val playbackSpeedPatch = patch(
    name = "Playback speed controls",
    description = "Adds playback speed controls (0.5x to 2.0x) and a compact player quick-controls " +
            "pill bar so you can adjust playback speed live and remember your preferred speed."
) {
    compatibleWith(Constants.COMPATIBILITY_VTM_GO)
    dependsOn(vtmGoSettingsPatch)

    execute {
        ExoPlayerPlayerActualPlayFingerprint.method.addInstruction(
            0,
            "invoke-static {p0}, $VTMGO_EXTENSION_PLAYER->onExoPlayerPlay(Ljava/lang/Object;)V"
        )

        BaseVideoPlayerViewOnAttachedToWindowFingerprint.method.addInstruction(
            0,
            "invoke-static {p0}, $VTMGO_EXTENSION_PLAYER->onPlayerViewAttached(Landroid/widget/FrameLayout;)V"
        )
    }
}
