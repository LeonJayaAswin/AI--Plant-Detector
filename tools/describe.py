"""Generate compact multilingual entries from the Kew checklist export."""
import json
from pathlib import Path
data=json.loads(Path('build/qa/data.json').read_text())
names=Path('assets/names.txt').read_text(encoding='utf8').splitlines()[:-1]
terms={line.split('|')[0]:line.split('|') for line in Path('tools/regions.txt').read_text(encoding='utf8').splitlines()}
for line in """annual|ஓராண்டுச் செடி|ఏకవార్షిక మొక్క|एकवर्षीय पौधा
biennial|ஈராண்டுச் செடி|రెండేళ్ల మొక్క|द्विवर्षीय पौधा
perennial|பல ஆண்டுகள் வாழும் செடி|బహువార్షిక మొక్క|बहुवर्षीय पौधा
tree|மரம்|చెట్టు|पेड़
shrub|புதர்|పొద|झाड़ी
subshrub|சிறு புதர்|చిన్న పొద|छोटी झाड़ी
climber|ஏறுகொடி|తీగ|बेल
liana|மரக்கொடி|కలప తీగ|काष्ठीय बेल
epiphyte|பிற தாவரங்களின் மேல் வளரும் செடி|ఇతర మొక్కలపై పెరిగే మొక్క|दूसरे पौधों पर उगने वाला पौधा
lithophyte|பாறைகளில் வளரும் செடி|రాళ్లపై పెరిగే మొక్క|चट्टानों पर उगने वाला पौधा
helophyte|சதுப்புநிலத் தாவரம்|చిత్తడి నేల మొక్క|दलदली पौधा
geophyte|நிலத்தடியில் உணவைச் சேமிக்கும் செடி|భూగర్భంలో ఆహారం నిల్వ చేసే మొక్క|भूमिगत अंग में भोजन संचित करने वाला पौधा
succulent|நீரைச் சேமிக்கும்|నీరు నిల్వ చేసే|पानी संचित करने वाला
climbing|பற்றி ஏறும்|పైకి ఎక్కే|चढ़ने वाला
scrambling|படர்ந்து வளரும்|విస్తరించే|फैलने वाला
rhizomatous|நிலத்தடித் தண்டுள்ள|నేలలో కాండం కలిగిన|प्रकंद वाला
tuberous|கிழங்குள்ள|దుంప కలిగిన|कंद वाला
bulbous|குமிழ்த்தண்டுள்ள|గడ్డ కలిగిన|शल्ककंद वाला
bamboo|மூங்கில்|వెదురు|बाँस
aquatic|நீரில் வளரும்|నీటిలో పెరిగే|जलीय
parasite|ஒட்டுண்ணித் தாவரம்|పరాన్న మొక్క|परजीवी पौधा
hemiparasitic|பகுதி ஒட்டுண்ணியான|పాక్షిక పరాన్నజీవి|अर्धपरजीवी
holoparasitic|முழு ஒட்டுண்ணியான|పూర్తి పరాన్నజీవి|पूर्ण परजीवी
holomycotrophic|பூஞ்சையிலிருந்து ஊட்டம் பெறும்|శిలీంధ్రాల నుంచి పోషణ పొందే|कवक से पोषण लेने वाला
temperate|மிதவெப்ப மண்டலம்|సమశీతోష్ణ ప్రాంతం|समशीतोष्ण क्षेत्र
subtropical|துணை வெப்ப மண்டலம்|ఉపఉష్ణ మండలం|उपोष्ण क्षेत्र
desert or dry shrubland|பாலைவனம் அல்லது வறண்ட புதர்நிலம்|ఎడారి లేదా పొడి పొదల ప్రాంతం|रेगिस्तान या शुष्क झाड़ीदार क्षेत्र
seasonally dry tropical|வறண்ட பருவம் உள்ள வெப்ப மண்டலம்|పొడి కాలం ఉండే ఉష్ణ మండలం|मौसमी सूखा वाला उष्णकटिबंध
wet tropical|ஈரமான வெப்ப மண்டலம்|తేమగల ఉష్ణ మండలం|आर्द्र उष्णकटिबंध
subalpine or subarctic|உயர்மலை அல்லது வட துருவத்தை ஒட்டிய பகுதி|ఎత్తైన పర్వత లేదా ఉపధ్రువ ప్రాంతం|ऊँचे पहाड़ या उपध्रुवीय क्षेत्र
montane tropical|வெப்ப மண்டல மலைப்பகுதி|ఉష్ణ మండల పర్వతాలు|उष्णकटिबंधीय पर्वत
moss|பாசித் தாவரம்|నాచు మొక్క|मॉस
liverwort|லிவர்வோர்ட்|లివర్‌వర్ట్|लिवरवर्ट
green seaweed|பச்சைக் கடற்பாசி|ఆకుపచ్చ సముద్ర శైవలం|हरा समुद्री शैवाल
red seaweed|சிவப்புக் கடற்பாசி|ఎర్ర సముద్ర శైవలం|लाल समुद्री शैवाल""".splitlines():
 t=line.split('|');terms[t[0]]=t
