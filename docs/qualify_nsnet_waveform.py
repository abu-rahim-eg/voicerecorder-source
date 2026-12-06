from pathlib import Path
import numpy as np,onnxruntime as ort,json,hashlib
from scipy.io import wavfile
from scipy.signal import resample_poly
r=Path('/tmp/vr-engine-artifacts');o=Path('/downloads/nsnet2-stateful-qualification');o.mkdir(exist_ok=True)
sr,raw=wavfile.read(r/'gtcrn-stream-test_wavs-mix.wav');x0=raw.astype(np.float64)/32768;reports=[]
for rate,name,hidden in [(16000,'nsnet2-20ms-baseline',400),(48000,'nsnet2-20ms-48k-baseline',600)]:
 x=x0 if rate==16000 else resample_poly(x0,3,1)
 if rate==16000:
  n=320;hop=160;nf=320;w=np.sqrt(np.hanning(n));frames=int(np.ceil((len(x)+hop)/hop))-1;p=np.pad(x,(0,frames*hop+n-len(x)));s=np.fft.rfft(np.lib.stride_tricks.sliding_window_view(p,n)[::hop][:frames]*w,n=nf)
 else:
  n=960;hop=512;nf=1024;w=np.sqrt(.5-.5*np.cos(2*np.pi*np.arange(n)/n));frames=int(np.ceil(max(0,len(x)-n)/hop))+1;p=np.pad(x,(0,(frames-1)*hop+n-len(x)));s=np.fft.rfft(np.lib.stride_tricks.sliding_window_view(p,n)[::hop]*w,n=nf)
 features=np.log10(np.maximum(abs(s)**2,1e-12)).astype(np.float32)[None];op=ort.SessionOptions();op.intra_op_num_threads=1;op.inter_op_num_threads=1
 a=ort.InferenceSession(str(r/(name+'.onnx')),op,providers=['CPUExecutionProvider']);b=ort.InferenceSession(str(r/(name+'-stateful.onnx')),op,providers=['CPUExecutionProvider']);ref=a.run(None,{'input':features})[0];states={f'stream_state_{i}':np.zeros((1,1,hidden),np.float32) for i in range(2)};parts=[]
 for start in range(0,len(s),11):
  y,*st=b.run(None,{'input':features[:,start:start+11],**states});parts.append(y);states=dict(zip(states,st))
 masks=np.concatenate(parts,axis=1);err=float(np.max(abs(masks-ref)));assert err<1e-6
 gain=masks[0];gain=np.clip(gain,1e-4,1) if rate==16000 else gain
 result=np.zeros((len(s)-1)*hop+n);divisor=np.zeros_like(result)
 for i,z in enumerate(s*gain):
  result[i*hop:i*hop+n]+=np.fft.irfft(z,nf)[:n]*w
  divisor[i*hop:i*hop+n]+=w*w
 if rate==48000:
  # Owner awin is dual window over hop residue classes, not a per-recording edge normalization.
  dual=np.array([sum(w[j::hop]**2) for j in range(hop)])
  result/=dual[np.arange(len(result))%hop]
 result=result[:len(x)];assert len(result)==len(x)
 def pcm(v):return np.round(np.clip(v,-1,32767/32768)*32768).astype('<i2')
 wavfile.write(o/f'NSNet2-{rate}-original.wav',rate,pcm(x));wavfile.write(o/f'NSNet2-{rate}-processed.wav',rate,pcm(result));wavfile.write(o/f'NSNet2-{rate}-comparison.wav',rate,pcm(np.concatenate([x,np.zeros(rate),result])))
 reports.append({'rate':rate,'samples':len(x),'frames':len(s),'chunk_frames':11,'max_mask_error_vs_original_full_sequence':err,'source_original_sha256':hashlib.sha256((r/(name+'.onnx')).read_bytes()).hexdigest(),'derived_model_sha256':hashlib.sha256((r/(name+'-stateful.onnx')).read_bytes()).hexdigest(),'window':n,'fft':nf,'hop':hop,'boundary':'right-zero-padded to flush partial final frame; exact original duration retained; owner onset taper preserved','scope':'host reference.16k same approved framing;48k uses owner960window/1024FFT/512hop dual-window path, with explicit full-duration final-frame extension.'})
(o/'qualification.json').write_text(json.dumps(reports,indent=2)+'\n');print(json.dumps(reports,indent=2))
