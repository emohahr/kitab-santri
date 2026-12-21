package id.pontrennurulhidayah.kitabsantri;
import android.app.*;
import android.content.*;
import android.media.*;
import android.os.*;
import java.util.*;
// Penjadwalan azan + notifikasi waktu sholat.
public class Azan {
  public static void scheduleAll(Context ctx){
    try{
      AlarmManager am=(AlarmManager)ctx.getSystemService(Context.ALARM_SERVICE);
      SharedPreferences prefs=Prayer.prefs(ctx);
      boolean azan=prefs.getBoolean("azan",true);
      boolean notif=prefs.getBoolean("notif",true);
      Calendar now=Calendar.getInstance();
      for(int day=0;day<2;day++){
        Calendar cal=(Calendar)now.clone(); cal.add(Calendar.DAY_OF_MONTH,day);
        int[] t=Prayer.times(ctx,cal);
        for(int i=0;i<5;i++){
          int code=day*10+i;
          Intent intent=new Intent(ctx,AzanReceiver.class);
          intent.putExtra("nama",Prayer.NAMES[i]);
          intent.putExtra("subuh",i==0);
          PendingIntent pi=PendingIntent.getBroadcast(ctx,code,intent,
            PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
          Calendar when=(Calendar)cal.clone();
          when.set(Calendar.HOUR_OF_DAY,t[i]/60);
          when.set(Calendar.MINUTE,t[i]%60);
          when.set(Calendar.SECOND,0);
          if(when.getTimeInMillis()<=now.getTimeInMillis()||(!azan&&!notif)){
            am.cancel(pi); continue;
          }
          try{
            if(Build.VERSION.SDK_INT>=31&&!am.canScheduleExactAlarms())
              am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,when.getTimeInMillis(),pi);
            else
              am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,when.getTimeInMillis(),pi);
          }catch(Throwable e){
            try{ am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,when.getTimeInMillis(),pi); }catch(Throwable ignored){}
          }
        }
      }
    }catch(Throwable ignored){}
  }
  static MediaPlayer player;
  public static void play(Context ctx,boolean subuh){
    try{
      if(player!=null){ player.stop(); player.release(); }
      int res=ctx.getResources().getIdentifier(subuh?"azan_subuh":"azan_selain_subuh","raw",ctx.getPackageName());
      if(res==0)return;
      player=MediaPlayer.create(ctx,res);
      if(player!=null){ player.setOnCompletionListener(mp->{mp.release();player=null;}); player.start(); }
    }catch(Throwable ignored){}
  }
}
