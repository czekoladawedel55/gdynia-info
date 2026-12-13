from pathlib import Path
import tempfile, shutil, zipfile, subprocess, json, hashlib, plistlib
from PIL import Image,ImageDraw,ImageFont
root=Path.cwd();src=root/'btstore';dest=root/'site/store/downloads';dest.mkdir(parents=True,exist_ok=True)
inputs=sorted(p for p in src.rglob('*') if p.is_file() and 'android' not in p.parts)
h=hashlib.sha256()
for p in inputs:h.update(str(p.relative_to(root)).encode());h.update(p.read_bytes())
digest=h.hexdigest()
names=['BTStore_Setup.exe','BTStore_macOS.zip'];manifest=dest/'manifest.json'
if manifest.exists():
 try:
  m=json.loads(manifest.read_text())
  if m['build']==digest and all((dest/n).is_file() and hashlib.sha256((dest/n).read_bytes()).hexdigest()==m['files'][n]['sha256'] for n in names):print('BT Store already built');raise SystemExit(0)
 except (OSError,ValueError,KeyError):pass
with tempfile.TemporaryDirectory() as td:
 t=Path(td);app=t/'app';shutil.copytree(src/'app',app)
 im=Image.new('RGBA',(512,512));d=ImageDraw.Draw(im);d.rounded_rectangle((18,18,494,494),radius=85,fill='#1763be')
 font=ImageFont.truetype('/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf',228)
 d.text((256,256),'BT',font=font,fill='white',anchor='mm')
 im.save(app/'icon.png');im.save(app/'icon.ico',sizes=[(16,16),(32,32),(48,48),(64,64),(128,128),(256,256)])
 subprocess.run(['node','--check',str(app/'main.js')],check=True)
 with zipfile.ZipFile(t/'app.zip','w',zipfile.ZIP_DEFLATED) as z:
  for p in app.rglob('*'):
   if p.is_file():z.write(p,p.relative_to(app))
 for n in ('setup.ps1','setup.nsi'):shutil.copyfile(src/n,t/n)
 subprocess.run(['makensis','setup.nsi'],cwd=t,check=True)
 mac=t/'BT Store.app';c=mac/'Contents';r=c/'Resources';(c/'MacOS').mkdir(parents=True);r.mkdir();shutil.copytree(app,r/'app');im.save(r/'BTStore.icns')
 launch=c/'MacOS/BTStore';shutil.copyfile(src/'mac.sh',launch);launch.chmod(0o755)
 subprocess.run(['bash','-n',str(launch)],check=True)
 (c/'Info.plist').write_bytes(plistlib.dumps({'CFBundleName':'BT Store','CFBundleDisplayName':'BT Store','CFBundleExecutable':'BTStore','CFBundleIconFile':'BTStore.icns','CFBundleIdentifier':'pl.bartek.btstore','CFBundlePackageType':'APPL','CFBundleShortVersionString':'1.0.0','CFBundleVersion':'1','LSMinimumSystemVersion':'10.11','NSHighResolutionCapable':True}))
 with zipfile.ZipFile(t/names[1],'w',zipfile.ZIP_DEFLATED) as z:
  for p in mac.rglob('*'):
   if p.is_file():z.write(p,p.relative_to(t))
 for n in names:shutil.copyfile(t/n,dest/n)
 m={'version':'1.0.0','build':digest,'files':{n:{'sha256':hashlib.sha256((dest/n).read_bytes()).hexdigest(),'bytes':(dest/n).stat().st_size} for n in names}}
 manifest.write_text(json.dumps(m,indent=2)+'\n');print(m)
