from pathlib import Path
import numpy as np,glob,zipfile
from PIL import Image,ImageOps
from ai_edge_litert.interpreter import Interpreter
apk=zipfile.ZipFile('LeafLens.apk')
names=apk.read('assets/names.txt').decode().splitlines()
m=Interpreter(model_content=apk.read('assets/plants.tflite'))
m.allocate_tensors()
def test(x):
 m.set_tensor(m.get_input_details()[0]['index'],x[None])
 m.invoke()
 y=m.get_tensor(m.get_output_details()[0]["index"])[0].astype(int)
 j,k=y.argsort()[-2:][::-1]
 return ('?' if y[j]<40 or y[j]-y[k]<10 else '')+names[j]+':'+str(y[j])
def scan(im,dim):
 results=[]
 for z in [1,.6,.4]:
  side=int(min(im.size)*z)
  a,b=(im.width-side)//2,(im.height-side)//2
  x=np.asarray(im.crop((a,b,a+side,b+side)).resize((224,224),Image.Resampling.BILINEAR))
  x=(x*dim).astype('uint8')
  gain=min(6,95/max(1,x.mean())) if x.mean()<55 else 1
  for mult in [gain,gain*1.75]:
   results.append(test(np.minimum(x*float(mult),255).astype('uint8')))
 return results
def choose(results):
 views={}
 for i,s in enumerate(results):
  label,score=s.split(':')
  if label.startswith('?') or int(score)<60:continue
  views.setdefault(label,[]).append((i//2,int(score)))
 choices=[(max(score for _,score in arr),label) for label,arr in views.items() if len(set(i for i,_ in arr))>=2]
 peak,label=max(choices,default=(0,'None'))
 return label if peak>=140 and label!='None' else 'retry'
for f in sorted(glob.glob('build/qa/*.jpg')):
 im=Image.open(f).convert('RGB')
 print(f,choose(scan(im,1)),choose(scan(im,.15)) if Path(f).name[0].isupper() else '')
for v in [0,60,255]:print(v,choose(scan(Image.new('RGB',(512,512),(v,v,v)),1)))
