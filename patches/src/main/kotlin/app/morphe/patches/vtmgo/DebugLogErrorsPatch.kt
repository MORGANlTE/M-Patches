package app.morphe.patches.vtmgo

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.patch

@Suppress("unused")
val debugLogErrorsPatch = patch(
    name = "Debug log API errors",
    description = "Prints every Lfvp server error via android.util.Log (tag VTMPATCH) so " +
            "download failures can be diagnosed."
) {
    compatibleWith(Constants.COMPATIBILITY_VTM_GO)

    execute {
        val method = LfvpErrorExceptionCtorFingerprint.method
        // The ctor is tiny (2 registers: v0=this, v1=param). Insert logging just
        // before the final return: after the field is stored, v0 is free, and v1
        // is first converted to its String form so Log.e(String, String) verifies.
        val insertIndex = method.implementation!!.instructions.size - 1
        method.addInstructions(
            insertIndex,
            """
                invoke-virtual { v1 }, Ljava/lang/Object;->toString()Ljava/lang/String;
                move-result-object v1
                const-string v0, "VTMPATCH"
                invoke-static { v0, v1 }, Landroid/util/Log;->e(Ljava/lang/String;Ljava/lang/String;)I
            """.trimIndent()
        )
    }
}
