package id.pontrennurulhidayah.kitabsantri;
import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import android.hardware.*;
import org.json.*;
import java.io.*;
import java.util.*;

public class MainActivity extends Activity {
  static final int CREAM=0xFFFAF7F0, GREEN=0xFF0E5A36, DGREEN=0xFF083B24, GOLD=0xFFC8962E,
    INK=0xFF1C2A21, SOFT=0xFF5C6B60, LINE=0xFFE7DFCE, WHITE=0xFFFFFFFF;
  JSONArray catalog; JSONObject byId=new JSONObject();
  FrameLayout root; LinearLayout content; String screen="beranda";
  Typeface arabFont, sansFont;
  SharedPreferences prefs;
  // state baca
  JSONObject curKitab; List<String[]> curLines; List<List<String[]>> pages; int pageIdx=0;
  String curBabJudul=""; MushafView mushaf; int curBabIdx=0; int preloadBabIdx=-1;
  Handler jamHandler=new Handler(Looper.getMainLooper()); TextView jamTv, tglTv, hijriTv, pillTv, countdownTv;
  SensorManager sensorMgr; SensorEventListener kiblatListener; TextView kiblatArrow, kiblatInfo; double kiblatBearing=0;

  int dp(float v){return (int)(v*getResources().getDisplayMetrics().density+0.5f);}
  int sp(float v){return (int)(v*getResources().getDisplayMetrics().scaledDensity+0.5f);}
  // Versi selalu dibaca dari APK terpasang, tidak ditulis manual,
  // supaya label Tentang tidak pernah beda dengan Info aplikasi.
  String versiApp(){
    try{ return getPackageManager().getPackageInfo(getPackageName(),0).versionName; }
    catch(Exception e){ return ""; }
  }

