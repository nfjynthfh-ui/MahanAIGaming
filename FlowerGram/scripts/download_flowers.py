import re, json, requests, io
from pathlib import Path
from PIL import Image

API='https://commons.wikimedia.org/w/api.php'
OUT=Path('app/src/main/assets/flowers')
OUT.mkdir(parents=True,exist_ok=True)
HEAD={'User-Agent':'FlowerGramOfflineApp/1.0 (personal offline flower gallery)'}
ALLOWED=('CC0','CC BY','CC BY-SA','Public domain','Public Domain')
records=[]
continue_token=None
seen=set()

while len(records)<150:
    params={'action':'query','format':'json','generator':'search','gsrsearch':'filetype:bitmap flowers','gsrnamespace':6,'gsrlimit':500,'prop':'imageinfo','iiprop':'url|extmetadata','iiurlwidth':1600}
    if continue_token: params['gsroffset']=continue_token
    response=requests.get(API,params=params,headers=HEAD,timeout=60)
    response.raise_for_status()
    payload=response.json()
    pages=payload.get('query',{}).get('pages',{})
    for page in sorted(pages.values(),key=lambda x:x.get('title','')):
        title=page.get('title','')
        if title in seen: continue
        seen.add(title)
        info=(page.get('imageinfo') or [{}])[0]
        meta=info.get('extmetadata') or {}
        license_name=re.sub('<[^>]+>','',meta.get('LicenseShortName',{}).get('value','')).strip()
        if not any(x.lower() in license_name.lower() for x in ALLOWED): continue
        url=info.get('thumburl') or info.get('url')
        if not url: continue
        try:
            image_response=requests.get(url,headers=HEAD,timeout=45)
            image_response.raise_for_status()
            if len(image_response.content)<25000: continue
            image=Image.open(io.BytesIO(image_response.content)).convert('RGB')
            image.thumbnail((1400,1800))
            index=len(records)+1
            filename=f'flower_{index:03d}.jpg'
            image.save(OUT/filename,'JPEG',quality=87,optimize=True)
            records.append({
                'index':index,
                'title':title,
                'license':license_name,
                'artist':re.sub('<[^>]+>','',meta.get('Artist',{}).get('value','')).strip(),
                'source':info.get('descriptionurl',''),
                'file':filename
            })
            print(f'{len(records)}/150 {title} ({license_name})')
            if len(records)>=150: break
        except Exception as error:
            print('Skipped',title,str(error)[:120])
    cont=payload.get('continue',{})
    continue_token=cont.get('gsroffset')
    if not continue_token: break

if len(records)!=150:
    raise SystemExit(f'Expected 150 licensed photos, found {len(records)}; refusing to build an incomplete gallery.')
Path('app/src/main/assets/flower_credits.json').write_text(json.dumps(records,ensure_ascii=False,indent=2),encoding='utf-8')
