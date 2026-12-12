package com.alsalat.alsalat;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.batoulapps.adhan.CalculationMethod;
import com.batoulapps.adhan.CalculationParameters;
import com.batoulapps.adhan.Coordinates;
import com.batoulapps.adhan.DateComponents;
import com.batoulapps.adhan.Madhab;
import com.batoulapps.adhan.PrayerTimes;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class MainActivity extends Activity {
    private final int green = Color.rgb(20, 91, 61);
    private TextView status;
    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        getWindow().setStatusBarColor(green);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(24, 28, 24, 24);
        root.setBackgroundColor(Color.rgb(246,248,241));
        TextView title = text("الصلاة الصلاة", 30, green, true);
        root.addView(title);
        TextView sub = text("مواقيت الصلاة في سوريا", 16, Color.DKGRAY, false);
        root.addView(sub);
        TextView city = text("دمشق • سوريا", 18, green, true);
        city.setPadding(0,24,0,12); root.addView(city);
        status = text("مواقيت اليوم", 16, Color.DKGRAY, false);
        root.addView(status);
        showTimes(root);
        setContentView(root);
    }
    private TextView text(String s, int size, int color, boolean bold) {
        TextView t = new TextView(this); t.setText(s); t.setTextSize(size); t.setTextColor(color);
        t.setGravity(Gravity.RIGHT); t.setPadding(0,8,0,8); if(bold) t.setTypeface(null,1); return t;
    }
    private void showTimes(LinearLayout root) {
        try {
            Coordinates c = new Coordinates(33.5138, 36.2765);
            CalculationParameters p = CalculationMethod.MUSLIM_WORLD_LEAGUE.getParameters();
            p.madhab = Madhab.SHAFI;
            PrayerTimes times = new PrayerTimes(c, DateComponents.from(new Date()), p);
            String[] names = {"الفجر","الشروق","الظهر","العصر","المغرب","العشاء"};
            Date[] values = {times.fajr,times.sunrise,times.dhuhr,times.asr,times.maghrib,times.isha};
            SimpleDateFormat fmt = new SimpleDateFormat("hh:mm a", new Locale("ar"));
            for(int i=0;i<names.length;i++) {
                LinearLayout row = new LinearLayout(this); row.setOrientation(LinearLayout.HORIZONTAL); row.setGravity(Gravity.CENTER_VERTICAL); row.setPadding(18,12,18,12);
                TextView n = text(names[i],18,green,true); n.setGravity(Gravity.RIGHT); row.addView(n,new LinearLayout.LayoutParams(0,-2,1));
                TextView v = text(fmt.format(values[i]),18,Color.DKGRAY,true); v.setGravity(Gravity.LEFT); row.addView(v);
                row.setBackgroundColor(Color.WHITE); LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1,-2); lp.setMargins(0,6,0,6); root.addView(row,lp);
            }
        } catch(Exception e) { status.setText("تعذر حساب المواقيت حالياً"); }
    }
}
