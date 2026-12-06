# en81: explicit per-recording timer choices connected

User11:44:21 replied to the06:43 timer question approving both choices.
Record short tap remains untimed. Idle Record long press and visible Timer
button open existing timer dialog. No configured timer applies to future normal
taps, quick shortcut, or continuation. Timer starts only after explicit positive
duration and ACTIVE/WALL choice, sent through existing service extras. Remembered
in-dialog prior value is in-memory only; reopen asks Keep or Reset, never auto
applies it. Fresh/reset has no preselected basis. Cancel does not record. Untimed
option always remains. Consent callback rechecks idle before dispatch.

ACTIVE uses RecordingSession monotonic active clock, excluding pauses, NOT exact
saved sample duration. WALL includes pauses. Existing service50ms best-effort
poll ends/saves; blocked reads, setup/drain/encoding can overshoot. Android power,
background and timer accuracy acceptance remain unverified. No device retry/APK.
No other hearing/parameter/preset gate changed. Prior en52 dormant status is
historical, superseded here. Both source/UI pixels and device timing still need
acceptance. No new defaults inferred from unrelated unanswered questions.
