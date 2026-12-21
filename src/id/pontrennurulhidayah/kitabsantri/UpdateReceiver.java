package id.pontrennurulhidayah.kitabsantri;
import android.content.*;
import android.content.pm.PackageInstaller;
public class UpdateReceiver extends BroadcastReceiver {
  public void onReceive(Context ctx, Intent intent) {
    int status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, -1);
    if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
      Intent confirm = intent.getParcelableExtra(Intent.EXTRA_INTENT);
      if (confirm != null) { confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); ctx.startActivity(confirm); }
    }
  }
}
