package app.morphe.patches.vtmgo

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.patch
import app.morphe.patcher.string
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference

private object Media3PlaybackParametersFingerprint : Fingerprint(
    name = "toString",
    returnType = "Ljava/lang/String;",
    parameters = listOf(),
    filters = listOf(
        string("PlaybackParameters(speed=%.2f, pitch=%.2f)")
    ),
    custom = { _, classDef ->
        !classDef.type.startsWith("Lcom/google/")
    }
)

private object ExoPlayerInternalSetPlaybackParamsFingerprint : Fingerprint(
    returnType = "V",
    custom = { method, classDef ->
        val params = method.parameterTypes.toList()
        val paramType = if (params.size == 1) params[0].toString() else ""
        val ins = method.implementation?.instructions
        paramType.startsWith("L") && ins != null && ins.any {
            it is ReferenceInstruction && run {
                val ref = it.reference as? MethodReference ?: return@run false
                ref.definingClass == classDef.type &&
                    ref.returnType == "V" &&
                    ref.parameterTypes.toList() == listOf(paramType, "F", "Z", "Z")
            }
        }
    }
)

@Suppress("unused")
val playbackSpeedPatch = patch(
    name = "Playback speed controls",
    description = "Adds playback speed controls (0.5x to 2.0x) inside VTM GO's native player " +
            "controls bar so you can adjust playback speed live and remember your preferred speed."
) {
    compatibleWith(Constants.COMPATIBILITY_VTM_GO)
    dependsOn(vtmGoSettingsPatch)

    execute {
        val ppDescriptor = Media3PlaybackParametersFingerprint.classDef.type
        val setInternalMethod = ExoPlayerInternalSetPlaybackParamsFingerprint.method
        val internalClassDesc = ExoPlayerInternalSetPlaybackParamsFingerprint.classDef.type

        if (setInternalMethod.parameterTypes.firstOrNull()?.toString() != ppDescriptor) {
            throw PatchException(
                "Matched internal setter parameter ${setInternalMethod.parameterTypes} != $ppDescriptor"
            )
        }

        val handlerFieldName = setInternalMethod.implementation?.instructions?.firstOrNull {
            it.opcode == Opcode.IGET_OBJECT && it is ReferenceInstruction &&
                (it.reference as? FieldReference)?.definingClass == internalClassDesc
        }?.let { ((it as ReferenceInstruction).reference as FieldReference).name }

        val ppJavaName = ppDescriptor.removePrefix("L").removeSuffix(";").replace('/', '.')
        val internalJavaName = internalClassDesc.removePrefix("L").removeSuffix(";").replace('/', '.')
        val setInternalMethodName = setInternalMethod.name

        val handlerInit = if (handlerFieldName != null) {
            """
                const-string v0, "$handlerFieldName"
                sput-object v0, $VTMGO_EXTENSION_PLAYER->internalHandlerFieldName:Ljava/lang/String;
            """
        } else {
            ""
        }

        ExoPlayerPlayerActualPlayFingerprint.method.addInstructions(
            0,
            """
                const-string v0, "$ppJavaName"
                sput-object v0, $VTMGO_EXTENSION_PLAYER->playbackParamsClassName:Ljava/lang/String;
                const-string v0, "$internalJavaName"
                sput-object v0, $VTMGO_EXTENSION_PLAYER->internalPlayerClassName:Ljava/lang/String;
                const-string v0, "$setInternalMethodName"
                sput-object v0, $VTMGO_EXTENSION_PLAYER->setPlaybackParamsMethodName:Ljava/lang/String;
                $handlerInit
                invoke-static {p0}, $VTMGO_EXTENSION_PLAYER->onExoPlayerPlay(Ljava/lang/Object;)V
            """
        )

        BaseVideoPlayerViewOnAttachedToWindowFingerprint.method.addInstruction(
            0,
            "invoke-static {p0}, $VTMGO_EXTENSION_PLAYER->onPlayerViewAttached(Landroid/widget/FrameLayout;)V"
        )
    }
}
