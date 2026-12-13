#!/usr/bin/env python3
"""Build deterministic unprivileged application bundles, never system packages."""
import argparse, base64, hashlib, json, shutil, tempfile, zipfile
from pathlib import Path
ROOT=Path(__file__).resolve().parents[1]
def write_zip(src,out):
    with zipfile.ZipFile(out,'w',zipfile.ZIP_DEFLATED,compresslevel=9) as z:
        for p in sorted(src.rglob('*')):
            if not p.is_file(): continue
            if p.is_symlink(): raise ValueError('symlink not allowed')
            entry=zipfile.ZipInfo(p.relative_to(src).as_posix(),(2020,1,1,0,0,0))
            entry.compress_type=zipfile.ZIP_DEFLATED
            entry.external_attr=0o100644<<16
            z.writestr(entry,p.read_bytes())
def build(dest, seed=None):
    dest.mkdir(parents=True,exist_ok=True)
    records={}
    with tempfile.TemporaryDirectory() as td:
        t=Path(td)
        browser=t/'internet-explorer';shutil.copytree(ROOT/'public-browser/app',browser)
        (browser/'navigation.test.js').unlink(missing_ok=True)
        shutil.copyfile(ROOT/'site/world/region.js',browser/'region.js')
        (browser/'icon.png').write_bytes(base64.b64decode((ROOT/'public-browser/icon.b64').read_text()))
        store=t/'btstore';store.mkdir()
        shutil.copyfile(ROOT/'btos/store/store.py',store/'store.py')
        shutil.copyfile(ROOT/'btos/store/version.json',store/'version.json')
        for app,version in [('internet-explorer',json.loads((browser/'package.json').read_text())['version']),('btstore',json.loads((store/'version.json').read_text())['version'])]:
            src=t/app;name=app+'.zip';out=dest/name
            write_zip(src,out)
            b=out.read_bytes()
            records[app]={'version':version,'file':name,'sha256':hashlib.sha256(b).hexdigest(),'bytes':len(b)}
            if seed:
                shutil.copytree(src,seed/app,dirs_exist_ok=True)
                (seed/app/'release.json').write_text(json.dumps(records[app])+'\n')
    (dest/'manifest.json').write_text(json.dumps({'schema':1,'apps':records},indent=2)+'\n')
    print(json.dumps(records))
if __name__=='__main__':
    p=argparse.ArgumentParser();p.add_argument('--dest',type=Path,default=ROOT/'site/btos/apps');p.add_argument('--seed',type=Path)
    a=p.parse_args();build(a.dest,a.seed)
