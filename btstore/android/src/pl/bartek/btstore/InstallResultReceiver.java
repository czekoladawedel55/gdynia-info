package pl.bartek.btstore;
import android.content.*;
import android.content.pm.PackageInstaller;
public class InstallResultReceiver extends BroadcastReceiver {
 @Override public void onReceive(Context ctx,Intent i){
  if(!MainActivity.RESULT.equals(i.getAction()))return;
  int status=i.getIntExtra(PackageInstaller.EXTRA_STATUS,PackageInstaller.STATUS_FAILURE);
  String app=i.getStringExtra("app");if(app==null)app="Aplikacja";
  String version=i.getStringExtra("version");if(version==null)version="";
  MainActivity a=MainActivity.visible;
  if(status==PackageInstaller.STATUS_PENDING_USER_ACTION){
   Intent approval=i.getParcelableExtra(Intent.EXTRA_INTENT);
   if(approval!=null){ctx.getSharedPreferences("install",0).edit().putBoolean("terminal",false).putString("message","Oczekiwanie na potwierdzenie instalacji przez Androida").apply();if(a!=null)a.showApproval(approval);else MainActivity.pendingApproval=approval;return;}
  }
  MainActivity.pendingApproval=null;
  String msg=status==PackageInstaller.STATUS_SUCCESS?app+" "+version+(i.getBooleanExtra("update",false)?" • Zaktualizowano":" • Zainstalowano"):status==PackageInstaller.STATUS_FAILURE_ABORTED?"Instalacja anulowana":status==PackageInstaller.STATUS_FAILURE_BLOCKED?"Instalacja zablokowana przez Androida":"Instalacja nieudana ("+status+")";
  ctx.getSharedPreferences("install",0).edit().putBoolean("terminal",true).putString("message",msg).apply();if(a!=null)a.finish(msg);
 }
}
