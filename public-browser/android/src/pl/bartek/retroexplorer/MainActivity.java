package pl.bartek.retroexplorer;

import android.app.*;
import android.content.*;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.view.inputmethod.*;
import android.webkit.*;
import android.widget.*;
import java.util.*;
import org.json.*;

public class MainActivity extends Activity {
    private final String INFO="https://czekoladawedel55.github.io/gdynia-info/";
    private final int BLUE=0xff0a56c0, PANEL=0xffece9d8, INK=0xff202020;
    private LinearLayout root, tabBar, toolbar;
    private FrameLayout content;
    private EditText address;
    private TextView title, status;
    private ProgressBar progress;
    private final ArrayList<WebView> tabs=new ArrayList<>();
    private int current=-1;
    private boolean english=false;
    private JSONArray regions=new JSONArray();
    private TextView addrLabel;
    private final Map<View,String[]> translated=new WeakHashMap<>();
    private ValueCallback<Uri[]> chooser;
    private android.content.SharedPreferences prefs;
    private int dp(float v){return (int)(v*getResources().getDisplayMetrics().density+.5f);}
    private GradientDrawable bg(int color,int border){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setStroke(dp(1),border);d.setCornerRadius(dp(3));return d;}
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        getWindow().setStatusBarColor(0xff174599);
        getWindow().setNavigationBarColor(PANEL);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        prefs=getSharedPreferences("explorer",MODE_PRIVATE);
        english=prefs.getString("lang",Locale.getDefault().getLanguage().equals("pl")?"pl":"en").equals("en");
        try(java.io.InputStream in=getAssets().open("catalog.json")){java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream();byte[] buffer=new byte[4096];int n;while((n=in.read(buffer))!=-1)out.write(buffer,0,n);regions=new JSONArray(out.toString("UTF-8"));}catch(Exception ignored){}
        root=new LinearLayout(this);root.setOrientation(1);root.setBackgroundColor(PANEL);
        setContentView(root);
        LinearLayout caption=new LinearLayout(this);caption.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable blue=new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{0xff3186ec,0xff0643a1});
        caption.setBackground(blue);caption.setPadding(dp(7),0,dp(5),0);
        ImageView logo=new ImageView(this);logo.setImageResource(getResources().getIdentifier("explorer","drawable",getPackageName()));
        caption.addView(logo,new LinearLayout.LayoutParams(dp(26),dp(26)));
        logo.setContentDescription("Internet Explorer");logo.setFocusable(true);logo.setOnClickListener(v->logoAnimation());
        caption.addView(btn("⚙","Ustawienia / Settings",()->settings(false)),new LinearLayout.LayoutParams(dp(39),dp(30)));
        title=new TextView(this);title.setTextColor(Color.WHITE);title.setTextSize(15);title.setTypeface(null,Typeface.BOLD);title.setSingleLine(true);title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        caption.addView(title,new LinearLayout.LayoutParams(0,dp(30),1));title.setGravity(Gravity.CENTER_VERTICAL);title.setText("Internet Explorer");
        TextView menu=btn("☰","Menu",()->showMenu());caption.addView(menu,new LinearLayout.LayoutParams(dp(44),dp(30)));
        root.addView(caption,new LinearLayout.LayoutParams(-1,dp(36)));
        toolbar=new LinearLayout(this);toolbar.setGravity(Gravity.CENTER_VERTICAL);toolbar.setPadding(dp(3),dp(3),dp(3),dp(3));
        addButton(toolbar,"◀","Wstecz",()->{if(web().canGoBack())web().goBack();});
        addButton(toolbar,"▶","Dalej",()->{if(web().canGoForward())web().goForward();});
        addButton(toolbar,"↻","Odśwież",()->web().reload());
        addButton(toolbar,"✕","Zatrzymaj",()->web().stopLoading());
        addButton(toolbar,"⌂","Strona startowa",()->web().loadUrl(home()));
        addButton(toolbar,"★","Ulubione",()->showSaved("favorites","Ulubione",true));
        addButton(toolbar,"+","Nowa karta",()->newTab(home()));
        root.addView(toolbar,new LinearLayout.LayoutParams(-1,dp(46)));
        LinearLayout addr=new LinearLayout(this);addr.setGravity(Gravity.CENTER_VERTICAL);addr.setPadding(dp(5),0,dp(5),dp(4));
        addrLabel=new TextView(this);addrLabel.setText(tr("Adres: ","Address: "));addrLabel.setTextColor(INK);addr.addView(addrLabel);
        address=new EditText(this);address.setTextSize(14);address.setSingleLine(true);address.setSelectAllOnFocus(true);address.setPadding(dp(7),0,dp(5),0);address.setBackground(bg(Color.WHITE,0xff7f9db9));address.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);address.setImeOptions(EditorInfo.IME_ACTION_GO);
        addr.addView(address,new LinearLayout.LayoutParams(0,dp(36),1));
        address.setOnEditorActionListener((v,a,e)->{if(a==EditorInfo.IME_ACTION_GO||(e!=null&&e.getKeyCode()==KeyEvent.KEYCODE_ENTER&&e.getAction()==KeyEvent.ACTION_UP)){navigate();return true;}return false;});
        addr.addView(btn("➜","Przejdź",()->navigate()),new LinearLayout.LayoutParams(dp(44),dp(36)));
        root.addView(addr);
        HorizontalScrollView sc=new HorizontalScrollView(this);sc.setHorizontalScrollBarEnabled(false);
        tabBar=new LinearLayout(this);tabBar.setPadding(dp(4),0,dp(4),0);sc.addView(tabBar);root.addView(sc,new LinearLayout.LayoutParams(-1,dp(36)));
        progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);progress.setProgressTintList(ColorStateList.valueOf(0xff3f9829));root.addView(progress,new LinearLayout.LayoutParams(-1,dp(3)));
        content=new FrameLayout(this);content.setBackgroundColor(Color.WHITE);root.addView(content,new LinearLayout.LayoutParams(-1,0,1));
        status=new TextView(this);status.setTextSize(11);status.setTextColor(INK);status.setPadding(dp(6),0,dp(6),0);status.setGravity(Gravity.CENTER_VERTICAL);status.setSingleLine(true);status.setEllipsize(android.text.TextUtils.TruncateAt.END);status.setVisibility(View.GONE);
        newTab(home());if(!prefs.getBoolean("configured",false))settings(true);
    }

    private void logoAnimation(){
        Dialog d=new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        FrameLayout scene=new FrameLayout(this);
        GradientDrawable gradient=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xffa4d5ff,0xff3976bf,0xff082d63});gradient.setCornerRadius(dp(12));scene.setBackground(gradient);
        LinearLayout stack=new LinearLayout(this);stack.setOrientation(1);stack.setGravity(Gravity.CENTER);stack.setPadding(dp(18),dp(25),dp(18),dp(25));
        ImageView emblem=new ImageView(this);emblem.setImageResource(getResources().getIdentifier("explorer","drawable",getPackageName()));stack.addView(emblem,new LinearLayout.LayoutParams(dp(132),dp(132)));
        TextView name=new TextView(this);name.setText("Internet Explorer");name.setTextColor(Color.WHITE);name.setTextSize(25);name.setGravity(Gravity.CENTER);name.setTypeface(null,Typeface.BOLD);stack.addView(name);
        TextView edition=new TextView(this);edition.setText("Community Edition");edition.setTextColor(0xffe6f4ff);edition.setTextSize(13);edition.setGravity(Gravity.CENTER);stack.addView(edition);
        scene.addView(stack,new FrameLayout.LayoutParams(-1,-1));d.setContentView(scene);d.setCancelable(true);d.setCanceledOnTouchOutside(true);
        scene.setOnClickListener(v->d.dismiss());d.show();Window w=d.getWindow();if(w!=null){w.setBackgroundDrawableResource(android.R.color.transparent);w.setLayout(Math.min(dp(460),getResources().getDisplayMetrics().widthPixels-dp(40)),dp(280));}
        boolean motion=android.os.Build.VERSION.SDK_INT<26||android.animation.ValueAnimator.areAnimatorsEnabled();
        if(motion){emblem.setAlpha(0f);emblem.setScaleX(.3f);emblem.setScaleY(.3f);emblem.setRotation(-65f);
            emblem.animate().alpha(1f).scaleX(1.12f).scaleY(1.12f).rotation(12f).setDuration(680).withEndAction(()->emblem.animate().scaleX(1f).scaleY(1f).rotation(0f).setDuration(430).start()).start();
            name.setAlpha(0);name.setTranslationY(dp(10));edition.setAlpha(0);
            name.animate().alpha(1).translationY(0).setStartDelay(350).setDuration(520).start();edition.animate().alpha(1).setStartDelay(450).setDuration(520).start();
        }
        Handler h=new Handler(Looper.getMainLooper());Runnable close=()->{if(d.isShowing()&&!isFinishing()&&!isDestroyed())d.dismiss();};
        d.setOnDismissListener(x->{h.removeCallbacks(close);emblem.animate().cancel();name.animate().cancel();edition.animate().cancel();});h.postDelayed(close,3200);
    }
    private TextView btn(String text,String desc,Runnable click){TextView v=new TextView(this);v.setText(text);v.setTextSize(20);v.setTypeface(null,Typeface.BOLD);v.setGravity(Gravity.CENTER);v.setTextColor(0xff194d9a);String en=englishLabel(desc);translated.put(v,new String[]{desc,en});v.setContentDescription(tr(desc,en));v.setBackground(bg(0xfff9f8ef,0xffa5a9a0));v.setOnClickListener(x->click.run());v.setTooltipText(tr(desc,en));return v;}
    private void addButton(LinearLayout bar,String text,String desc,Runnable click){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-1,1);p.setMargins(dp(1),0,dp(1),0);bar.addView(btn(text,desc,click),p);}
    private WebView web(){return tabs.get(current);}
    private String tr(String pl,String en){return english?en:pl;}
    private String englishLabel(String s){switch(s){case "Wstecz":return "Back";case "Dalej":return "Forward";case "Odśwież":return "Refresh";case "Zatrzymaj":return "Stop";case "Strona startowa":return "Home";case "Ulubione":return "Favorites";case "Nowa karta":return "New tab";case "Przejdź":return "Go";case "Zamknij kartę":return "Close tab";case "Ustawienia / Settings":return "Settings";default:return s;}}
    private void refreshLanguage(){addrLabel.setText(tr("Adres: ","Address: "));for(Map.Entry<View,String[]> x:translated.entrySet()){String[] a=x.getValue();x.getKey().setContentDescription(tr(a[0],a[1]));x.getKey().setTooltipText(tr(a[0],a[1]));}renderTabs();}
    private String val(String key,String def){return prefs.getString(key,def);}
    private String home(){String hp=val("homepage","region"),country=val("country","PL"),city=val("city","Gdynia"),scope=val("scope","city");
        if(hp.equals("custom")&&allowed(val("customHome","")))return val("customHome","");
        if(hp.equals("google"))return "https://www.google.com/?hl="+val("lang","pl");
        if(hp.equals("gdynia")&&country.equals("PL")&&scope.equals("city")&&city.equalsIgnoreCase("Gdynia"))return INFO;
        return Uri.parse(INFO+"world/"+country+"/").buildUpon().appendQueryParameter("country",country).appendQueryParameter("scope",scope).appendQueryParameter("city",city).appendQueryParameter("newsLang",val("newsLang","pl")).appendQueryParameter("transitCountry",val("transitCountry",country)).appendQueryParameter("transitCity",val("transitCity",city)).appendQueryParameter("lang",val("lang","pl")).build().toString();
    }
    private String transport(){String city=val("transitCity","Gdynia"),country=val("transitCountry","PL");String key=country+"|"+java.text.Normalizer.normalize(city.toLowerCase(Locale.ROOT).replace("ł","l"),java.text.Normalizer.Form.NFD).replaceAll("\\p{M}","");switch(key){case "PL|gdynia":return "https://czekoladawedel55.github.io/gdynia-info/rozklad.html";
case "PL|sopot":return "https://czekoladawedel55.github.io/gdynia-info/rozklad.html";
case "PL|gdansk":return "https://ztm.gda.pl/";
case "PL|warszawa":return "https://www.wtp.waw.pl/";
case "PL|krakow":return "https://ztp.krakow.pl/";
case "GB|london":return "https://tfl.gov.uk/plan-a-journey/";
case "DE|berlin":return "https://www.bvg.de/";
case "DE|hamburg":return "https://www.hvv.de/";
case "FR|paris":return "https://www.iledefrance-mobilites.fr/";
case "US|new york":return "https://new.mta.info/";
case "US|chicago":return "https://www.transitchicago.com/";
case "CA|toronto":return "https://www.ttc.ca/";
case "NL|amsterdam":return "https://www.gvb.nl/";
case "CZ|praha":return "https://pid.cz/";
case "CZ|prague":return "https://pid.cz/";
case "AT|wien":return "https://www.wienerlinien.at/";
case "AT|vienna":return "https://www.wienerlinien.at/";
case "AU|sydney":return "https://transportnsw.info/";
case "SG|singapore":return "https://www.lta.gov.sg/";default:break;}return "https://www.google.com/search?q="+Uri.encode(city+" "+new Locale("",country).getDisplayCountry()+" public transport official timetable");}
    private String search(String q){String engine=val("searchEngine","google");return (engine.equals("bing")?"https://www.bing.com/search?q=":engine.equals("duckduckgo")?"https://duckduckgo.com/?q=":"https://www.google.com/search?hl="+val("lang","pl")+"&q=")+Uri.encode(q);}
    private String addressURL(String q){if(allowed(q))return q;if(q.matches("(?i)^(https?|file|javascript|data|about|chrome|blob|ftp):.*"))return null;if(!q.matches(".*\\s.*")){String c=q.startsWith("//")?"https:"+q:"https://"+q;if(allowed(c)&&(q.contains(".")||q.startsWith("localhost")||q.startsWith("[")))return c;}return search(q);}
    private void label(LinearLayout box,String text){TextView v=new TextView(this);v.setText(text);v.setTextColor(INK);v.setPadding(0,dp(10),0,dp(3));box.addView(v);}
    private Spinner spinner(LinearLayout box,String name,String[] values,int chosen){label(box,name);Spinner sp=new Spinner(this);ArrayAdapter<String> a=new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,values);sp.setAdapter(a);sp.setSelection(Math.max(0,Math.min(chosen,values.length-1)));box.addView(sp,new LinearLayout.LayoutParams(-1,dp(45)));return sp;}
    private EditText field(LinearLayout box,String name,String v){label(box,name);EditText e=new EditText(this);e.setSingleLine(true);e.setText(v);box.addView(e);return e;}
    private int index(String[] a,String v){for(int i=0;i<a.length;i++)if(a[i].equals(v))return i;return 0;}
    private String regionLang(String c){for(int i=0;i<regions.length();i++){JSONObject x=regions.optJSONObject(i);if(x!=null&&c.equals(x.optString("code")))return x.optString("lang","en");}return "en";}
    private void settings(boolean first){
        ScrollView sc=new ScrollView(this);LinearLayout box=new LinearLayout(this);box.setOrientation(1);box.setPadding(dp(18),dp(4),dp(18),dp(12));sc.addView(box);
        String[] langs={"pl","en"},scopes={"country","city"},homes={"region","gdynia","google","custom"},engines={"google","bing","duckduckgo"};
        Spinner lg=spinner(box,tr("Język przeglądarki","Browser language"),new String[]{"Polski","English"},index(langs,val("lang",english?"en":"pl")));
        String[] codes=Locale.getISOCountries();Arrays.sort(codes);String[] names=new String[codes.length];for(int i=0;i<codes.length;i++)names[i]=new Locale("",codes[i]).getDisplayCountry(new Locale(english?"en":"pl"))+" ("+codes[i]+")";
        Spinner ct=spinner(box,tr("Kraj wiadomości","News country"),names,index(codes,val("country","PL")));
        Spinner scope=spinner(box,tr("Zakres wiadomości","News scope"),new String[]{tr("Cały kraj","Whole country"),tr("Miasto i kraj","City and country")},index(scopes,val("scope","city")));
        EditText city=field(box,tr("Miasto wiadomości","News city"),val("city","Gdynia"));
        EditText nl=field(box,tr("Język wiadomości (kod)","News language (code)"),val("newsLang","pl"));
        Spinner tc=spinner(box,tr("Kraj transportu","Transport country"),names,index(codes,val("transitCountry","PL")));
        EditText tcity=field(box,tr("Miasto transportu","Transport city"),val("transitCity","Gdynia"));
        Spinner hp=spinner(box,tr("Strona startowa","Homepage"),new String[]{"World INFO / Region","Gdynia INFO","Google",tr("Własny adres","Custom address")},index(homes,val("homepage","region")));
        EditText custom=field(box,tr("Własny adres HTTP/HTTPS","Custom HTTP/HTTPS address"),val("customHome",""));
        Spinner se=spinner(box,tr("Wyszukiwarka","Search engine"),new String[]{"Google","Bing","DuckDuckGo"},index(engines,val("searchEngine","google")));
        ct.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){boolean init=true;public void onItemSelected(AdapterView<?> p,View v,int pos,long id){if(init){init=false;return;}nl.setText(regionLang(codes[pos]));}public void onNothingSelected(AdapterView<?> p){}});
        Button reset=new Button(this);reset.setText(tr("Przywróć ustawienia domyślne","Restore defaults"));box.addView(reset);reset.setOnClickListener(v->{ct.setSelection(index(codes,"PL"));scope.setSelection(1);city.setText("Gdynia");nl.setText("pl");tc.setSelection(index(codes,"PL"));tcity.setText("Gdynia");hp.setSelection(0);custom.setText("");se.setSelection(0);});
        AlertDialog.Builder b=new AlertDialog.Builder(this).setTitle(first?tr("Witaj w Internet Explorer","Welcome to Internet Explorer"):tr("Ustawienia","Settings")).setView(sc).setPositiveButton(tr("Zapisz","Save"),null).setCancelable(!first);if(!first)b.setNegativeButton(tr("Anuluj","Cancel"),null);
        AlertDialog d=b.create();d.setOnShowListener(v->d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(x->{String cn=city.getText().toString().trim(),ch=custom.getText().toString().trim();if(scope.getSelectedItemPosition()==1&&cn.isEmpty()){city.setError(tr("Wpisz miasto","Enter a city"));return;}if(hp.getSelectedItemPosition()==3&&!allowed(ch)){custom.setError(tr("Nieprawidłowy adres","Invalid address"));return;}String prev=home();prefs.edit().putString("lang",langs[lg.getSelectedItemPosition()]).putString("country",codes[ct.getSelectedItemPosition()]).putString("scope",scopes[scope.getSelectedItemPosition()]).putString("city",cn).putString("newsLang",nl.getText().toString().trim()).putString("transitCountry",codes[tc.getSelectedItemPosition()]).putString("transitCity",tcity.getText().toString().trim()).putString("homepage",homes[hp.getSelectedItemPosition()]).putString("customHome",ch).putString("searchEngine",engines[se.getSelectedItemPosition()]).putBoolean("configured",true).apply();english=val("lang","pl").equals("en");refreshLanguage();d.dismiss();if(first||!prev.equals(home()))web().loadUrl(home());}));d.show();
    }
    private void accounts(){String[] names={"Google","Apple","Microsoft","Gdynia INFO / RSS"};String[] urls={"https://accounts.google.com/","https://account.apple.com/","https://account.microsoft.com/",INFO+"accounts.html"};new AlertDialog.Builder(this).setTitle(tr("Oficjalne usługi — bez konta Gdynia INFO","Official services — no Gdynia INFO account")).setItems(names,(d,i)->{if(i==3)newTab(urls[i]);else try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(urls[i])));}catch(Exception e){Toast.makeText(this,tr("Brak przeglądarki systemowej","No system browser"),0).show();}}).setNegativeButton(tr("Zamknij","Close"),null).show();}

    private boolean allowed(String u){if(u==null)return false;try{java.net.URI x=new java.net.URI(u);String scheme=x.getScheme();return ("https".equalsIgnoreCase(scheme)||"http".equalsIgnoreCase(scheme))&&x.getHost()!=null&&x.getUserInfo()==null;}catch(Exception e){return false;}}
    private void navigate(){String q=address.getText().toString().trim();if(q.isEmpty())return;String u=addressURL(q);if(u==null){Toast.makeText(this,tr("Nieprawidłowy adres HTTP/HTTPS","Invalid HTTP/HTTPS address"),Toast.LENGTH_LONG).show();return;}address.clearFocus();((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(address.getWindowToken(),0);web().requestFocus();web().loadUrl(u);}
    private void newTab(String u){ WebView w=createTab(); if(w!=null)w.loadUrl(allowed(u)?u:home()); }
    private WebView createTab(){
        if(tabs.size()>=12){Toast.makeText(this,tr("Limit 12 kart","12-tab limit"),Toast.LENGTH_SHORT).show();return null;}
        WebView w=new WebView(this);WebSettings s=w.getSettings();s.setJavaScriptEnabled(true);s.setSupportMultipleWindows(true);s.setJavaScriptCanOpenWindowsAutomatically(false);s.setDomStorageEnabled(true);s.setBuiltInZoomControls(true);s.setDisplayZoomControls(false);s.setUseWideViewPort(true);s.setLoadWithOverviewMode(true);s.setAllowFileAccess(false);s.setAllowContentAccess(false);s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);s.setSafeBrowsingEnabled(true);
        CookieManager.getInstance().setAcceptCookie(true);
        w.setWebViewClient(new WebViewClient(){
            @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){return !allowed(r.getUrl().toString());}
            @Override public void onPageStarted(WebView v,String url,android.graphics.Bitmap f){if(v==web()){if(!address.hasFocus())address.setText(url);status.setText("Ładowanie...");progress.setProgress(0);}}
            @Override public void onReceivedError(WebView v,WebResourceRequest r,WebResourceError e){if(r.isForMainFrame()&&v==web())Toast.makeText(MainActivity.this,tr("Nie udało się otworzyć: ","Could not open: ")+e.getDescription(),Toast.LENGTH_LONG).show();}
            @Override public void onPageFinished(WebView v,String url){if(allowed(url)){record("history",url,v.getTitle(),100);if(v==web())prefs.edit().putString("last",url).apply();}if(v==web()){sync();}renderTabs();}
        });
        w.setWebChromeClient(new WebChromeClient(){
            @Override public boolean onCreateWindow(WebView view,boolean isDialog,boolean isUserGesture,Message resultMsg){
                if(!isUserGesture || !(resultMsg.obj instanceof WebView.WebViewTransport))return false;
                WebView child=createTab();
                if(child==null)return false;
                ((WebView.WebViewTransport)resultMsg.obj).setWebView(child);
                resultMsg.sendToTarget();
                return true;
            }
            @Override public void onCloseWindow(WebView view){int index=tabs.indexOf(view);if(index>=0)closeTab(index);}

            @Override public void onProgressChanged(WebView v,int p){if(v==web()){progress.setProgress(p);status.setText(p<100?"Ładowanie: "+p+"%":security(v.getUrl()));}}
            @Override public void onReceivedTitle(WebView v,String t){if(v==web())sync();renderTabs();}
            @Override public boolean onShowFileChooser(WebView v,ValueCallback<Uri[]> cb,FileChooserParams p){if(chooser!=null)chooser.onReceiveValue(null);chooser=cb;try{startActivityForResult(p.createIntent(),42);return true;}catch(Exception e){chooser.onReceiveValue(null);chooser=null;return false;}}
        });
        w.setDownloadListener((url,ua,cd,mime,len)->{if(!allowed(url))return;String name=URLUtil.guessFileName(url,cd,mime);new AlertDialog.Builder(this).setTitle(tr("Pobierz plik?","Download file?")).setMessage(name).setNegativeButton(tr("Anuluj","Cancel"),null).setPositiveButton(tr("Pobierz","Download"),(d,i)->{try{DownloadManager.Request r=new DownloadManager.Request(Uri.parse(url));r.setTitle(name);r.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS,name);r.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);String cookie=CookieManager.getInstance().getCookie(url);if(cookie!=null)r.addRequestHeader("Cookie",cookie);if(ua!=null)r.addRequestHeader("User-Agent",ua);if(mime!=null)r.setMimeType(mime);((DownloadManager)getSystemService(DOWNLOAD_SERVICE)).enqueue(r);Toast.makeText(this,tr("Pobieranie rozpoczęte","Download started"),0).show();}catch(Exception e){Toast.makeText(this,tr("Nie można pobrać pliku","Could not download file"),1).show();}}).show();});
        tabs.add(w);select(tabs.size()-1);return w;
    }
    private String security(String u){return u!=null&&u.startsWith("https://")?"HTTPS • Gotowe":u!=null&&u.startsWith("http://")?"HTTP • Połączenie nieszyfrowane":"Gotowe";}
    private void sync(){WebView w=web();if(!address.hasFocus())address.setText(w.getUrl()==null?"":w.getUrl());title.setText((w.getTitle()==null?tr("Nowa karta","New tab"):w.getTitle())+" - Internet Explorer");progress.setProgress(w.getProgress());status.setText(w.getProgress()<100?"Ładowanie...":security(w.getUrl()));}
    private void select(int i){if(current>=0){WebView old=web();old.onPause();}content.removeAllViews();current=i;WebView w=web();content.addView(w,new FrameLayout.LayoutParams(-1,-1));w.onResume();address.clearFocus();sync();renderTabs();}
    private void renderTabs(){tabBar.removeAllViews();for(int i=0;i<tabs.size();i++){final int index=i;WebView w=tabs.get(i);LinearLayout item=new LinearLayout(this);item.setGravity(Gravity.CENTER_VERTICAL);item.setBackground(bg(i==current?Color.WHITE:0xffd9d8ce,0xffa5a9a0));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(dp(145),dp(34));p.setMargins(0,0,dp(3),0);tabBar.addView(item,p);TextView t=new TextView(this);t.setSingleLine(true);t.setEllipsize(android.text.TextUtils.TruncateAt.END);t.setTextColor(INK);t.setTextSize(12);t.setText(w.getTitle()==null?tr("Nowa karta","New tab"):w.getTitle());t.setPadding(dp(6),0,0,0);item.addView(t,new LinearLayout.LayoutParams(0,-1,1));t.setGravity(Gravity.CENTER_VERTICAL);t.setOnClickListener(v->select(index));TextView close=btn("×","Zamknij kartę",()->closeTab(index));item.addView(close,new LinearLayout.LayoutParams(dp(29),dp(28)));}}
    private void closeTab(int i){if(tabs.size()==1){web().loadUrl(home());return;}WebView old=tabs.get(i);if(i==current){content.removeAllViews();tabs.remove(i);current=-1;old.destroy();select(Math.max(0,i-1));}else{tabs.remove(i);old.destroy();if(i<current)current--;renderTabs();}}
    private JSONArray getSaved(String key){try{return new JSONArray(prefs.getString(key,"[]"));}catch(Exception e){return new JSONArray();}}
    private void record(String key,String url,String name,int max){if(!allowed(url))return;JSONArray old=getSaved(key),a=new JSONArray();try{JSONObject entry=new JSONObject();entry.put("url",url);entry.put("title",name==null||name.isEmpty()?url:name);a.put(entry);for(int i=0;i<old.length()&&a.length()<max;i++){JSONObject o=old.getJSONObject(i);if(!url.equals(o.optString("url")))a.put(o);}prefs.edit().putString(key,a.toString()).apply();}catch(Exception ignored){}}
    private void showSaved(String key,String heading,boolean fav){JSONArray a=getSaved(key);String[] entries=new String[a.length()];for(int i=0;i<a.length();i++){JSONObject o=a.optJSONObject(i);entries[i]=o.optString("title")+"\n"+o.optString("url");}AlertDialog.Builder b=new AlertDialog.Builder(this).setTitle(fav?tr("Ulubione","Favorites"):tr("Historia","History")).setItems(entries,(d,i)->web().loadUrl(a.optJSONObject(i).optString("url"))).setNegativeButton(tr("Zamknij","Close"),null);if(fav)b.setPositiveButton(tr("Dodaj stronę","Add current page"),(d,i)->{record("favorites",web().getUrl(),web().getTitle(),100);Toast.makeText(this,tr("Dodano do ulubionych","Added to favorites"),0).show();});else b.setPositiveButton(tr("Wyczyść","Clear"),(d,i)->prefs.edit().remove(key).apply());b.show();}
    private void showMenu(){String[] items={"Nowa karta","Ulubione","Historia","Dodaj do ulubionych","Widok komputerowy","Udostępnij adres","Wyczyść dane przeglądania","Informacje","Ustawienia","Transport","Konta i powiadomienia"};if(english)items=new String[]{"New tab","Favorites","History","Add favorite","Desktop view","Share address","Clear browsing data","About","Settings","Transport","Accounts and notifications"};new AlertDialog.Builder(this).setTitle("Internet Explorer — menu").setItems(items,(d,i)->{switch(i){case 0:newTab(home());break;case 1:showSaved("favorites","Ulubione",true);break;case 2:showSaved("history","Historia",false);break;case 3:record("favorites",web().getUrl(),web().getTitle(),100);break;case 4:WebSettings s=web().getSettings();boolean desk=!s.getUserAgentString().contains("X11; Linux x86_64");s.setUserAgentString(desk?"Mozilla/5.0 (X11; Linux x86_64) "+WebSettings.getDefaultUserAgent(this).substring(WebSettings.getDefaultUserAgent(this).indexOf("AppleWebKit")):WebSettings.getDefaultUserAgent(this));web().reload();break;case 5:Intent share=new Intent(Intent.ACTION_SEND);share.setType("text/plain");share.putExtra(Intent.EXTRA_TEXT,web().getUrl());startActivity(Intent.createChooser(share,"Udostępnij"));break;case 6:new AlertDialog.Builder(this).setTitle("Wyczyścić historię, cookies i cache?").setNegativeButton("Anuluj",null).setPositiveButton("Wyczyść",(x,j)->{prefs.edit().remove("history").remove("last").apply();for(WebView w:tabs){w.clearHistory();w.clearCache(true);}CookieManager.getInstance().removeAllCookies(null);WebStorage.getInstance().deleteAllData();}).show();break;case 7:new AlertDialog.Builder(this).setTitle("Internet Explorer").setMessage("Autorska przeglądarka w stylu Internet Explorer.\nSilnik: Android System WebView (Chromium).\nNie jest produktem Microsoft.").setPositiveButton("OK",null).show();break;case 8:settings(false);break;case 9:newTab(transport());break;case 10:accounts();break;}}).show();}
    @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(request==42&&chooser!=null){chooser.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(result,data));chooser=null;}}
    @Override public void onBackPressed(){if(web().canGoBack())web().goBack();else if(tabs.size()>1)closeTab(current);else super.onBackPressed();}
    @Override protected void onPause(){super.onPause();if(current>=0)web().onPause();CookieManager.getInstance().flush();}
    @Override protected void onResume(){super.onResume();if(current>=0)web().onResume();}
    @Override protected void onDestroy(){for(WebView w:tabs){if(w.getParent() instanceof android.view.ViewGroup)((android.view.ViewGroup)w.getParent()).removeView(w);w.destroy();}tabs.clear();super.onDestroy();}
}