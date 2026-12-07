"""Source invariants only. Does not replace Android UI or recording tests."""
from pathlib import Path
import re
import xml.etree.ElementTree as ET
from english_scan import visible_text
root = Path(__file__).resolve().parents[1]
main = root / 'app/src/main'
for file in list(main.rglob('*.kt')) + list(main.rglob('*.xml')):
    # Exact preserved user folder identifiers, not a general Arabic-text exemption.
    # Their names may be shown as path data in an otherwise English interface.
    preserved_paths = {
        'java/com/fathi/voicerecorder/PersistentModelStore.kt': ('النمازج', 'الادوات'),
        'java/com/fathi/voicerecorder/FullSubNetModelStore.kt': ('النمازج',),
        'java/com/fathi/voicerecorder/LargeModelStore.kt': ('مسجل الصوت',),
        'java/com/fathi/voicerecorder/ui/ModelsDialog.kt': ('مسجل الصوت/النمازج', 'مسجل الصوت/الادوات'),
        'java/com/fathi/voicerecorder/ui/EnhancementDialog.kt': ('النمازج',),
        # The two folders earlier versions wrote into, kept readable and never moved or cleaned.
        'java/com/fathi/voicerecorder/StudioPro.kt': ('تسجيلات', 'مسجل الصوت'),
    }
    # Comments are not interface text: they are dropped before the search so an Arabic word in a comment
    # cannot fail the check and hide a real Arabic string later. Strings and code are still checked.
    text = visible_text(str(file), file.read_text())
    for identifier in preserved_paths.get(str(file.relative_to(main)), ()):
        text = text.replace(identifier, '')
    assert not re.search('[\u0600-\u06ff]', text), file
service = (main / 'java/com/fathi/voicerecorder/RecorderService.kt').read_text()
player = (main / 'java/com/fathi/voicerecorder/ui/PlayerDialog.kt').read_text()
studio = (main / 'java/com/fathi/voicerecorder/StudioPro.kt').read_text()
assert 'old.isDirectory' in studio and '"Recordings"' in studio
assert 'fun recordings():Place=place("Recordings"' in studio
assert 'StudioPro.recordings()' in service
assert 'mode == "before"' in service
assert 'recording, "before"' in player and 'recording, "after"' in player
paths = ET.parse(main / 'res/xml/file_paths.xml').getroot()
assert {node.get('path') for node in paths} == {'Recordings/', '\u062a\u0633\u062c\u064a\u0644\u0627\u062a/'}
assert 'applicationId = "com.fathi.voicerecorder"' in (root/'app/build.gradle.kts').read_text()
print('PASS: English authored text, legacy-directory retention, continuation pairing, sharing paths and application ID')

# No embedded signing material or machine-local paths in the versioned manifest.
# The stage manifest is an artefact kept beside the tree, not part of it, so it is normally absent here.
# Then the same exclusion is checked against the files this repository actually tracks, never a silent pass.
import json
import subprocess
manifest_path = root/'SOURCE-SHA256.json'
if manifest_path.exists():
    names = list(json.loads(manifest_path.read_text()))
    inspected = 'the stage manifest beside the tree'
else:
    listed = subprocess.run(['git', 'ls-files'], cwd=root, capture_output=True, text=True, check=True)
    names = [line for line in listed.stdout.splitlines() if line]
    inspected = 'the files this repository tracks'
assert names, 'the signing-exclusion check had no files to inspect'
assert not any(name.endswith(('.keystore', '.jks', '.p12', '.pem')) or
               name == 'local.properties' or name.endswith('/local.properties') for name in names), inspected
workflow = (root/'.github/workflows/build.yml').read_text()
assert "inputs.build_apk" in workflow and "default: false" in workflow
assert ':app:compileDebugKotlin :app:testDebugUnitTest :app:lintDebug' in workflow
assert not re.search('[\u0600-\u06ff]', (root/'README.txt').read_text())
print('PASS: source-only CI default, explicit manual build gate, English README and archive signing exclusions in '+inspected)

