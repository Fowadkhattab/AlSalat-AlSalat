package com.alsalat.alsalat;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Looper;
import android.os.Handler;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import java.util.Calendar;
import com.batoulapps.adhan.CalculationMethod;
import com.batoulapps.adhan.CalculationParameters;
import com.batoulapps.adhan.Coordinates;
import com.batoulapps.adhan.data.DateComponents;
import com.batoulapps.adhan.Madhab;
import com.batoulapps.adhan.PrayerTimes;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.List;
import java.util.ArrayList;
import java.io.IOException;

public class MainActivity extends Activity {
    private final int green = Color.rgb(20, 91, 61);
    private static final int LOCATION_REQUEST = 41;
    private SharedPreferences prefs;
    private TextView cityLabel, status, nextPrayerLabel, countdownLabel;
    private final Handler timerHandler = new Handler(Looper.getMainLooper());
    private final Runnable countdownTick = new Runnable() { public void run() { updateCountdown(); timerHandler.postDelayed(this, 1000); } };
    private LinearLayout prayerList;
    private int selected = 0;
    private boolean locationAttempted = false;
    private SensorManager sensorManager;
    private SensorEventListener compassListener;
    private TextView compassValue;

    private static class Province {
        String name; double lat, lon;
        Province(String n,double a,double o){name=n;lat=a;lon=o;}
    }
    private final Province[] provinces = {
        new Province("دمشق",33.5138,36.2765),
        new Province("ريف دمشق",33.5,36.3),
        new Province("حلب",36.2021,37.1343),
        new Province("حمص",34.7324,36.7137),
        new Province("حماة",35.1318,36.7515),
        new Province("اللاذقية",35.5317,35.7901),
        new Province("طرطوس",34.8890,35.8866),
        new Province("إدلب",35.9306,36.6339),
        new Province("درعا",32.6189,36.1021),
        new Province("السويداء",32.7089,36.5695),
        new Province("القنيطرة",33.1250,35.8240),
        new Province("دير الزور",35.3359,40.1408),
        new Province("الرقة",35.9528,39.0079),
        new Province("الحسكة",36.5024,40.7477)
    };

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        prefs = getSharedPreferences("prayer_settings", MODE_PRIVATE);
        selected = prefs.getInt("province_index", -1);
        getWindow().setStatusBarColor(green);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(24,28,24,24);
        root.setBackgroundColor(Color.rgb(246,248,241));

        TextView title = text("الصلاة الصلاة",30,green,true);
        root.addView(title);
        root.addView(text("مواقيت الصلاة في سوريا",16,Color.DKGRAY,false));
        cityLabel = text("",18,green,true);
        cityLabel.setPadding(0,24,0,12);
        cityLabel.setOnClickListener(v -> showProvincePicker());
        root.addView(cityLabel);
        status = text("اضغط على اسم المحافظة لتغييره",14,Color.DKGRAY,false);
        root.addView(status);
        LinearLayout nextCard = new LinearLayout(this);
        nextCard.setOrientation(LinearLayout.VERTICAL);
        nextCard.setGravity(Gravity.CENTER);
        nextCard.setPadding(18,18,18,18);
        nextCard.setBackgroundColor(Color.rgb(225,239,229));
        nextPrayerLabel = text("الصلاة القادمة",18,green,true);
        nextPrayerLabel.setGravity(Gravity.CENTER);
        countdownLabel = text("--:--:--",32,green,true);
        countdownLabel.setGravity(Gravity.CENTER);
        nextCard.addView(nextPrayerLabel);
        nextCard.addView(countdownLabel);
        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(-1,-2);
        cardParams.setMargins(0,14,0,14);
        root.addView(nextCard,cardParams);
        prayerList = new LinearLayout(this);
        prayerList.setOrientation(LinearLayout.VERTICAL);
        root.addView(prayerList);
        LinearLayout nav = new LinearLayout(this);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        nav.setGravity(Gravity.CENTER);
        nav.addView(navButton("الإعدادات", v -> showSettings()), new LinearLayout.LayoutParams(0,58,1));
        nav.addView(navButton("القبلة", v -> showQibla()), new LinearLayout.LayoutParams(0,58,1));
        nav.addView(navButton("التقويم", v -> showCalendar()), new LinearLayout.LayoutParams(0,58,1));
        root.addView(nav);
        setContentView(root);

