import json,re,html,urllib.request,urllib.parse,xml.etree.ElementTree as ET
from datetime import datetime
from zoneinfo import ZoneInfo
from html.parser import HTMLParser
from pathlib import Path
from email.utils import parsedate_to_datetime
from concurrent.futures import ThreadPoolExecutor
from datetime import timedelta
P=Path(__file__).parent/'site'/'news.json'
old=json.loads(P.read_text(encoding='utf-8'))
now=datetime.now(ZoneInfo('Europe/Warsaw'))
items=[];status={}
def get(url):
    req=urllib.request.Request(url,headers={'User-Agent':'GdyniaInfo/1.0 (public news aggregator)'})
    with urllib.request.urlopen(req,timeout=15) as f:return f.read(2000000)
def clean(s):return ' '.join(html.unescape(re.sub(r'<[^>]+>',' ',s or '')).split())
def safe_url(url,base):
    u=urllib.parse.urljoin(base,url);p=urllib.parse.urlparse(u)
    return u if p.scheme=='https' and p.hostname in {'zkmgdynia.pl','www.zkmgdynia.pl','gdynia.pl','www.gdynia.pl','www.zdiz.gdynia.pl','zdiz.gdynia.pl','zdm-gdynia.pl','www.zdm-gdynia.pl'} else None
class Links(HTMLParser):
    def __init__(self):super().__init__(convert_charrefs=True);self.links=[];self.href=None;self.parts=[]
    def handle_starttag(self,tag,attrs):
        if tag=='a':self.href=dict(attrs).get('href');self.parts=[]
    def handle_data(self,d):
        if self.href:self.parts.append(d)
    def handle_endtag(self,tag):
        if tag=='a' and self.href:self.links.append((self.href,clean(' '.join(self.parts))));self.href=None
def links(url,pattern,cat,source):
    p=Links();p.feed(get(url).decode('utf-8','replace'));out=[];seen=set()
    for link,title in p.links:
        u=safe_url(link,url)
        if not u or u in seen or len(title)<15 or not re.search(pattern,urllib.parse.unquote(urllib.parse.urlparse(u).path)):continue
        seen.add(u);out.append(dict(category=cat,source=source,title=title[:180],url=u))
    return out[:20]
def rss(url,source,cat):
    root=ET.fromstring(get(url));out=[]
    for el in root.findall('.//item')[:30]:
        title=clean(el.findtext('title'));u=safe_url((el.findtext('link') or '').strip(),url)
        if not u or not title:continue
        x=dict(category=cat,source=source,title=title[:180],url=u)
        try:x['published']=parsedate_to_datetime(el.findtext('pubDate')).isoformat()
        except (ValueError,TypeError,AttributeError):pass
        out.append(x)
    return out
def gather(name,cat,fn):
    try:
        result=fn()
        if not result:raise ValueError('brak odczytanych nagłówków')
        items.extend(result);status[name]=f'odczytano {len(result)} pozycji'
    except Exception as e:
        items.extend(x for x in old.get('items',[]) if x.get('category')==cat and x.get('source')==name)
        status[name]='Nie udało się odczytać; zachowano poprzednie dane (jeśli były).';print(name,type(e).__name__,str(e))
def zkm():
    out=[]
    for feed in ('biezaca-sytuacja','planowane-zmiany'):
        try:out.extend(rss('https://zkmgdynia.pl/kanaly-rss/'+feed,'ZKM Gdynia','transport'))
        except Exception as e:print(feed,e)
    return out or links('https://zkmgdynia.pl/komunikaty/',r'/komunikaty/[^/]+-\d+$','transport','ZKM Gdynia')
