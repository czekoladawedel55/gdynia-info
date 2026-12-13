"""Build the passenger board from the official Gdynia GTFS and GTFS-RT feeds."""
import csv, io, json, zipfile, urllib.request, urllib.parse, hashlib, re
from collections import defaultdict
from datetime import datetime, timedelta, time
from pathlib import Path
from zoneinfo import ZoneInfo
TZ=ZoneInfo('Europe/Warsaw')
NOW=datetime.now(TZ)
OUT=Path('site/transit')
OUT.mkdir(parents=True,exist_ok=True)
BASE='https://api.zdiz.gdynia.pl/pt/'
ORIGIN='https://czekoladawedel55.github.io'
def fetch(url,limit=60_000_000):
    request=urllib.request.Request(url,headers={'User-Agent':'GdyniaINFO/1.1 public transport board','Origin':ORIGIN})
    with urllib.request.urlopen(request,timeout=25) as f:
        data=f.read(limit+1)
        if len(data)>limit:raise ValueError('File too large')
        cors=f.headers.get('Access-Control-Allow-Origin','')
        return data,cors
def put(name,value):
    p=OUT/name;p.parent.mkdir(parents=True,exist_ok=True)
    p.write_text(json.dumps(value,ensure_ascii=False,separators=(',',':')),encoding='utf-8')
def key(s):return hashlib.sha256(s.encode()).hexdigest()[:20]
def gtfs():
    raw,_=fetch(BASE+'gtfs.zip')
    z=zipfile.ZipFile(io.BytesIO(raw))
    def rows(name):
        names=[x for x in z.namelist() if x.rsplit('/',1)[-1]==name+'.txt']
        if not names:return []
        with z.open(names[0]) as f:return list(csv.DictReader(io.TextIOWrapper(f,encoding='utf-8-sig')))
    stops={r['stop_id']:[r['stop_name'],r.get('stop_lat',''),r.get('stop_lon',''),r.get('stop_code','')] for r in rows('stops') if r.get('stop_name')}
    routes={r['route_id']:[r.get('route_short_name') or r['route_id'],r.get('route_long_name',''),r.get('route_type','')] for r in rows('routes')}
    trips={r['trip_id']:r for r in rows('trips')}
    by_trip=defaultdict(list)
    for r in rows('stop_times'):
        if r['trip_id'] in trips and r['stop_id'] in stops:
            by_trip[r['trip_id']].append(r)
    if not stops or not routes or not by_trip:raise ValueError('Empty GTFS')
    days=[NOW.date()+timedelta(days=i) for i in (-1,0,1)]
    services={d:set() for d in days}
    for r in rows('calendar'):
        for d in days:
            ds=d.strftime('%Y%m%d')
            if r.get('start_date','')<=ds<=r.get('end_date','') and r.get(('monday','tuesday','wednesday','thursday','friday','saturday','sunday')[d.weekday()])=='1':services[d].add(r['service_id'])
    for r in rows('calendar_dates'):
        for d in days:
            if r['date']==d.strftime('%Y%m%d'):
                if r['exception_type']=='1':services[d].add(r['service_id'])
                elif r['exception_type']=='2':services[d].discard(r['service_id'])
    def clock(day,t):
        try:
            h,m,s=map(int,t.split(':'))
            return int((datetime.combine(day,time(),tzinfo=TZ)+timedelta(hours=h,minutes=m,seconds=s)).timestamp())
        except (ValueError,TypeError,AttributeError):return None
    patterns={};route_patterns=defaultdict(list);stop_routes=defaultdict(set);board=defaultdict(list)
    lo=int((NOW-timedelta(hours=3)).timestamp());hi=int((NOW+timedelta(hours=30)).timestamp())
    for tid,ss in by_trip.items():
        tr=trips[tid];rid=tr['route_id']
        if rid not in routes:continue
        ss.sort(key=lambda s:int(s['stop_sequence']))
        ids=[r['stop_id'] for r in ss]
        if not ids:continue
        dest=tr.get('trip_headsign') or stops[ids[-1]][0]
        pat=key(json.dumps([rid,dest,ids],ensure_ascii=False))
        if pat not in patterns:
            patterns[pat]=[rid,dest,ids]
            route_patterns[rid].append(pat)
        for i,r in enumerate(ss):
            sid=r['stop_id']
            if i==len(ss)-1 or r.get('pickup_type')=='1':continue
            stop_routes[sid].add(rid)
            for d in days:
                if tr.get('service_id') not in services[d]:continue
                t=clock(d,r.get('departure_time') or r.get('arrival_time',''))
                if t is not None and lo<=t<=hi:
                    board[sid].append([t,rid,r.get('stop_headsign') or dest,tid,int(r['stop_sequence']),d.strftime('%Y%m%d'),pat])
    stop_index=[]
    for sid,v in stops.items():
        if sid not in stop_routes:continue
        k=key(sid)
        stop_index.append([sid,v[0],v[1],v[2],v[3],k,sorted(stop_routes[sid])])
        b=sorted(board.get(sid,[]),key=lambda x:x[0])
        put('stop/'+k+'.json',b)
    put('catalog.json',{'generated':int(NOW.timestamp()),'valid_until':hi,'source':BASE+'gtfs.zip','stops':stop_index,'routes':routes,'patterns':patterns,'route_patterns':dict(route_patterns)})
    print('GTFS:',len(stop_index),'stops,',len(routes),'routes,',len(patterns),'variants,',sum(map(len,board.values())),'departures; service dates',[(str(d),len(s)) for d,s in services.items()])
def realtime():
    endpoints=[]
    try:
        raw,_=fetch('https://otwartedane.gdynia.pl/api/3/action/package_show?id=aktualne-prognozy-przyjazdow',2_000_000)
        for r in json.loads(raw).get('result',{}).get('resources',[]):
            u=r.get('url','');p=urllib.parse.urlparse(u)
            if r.get('format','').upper()=='JSON' and p.scheme=='https' and p.hostname=='api.zdiz.gdynia.pl' and p.path.startswith('/pt/'):endpoints.append(u)
    except Exception as e:print('GTFS-RT discovery:',type(e).__name__,str(e))
    # The second address is a candidate only; accept it only if it returns a valid GTFS-RT trip-update feed.
    endpoints.extend([BASE+'gdynia-tripUpdates',BASE+'gdynia-tripUpdates.json'])
    for u in dict.fromkeys(endpoints):
        try:
            raw,cors=fetch(u,20_000_000)
            data=json.loads(raw)
            if not isinstance(data,dict) or not isinstance(data.get('header'),dict) or not isinstance(data.get('entity'),list):continue
            entities=data['entity']
            if entities and not any('trip_update' in e or 'tripUpdate' in e for e in entities if isinstance(e,dict)):continue
            stamp=int(data['header'].get('timestamp',0))
            if not stamp:continue
            put('realtime.json',{'available':True,'fetched_at':int(datetime.now(TZ).timestamp()),'endpoint':u,'direct_cors':cors in ('*',ORIGIN),'feed':data})
            print('GTFS-RT:',u,'entities',len(entities),'source timestamp',stamp,'CORS',repr(cors))
            return
        except Exception as e:print('GTFS-RT',u,type(e).__name__,str(e))
    put('realtime.json',{'available':False,'fetched_at':int(datetime.now(TZ).timestamp())})
    print('No confirmed trip-update feed; schedule and official board remain available')
try:gtfs()
except Exception as e:
    print('GTFS download failed:',type(e).__name__,str(e))
    put('catalog.json',{'error':'Nie udało się pobrać rozkładu GTFS.','generated':int(NOW.timestamp())})
realtime()
