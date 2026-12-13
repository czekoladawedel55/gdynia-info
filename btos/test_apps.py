import importlib.util, tempfile, json, zipfile, hashlib
from pathlib import Path
from build_apps import build
p=Path(__file__).resolve().parent
spec=importlib.util.spec_from_file_location('updater',p/'overlay/usr/local/lib/btos/updater.py')
u=importlib.util.module_from_spec(spec);spec.loader.exec_module(u)
with tempfile.TemporaryDirectory() as td:
    t=Path(td);build(t/'bundles',t/'seed')
    m=json.loads((t/'bundles/manifest.json').read_text())
    for name,r in m['apps'].items():
        z=t/'bundles'/r['file'];assert hashlib.sha256(z.read_bytes()).hexdigest()==r['sha256']
        dest=t/'extract'/name;dest.mkdir(parents=True);u.unpack(z,dest)
        assert any(dest.iterdir())
        assert u.version(r['version'])>(0,0,0)
    bad=t/'bad.zip'
    with zipfile.ZipFile(bad,'w') as z:z.writestr('../escape','x')
    try:u.unpack(bad,t/'bad');raise AssertionError('unsafe path accepted')
    except ValueError:pass
    assert not (t/'escape').exists()
    assert u.version('1.10.0')>u.version('1.9.9')
print('BTOS bundle and archive validation tests passed')
