# en44 NSNet2 bounded-render foundation

137 JVM tests, Kotlin compile and lint pass. Added owner-specific mono16k/48k WAV renderers with app dry/wet and cancellation. Neither NSNet runtime binding nor menu is connected in this checkpoint.

16k preserves320FFT/160hop/symmetric sqrtHann and gainfloor. Added mixed-radix320FFT rather than silently substituting512.48k preserves960window/1024FFT/512hop/periodic sqrtHann/dual synthesis window, no fake16k controls.

Real original-model synthetic fixtures compare Kotlin features and waveform reconstruction for both rates. Tests include short/hop boundaries and exact dry identity.

Derived stateful models expose existing GRU state inputs/outputs without changing weights. Host11framechunk inference on same voice sample matches original fullsequence masks exactly for both variants. Models not yet bundled here. Source derivation and evidence included.

Licenses require both MIT for code and CC-BY4.0 other repository content; retain Microsoft attribution, original source/hash and modification notice. No claim of MIT-only weights.

No APK, Android runtime/visual/listening acceptance or device retry. DeepFilterNet audition separately prepared, awaiting hearing decision.
