package id.pontrennurulhidayah.kitabsantri;
import android.app.*;
import android.content.*;
import android.os.*;
import java.io.*;
import java.text.SimpleDateFormat;
import java.util.*;
// Pencatat crash diagnostik: menulis stacktrace ke file yang bisa dibagikan user.
public class CrashLog {
  static boolean installed = false;
  static File file(Context ctx) {
    try {
      File ext = ctx.getExternalFilesDir(null);
      if (ext != null) return new File(ext, "crash-terakhir.txt");
    } catch (Throwable t) { }
    return new File(ctx.getFilesDir(), "crash-terakhir.txt");
  }
  public static void install(final Context ctx) {
    if (installed) return; installed = true;
    final Context app = ctx.getApplicationContext();
    final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
    Thread.setDefaultUncaughtExceptionHandler((thread, err) -> {
      try {
        StringWriter sw = new StringWriter();
        sw.write("Kitab Santri crash log\n");
        sw.write("Waktu: " + new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date()) + "\n");
        sw.write("HP: " + Build.MANUFACTURER + " " + Build.MODEL + "\n");
        sw.write("Android: " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")\n");
        sw.write("Thread: " + thread.getName() + "\n\n");
        err.printStackTrace(new PrintWriter(sw));
        File f = file(app);
        FileWriter fw = new FileWriter(f, false);
        fw.write(sw.toString()); fw.close();
      } catch (Throwable t) { }
      if (prev != null) prev.uncaughtException(thread, err);
      else { android.os.Process.killProcess(android.os.Process.myPid()); System.exit(10); }
    });
  }
  public static void showIfAny(final Activity act) {
    try {
      final File f = file(act);
      if (!f.exists() || f.length() == 0) return;
      if (act.isFinishing() || act.isDestroyed()) return;
      StringBuilder sb = new StringBuilder();
      BufferedReader br = new BufferedReader(new FileReader(f));
      String line; int n = 0;
      while ((line = br.readLine()) != null && n < 40) { sb.append(line).append("\n"); n++; }
      br.close();
      final String text = sb.toString();
      new AlertDialog.Builder(act)
        .setTitle("Aplikasi sempat tertutup")
        .setMessage("Catatan error tersimpan di:\n" + f.getAbsolutePath() + "\n\n" + text)
        .setPositiveButton("Bagikan catatan", (d, w) -> {
          try {
            Intent send = new Intent(Intent.ACTION_SEND);
            send.setType("text/plain");
            send.putExtra(Intent.EXTRA_TEXT, text);
            act.startActivity(Intent.createChooser(send, "Bagikan catatan error"));
          } catch (Throwable t) { }
        })
        .setNegativeButton("Hapus catatan", (d, w) -> { try { f.delete(); } catch (Throwable t) { } })
        .show();
    } catch (Throwable t) { }
  }
}
