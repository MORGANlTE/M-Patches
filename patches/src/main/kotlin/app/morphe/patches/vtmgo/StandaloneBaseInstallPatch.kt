package app.morphe.patches.vtmgo

import app.morphe.patcher.patch.document
import app.morphe.patcher.patch.patch

@Suppress("unused")
val standaloneBaseInstallPatch = patch(
    name = "Standalone base install",
    description = "Removes the requiredSplitTypes/splitTypes manifest attributes so the " +
            "patched base APK installs on its own, without ABI and density splits. " +
            "The base APK contains no native libraries, so this is safe."
) {
    compatibleWith(Constants.COMPATIBILITY_VTM_GO)

    execute {
        val androidNs = "http://schemas.android.com/apk/res/android"

        document("AndroidManifest.xml").use { manifest ->
            val root = manifest.documentElement
            root.removeAttributeNS(androidNs, "requiredSplitTypes")
            root.removeAttributeNS(androidNs, "splitTypes")
        }
    }
}
