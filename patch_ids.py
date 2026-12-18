import io

def sub(path, pairs):
    s = io.open(path, encoding='utf-8').read()
    for a, b in pairs:
        assert a in s, (path, a[:70])
        s = s.replace(a, b, 1)
    io.open(path, 'w', encoding='utf-8').write(s)

sub('app/src/main/java/com/fathi/voicerecorder/ClipJoints.kt', [
    ('"Duplicated "+c.id+" on "+track.name', '"Duplicated "+SpokenRefs.clipOn(track,c.id)+" on "+track.name'),
    ('"Fade out of "+a.id+" and fade in of "+b.id', '"Fade out of "+SpokenRefs.clip(p,a.id)+" and fade in of "+SpokenRefs.clip(p,b.id)'),
    ('"Gap between "+a.id+" and "+b.id+" is now "', '"Gap between "+SpokenRefs.clip(p,a.id)+" and "+SpokenRefs.clip(p,b.id)+" is now "'),
])

sub('app/src/main/java/com/fathi/voicerecorder/ClipMoves.kt', [
    ('return "Clip "+clipId+" on "+t.name+', 'return "Clip "+SpokenRefs.clip(p,clipId)+" on "+t.name+'),
])

sub('app/src/main/java/com/fathi/voicerecorder/MultitrackStatus.kt', [
    ('"Clip "+c.id+" on "+t.name+', '"Clip "+SpokenRefs.clipOn(t,c.id)+" on "+t.name+'),
])

sub('app/src/main/java/com/fathi/voicerecorder/ClipDetails.kt', [
    ('"Clip: "+c.id,', '"Clip: "+SpokenRefs.clip(p,id),'),
])

sub('app/src/test/java/com/fathi/voicerecorder/RipplePreviewTest.kt', [
    ('assertTrue(g.contains("Gap between a and b"))',
     'assertTrue(g,g.contains("Gap between clip 1 on track 1 and clip 2 on track 1"))'),
])

p = 'app/src/test/java/com/fathi/voicerecorder/SpokenRefsTest.kt'
s = io.open(p, encoding='utf-8').read()
old = '        assertFalse(source("MultitrackTimeline.kt").contains("${clip.id}"))'
assert old in s, 'guard anchor'
new = old + '''
        // The same rule for every other place that says a clip out loud, added on 18 December after the review found them.
        assertFalse(source("ClipJoints.kt").contains("+c.id+"))
        assertFalse(source("ClipJoints.kt").contains("+a.id+"))
        assertFalse(source("ClipJoints.kt").contains("+b.id+"))
        assertTrue(source("ClipJoints.kt").contains("SpokenRefs.clip"))
        assertFalse(source("ClipMoves.kt").contains("\\"Clip \\"+clipId"))
        assertTrue(source("ClipMoves.kt").contains("SpokenRefs.clip(p,clipId)"))
        assertFalse(source("MultitrackStatus.kt").contains("\\"Clip \\"+c.id"))
        assertFalse(source("ClipDetails.kt").contains("\\"Clip: \\"+c.id"))'''
s = s.replace(old, new, 1)
io.open(p, 'w', encoding='utf-8').write(s)
print('id leaks fixed')