        if (selected >= 0 && selected < provinces.length) {
            renderTimes();
        } else {
            cityLabel.setText("جارٍ تحديد المحافظة…");
            requestLocationOrChoose();
        }
    }



    private void updateCountdown() {
        if (selected < 0 || selected >= provinces.length || countdownLabel == null) return;
        try {
            Province province = provinces[selected];
            Coordinates c = new Coordinates(province.lat, province.lon);
            int method = prefs.getInt("calc_method", 0);
            CalculationMethod cm = method==1 ? CalculationMethod.UMM_AL_QURA : method==2 ? CalculationMethod.EGYPTIAN : method==3 ? CalculationMethod.KARACHI : CalculationMethod.MUSLIM_WORLD_LEAGUE;
            CalculationParameters p = cm.getParameters();
            p.madhab = prefs.getInt("madhab",0)==1 ? Madhab.HANAFI : Madhab.SHAFI;
            Date now = new Date();
            Calendar day = Calendar.getInstance();
            PrayerTimes times = new PrayerTimes(c, DateComponents.from(day.getTime()), p);
            String[] names = {"الفجر","الظهر","العصر","المغرب","العشاء"};
            Date[] values = {times.fajr,times.dhuhr,times.asr,times.maghrib,times.isha};
            Date target = null;
            String targetName = "";
            for (int i=0;i<values.length;i++) if (values[i].after(now)) { target=values[i]; targetName=names[i]; break; }
            if (target == null) {
                day.add(Calendar.DAY_OF_YEAR,1);
                PrayerTimes tomorrow = new PrayerTimes(c, DateComponents.from(day.getTime()), p);
                target = tomorrow.fajr;
                targetName = "الفجر";
            }
            long seconds = Math.max(0,(target.getTime()-now.getTime())/1000);
            long hours=seconds/3600, minutes=(seconds%3600)/60, secs=seconds%60;
            nextPrayerLabel.setText("الصلاة القادمة: "+targetName+" • "+new SimpleDateFormat("hh:mm a",new Locale("ar")).format(target));
            countdownLabel.setText(String.format(Locale.getDefault(),"%02d:%02d:%02d",hours,minutes,secs));
        } catch (Exception ignored) {}
    }

    @Override protected void onResume() {
        super.onResume();
        timerHandler.removeCallbacks(countdownTick);
        timerHandler.post(countdownTick);
    }
    @Override protected void onDestroy() {
        timerHandler.removeCallbacks(countdownTick);
        super.onDestroy();
    }

    private TextView navButton(String label, View.OnClickListener action) {
        TextView b=text(label,15,Color.WHITE,true); b.setGravity(Gravity.CENTER);
        b.setBackgroundColor(green); b.setOnClickListener(action); return b;
    }
    private void showSettings() {
        String[] items={"اختيار المحافظة","طريقة الحساب","مذهب العصر","تفضيل تنبيه الأذان"};
        new AlertDialog.Builder(this).setTitle("الإعدادات").setItems(items,(d,w)->{
            if(w==0) showProvincePicker();
            else if(w==1) chooseCalculation();
            else if(w==2) chooseMadhab();
            else {
                boolean on=prefs.getBoolean("azan_enabled",false);
                prefs.edit().putBoolean("azan_enabled",!on).apply();
                new AlertDialog.Builder(this).setMessage(!on?"تم حفظ تفضيل التنبيه. جدولة الأذان الصوتي بالخلفية لم تكتمل بعد.":"تم إيقاف التفضيل").setPositiveButton("حسناً",null).show();
            }
        }).setNegativeButton("إغلاق",null).show();
    }
    private void chooseCalculation() {
        String[] a={"رابطة العالم الإسلامي","أم القرى","الهيئة المصرية","كراتشي"};
        new AlertDialog.Builder(this).setTitle("طريقة الحساب").setSingleChoiceItems(a,prefs.getInt("calc_method",0),(d,w)->{prefs.edit().putInt("calc_method",w).apply();d.dismiss();renderTimes();}).setNegativeButton("إلغاء",null).show();
    }
    private void chooseMadhab() {
        String[] a={"الشافعي","الحنفي"};
        new AlertDialog.Builder(this).setTitle("مذهب صلاة العصر").setSingleChoiceItems(a,prefs.getInt("madhab",0),(d,w)->{prefs.edit().putInt("madhab",w).apply();d.dismiss();renderTimes();}).setNegativeButton("إلغاء",null).show();
    }
    private void showCalendar() {
        java.text.SimpleDateFormat f=new java.text.SimpleDateFormat("EEEE، d MMMM yyyy",new Locale("ar"));
        android.icu.util.IslamicCalendar h=new android.icu.util.IslamicCalendar();
        String[] months={"محرم","صفر","ربيع الأول","ربيع الآخر","جمادى الأولى","جمادى الآخرة","رجب","شعبان","رمضان","شوال","ذو القعدة","ذو الحجة"};
        String hs=h.get(android.icu.util.Calendar.DAY_OF_MONTH)+" "+months[h.get(android.icu.util.Calendar.MONTH)]+" "+h.get(android.icu.util.Calendar.YEAR)+" هـ";
        new AlertDialog.Builder(this).setTitle("التقويم الهجري والميلادي").setMessage("الميلادي\n"+f.format(new Date())+"\n\nالهجري\n"+hs).setPositiveButton("حسناً",null).show();
    }
    private double qiblaBearing(double lat,double lon) {
        double kl=Math.toRadians(21.4225), pl=Math.toRadians(lat), dl=Math.toRadians(39.8262-lon);
        return (Math.toDegrees(Math.atan2(Math.sin(dl),Math.cos(pl)*Math.tan(kl)-Math.sin(pl)*Math.cos(dl)))+360)%360;
    }
    private void showQibla() {
        if(selected<0 || selected>=provinces.length){showProvincePicker();return;}
        double bearing=qiblaBearing(provinces[selected].lat,provinces[selected].lon);
        compassValue=text(String.format(Locale.getDefault(),"اتجاه القبلة %.0f°",bearing),26,green,true);
        compassValue.setGravity(Gravity.CENTER);
        new AlertDialog.Builder(this).setTitle("اتجاه القبلة").setMessage("الاتجاه محسوب من المحافظة المختارة. البوصلة الحية ومعايرتها تحتاج اختباراً على الجهاز.").setView(compassValue).setPositiveButton("تم",null).show();
    }

    private TextView text(String s,int size,int color,boolean bold) {
        TextView t=new TextView(this); t.setText(s); t.setTextSize(size); t.setTextColor(color);
        t.setGravity(Gravity.RIGHT); t.setPadding(0,8,0,8);
        if(bold)t.setTypeface(null,1); return t;
    }

    private void requestLocationOrChoose() {
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED &&
            checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION},LOCATION_REQUEST);
            return;
        }
        locateProvince();
    }

    private void locateProvince() {
        if(locationAttempted)return;
        locationAttempted=true;
        try {
            LocationManager lm=(LocationManager)getSystemService(Context.LOCATION_SERVICE);
            Location best=null;
            for(String provider:lm.getProviders(true)) {
                Location l=lm.getLastKnownLocation(provider);
                if(l!=null && (best==null || l.getTime()>best.getTime())) best=l;
            }
            if(best!=null) { applyLocation(best); return; }
            String provider=lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)?LocationManager.NETWORK_PROVIDER:LocationManager.GPS_PROVIDER;
            if(checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)!=PackageManager.PERMISSION_GRANTED &&
               checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)!=PackageManager.PERMISSION_GRANTED) { showProvincePicker(); return; }
            lm.requestSingleUpdate(provider,new LocationListener(){
                @Override public void onLocationChanged(Location l){applyLocation(l);}
                @Override public void onProviderDisabled(String p){runOnUiThread(()->showProvincePicker());}
                @Override public void onProviderEnabled(String p){}
                @Override public void onStatusChanged(String p,int s,Bundle b){}
            }, Looper.getMainLooper());
            status.setText("نحدد موقعك لاختيار المحافظة تلقائياً…");
        } catch(Exception e) { showProvincePicker(); }
    }

    private void applyLocation(Location location) {
        int found=-1;
        if(Build.VERSION.SDK_INT>=Build.VERSION_CODES.TIRAMISU ? Geocoder.isPresent() : Geocoder.isPresent()) {
            try {
                Geocoder geocoder=new Geocoder(this, new Locale("ar"));
                List<Address> addresses=geocoder.getFromLocation(location.getLatitude(),location.getLongitude(),1);
                if(addresses!=null && !addresses.isEmpty()) {
                    String area=addresses.get(0).getAdminArea();
                    if(area==null) area=addresses.get(0).getSubAdminArea();
                    found=matchProvince(area);
                }
            } catch(IOException ignored) {}
        }
        // لا نختار أقرب محافظة سورية إذا كان الهاتف خارج سوريا.
        if(found<0) {
            double lat=location.getLatitude(), lon=location.getLongitude();
            boolean insideSyria=lat>=32.0 && lat<=37.5 && lon>=35.5 && lon<=42.5;
            if(insideSyria) found=nearestProvince(lat,lon);
        }
        final int index=found;
        runOnUiThread(()->{
            if(index>=0) {
                selected=index; prefs.edit().putInt("province_index",selected).apply();
                status.setText("تم تحديد المحافظة تلقائياً من موقعك");
                renderTimes();
            } else {
                status.setText("لم نتأكد أنك داخل سوريا؛ اختر محافظتك يدوياً");
                showProvincePicker();
            }
        });
    }

    private int matchProvince(String area) {
        if(area==null)return -1;
        String s=area.toLowerCase(Locale.ROOT);
        String[] keys={"دمشق","ريف دمشق","حلب","حمص","حماة","اللاذقية","طرطوس","إدلب","درعا","السويداء","القنيطرة","دير الزور","الرقة","الحسكة"};
        for(int i=0;i<keys.length;i++) if(s.contains(keys[i])) return i;
        if(s.contains("damascus"))return 0;
        if(s.contains("aleppo"))return 2;
        if(s.contains("homs"))return 3;
        if(s.contains("hama"))return 4;
        if(s.contains("latakia"))return 5;
        if(s.contains("tartus"))return 6;
        if(s.contains("idlib"))return 7;
        if(s.contains("daraa"))return 8;
        if(s.contains("sweida"))return 9;
        if(s.contains("quneitra"))return 10;
        if(s.contains("deir"))return 11;
        if(s.contains("raqqa"))return 12;
        if(s.contains("hasaka"))return 13;
        return -1;
    }

    private int nearestProvince(double lat,double lon) {
        int index=0; double min=Double.MAX_VALUE;
        for(int i=0;i<provinces.length;i++) {
            double d=Math.pow(lat-provinces[i].lat,2)+Math.pow(lon-provinces[i].lon,2);
            if(d<min){min=d;index=i;}
        }
        return index;
    }

    private void showProvincePicker() {
        String[] names=new String[provinces.length];
        for(int i=0;i<provinces.length;i++)names[i]=provinces[i].name;
        new AlertDialog.Builder(this).setTitle("اختر محافظتك")
            .setItems(names,(dialog,which)->{
                selected=which; prefs.edit().putInt("province_index",selected).apply();
                status.setText("تم حفظ المحافظة على هذا الجهاز");
                renderTimes();
            }).setCancelable(false).show();
    }

    private void renderTimes() {
        if(selected<0 || selected>=provinces.length)return;
        Province province=provinces[selected];
        cityLabel.setText(province.name+" • سوريا  ⌄");
        prayerList.removeAllViews();
        try {
            Coordinates c=new Coordinates(province.lat,province.lon);
            int method=prefs.getInt("calc_method",0);
            CalculationMethod cm=method==1?CalculationMethod.UMM_AL_QURA:method==2?CalculationMethod.EGYPTIAN:method==3?CalculationMethod.KARACHI:CalculationMethod.MUSLIM_WORLD_LEAGUE;
            CalculationParameters p=cm.getParameters();
            p.madhab=prefs.getInt("madhab",0)==1?Madhab.HANAFI:Madhab.SHAFI;
            PrayerTimes times=new PrayerTimes(c,DateComponents.from(new Date()),p);
            String[] names={"الفجر","الشروق","الظهر","العصر","المغرب","العشاء"};
            Date[] values={times.fajr,times.sunrise,times.dhuhr,times.asr,times.maghrib,times.isha};
            SimpleDateFormat fmt=new SimpleDateFormat("hh:mm a",new Locale("ar"));
            updateCountdown();
            for(int i=0;i<names.length;i++){
                LinearLayout row=new LinearLayout(this); row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL); row.setPadding(18,12,18,12);
                TextView n=text(names[i],18,green,true); n.setGravity(Gravity.RIGHT);
                row.addView(n,new LinearLayout.LayoutParams(0,-2,1));
                TextView v=text(fmt.format(values[i]),18,Color.DKGRAY,true); v.setGravity(Gravity.LEFT); row.addView(v);
                row.setBackgroundColor(Color.WHITE);
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2); lp.setMargins(0,6,0,6);
                prayerList.addView(row,lp);
            }
        } catch(Exception e) { status.setText("تعذر حساب المواقيت حالياً"); }
    }

    @Override public void onRequestPermissionsResult(int requestCode,String[] permissions,int[] grantResults) {
        super.onRequestPermissionsResult(requestCode,permissions,grantResults);
        if(requestCode==LOCATION_REQUEST) {
            if(grantResults.length>0 && grantResults[0]==PackageManager.PERMISSION_GRANTED) locateProvince();
            else { status.setText("يمكنك اختيار المحافظة يدوياً"); showProvincePicker(); }
        }
    }
}
