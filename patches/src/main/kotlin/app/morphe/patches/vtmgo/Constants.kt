package app.morphe.patches.vtmgo

import app.morphe.patcher.patch.ApkFileType
import app.morphe.patcher.patch.Compatibility

internal object Constants {
    val COMPATIBILITY_VTM_GO = Compatibility(
        name = "VTM GO",
        packageName = "be.vmma.vtm.zenderapp",
        apkFileType = ApkFileType.APK_REQUIRED,
        // Accent colour used for the bundle in the Morphe UI; matches the
        // white-on-black Killjoy bundle icon.
        appIconColor = 0xFFFFFF,
        signatures = setOf(
            // v2/v3 signer certificate SHA-256 of the supplied base APK.
            "a568b5509ab8f26eb71084fd78cf41ac21d32dd12a8b31da7fbe6fa480826ce7"
        ),
        targets = listOf(
            app.morphe.patcher.patch.AppTarget(
                version = "28.261108",
                minSdk = 32,
                isExperimental = true
            )
        )
    )
}
