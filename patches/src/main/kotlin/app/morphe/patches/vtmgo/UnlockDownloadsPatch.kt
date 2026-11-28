package app.morphe.patches.vtmgo

import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.extensions.InstructionExtensions.getInstruction
import app.morphe.patcher.patch.patch
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction

private fun forceFieldTrue(fingerprint: app.morphe.patcher.Fingerprint) {
    fingerprint.let {
        it.method.apply {
            val iputIndex = it.instructionMatches.first().index
            val register = getInstruction<OneRegisterInstruction>(iputIndex).registerA

            // Overwrite the entitlement value with "true" right before it is stored.
            // Plain const (not const/4) is used because constructors with many
            // parameters can address registers beyond v15.
            addInstruction(
                iputIndex,
                "const v$register, 0x1"
            )
        }
    }
}

@Suppress("unused")
val unlockDownloadsPatch = patch(
    name = "Unlock downloads",
    description = "Forces the download entitlement flag to true so every user can download " +
            "episodes and movies for offline playback, regardless of the backend decision."
) {
    compatibleWith(Constants.COMPATIBILITY_VTM_GO)

    execute {
        // Download button visibility: Detail and Detail$Episode models.
        forceFieldTrue(DetailConstructorFingerprint)
        forceFieldTrue(DetailEpisodeConstructorFingerprint)

        // Click-time re-check: the parsed DownloadsEligibilityResponse.downloadAllowed.
        forceFieldTrue(DownloadsEligibilityResponseConstructorFingerprint)
    }
}
