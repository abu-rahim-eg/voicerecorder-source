from pathlib import Path
r=Path(__file__).resolve().parents[1];d=r/'app/src/main/java/com/fathi/voicerecorder'
main=(d/'MainActivity.kt').read_text();job=(d/'ModelMaintenance.kt').read_text();manifest=(r/'app/src/main/AndroidManifest.xml').read_text()
assert 'ModelMaintenance.schedule(this)' in main and 'ModelMaintenance.run(this@MainActivity)' in main
assert 'setPeriodic(ModelUpdatePolicy.INTERVAL)' in job and 'setPersisted(true)' in job
assert 'NETWORK_TYPE_ANY' in job and 'getPendingJob(ID)==null' in job
assert 'android.permission.RECEIVE_BOOT_COMPLETED' in manifest and 'android.permission.BIND_JOB_SERVICE' in manifest
assert 'BundledModelAccess.open(context,it)' in (d/'LargeModelStore.kt').read_text()
for name in ['GtcrnRuntime.kt','SileroRuntime.kt']:assert 'LargeModelStore.read(' in (d/name).read_text()
room=(d/'RoomModelFolder.kt').read_text()
assert 'targetName' in room and 'active_name' in room and 'ModelInventoryFile.open' in room
assert 'D.deleteDocument' not in room and 'openOutputStream(made' in room
assert 'D.getDocumentId(made) !in known' in room and 'c.getLong(0)==0L' in room
assert 'repair=true,allowNetwork=false' in job and 'ModelUpdateCheck.run' in job
assert 'check(allowNetwork)' in room
print('PASS: launch/daily scheduling, installed-reader routing, preserved provider repair and exact-pin local migration and user-initiated external network recovery source wiring; no Android execution claim')
