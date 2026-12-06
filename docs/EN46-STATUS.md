# en46 connected preview follow-up

137 JVM tests, compile and lint pass. Added shared-time preview position slider/readout to connected engine dialog; GTCRN tensor construction now closes already-created tensors if a later allocation fails. Actual UI pixels and Android binding execution still unverified. No new device retry or APK.

NSNet state-interface qualification now tests exactly one frame per inference, matching Android binding cadence:233frames, both variants match original fullsequence masks exactly(maxerror0). This is host inference, not Android inference.

Separate Speex1.2.1 native research built standalone bridge for all4AndroidABIs withNDK28.2/API29/16KBalignment; same bridge hostprocessing matches releasedsourcebuild exactly. Not imported into app, not JNI/device acceptance, pending audition scope.

