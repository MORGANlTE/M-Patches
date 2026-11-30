package app.morphe.patches.vtmgo

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.patch

@Suppress("unused")
val bypassForcedUpdatePatch = patch(
    name = "Bypass forced-update gate",
    description = "The startup sequence asks the backend for the minimum required app " +
            "version and shows a blocking 'update the app' screen when the backend version " +
            "is not older than the installed one. This patch makes that check always " +
            "answer 'no update needed', so the app starts normally even when DPG blocks " +
            "older builds. Server-side feature breaks may still occur."
) {
    compatibleWith(Constants.COMPATIBILITY_VTM_GO)

    execute {
        // shouldUpdate() fetches StartUpConfig.minimumRequiredVersion, compares it with
        // the installed version and raises LfvpError.ForcedUpdate via arrow's Raise when
        // the backend version >= installed version. Returning Either.Right(Unit) without
        // doing anything is exactly the "installed version is newer" outcome; the caller
        // (StartUpSequenceInteractorKt.ensureAppIsUpToDate) then lets startup continue.
        //
        // The method returns Object (it is a suspend function), so the result must be a
        // real object; return-void would fail dex verification.
        ShouldForceUpdateShouldUpdateFingerprint.method.addInstructions(
            0,
            """
                sget-object v0, Lkotlin/Unit;->INSTANCE:Lkotlin/Unit;
                new-instance v1, Larrow/core/Either${'$'}Right;
                invoke-direct {v1, v0}, Larrow/core/Either${'$'}Right;-><init>(Ljava/lang/Object;)V
                return-object v1
            """
        )
    }
}
