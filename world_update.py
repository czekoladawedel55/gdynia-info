"""Cache public RSS headlines by country and selected cities. No full-text scraping."""
import json, re, time, urllib.parse, urllib.request, xml.etree.ElementTree as ET
from pathlib import Path
from datetime import datetime, timezone, timedelta
from email.utils import parsedate_to_datetime
from concurrent.futures import ThreadPoolExecutor
P=Path('site/world'); C=json.loads((P/'catalog.json').read_text()); now=datetime.now(timezone.utc)
template=(P/'index.html').read_text()
for c in C:
    d=P/c['code'];d.mkdir(exist_ok=True)
    (d/'index.html').write_text(template.replace('<html lang="en">','<html lang="'+c['lang']+'" data-country="'+c['code']+'">',1).replace('<head>','<head><base href="../">',1),encoding='utf-8')
def out(c,i):
    return P/'feeds'/c['code']/('country.json' if i is None else f'city-{i}.json')
def age(p):
    try:return (now-datetime.fromisoformat(json.loads(p.read_text())['checked_at'])).total_seconds()
    except Exception:return 1e12
# Rotate across the directory instead of hammering hundreds of feeds every 5 minutes.
priority='PL DE GB US FR ES IT CA AU JP CZ SK UA NL SE NO DK FI IE PT BR IN KR'.split()
jobs=[]
for c in C:
    for i in [None]+list(range(len(c['cities']))):
        p=out(c,i);a=age(p);rank=priority.index(c['code']) if c['code'] in priority else 100
        if a>=3600:
            jobs.append((a,rank,c,i,p))
jobs.sort(key=lambda t:(-t[0],t[1],t[3] is not None))
jobs=jobs[:48]
def safe_title(t):
    # Avoid graphic or explicit headlines in the built-in regional index.
    return not re.search(r'\b(suicide|self.harm|porn|pornography|rape|gore|graphic|beheading|massacre|samobój\w*|gwałt\w*|pornograf\w*|selbstmord|vergewaltigung|suicid\w*|violaci[oó]n)\b',t,re.I)
def fetch(job):
    _,_,c,i,p=job
    lang=c['lang'];country=c['code'];place=c['name'] if i is None else c['cities'][i]
    # Explicit regional search; Google may not offer every country/language as an edition.
    q=('"'+place.replace('"','')+'"'+(' "'+c['name'].replace('"','')+'"' if i is not None else '')+' when:7d')
    url='https://news.google.com/rss/search?'+urllib.parse.urlencode({'q':q,'hl':lang,'gl':country,'ceid':country+':'+lang})
    try:
        req=urllib.request.Request(url,headers={'User-Agent':'WorldINFO/1.0 RSS reader'})
        with urllib.request.urlopen(req,timeout=12) as r:
            if urllib.parse.urlparse(r.geturl()).hostname!='news.google.com':raise ValueError('Unexpected redirect')
            raw=r.read(2_000_001)
        if len(raw)>2_000_000:raise ValueError('RSS too large')
        root=ET.fromstring(raw);channel=root.find('channel')
        if channel is None:raise ValueError('Invalid RSS')
        rows=[];seen=set()
        for e in channel.findall('item'):
            title=(e.findtext('title') or '').strip();link=(e.findtext('link') or '').strip();source=(e.findtext('source') or 'Google News').strip()
            if source and title.endswith(' - '+source):title=title[:-len(source)-3]
            if not title or not safe_title(title) or link in seen:continue
            u=urllib.parse.urlparse(link)
            if u.scheme!='https' or u.hostname!='news.google.com':continue
            try:d=parsedate_to_datetime(e.findtext('pubDate') or '').astimezone(timezone.utc)
            except Exception:continue
            if d>now+timedelta(minutes=10) or d<now-timedelta(days=8):continue
            seen.add(link)
            rows.append({'title':title[:250],'source':source[:120],'url':link,'published':d.isoformat()})
        rows.sort(key=lambda x:x['published'],reverse=True)
        p.parent.mkdir(parents=True,exist_ok=True)
        p.write_text(json.dumps({'country':country,'city':None if i is None else place,'lang':lang,'checked_at':now.isoformat(),'source':'Google News RSS','items':rows[:25]},ensure_ascii=False,separators=(',',':')),encoding='utf-8')
        return (country,place,len(rows))
    except Exception as e:
        print(country,place,type(e).__name__,str(e)[:100]);return None
with ThreadPoolExecutor(max_workers=6) as pool:
    results=list(pool.map(fetch,jobs))
print('World INFO:',sum(x is not None for x in results),'feeds refreshed;',sum(x[2] for x in results if x),'headlines indexed;',len(C),'country/territory pages generated.')