def growth(s,i):
 if not i:return s
 if s in terms:return terms[s][i]
 if ' or ' in s:return [' or ',' அல்லது ',' లేదా ',' या '][i].join(growth(w,i) for w in s.split(' or '))
 s=s.replace('hydro','aquatic ').replace('holoparasite','parasite').replace('epiphytic','epiphyte')
 return ' '.join(terms[w][i] for w in s.replace(',',' ').split() if w in terms)
tips={line.split('|')[0]:line.split('|')[1:] for line in Path('tools/traits.txt').read_text(encoding='utf8').splitlines()}
def describe(n,i):
 if n not in data:
  genus=n.split()[0]
  kind='liverwort' if genus in ['Conocephalum','Marchantia','Lunularia'] else 'green seaweed' if genus in ['Ulva','Cladophora','Codium'] else 'red seaweed' if genus in ['Halosaccion','Chondracanthus'] else 'moss'
  tip=(['Compare colour, branching and attachment to rock. Photograph the entire body, including its base.','நிறம், கிளைகள் மற்றும் பாறையில் ஒட்டியுள்ள விதத்தை ஒப்பிடுங்கள். அடிப்பகுதியுடன் முழுவதையும் படம் எடுக்கவும்.','రంగు, శాఖలు, రాళ్లకు అతుక్కున్న తీరును పోల్చండి. అడుగుతో సహా ఫోటో తీయండి.','रंग, शाखाओं और चट्टान से जुड़ाव को देखें। आधार सहित पूरी तस्वीर लें।'] if 'seaweed' in kind else ['It reproduces by spores. Look closely at the surface, branching and any spore capsules.','வித்துத் துகள்கள் மூலம் பெருகும். மேற்பரப்பு, கிளைகள், வித்துப் பைகளைப் பாருங்கள்.','బీజాంశాల ద్వారా పెరుగుతుంది. ఉపరితలం, శాఖలు, బీజాంశపు సంచులను చూడండి.','यह बीजाणुओं से फैलता है। सतह, शाखाओं और बीजाणु की थैलियों को देखें।'])
  return n+' · '+terms[kind][i]+'. '+tip[i]
 family,form,climate,accepted,regions,_=data[n]
 text=[f'{accepted} belongs to the {family} family.',f'{accepted} என்பது {family} குடும்பத்தைச் சேர்ந்தது.',f'{accepted} అనేది {family} కుటుంబానికి చెందినది.',f'{accepted}, {family} कुल की प्रजाति है।'][i]
 for val,labels in [(growth(form,i),['Growth form','வளர்ச்சி வகை','పెరుగుదల రకం','वृद्धि का प्रकार']),(terms[climate][i] if climate else '',['Typical habitat','பொதுவான வாழிடம்','సాధారణ ఆవాసం','सामान्य आवास']),(', '.join(terms[r][i] for r in regions[:5]).rstrip('.'),['Native range includes','இயற்கையாக வளரும் பகுதிகள்','సహజంగా పెరిగే ప్రాంతాలు','मूल क्षेत्र'])]:
  if val:text+=' '+labels[i]+' — '+val+('.' if i!=3 else '।')
 group=family if family in tips else 'fern' if family in ['Polypodiaceae','Aspleniaceae','Pteridaceae'] else 'woody' if 'tree' in form or 'shrub' in form else form if form in tips else 'other'
 return text+' '+tips[group][i]
with open('assets/profiles.tsv','w',encoding='utf8',newline='\n') as out:
 for n in names:
  print(n,*[describe(n,i) for i in range(4)],sep='\t',file=out)