# Wiring invariants are source checks only, not actual Android interaction proof.
files = (main/'java/com/fathi/voicerecorder/ui/FilesScreen.kt').read_text()
assert 'Text("Convert to mono, optional")' in files and 'prepareTarget=rec' in files
assert 'MonoPreparationDialog(rec)' in files
assert 'Text("Speech denoise")' in files and 'DenoiseDialog(rec)' in files
assert 'Export current EQ to separate WAV' in player and 'EqExportDialog(recording,snapshot,transport=fixedTransport)' in player
print('PASS: preparation, denoise and EQ-export source entry points present')

assert '(s.format==Format.MP3 || s.format==Format.FLAC || s.format==Format.VORBIS) && !useWav' in service
assert 'Mp3WavExport.render(temporary,file,encoder)' in service
assert 'RecoveryFiles.preserve(temporary)' in service
assert 'Export MP3 copy' in files and 'mp3Target=rec' in files and 'Mp3ExportDialog(rec)' in files
print('PASS: MP3 capture-to-local-encode and export source paths connected')

assert 'FlacWavExport.render(temporary,file,5)' in service
assert 'Export FLAC copy' in files and 'flacTarget=rec' in files and 'FlacExportDialog(rec)' in files
print('PASS: FLAC capture/export source paths connected with separate encoding status')

assert 'Enhancement draft' in files and 'enhancementTarget=rec' in files and 'EnhancementDialog(rec)' in files
print('PASS: partial enhancement draft entry and dialog source-connected')

settings_source=(main/'java/com/fathi/voicerecorder/Settings.kt').read_text()
activity=(main/'java/com/fathi/voicerecorder/MainActivity.kt').read_text()
record_screen=(main/'java/com/fathi/voicerecorder/ui/RecordScreen.kt').read_text()
settings_screen=(main/'java/com/fathi/voicerecorder/ui/SettingsScreen.kt').read_text()
assert 'getBoolean("postRecordingEnhancement", false)' in settings_source
assert 'Enhance after recording (WAV only)' in settings_screen and 'postEnhancement' in record_screen
assert 'PostRecordingQueue(this).enqueue(saved)' in service and 'completedFile={existing}' in service
assert 'Lifecycle.State.RESUMED' in activity and 'PostRecordingQueue(this@MainActivity).take()' in activity
assert 'EnhancementDialog(saved)' in activity
print('PASS: opt-in WAV post-recording handoff source-connected; resumed-only automatic opener')

assert 'Models and licenses' in settings_screen and 'ModelsDialog { showModels=false }' in settings_screen
print('PASS: installed-model and license screen source entry connected')

preview_controls=(main/'java/com/fathi/voicerecorder/ui/PreviewControls.kt').read_text()
for preview_name in ('DenoiseDialog.kt','EnhancementDialog.kt'):
    assert 'PreviewControls(recording.name,position,duration,playing,loop' in (main/'java/com/fathi/voicerecorder/ui'/preview_name).read_text()
# The long press goes to the start field, so the label names it that way since the start box landed.
assert 'Restart preview from the start field' in preview_controls and 'Repeat seek until released' in preview_controls
assert 'RecorderService' not in preview_controls and 'ACTION_' not in preview_controls
print('PASS: shared preview controls wired to denoise/enhancement, no recording commands')

assert 'Quick recording launcher shortcut' in settings_screen
assert 'QuickRecordShortcut.accepts(this,intent)' in activity
assert 'QuickRecordShortcut' in activity and 'Lifecycle.State.RESUMED' in activity
print('PASS: opt-in foreground quick recording shortcut source-connected')

power_source=(main/'java/com/fathi/voicerecorder/RecordingPower.kt').read_text()
assert 'lock.acquire(120000L)' in power_source and 'lock.release()' in power_source
assert 'releasePower={power?.close()}' in service and 'val power=recordingPower;recordingPower=null' in service
assert 'CaptureCompletion.finish(' in service and 'CaptureDestruction.finish(' in service and 'Recording destruction cleanup failed:' in service
assert 'android.permission.WAKE_LOCK' in (main/'AndroidManifest.xml').read_text()
print('PASS: bounded recording CPU wake lock source-connected with worker/destruction release')

