#!/bin/bash
set -e
cd ~/workspace/proactivity/kitab-santri-20261220
SDK=~/workspace/tools/android-sdk/android-14
JAVAC=~/workspace/tools/jdk17/bin/javac
AJAR=~/workspace/tools/android-platform-34/android.jar
rm -rf v129/build v129/assets v129/res/raw
mkdir -p v129/build/classes v129/build/dex v129/build/gen v129/assets/kitab v129/assets/fonts v129/res/raw
# isi kitab lama
cp decoded107/assets/kitab/*.json v129/assets/kitab/
# tambahan baru
cp v108-data/istikharah.json v108-data/dhuha.json v108-data/ied.json v108-data/zakatfitrah.json \
   v108-data/ziarahwali.json v108-data/haul.json v108-data/doasalamat.json \
   v108-data/rahbiyah.json v108-data/aqidatulawam.json v129/assets/kitab/
# surah waqaf uthmani
cp waqaf-src/surah-18.json waqaf-src/surah-36.json waqaf-src/surah-56.json waqaf-src/surah-67.json v129/assets/kitab/
cp v108-data/surah-48.json v129/assets/kitab/
# katalog gabungan
python3 - <<'PY'
import json
old=json.load(open('v129/assets/kitab/catalog.json'))
add=json.load(open('v108-data/catalog-tambahan.json'))
entries=add['kitab'] if isinstance(add,dict) else add
ids={k['id'] for k in old['kitab']}
for e in entries:
    if e['id'] not in ids:
        old['kitab'].append(e); ids.add(e['id'])
json.dump(old,open('v129/assets/kitab/catalog.json','w'),ensure_ascii=False)
print('katalog total',len(old['kitab']))
PY
# Perbaiki penanda tidak seimbang simtudurror (butir 96/97 kutipan terbelah
# antar-butir, butir 128 belum ditutup) lalu validasi semua kitab:
# build gagal kalau ada butir dengan jumlah buka != tutup.
python3 - <<'PYEOF'
import json, glob, sys
fn='v129/assets/kitab/simtudurror.json'
d=json.load(open(fn))
for b in d['butir']:
    if b.get('nomor')==96 and b['arab'].count('\uFD3F')>b['arab'].count('\uFD3E'):
        b['arab']=b['arab'].rstrip()+'\uFD3E'
    if b.get('nomor')==97 and b['arab'].count('\uFD3E')>b['arab'].count('\uFD3F'):
        b['arab']='\uFD3F'+b['arab'].lstrip()
    if b.get('nomor')==128 and b['arab'].count('\uFD3F')>b['arab'].count('\uFD3E'):
        b['arab']=b['arab'].rstrip()+'\uFD3E'
json.dump(d,open(fn,'w'),ensure_ascii=False)
bad=[]
for f in glob.glob('v129/assets/kitab/*.json'):
    try: data=json.load(open(f))
    except Exception: continue
    def walk(o):
        if isinstance(o,dict):
            a=o.get('arab')
            if isinstance(a,str) and a.count('\uFD3F')!=a.count('\uFD3E'):
                bad.append((f,o.get('nomor'),a.count('\uFD3F'),a.count('\uFD3E')))
            for v in o.values(): walk(v)
        elif isinstance(o,list):
            for v in o: walk(v)
    walk(data)
if bad:
    print('PENANDA TIDAK SEIMBANG:',bad); sys.exit(1)
print('validasi penanda: semua butir seimbang')
PYEOF
cp fonts/ScheherazadeNew-Regular.ttf v129/assets/fonts/
cp decoded107/res/font/plus_jakarta_sans.ttf v129/assets/fonts/PlusJakartaSans.ttf
cp decoded107/res/drawable-nodpi/logo_pontren.png v129/assets/
cp decoded107/res/raw/azan_subuh.mp3 decoded107/res/raw/azan_selain_subuh.mp3 v129/res/raw/
$SDK/aapt2 compile --dir v129/res -o v129/build/res.zip
$SDK/aapt2 link -o v129/build/unsigned.apk -I $AJAR --manifest v129/AndroidManifest.xml -A v129/assets --java v129/build/gen v129/build/res.zip
$JAVAC -encoding UTF-8 -source 8 -target 8 -cp $AJAR -d v129/build/classes \
  $(find v129/build/gen -name '*.java') v129/src/id/pontrennurulhidayah/kitabsantri/*.java
$SDK/d8 --lib $AJAR --min-api 24 --output v129/build/dex $(find v129/build/classes -name '*.class')
cp v129/build/unsigned.apk v129/build/withdex.apk
cd v129/build/dex && zip -q ../withdex.apk classes*.dex && cd ../../..
$SDK/zipalign -f -p 4 v129/build/withdex.apk v129/build/aligned.apk
PW=$(cat ~/workspace/nurul-hidayah-app/nurulhidayah.keystore.pw)
$SDK/apksigner sign --ks ~/workspace/nurul-hidayah-app/nurulhidayah.keystore \
  --ks-pass pass:$PW --key-pass pass:$PW --min-sdk-version 21 \
  --v1-signing-enabled true --v2-signing-enabled true --v3-signing-enabled true \
  --out KitabSantri-NurulHidayah-v1.2.9.apk v129/build/aligned.apk
$SDK/apksigner verify --verbose --print-certs KitabSantri-NurulHidayah-v1.2.9.apk
$SDK/zipalign -c -p 4 KitabSantri-NurulHidayah-v1.2.9.apk && echo ZIPALIGN_OK
$SDK/aapt dump badging KitabSantri-NurulHidayah-v1.2.9.apk | head -4
ls -l KitabSantri-NurulHidayah-v1.2.9.apk; sha256sum KitabSantri-NurulHidayah-v1.2.9.apk
unzip -l KitabSantri-NurulHidayah-v1.2.9.apk | grep -E "assets/kitab|classes|raw/" | head -60
