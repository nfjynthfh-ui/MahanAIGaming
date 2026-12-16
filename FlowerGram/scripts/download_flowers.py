import os, re, json, time, requests
from pathlib import Path
API='https://commons.wikimedia.org/w/api.php'
OUT=Path('app/src/main/assets/flowers'); OUT.mkdir(parents=True,exist_ok=True)
HEAD={'User-Agent':'FlowerGramOfflineApp/1.0 (educational personal project)'}
allowed=('CC0','CC BY','CC BY-SA','Public domain','Public Domain')
query='filetype:bitmap flowers'
params={'action':'query','format':'json','generator':'search','gsrsearch':query,'gsrnamespace':6,'gsrlimit':150,'prop':'imageinfo','iiprop':'url|extmetadata','iiurlwidth':1400}
r=requests.get(API,params=params,headers=HEAD,timeout=60); r.raise_for_status(); pages=r.json().get('query',{}).get('pages',{})
records=[]
for page in sorted(pages.values(),key=lambda x:x.get('title','')):
    info=(page.get('imageinfo') or [{}])[0]; meta=info.get('extmetadata') or {}
    license_name=re.sub('<[^>]+>','',meta.get('LicenseShortName',{}).get('value','')).strip()
    if not any(x.lower() in license_name.lower() for x in allowed): continue
    url=info.get('thumburl') or info.get('url')
    if not url: continue
    try:
        data=requests.get(url,headers=HEAD,timeout=45); data.raise_for_status()
        if len(data.content)<25000: continue
        idx=len(records)+1; path=OUT/f'flower_{idx:03d}.jpg'
        from PIL import Image
        import io
        im=Image.open(io.BytesIO(data.content)).convert('RGB')
        im.thumbnail((1400,1800))
        im.save(path,'JPEG',quality=86,optimize=True)
        records.append({'index':idx,'title':page.get('title',''),'license':license_name,'artist':re.sub('<[^>]+>','',meta.get('Artist',{}).get('value','')).strip(),'source':info.get('descriptionurl',''),'file':path.name})
        print(f'{idx}/150 {page.get("title")} [{license_name}]')
    except Exception as e: print('skip',page.get('title'),str(e)[:160])
if len(records)<150: raise SystemExit(f'Only {len(records)} licensed flower photos found; need 150 before building.')
Path('app/src/main/assets/flower_credits.json').write_text(json.dumps(records,ensure_ascii=False,indent=2),encoding='utf-8')
