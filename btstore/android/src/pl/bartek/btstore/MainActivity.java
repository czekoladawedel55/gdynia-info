package pl.bartek.btstore;
import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.net.*;
import java.io.*;
import java.security.*;
import java.util.*;
import java.util.concurrent.*;

public class MainActivity extends Activity {
 static final String BASE="https://czekoladawedel55.github.io/gdynia-info/";
 static final String RESULT="pl.bartek.btstore.INSTALL_RESULT";
 static final int BLUE=0xff174a9e,INK=0xff172c46,BG=0xfff1f5fa;
 static MainActivity visible;
 static Intent pendingApproval;
 final ExecutorService worker=Executors.newSingleThreadExecutor();
 final Handler handler=new Handler(Looper.getMainLooper());
 final ArrayList<Release> releases=new ArrayList<>();
 LinearLayout list; TextView status; ProgressBar progress; Button refresh;
 boolean busy=false, loading=false; volatile boolean destroyed=false;
 static class Release {
  String app, version, name, url, hash, packageName, channel, publicUrl;
  long bytes;
  Release(String app,String version,String name,String url,String hash,long bytes,String pkg,String channel,String publicUrl) {
   this.app=app;this.version=version;this.name=name;this.url=url;this.hash=hash.toLowerCase(Locale.ROOT);this.bytes=bytes;this.packageName=pkg;this.channel=channel;this.publicUrl=publicUrl;
   if(!name.matches("[A-Za-z0-9._ -]+[.]apk")||!this.hash.matches("[a-f0-9]{64}")||bytes<=0||bytes>150L*1024*1024)throw new IllegalArgumentException("Invalid package metadata");
  }
 }
 int dp(int x){return Math.round(x*getResources().getDisplayMetrics().density);}
 LinearLayout col(){LinearLayout x=new LinearLayout(this);x.setOrientation(1);return x;}
 TextView text(String s,int size,int color){TextView v=new TextView(this);v.setText(s);v.setTextSize(size);v.setTextColor(color);return v;}
 GradientDrawable shape(int color,int border){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(13));d.setStroke(dp(1),border);return d;}
 void pad(View v,int n){v.setPadding(dp(n),dp(n),dp(n),dp(n));}
 void post(Runnable r){handler.post(()->{if(!destroyed)r.run();});}
 @Override public void onCreate(Bundle b){
  super.onCreate(b);getWindow().setStatusBarColor(BLUE);getWindow().setNavigationBarColor(BG);
  LinearLayout root=col();root.setBackgroundColor(BG);
  LinearLayout bar=new LinearLayout(this);bar.setGravity(Gravity.CENTER_VERTICAL);bar.setBackgroundColor(BLUE);pad(bar,12);
  ImageView icon=new ImageView(this);icon.setImageResource(getResources().getIdentifier("store","drawable",getPackageName()));bar.addView(icon,new LinearLayout.LayoutParams(dp(40),dp(40)));
  TextView title=text("BT Store",22,Color.WHITE);title.setTypeface(null,Typeface.BOLD);title.setPadding(dp(10),0,0,0);bar.addView(title,new LinearLayout.LayoutParams(0,-2,1));
  refresh=new Button(this);refresh.setText("Odśwież");refresh.setOnClickListener(v->load());bar.addView(refresh);root.addView(bar);
  LinearLayout panel=col();pad(panel,16);panel.setBackgroundColor(Color.WHITE);
  status=text("Katalog aplikacji",14,INK);panel.addView(status);
  progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);progress.setMax(100);progress.setVisibility(View.GONE);panel.addView(progress,new LinearLayout.LayoutParams(-1,dp(9)));root.addView(panel);
  ScrollView scroll=new ScrollView(this);list=col();pad(list,14);scroll.addView(list);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
  TextView foot=text("Android • BT Store 1.2.0 • Instalacja przez system Android",12,0xff516681);pad(foot,12);root.addView(foot);
  setContentView(root);load();
 }
 @Override protected void onResume(){super.onResume();visible=this;Intent approval=pendingApproval;if(approval!=null){pendingApproval=null;showApproval(approval);}else if(!loading){android.content.SharedPreferences prefs=getSharedPreferences("install",0);String last=prefs.getString("message","");if(prefs.getBoolean("terminal",false)&&!last.isEmpty()){prefs.edit().remove("terminal").remove("message").apply();finish(last);}else if(!busy&&!last.isEmpty())status.setText(last);}}
 @Override protected void onPause(){if(visible==this)visible=null;super.onPause();}
 @Override protected void onDestroy(){destroyed=true;if(visible==this)visible=null;worker.shutdownNow();super.onDestroy();}
 void display(String msg,int percent,boolean active){
  status.setText(msg);progress.setVisibility(active?View.VISIBLE:View.GONE);progress.setIndeterminate(active&&percent<0);if(percent>=0)progress.setProgress(percent);
 }
 void load(){if(busy||loading)return;loading=true;refresh.setEnabled(false);display("Wczytywanie katalogu…",-1,true);
  worker.execute(()->{ArrayList<Release> next=new ArrayList<>();String problems="";
   try{JSONObject m=json(BASE+"download/android-manifest.json");if(!"InternetExplorer_Public.apk".equals(m.getString("file")))throw new IOException("Nieznany plik");
    next.add(new Release("Internet Explorer",m.getString("version"),"Internet Explorer.apk",BASE+"download/InternetExplorer_Public.apk",m.getString("sha256"),m.getLong("bytes"),"pl.bartek.retroexplorer.community","",BASE+"download/"));
   }catch(Exception e){problems="Internet Explorer: niedostępny. ";}
   try{JSONArray apps=json(BASE+"store/catalog.json").getJSONArray("apps");for(int i=0;i<apps.length();i++){JSONObject app=apps.getJSONObject(i);if(!"btblocks".equals(app.optString("id")))continue;JSONArray rows=app.getJSONArray("releases");for(int j=0;j<rows.length();j++){JSONObject row=rows.getJSONObject(j);if(!"android".equals(row.optString("platform")))continue;String publicUrl=row.getString("url");Uri u=Uri.parse(publicUrl);String p=u.getPath();if(!"https".equals(u.getScheme())||!"drive.google.com".equals(u.getHost())||u.getUserInfo()!=null||p==null||!p.matches("/file/d/[A-Za-z0-9_-]+/view"))continue;
    String id=p.split("/")[3];next.add(new Release("BTBlocks",row.getString("version"),row.getString("name"),"https://drive.google.com/uc?export=download&id="+id,row.getString("sha256"),row.getLong("bytes"),null,row.optString("channel"),publicUrl));
   }}}catch(Exception e){problems+="BTBlocks: nie udało się odczytać katalogu.";}
   final String problem=problems;post(()->{loading=false;refresh.setEnabled(true);releases.clear();releases.addAll(next);render();display(next.isEmpty()?"Brak dostępnych pakietów. "+problem:next.size()+" wydań Android • "+(problem.isEmpty()?"Gotowe":problem),0,false);});
  });
 }
 void render(){list.removeAllViews();TextView banner=text("Aplikacje i gry",25,INK);banner.setTypeface(null,Typeface.BOLD);list.addView(banner);
  TextView note=text("Wybierz wydanie. Pierwszą instalację potwierdzasz w Androidzie. Aktualizacje mogą przebiegać bez kolejnego okna, jeżeli system na to zezwoli.",14,0xff516681);note.setPadding(0,dp(7),0,dp(14));list.addView(note);
  for(String name:new String[]{"Internet Explorer","BTBlocks"}){
   ArrayList<Release> options=new ArrayList<>();for(Release r:releases)if(name.equals(r.app))options.add(r);
   LinearLayout card=col();pad(card,16);card.setBackground(shape(Color.WHITE,0xffcbd9e9));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.setMargins(0,0,0,dp(12));list.addView(card,p);
   TextView heading=text(name,22,INK);heading.setTypeface(null,Typeface.BOLD);card.addView(heading);
   card.addView(text(options.isEmpty()?"Brak wydania":options.size()+" wydań • "+options.get(0).version,14,0xff516681));
   Button b=new Button(this);b.setText("Zainstaluj");b.setEnabled(!options.isEmpty()&&!busy);b.setOnClickListener(v->choose(options));card.addView(b);
  }
 }
 void choose(ArrayList<Release> options){if(busy)return;String[] labels=new String[options.size()];for(int i=0;i<labels.length;i++){Release r=options.get(i);labels[i]=r.version+" • "+String.format(Locale.ROOT,"%.2f MB",r.bytes/1048576d)+(r.channel.contains("debug")?" • DEBUG":"");}
  final int[] selected={0};AlertDialog d=new AlertDialog.Builder(this).setTitle("Wybierz wersję — "+options.get(0).app).setSingleChoiceItems(labels,0,(x,i)->selected[0]=i).setNegativeButton("Anuluj",null).setPositiveButton("Pobierz i zainstaluj",(x,i)->install(options.get(selected[0]))).create();d.show();}
 // Android, not BT Store, makes the final authorization decision.
 boolean eligibleUpdate(PackageInfo incoming){
  if(Build.VERSION.SDK_INT<31||incoming.applicationInfo==null)return false;
  int sdk=Build.VERSION.SDK_INT;
  int minimum=sdk>=37?35:sdk>=36?34:sdk>=35?33:sdk>=34?31:sdk>=33?30:29;
  if(incoming.applicationInfo.targetSdkVersion<minimum)return false;
  try{
   PackageManager pm=getPackageManager();
   PackageInfo old=pm.getPackageInfo(incoming.packageName,0);
   if(incoming.getLongVersionCode()<=old.getLongVersionCode())return false;
   if(getPackageName().equals(incoming.packageName))return true;
   return getPackageName().equals(pm.getInstallSourceInfo(incoming.packageName).getInstallingPackageName());
  }catch(Exception e){return false;}
 }
 static boolean trusted(URL u){String h=u.getHost();return "https".equals(u.getProtocol())&&u.getUserInfo()==null&&(u.getPort()==-1||u.getPort()==443)&&(h.equals("czekoladawedel55.github.io")||h.equals("drive.google.com")||h.equals("drive.usercontent.google.com")||h.endsWith(".googleusercontent.com"));}
 static HttpURLConnection connect(String address)throws Exception{
  URL u=new URL(address);for(int i=0;i<8;i++){if(!trusted(u))throw new IOException("Niedozwolony adres pobierania");HttpURLConnection c=(HttpURLConnection)u.openConnection();c.setInstanceFollowRedirects(false);c.setConnectTimeout(15000);c.setReadTimeout(30000);c.setRequestProperty("Accept-Encoding","identity");c.setRequestProperty("User-Agent","BTStore/1.2.0");int code=c.getResponseCode();if(code>=300&&code<400){String loc=c.getHeaderField("Location");c.disconnect();if(loc==null)throw new IOException("Nieprawidłowe przekierowanie");u=new URL(u,loc);continue;}if(code!=200){c.disconnect();throw new IOException("HTTP "+code);}return c;}throw new IOException("Za dużo przekierowań");
 }
 static JSONObject json(String url)throws Exception{HttpURLConnection c=connect(url);try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1){if(out.size()+n>1024*1024)throw new IOException("Za duży katalog");out.write(b,0,n);}return new JSONObject(out.toString("UTF-8"));}finally{c.disconnect();}}
 static String hex(byte[] b){StringBuilder s=new StringBuilder();for(byte x:b)s.append(String.format(Locale.ROOT,"%02x",x&255));return s.toString();}
 void install(Release r){if(busy||loading)return;busy=true;refresh.setEnabled(false);render();display(r.app+" • Pobieranie 0%",0,true);
  worker.execute(()->{File f=null;try{
   f=File.createTempFile("verified-",".apk",getCacheDir());HttpURLConnection c=connect(r.url);MessageDigest digest=MessageDigest.getInstance("SHA-256");long count=0;int last=-1;
   try(InputStream in=c.getInputStream();OutputStream out=new BufferedOutputStream(new FileOutputStream(f))){byte[] b=new byte[32768];int n;while((n=in.read(b))!=-1){if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("Anulowano");count+=n;if(count>r.bytes)throw new IOException("Rozmiar niezgodny z katalogiem");out.write(b,0,n);digest.update(b,0,n);int pct=(int)(count*100/r.bytes);if(pct!=last){last=pct;final int v=pct;final long sofar=count;post(()->display(r.app+" • Pobieranie "+v+"% ("+String.format(Locale.ROOT,"%.2f / %.2f MB",sofar/1048576d,r.bytes/1048576d)+")",v,true));}}}finally{c.disconnect();}
   post(()->display(r.app+" • Weryfikacja SHA-256",100,true));
   if(count!=r.bytes||!r.hash.equals(hex(digest.digest())))throw new IOException("Plik niezgodny z katalogiem (SHA-256 / rozmiar)");
   PackageInfo info=getPackageManager().getPackageArchiveInfo(f.getAbsolutePath(),0);if(info==null||info.packageName==null||(r.packageName!=null&&!r.packageName.equals(info.packageName)))throw new IOException("Nieprawidłowy pakiet APK");
   if(!getPackageManager().canRequestPackageInstalls())throw new SecurityException("Android nie zezwala BT Store na instalowanie aplikacji.");
   PackageInstaller installer=getPackageManager().getPackageInstaller();PackageInstaller.SessionParams params=new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);params.setAppPackageName(info.packageName);params.setSize(r.bytes);
   boolean update=eligibleUpdate(info);
   if(Build.VERSION.SDK_INT>=31)params.setRequireUserAction(update?PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED:PackageInstaller.SessionParams.USER_ACTION_REQUIRED);
   int id=installer.createSession(params);boolean committed=false;
   try(PackageInstaller.Session session=installer.openSession(id);InputStream in=new FileInputStream(f);OutputStream out=session.openWrite("base.apk",0,r.bytes)){
    byte[] b=new byte[32768];int n;while((n=in.read(b))!=-1)out.write(b,0,n);session.fsync(out);out.close();
    Intent result=new Intent(this,InstallResultReceiver.class).setAction(RESULT).putExtra("app",r.app).putExtra("version",r.version).putExtra("update",update);
    int flags=PendingIntent.FLAG_UPDATE_CURRENT;if(Build.VERSION.SDK_INT>=31)flags|=PendingIntent.FLAG_MUTABLE;
    PendingIntent pi=PendingIntent.getBroadcast(this,id,result,flags);
    getSharedPreferences("install",0).edit().putBoolean("terminal",false).putString("message",r.app+" • Oczekiwanie na instalator systemowy").apply();
    post(()->display(r.app+(update?" • Aktualizowanie (decyzja Androida)":" • Oczekiwanie na instalator systemowy"),-1,true));session.commit(pi.getIntentSender());committed=true;
   }finally{if(!committed)try{installer.abandonSession(id);}catch(Exception ignored){}}
  }catch(Exception e){final String message=e.getMessage()==null?"Nie można pobrać lub zainstalować pakietu":e.getMessage();post(()->{finish("Nie udało się: "+message);if(!(e instanceof SecurityException)&&r.publicUrl!=null&&r.publicUrl.startsWith("https://drive.google.com/file/d/"))new AlertDialog.Builder(this).setTitle("Pobieranie BTBlocks").setMessage("Nie udało się pobrać i sprawdzić APK w sklepie. Możesz otworzyć oryginalną publiczną stronę wydania.").setNegativeButton("Zamknij",null).setPositiveButton("Strona wydania",(x,i)->{try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(r.publicUrl)));}catch(Exception ignored){}}).show();});}
  finally{if(f!=null)f.delete();}
  });
 }
 void showApproval(Intent intent){display("Potwierdź instalację w oknie Androida",-1,true);try{startActivity(intent);}catch(Exception e){finish("Nie udało się otworzyć instalatora Androida.");}}
 void finish(String message){getSharedPreferences("install",0).edit().remove("terminal").remove("message").apply();busy=false;refresh.setEnabled(!loading);display(message,100,false);render();}
}