assert 'confirmRecordingDiscard' not in settings_source
assert 'confirmCancel=true' in record_screen and 'RecorderService.startedAt==discardSession' in record_screen and 'Do not ask again' not in record_screen
assert 'Discarding a recording always asks first' in settings_screen
print('PASS: discard always asks; no opt-out; settings note source-connected')

assert 'Recover enhancement audio' in settings_screen and 'DraftRecoveryDialog { showRecovery=false }' in settings_screen
print('PASS: accepted enhancement audio recovery screen source-connected')

capture_config=(main/'java/com/fathi/voicerecorder/CaptureConfig.kt').read_text()
assert 'stereo, source, playbackPackage,micGate,captureRange,' in capture_config
assert 'builder.addMatchingUid(app.uid)' in service and 'peers.size==1' in service
assert 'PlaybackAppDialog(onSelect=' in settings_screen
print('PASS: playback app selection captured in session and UID-filtered without all-app fallback')

assert 'CaptureCapabilities.selectableRates(ctx,c)' in settings_screen
assert 'if(checkingRates) emptyList() else rateChoices' in settings_screen
print('PASS: Settings sample-rate candidates filtered from live declarations without silent fallback')

assert 'CaptureCapabilities.selectableQualities(ctx,settings.captureConfig())' in record_screen
assert 'else qualityChoices' in settings_screen and 'currentQuality !in qualityChoices' in record_screen
print('PASS: Settings and Record quality use declared candidates and mark unsupported retained values')

# en78: rejected configuration and empty capture cannot take a normal-success path.
service = (root / "app/src/main/java/com/fathi/voicerecorder/RecorderService.kt").read_text()
assert 'require(min > 0)' in service
assert 'if (total == 0L) {\n                file.delete()\n                if (!session.cancelled) {\n                    recordingFailed = true' in service

# en79: replay from EOF is consistent for rendered and initial preview.
preview = (main / 'java/com/fathi/voicerecorder/ContinuousPreview.kt').read_text()
assert 'if (!playing && positionFrame >= frameCount) requestedFrame.set(0)' in preview
for name in ['DenoiseDialog.kt', 'EnhancementDialog.kt']:
    text = (main / 'java/com/fathi/voicerecorder/ui' / name).read_text()
    assert 'it.togglePlaying()' in text
    assert 'Player.STATE_ENDED) player.seekTo(0)' in text

# en80: main player transport follows, rather than lives in, scrolling tools.
player_dialog = (main / 'java/com/fathi/voicerecorder/ui/PlayerDialog.kt').read_text()
assert 'Column(Modifier.heightIn(max = 600.dp))' in player_dialog
assert 'Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()))' in player_dialog
# The time readout is spoken through SpokenTime now; the order check is the same.
assert player_dialog.index('Continue recording') < player_dialog.index('SpokenTime.positionFromMilliseconds(position)')
enhancement = (main / 'java/com/fathi/voicerecorder/ui/EnhancementDialog.kt').read_text()
assert 'Enhancement file playback failed' in enhancement
assert 'player.addListener(listener)' in enhancement and 'player.removeListener(listener)' in enhancement

# en81 explicit opt-in timer connected, normal tap remains untimed.
record_timer = (main / 'java/com/fathi/voicerecorder/ui/RecordScreen.kt').read_text()
assert 'RecordingTimerDialog(previousTimer' in record_timer
assert 'EXTRA_TIMER_MS,it.durationMs' in record_timer and 'EXTRA_TIMER_BASIS,it.basis.name' in record_timer
assert 'else startRec()' in record_timer and 'startRec(timer)' in record_timer
assert 'onLongClick=if(!isRecording)' in record_timer

import_screen = (main / 'java/com/fathi/voicerecorder/ui/FilesScreen.kt').read_text()
assert 'ActivityResultContracts.OpenDocument()' in import_screen
assert 'AudioImportDialog(uri' in import_screen

level_ui = (main / 'java/com/fathi/voicerecorder/ui/EnhancementDialog.kt').read_text()
assert 'mutableStateOf("0")' in level_ui
assert 'next.renderGain(' in level_ui and 'next.renderPeakMatch(3900)' in level_ui
assert 'Gain A/B' in level_ui and 'Peak match A/B' in level_ui

