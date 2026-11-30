package app.morphe.patches.vtmgo

import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.removeInstructions
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.patch
import com.android.tools.smali.dexlib2.iface.instruction.formats.Instruction21c
import com.android.tools.smali.dexlib2.iface.instruction.formats.Instruction23x
import com.android.tools.smali.dexlib2.iface.instruction.formats.Instruction35c
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.TypeReference

@Suppress("unused")
val backgroundPlayPatch = patch(
    name = "Background play",
    description = "Lets playback continue when the app is backgrounded or the screen is " +
            "turned off. Three independent pause/teardown mechanisms are neutralized: " +
            "the player screen's 'pause when hidden' lifecycle effect, the popcorn " +
            "player's pause-on-activity-pause, and the destroy-after-" +
            "maxPlayerInBackgroundTimeMs self-destruct (which also closes the player " +
            "screen). There is no picture-in-picture: the app contains no PiP code at " +
            "all, so playback is audio-only while in the background."
) {
    compatibleWith(Constants.COMPATIBILITY_VTM_GO)

    execute {
        val method = ExoPlayerPlayerSetActivityStateFingerprint.method
        val implementation = method.implementation
            ?: throw PatchException("ExoPlayerPlayer.setActivityState has no implementation")

        // 1) Remove the pause-on-activity-pause block from the ActivityState.PAUSED
        //    branch. Its shape is stable across versions even though the ExoPlayer
        //    implementation class is obfuscated:
        //       iget-object vX, p0, ExoPlayerPlayer;->exoPlayer:Landroidx/media3/...ExoPlayer;
        //       if-eqz vX, :after
        //       check-cast vX, <obfuscated ExoPlayerImpl>
        //       invoke-virtual {vX, vN}, <impl>-><name>(Z)V   <- setPlayWhenReady(false)
        val instructions = implementation.instructions.toList()
        var pauseStart = -1
        for (i in 0 until instructions.size - 3) {
            val fieldGet = instructions[i] as? ReferenceInstruction ?: continue
            val fieldRef = fieldGet.reference as? FieldReference ?: continue
            if (fieldRef.name != "exoPlayer") continue
            // NOTE: opcode.name in the patcher's mutable instruction list is the smali
            // name ("if-eqz"), not the enum constant name, so compare by smali name.
            if (!instructions[i + 1].opcode.name.equals("if-eqz", ignoreCase = true)) continue
            val cast = instructions[i + 2] as? Instruction21c ?: continue
            if (cast.reference !is TypeReference) continue
            val invoke = instructions[i + 3] as? Instruction35c ?: continue
            val methodRef = invoke.reference as? MethodReference ?: continue
            if (methodRef.returnType == "V" &&
                methodRef.parameterTypes.toList() == listOf("Z")
            ) {
                if (pauseStart != -1) {
                    throw PatchException("pause-on-pause block matched more than once")
                }
                pauseStart = i
            }
        }
        if (pauseStart == -1) {
            throw PatchException("pause-on-pause block not found in setActivityState")
        }
        method.removeInstructions(pauseStart, 4)

        // 2) In the ActivityState.RESUMED branch the player destroys itself when it was
        //    paused for longer than maxPlayerInBackgroundTimeMs:
        //       sub-long ... / cmp-long vRes, elapsed, max
        //       if-lez vRes, :ok
        //       ... onRetryMechanismTriggered(PlayerTooLongInBackground) + destroy()
        //    Making the comparison result always <= 0 turns the branch into a no-op
        //    (the RESUMED branch keeps doing its useful work: seek-to-live for streams
        //    and replaying when it was playing).
        val resumedInstructions = method.implementation!!.instructions.toList()
        val cmpIndex = resumedInstructions.indexOfFirst {
            it.opcode.name.equals("cmp-long", ignoreCase = true)
        }
        if (cmpIndex == -1) {
            throw PatchException("cmp-long not found in setActivityState")
        }
        val resultRegister = (resumedInstructions[cmpIndex] as? Instruction23x)?.registerA
            ?: throw PatchException("cmp-long has unexpected format")
        val constInstruction = if (resultRegister <= 15) {
            "const/4 v$resultRegister, 0x0"
        } else {
            "const v$resultRegister, 0x0"
        }
        method.replaceInstruction(cmpIndex, constInstruction)

        // 3) VideoPlayerActivity and LfvpVideoPlayerFragment register this lifecycle
        //    listener; its onResume fires the "player was too long in background"
        //    callback, which finishes the player activity (or reloads the fragment
        //    player) after the same backend limit. No-op it.
        PlayerInBackgroundOnResumeFingerprint.method.addInstruction(0, "return-void")

        // 4) The player screen runs a "pause when hidden" effect that collects
        //    lifecycle events: on stop it pauses PlayerImpl (remembering it in a local
        //    flag), on start it plays again. This is the actual pause-on-home
        //    mechanism at the app layer, independent of the popcorn-level
        //    setActivityState handling above. Ignoring all lifecycle events here
        //    keeps playback running when the app is backgrounded; the flag the
        //    effect uses to decide on replaying is local, so nothing else observes it.
        //    Suspend function, so return the Unit object.
        PauseWhenHiddenEmitFingerprint.method.addInstructions(
            0,
            """
                sget-object v0, Lkotlin/Unit;->INSTANCE:Lkotlin/Unit;
                return-object v0
            """
        )
    }
}
