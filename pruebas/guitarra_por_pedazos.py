# Copia en Python de la lógica de Separador.separarGuitarra (por pedazos, corriendo el búfer) para compararla con infer.py
import numpy as np, subprocess, onnxruntime as ort
def leer(f):
    raw=subprocess.run(['ffmpeg','-loglevel','error','-i',f,'-f','f32le','-ac','2','-ar','44100','-'],capture_output=True).stdout
    return np.frombuffer(raw,np.float32).reshape(-1,2).T.copy()
mix=leer('/home/claude/pista/mezcla.wav')[:, :44100*30]; n=mix.shape[1]
o=ort.SessionOptions(); o.graph_optimization_level=ort.GraphOptimizationLevel.ORT_DISABLE_ALL; o.enable_cpu_mem_arena=False; o.intra_op_num_threads=2
s=ort.InferenceSession('guitarra_htdemucs6s_fp16.onnx',o,providers=['CPUExecutionProvider'])
N=343980; ov=N//4; paso=N-ov
ven=np.ones(N,np.float32); f=np.arange(ov,dtype=np.float32)/(ov-1); ven[:ov]=f; ven[N-ov:]=f[::-1]
tro=max(1,(n+paso-1)//paso); acc=np.zeros((2,N)); pw=np.zeros(N); salida=[]
for i in range(tro):
    ini=i*paso; largo=min(N,n-ini)
    x=np.zeros((1,2,N),np.float32); x[0,:,:largo]=mix[:,ini:ini+largo]
    y=s.run(None,{'mix':x})[0][0]
    acc[:,:largo]+=y[4][:,:largo]*ven[:largo]; pw[:largo]+=ven[:largo]
    listo=largo if i==tro-1 else paso
    salida.append(acc[:,:listo]/np.maximum(pw[:listo],1e-8))
    acc=np.concatenate([acc[:,listo:],np.zeros((2,listo))],1); pw=np.concatenate([pw[listo:],np.zeros(listo)])
a=np.concatenate(salida,1)
import sys; sys.argv=['x']; import infer; from pathlib import Path
b=infer.separate(mix,44100,model_path=Path('guitarra_htdemucs6s_fp16.onnx'))['guitar']
print('largo',a.shape,b.shape,'dif max',float(np.abs(a-b).max()),'escala',float(np.abs(b).max()))
