#!/usr/bin/python3
import argparse, fcntl, hashlib, json, os, re, shutil, stat, tempfile, urllib.request, zipfile
from pathlib import Path, PurePosixPath
ORIGIN='https://czekoladawedel55.github.io/gdynia-info/btos/apps/'
BUILTIN=Path('/opt/btos/apps')
DATA=Path(os.environ.get('XDG_DATA_HOME',str(Path.home()/'.local/share')))/'btos'
CONFIG=Path(os.environ.get('XDG_CONFIG_HOME',str(Path.home()/'.config')))/'btos'
APPS=('internet-explorer','btstore')
LIMIT=16*1024*1024
def version(s):
    if not isinstance(s,str) or not re.fullmatch(r'\d{1,5}\.\d{1,5}\.\d{1,5}',s):raise ValueError('Invalid version')
    return tuple(map(int,s.split('.')))
def valid_id(app):
    if app not in APPS:raise ValueError('Unknown app')
def read_json(p):return json.loads(p.read_text())
def builtin_record(app):
    valid_id(app);return read_json(BUILTIN/app/'release.json')
def current(app):
    valid_id(app)
    seed=BUILTIN/app
    try:
        rec=read_json(DATA/'apps'/app/'current.json')
        v=rec['version'];digest=rec['sha256']
        version(v)
        if not re.fullmatch('[a-f0-9]{64}',digest):raise ValueError('Invalid digest')
        candidate=DATA/'apps'/app/(v+'-'+digest[:16])
        if candidate.is_dir() and version(v)>=version(builtin_record(app)['version']):
            return candidate,rec
    except (OSError,ValueError,KeyError,TypeError):pass
    return seed,builtin_record(app)
def auto_enabled():
    return (CONFIG/'auto-updates').is_file() and (CONFIG/'auto-updates').read_text().strip()=='yes'
def set_auto(enabled):
    CONFIG.mkdir(parents=True,exist_ok=True);p=CONFIG/'auto-updates';p.write_text('yes\n' if enabled else 'no\n')
def fetch(name,limit):
    if not re.fullmatch(r'(manifest\.json|internet-explorer\.zip|btstore\.zip)',name):raise ValueError('Invalid filename')
    req=urllib.request.Request(ORIGIN+name,headers={'User-Agent':'BTOS-updater/0.1','Cache-Control':'no-cache'})
    with urllib.request.urlopen(req,timeout=25) as r:
        if r.geturl()!=ORIGIN+name:raise ValueError('Unexpected redirect')
        b=r.read(limit+1)
        if len(b)>limit:raise ValueError('Too large')
        return b
def unpack(archive,dest):
    with zipfile.ZipFile(archive) as z:
        total=0;seen=set()
        for i in z.infolist():
            p=PurePosixPath(i.filename)
            if p.is_absolute() or '..' in p.parts or '\\' in i.filename or i.filename in seen or not p.parts:raise ValueError('Unsafe archive path')
            seen.add(i.filename)
            if stat.S_ISLNK(i.external_attr>>16) or i.is_dir():raise ValueError('Unexpected archive member')
            total+=i.file_size
            if total>LIMIT or len(seen)>256:raise ValueError('Archive limit')
            out=dest.joinpath(*p.parts);out.parent.mkdir(parents=True,exist_ok=True)
            out.write_bytes(z.read(i));out.chmod(0o644)
def update(app,manifest):
    valid_id(app);record=manifest['apps'][app]
    v=record['version'];new=version(v);_,old=current(app)
    if new<=version(old['version']):print(app+': aktualna wersja',flush=True);return
    name=record['file'];sha=record['sha256'];size=record['bytes']
    if name!=app+'.zip' or not isinstance(size,int) or not 0<size<=LIMIT or not re.fullmatch('[a-f0-9]{64}',sha):raise ValueError('Invalid manifest')
    print(app+': pobieranie '+v,flush=True)
    data=fetch(name,size)
    if len(data)!=size or hashlib.sha256(data).hexdigest()!=sha:raise ValueError('SHA-256 mismatch')
    parent=DATA/'apps'/app;parent.mkdir(parents=True,exist_ok=True)
    target=parent/(v+'-'+sha[:16])
    with tempfile.TemporaryDirectory(dir=parent) as tmp:
        tmp=Path(tmp);archive=tmp/'archive.zip';archive.write_bytes(data);stage=tmp/'stage';stage.mkdir();unpack(archive,stage)
        required='main.js' if app=='internet-explorer' else 'store.py'
        meta='package.json' if app=='internet-explorer' else 'version.json'
        if not (stage/required).is_file() or read_json(stage/meta)['version']!=v:raise ValueError('Incomplete application')
        if not target.exists():os.replace(stage,target)
        marker=tmp/'current.json';marker.write_text(json.dumps(record)+'\n');os.replace(marker,parent/'current.json')
    print(app+': zaktualizowano do '+v+' (po ponownym uruchomieniu)',flush=True)
def main():
    if os.geteuid()==0:raise SystemExit('Do not run application updater as root')
    p=argparse.ArgumentParser();p.add_argument('--auto',action='store_true');p.add_argument('--app',choices=APPS);p.add_argument('--enable',action='store_true');p.add_argument('--disable',action='store_true');a=p.parse_args()
    if a.enable or a.disable:set_auto(a.enable);return
    if a.auto and not auto_enabled():return
    DATA.mkdir(parents=True,exist_ok=True)
    with (DATA/'update.lock').open('a') as lock:
        try:fcntl.flock(lock,fcntl.LOCK_EX|fcntl.LOCK_NB)
        except BlockingIOError:print('Aktualizacja już trwa');return
        manifest=json.loads(fetch('manifest.json',65536))
        if manifest.get('schema')!=1:raise ValueError('Invalid schema')
        failures=[]
        for app in ((a.app,) if a.app else APPS):
            try:update(app,manifest)
            except Exception as e:failures.append(app);print(app+': '+str(e),flush=True)
        if failures:raise SystemExit(1)
if __name__=='__main__':main()
