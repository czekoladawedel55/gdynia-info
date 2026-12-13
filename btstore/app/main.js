const {app,BrowserWindow,session,shell,dialog}=require('electron');
const path=require('path');
app.setName('BT Store');app.setPath('userData',path.join(app.getPath('appData'),'BT Store'));
const base='https://czekoladawedel55.github.io/gdynia-info/',store=base+'store/';
let win;
function trusted(raw){try{const u=new URL(raw);return u.origin==='https://czekoladawedel55.github.io'&&u.pathname.startsWith('/gdynia-info/store/')&&!u.username&&!u.password}catch{return false}}
function external(raw){try{const u=new URL(raw);if(u.protocol!=='https:'||u.username||u.password)return false;return (u.hostname==='drive.google.com'&&/^\/file\/d\/[A-Za-z0-9_-]+\/view$/.test(u.pathname))||(u.origin==='https://czekoladawedel55.github.io'&&(u.pathname.startsWith('/gdynia-info/download/')||u.pathname.startsWith('/Games-For-Everyone-/')||u.pathname.startsWith('/gdynia-info/store/')))}catch{return false}}
function openExternal(url){if(external(url))shell.openExternal(url).catch(()=>{})}
function create(){win=new BrowserWindow({title:'BT Store',width:1050,height:770,minWidth:420,minHeight:420,icon:path.join(__dirname,'icon.png'),webPreferences:{nodeIntegration:false,contextIsolation:true,sandbox:true,webSecurity:true,partition:'persist:btstore',webviewTag:false}});const wc=win.webContents;
wc.on('will-navigate',(e,u)=>{const url=typeof u==='string'?u:u?.url||e.url;if(!trusted(url)){e.preventDefault();openExternal(url)}});
wc.on('will-redirect',(e,u)=>{const url=typeof u==='string'?u:u?.url||e.url;if(!trusted(url))e.preventDefault()});
wc.setWindowOpenHandler(({url})=>{openExternal(url);return {action:'deny'}});
const s=wc.session;s.setPermissionRequestHandler((w,p,cb)=>cb(false));s.setPermissionCheckHandler(()=>false);
s.on('will-download',(e,item)=>{if(!win||win.isDestroyed()){e.preventDefault();return}const url=item.getURL();if(!url.startsWith('blob:https://czekoladawedel55.github.io/')&&!external(url)){e.preventDefault();return}const filename=path.basename(item.getFilename());if(!/\.(exe|zip|apk)$/i.test(filename)){e.preventDefault();return}const dest=dialog.showSaveDialogSync(win,{title:'Zapisz pakiet',defaultPath:path.join(app.getPath('downloads'),filename)});if(!dest){e.preventDefault();return}item.setSavePath(dest);item.once('done',async(_,state)=>{if(state!=='completed'||!win||win.isDestroyed())return;const r=await dialog.showMessageBox(win,{type:'info',title:'BT Store',message:'Pobrano '+path.basename(dest),detail:'Otwórz folder, aby uruchomić instalator samodzielnie. Sklep nie omija zabezpieczeń systemu.',buttons:['Pokaż plik','Zamknij'],defaultId:0,cancelId:1});if(r.response===0)shell.showItemInFolder(dest)})});
wc.on('did-fail-load',(e,code,desc,url,mainFrame)=>{if(mainFrame&&code!==-3&&!win.isDestroyed())dialog.showMessageBox(win,{type:'warning',title:'BT Store',message:'Nie udało się załadować katalogu',detail:desc,buttons:['OK']})});
win.loadURL(store);win.on('closed',()=>win=null)}
app.whenReady().then(create);app.on('activate',()=>{if(!win)create()});app.on('window-all-closed',()=>{if(process.platform!=='darwin')app.quit()});
