from pathlib import Path
import json,hashlib
import onnx
from onnx import helper,TensorProto
import onnxruntime as ort
import numpy as np
root=Path('/tmp/vr-engine-artifacts');reports=[]
for name,features,hidden in [('nsnet2-20ms-baseline.onnx',161,400),('nsnet2-20ms-48k-baseline.onnx',513,600)]:
 p=root/name;m=onnx.load(p);grus=[n for n in m.graph.node if n.op_type=='GRU']
 for i,n in enumerate(grus):
  state='stream_state_'+str(i);n.input[5]=state;m.graph.input.append(helper.make_tensor_value_info(state,TensorProto.FLOAT,[1,'batch_size',hidden]));m.graph.output.append(helper.make_tensor_value_info(n.output[1],TensorProto.FLOAT,[1,'batch_size',hidden]))
 onnx.checker.check_model(m);dest=p.with_name(p.stem+'-stateful.onnx');onnx.save(m,dest)
 options=ort.SessionOptions();options.intra_op_num_threads=1;options.inter_op_num_threads=1
 a=ort.InferenceSession(str(p),options,providers=['CPUExecutionProvider']);b=ort.InferenceSession(str(dest),options,providers=['CPUExecutionProvider'])
 rng=np.random.default_rng(123);x=rng.normal(-4,2,(1,97,features)).astype(np.float32);reference=a.run(None,{'input':x})[0];states={f'stream_state_{i}':np.zeros((1,1,hidden),np.float32) for i in range(2)};ys=[]
 for start in range(0,97,7):
  y,*st=b.run(None,{'input':x[:,start:start+7],**states});ys.append(y);states=dict(zip(states,st))
 output=np.concatenate(ys,axis=1);error=float(np.max(abs(output-reference)));assert error<1e-6,error
 report={'source':name,'source_sha256':hashlib.sha256(p.read_bytes()).hexdigest(),'derived':dest.name,'derived_sha256':hashlib.sha256(dest.read_bytes()).hexdigest(),'change':'Expose two existing GRU initial states as inputs and final states as outputs; weights and all processing nodes otherwise unchanged.','fixture':'seed123 Gaussian logpower input97frames,7-frame chunks','max_mask_error_vs_full_sequence':error,'runtime':ort.__version__,'scope':'host technical qualification only. Not Android or listening acceptance.'};reports.append(report)
(root/'NSNET2-STATEFUL-QUALIFICATION.json').write_text(json.dumps(reports,indent=2)+'\n');print(json.dumps(reports,indent=2))
