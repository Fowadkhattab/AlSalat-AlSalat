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
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.Gravity;
import android.view.View;
import android.widget.ScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import android.media.MediaPlayer;
import android.net.Uri;
import android.content.Intent;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.hardware.GeomagneticField;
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
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.Collections;

public class MainActivity extends Activity {
    private final int green = Color.rgb(20, 91, 61);
    private static final int LOCATION_REQUEST = 41;
    private static final int MOSQUE_LOCATION_REQUEST = 42;
    private static final int QIBLA_LOCATION_REQUEST = 43;
    private SharedPreferences prefs;
    private TextView cityLabel, status, nextPrayerLabel, countdownLabel, dateLabel;
    private QiblaCompassView qiblaCompass;
    private SensorManager sensorManager;
    private SensorEventListener compassListener;
    private float deviceAzimuth=0f;
    private double activeQiblaBearing=0;
    private double currentLat=0,currentLon=0;
    private final Handler timerHandler = new Handler(Looper.getMainLooper());
    private final Runnable countdownTick = new Runnable() { public void run() { updateCountdown(); timerHandler.postDelayed(this, 1000); } };
    private LinearLayout prayerList;
    private int selected = 0;
    private boolean locationAttempted = false;
    private TextView compassValue;
    private MediaPlayer adhanPlayer;
    private static final int ADHAN_PICK_REQUEST = 51;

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
        root.setBackgroundResource(R.drawable.home_background);

