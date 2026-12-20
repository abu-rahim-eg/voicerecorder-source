package com.fathi.voicerecorder

/** Ripple status and dry-run previews. Nothing here changes a project. Every preview starts with "Preview, nothing changed". */
internal object RipplePreview {
 /** Which tracks follow a ripple edit, by the rule in the project: the track's own setting wins over the project setting. */
 fun effective(p:MultitrackProject,t:MultitrackProject.Track,edited:Set<String>):Boolean=t.ripple ?: (p.ripple==MultitrackEdits.Ripple.ALL || (p.ripple==MultitrackEdits.Ripple.TRACK && t.id in edited))
 fun status(p:MultitrackProject,s:MultitrackEdits.Selection):String {
  s.validate(p)
  val edited=p.tracks.filter{t->t.id in s.tracks || t.clips.any{it.id in s.clips}}.map{it.id}.toSet()
  if(p.tracks.isEmpty())return "Ripple for the project is "+TrackRipple.projectLabel(p.ripple)+". There are no tracks"
  val lines=p.tracks.map{t->t.name+": "+TrackRipple.label(t)+(if(t.ripple==null)", which now means "+(if(effective(p,t,edited))"it moves" else "it stays") else "")}
  val will=p.tracks.filter{effective(p,it,edited)}.map{it.name}
  return "Ripple for the project is "+TrackRipple.projectLabel(p.ripple)+". "+lines.joinToString(". ")+". "+
   (if(edited.isEmpty())"With nothing selected, an edit moves "+(if(will.isEmpty())"no track" else will.joinToString(", "))+" by their own settings"
    else "An edit on the selection moves "+(if(will.isEmpty())"no track" else will.joinToString(", ")))
 }
 private fun wrap(body:()->String):String=try{"Preview, nothing changed. "+body()}catch(e:Exception){"Preview, nothing changed. That edit would be refused: "+(e.message ?: "not allowed")}
 private fun moved(before:MultitrackProject,after:MultitrackProject,skip:Set<String> = emptySet())=TrackRipple.speak(before,after,skip)
 fun nudge(p:MultitrackProject,s:MultitrackEdits.Selection,delta:Long,ripple:MultitrackEdits.Ripple,locked:Set<String>):String=wrap{
  val r=MultitrackEdits.move(p,s,delta,ripple,locked)
  "The selection would move "+(if(delta>=0)"later" else "earlier")+" by "+MultitrackStatus.clockMs(Math.abs(delta),p.rate)+". "+moved(p,r.project,s.clips+p.tracks.flatMap{t->t.clips.filter{t.id in s.tracks}.map{it.id}})+". "+(if(r.movedIds.size==1)"1 clip in all" else r.movedIds.size.toString()+" clips in all")
 }
 fun deleteAndClose(p:MultitrackProject,s:MultitrackEdits.Selection,locked:Set<String>):String=wrap{
  val (q,gap)=ClipEditing.deleteRipple(p,s,locked)
  "The selected clips would be removed and later clips would move earlier by "+MultitrackStatus.clock(gap,p.rate)+". "+moved(p,q)
 }
 fun insertSilence(p:MultitrackProject,s:MultitrackEdits.Selection,at:Long,length:Long,locked:Set<String>):String=wrap{
  val q=ClipEditing.insertSilence(p,s,at,length,{"preview"+(counter++)},locked)
  val split=q.tracks.sumOf{it.clips.size}-p.tracks.sumOf{it.clips.size}
  "Silence of "+MultitrackStatus.clockMs(length,p.rate)+" would go in at "+MultitrackStatus.clockMs(at,p.rate)+(if(split>0)". "+split+(if(split==1)" clip would be split there" else " clips would be split there") else "")+". "+moved(p,q)
 }
 private var counter=0
 fun setGap(p:MultitrackProject,s:MultitrackEdits.Selection,gap:Long,ripple:MultitrackEdits.Ripple,locked:Set<String>):String=wrap{ClipJoints.setGap(p,s,gap,ripple,locked).spoken}
}
