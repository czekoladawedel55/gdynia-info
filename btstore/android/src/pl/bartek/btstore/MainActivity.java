package pl.bartek.btstore;
import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.Bundle;
import android.graphics.Color;
import android.view.*;
import android.webkit.*;
import android.widget.*;
public class MainActivity extends Activity {
 static final String STORE="https://czekoladawedel55.github.io/gdynia-info/store/";
 WebView web;
 boolean store(String url){try{Uri u=Uri.parse(url);return "https".equals(u.getScheme())&&"czekoladawedel55.github.io".equals(u.getHost())&&u.getPath()!=null&&u.getPath().startsWith("/gdynia-info/store/")&&u.getUserInfo()==null;}catch(Exception e){return false;}}
 boolean approved(String url){try{Uri u=Uri.parse(url);String p=u.getPath(),h=u.getHost();return "https".equals(u.getScheme())&&u.getUserInfo()==null&&p!=null&&(("drive.google.com".equals(h)&&p.matches("/file/d/[A-Za-z0-9_-]+/view"))||("czekoladawedel55.github.io".equals(h)&&(p.startsWith("/gdynia-info/download/")||p.startsWith("/Games-For-Everyone-/")||p.startsWith("/gdynia-info/store/"))));}catch(Exception e){return false;}}
 void launch(String url){if(!approved(url)){Toast.makeText(this,"Nieobsługiwany adres",Toast.LENGTH_SHORT).show();return;}try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)));}catch(Exception e){Toast.makeText(this,"Brak przeglądarki do pobrania pliku",Toast.LENGTH_LONG).show();}}
 @Override public void onCreate(Bundle b){super.onCreate(b);getWindow().setStatusBarColor(0xff174a9e);LinearLayout root=new LinearLayout(this);root.setOrientation(1);root.setBackgroundColor(0xfff1f5fa);
 LinearLayout bar=new LinearLayout(this);bar.setGravity(Gravity.CENTER_VERTICAL);TextView title=new TextView(this);title.setText("BT Store");title.setTextSize(20);title.setPadding(16,8,8,8);title.setTextColor(Color.WHITE);bar.setBackgroundColor(0xff174a9e);bar.addView(title,new LinearLayout.LayoutParams(0,-2,1));Button reload=new Button(this);reload.setText("↻");reload.setContentDescription("Odśwież katalog");bar.addView(reload);root.addView(bar);
 web=new WebView(this);root.addView(web,new LinearLayout.LayoutParams(-1,0,1));setContentView(root);WebSettings s=web.getSettings();s.setJavaScriptEnabled(true);s.setDomStorageEnabled(true);s.setAllowFileAccess(false);s.setAllowContentAccess(false);s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);s.setSafeBrowsingEnabled(true);s.setSupportMultipleWindows(false);s.setJavaScriptCanOpenWindowsAutomatically(false);
 web.setWebViewClient(new WebViewClient(){@Override public boolean shouldOverrideUrlLoading(WebView w,WebResourceRequest r){String url=r.getUrl().toString();if(store(url))return false;if(r.isForMainFrame())launch(url);return true;}@Override public void onReceivedError(WebView w,WebResourceRequest r,WebResourceError e){if(r.isForMainFrame())Toast.makeText(MainActivity.this,"Nie można załadować katalogu. Odśwież.",Toast.LENGTH_LONG).show();}});
 web.setWebChromeClient(new WebChromeClient());web.setDownloadListener((url,ua,cd,mime,len)->{if(approved(url))launch(url);else Toast.makeText(this,"Użyj przycisku pobierania w katalogu",Toast.LENGTH_LONG).show();});
 reload.setOnClickListener(v->web.reload());web.loadUrl(STORE+"?client=android");}
 @Override public void onBackPressed(){if(web.canGoBack())web.goBack();else super.onBackPressed();}
 @Override protected void onDestroy(){web.destroy();super.onDestroy();}
}