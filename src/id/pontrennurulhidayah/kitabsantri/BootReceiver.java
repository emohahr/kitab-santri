package id.pontrennurulhidayah.kitabsantri;
import android.app.*;
import android.content.*;
import android.os.*;

public class BootReceiver extends BroadcastReceiver {
  public void onReceive(Context ctx,Intent intent){ Azan.scheduleAll(ctx); }
}