gather('ZKM Gdynia','transport',zkm)
gather('Miasto Gdynia','city',lambda:links('https://www.gdynia.pl/',r'/aktualnosci/[^/]+,\d+/[^/]+,\d+$|/aktualnosci,\d+/[^/]+,\d+$|/komunikaty,\d+/[^/]+,\d+
gather('ZKM Gdynia – wiadomości GKM','gkm',lambda:[x for x in links('https://zkmgdynia.pl/',r'/aktualnosci/[^/]+-\d+$','gkm','ZKM Gdynia – wiadomości GKM') if re.search(r'GKM|Gdyńsk\w* Komunikacj|trolejbus|autobus',x['title'],re.I)])
seen=set();unique=[]
for x in items:
    if x['url'] not in seen:seen.add(x['url']);unique.append(x)

class ArticleMeta(HTMLParser):
    def __init__(self):
        super().__init__(convert_charrefs=True)
        self.meta={};self.times=[];self.scripts=[];self.script=None;self.text=[]
    def handle_starttag(self,tag,attrs):
        a=dict(attrs)
        if tag=='meta':
            k=(a.get('property') or a.get('name') or a.get('itemprop') or '').lower()
            if k and a.get('content'):self.meta.setdefault(k,a['content'])
        if tag=='time' and a.get('datetime'):self.times.append((a.get('itemprop',''),a['datetime']))
        if tag=='script' and a.get('type','').lower()=='application/ld+json':self.script=[]
    def handle_data(self,d):
        if self.script is not None:self.script.append(d)
        else:self.text.append(d)
    def handle_endtag(self,tag):
        if tag=='script' and self.script is not None:
            self.scripts.append(''.join(self.script));self.script=None
def normalized_date(v):
    if not isinstance(v,str):return None
    v=v.strip()
    try:
        if re.fullmatch(r'\d{2}\.\d{2}\.\d{4}(?:\s+\d{2}:\d{2})?',v):
            d=datetime.strptime(v,'%d.%m.%Y %H:%M' if ':' in v else '%d.%m.%Y')
        else:d=datetime.fromisoformat(v.replace('Z','+00:00'))
        if d.tzinfo is None:d=d.replace(tzinfo=ZoneInfo('Europe/Warsaw'))
        return d.isoformat() if d<=now+timedelta(days=1) and d.year>=2000 else None
    except (ValueError,TypeError):return None
def article_objects(v):
    if isinstance(v,list):
        for x in v:yield from article_objects(x)
    elif isinstance(v,dict):
        t=v.get('@type',[])
        if isinstance(t,str):t=[t]
        if any('Article' in str(x) or x in ('BlogPosting','NewsArticle') for x in t):yield v
        if '@graph' in v:yield from article_objects(v['@graph'])
def photo_url(v,base):
    if isinstance(v,list):v=v[0] if v else None
    if isinstance(v,dict):v=v.get('url') or v.get('contentUrl')
    if not isinstance(v,str):return None
    u=urllib.parse.urljoin(base,v);p=urllib.parse.urlparse(u)
    if p.scheme!='https' or not p.hostname or p.username or p.password:return None
    if not any(p.hostname==d or p.hostname.endswith('.'+d) for d in ('gdynia.pl','zkmgdynia.pl','zdm-gdynia.pl')):return None
    if re.search(r'logo|favicon|placeholder|default[-_]|no[-_]?image|social[-_]share',p.path,re.I):return None
    return u
previous={x['url']:x for x in old.get('items',[]) if 'url' in x}
def enrich(x):
    before=previous.get(x['url'],{})
    x['first_seen']=before.get('first_seen',now.isoformat())
    for k in ('published','updated','image'):
        if k not in x and before.get(k):x[k]=before[k]
    # Recheck recent or incomplete metadata, but do not hammer known older articles.
    last=normalized_date(before.get('metadata_checked'))
    if last and datetime.fromisoformat(last)>now-timedelta(hours=6) and (x.get('published') or x.get('updated')): 
        x['metadata_checked']=last;return x
    if last and datetime.fromisoformat(last)>now-timedelta(hours=2):
        x['metadata_checked']=last;return x
    try:
        p=ArticleMeta();p.feed(get(x['url']).decode('utf-8','replace'));m=p.meta
        ld={}
        for s in p.scripts:
            try:ld=next(article_objects(json.loads(s)),{}) or ld
            except (ValueError,TypeError):pass
        for key,vals in [('published',[m.get('article:published_time'),m.get('datepublished'),ld.get('datePublished')]+[v for k,v in p.times if k.lower()=='datepublished']),('updated',[m.get('article:modified_time'),m.get('datemodified'),ld.get('dateModified')]+[v for k,v in p.times if k.lower()=='datemodified'])]:
            for v in vals:
                d=normalized_date(v)
                if d:x[key]=d;break
        if not x.get('updated'):
            match=re.search(r'Aktualizacja:\s*(\d{2}\.\d{2}\.\d{4}(?:\s+\d{2}:\d{2})?)',' '.join(p.text))
            if match:
                d=normalized_date(match.group(1))
                if d:x['updated']=d
        if not x.get('published'):
            match=re.search(r'(?:Data publikacji|Opublikowano):?\s*(\d{2}\.\d{2}\.\d{4}(?:\s+\d{2}:\d{2})?)',' '.join(p.text))
            if match:
                d=normalized_date(match.group(1))
                if d:x['published']=d
        if x.get('category')=='city' and not x.get('published') and not x.get('updated'):
            # Navigation links without article metadata must not become news.
            return None
        if not re.search(r'wypadek|śmierć|zabój|samobój|atak|strzelan|ofiary|pożar|przemoc|katastrof',x['title'],re.I):
            for v in (ld.get('image'),m.get('og:image:secure_url'),m.get('og:image'),m.get('twitter:image')):
                img=photo_url(v,x['url'])
                if img:x['image']=img;break
        else:x.pop('image',None)
        x['metadata_checked']=now.isoformat()
    except Exception as e:
        print('metadata unavailable',x['url'],type(e).__name__)
        if x.get('category')=='city' and not (x.get('published') or x.get('updated')):return None
    return x
with ThreadPoolExecutor(max_workers=4) as pool:
    unique=[x for x in pool.map(enrich,unique) if x]
def sort_time(x):
    try:return datetime.fromisoformat(x.get('updated') or x.get('published')).timestamp()
    except (ValueError,TypeError):return 0
unique.sort(key=lambda x:(sort_time(x),x.get('first_seen','')),reverse=True)

data={'checked_at':now.isoformat(),'items':unique,'sources':status,'initial':False}
if now.hour>=8 and (not old.get('morning') or old['morning'].get('at','')[:10]!=now.date().isoformat()) and any(s.startswith('odczytano') for s in status.values()):data['morning']={'at':now.isoformat(),'items':unique[:5]}
elif old.get('morning'):data['morning']=old['morning']
P.write_text(json.dumps(data,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
,'city','Miasto Gdynia'))
gather('ZKM Gdynia – wiadomości GKM','gkm',lambda:[x for x in links('https://zkmgdynia.pl/',r'/aktualnosci/[^/]+-\d+$','gkm','ZKM Gdynia – wiadomości GKM') if re.search(r'GKM|Gdyńsk\w* Komunikacj|trolejbus|autobus',x['title'],re.I)])
seen=set();unique=[]
for x in items:
    if x['url'] not in seen:seen.add(x['url']);unique.append(x)
unique.sort(key=lambda x:x.get('published',''),reverse=True)
data={'checked_at':now.isoformat(),'items':unique,'sources':status,'initial':False}
if now.hour==8 and any(s.startswith('odczytano') for s in status.values()):data['morning']={'at':now.isoformat(),'items':unique[:5]}
elif old.get('morning'):data['morning']=old['morning']
P.write_text(json.dumps(data,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
