package id.pontrennurulhidayah.kitabsantri;
import android.content.*;
import java.util.*;
// Perhitungan jadwal sholat metode Kemenag RI: Subuh 20 derajat, Isya 18 derajat, ihtiyat +3 menit.
public class Prayer {
  public static final String[] NAMES={"Subuh","Dzuhur","Ashar","Maghrib","Isya"};
  public static final String[] CITIES={"Banjarmasin","Banjarbaru","Martapura","Jakarta","Surabaya","Makassar"};
  static final double[][] COORD={{-3.3186,114.5944,8},{-3.4420,114.8300,8},{-3.4100,114.8500,8},{-6.2088,106.8456,7},{-7.2575,112.7521,7},{-5.1477,119.4327,8}};
  public static SharedPreferences prefs(Context c){return c.getSharedPreferences("kitab",Context.MODE_PRIVATE);}
  public static int cityIdx(Context c){return Math.min(prefs(c).getInt("kota",0),CITIES.length-1);}
  public static String cityName(Context c){return CITIES[cityIdx(c)];}
  static double rad(double d){return d*Math.PI/180;}
  static double deg(double r){return r*180/Math.PI;}
  static double fix360(double a){a%=360;return a<0?a+360:a;}
  static double fix24(double a){a%=24;return a<0?a+24:a;}
  // Mengembalikan menit dari tengah malam untuk 5 waktu pada tanggal cal.
  public static int[] times(Context ctx,Calendar cal){
    double[] co=COORD[cityIdx(ctx)]; double lat=co[0],lng=co[1],tz=co[2];
    int y=cal.get(Calendar.YEAR),m=cal.get(Calendar.MONTH)+1,d=cal.get(Calendar.DAY_OF_MONTH);
    double jd=julian(y,m,d)-lng/(15*24);
    double[] sun=sunPos(jd); double decl=sun[0],eqt=sun[1];
    double noon=fix24(12-eqt);
    double[] ang={20,0,0,0.833,18};
    int[] out=new int[5];
    // Subuh
    out[0]=mins(noon-hourAngle(ang[0],lat,decl),tz,lng);
    out[1]=mins(noon,tz,lng);
    double asrAngle=deg(Math.atan(1/(1+Math.tan(rad(Math.abs(lat-decl))))));
    out[2]=mins(noon+hourAngle(-asrAngle,lat,decl),tz,lng);
    out[3]=mins(noon+hourAngle(ang[3],lat,decl),tz,lng);
    out[4]=mins(noon+hourAngle(ang[4],lat,decl),tz,lng);
    int koreksi=prefs(ctx).getInt("koreksi",0);
    for(int i=0;i<5;i++) out[i]+=3+koreksi; // ihtiyat +3
    out[3]+=1; // Maghrib disesuaikan jadwal Kemenag Banjarmasin
    return out;
  }
  static int mins(double t,double tz,double lng){return (int)Math.round((t+tz-lng/15)*60);}
  static double hourAngle(double angle,double lat,double decl){
    double cosH=(-Math.sin(rad(angle))-Math.sin(rad(lat))*Math.sin(rad(decl)))/(Math.cos(rad(lat))*Math.cos(rad(decl)));
    if(angle<0){ // ashar: angle negatif berarti ketinggian matahari
      cosH=(Math.sin(rad(-angle))-Math.sin(rad(lat))*Math.sin(rad(decl)))/(Math.cos(rad(lat))*Math.cos(rad(decl)));
    }
    cosH=Math.max(-1,Math.min(1,cosH));
    return deg(Math.acos(cosH))/15;
  }
  static double julian(int y,int m,int d){
    if(m<=2){y--;m+=12;}
    int a=y/100,b=2-a+a/4;
    return (int)(365.25*(y+4716))+(int)(30.6001*(m+1))+d+b-1524.5;
  }
  static double[] sunPos(double jd){
    double d=jd-2451545.0;
    double g=fix360(357.529+0.98560028*d);
    double q=fix360(280.459+0.98564736*d);
    double l=fix360(q+1.915*Math.sin(rad(g))+0.020*Math.sin(rad(2*g)));
    double e=23.439-0.00000036*d;
    double ra=deg(Math.atan2(Math.cos(rad(e))*Math.sin(rad(l)),Math.cos(rad(l))))/15;
    ra=fix24(ra);
    double decl=deg(Math.asin(Math.sin(rad(e))*Math.sin(rad(l))));
    double eqt=q/15-ra;
    if(eqt>12)eqt-=24; if(eqt<-12)eqt+=24;
    return new double[]{decl,eqt};
  }
  public static String fmt(int menit){int h=((menit/60)%24+24)%24,m=((menit%60)+60)%60;return String.format(Locale.US,"%02d.%02d",h,m);}
  // Indeks waktu berikutnya hari ini, -1 bila semua lewat. out[0]=indeks,out[1]=menit
  public static int[] next(Context ctx){
    Calendar now=Calendar.getInstance();
    int cur=now.get(Calendar.HOUR_OF_DAY)*60+now.get(Calendar.MINUTE);
    int[] t=times(ctx,now);
    for(int i=0;i<5;i++) if(t[i]>cur) return new int[]{i,t[i],0};
    Calendar besok=(Calendar)now.clone(); besok.add(Calendar.DAY_OF_MONTH,1);
    int[] tb=times(ctx,besok);
    return new int[]{0,tb[0],1};
  }
}
