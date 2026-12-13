from pathlib import Path
import tempfile, shutil, zipfile, subprocess, base64, json, hashlib, plistlib
from PIL import Image
root=Path.cwd()
src=root/'public-browser'; dest=root/'site/download'
dest.mkdir(exist_ok=True,parents=True)
inputs=sorted([p for p in src.rglob('*') if p.is_file()]+[root/'site/world/region.js'])
digest=hashlib.sha256()
for p in inputs:
    digest.update(str(p.relative_to(root)).encode());digest.update(p.read_bytes())
build=digest.hexdigest()
names=['InternetExplorer_Public_Setup.exe','InternetExplorer_Public_macOS.zip']
manifest=dest/'manifest.json'
if manifest.exists():
    try:
        m=json.loads(manifest.read_text())
        if m['build']==build and all((dest/n).is_file() and hashlib.sha256((dest/n).read_bytes()).hexdigest()==m['files'][n]['sha256'] for n in names):
            print('Public packages already built');raise SystemExit(0)
    except (ValueError,KeyError,OSError):pass
with tempfile.TemporaryDirectory() as td:
    t=Path(td);app=t/'app';shutil.copytree(src/'app',app);shutil.copyfile(root/'site/world/region.js',app/'region.js')
    png=base64.b64decode((src/'icon.b64').read_text());(app/'icon.png').write_bytes(png)
    im=Image.open(app/'icon.png').convert('RGBA')
    im.save(app/'icon.ico',sizes=[(16,16),(24,24),(32,32),(48,48),(64,64),(128,128),(256,256)])
    for p in app.glob('*.js'):subprocess.run(['node','--check',str(p)],check=True)
    subprocess.run(['node',str(app/'navigation.test.js')],check=True)
    (app/'navigation.test.js').unlink()
    with zipfile.ZipFile(t/'app.zip','w',zipfile.ZIP_DEFLATED) as z:
        for p in app.rglob('*'):
            if p.is_file():z.write(p,p.relative_to(app))
    shutil.copyfile(src/'setup.ps1',t/'setup.ps1')
    shutil.copyfile(src/'setup.nsi',t/'setup.nsi')
    subprocess.run(['makensis','setup.nsi'],cwd=t,check=True)
    mac=t/'Internet Explorer Community.app';contents=mac/'Contents';resources=contents/'Resources'
    (contents/'MacOS').mkdir(parents=True);resources.mkdir()
    shutil.copytree(app,resources/'app')
    im.resize((512,512)).save(resources/'InternetExplorer.icns')
    launcher=contents/'MacOS/InternetExplorer';shutil.copyfile(src/'mac.sh',launcher);launcher.chmod(0o755)
    subprocess.run(['bash','-n',str(launcher)],check=True)
    (contents/'Info.plist').write_bytes(plistlib.dumps({'CFBundleName':'Internet Explorer Community','CFBundleDisplayName':'Internet Explorer Community','CFBundleExecutable':'InternetExplorer','CFBundleIconFile':'InternetExplorer.icns','CFBundleIdentifier':'pl.gdyniainfo.explorer.community','CFBundlePackageType':'APPL','CFBundleShortVersionString':'1.0.4','CFBundleVersion':'5','LSMinimumSystemVersion':'10.11','NSHighResolutionCapable':True}))
    with zipfile.ZipFile(t/names[1],'w',zipfile.ZIP_DEFLATED) as z:
        for p in mac.rglob('*'):
            if p.is_file():z.write(p,p.relative_to(t))
    shutil.copyfile(t/names[0],dest/names[0]);shutil.copyfile(t/names[1],dest/names[1]);(dest/'icon.png').write_bytes(png)
    m={'version':'1.0.4-preview','build':build,'files':{n:{'sha256':hashlib.sha256((dest/n).read_bytes()).hexdigest(),'bytes':(dest/n).stat().st_size} for n in names}}
    manifest.write_text(json.dumps(m,indent=2)+'\n')
    for p in dest.iterdir():
        if p.is_file() and p.name.startswith('InternetExplorer_') and p.suffix.lower() in ('.exe','.zip','.dmg','.msi') and p.name not in names:p.unlink()
    print(m)
