use std::collections::HashMap;
use std::panic::{catch_unwind,AssertUnwindSafe};
use df::tract::{DfParams,DfTract,RuntimeParams};
use ndarray::Array2;
use std::io::Read;
use sha2::{Digest,Sha256};

// Independent fail-closed PCM16 boundary. Android execution not yet qualified.
struct OwnedState { runtime:DfTract, input:Array2<f32>, staged:Array2<f32>, pcm:[u8;960] }
struct SafeRegistry { states:HashMap<u64,OwnedState> }
impl SafeRegistry {
 fn new()->Self {Self{states:HashMap::new()}}
 fn load(&mut self,path:&str)->Result<u64,String> {
  if self.states.len()>=4{return Err("session limit".into());}
  let result=catch_unwind(AssertUnwindSafe(||->anyhow::Result<DfTract>{
   let verified=read_pinned(path)?;
   let state=DfTract::new(DfParams::from_bytes(&verified)?,&RuntimeParams::default_with_ch(1))?;
   anyhow::ensure!(state.sr==48000&&state.hop_size==480,"unexpected frame contract");Ok(state)
  }));
  let state=match result {Ok(Ok(s))=>s,Ok(Err(e))=>return Err(format!("load: {e:#}")),Err(_)=>return Err("load panic contained".into())};
  static NEXT:AtomicU64=AtomicU64::new(1);
  let id=NEXT.fetch_update(Ordering::Relaxed,Ordering::Relaxed,|n|n.checked_add(1).filter(|x|*x<=i64::MAX as u64)).map_err(|_|"handle exhaustion")?;self.states.insert(id,OwnedState{runtime:state,input:Array2::zeros((1,480)),staged:Array2::zeros((1,480)),pcm:[0;960]});Ok(id)
 }
 fn close(&mut self,id:u64)->bool {self.states.remove(&id).is_some()}
 fn process(&mut self,id:u64,input:&[f32],output:&mut[f32])->Result<f32,String> {
  if input.len()!=480||output.len()!=480||!input.iter().all(|x|x.is_finite()){return Err("invalid caller frame".into());}
  let state=self.states.get_mut(&id).ok_or("unknown handle")?;
  state.input.as_slice_mut().unwrap().copy_from_slice(input);
  state.staged.fill(0.);
  let result=catch_unwind(AssertUnwindSafe(||state.runtime.process(state.input.view(),state.staged.view_mut())));
  match result {
   Ok(Ok(lsnr)) if lsnr.is_finite()&&state.staged.iter().all(|x|x.is_finite())=>{output.copy_from_slice(state.staged.as_slice().unwrap());Ok(lsnr)},
   _=>{self.states.remove(&id);Err("processing failed; handle retired; output unchanged".into())}
  }
 }
 fn process_pcm16(&mut self,id:u64,buffer:&mut[u8])->Result<f32,String> {
  if buffer.len()!=960{return Err("invalid PCM16 frame".into());}
  let state=self.states.get_mut(&id).ok_or("unknown handle")?;
  for(i,b)in buffer.chunks_exact(2).enumerate(){state.input[[0,i]]=i16::from_le_bytes([b[0],b[1]])as f32/32768.;}
  state.staged.fill(0.);
  let result=catch_unwind(AssertUnwindSafe(||state.runtime.process(state.input.view(),state.staged.view_mut())));
  match result {
   Ok(Ok(lsnr)) if lsnr.is_finite()&&state.staged.iter().all(|x|x.is_finite())=>{
    for(i,x)in state.staged.iter().enumerate(){let q=quantize(*x);state.pcm[i*2..i*2+2].copy_from_slice(&q.to_le_bytes());}
    buffer.copy_from_slice(&state.pcm);Ok(lsnr)
   },
   _=>{self.states.remove(&id);Err("processing failed; handle retired; PCM unchanged".into())}
  }
 }

}
fn read_pinned(path:&str)->anyhow::Result<Vec<u8>> {
 let mut file=std::fs::File::open(path)?;let meta=file.metadata()?;
 anyhow::ensure!(meta.is_file(),"Model must be regular file");
 let expected=match meta.len(){
  7983136=>"c94d91f70911001c946e0fabb4aa9adc37045f45a03b56008cb0c8244cb63616",
  _=>anyhow::bail!("Unqualified model size")
 };
 let size=meta.len()as usize;let mut bytes=Vec::with_capacity(size);
 (&mut file).take(size as u64+1).read_to_end(&mut bytes)?;
 anyhow::ensure!(bytes.len()==size,"Model size changed");
 let hash=format!("{:x}",Sha256::digest(&bytes));anyhow::ensure!(hash==expected,"Model hash mismatch");
 // Parse precisely the validated bytes, not a reopened mutable path.
 Ok(bytes)
}
fn quantize(x:f32)->i16 {(x*32768.).round().clamp(-32768.,32767.) as i16}

