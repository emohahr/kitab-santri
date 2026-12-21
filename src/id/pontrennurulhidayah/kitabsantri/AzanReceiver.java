package id.pontrennurulhidayah.kitabsantri;
import android.app.*;
import android.content.*;
import android.os.*;

public class AzanReceiver extends BroadcastReceiver {
  public void onReceive(Context ctx,Intent intent){
    String nama=intent.getStringExtra("nama");
    if(nama==null)nama="Sholat";
    SharedPreferences prefs=Prayer.prefs(ctx);
    if(prefs.getBoolean("notif",true)){
      try{
        NotificationManager nm=(NotificationManager)ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if(Build.VERSION.SDK_INT>=26){
          NotificationChannel ch=new NotificationChannel("sholat","Waktu Sholat",NotificationManager.IMPORTANCE_HIGH);
          nm.createNotificationChannel(ch);
        }
        Intent open=new Intent(ctx,MainActivity.class);
        PendingIntent pi=PendingIntent.getActivity(ctx,0,open,
          PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b=Build.VERSION.SDK_INT>=26
          ?new Notification.Builder(ctx,"sholat"):new Notification.Builder(ctx);
        b.setSmallIcon(ctx.getResources().getIdentifier("ic_launcher","drawable",ctx.getPackageName()))
         .setContentTitle("Masuk waktu "+nama)
         .setContentText("Azan berkumandang. Mari shalat.")
         .setContentIntent(pi).setAutoCancel(true);
        nm.notify(nama.hashCode(),b.build());
      }catch(Throwable ignored){}
    }
    if(prefs.getBoolean("azan",true))Azan.play(ctx,intent.getBooleanExtra("subuh",false));
    Azan.scheduleAll(ctx);
  }
}
