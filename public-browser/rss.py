import json,xml.etree.ElementTree as ET
from pathlib import Path
from datetime import datetime
from email.utils import format_datetime
p=Path('site');d=json.loads((p/'news.json').read_text())
r=ET.Element('rss',version='2.0');c=ET.SubElement(r,'channel')
for k,v in [('title','Gdynia INFO'),('link','https://czekoladawedel55.github.io/gdynia-info/'),('description','Niezależny indeks wiadomości lokalnych; odsyłacze do źródeł'),('language','pl')]:ET.SubElement(c,k).text=v
for x in d.get('items',[]):
 if not str(x.get('url','')).startswith('https://'):continue
 i=ET.SubElement(c,'item')
 for k,v in [('title',x['title']),('link',x['url']),('guid',x['url'])]:ET.SubElement(i,k).text=v
 try:ET.SubElement(i,'pubDate').text=format_datetime(datetime.fromisoformat(x.get('published') or x['updated']))
 except (ValueError,TypeError,KeyError):pass
ET.ElementTree(r).write(p/'rss.xml',encoding='utf-8',xml_declaration=True)
