package app.morphe.patches.vtmgo

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.patch

@Suppress("unused")
val removeAdsPatch = patch(
    name = "Remove ads",
    description = "Disables the FreeWheel and MediaTailor ad providers so no pre-rolls, " +
            "mid-rolls or pause ads are requested or rendered."
) {
    compatibleWith(Constants.COMPATIBILITY_VTM_GO)

    execute {
        // Make the player's factory always answer "no ads for this video".
        // ExoPlayerPlayer then calls setAdsProvider(null), which it already handles
        // (the stock factory itself returns null in several branches).
        AdsProviderFactoryCanProvideForFingerprint.method.addInstructions(
            0,
            """
                const/4 v0, 0x0
                return v0
            """
        )
    }
}
