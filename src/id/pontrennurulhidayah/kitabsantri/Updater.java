package id.pontrennurulhidayah.kitabsantri;
import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.widget.Toast;
import org.json.JSONObject;
import java.io.*;
import java.net.*;
public class Updater {
  static final String UPDATE_URL = "http://152.42.198.145:8899/update.json";
  static boolean done = false;
  public static void check(final Activity act) {
    if (done) return; done = true;
    new Thread(() -> {
      try {
        String body = fetch(UPDATE_URL);
        JSONObject j = new JSONObject(body);
        long remote = j.optLong("versionCode", 0);
        String name = j.optString("versionName", "");
        String url = j.optString("url", "");
        String notes = j.optString("notes", "");
        PackageInfo pi = act.getPackageManager().getPackageInfo(act.getPackageName(), 0);
        long local = Build.VERSION.SDK_INT >= 28 ? pi.getLongVersionCode() : pi.versionCode;
        if (remote > local && url.length() > 0) {
          act.runOnUiThread(() -> { if (act.isFinishing() || act.isDestroyed()) return; try { new AlertDialog.Builder(act)
            .setTitle("Pembaruan tersedia")
            .setMessage("Kitab Santri " + name + " sudah tersedia.\n" + notes)
            .setPositiveButton("Perbarui sekarang", (d, w) -> download(act, url))
            .setNegativeButton("Nanti", null)
            .show(); } catch (Throwable t) { } });
        }
      } catch (Throwable e) { /* diam saja kalau offline */ }
    }).start();
  }
  static String fetch(String u) throws Exception {
    HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection();
    c.setConnectTimeout(8000); c.setReadTimeout(8000);
    BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream(), "UTF-8"));
    StringBuilder s = new StringBuilder(); String line;
    while ((line = r.readLine()) != null) s.append(line);
    r.close(); return s.toString();
  }
  static void download(final Activity act, final String url) {
    if (Build.VERSION.SDK_INT >= 26 && !act.getPackageManager().canRequestPackageInstalls()) {
      Toast.makeText(act, "Izinkan pemasangan aplikasi dari Kitab Santri, lalu buka lagi aplikasinya.", Toast.LENGTH_LONG).show();
      act.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + act.getPackageName())));
      return;
    }
    final ProgressDialog pd = new ProgressDialog(act);
    pd.setTitle("Mengunduh pembaruan");
    pd.setMessage("Mohon tunggu...");
    pd.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL);
    pd.setCancelable(false);
    pd.show();
    new Thread(() -> {
      try {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15000); c.setReadTimeout(30000);
        int total = c.getContentLength();
        File out = new File(act.getCacheDir(), "kitab-update.apk");
        InputStream in = c.getInputStream();
        FileOutputStream fos = new FileOutputStream(out);
        byte[] buf = new byte[65536]; int n; long got = 0;
        while ((n = in.read(buf)) > 0) {
          fos.write(buf, 0, n); got += n;
          if (total > 0) { final int pct = (int)(got * 100 / total); act.runOnUiThread(() -> pd.setProgress(pct)); }
        }
        fos.close(); in.close();
        act.runOnUiThread(() -> { try { pd.dismiss(); } catch (Throwable t) { } install(act, out); });
      } catch (Throwable e) {
        act.runOnUiThread(() -> { try { pd.dismiss(); } catch (Throwable t) { } Toast.makeText(act, "Gagal mengunduh pembaruan. Periksa koneksi internet.", Toast.LENGTH_LONG).show(); });
      }
    }).start();
  }
  static void install(Activity act, File apk) {
    try {
      PackageInfo info = act.getPackageManager().getPackageArchiveInfo(apk.getAbsolutePath(), 0);
      if (info == null || !act.getPackageName().equals(info.packageName)) {
        Toast.makeText(act, "File pembaruan tidak cocok.", Toast.LENGTH_LONG).show(); return;
      }
      PackageInstaller pi = act.getPackageManager().getPackageInstaller();
      PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
      int sid = pi.createSession(params);
      PackageInstaller.Session session = pi.openSession(sid);
      OutputStream os = session.openWrite("kitab", 0, apk.length());
      FileInputStream fis = new FileInputStream(apk);
      byte[] buf = new byte[65536]; int n;
      while ((n = fis.read(buf)) > 0) os.write(buf, 0, n);
      session.fsync(os); os.close(); fis.close();
      Intent intent = new Intent(act, UpdateReceiver.class);
      PendingIntent pending = PendingIntent.getBroadcast(act, sid, intent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_MUTABLE);
      session.commit(pending.getIntentSender());
      session.close();
    } catch (Throwable e) {
      Toast.makeText(act, "Gagal memasang pembaruan.", Toast.LENGTH_LONG).show();
    }
  }
}