# en240: exact current WebRTC source routes, not Android execution/visual proof.
package = main / 'java/com/fathi/voicerecorder'
standalone = (package/'ui/DenoiseDialog.kt').read_text()
chain = (package/'ui/EnhancementDialog.kt').read_text()
controls = (package/'ui/LiveDenoiseControls.kt').read_text()
session = (package/'DenoiseCaptureSession.kt').read_text()
live_policy = (package/'LiveDenoise.kt').read_text()
assert 'WebrtcAudio.render(recording.file,output,selectedWebPolicy)' in standalone
assert 'WebrtcAudio.render(input,output,selectedWebPolicy,cancel)' in chain
assert 'WebRTC NSx' in controls and 'WebrtcPolicyControls(p.policy)' in controls
assert 'denoise=DenoiseCaptureSession(s.sampleRate,ch,s.liveDenoise)' in service
assert 'finishDenoise(true)' in service and 'finishDenoise(false)' in service
assert 'settings.engine==LiveDenoise.Engine.WEBRTC_NSX' in session
assert 'WebrtcPcmStream(rate,channels' in session and 'SpeexCaptureStream(rate,channels' in session
assert 'val engine:Engine=Engine.SPEEX' in live_policy and 'policy in 0..3' in live_policy
assert 'else setOf(8000,16000)' in live_policy
assert 'liveDenoiseEngine' in settings_source and 'liveDenoisePolicy' in settings_source
model_screen = (package/'ui/ModelsDialog.kt').read_text()
for notice in ('WebRTC-NSx-LICENSE.txt','WebRTC-NSx-PATENTS.txt','WebRTC-NSx-AUTHORS.txt'):
    assert notice in model_screen and (main/'assets/licenses'/notice).is_file()
print('PASS: WebRTC file/chain/live engine routes, bounded rate/policy selection and notices present in source; no device/visual acceptance')

assert 'ListeningMixMatch.gains(recording.file,output,EffectBypass.mix(mix.toInt(),bypass))' in standalone
ordered=(package/'OrderedEffectsRender.kt').read_text()
assert 'Normalize could not reach the requested loudness' in ordered and 'normalized.plan.capped' in ordered
print('PASS: the ordered filter list speaks when the ceiling stops a loudness target being reached')
assert 'Save processed copy' in standalone and 'Reset WebRTC settings' in standalone
assert 'preview.setListeningGains(gains.first,gains.second);preview.matchLevels=true' in standalone
# Saving always uses the processed pair/mix, never side or listening gain.
assert 'AlignedPreviewPcm.save(recording.file,source,mixed,selectedMix)' in standalone
policy_controls=(package/'ui/WebrtcPolicyControls.kt').read_text()
assert 'RadioButton(selected=value==index' in policy_controls and 'contentDescription="Suppression policy "+label' in policy_controls
print('PASS: named WebRTC policy choices, listening-only level gains, reset and processed-save source wiring')

# en248 recovery regression guards.
availability=(package/'DenoiseAvailability.kt').read_text()
for flag in ('SPEEX','WEBRTC','SPECTRAL_PROFILE'):assert 'const val '+flag+'=false' in availability
for ui in ('ui/DenoiseDialog.kt','ui/EnhancementDialog.kt'):
 source=(package/ui).read_text();assert '.filter {DenoiseAvailability.available(it)}' in source
 assert 'DenoiseAvailability.requireAvailable(' in source and 'NSNet2' not in source
assert 'DenoiseAvailability.effectiveLive(LiveDenoise(' in (package/'Settings.kt').read_text()
assert not (package/'NsnetRuntime.kt').exists() and not (package/'NsnetAudio.kt').exists()
assert not list((main/'assets').glob('*nsnet*'))
for name in ('SpeexRuntime.kt','WebrtcRuntime.kt','SpectralNoise.kt'):assert (package/name).exists()
print('PASS: rebuilt disabled-engine policy and permanent NSNet removal')
