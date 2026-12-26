import zipfile,collections,re,json
z=zipfile.ZipFile('build/qa/kew.zip')
names=open('assets/names.txt',encoding='utf8').read().splitlines()[:-1]
def key(n):
 n={'Sida abutifolia':'Sida abutilifolia','Yucca treculeana':'Yucca treculiana','Schinus terebinthifolius':'Schinus terebinthifolia','Andropogon gerardii':'Andropogon gerardi','Stenosiphon linifolius':'Stenosiphon linifolium'}.get(n,n)
 return ' '.join(n.replace('×','').split())
lookup={key(n):n for n in names}
rows={}
matches=collections.defaultdict(list)
def read():
 for line in z.open('wcvp_names.csv'):
  yield line.decode('utf8').strip().split('|')
for a in read():
 n=' '.join(filter(None,[a[6],a[8],a[10]]))
 if n in lookup or n in {''}:
  if n:matches[n].append(a)
ids=set()
for n in names:
 k=key(n)
 if k not in matches:k=' '.join(k.split()[:2])
 if k not in matches:continue
 a=sorted(matches[k],key=lambda a:(a[3]!='Accepted',a[3]!='Synonym',not a[23]))[0]
 rows[n]=a
 ids.add(a[23])
accepted={a[0]:a for a in read() if a[0] in ids}
rows={k:accepted.get(v[23],v) for k,v in rows.items()}
regions=collections.defaultdict(set)
for line in z.open('wcvp_distribution.csv'):
 a=line.split(b'|')
 if a[1].decode() in ids and a[8]==b'0' and a[9]==b'0' and a[10].strip()==b'0':regions[a[1].decode()].add(a[5].decode())
json.dump({n:[a[4],a[19],a[20],a[21],sorted(regions[a[0]]),a[28]] for n,a in rows.items()},open('build/qa/data.json','w'))
print(set(names)-rows.keys())
for i in [19,20]:print(collections.Counter(a[i] for a in rows.values()))
print(sorted(set().union(*regions.values())))

