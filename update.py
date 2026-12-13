import json,re,html,urllib.request,urllib.parse,xml.etree.ElementTree as ET
from datetime import datetime
from zoneinfo import ZoneInfo
from html.parser import HTMLParser
from pathlib import Path
from email.utils import parsedate_to_datetime
P=Path(__file__).parent/'site'/'news.json'
old=json.loads(P.read_text(encoding='utf-8'))
now=datetime.now(ZoneInfo('Europe/Warsaw'))
items=[];status={}
def get(url):
    req=urllib.request.Request(url,headers={'User-Agent':'GdyniaInfo/1.0 (public news aggregator; hourly)'})
    with urllib.request.urlopen(req,timeout=25) as f:return f.read(2000000)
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
gather('Miasto Gdynia','city',lambda:links('https://www.gdynia.pl/',r'/[^/]+,\d+/[^/]+,\d+$','city','Miasto Gdynia'))
gather('ZKM Gdynia – wiadomości GKM','gkm',lambda:[x for x in links('https://zkmgdynia.pl/',r'/aktualnosci/[^/]+-\d+$','gkm','ZKM Gdynia – wiadomości GKM') if re.search(r'GKM|Gdyńsk\w* Komunikacj|trolejbus|autobus',x['title'],re.I)])
seen=set();unique=[]
for x in items:
    if x['url'] not in seen:seen.add(x['url']);unique.append(x)
unique.sort(key=lambda x:x.get('published',''),reverse=True)
data={'checked_at':now.isoformat(),'items':unique,'sources':status,'initial':False}
if now.hour==8 and any(s.startswith('odczytano') for s in status.values()):data['morning']={'at':now.isoformat(),'items':unique[:5]}
elif old.get('morning'):data['morning']=old['morning']
P.write_text(json.dumps(data,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
