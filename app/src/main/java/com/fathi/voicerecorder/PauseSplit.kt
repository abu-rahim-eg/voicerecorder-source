package com.fathi.voicerecorder

import java.util.Locale
import kotlin.math.log10

/** Split one clip at every pause. A pause is a run of quiet 10 millisecond windows that lasts at least the pause length.
 * Keep mode cuts in the middle of each pause and keeps all the audio. Remove mode keeps the sound with some padding
 * and removes the rest of each pause from the project. Nothing in a source file is changed.
 * A very noisy room needs a higher threshold (closer to zero). */
internal object PauseSplit {
 const val WINDOW_MS=10
 data class Params(val pauseMs:Int=800,val thresholdDb:Double=-45.0,val minPieceMs:Int=500,val paddingMs:Int=100,val keepPauses:Boolean=true){
  fun validate(){
   require(pauseMs in 100..60000){"A pause runs from "+SpokenTime.length(100)+" to "+SpokenTime.length(60000)+"."}
   require(thresholdDb.isFinite() && thresholdDb in -90.0..-10.0){"Threshold must be between minus 90 and minus 10 decibels"}
   require(minPieceMs in 50..600000){"The shortest piece runs from "+SpokenTime.length(50)+" to "+SpokenTime.length(600000)+"."}
   require(paddingMs in 0..5000){"The padding runs from off to "+SpokenTime.length(5000)+"."}
  }
 }
 data class Segment(val startMs:Long,val endMs:Long,val pause:Boolean,val before:Int=-1,val after:Int=-1){val lengthMs get()=endMs-startMs}
 data class Result(val project:MultitrackProject,val pieceIds:List<String>,val removedPauses:Int)

 /** Mean level of each 10 ms window in dB, from per-window mean squares. Quiet floor is minus 120. */
 fun levelDb(meanSquare:Double,gainDb:Double=0.0):Double=if(meanSquare<=1e-12)-120.0 else (10*log10(meanSquare)+gainDb).coerceAtLeast(-120.0)

 private fun pauses(levels:DoubleArray,p:Params):List<LongArray>{
  val need=(p.pauseMs+WINDOW_MS-1)/WINDOW_MS;val out=ArrayList<LongArray>();var i=0
  while(i<levels.size){
   if(levels[i]<p.thresholdDb){var j=i;while(j<levels.size && levels[j]<p.thresholdDb)j++
    if(j-i>=need)out.add(longArrayOf(i*WINDOW_MS.toLong(),j*WINDOW_MS.toLong()));i=j}
   else i++
  }
  return out
 }
 private fun build(pz:List<LongArray>,total:Long,p:Params):List<Segment>{
  val segs=ArrayList<Segment>()
  if(p.keepPauses){
   val cuts=pz.filter{it[0]>0 && it[1]<total}.map{(it[0]+it[1])/2}
   var pos=0L
   for((i,c) in cuts.withIndex()){if(c>pos){segs.add(Segment(pos,c,false,i-1,i));pos=c}}
   if(total>pos)segs.add(Segment(pos,total,false,cuts.size-1,-1))
   return segs
  }
  var pos=0L;var lastZ=-1
  for((zi,z) in pz.withIndex()){
   val mid=(z[0]+z[1])/2
   val soundEnd=if(z[0]<=0)0L else minOf(z[0]+p.paddingMs,mid)
   val nextStart=if(z[1]>=total)total else maxOf(z[1]-p.paddingMs,mid)
   if(soundEnd>pos)segs.add(Segment(pos,soundEnd,false,zi-1,zi))
   if(nextStart>soundEnd)segs.add(Segment(maxOf(soundEnd,pos),nextStart,true))
   pos=maxOf(pos,nextStart);lastZ=zi
  }
  if(total>pos)segs.add(Segment(pos,total,false,lastZ,-1))
  return segs
 }
 /** The pieces and pauses, in order, covering the whole clip. Pieces shorter than the shortest piece are joined to a neighbour. */
 fun plan(levels:DoubleArray,p:Params):List<Segment>{
  p.validate();val total=levels.size.toLong()*WINDOW_MS
  if(total<=0)return emptyList()
  var pz=pauses(levels,p).let{if(p.keepPauses)it.filter{z->z[0]>0 && z[1]<total} else it}
  while(true){
   val segs=build(pz,total,p);val sounds=segs.filter{!it.pause}
   if(sounds.size<=1)return segs
   val short=sounds.filter{it.lengthMs<p.minPieceMs}.minByOrNull{it.lengthMs} ?: return segs
   // Remove the pause on the side of the shorter neighbour, which joins the short piece to it.
   val at=segs.indexOf(short)
   val prevSound=segs.subList(0,at).lastOrNull{!it.pause};val nextSound=segs.subList(at+1,segs.size).firstOrNull{!it.pause}
   val joinLeft=when{short.before<0->false;short.after<0->true;prevSound==null->false;nextSound==null->true;else->prevSound.lengthMs<=nextSound.lengthMs}
   val victim=if(joinLeft)short.before else short.after
   if(victim<0)return segs
   pz=pz.filterIndexed{i,_->i!=victim}
  }
 }
 fun pieces(segs:List<Segment>)=segs.count{!it.pause}
 fun pauseCount(segs:List<Segment>)=segs.count{it.pause}
 fun describe(segs:List<Segment>,p:Params):String{
  val n=pieces(segs);val z=pauseCount(segs)
  if(n==0)return "Nothing to split"
  val longest=segs.filter{!it.pause}.maxOf{it.lengthMs};val shortest=segs.filter{!it.pause}.minOf{it.lengthMs}
  return n.toString()+(if(n==1)" piece" else " pieces")+", shortest "+sec(shortest)+", longest "+sec(longest)+
   (if(p.keepPauses)". Pauses are kept" else ". "+z+(if(z==1)" pause" else " pauses")+" would be removed, "+sec(segs.filter{it.pause}.sumOf{it.lengthMs})+" in all")
 }
 private fun sec(ms:Long)=SpokenTime.position(ms,1000)