  protected void onCreate(Bundle b){
    super.onCreate(b);
    CrashLog.install(this);
    prefs=Prayer.prefs(this);
    if(!prefs.getBoolean("ukuran_v126",false)) prefs.edit().putInt("ukuran_arab",24).putBoolean("ukuran_v126",true).apply();
    try{ arabFont=Typeface.createFromAsset(getAssets(),"fonts/ScheherazadeNew-Regular.ttf"); }catch(Throwable t){ arabFont=Typeface.SERIF; }
    try{ sansFont=Typeface.createFromAsset(getAssets(),"fonts/PlusJakartaSans.ttf"); }catch(Throwable t){ sansFont=Typeface.SANS_SERIF; }
    loadCatalog();
    root=new FrameLayout(this); root.setBackgroundColor(CREAM);
    content=new LinearLayout(this); content.setOrientation(LinearLayout.VERTICAL);
    root.addView(content,new FrameLayout.LayoutParams(-1,-1));
    setContentView(root);
    showBeranda();
    Updater.check(this);
    Azan.scheduleAll(this);
    if(Build.VERSION.SDK_INT>=33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=0)
      requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},7);
  }
  public void onBackPressed(){
    if(screen.equals("baca")&&curKitab!=null){ showBab(curKitab); return; }
    if(screen.equals("bab")){ showDaftar(null); return; }
    if(!screen.equals("beranda")){ showBeranda(); return; }
    super.onBackPressed();
  }
  String assetText(String path){
    try{ InputStream in=getAssets().open(path); ByteArrayOutputStream o=new ByteArrayOutputStream();
      byte[] buf=new byte[65536]; int n; while((n=in.read(buf))>0)o.write(buf,0,n); in.close();
      return o.toString("UTF-8"); }catch(Exception e){ return ""; }
  }
  void loadCatalog(){
    try{ catalog=new JSONObject(assetText("kitab/catalog.json")).getJSONArray("kitab");
      for(int i=0;i<catalog.length();i++){ JSONObject k=catalog.getJSONObject(i); byId.put(k.getString("id"),k); }
    }catch(Exception e){ catalog=new JSONArray(); }
  }
  // ---------- komponen ----------
  GradientDrawable round(int color,float r){ GradientDrawable g=new GradientDrawable(); g.setColor(color); g.setCornerRadius(dp(r)); return g; }
  GradientDrawable roundStroke(int color,float r,int stroke){ GradientDrawable g=round(color,r); g.setStroke(dp(1),stroke); return g; }
  TextView tv(String s,float size,int color,boolean bold){
    TextView t=new TextView(this); t.setText(s); t.setTextSize(size); t.setTextColor(color);
    t.setTypeface(sansFont,bold?Typeface.BOLD:Typeface.NORMAL); return t;
  }
  LinearLayout col(){ LinearLayout l=new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); return l; }
  LinearLayout row(){ LinearLayout l=new LinearLayout(this); l.setOrientation(LinearLayout.HORIZONTAL); l.setGravity(Gravity.CENTER_VERTICAL); return l; }
  ScrollView scroll(View v){ ScrollView s=new ScrollView(this); s.addView(v); s.setFillViewport(true); return s; }
  void pad(View v,int l,int t,int r,int b){ v.setPadding(dp(l),dp(t),dp(r),dp(b)); }
  LinearLayout.LayoutParams lp(int w,int h){ return new LinearLayout.LayoutParams(w,h); }
  LinearLayout.LayoutParams lpM(int w,int h,int l,int t,int r,int b){ LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(w,h); p.setMargins(dp(l),dp(t),dp(r),dp(b)); return p; }

  void setScreen(String name,View body,boolean nav){
    jamHandler.removeCallbacksAndMessages(null); stopKiblat();
    screen=name; content.removeAllViews();
    content.addView(body,lp(-1,0)); ((LinearLayout.LayoutParams)body.getLayoutParams()).weight=1;
    if(nav) content.addView(bottomNav(),lp(-1,dp(72)));
    startTicker();
  }
  View bottomNav(){
    LinearLayout bar=row(); bar.setBackgroundColor(WHITE);
    bar.setPadding(dp(4),dp(4),dp(4),dp(4));
    // label, key, ikon
    String[][] items={{"Beranda","beranda","\u2302"},{"Riwayat","history","\u27F2"},{"Baca","baca","\uD83D\uDCD6"},{"Profil Pondok","profil","\uD83D\uDD4C"},{"Tentang","tentang","\u24D8"}};
    for(String[] it:items){
      final String key=it[1];
      LinearLayout item=col(); item.setGravity(Gravity.CENTER);
      if(key.equals("baca")){
        item.setBackground(round(GREEN,32));
        TextView ic=tv(it[2],18,WHITE,true); ic.setGravity(Gravity.CENTER);
        TextView lb=tv(it[0],12,WHITE,true); lb.setGravity(Gravity.CENTER);
        item.addView(ic); item.addView(lb);
        item.setOnClickListener(v->{
          String last=prefs.getString("terakhir_id","");
          if(last.length()>0 && byId.has(last)) openKitab(last,prefs.getInt("terakhir_bab",0));
          else showDaftar(null);
        });
        bar.addView(item,lpM(0,dp(60),6,0,6,0)); ((LinearLayout.LayoutParams)item.getLayoutParams()).weight=1;
      }else{
        boolean aktif=screen.equals(key);
        TextView ic=tv(it[2],19,aktif?GREEN:SOFT,true); ic.setGravity(Gravity.CENTER);
        TextView lb=tv(it[0],11,aktif?GREEN:SOFT,aktif); lb.setGravity(Gravity.CENTER);
        item.addView(ic); item.addView(lb);
        item.setPadding(0,dp(6),0,dp(6));
        item.setOnClickListener(v->{
          if(key.equals("beranda"))showBeranda();
          else if(key.equals("history"))showHistory();
          else if(key.equals("profil"))showProfil();
          else showTentang();
        });
        bar.addView(item,lp(0,-2)); ((LinearLayout.LayoutParams)item.getLayoutParams()).weight=1;
      }
    }
    return bar;
  }
  View header(String judul,String sub){
    LinearLayout h=col(); h.setBackgroundColor(GREEN); pad(h,20,16,20,18);
    LinearLayout r=row();
    ImageView logo=new ImageView(this);
    try{ logo.setImageBitmap(BitmapFactory.decodeStream(getAssets().open("logo_pontren.png"))); }catch(Exception e){}
    logo.setBackground(round(WHITE,14)); logo.setPadding(dp(4),dp(4),dp(4),dp(4));
    r.addView(logo,lp(dp(52),dp(52)));
    LinearLayout tt=col(); tt.addView(tv(judul,19,WHITE,true)); tt.addView(tv(sub,12,0xFFD8E8DC,false));
    r.addView(tt,lpM(0,-2,12,0,0,0)); ((LinearLayout.LayoutParams)tt.getLayoutParams()).weight=1;
    pillTv=tv(countdownText(),11,DGREEN,true);
    pillTv.setBackground(round(0xFFF3DFA8,999)); pad(pillTv,10,7,10,7);
    pillTv.setSingleLine(true);
    pillTv.setOnClickListener(v->showJadwal());
    r.addView(pillTv);
    h.addView(r);
    return h;
  }
  String katNama(String k){
    if(k.equals("maulid"))return "Maulid & Qoshidah";
    if(k.equals("wirid"))return "Wirid & Ratib";
    if(k.equals("surah"))return "Surah & Doa";
    if(k.equals("ibadah"))return "Panduan Ibadah";
    if(k.equals("nahwu"))return "Nahwu";
    if(k.equals("rerampah"))return "Rerampah Kampung";
    if(k.equals("matan"))return "Matan";
    return k;
  }
  int[] katWarna(String k){
    if(k.equals("maulid"))return new int[]{0xFFF3E2DC,0xFFA44A3A};
    if(k.equals("wirid"))return new int[]{0xFFDDEBE7,0xFF14655A};
    if(k.equals("surah"))return new int[]{0xFFDCE6F2,0xFF24507E};
    if(k.equals("ibadah"))return new int[]{0xFFF0E4CC,0xFF8A5A12};
    if(k.equals("nahwu"))return new int[]{0xFFE7E0F2,0xFF5B3E8A};
    if(k.equals("rerampah"))return new int[]{0xFFE4EFD8,0xFF3E6B1E};
    return new int[]{0xFFF3E2C7,0xFF8A5A12};
  }
  String katSimbol(String k){
    if(k.equals("maulid"))return "☾"; if(k.equals("wirid"))return "✿";
    if(k.equals("surah"))return "۞"; if(k.equals("ibadah"))return "⌂";
    if(k.equals("nahwu"))return "✎"; if(k.equals("rerampah"))return "❀";
    return "۩";
  }
  // ---------- Beranda ----------
  void showBeranda(){
    LinearLayout page=col();
    page.addView(header("Kitab Santri","Pontren Nurul Hidayah"));
    LinearLayout body=col(); pad(body,20,16,20,20);
    // kartu tanggal Hijriah, Masehi, hari, jam berjalan ikut HP
    LinearLayout tgl=row(); tgl.setBackground(roundStroke(WHITE,16,LINE)); pad(tgl,16,12,16,12);
    LinearLayout tglKiri=col();
    hijriTv=tv("",17,GREEN,true); tglTv=tv("",12,SOFT,false);
    tglKiri.addView(hijriTv); tglKiri.addView(tglTv);
    tgl.addView(tglKiri,lpM(0,-2,0,0,0,0)); ((LinearLayout.LayoutParams)tglKiri.getLayoutParams()).weight=1;
    LinearLayout jamKanan=col(); jamKanan.setGravity(Gravity.RIGHT);
    jamTv=tv("",20,INK,true); jamTv.setGravity(Gravity.RIGHT);
    TextView zona=tv(zonaSingkat(),11,SOFT,true); zona.setGravity(Gravity.RIGHT);
    jamKanan.addView(jamTv); jamKanan.addView(zona);
    tgl.addView(jamKanan);
    body.addView(tgl,lpM(-1,-2,0,0,0,12));
    // kartu hitung mundur sholat berikutnya, turun tiap detik ikut jam HP
    LinearLayout cd=row(); cd.setBackground(round(GREEN,16)); pad(cd,16,14,16,14);
    countdownTv=tv(countdownText(),18,WHITE,true);
    cd.addView(countdownTv,lpM(0,-2,0,0,0,0)); ((LinearLayout.LayoutParams)countdownTv.getLayoutParams()).weight=1;
    cd.addView(tv("›",20,0xFFF3DFA8,true));
    cd.setOnClickListener(v->showJadwal());
    body.addView(cd,lpM(-1,-2,0,0,0,12));
    updateJam();
    // aksi cepat berikon
    LinearLayout aksi=row();
    String[][] qa={{"Cari","cari","\u2315"},{"Jadwal","jadwal","\u25F7"},{"Terakhir","terakhir","\u2750"},{"Pengaturan","pengaturan","\u2699"}};
    for(String[] q:qa){
      LinearLayout c=col(); c.setGravity(Gravity.CENTER_HORIZONTAL);
      c.setBackground(roundStroke(WHITE,14,LINE)); pad(c,4,12,4,12);
      TextView ic=tv(q[2],22,GREEN,true); ic.setGravity(Gravity.CENTER);
      TextView lb=tv(q[0],12,GREEN,true); lb.setGravity(Gravity.CENTER); lb.setMaxLines(1);
      c.addView(ic); c.addView(lb,lpM(-1,-2,0,4,0,0));
      final String key=q[1];
      c.setOnClickListener(v->{
        if(key.equals("cari"))showCari();
        else if(key.equals("jadwal"))showJadwal();
        else if(key.equals("pengaturan"))showPengaturan();
        else { String last=prefs.getString("terakhir_id","");
          if(last.length()>0&&byId.has(last))openKitab(last,prefs.getInt("terakhir_bab",0)); else showHistory(); }
      });
      aksi.addView(c,lpM(0,dp(84),0,0,8,0)); ((LinearLayout.LayoutParams)c.getLayoutParams()).weight=1;
    }
    body.addView(aksi);
    // Sholat & Kiblat, Tasbih Digital, Rutinan Harian
    LinearLayout tiga=row();
    String[][] tc={{"Sholat & Kiblat","kiblat","\uD83D\uDD4C",String.valueOf(0xFF14655A)},
      {"Tasbih Digital","tasbih","\uD83D\uDCFF",String.valueOf(0xFF8A5A12)},
      {"Rutinan Harian","rutinan","\uD83D\uDD14",String.valueOf(0xFF24507E)}};
    for(String[] q:tc){
      LinearLayout c=col(); c.setGravity(Gravity.CENTER_HORIZONTAL);
      c.setBackground(roundStroke(WHITE,16,LINE)); pad(c,6,14,6,12);
      TextView ic=tv(q[2],26,Integer.parseInt(q[3]),true); ic.setGravity(Gravity.CENTER);
      TextView lb=tv(q[0],13,INK,true); lb.setGravity(Gravity.CENTER); lb.setMaxLines(2);
      c.addView(ic); c.addView(lb,lpM(-1,-2,0,6,0,0));
      final String key=q[1];
      c.setOnClickListener(v->{
        if(key.equals("kiblat"))showKiblat();
        else if(key.equals("tasbih"))showTasbih();
        else showRutinan();
      });
      tiga.addView(c,lpM(0,dp(96),0,0,8,0)); ((LinearLayout.LayoutParams)c.getLayoutParams()).weight=1;
    }
    body.addView(tiga,lpM(-1,-2,0,12,0,0));
    body.addView(tv("Maulid",18,INK,true),lpM(-2,-2,0,20,0,10));
    // grid 4x2 maulid
    List<JSONObject> maulid=new ArrayList<>();
    for(int i=0;i<catalog.length();i++){ JSONObject k=catalog.optJSONObject(i);
      if(k!=null&&k.optString("kategori").equals("maulid"))maulid.add(k); }
    for(int rI=0;rI<2;rI++){
      LinearLayout gr=row();
      for(int cI=0;cI<4;cI++){
        int idx=rI*4+cI; if(idx>=maulid.size())break;
        final JSONObject k=maulid.get(idx);
        LinearLayout card=col(); card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setBackground(roundStroke(WHITE,18,LINE)); pad(card,6,14,6,12);
        int[] w=katWarna("maulid");
        TextView ic=tv(katSimbol("maulid"),20,w[1],true); ic.setGravity(Gravity.CENTER);
        ic.setBackground(round(w[0],999));
        card.addView(ic,lp(dp(48),dp(48)));
        TextView nm=tv(k.optString("judul"),11,INK,true); nm.setGravity(Gravity.CENTER); nm.setMaxLines(2);
        card.addView(nm,lpM(-1,-2,0,8,0,0));
        card.setOnClickListener(v->showBab(k));
        gr.addView(card,lpM(0,dp(118),0,0,8,8)); ((LinearLayout.LayoutParams)card.getLayoutParams()).weight=1;
      }
      body.addView(gr);
    }
    body.addView(tv("Semua Kitab",18,INK,true),lpM(-2,-2,0,22,0,4));
    body.addView(tv(catalog.length()+" kitab. Dibaca tanpa internet.",12,SOFT,false),lpM(-2,-2,0,0,0,10));
    String[] kats={"maulid","wirid","surah","ibadah","rerampah","nahwu","matan"};
    for(String kat:kats){
      int cnt=0; for(int i=0;i<catalog.length();i++) if(catalog.optJSONObject(i).optString("kategori").equals(kat))cnt++;
      if(cnt==0)continue;
      final String kk=kat;
      LinearLayout item=row(); item.setBackground(roundStroke(WHITE,16,LINE)); pad(item,16,14,16,14);
      int[] w=katWarna(kat);
      TextView ic=tv(katSimbol(kat),18,w[1],true); ic.setGravity(Gravity.CENTER); ic.setBackground(round(w[0],999));
      item.addView(ic,lp(dp(44),dp(44)));
      LinearLayout tt=col(); tt.addView(tv(katNama(kat),15,INK,true)); tt.addView(tv(cnt+" kitab",12,SOFT,false));
      item.addView(tt,lpM(0,-2,12,0,0,0)); ((LinearLayout.LayoutParams)tt.getLayoutParams()).weight=1;
      item.addView(tv("›",20,SOFT,false));
      item.setOnClickListener(v->showDaftar(kk));
      body.addView(item,lpM(-1,-2,0,0,0,8));
    }
    page.addView(scroll(body),lp(-1,0)); ((LinearLayout.LayoutParams)page.getChildAt(1).getLayoutParams()).weight=1;
    setScreen("beranda",page,true);
  }

  // ---------- tanggal & jam ----------
  String zonaSingkat(){
    String id=TimeZone.getDefault().getID();
    if(id.contains("Makassar"))return "WITA";
    if(id.contains("Jakarta")||id.contains("Pontianak"))return "WIB";
    if(id.contains("Jayapura"))return "WIT";
    return TimeZone.getDefault().getDisplayName(false,TimeZone.SHORT);
  }
  String hijriah(Calendar cal){
    String[] bln={"Muharram","Safar","Rabiul Awal","Rabiul Akhir","Jumadil Awal","Jumadil Akhir",
      "Rajab","Syakban","Ramadan","Syawal","Zulkaidah","Zulhijah"};
    try{
      android.icu.util.IslamicCalendar ic=new android.icu.util.IslamicCalendar(
        new android.icu.util.ULocale("id@calendar=islamic-umalqura"));
      ic.setTimeInMillis(cal.getTimeInMillis());
      int d=ic.get(android.icu.util.Calendar.DAY_OF_MONTH);
      int m=ic.get(android.icu.util.Calendar.MONTH);
      int y=ic.get(android.icu.util.Calendar.YEAR);
      return d+" "+bln[Math.max(0,Math.min(11,m))]+" "+y+" H";
    }catch(Throwable t){ return ""; }
  }
  // Hitung mundur ke sholat berikutnya dari jam HP, format Menuju Subuh 00:32:59.
  // Saat nol, Prayer.next otomatis pindah ke sholat berikutnya (besok Subuh bila Isya lewat).
  String countdownText(){
    Calendar now=Calendar.getInstance();
    int[] nx=Prayer.next(this);
    Calendar target=(Calendar)now.clone();
    target.add(Calendar.DAY_OF_MONTH,nx[2]);
    target.set(Calendar.HOUR_OF_DAY,(nx[1]/60)%24);
    target.set(Calendar.MINUTE,nx[1]%60);
    target.set(Calendar.SECOND,0); target.set(Calendar.MILLISECOND,0);
    long diff=target.getTimeInMillis()-now.getTimeInMillis();
    if(diff<=0){ // tepat di detik azan: ambil sholat berikutnya
      Calendar lewat=(Calendar)now.clone(); lewat.add(Calendar.MINUTE,1);
      int[] t=Prayer.times(this,lewat); int cur=lewat.get(Calendar.HOUR_OF_DAY)*60+lewat.get(Calendar.MINUTE);
      int idx=-1; for(int i=0;i<5;i++) if(t[i]>cur){idx=i;break;}
      if(idx>=0){ target=(Calendar)lewat.clone(); target.set(Calendar.HOUR_OF_DAY,(t[idx]/60)%24);
        target.set(Calendar.MINUTE,t[idx]%60); target.set(Calendar.SECOND,0); target.set(Calendar.MILLISECOND,0);
        nx=new int[]{idx,t[idx],0}; }
      else { Calendar besok=(Calendar)now.clone(); besok.add(Calendar.DAY_OF_MONTH,1);
        int[] tb=Prayer.times(this,besok); target=besok;
        target.set(Calendar.HOUR_OF_DAY,(tb[0]/60)%24); target.set(Calendar.MINUTE,tb[0]%60);
        target.set(Calendar.SECOND,0); target.set(Calendar.MILLISECOND,0); nx=new int[]{0,tb[0],1}; }
      diff=Math.max(0,target.getTimeInMillis()-now.getTimeInMillis());
    }
    long totalDetik=(diff+999)/1000;
    long jam=totalDetik/3600, menit=(totalDetik%3600)/60, detik=totalDetik%60;
    return "Menuju "+Prayer.NAMES[nx[0]]+" "+String.format(Locale.US,"%02d:%02d:%02d",jam,menit,detik);
  }
  void startTicker(){
    jamHandler.removeCallbacksAndMessages(null);
    // sejajarkan ke batas detik jam HP supaya angka berubah tepat tiap detik
    long delay=1000-(System.currentTimeMillis()%1000);
    jamHandler.postDelayed(new Runnable(){ public void run(){
      if(pillTv!=null) pillTv.setText(countdownText());
      if(countdownTv!=null){
        String teks=countdownText();
        if(screen.equals("kiblat")){ int[] nx=Prayer.next(MainActivity.this); teks=teks+"  ("+Prayer.fmt(nx[1])+")"; }
        countdownTv.setText(teks);
      }
      if(screen.equals("beranda")) updateJam();
      long d=1000-(System.currentTimeMillis()%1000);
      jamHandler.postDelayed(this,d);
    } },delay);
  }
  void updateJam(){
    if(jamTv==null)return;
    Calendar now=Calendar.getInstance();
    String[] hari={"Ahad","Senin","Selasa","Rabu","Kamis","Jumat","Sabtu"};
    String[] bln={"Januari","Februari","Maret","April","Mei","Juni","Juli","Agustus","September","Oktober","November","Desember"};
    hijriTv.setText(hijriah(now));
    tglTv.setText(hari[now.get(Calendar.DAY_OF_WEEK)-1]+", "+now.get(Calendar.DAY_OF_MONTH)+" "
      +bln[now.get(Calendar.MONTH)]+" "+now.get(Calendar.YEAR));
    jamTv.setText(String.format(Locale.US,"%02d.%02d.%02d",
      now.get(Calendar.HOUR_OF_DAY),now.get(Calendar.MINUTE),now.get(Calendar.SECOND)));
  }
  // ---------- Sholat & Kiblat ----------
  void stopKiblat(){
    if(sensorMgr!=null&&kiblatListener!=null){ try{sensorMgr.unregisterListener(kiblatListener);}catch(Throwable t){} }
    kiblatListener=null;
  }
  void showKiblat(){
    LinearLayout page=col();
    page.addView(header("Sholat & Kiblat",Prayer.cityName(this)+" · Kemenag RI"));
    LinearLayout body=col(); body.setGravity(Gravity.CENTER_HORIZONTAL); pad(body,20,16,20,20);
    int[] t=Prayer.times(this,Calendar.getInstance()); int[] nx=Prayer.next(this);
    LinearLayout jadwal=col(); jadwal.setBackground(round(GREEN,18)); pad(jadwal,18,14,18,14);
    countdownTv=tv(countdownText()+"  ("+Prayer.fmt(nx[1])+")",16,WHITE,true); jadwal.addView(countdownTv);
    StringBuilder sb=new StringBuilder();
    for(int i=0;i<5;i++){ if(i>0)sb.append("  ·  "); sb.append(Prayer.NAMES[i]).append(" ").append(Prayer.fmt(t[i])); }
    jadwal.addView(tv(sb.toString(),12,0xFFD8E8DC,false),lpM(-2,-2,0,6,0,0));
    jadwal.setOnClickListener(v->showJadwal());
    body.addView(jadwal,lpM(-1,-2,0,0,0,18));
    // arah kiblat dari kota terpilih ke Ka'bah 21.4225, 39.8262
    double[] co=Prayer.COORD[Prayer.cityIdx(this)];
    double lat1=Math.toRadians(co[0]), lat2=Math.toRadians(21.4225);
    double dl=Math.toRadians(39.8262-co[1]);
    double y=Math.sin(dl)*Math.cos(lat2);
    double x=Math.cos(lat1)*Math.sin(lat2)-Math.sin(lat1)*Math.cos(lat2)*Math.cos(dl);
    kiblatBearing=(Math.toDegrees(Math.atan2(y,x))+360)%360;
    LinearLayout lingkaran=col(); lingkaran.setGravity(Gravity.CENTER);
    lingkaran.setBackground(roundStroke(WHITE,999,LINE));
    kiblatArrow=tv("\u2B06",64,GREEN,true); kiblatArrow.setGravity(Gravity.CENTER);
    lingkaran.addView(kiblatArrow);
    body.addView(lingkaran,lp(dp(210),dp(210)));
    kiblatInfo=tv("Arah kiblat dari "+Prayer.cityName(this)+": "+Math.round(kiblatBearing)+"° dari utara. Putar HP sampai panah lurus ke atas.",
      14,INK,false);
    kiblatInfo.setGravity(Gravity.CENTER);
    body.addView(kiblatInfo,lpM(-1,-2,0,16,0,0));
    body.addView(tv("Jauhkan HP dari besi dan magnet. Bila kompas tidak bergerak, pakai angka derajat di atas.",
      12,SOFT,false),lpM(-2,-2,0,8,0,0));
    page.addView(scroll(body),lp(-1,0)); ((LinearLayout.LayoutParams)page.getChildAt(1).getLayoutParams()).weight=1;
    setScreen("kiblat",page,true);
    // kompas nyata
    try{
      sensorMgr=(SensorManager)getSystemService(Context.SENSOR_SERVICE);
      Sensor acc=sensorMgr.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
      Sensor mag=sensorMgr.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD);
      if(acc!=null&&mag!=null){
        final float[] grav=new float[3], geom=new float[3]; final boolean[] siap=new boolean[2];
        kiblatListener=new SensorEventListener(){
          public void onSensorChanged(SensorEvent e){
            if(e.sensor.getType()==Sensor.TYPE_ACCELEROMETER){ System.arraycopy(e.values,0,grav,0,3); siap[0]=true; }
            else { System.arraycopy(e.values,0,geom,0,3); siap[1]=true; }
            if(!siap[0]||!siap[1]||kiblatArrow==null)return;
            float[] R=new float[9], I=new float[9];
            if(SensorManager.getRotationMatrix(R,I,grav,geom)){
              float[] o=new float[3]; SensorManager.getOrientation(R,o);
              double heading=(Math.toDegrees(o[0])+360)%360;
              kiblatArrow.setRotation((float)(kiblatBearing-heading));
            }
          }
          public void onAccuracyChanged(Sensor sen,int a){}
        };
        sensorMgr.registerListener(kiblatListener,acc,SensorManager.SENSOR_DELAY_UI);
        sensorMgr.registerListener(kiblatListener,mag,SensorManager.SENSOR_DELAY_UI);
      }
    }catch(Throwable e2){}
  }
  // ---------- Tasbih Digital ----------
  void showTasbih(){
    final String[] dzikir={"Subhanallah","Alhamdulillah","Allahu Akbar","La ilaha illallah","Astaghfirullah","Allahumma shalli ala Muhammad"};
    final int[] targetPilihan={33,99,100,1000};
    LinearLayout page=col();
    page.addView(header("Tasbih Digital","Ketuk lingkaran untuk menghitung"));
    LinearLayout body=col(); body.setGravity(Gravity.CENTER_HORIZONTAL); pad(body,20,16,20,20);
    final TextView nama=tv(dzikir[prefs.getInt("tasbih_dzikir",0)%dzikir.length],20,GREEN,true);
    nama.setGravity(Gravity.CENTER);
    body.addView(nama);
    final TextView hitung=tv(String.valueOf(prefs.getInt("tasbih_hitung",0)),56,INK,true);
    hitung.setGravity(Gravity.CENTER);
    LinearLayout lingkaran=col(); lingkaran.setGravity(Gravity.CENTER);
    lingkaran.setBackground(round(GREEN,999));
    TextView ketuk=tv("KETUK",18,WHITE,true); ketuk.setGravity(Gravity.CENTER);
    lingkaran.addView(ketuk);
    lingkaran.setOnClickListener(v->{
      int n=prefs.getInt("tasbih_hitung",0)+1;
      int target=targetPilihan[prefs.getInt("tasbih_target",0)%targetPilihan.length];
      prefs.edit().putInt("tasbih_hitung",n).apply();
      hitung.setText(String.valueOf(n));
      if(n%target==0){
        try{ Vibrator vib=(Vibrator)getSystemService(Context.VIBRATOR_SERVICE);
          if(vib!=null)vib.vibrate(VibrationEffect.createOneShot(200,VibrationEffect.DEFAULT_AMPLITUDE)); }catch(Throwable t){}
        Toast.makeText(this,"Sampai "+target+". Lanjut atau ganti dzikir.",Toast.LENGTH_SHORT).show();
      }
    });
    body.addView(lingkaran,lpM(dp(200),dp(200),0,14,0,6));
    body.addView(hitung);
    final TextView targetTv=tv("",13,SOFT,false); targetTv.setGravity(Gravity.CENTER);
    Runnable segarkanTarget=()->targetTv.setText("Target "+targetPilihan[prefs.getInt("tasbih_target",0)%targetPilihan.length]+" kali");
    segarkanTarget.run();
    body.addView(targetTv,lpM(-2,-2,0,4,0,14));
    LinearLayout tombol=row();
    TextView ganti=tv("Ganti Dzikir",14,WHITE,true); ganti.setGravity(Gravity.CENTER);
    ganti.setBackground(round(GREEN,14)); pad(ganti,10,13,10,13);
    ganti.setOnClickListener(v->{
      int i=(prefs.getInt("tasbih_dzikir",0)+1)%dzikir.length;
      prefs.edit().putInt("tasbih_dzikir",i).putInt("tasbih_hitung",0).apply();
      nama.setText(dzikir[i]); hitung.setText("0");
    });
    TextView targetBtn=tv("Target",14,GREEN,true); targetBtn.setGravity(Gravity.CENTER);
    targetBtn.setBackground(roundStroke(WHITE,14,LINE)); pad(targetBtn,10,13,10,13);
    targetBtn.setOnClickListener(v->{
      int i=(prefs.getInt("tasbih_target",0)+1)%targetPilihan.length;
      prefs.edit().putInt("tasbih_target",i).apply(); segarkanTarget.run();
    });
    TextView ulang=tv("Ulang dari 0",14,GREEN,true); ulang.setGravity(Gravity.CENTER);
    ulang.setBackground(roundStroke(WHITE,14,LINE)); pad(ulang,10,13,10,13);
    ulang.setOnClickListener(v->{ prefs.edit().putInt("tasbih_hitung",0).apply(); hitung.setText("0"); });
    tombol.addView(ganti,lpM(0,-2,0,0,8,0)); ((LinearLayout.LayoutParams)ganti.getLayoutParams()).weight=1;
    tombol.addView(targetBtn,lpM(0,-2,0,0,8,0)); ((LinearLayout.LayoutParams)targetBtn.getLayoutParams()).weight=1;
    tombol.addView(ulang,lp(0,-2)); ((LinearLayout.LayoutParams)ulang.getLayoutParams()).weight=1;
    body.addView(tombol,lpM(-1,-2,0,0,0,0));
    page.addView(scroll(body),lp(-1,0)); ((LinearLayout.LayoutParams)page.getChildAt(1).getLayoutParams()).weight=1;
    setScreen("tasbih",page,true);
  }
  // ---------- Rutinan Harian ----------
  void showRutinan(){
    String[] items={"Sholat Subuh berjamaah","Wirid pagi","Sholat Dzuhur","Sholat Ashar",
      "Wirid sore","Sholat Maghrib","Baca Yasin atau Al-Kahfi","Sholat Isya",
      "Baca Al-Mulk sebelum tidur","Istighfar dan sholawat"};
    Calendar now=Calendar.getInstance();
    String hariIni=now.get(Calendar.YEAR)+"-"+now.get(Calendar.MONTH)+"-"+now.get(Calendar.DAY_OF_MONTH);
    if(!hariIni.equals(prefs.getString("rutinan_tanggal","")))
      prefs.edit().putString("rutinan_tanggal",hariIni).putString("rutinan_selesai","").apply();
    LinearLayout page=col();
    page.addView(header("Rutinan Harian","Centang yang sudah dikerjakan hari ini"));
    LinearLayout body=col(); pad(body,20,16,20,20);
    final TextView progres=tv("",14,GREEN,true);
    body.addView(progres,lpM(-2,-2,0,0,0,12));
    Runnable segarkan=()->{
      String selesai=prefs.getString("rutinan_selesai","");
      int n=selesai.length()==0?0:selesai.split(",").length;
      progres.setText(n+" dari "+items.length+" selesai hari ini");
    };
    for(int i=0;i<items.length;i++){
      final int idx=i;
      LinearLayout item=row(); item.setBackground(roundStroke(WHITE,16,LINE)); pad(item,16,12,16,12);
      CheckBox cb=new CheckBox(this);
      String selesai=prefs.getString("rutinan_selesai","");
      cb.setChecked((","+selesai+",").contains(","+idx+","));
      cb.setOnCheckedChangeListener((b,checked)->{
        java.util.Set<String> set=new java.util.HashSet<>();
        String cur=prefs.getString("rutinan_selesai","");
        if(cur.length()>0)for(String x:cur.split(","))set.add(x);
        if(checked)set.add(String.valueOf(idx)); else set.remove(String.valueOf(idx));
        prefs.edit().putString("rutinan_selesai",TextUtils.join(",",set)).apply();
        segarkan.run();
      });
      item.addView(cb);
      item.addView(tv(items[i],15,INK,false),lpM(0,-2,8,0,0,0));
      ((LinearLayout.LayoutParams)item.getChildAt(1).getLayoutParams()).weight=1;
      body.addView(item,lpM(-1,-2,0,0,0,8));
    }
    segarkan.run();
    body.addView(tv("Daftar kembali kosong setiap hari. Isinya pengingat umum, sesuaikan dengan rutinan pondok.",
      12,SOFT,false),lpM(-2,-2,0,8,0,0));
    page.addView(scroll(body),lp(-1,0)); ((LinearLayout.LayoutParams)page.getChildAt(1).getLayoutParams()).weight=1;
    setScreen("rutinan",page,true);
  }
  // ---------- Daftar ----------
  void showDaftar(String kat){
    LinearLayout page=col();
    page.addView(header("Daftar Kitab",kat==null?"Semua kategori":katNama(kat)));
    LinearLayout body=col(); pad(body,20,14,20,20);
    HorizontalScrollView hs=new HorizontalScrollView(this); hs.setHorizontalScrollBarEnabled(false);
    LinearLayout chips=row();
    String[] kats={null,"maulid","wirid","surah","ibadah","rerampah","nahwu","matan"};
    for(String k:kats){
      final String kk=k;
      boolean aktif=(k==null&&kat==null)||(k!=null&&k.equals(kat));
      TextView c=tv(k==null?"Semua":katNama(k),12,aktif?WHITE:GREEN,true);
      c.setBackground(round(aktif?GREEN:WHITE,999)); pad(c,14,9,14,9);
      c.setOnClickListener(v->showDaftar(kk));
      chips.addView(c,lpM(-2,-2,0,0,8,0));
    }
    hs.addView(chips); body.addView(hs,lpM(-1,-2,0,0,0,12));
    for(int i=0;i<catalog.length();i++){
      JSONObject k=catalog.optJSONObject(i);
      if(kat!=null&&!k.optString("kategori").equals(kat))continue;
      body.addView(kitabRow(k),lpM(-1,-2,0,0,0,8));
    }
    page.addView(scroll(body),lp(-1,0)); ((LinearLayout.LayoutParams)page.getChildAt(1).getLayoutParams()).weight=1;
    setScreen("daftar",page,true);
  }
  View kitabRow(final JSONObject k){
    LinearLayout item=row(); item.setBackground(roundStroke(WHITE,16,LINE)); pad(item,16,13,16,13);
    int[] w=katWarna(k.optString("kategori"));
    TextView ic=tv(katSimbol(k.optString("kategori")),18,w[1],true); ic.setGravity(Gravity.CENTER);
    ic.setBackground(round(w[0],999));
    item.addView(ic,lp(dp(44),dp(44)));
    LinearLayout tt=col();
    tt.addView(tv(k.optString("judul"),15,INK,true));
    tt.addView(tv(katNama(k.optString("kategori"))+" · "+k.optJSONArray("bab").length()+" bab",12,SOFT,false));
    item.addView(tt,lpM(0,-2,12,0,0,0)); ((LinearLayout.LayoutParams)tt.getLayoutParams()).weight=1;
    item.addView(tv("›",20,SOFT,false));
    item.setOnClickListener(v->showBab(k));
    return item;
  }
  // ---------- Bab ----------
  void showBab(final JSONObject k){
    LinearLayout page=col();
    page.addView(header(k.optString("judul"),katNama(k.optString("kategori"))));
    LinearLayout body=col(); pad(body,20,14,20,20);
    JSONArray bab=k.optJSONArray("bab");
    for(int i=0;i<bab.length();i++){
      final int idx=i; JSONObject b=bab.optJSONObject(i);
      LinearLayout item=row(); item.setBackground(roundStroke(WHITE,14,LINE)); pad(item,16,13,16,13);
      TextView no=tv(String.valueOf(i+1),13,GREEN,true); no.setGravity(Gravity.CENTER);
      no.setBackground(round(0xFFEDF3EC,999));
      item.addView(no,lp(dp(36),dp(36)));
      item.addView(tv(b.optString("judul"),14,INK,false),lpM(0,-2,12,0,0,0));
      ((LinearLayout.LayoutParams)item.getChildAt(1).getLayoutParams()).weight=1;
      item.setOnClickListener(v->openKitab(k.optString("id"),idx));
      body.addView(item,lpM(-1,-2,0,0,0,8));
    }
    page.addView(scroll(body),lp(-1,0)); ((LinearLayout.LayoutParams)page.getChildAt(1).getLayoutParams()).weight=1;
    setScreen("bab",page,true);
  }
  // ---------- Baca per halaman ----------
  List<String[]> loadBabLines(String id,int babIdx){
    JSONObject k=byId.optJSONObject(id); List<String[]> out=new ArrayList<>();
    if(k==null)return out;
    JSONArray bab=k.optJSONArray("bab");
    if(bab==null||babIdx<0||babIdx>=bab.length())return out;
    JSONObject b=bab.optJSONObject(babIdx);
    int mulai=b.optInt("mulai",0);
    int akhir=(babIdx+1<bab.length())?bab.optJSONObject(babIdx+1).optInt("mulai",Integer.MAX_VALUE):Integer.MAX_VALUE;
    if(id.equals("surahpilihan")){
      int[] nums={18,48,36,56,67};
      out=loadSurahWaqafLines(nums[Math.min(babIdx,4)]);
    }else{
      try{
        JSONArray butir=new JSONObject(assetText("kitab/"+k.optString("berkas_konten"))).getJSONArray("butir");
        for(int i=mulai;i<butir.length()&&i<akhir;i++){
          JSONObject it=butir.getJSONObject(i);
          String sub=it.optString("subjudul");
          if(sub.length()>0&&i>mulai)out.add(new String[]{"sub",sub});
          String arab=it.optString("arab").trim();
          if(arab.length()>0)out.add(new String[]{"arab",arab});
          String latin=it.optString("latin").trim();
          if(latin.length()>0)out.add(new String[]{"latin",latin});
          String arti=it.optString("arti").trim();
          if(arti.length()>0)out.add(new String[]{"arti",arti});
        }
      }catch(Exception e){ out.add(new String[]{"arti","Isi kitab tidak dapat dibuka."}); }
    }
    if(out.isEmpty())out.add(new String[]{"arti","Bab ini belum ada isinya."});
    return out;
  }
  List<String[]> loadSurahWaqafLines(int num){
    List<String[]> out=new ArrayList<>();
    try{
      JSONObject d=new JSONObject(assetText("kitab/surah-"+num+".json")).getJSONObject("data");
      JSONArray ay=d.getJSONArray("ayahs");
      out.add(new String[]{"sub",d.optString("name")});
      out.add(new String[]{"basmalah","\u0628\u0650\u0633\u0652\u0645\u0650 \u0671\u0644\u0644\u064e\u0651\u0647\u0650 \u0671\u0644\u0631\u064e\u0651\u062d\u0652\u0645\u064e\u0670\u0646\u0650 \u0671\u0644\u0631\u064e\u0651\u062d\u0650\u064a\u0645\u0650"});
      for(int i=0;i<ay.length();i++){
        JSONObject a=ay.getJSONObject(i);
        String t=a.optString("text").trim();
        if(i==0){
          String[] parts=t.split("\\s+",5);
          if(parts.length==5)t=parts[4];
        }
        out.add(new String[]{"arab",t+" \uFD3F"+arabNum(a.optInt("numberInSurah"))+"\uFD3E"});
      }
    }catch(Exception e){ out.add(new String[]{"arti","Teks surah tidak dapat dibuka."}); }
    return out;
  }
  void simpanHistory(String id,int babIdx){
    prefs.edit().putString("terakhir_id",id).putInt("terakhir_bab",babIdx).apply();
    String hist=prefs.getString("history","");
    String entry=id+"|"+babIdx+"|"+System.currentTimeMillis();
    List<String> hs=new ArrayList<>();
    hs.add(entry);
    for(String h:hist.split(";")){ if(h.length()>0&&!h.startsWith(id+"|")&&hs.size()<20)hs.add(h); }
    prefs.edit().putString("history",TextUtils.join(";",hs)).apply();
  }
  // Muat bab berikutnya di latar lalu tempel ke scroll yang sama,
  // supaya perpindahan bab tidak berhenti memparse JSON di layar.
  void preloadNextBab(String id,int nextIdx,MushafView view){
    JSONObject k=byId.optJSONObject(id); if(k==null)return;
    JSONArray bab=k.optJSONArray("bab");
    if(bab==null||nextIdx>=bab.length()){ view.setLastBab(true); return; }
    if(preloadBabIdx==nextIdx)return;
    preloadBabIdx=nextIdx;
    final String judulBab=bab.optJSONObject(nextIdx).optString("judul");
    final boolean terakhir=(nextIdx+1>=bab.length());
    new Thread(()->{
      List<String[]> lines=loadBabLines(id,nextIdx);
      runOnUiThread(()->{
        if(mushaf!=view)return;
        view.appendBab(judulBab,lines,nextIdx);
        if(terakhir)view.setLastBab(true);
      });
    }).start();
  }
  boolean modeMalamAktif(){
    int m=prefs.getInt("mode_malam",2);
    if(m==1)return true; if(m==0)return false;
    return (getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
      == android.content.res.Configuration.UI_MODE_NIGHT_YES;
  }
  void openKitab(String id,int babIdx){
    JSONObject k=byId.optJSONObject(id); if(k==null)return;
    curKitab=k;
    JSONArray bab=k.optJSONArray("bab");
    if(babIdx<0)babIdx=0; if(babIdx>=bab.length())babIdx=bab.length()-1;
    curBabIdx=babIdx; preloadBabIdx=-1;
    curBabJudul=bab.optJSONObject(babIdx).optString("judul");
    curLines=loadBabLines(id,babIdx);
    simpanHistory(id,babIdx);
    pageIdx=0; pages=null;
    FrameLayout page=new FrameLayout(this); page.setBackgroundColor(0xFF55663F);
    mushaf=new MushafView(this);
    mushaf.setNight(modeMalamAktif());
    mushaf.setRestoreOffset(prefs.getInt("pos_"+id+"_"+babIdx,0));
    mushaf.setData(k.optString("judul"),curBabJudul,curLines,arabFont,sansFont,prefs.getInt("ukuran_arab",24),babIdx);
    mushaf.onPageOffset=(bIdx,off)->prefs.edit().putInt("pos_"+id+"_"+bIdx,off).apply();
    final String kid=id; final MushafView view=mushaf;
    mushaf.onBabEntered=(idx)->{
      curBabIdx=idx;
      JSONArray bb=curKitab.optJSONArray("bab");
      if(bb!=null&&idx>=0&&idx<bb.length())curBabJudul=bb.optJSONObject(idx).optString("judul");
      simpanHistory(kid,idx);
      preloadNextBab(kid,idx+1,view);
    };
    mushaf.onNextBab=()->{
      JSONArray bb=curKitab.optJSONArray("bab");
      if(bb==null||curBabIdx+1>=bb.length())
        Toast.makeText(this,"Sudah bab terakhir.",Toast.LENGTH_SHORT).show();
      else preloadNextBab(kid,curBabIdx+1,view);
    };
    // Area baca bersih tanpa tombol apa pun seperti mushaf;
    // kembali ke daftar bab pakai tombol kembali HP.
    page.addView(mushaf,new FrameLayout.LayoutParams(-1,-1));
    setScreen("baca",page,false);
    preloadNextBab(kid,babIdx+1,view);
  }
  static String arabNum(int n){
    String s=String.valueOf(n); StringBuilder o=new StringBuilder();
    for(char c:s.toCharArray())o.append((char)('٠'+(c-'0')));
    return o.toString();
  }
  // ---------- Jadwal ----------
  void showJadwal(){
    LinearLayout page=col();
    page.addView(header("Jadwal Sholat",Prayer.cityName(this)+" · Kemenag RI"));
    LinearLayout body=col(); pad(body,20,16,20,20);
    int[] t=Prayer.times(this,Calendar.getInstance());
    int[] nx=Prayer.next(this);
    for(int i=0;i<5;i++){
      boolean aktif=(nx[2]==0&&nx[0]==i);
      LinearLayout item=row();
      item.setBackground(roundStroke(aktif?GREEN:WHITE,16,aktif?GREEN:LINE)); pad(item,18,16,18,16);
      item.addView(tv(Prayer.NAMES[i],16,aktif?WHITE:INK,true),lpM(0,-2,0,0,0,0));
      ((LinearLayout.LayoutParams)item.getChildAt(0).getLayoutParams()).weight=1;
      item.addView(tv(Prayer.fmt(t[i]),18,aktif?0xFFF3DFA8:GREEN,true));
      body.addView(item,lpM(-1,-2,0,0,0,10));
    }
    body.addView(tv("Kemenag RI. Subuh 20°, Isya 18°, ihtiyat 3 menit.",12,SOFT,false),lpM(-2,-2,0,8,0,0));
    page.addView(scroll(body),lp(-1,0)); ((LinearLayout.LayoutParams)page.getChildAt(1).getLayoutParams()).weight=1;
    setScreen("jadwal",page,true);
  }
  // ---------- History ----------
  void showHistory(){
    LinearLayout page=col();
    page.addView(header("Riwayat Bacaan","Terakhir dibuka"));
    LinearLayout body=col(); pad(body,20,14,20,20);
    String hist=prefs.getString("history","");
    if(hist.length()==0){
      LinearLayout kosong=col(); kosong.setGravity(Gravity.CENTER_HORIZONTAL);
      kosong.setBackground(roundStroke(WHITE,16,LINE)); pad(kosong,24,28,24,28);
      kosong.addView(tv("\u27F2",30,GREEN,true));
      TextView kt=tv("Belum ada riwayat",16,INK,true); kt.setGravity(Gravity.CENTER);
      kosong.addView(kt,lpM(-1,-2,0,10,0,4));
      TextView kd=tv("Kitab yang dibuka akan muncul di sini.",13,SOFT,false); kd.setGravity(Gravity.CENTER);
      kosong.addView(kd);
      body.addView(kosong,lpM(-1,-2,0,0,0,0));
    }else{
      for(String h:hist.split(";")){
        String[] p=h.split("\\|"); if(p.length<2)continue;
        JSONObject k=byId.optJSONObject(p[0]); if(k==null)continue;
        final int babIdx=Integer.parseInt(p[1]);
        LinearLayout item=row(); item.setBackground(roundStroke(WHITE,16,LINE)); pad(item,16,13,16,13);
        LinearLayout tt=col();
        tt.addView(tv(k.optString("judul"),15,INK,true));
        JSONArray bab=k.optJSONArray("bab");
        tt.addView(tv(babIdx<bab.length()?bab.optJSONObject(babIdx).optString("judul"):"",12,SOFT,false));
        item.addView(tt,lpM(0,-2,0,0,0,0)); ((LinearLayout.LayoutParams)tt.getLayoutParams()).weight=1;
        item.addView(tv("›",20,SOFT,false));
        item.setOnClickListener(v->openKitab(p[0],babIdx));
        body.addView(item,lpM(-1,-2,0,0,0,8));
      }
    }
    page.addView(scroll(body),lp(-1,0)); ((LinearLayout.LayoutParams)page.getChildAt(1).getLayoutParams()).weight=1;
    setScreen("history",page,true);
  }
  // ---------- Cari ----------
  void showCari(){
    LinearLayout page=col();
    page.addView(header("Pencarian","Cari kitab atau bab"));
    LinearLayout body=col(); pad(body,20,14,20,20);
    EditText input=new EditText(this);
    input.setHint("Nama kitab atau bab"); input.setTextSize(15);
    input.setBackground(roundStroke(WHITE,14,LINE)); pad(input,16,12,16,12);
    body.addView(input);
    LinearLayout hasil=col();
    body.addView(hasil,lpM(-1,-2,0,12,0,0));
    Runnable cari=()->{
      hasil.removeAllViews();
      String q=input.getText().toString().toLowerCase().trim();
      for(int i=0;i<catalog.length();i++){
        JSONObject k=catalog.optJSONObject(i);
        boolean cocok=q.length()==0||k.optString("judul").toLowerCase().contains(q)
          ||katNama(k.optString("kategori")).toLowerCase().contains(q);
        if(!cocok){
          JSONArray bab=k.optJSONArray("bab");
          for(int j=0;j<bab.length();j++)
            if(bab.optJSONObject(j).optString("judul").toLowerCase().contains(q)){cocok=true;break;}
        }
        if(cocok)hasil.addView(kitabRow(k),lpM(-1,-2,0,0,0,8));
      }
      if(hasil.getChildCount()==0)hasil.addView(tv("Tidak ditemukan.",14,SOFT,false));
    };
    input.addTextChangedListener(new TextWatcher(){
      public void beforeTextChanged(CharSequence s,int a,int b,int c){}
      public void onTextChanged(CharSequence s,int a,int b,int c){cari.run();}
      public void afterTextChanged(Editable s){}
    });
    cari.run();
    page.addView(scroll(body),lp(-1,0)); ((LinearLayout.LayoutParams)page.getChildAt(1).getLayoutParams()).weight=1;
    setScreen("cari",page,true);
  }
  // ---------- Profil & Tentang ----------
  void showProfil(){
    LinearLayout page=col();
    page.addView(header("Profil Pondok","Pontren Nurul Hidayah"));
    LinearLayout body=col(); body.setGravity(Gravity.CENTER_HORIZONTAL); pad(body,24,24,24,24);
    ImageView logo=new ImageView(this);
    try{ logo.setImageBitmap(BitmapFactory.decodeStream(getAssets().open("logo_pontren.png"))); }catch(Exception e){}
    body.addView(logo,lp(dp(140),dp(140)));
    body.addView(tv("Pondok Pesantren Nurul Hidayah",19,INK,true),lpM(-2,-2,0,16,0,6));
    TextView d=tv("Kitab Santri berisi maulid, wirid, surah pilihan, panduan ibadah, rerampah kampung, dan matan. Semua dibaca tanpa internet.",14,SOFT,false);
    d.setGravity(Gravity.CENTER); body.addView(d);
    LinearLayout card=col(); card.setBackground(roundStroke(WHITE,16,LINE)); pad(card,18,16,18,16);
    card.addView(tv("Media Pondok",15,INK,true));
    card.addView(tv("Tautan menyusul dari guru.",13,SOFT,false),lpM(-2,-2,0,6,0,0));
    body.addView(card,lpM(-1,-2,0,20,0,0));
    page.addView(scroll(body),lp(-1,0)); ((LinearLayout.LayoutParams)page.getChildAt(1).getLayoutParams()).weight=1;
    setScreen("profil",page,true);
  }
  View tentangKartu(String ikon,int ikonBg,int ikonWarna,String judul,String isi){
    LinearLayout card=col(); card.setBackground(roundStroke(WHITE,16,LINE)); pad(card,16,14,16,14);
    LinearLayout kepala=row();
    TextView ic=tv(ikon,17,ikonWarna,true); ic.setGravity(Gravity.CENTER); ic.setBackground(round(ikonBg,999));
    kepala.addView(ic,lp(dp(40),dp(40)));
    kepala.addView(tv(judul,16,GREEN,true),lpM(0,-2,12,0,0,0));
    card.addView(kepala);
    card.addView(tv(isi,14,INK,false),lpM(-1,-2,0,10,0,0));
    LinearLayout wrap=col(); wrap.addView(card,lpM(-1,-2,0,0,0,10));
    return wrap;
  }
  void showTentang(){
    LinearLayout page=col();
    // kepala hijau berornamen, logo cincin emas
    LinearLayout kepala=col(); kepala.setBackgroundColor(GREEN);
    kepala.setGravity(Gravity.CENTER_HORIZONTAL); pad(kepala,20,14,20,18);
    TextView ornamen=tv("\u2726   \u2726   \u2726   \u2726   \u2726",13,0xFF2E7D52,false);
    ornamen.setGravity(Gravity.CENTER);
    kepala.addView(ornamen);
    kepala.addView(tv("Tentang Aplikasi",17,WHITE,true),lpM(-2,-2,0,4,0,10));
    ImageView logo=new ImageView(this);
    try{ logo.setImageBitmap(BitmapFactory.decodeStream(getAssets().open("logo_pontren.png"))); }catch(Exception e){}
    logo.setBackground(roundStroke(WHITE,999,GOLD)); logo.setPadding(dp(6),dp(6),dp(6),dp(6));
    kepala.addView(logo,lp(dp(104),dp(104)));
    kepala.addView(tv("Kitab Santri",24,WHITE,true),lpM(-2,-2,0,10,0,2));
    kepala.addView(tv("Pontren Nurul Hidayah  ·  Versi "+versiApp(),12,0xFFD8E8DC,false));
    page.addView(kepala);
    LinearLayout body=col(); pad(body,20,16,20,20);
    body.addView(tentangKartu("\u25CE",0xFFDDEBE7,GREEN,"Tujuan Aplikasi",
      "Membantu santri dan jamaah membaca kitab harian dari HP: maulid, wirid, surah pilihan, panduan ibadah, dan matan, tanpa perlu internet."));
    body.addView(tentangKartu("\u2750",0xFFF0E4CC,0xFF8A5A12,"Isi Aplikasi",
      catalog.length()+" kitab  ·  7 kategori  ·  5 surah pilihan\nMaulid & Qoshidah, Wirid & Ratib, Surah & Doa, Panduan Ibadah, Rerampah Kampung, Nahwu, dan Matan."));
    body.addView(tentangKartu("\u2630",0xFFDCE6F2,0xFF24507E,"Sumber Naskah",
      "Teks disusun dari naskah kitab digital yang tersedia, lalu disimpan sebagai data di dalam aplikasi. Bacaan dibuka dari HP, bukan dari server."));
    LinearLayout dua=row();
    LinearLayout kiri=col(); kiri.setBackground(roundStroke(WHITE,16,LINE)); pad(kiri,16,14,16,14);
    kiri.addView(tv("Jadwal Sholat",12,SOFT,false));
    kiri.addView(tv("Kemenag RI",16,INK,true),lpM(-2,-2,0,4,0,4));
    kiri.addView(tv("Azan mengikuti jadwal kota",12,SOFT,false));
    dua.addView(kiri,lpM(0,-2,0,0,0,0)); ((LinearLayout.LayoutParams)kiri.getLayoutParams()).weight=1;
    body.addView(dua,lpM(-1,-2,0,0,0,10));
    LinearLayout tashih=col(); tashih.setBackground(roundStroke(0xFFFBF3DC,16,0xFFE3C87A)); pad(tashih,16,14,16,14);
    tashih.addView(tv("\u2713  Catatan Tashih",16,0xFF8A5A12,true));
    tashih.addView(tv("Isi kitab tetap perlu ditashih guru. Bila ada bacaan yang berbeda dengan kitab pegangan pondok, ikuti arahan guru.",
      14,INK,false),lpM(-1,-2,0,8,0,0));
    body.addView(tashih,lpM(-1,-2,0,0,0,18));
    TextView penutup=tv("Dibuat untuk santri dan jamaah",12,SOFT,false); penutup.setGravity(Gravity.CENTER);
    body.addView(penutup);
    TextView nama=tv("Pontren Nurul Hidayah",16,GREEN,true); nama.setGravity(Gravity.CENTER);
    body.addView(nama,lpM(-1,-2,0,4,0,6));
    TextView garis=tv("\u2500\u2500\u2500\u2500\u2500  \u25C6  \u2500\u2500\u2500\u2500\u2500",12,GOLD,false);
    garis.setGravity(Gravity.CENTER);
    body.addView(garis);
    TextView devLabel=tv("Pengembang",12,SOFT,false); devLabel.setGravity(Gravity.CENTER);
    body.addView(devLabel,lpM(-1,-2,0,18,0,2));
    TextView devNama=tv("Muhammad Royyan",16,INK,true); devNama.setGravity(Gravity.CENTER);
    body.addView(devNama);
    page.addView(scroll(body),lp(-1,0)); ((LinearLayout.LayoutParams)page.getChildAt(1).getLayoutParams()).weight=1;
    setScreen("tentang",page,true);
  }
  // ---------- Pengaturan ----------
  void showPengaturan(){
    LinearLayout page=col();
    page.addView(header("Pengaturan","Azan, jadwal, huruf"));
    LinearLayout body=col(); pad(body,20,16,20,20);
    body.addView(toggleRow("Azan otomatis","Azan penuh di awal waktu","azan",true));
    body.addView(toggleRow("Notifikasi","Pengingat awal waktu sholat","notif",true));
    // kota
    LinearLayout kota=row(); kota.setBackground(roundStroke(WHITE,16,LINE)); pad(kota,16,14,16,14);
    LinearLayout tt=col(); tt.addView(tv("Kota",15,INK,true)); tt.addView(tv(Prayer.cityName(this),12,SOFT,false));
    kota.addView(tt,lpM(0,-2,0,0,0,0)); ((LinearLayout.LayoutParams)tt.getLayoutParams()).weight=1;
    kota.addView(tv("Ganti ›",13,GREEN,true));
    kota.setOnClickListener(v->{
      new AlertDialog.Builder(this).setTitle("Pilih kota")
        .setItems(Prayer.CITIES,(d,w)->{ prefs.edit().putInt("kota",w).apply(); Azan.scheduleAll(this); showPengaturan(); })
        .show();
    });
    body.addView(kota,lpM(-1,-2,0,0,0,10));
    // ukuran huruf
    LinearLayout uk=row(); uk.setBackground(roundStroke(WHITE,16,LINE)); pad(uk,16,12,16,12);
    LinearLayout ut=col(); ut.addView(tv("Ukuran huruf Arab",15,INK,true));
    ut.addView(tv(String.valueOf(prefs.getInt("ukuran_arab",24)),12,SOFT,false));
    uk.addView(ut,lpM(0,-2,0,0,0,0)); ((LinearLayout.LayoutParams)ut.getLayoutParams()).weight=1;
    TextView minus=tv("A-",15,GREEN,true); pad(minus,14,10,14,10);
    minus.setOnClickListener(v->{ int s=Math.max(20,prefs.getInt("ukuran_arab",24)-2); prefs.edit().putInt("ukuran_arab",s).apply(); showPengaturan(); });
    TextView plus=tv("A+",17,GREEN,true); pad(plus,14,10,14,10);
    plus.setOnClickListener(v->{ int s=Math.min(36,prefs.getInt("ukuran_arab",24)+2); prefs.edit().putInt("ukuran_arab",s).apply(); showPengaturan(); });
    uk.addView(minus); uk.addView(plus);
    body.addView(uk,lpM(-1,-2,0,0,0,10));
    // mode malam halaman baca
    LinearLayout mm=row(); mm.setBackground(roundStroke(WHITE,16,LINE)); pad(mm,16,14,16,14);
    LinearLayout mt=col(); mt.addView(tv("Mode malam bacaan",15,INK,true));
    String[] modeNama={"Terang","Gelap","Otomatis"};
    mt.addView(tv(modeNama[prefs.getInt("mode_malam",2)],12,SOFT,false));
    mm.addView(mt,lpM(0,-2,0,0,0,0)); ((LinearLayout.LayoutParams)mt.getLayoutParams()).weight=1;
    mm.addView(tv("Ganti ›",13,GREEN,true));
    mm.setOnClickListener(v->{
      new AlertDialog.Builder(this).setTitle("Mode malam bacaan")
        .setItems(modeNama,(d,w)->{ prefs.edit().putInt("mode_malam",w).apply(); showPengaturan(); })
        .show();
    });
    body.addView(mm,lpM(-1,-2,0,0,0,10));
    TextView upd=tv("Periksa pembaruan",15,WHITE,true); upd.setGravity(Gravity.CENTER);
    upd.setBackground(round(GREEN,14)); pad(upd,16,14,16,14);
    upd.setOnClickListener(v->{ Updater.done=false; Updater.check(this); Toast.makeText(this,"Memeriksa pembaruan…",Toast.LENGTH_SHORT).show(); });
    body.addView(upd,lpM(-1,-2,0,6,0,0));
    body.addView(tv("Kitab Santri v"+versiApp()+" · Pontren Nurul Hidayah",12,SOFT,false),lpM(-2,-2,0,16,0,0));
    page.addView(scroll(body),lp(-1,0)); ((LinearLayout.LayoutParams)page.getChildAt(1).getLayoutParams()).weight=1;
    setScreen("pengaturan",page,true);
  }
  View toggleRow(String judul,String sub,String key,boolean def){
    LinearLayout item=row(); item.setBackground(roundStroke(WHITE,16,LINE)); pad(item,16,12,16,12);
    LinearLayout tt=col(); tt.addView(tv(judul,15,INK,true)); tt.addView(tv(sub,12,SOFT,false));
    item.addView(tt,lpM(0,-2,0,0,0,0)); ((LinearLayout.LayoutParams)tt.getLayoutParams()).weight=1;
    Switch sw=new Switch(this); sw.setChecked(prefs.getBoolean(key,def));
    sw.setOnCheckedChangeListener((b,checked)->{ prefs.edit().putBoolean(key,checked).apply(); Azan.scheduleAll(this); });
    item.addView(sw);
    LinearLayout wrap=col(); wrap.addView(item,lpM(-1,-2,0,0,0,10));
    return wrap;
  }
}
