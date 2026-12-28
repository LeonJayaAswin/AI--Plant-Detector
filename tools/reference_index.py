import sys
from pathlib import Path
root=Path('build/qa')
sys.path.insert(0,str(root/'runtime'))
import numpy as np,onnxruntime as ort
from PIL import Image,ImageOps
opts=ort.SessionOptions()
opts.intra_op_num_threads=3
session=ort.InferenceSession('assets/house.onnx',opts)
def unit(a):
 return a/(np.linalg.norm(a,axis=-1,keepdims=True)+1e-9)
def embed(pic):
 x=np.asarray(pic.resize((224,224),Image.Resampling.BILINEAR))/255
 x=(x-[.485,.456,.406])/[.229,.224,.225]
 y=session.run(None,{'pixel_values':x.transpose(2,0,1)[None].astype('float32')})[0][0]
 return unit(np.stack([y[0],y[1:].mean(0)]))
def load(path):return ImageOps.exif_transpose(Image.open(path)).convert('RGB')

# Rebuild from the fixed public reference set only. Never use test photos.
import collections, struct
from urllib.request import urlopen
refs=collections.defaultdict(list)
cache=root/'ref'
cache.mkdir(exist_ok=True,parents=True)
for line in Path('tools/reference-sources.tsv').read_text(encoding='utf8').splitlines():
    filename,url,observation=line.split('\t')
    assert url.startswith('https://inaturalist-open-data.s3.amazonaws.com/photos/')
    assert Path(filename).name==filename
    path=cache/filename
    if not path.exists():
        with urlopen(url,timeout=30) as response:
            path.write_bytes(response.read())
    refs[filename.split('_')[0]].append(embed(load(path)))

with open('assets/references.bin','wb') as out:
    out.write(struct.pack('>i',len(refs)))
    for name,rows in sorted(refs.items()):
        assert len(rows)>=3 and name.isascii()
        out.write(struct.pack('>H',len(name))+name.encode()+struct.pack('>i',len(rows)))
        out.write(np.asarray(rows,dtype='>f4').tobytes())