 /** Split the clip at the segment boundaries. Remove mode also removes the pause pieces. Piece ids are in time order. */
 fun apply(p:MultitrackProject,clipId:String,segs:List<Segment>,newId:()->String):Result{
  val clip=requireNotNull(p.tracks.flatMap{it.clips}.firstOrNull{it.id==clipId}){"Unknown clip"}
  require(clip.fadeInFrames==0L && clip.fadeOutFrames==0L){"Clear the clip fades first. Splitting needs a clip without fades"}
  require(segs.isNotEmpty()){"Nothing to split"}
  fun frame(ms:Long)=(ms*p.rate/1000).coerceIn(0,clip.frames)
  val kept=ArrayList<Pair<Long,Segment>>()
  for(s in segs){val f=frame(s.startMs);if(kept.isEmpty() || f>kept.last().first)kept.add(f to s)}
  require(kept.first().first==0L){"Segments must start at the clip start"}
  val total=p.tracks.sumOf{it.clips.size.toLong()}
  require(total+kept.size-1<=10000){"Too many clips would result"}
  var q=p;var current=clipId;var prev=0L;val ids=ArrayList<String>();ids.add(clipId)
  for(i in 1 until kept.size){val at=kept[i].first;val right=newId();q=q.split(current,at-prev,right);current=right;prev=at;ids.add(right)}
  var removed=0
  val keepIds=ArrayList<String>()
  for(i in kept.indices){if(kept[i].second.pause){q=q.removeClip(ids[i]);removed++}else keepIds.add(ids[i])}
  q.validate()
  return Result(q,keepIds,removed)
 }
}

/** File names for exported pieces. Tokens: {name} {track} {n} {count} {start}. The number is zero padded. */
internal object PieceNames {
 const val DEFAULT_PATTERN="{name}-{n}"
 data class Naming(val base:String,val pattern:String=DEFAULT_PATTERN,val firstNumber:Int=1,val digits:Int=0)
 fun validate(n:Naming){
  require(n.pattern.isNotBlank() && n.pattern.length<=100){"Type a naming pattern, for example {name}-{n}"}
  require(n.firstNumber in 0..99999){"First number must be 0 to 99999"};require(n.digits in 0..6){"Digits must be 0 to 6, where 0 means automatic"}
 }
 fun name(n:Naming,track:String,index:Int,count:Int,startMs:Long):String{
  validate(n)
  val last=n.firstNumber+count-1
  val width=if(n.digits>0)n.digits else maxOf(3,last.toString().length)
  val num=(n.firstNumber+index).toString().padStart(width,'0')
  val out=n.pattern.replace("{name}",n.base).replace("{track}",track).replace("{n}",num).replace("{count}",count.toString())
   .replace("{start}",String.format(Locale.US,"%.3f",startMs/1000.0))
  return RenderOptions.cleanName(out,"Piece")
 }
 fun hasNumber(pattern:String)=pattern.contains("{n}")
}

/** Reads a clip from its source and gives one level per 10 ms window, including the clip gain. */
internal object PauseScan{
 fun levels(p:MultitrackProject,clipId:String,opener:MultitrackSourceAccess.Opener,cancelled:()->Boolean={false}):DoubleArray{
  val clip=requireNotNull(p.tracks.flatMap{it.clips}.firstOrNull{it.id==clipId}){"Unknown clip"}
  val source=requireNotNull(p.sources.firstOrNull{it.id==clip.sourceId}){"Clip source missing"}
  val win=(p.rate.toLong()*PauseSplit.WINDOW_MS/1000).toInt().coerceAtLeast(1)
  val windows=(clip.frames/win).toInt().coerceAtLeast(1)
  val out=DoubleArray(windows)
  MultitrackSourceAccess.ReadSession(opener).use{rs->
   var w=0
   while(w<windows){
    if(cancelled())throw java.util.concurrent.CancellationException("Analysis cancelled")
    val n=minOf(100,windows-w);val frames=n*win
    val start=clip.sourceStart+w.toLong()*win
    val count=minOf(frames,(source.frames-start).toInt())
    if(count<=0){for(k in 0 until n)out[w+k]=-120.0;w+=n;continue}
    val data=rs.reader.read(source,start,count);val ch=source.channels
    for(k in 0 until n){
     var sum=0.0;var c=0
     val from=k*win;val to=minOf(count,(k+1)*win)
     for(f in from until to)for(x in 0 until ch){val v=data[f*ch+x].toDouble();sum+=v*v;c++}
     out[w+k]=PauseSplit.levelDb(if(c==0)0.0 else sum/c,clip.gainDb)
    }
    w+=n
   }
  }
  return out
 }
}