        TextView title = text("الصلاة الصلاة",30,green,true);
        root.addView(title);
        root.addView(text("مواقيت الصلاة في سوريا",16,Color.DKGRAY,false));
        dateLabel=text("",15,green,true); root.addView(dateLabel); updateHomeDate();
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
        nav.setOrientation(LinearLayout.VERTICAL);
        nav.setGravity(Gravity.CENTER);
        addHomeButton(nav,"الإعدادات",v->showSettings());
        addHomeButton(nav,"اتجاه القبلة",v->showQibla());
        addHomeButton(nav,"التقويم الشهري",v->showCalendar());
        addHomeButton(nav,"المساجد والجوامع القريبة",v->findNearbyMosques());
        root.addView(nav);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setSmoothScrollingEnabled(true);
        scroll.addView(root, new ScrollView.LayoutParams(-1, -2));
        setContentView(scroll);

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
        updateHomeDate();
        timerHandler.removeCallbacks(countdownTick);
        timerHandler.post(countdownTick);
    }
    @Override protected void onDestroy() {
        timerHandler.removeCallbacks(countdownTick);
        if(adhanPlayer!=null){adhanPlayer.release();adhanPlayer=null;}
        super.onDestroy();
    }

    private void addHomeButton(LinearLayout parent,String label,View.OnClickListener action) {
        TextView button=navButton(label,action);
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-1,66);
        params.setMargins(0,7,0,7);
        parent.addView(button,params);
    }

    private TextView navButton(String label, View.OnClickListener action) {
        TextView b=text(label,18,Color.WHITE,true); b.setTextSize(15); b.setGravity(Gravity.CENTER);
        b.setIncludeFontPadding(false); b.setLineSpacing(0f,1f); b.setPadding(12,6,12,6);
        b.setMinHeight(60); b.setBackgroundColor(green); b.setOnClickListener(action); return b;
    }
    private void showSettings() {
        String[] items={"اختيار المحافظة","طريقة الحساب","مذهب العصر","تفضيل تنبيه الأذان","اختيار المؤذن"};
        new AlertDialog.Builder(this).setTitle("الإعدادات").setItems(items,(d,w)->{
            if(w==0) showProvincePicker();
            else if(w==1) chooseCalculation();
            else if(w==2) chooseMadhab();
            else if(w==4) showMuezzinPicker();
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

    private void showMuezzinPicker() {
        final String[] ids={"hussein_sobhdel","saeed_hatamzadeh","adam_synagda","andrewler","jarih","aishatu98","istanbul_adhan","shalqar_adhan"};
        final String[] names={
            "الشيخ حسين صبحدل — سوريا",
            "سعيد حاتم‌زاده ورمزيار — تسجيل بصوته",
            "مؤذّن غير مذكور الاسم — تسجيل Adam-synagda",
            "مؤذّن غير مذكور الاسم — تسجيل Andrewler",
            "مؤذّن غير مذكور الاسم — تسجيل Jarih",
            "مؤذّن غير مذكور الاسم — تسجيل Aishatu98",
            "مؤذّن غير مذكور الاسم — أذان من إسطنبول",
            "مؤذّن غير مذكور الاسم — مسجد شالقار"
        };
        String saved=prefs.getString("adhan_voice","hussein_sobhdel");
        int checked=0;
        for(int i=0;i<ids.length;i++) if(ids[i].equals(saved)) checked=i;
        final int[] active={checked};
        new AlertDialog.Builder(this).setTitle("اختيار المؤذّن")
            .setMessage("اختر الصوت ثم اضغط معاينة. التسجيلات المضمّنة تعمل دون إنترنت. عند عدم توثيق اسم المؤذّن نوضح ذلك ولا ننسب الصوت لشخص آخر.")
            .setSingleChoiceItems(names,checked,(dialog,which)->{
                active[0]=which;
                prefs.edit().putString("adhan_voice",ids[which]).putString("adhan_name",names[which]).remove("adhan_uri").apply();
                Toast.makeText(this,"تم اختيار: "+names[which],Toast.LENGTH_SHORT).show();
            })
            .setPositiveButton("معاينة الصوت",(dialog,which)->playBundledAdhan(ids[active[0]],names[active[0]]))
            .setNeutralButton("اختيار ملف من الهاتف",(dialog,which)->{
                Intent pick=new Intent(Intent.ACTION_OPEN_DOCUMENT);
                pick.addCategory(Intent.CATEGORY_OPENABLE);
                pick.setType("audio/*");
                pick.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
                startActivityForResult(pick,ADHAN_PICK_REQUEST);
            })
            .setNegativeButton("إغلاق",null).show();
    }

    private void playSelectedAdhan() {
        String voice=prefs.getString("adhan_voice","hussein_sobhdel");
        String name=prefs.getString("adhan_name","الشيخ حسين صبحدل — سوريا");
        if("custom".equals(voice)) {
            try {
                if(adhanPlayer!=null){adhanPlayer.release();adhanPlayer=null;}
                String selectedUri=prefs.getString("adhan_uri","");
                if(selectedUri.isEmpty()){Toast.makeText(this,"اختر ملف أذان أولاً",Toast.LENGTH_SHORT).show();return;}
                adhanPlayer=new MediaPlayer();
                adhanPlayer.setDataSource(this,Uri.parse(selectedUri));
                adhanPlayer.setOnPreparedListener(player->player.start());
                adhanPlayer.setOnCompletionListener(player->{player.release();if(adhanPlayer==player)adhanPlayer=null;});
                adhanPlayer.prepareAsync();
            } catch(Exception e){Toast.makeText(this,"تعذر تشغيل ملف الأذان",Toast.LENGTH_LONG).show();}
        } else playBundledAdhan(voice,name);
    }

    private void playBundledAdhan(String voice,String name) {
        try {
            if(adhanPlayer!=null){adhanPlayer.release();adhanPlayer=null;}
            int resource=getResources().getIdentifier(voice,"raw",getPackageName());
            if(resource==0){Toast.makeText(this,"التسجيل غير موجود في هذا الإصدار. تحقق من نجاح البناء.",Toast.LENGTH_LONG).show();return;}
            adhanPlayer=MediaPlayer.create(this,resource);
            if(adhanPlayer==null)throw new IllegalStateException("MediaPlayer unavailable");
            adhanPlayer.setOnCompletionListener(player->{player.release();if(adhanPlayer==player)adhanPlayer=null;});
            adhanPlayer.setOnErrorListener((player,what,extra)->{player.release();if(adhanPlayer==player)adhanPlayer=null;Toast.makeText(this,"تعذر تشغيل الأذان",Toast.LENGTH_LONG).show();return true;});
            adhanPlayer.start();
            Toast.makeText(this,"يعمل الآن: "+name,Toast.LENGTH_LONG).show();
        } catch(Exception e) {
            if(adhanPlayer!=null){adhanPlayer.release();adhanPlayer=null;}
            Toast.makeText(this,"تعذر تشغيل صوت الأذان",Toast.LENGTH_LONG).show();
        }
    }

    @Override protected void onActivityResult(int requestCode,int resultCode,Intent data) {
        super.onActivityResult(requestCode,resultCode,data);
        if(requestCode==ADHAN_PICK_REQUEST && resultCode==RESULT_OK && data!=null && data.getData()!=null) {
            Uri uri=data.getData();
            try {
                getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);
                prefs.edit().putString("adhan_voice","custom").putString("adhan_uri",uri.toString()).putString("adhan_name","ملف صوت اختاره المستخدم").apply();
                Toast.makeText(this,"تم حفظ ملف الأذان المختار.",Toast.LENGTH_LONG).show();
                playSelectedAdhan();
            } catch(Exception e) {
                Toast.makeText(this,"تعذر حفظ ملف الصوت المختار",Toast.LENGTH_LONG).show();
            }
        }
    }

    private void updateHomeDate() {
        if(dateLabel==null)return;
        String value="الميلادي: "+new SimpleDateFormat("EEEE، d MMMM yyyy",new Locale("ar")).format(new Date());
        if(Build.VERSION.SDK_INT>=Build.VERSION_CODES.N) {
            android.icu.util.IslamicCalendar h=new android.icu.util.IslamicCalendar();
            h.setTimeInMillis(System.currentTimeMillis());
            String[] m={"محرم","صفر","ربيع الأول","ربيع الآخر","جمادى الأولى","جمادى الآخرة","رجب","شعبان","رمضان","شوال","ذو القعدة","ذو الحجة"};
            value+="\nالهجري: "+h.get(android.icu.util.Calendar.DAY_OF_MONTH)+" "+m[h.get(android.icu.util.Calendar.MONTH)]+" "+h.get(android.icu.util.Calendar.YEAR)+" هـ";
        } else value+="\nالتقويم الهجري يتطلب Android 7 أو أحدث";
        dateLabel.setText(value);
    }

    private boolean hijriCalendarMode=false;
    private android.icu.util.Calendar displayedMonth;
    private void showCalendar() {
        if(Build.VERSION.SDK_INT<Build.VERSION_CODES.N) {
            new AlertDialog.Builder(this).setMessage("التقويم الشهري الهجري يحتاج Android 7 أو أحدث.").setPositiveButton("حسناً",null).show(); return;
        }
        hijriCalendarMode=false;
        displayedMonth=new android.icu.util.GregorianCalendar();
        displayedMonth.setTimeInMillis(System.currentTimeMillis());
        LinearLayout panel=new LinearLayout(this); panel.setOrientation(LinearLayout.VERTICAL); panel.setPadding(12,8,12,8);
        panel.setBackgroundColor(Color.rgb(244,248,243));
        TextView heading=text("",18,green,true); heading.setGravity(Gravity.CENTER);
        heading.setBackgroundColor(Color.rgb(226,237,226));
        LinearLayout controls=new LinearLayout(this); controls.setGravity(Gravity.CENTER);
        TextView prev=navButton("‹",v->{displayedMonth.add(android.icu.util.Calendar.MONTH,-1);drawMonth(panel,heading);});
        TextView toggle=navButton("هجري / ميلادي",v->{hijriCalendarMode=!hijriCalendarMode;displayedMonth=hijriCalendarMode?new android.icu.util.IslamicCalendar():new android.icu.util.GregorianCalendar();displayedMonth.setTimeInMillis(System.currentTimeMillis());drawMonth(panel,heading);});
        TextView next=navButton("›",v->{displayedMonth.add(android.icu.util.Calendar.MONTH,1);drawMonth(panel,heading);});
        controls.addView(prev,new LinearLayout.LayoutParams(0,58,1));
        controls.addView(toggle,new LinearLayout.LayoutParams(0,58,2));
        controls.addView(next,new LinearLayout.LayoutParams(0,58,1));
        panel.addView(controls); panel.addView(heading); drawMonth(panel,heading);
        new AlertDialog.Builder(this).setTitle("التقويم الشهري").setView(panel).setPositiveButton("إغلاق",null).show();
    }
    private void drawMonth(LinearLayout panel,TextView heading) {
        if(panel.getChildCount()>2)panel.removeViews(2,panel.getChildCount()-2);
        String[] hm={"محرم","صفر","ربيع الأول","ربيع الآخر","جمادى الأولى","جمادى الآخرة","رجب","شعبان","رمضان","شوال","ذو القعدة","ذو الحجة"};
        String name=hijriCalendarMode?hm[displayedMonth.get(android.icu.util.Calendar.MONTH)]:new SimpleDateFormat("MMMM",new Locale("ar")).format(displayedMonth.getTime());
        heading.setText(name+" "+displayedMonth.get(android.icu.util.Calendar.YEAR)+(hijriCalendarMode?" هـ":" م"));
        String[] week={"س","ح","ن","ث","ر","خ","ج"};
        LinearLayout labels=new LinearLayout(this);
        for(String w:week){TextView t=text(w,15,green,true);t.setGravity(Gravity.CENTER);t.setIncludeFontPadding(false);t.setPadding(0,2,0,2);labels.addView(t,new LinearLayout.LayoutParams(0,42,1));}
        panel.addView(labels);
        android.icu.util.Calendar first=(android.icu.util.Calendar)displayedMonth.clone(); first.set(android.icu.util.Calendar.DAY_OF_MONTH,1);
        int offset=(first.get(android.icu.util.Calendar.DAY_OF_WEEK)+5)%7;
        int days=first.getActualMaximum(android.icu.util.Calendar.DAY_OF_MONTH), n=0;
        LinearLayout grid=new LinearLayout(this);grid.setOrientation(LinearLayout.VERTICAL);
        for(int r=0;r<6;r++){
            LinearLayout row=new LinearLayout(this);
            for(int c=0;c<7;c++){
                int d=n-offset+1;TextView cell=text(d>0&&d<=days?String.valueOf(d):"",17,Color.rgb(35,45,38),true);cell.setGravity(Gravity.CENTER);
                cell.setTextSize(17);cell.setIncludeFontPadding(false);cell.setLineSpacing(0f,1f);cell.setPadding(0,0,0,0);
                cell.setMinHeight(50);cell.setBackgroundColor(Color.rgb(255,255,255));
                cell.setElevation(1f);
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,52,1);lp.setMargins(2,2,2,2);row.addView(cell,lp);n++;
            }
            grid.addView(row);
        }
        panel.addView(grid);
        TextView note=text(hijriCalendarMode?"التاريخ الهجري":"التاريخ الميلادي",12,Color.GRAY,false);note.setGravity(Gravity.CENTER);panel.addView(note);
    }

    private double qiblaBearing(double lat,double lon) {
        double kl=Math.toRadians(21.4225), pl=Math.toRadians(lat), dl=Math.toRadians(39.8262-lon);
        return (Math.toDegrees(Math.atan2(Math.sin(dl),Math.cos(pl)*Math.tan(kl)-Math.sin(pl)*Math.cos(dl)))+360)%360;
    }


    private void showQibla() {
        if(checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)!=PackageManager.PERMISSION_GRANTED &&
           checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)!=PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION},QIBLA_LOCATION_REQUEST);
            return;
        }
        Location loc=getBestLocation();
        if(loc!=null) showQiblaAt(loc.getLatitude(),loc.getLongitude());
        else requestFreshLocation(location->showQiblaAt(location.getLatitude(),location.getLongitude()));
    }
    private void showQiblaAt(double latitude,double longitude) {
        currentLat=latitude; currentLon=longitude;
        activeQiblaBearing=qiblaBearing(latitude,longitude);
        LinearLayout panel=new LinearLayout(this); panel.setOrientation(LinearLayout.VERTICAL); panel.setGravity(Gravity.CENTER);
        qiblaCompass=new QiblaCompassView(this);
        panel.addView(qiblaCompass,new LinearLayout.LayoutParams(-1,340));
        TextView info=text("اتجاه الكعبة المشرفة • "+Math.round(activeQiblaBearing)+"° من الشمال",18,green,true);
        info.setGravity(Gravity.CENTER); panel.addView(info);
        TextView tip=text("الرمز الأسود هو موقع الكعبة على البوصلة. وجّه رأس الهاتف حتى يستقر السهم الأحمر باتجاهها. أمسك الهاتف أفقياً وعاير البوصلة بعيداً عن المعادن.",14,Color.DKGRAY,false);
        tip.setGravity(Gravity.CENTER); panel.addView(tip);
        AlertDialog compassDialog=new AlertDialog.Builder(this).setTitle("بوصلة اتجاه الكعبة").setView(panel).setPositiveButton("تم",null).create();
        compassDialog.setOnDismissListener(dialog->{ if(sensorManager!=null && compassListener!=null){sensorManager.unregisterListener(compassListener);compassListener=null;} qiblaCompass=null; });
        compassDialog.show();
        sensorManager=(SensorManager)getSystemService(Context.SENSOR_SERVICE);
        Sensor sensor=sensorManager==null?null:sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
        if(sensor==null) { info.setText("لا يحتوي الجهاز على حساس بوصلة. الاتجاه المحسوب: "+Math.round(activeQiblaBearing)+"°"); return; }
        compassListener=new SensorEventListener(){
            public void onSensorChanged(SensorEvent e){
                float[] matrix=new float[9],orientation=new float[3];
                SensorManager.getRotationMatrixFromVector(matrix,e.values);
                SensorManager.getOrientation(matrix,orientation);
                deviceAzimuth=(float)Math.toDegrees(orientation[0])+new GeomagneticField((float)currentLat,(float)currentLon,0,System.currentTimeMillis()).getDeclination();
                if(qiblaCompass!=null) qiblaCompass.invalidate();
            }
            public void onAccuracyChanged(Sensor sensor,int accuracy){
                if(accuracy==SensorManager.SENSOR_STATUS_UNRELIABLE) info.setText("دقة البوصلة منخفضة؛ حرّك الهاتف بشكل رقم 8 للمعايرة.");
            }
        };
        sensorManager.registerListener(compassListener,sensor,SensorManager.SENSOR_DELAY_GAME);
    }

    private class QiblaCompassView extends View {
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        QiblaCompassView(Context c){super(c);}
        protected void onDraw(Canvas canvas){
            super.onDraw(canvas);float x=getWidth()/2f,y=getHeight()/2f,r=Math.min(getWidth(),getHeight())*.38f;
            p.setColor(green);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(4);canvas.drawCircle(x,y,r,p);
            for(int i=0;i<36;i++){canvas.save();canvas.rotate(i*10,x,y);canvas.drawLine(x,y-r,x,y-r+(i%3==0?17:8),p);canvas.restore();}
            p.setStyle(Paint.Style.FILL);p.setTextAlign(Paint.Align.CENTER);p.setTextSize(22);p.setColor(Color.DKGRAY);
            canvas.drawText("ش",x,y-r-10,p);canvas.drawText("ج",x,y+r+27,p);canvas.drawText("غ",x-r-20,y+8,p);canvas.drawText("ق",x+r+20,y+8,p);
            float qiblaOnScreen=(float)activeQiblaBearing-deviceAzimuth;
            canvas.save();canvas.rotate(qiblaOnScreen,x,y);
            Path arrow=new Path();arrow.moveTo(x,y-r*.78f);arrow.lineTo(x-r*.14f,y+r*.18f);arrow.lineTo(x,y+r*.08f);arrow.lineTo(x+r*.14f,y+r*.18f);arrow.close();
            p.setColor(Color.rgb(198,54,54));canvas.drawPath(arrow,p);
            p.setColor(green);canvas.drawCircle(x,y,8,p);canvas.restore();
            // The Kaaba marker is positioned on the compass rim at the Qibla bearing,
            // independently of the arrow, and remains upright.
            // علامة الكعبة ثابتة على تدريج الشمال بحسب زاوية القبلة الحقيقية، ولا تتبع دوران الهاتف.
            double markerAngle=Math.toRadians(activeQiblaBearing-deviceAzimuth);
            float kaabaX=x+(float)Math.sin(markerAngle)*r*.88f;
            float kaabaY=y-(float)Math.cos(markerAngle)*r*.88f;
            p.setColor(Color.WHITE);p.setStyle(Paint.Style.FILL);canvas.drawCircle(kaabaX,kaabaY,18,p);
            drawKaaba(canvas,kaabaX,kaabaY,23);
        }
        private void drawKaaba(Canvas canvas,float cx,float cy,float size) {
            float half=size*.5f, top=cy-half*.72f, bottom=cy+half*.72f;
            p.setStyle(Paint.Style.FILL);p.setColor(Color.rgb(28,28,28));
            canvas.drawRect(cx-half,top,cx+half,bottom,p);
            Path roof=new Path();roof.moveTo(cx-half,top);roof.lineTo(cx,top-half*.35f);roof.lineTo(cx+half,top);roof.close();
            p.setColor(Color.rgb(48,48,48));canvas.drawPath(roof,p);
            p.setColor(Color.rgb(218,180,76));canvas.drawRect(cx-half,bottom-size*.28f,cx+half,bottom-size*.13f,p);
            p.setColor(Color.rgb(248,225,155));canvas.drawRect(cx-half,bottom-size*.28f,cx+half,bottom-size*.22f,p);
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.2f);p.setColor(Color.WHITE);
            canvas.drawRect(cx-half,top,cx+half,bottom,p);p.setStyle(Paint.Style.FILL);
        }
    }
    @Override protected void onPause(){
        if(sensorManager!=null&&compassListener!=null)sensorManager.unregisterListener(compassListener);
        super.onPause();
    }

    private TextView text(String s,int size,int color,boolean bold) {
        TextView t=new TextView(this); t.setText(s); t.setTextSize(Math.max(size,16)); t.setTextColor(color==Color.GRAY?Color.DKGRAY:color); t.setIncludeFontPadding(true);
        t.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        t.setPadding(0,10,0,10);
        t.setIncludeFontPadding(true);
        t.setLineSpacing(5f,1.08f);
        t.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_HIGH_QUALITY);
        t.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NONE);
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


    private interface LocationReady { void onReady(Location location); }
    private Location getBestLocation() {
        try {
            LocationManager lm=(LocationManager)getSystemService(Context.LOCATION_SERVICE);
            Location best=null;
            for(String provider:lm.getProviders(true)) { Location l=lm.getLastKnownLocation(provider); if(l!=null&&(best==null||l.getTime()>best.getTime())) best=l; }
            return best;
        } catch(Exception e) { return null; }
    }
    private void requestFreshLocation(LocationReady callback) {
        try {
            LocationManager lm=(LocationManager)getSystemService(Context.LOCATION_SERVICE);
            String provider=lm.isProviderEnabled(LocationManager.GPS_PROVIDER)?LocationManager.GPS_PROVIDER:LocationManager.NETWORK_PROVIDER;
            lm.requestSingleUpdate(provider,new LocationListener(){
                public void onLocationChanged(Location location){callback.onReady(location);}
                public void onProviderDisabled(String p){runOnUiThread(()->Toast.makeText(MainActivity.this,"فعّل خدمة الموقع وحاول مجدداً",Toast.LENGTH_LONG).show());}
                public void onProviderEnabled(String p){}
                public void onStatusChanged(String p,int st,Bundle b){}
            },Looper.getMainLooper());
            Toast.makeText(this,"جارٍ تحديد موقعك…",Toast.LENGTH_SHORT).show();
        } catch(Exception e) { Toast.makeText(this,"تعذر تحديد الموقع. تحقق من تفعيل GPS.",Toast.LENGTH_LONG).show(); }
    }
    private void findNearbyMosques() {
        if(checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)!=PackageManager.PERMISSION_GRANTED &&
           checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)!=PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION},MOSQUE_LOCATION_REQUEST); return;
        }
        Location loc=getBestLocation();
        if(loc!=null && System.currentTimeMillis()-loc.getTime()<120000) searchMosquesAt(loc);
        else requestFreshLocation(location->searchMosquesAt(location));
    }
    private void searchMosquesAt(Location location) {
        final double lat=location.getLatitude(), lon=location.getLongitude();
        currentLat=lat; currentLon=lon;
        Toast.makeText(this,"نبحث عن المساجد القريبة…",Toast.LENGTH_SHORT).show();
        new Thread(()->{
            HttpURLConnection connection=null;
            try {
                String q="[out:json][timeout:20];(node[\"amenity\"=\"place_of_worship\"][\"religion\"=\"muslim\"](around:15000,"+lat+","+lon+");way[\"amenity\"=\"place_of_worship\"][\"religion\"=\"muslim\"](around:15000,"+lat+","+lon+");relation[\"amenity\"=\"place_of_worship\"][\"religion\"=\"muslim\"](around:15000,"+lat+","+lon+");node[\"building\"=\"mosque\"](around:15000,"+lat+","+lon+");way[\"building\"=\"mosque\"](around:15000,"+lat+","+lon+");relation[\"building\"=\"mosque\"](around:15000,"+lat+","+lon+");node[\"name\"~\"mosque|masjid|مسجد|جامع|cami\",i](around:15000,"+lat+","+lon+");way[\"name\"~\"mosque|masjid|مسجد|جامع|cami\",i](around:15000,"+lat+","+lon+"););out center tags;";
                String[] endpoints={"https://overpass-api.de/api/interpreter","https://overpass.kumi.systems/api/interpreter","https://overpass.private.coffee/api/interpreter"};
                String response=null;
                for(String endpoint:endpoints) {
                    try {
                        URL url=new URL(endpoint);
                        connection=(HttpURLConnection)url.openConnection();
                        connection.setRequestMethod("POST");
                        connection.setConnectTimeout(10000);
                        connection.setReadTimeout(18000);
                        connection.setDoOutput(true);
                        connection.setRequestProperty("Content-Type","application/x-www-form-urlencoded; charset=UTF-8");
                        connection.setRequestProperty("User-Agent","AlSalat-AlSalat/1.1 (Android)");
                        byte[] body=("data="+URLEncoder.encode(q,"UTF-8")).getBytes("UTF-8");
                        connection.getOutputStream().write(body);
                        int code=connection.getResponseCode();
                        if(code==200) {
                            StringBuilder json=new StringBuilder();
                            java.io.BufferedReader reader=new java.io.BufferedReader(new java.io.InputStreamReader(connection.getInputStream(),"UTF-8"));
                            String line; while((line=reader.readLine())!=null) json.append(line);
                            response=json.toString();
                            break;
                        }
                    } catch(Exception ignored) {
                    } finally {
                        if(connection!=null) { connection.disconnect(); connection=null; }
                    }
                }
                if(response==null) throw new IOException("All map services unavailable");
                JSONArray elements=new JSONObject(response).optJSONArray("elements");
                ArrayList<JSONObject> found=new ArrayList<>();
                if(elements!=null) for(int i=0;i<elements.length();i++) {
                    JSONObject e=elements.getJSONObject(i), tags=e.optJSONObject("tags"); if(tags==null) continue;
                    String religion=tags.optString("religion","");
                    String building=tags.optString("building","");
                    String amenity=tags.optString("amenity","");
                    String rawName=tags.optString("name",tags.optString("name:ar",tags.optString("name:en","")));
                    String lowerName=rawName.toLowerCase(Locale.ROOT);
                    boolean likelyMosque="muslim".equalsIgnoreCase(religion)
                        || "mosque".equalsIgnoreCase(building)
                        || ("place_of_worship".equalsIgnoreCase(amenity) && ("muslim".equalsIgnoreCase(religion) || lowerName.contains("مسجد") || lowerName.contains("جامع") || lowerName.contains("mosque") || lowerName.contains("masjid") || lowerName.contains("cami")))
                        || lowerName.contains("مسجد") || lowerName.contains("جامع") || lowerName.contains("mosque") || lowerName.contains("masjid") || lowerName.contains("cami");
                    if(!likelyMosque) continue;
                    JSONObject center=e.optJSONObject("center");
                    double ml=e.has("lat")?e.optDouble("lat"):center==null?Double.NaN:center.optDouble("lat");
                    double mn=e.has("lon")?e.optDouble("lon"):center==null?Double.NaN:center.optDouble("lon");
                    if(Double.isNaN(ml)||Double.isNaN(mn)) continue;
                    e.put("_lat",ml); e.put("_lon",mn);
                    String display=tags.optString("name:ar",tags.optString("name",tags.optString("name:en","مسجد أو جامع")));
                    e.put("_displayName",display);
                    float[] distance=new float[1]; Location.distanceBetween(lat,lon,ml,mn,distance);
                    e.put("_distance",distance[0]); found.add(e);
                }
                Collections.sort(found,(x,y)->Double.compare(x.optDouble("_distance"),y.optDouble("_distance")));
                ArrayList<JSONObject> nearest=new ArrayList<>(found.subList(0,Math.min(40,found.size())));
                runOnUiThread(()->showMosqueResults(nearest));
            } catch(Exception e) {
                runOnUiThread(()->new AlertDialog.Builder(this).setTitle("تعذر تحميل المساجد")
                    .setMessage("لم تستجب خدمات الخرائط الآن. تحقق من الإنترنت والموقع، ثم أعد المحاولة. وسّعنا البحث إلى 15 كم وجربنا أكثر من خادم.")
                    .setPositiveButton("حسناً",null).show());
            } finally { if(connection!=null) connection.disconnect(); }
        }).start();
    }
    private void showMosqueResults(ArrayList<JSONObject> mosques) {
        if(mosques.isEmpty()) { new AlertDialog.Builder(this).setTitle("المساجد القريبة").setMessage("لم نعثر على مساجد مسجلة ضمن 10 كم. قد لا تكون بيانات المنطقة مكتملة.").setPositiveButton("حسناً",null).show(); return; }
        String[] labels=new String[mosques.size()];
        for(int i=0;i<mosques.size();i++) {
            JSONObject mosque=mosques.get(i); double distance=mosque.optDouble("_distance");
            labels[i]=(i==0?"★ الأقرب • ":"")+mosque.optString("_displayName")+" — "+(distance<1000?Math.round(distance)+" متر":String.format(Locale.getDefault(),"%.1f كم",distance/1000));
        }
        new AlertDialog.Builder(this).setTitle("أقرب المساجد والجوامع").setItems(labels,(dialog,which)->{
            JSONObject mosque=mosques.get(which); double lat=mosque.optDouble("_lat"),lon=mosque.optDouble("_lon"); String name=mosque.optString("_displayName");
            try { startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW,android.net.Uri.parse("geo:"+lat+","+lon+"?q="+lat+","+lon+"("+android.net.Uri.encode(name)+")"))); }
            catch(Exception e) { Toast.makeText(this,"لا يوجد تطبيق خرائط مثبت",Toast.LENGTH_LONG).show(); }
        }).setPositiveButton("إغلاق",null).show();
    }

    private void renderTimes() {
        if(selected<0 || selected>=provinces.length)return;
        Province province=provinces[selected];
        cityLabel.setText(province.name+" • سوريا  ⌄");
        updateHomeDate();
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
        else if(requestCode==MOSQUE_LOCATION_REQUEST) {
            if(checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED || checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)==PackageManager.PERMISSION_GRANTED) findNearbyMosques();
            else Toast.makeText(this,"يلزم السماح بالموقع لتحديد أقرب مسجد",Toast.LENGTH_LONG).show();
        }
        else if(requestCode==QIBLA_LOCATION_REQUEST) {
            if(checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED || checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)==PackageManager.PERMISSION_GRANTED) showQibla();
            else Toast.makeText(this,"يلزم السماح بالموقع لتحديد اتجاه الكعبة",Toast.LENGTH_LONG).show();
        }
    }
}