use std::cell::RefCell;
use std::sync::atomic::{AtomicU64,Ordering};
use jni::{JNIEnv,objects::{JClass,JString,JByteBuffer},sys::{jlong,jfloat,jboolean,JNI_FALSE,JNI_TRUE}};
thread_local! {static REGISTRY:RefCell<SafeRegistry>=RefCell::new(SafeRegistry::new());}
fn with_registry<T>(f:impl FnOnce(&mut SafeRegistry)->Result<T,String>)->Result<T,String>{REGISTRY.with(|r|f(&mut *r.try_borrow_mut().map_err(|_|"Native registry busy")?))}
fn guarded<T>(f:impl FnOnce()->Result<T,String>)->Result<T,String>{match catch_unwind(AssertUnwindSafe(f)){Ok(v)=>v,Err(_)=>Err("Native boundary panic contained".into())}}
fn error(env:&mut JNIEnv,message:String){let _=env.throw_new("java/lang/IllegalStateException",message);}
#[no_mangle]
pub extern "system" fn Java_com_fathi_voicerecorder_DeepFilterNative_create(mut env:JNIEnv,_class:JClass,path:JString)->jlong{
 let result=guarded(||{
  let path:String=env.get_string(&path).map_err(|e|e.to_string())?.into();
  if path.is_empty(){return Err("Empty model path".into());}
  let id=with_registry(|r|r.load(&path))?;
  Ok(id as jlong)
 });
 match result{Ok(id)=>id,Err(e)=>{error(&mut env,e);0}}
}
#[no_mangle]
pub extern "system" fn Java_com_fathi_voicerecorder_DeepFilterNative_process(mut env:JNIEnv,_class:JClass,id:jlong,buffer:JByteBuffer)->jfloat{
 let result=guarded(||{
  if id<=0{return Err("Invalid native handle".into());}
  // Native repeats Java-side checks before forming any writable slice.
  if env.call_method(&buffer,"isReadOnly","()Z",&[]).map_err(|e|e.to_string())?.z().map_err(|e|e.to_string())?{return Err("Read-only PCM buffer".into());}
  let pos=env.call_method(&buffer,"position","()I",&[]).map_err(|e|e.to_string())?.i().map_err(|e|e.to_string())?;
  let limit=env.call_method(&buffer,"limit","()I",&[]).map_err(|e|e.to_string())?.i().map_err(|e|e.to_string())?;
  let cap=env.get_direct_buffer_capacity(&buffer).map_err(|e|e.to_string())?;
  if cap!=960||pos!=0||limit!=960{return Err("Expected complete direct 960-byte PCM16 frame".into());}
  let ptr=env.get_direct_buffer_address(&buffer).map_err(|e|e.to_string())?;
  
  // JNI call is synchronous. Java caller owns the buffer and must not access it concurrently.
  let bytes=unsafe{std::slice::from_raw_parts_mut(ptr,960)};
  with_registry(|r|r.process_pcm16(id as u64,bytes))
 });
 match result{Ok(value)=>value,Err(e)=>{error(&mut env,e);f32::NAN}}
}
#[no_mangle]
pub extern "system" fn Java_com_fathi_voicerecorder_DeepFilterNative_destroy(mut env:JNIEnv,_class:JClass,id:jlong)->jboolean{
 let result=guarded(||{
  if id<=0{return Ok(false);}
  with_registry(|r|Ok(r.close(id as u64)))
 });
 match result{Ok(true)=>JNI_TRUE,Ok(false)=>JNI_FALSE,Err(e)=>{error(&mut env,e);JNI_FALSE}}
}

#[no_mangle]
pub extern "system" fn Java_com_fathi_voicerecorder_DeepFilterNative_processFloat(mut env:JNIEnv,_class:JClass,id:jlong,buffer:JByteBuffer)->jfloat{
 let result=guarded(||{
  if id<=0{return Err("Invalid handle".into());}
  let ro=env.call_method(&buffer,"isReadOnly","()Z",&[]).map_err(|e|e.to_string())?.z().map_err(|e|e.to_string())?;
  let pos=env.call_method(&buffer,"position","()I",&[]).map_err(|e|e.to_string())?.i().map_err(|e|e.to_string())?;
  let lim=env.call_method(&buffer,"limit","()I",&[]).map_err(|e|e.to_string())?.i().map_err(|e|e.to_string())?;
  if ro||pos!=0||lim!=1920||env.get_direct_buffer_capacity(&buffer).map_err(|e|e.to_string())?!=1920{return Err("Expected writable full direct float frame".into());}
  let ptr=env.get_direct_buffer_address(&buffer).map_err(|e|e.to_string())?;
  let bytes=unsafe{std::slice::from_raw_parts_mut(ptr,1920)};
  let mut input=[0f32;480];let mut output=[0f32;480];
  for(i,b)in bytes.chunks_exact(4).enumerate(){input[i]=f32::from_le_bytes(b.try_into().unwrap());}
  let snr=with_registry(|r|r.process(id as u64,&input,&mut output))?;
  for(i,v)in output.iter().enumerate(){bytes[i*4..i*4+4].copy_from_slice(&v.to_le_bytes());}Ok(snr)
 });match result{Ok(v)=>v,Err(e)=>{error(&mut env,e);f32::NAN}}
}
#[no_mangle]
pub extern "system" fn Java_com_fathi_voicerecorder_DeepFilterNative_configure(mut env:JNIEnv,_class:JClass,id:jlong,atten:jfloat,pf:jboolean,beta:jfloat,min:jfloat,erb:jfloat,dfmax:jfloat){
 let result=guarded(||{
  if ![atten,beta,min,erb,dfmax].iter().all(|v|v.is_finite())||!(0.01..=100.).contains(&atten)||!(0.0..=1.).contains(&beta)||![min,erb,dfmax].iter().all(|v|(-100.0..=100.).contains(v))||min>dfmax||dfmax>erb{return Err("Invalid DeepFilter settings".into());}
  with_registry(|r|{
   let state=r.states.get_mut(&(id as u64)).ok_or("Unknown handle")?;
   state.runtime.set_atten_lim(atten);state.runtime.set_pf_beta(if pf==JNI_TRUE{beta}else{0.});
   state.runtime.min_db_thresh=min;state.runtime.max_db_erb_thresh=erb;state.runtime.max_db_df_thresh=dfmax;Ok(())
  })
 });if let Err(e)=result{error(&mut env,e)}
}
