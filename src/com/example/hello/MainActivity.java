package com.example.hello;

import android.app.Activity;
import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.Context;
import android.content.pm.PackageManager;
import android.Manifest;
import android.os.Build;
import android.app.AlertDialog;
import android.net.Uri;
import android.content.ClipData;
import android.provider.OpenableColumns;
import org.json.JSONObject;
import org.json.JSONArray;
import java.io.*;
import android.os.Bundle;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import android.text.InputType;
import java.util.*;

public class MainActivity extends Activity {

    private android.content.SharedPreferences prefs;
    private LinearLayout root;
    private TextView attendanceText, overtimeText;
    private int year, month, day;
    private String monthKey, dateKey;
    private float overtime;

    private final int BG = Color.rgb(13, 19, 34);
    private final int CARD = Color.rgb(25, 35, 56);
    private final int BLUE = Color.rgb(54, 112, 235);
    private final int GREEN = Color.rgb(28, 166, 119);
    private final int MUTED = Color.rgb(164, 180, 207);
    private final int WHITE = Color.WHITE;

    private void installCrashHandler() {
        final Thread.UncaughtExceptionHandler previous =
            Thread.getDefaultUncaughtExceptionHandler();

        Thread.setDefaultUncaughtExceptionHandler(
            new Thread.UncaughtExceptionHandler() {
                @Override
                public void uncaughtException(Thread thread, Throwable error) {
                    try {
                        PrintWriter writer = new PrintWriter(
                            new OutputStreamWriter(
                                openFileOutput("nadia-crash.txt", MODE_PRIVATE)));
                        writer.println("NADIA CRASH REPORT");
                        writer.println("Thread: " + thread.getName());
                        writer.println("Time: " + new Date());
                        error.printStackTrace(writer);
                        writer.close();
                    } catch (Exception ignored) {
                    }

                    if (previous != null) {
                        previous.uncaughtException(thread, error);
                    }
                }
            });
    }

    @Override
    protected void onCreate(Bundle b) {
        installCrashHandler();
        super.onCreate(b);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);

        prefs = getSharedPreferences("nadia_data", MODE_PRIVATE);

        int[] d = getPersianDate(new Date());
        year = d[0];
        month = d[1];
        day = d[2];

        monthKey = "ot_" + year + "_" + month;
        dateKey = "attendance_" + year + "_" + month + "_" + day;
        overtime = prefs.getFloat(monthKey, 0f);

        buildScreen();
        if (!prefs.getBoolean("shift_setup_done", false)) {
            showShiftSetup(true);
        } else {
            scheduleNextAlarm();
        }

        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(
                new String[]{Manifest.permission.POST_NOTIFICATIONS}, 501);
        }
    }

    private int[] getPersianDate(Date date) {
        Calendar g = Calendar.getInstance();
        g.setTime(date);
        int gy = g.get(Calendar.YEAR);
        int gm = g.get(Calendar.MONTH) + 1;
        int gd = g.get(Calendar.DAY_OF_MONTH);

        int[] gdm = {0,31,59,90,120,151,181,212,243,273,304,334};
        int gy2 = gm > 2 ? gy + 1 : gy;

        int days = 355666 + 365 * gy
                + (gy2 + 3) / 4 - (gy2 + 99) / 100
                + (gy2 + 399) / 400 + gd + gdm[gm - 1];

        int jy = -1595 + 33 * (days / 12053);
        days %= 12053;
        jy += 4 * (days / 1461);
        days %= 1461;

        if (days > 365) {
            jy += (days - 1) / 365;
            days = (days - 1) % 365;
        }

        int jm, jd;
        if (days < 186) {
            jm = 1 + days / 31;
            jd = 1 + days % 31;
        } else {
            jm = 7 + (days - 186) / 30;
            jd = 1 + (days - 186) % 30;
        }
        return new int[]{jy, jm, jd};
    }

    private String fa(String s) {
        return s.replace("0","۰").replace("1","۱")
                .replace("2","۲").replace("3","۳")
                .replace("4","۴").replace("5","۵")
                .replace("6","۶").replace("7","۷")
                .replace("8","۸").replace("9","۹");
    }

    private String monthName() {
        String[] m = {"فروردین","اردیبهشت","خرداد","تیر",
                "مرداد","شهریور","مهر","آبان",
                "آذر","دی","بهمن","اسفند"};
        return m[month - 1];
    }

    private String[] shiftPattern() {
        String raw = prefs.getString("shift_pattern", "روزکار,استراحت,شب‌کار,استراحت");
        String[] parts = raw.split(",");
        ArrayList<String> clean = new ArrayList<String>();
        for (String part : parts) {
            String v = part.trim();
            if (!v.isEmpty()) clean.add(v);
        }
        if (clean.size() == 0) return new String[]{"روزکار", "استراحت", "شب‌کار", "استراحت"};
        return clean.toArray(new String[clean.size()]);
    }

    private long dayNumber(Calendar c) {
        Calendar utc = new GregorianCalendar(TimeZone.getTimeZone("UTC"), Locale.US);
        utc.clear();
        utc.set(c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH));
        return Math.floorDiv(utc.getTimeInMillis(), 86400000L);
    }

    private long anchorDay() {
        if (prefs.contains("shift_anchor_day")) return prefs.getLong("shift_anchor_day", 0L);
        Calendar a = new GregorianCalendar(TimeZone.getTimeZone("UTC"), Locale.US);
        a.clear(); a.set(2026, Calendar.SEPTEMBER, 24);
        return Math.floorDiv(a.getTimeInMillis(), 86400000L);
    }

    private int cycleForDate(Calendar date) {
        String[] pattern = shiftPattern();
        long diff = dayNumber(date) - anchorDay();
        return (int)Math.floorMod(diff, pattern.length);
    }

    private int cycleDay() { return cycleForDate(Calendar.getInstance()); }

    private String shiftName() { return shiftPattern()[cycleDay()]; }

    private boolean isRestShift(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        return n.contains("استراحت") || n.contains("تعطیل") || n.contains("مرخصی") || n.equals("off") || n.equals("rest");
    }

    private boolean isNightShift(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        return n.contains("شب") || n.contains("night");
    }

    private String shiftTime() {
        String name = shiftName();
        if (isRestShift(name)) return "امروز زمان استراحت توست";
        String start = prefs.getString(isNightShift(name) ? "night_start" : "day_start", isNightShift(name) ? "20:00" : "08:00");
        String end = prefs.getString(isNightShift(name) ? "night_end" : "day_end", isNightShift(name) ? "08:00" : "20:00");
        return fa(start + "  تا  " + end);
    }

    private GradientDrawable bg(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(radius);
        return d;
    }

    private GradientDrawable gradient(int c1, int c2, int radius) {
        GradientDrawable d = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{c1, c2});
        d.setCornerRadius(radius);
        return d;
    }

    private TextView txt(String value, int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER);
        t.setTypeface(Typeface.create("sans-serif", bold
                ? Typeface.BOLD : Typeface.NORMAL));
        t.setPadding(8, 7, 8, 7);
        t.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        return t;
    }

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        return l;
    }

    private void card(View v) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                -1, -2);
        p.setMargins(0, 7, 0, 7);
        root.addView(v, p);
    }

    private void gap(int h) {
        View v = new View(this);
        root.addView(v, new LinearLayout.LayoutParams(1, h));
    }

    private Button button(String label, int color) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextColor(WHITE);
        b.setTextSize(15);
        b.setAllCaps(false);
        b.setPadding(12, 12, 12, 12);
        b.setBackground(bg(color, 22));
        return b;
    }

    private void buildScreen() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(BG);

        root = column();
        root.setPadding(17, 18, 17, 28);
        scroll.addView(root);
        setContentView(scroll);

        LinearLayout header = column();
        header.setPadding(18, 17, 18, 17);
        header.setBackground(bg(CARD, 25));

        TextView brand = txt("N A D I A   /   SHIFT", 11, MUTED, true);
        header.addView(brand);

        TextView title = txt("نادیا شیفت", 30, WHITE, true);
        header.addView(title);

        TextView subtitle = txt("مدیریت هوشمند شیفت و حقوق", 13, MUTED, false);
        header.addView(subtitle);
        card(header);

        gap(10);

        TextView date = txt(
                "امروز  |  " + fa(day + " " + monthName() + " " + year),
                17, WHITE, true);
        card(date);

        LinearLayout shift = column();
        shift.setPadding(18, 20, 18, 20);
        shift.setBackground(gradient(
                Color.rgb(42, 105, 220),
                Color.rgb(35, 70, 155), 25));

        shift.addView(txt("وضعیت شیفت امروز", 15,
                Color.rgb(220, 232, 255), false));
        shift.addView(txt(shiftName(), 36, WHITE, true));
        shift.addView(txt(shiftTime(), 18, WHITE, true));
        shift.addView(txt("چرخه چهارروزه کاری", 12,
                Color.rgb(220, 232, 255), false));
        card(shift);

        LinearLayout cycle = column();
        cycle.setPadding(15, 13, 15, 13);
        cycle.setBackground(bg(CARD, 22));
        cycle.addView(txt("چرخه کاری تو", 16, WHITE, true));
        cycle.addView(txt("روزکار  ←  استراحت  ←  شب‌کار  ←  استراحت",
                13, MUTED, false));
        card(cycle);

        gap(12);

        LinearLayout attendance = column();
        attendance.setPadding(15, 15, 15, 15);
        attendance.setBackground(bg(CARD, 22));
        attendance.addView(txt("ثبت حضور امروز", 19, WHITE, true));

        attendanceText = txt("", 15, GREEN, true);
        attendance.addView(attendanceText);
        updateAttendance();

        Button attendanceButton = button("ثبت / لغو حضور", GREEN);
        attendanceButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String old = attendanceStatus(dateKey);
                String next = "-".equals(old) ? "حاضر" : ("حاضر".equals(old) ? "غایب" : "-");
                prefs.edit().putString(dateKey, next).apply();
                updateAttendance();
            }
        });
        attendance.addView(attendanceButton);
        card(attendance);

        gap(8);

        LinearLayout ot = column();
        ot.setPadding(15, 15, 15, 15);
        ot.setBackground(bg(CARD, 22));
        ot.addView(txt("اضافه‌کاری ماه جاری", 19, WHITE, true));

        overtimeText = txt("", 30, Color.rgb(105, 159, 255), true);
        ot.addView(overtimeText);
        updateOvertime();

        Button add = button("＋  ثبت اضافه‌کاری", BLUE);
        add.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showOvertimeDialog();
            }
        });
        ot.addView(add);
        card(ot);

        gap(10);

        Button alarmButton = button("تنظیم هشدار شیفت  🔔", BLUE);
        alarmButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showAlarmSettings();
            }
        });
        card(alarmButton);

        addMenuButton("تنظیم شیفت و ساعت کاری من", GREEN, new View.OnClickListener() {
            @Override public void onClick(View v) { showShiftSetup(false); }
        });
        addMenuButton("تقویم شمسی و وضعیت چرخه", BLUE, new View.OnClickListener() {
            @Override public void onClick(View v) { showCalendarDialog(); }
        });
        addMenuButton("محاسبه حقوق و مزایا", GREEN, new View.OnClickListener() {
            @Override public void onClick(View v) { showSalaryDialog(); }
        });
        addMenuButton("ثبت فیش حقوقی و سوابق ماهانه", BLUE, new View.OnClickListener() {
            @Override public void onClick(View v) { showPayslipDialog(); }
        });
        addMenuButton("گزارش حضور و اضافه‌کاری", GREEN, new View.OnClickListener() {
            @Override public void onClick(View v) { showReportDialog(); }
        });
        addMenuButton("پشتیبان‌گیری و بازیابی اطلاعات", BLUE, new View.OnClickListener() {
            @Override public void onClick(View v) { showBackupDialog(); }
        });
        addMenuButton("اشتراک‌گذاری گزارش خطای نادیا", GREEN, new View.OnClickListener() {
            @Override public void onClick(View v) { shareCrashReport(); }
        });

        TextView next = txt(
                "اطلاعات روی گوشی ذخیره می‌شود؛ برای اطمینان نسخه پشتیبان بگیر.",
                13, MUTED, false);
        card(next);

        TextView footer = txt("NADIA SHIFT  •  نسخه ۲.۱", 11,
                Color.rgb(105, 120, 148), true);
        card(footer);
    }


    private void shareCrashReport() {
        File report = new File(getFilesDir(), "nadia-crash.txt");

        if (!report.exists()) {
            Toast.makeText(this, "هنوز گزارشی از خطا ثبت نشده است.",
                Toast.LENGTH_LONG).show();
            return;
        }

        try {
            BufferedReader reader = new BufferedReader(
                new InputStreamReader(new FileInputStream(report), "UTF-8"));
            StringBuilder content = new StringBuilder();
            String line;

            while ((line = reader.readLine()) != null) {
                content.append(line).append("\\n");
            }
            reader.close();

            Intent send = new Intent(Intent.ACTION_SEND);
            send.setType("text/plain");
            send.putExtra(Intent.EXTRA_SUBJECT, "گزارش خطای نادیا شیفت");
            send.putExtra(Intent.EXTRA_TEXT, content.toString());

            startActivity(Intent.createChooser(send, "ارسال گزارش خطا"));
        } catch (Exception e) {
            Toast.makeText(this, "خواندن گزارش خطا ناموفق بود.",
                Toast.LENGTH_LONG).show();
        }
    }

    private void showAlarmSettings() {
        final EditText minutes = numberInput(String.valueOf(prefs.getInt("alarm_minutes", 30)), "چند دقیقه قبل از شروع شیفت؟");
        LinearLayout panel = column(); panel.setPadding(18, 8, 18, 8);
        final CheckBox check = new CheckBox(this);
        check.setText("فعال بودن هشدار شیفت");
        check.setChecked(prefs.getBoolean("alarm_enabled", true));
        panel.addView(check);
        panel.addView(txt("زمان یادآوری دلخواه (از ۱ تا ۷۲۰ دقیقه قبل)", 14, MUTED, false));
        panel.addView(minutes);
        new AlertDialog.Builder(this).setTitle("تنظیم هشدار شخصی")
            .setView(panel)
            .setPositiveButton("ذخیره", new android.content.DialogInterface.OnClickListener() {
                @Override public void onClick(android.content.DialogInterface d, int w) {
                    try {
                        int m = Integer.parseInt(minutes.getText().toString().trim());
                        if (m < 1 || m > 720) throw new Exception();
                        prefs.edit().putInt("alarm_minutes", m).putBoolean("alarm_enabled", check.isChecked()).apply();
                        scheduleNextAlarm();
                        Toast.makeText(MainActivity.this, "تنظیم هشدار ذخیره شد", Toast.LENGTH_LONG).show();
                    } catch (Exception e) { Toast.makeText(MainActivity.this, "زمان باید بین ۱ تا ۷۲۰ دقیقه باشد", Toast.LENGTH_LONG).show(); }
                }
            }).setNegativeButton("انصراف", null).show();
    }

    private void showShiftSetup(final boolean firstRun) {
        LinearLayout panel = column(); panel.setPadding(16, 8, 16, 8);
        final EditText pattern = new EditText(this);
        pattern.setSingleLine(true);
        pattern.setText(prefs.getString("shift_pattern", "روزکار,استراحت,شب‌کار,استراحت"));
        pattern.setHint("روزکار,استراحت,شب‌کار,استراحت");
        panel.addView(txt("الگوی چرخه؛ نام روزها را با ویرگول جدا کن", 13, MUTED, false)); panel.addView(pattern);
        final EditText anchor = new EditText(this); anchor.setSingleLine(true);
        anchor.setText(prefs.getString("shift_anchor_jalali", "1405/07/02"));
        anchor.setHint("تاریخ شروع چرخه شمسی: ۱۴۰۵/۰۷/۰۲");
        panel.addView(txt("تاریخ روز اول چرخه (شمسی)", 13, MUTED, false)); panel.addView(anchor);
        final EditText ds = timeInput(prefs.getString("day_start", "08:00"));
        final EditText de = timeInput(prefs.getString("day_end", "20:00"));
        final EditText ns = timeInput(prefs.getString("night_start", "20:00"));
        final EditText ne = timeInput(prefs.getString("night_end", "08:00"));
        panel.addView(txt("ساعت شروع و پایان شیفت روزکار", 13, MUTED, false)); panel.addView(ds); panel.addView(de);
        panel.addView(txt("ساعت شروع و پایان شیفت شب‌کار", 13, MUTED, false)); panel.addView(ns); panel.addView(ne);
        ScrollView sc = new ScrollView(this); sc.addView(panel);
        AlertDialog.Builder builder = new AlertDialog.Builder(this).setTitle(firstRun ? "تنظیم اولیه شیفت شما" : "تنظیم شیفت و چرخه کاری")
            .setView(sc).setPositiveButton("ذخیره تنظیمات", new android.content.DialogInterface.OnClickListener() {
                @Override public void onClick(android.content.DialogInterface d, int w) {
                    try {
                        String pat = pattern.getText().toString().trim();
                        String[] parts = pat.split(","); int valid=0;
                        for (String part : parts) if (!part.trim().isEmpty()) valid++;
                        if (valid < 2) throw new Exception("الگوی چرخه باید حداقل دو روز داشته باشد");
                        String[] date = anchor.getText().toString().trim().replace('-', '/').split("/");
                        if (date.length != 3) throw new Exception("تاریخ نامعتبر است");
                        int jy=Integer.parseInt(date[0]), jm=Integer.parseInt(date[1]), jd=Integer.parseInt(date[2]);
                        int[] g=jalaliToGregorian(jy,jm,jd);
                        if (jm<1 || jm>12 || jd<1 || jd>(jm<=6?31:(jm<=11?30:(isJalaliLeap(jy)?30:29)))) throw new Exception("تاریخ شمسی نامعتبر است");
                        validateTime(ds.getText().toString()); validateTime(de.getText().toString()); validateTime(ns.getText().toString()); validateTime(ne.getText().toString());
                        Calendar a=new GregorianCalendar(TimeZone.getTimeZone("UTC"),Locale.US); a.clear(); a.set(g[0],g[1]-1,g[2]);
                        prefs.edit().putString("shift_pattern",pat).putLong("shift_anchor_day",Math.floorDiv(a.getTimeInMillis(),86400000L))
                            .putString("shift_anchor_jalali",jy+"/"+jm+"/"+jd).putString("day_start",ds.getText().toString().trim())
                            .putString("day_end",de.getText().toString().trim()).putString("night_start",ns.getText().toString().trim())
                            .putString("night_end",ne.getText().toString().trim()).putBoolean("shift_setup_done",true).apply();
                        buildScreen(); scheduleNextAlarm();
                        Toast.makeText(MainActivity.this,"شیفت شخصی ذخیره شد",Toast.LENGTH_LONG).show();
                    } catch(Exception e) { Toast.makeText(MainActivity.this,e.getMessage()==null?"اطلاعات واردشده معتبر نیست":e.getMessage(),Toast.LENGTH_LONG).show(); }
                }
            });
        if (!firstRun) builder.setNegativeButton("انصراف", null);
        builder.show();
    }

    private EditText timeInput(String value) {
        EditText e=new EditText(this); e.setSingleLine(true); e.setText(value); e.setHint("مثلاً 08:00"); e.setInputType(InputType.TYPE_CLASS_TEXT); e.setTextDirection(View.TEXT_DIRECTION_LTR); return e;
    }
    private void validateTime(String value) throws Exception {
        String[] p=value.trim().split(":"); if(p.length!=2) throw new Exception("ساعت را به شکل 08:00 وارد کن");
        int h=Integer.parseInt(p[0]),m=Integer.parseInt(p[1]); if(h<0||h>23||m<0||m>59) throw new Exception("ساعت واردشده معتبر نیست");
    }
    private int minutesOf(String value) { try { String[] p=value.split(":"); return Integer.parseInt(p[0])*60+Integer.parseInt(p[1]); } catch(Exception e){return 480;} }

    private void scheduleNextAlarm() {
        AlarmManager manager = (AlarmManager)getSystemService(Context.ALARM_SERVICE);
        Intent intent = new Intent(this, AlarmReceiver.class);
        PendingIntent old = PendingIntent.getBroadcast(this, 400, intent, PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0));
        manager.cancel(old);
        if (!prefs.getBoolean("alarm_enabled", true)) return;
        int lead=prefs.getInt("alarm_minutes",30); Calendar now=Calendar.getInstance();
        String[] pattern=shiftPattern();
        for(int i=0;i<15;i++) {
            Calendar target=(Calendar)now.clone(); target.add(Calendar.DAY_OF_YEAR,i);
            String name=pattern[cycleForDate(target)]; if(isRestShift(name)) continue;
            boolean night=isNightShift(name);
            String start=prefs.getString(night?"night_start":"day_start",night?"20:00":"08:00");
            target.set(Calendar.HOUR_OF_DAY,minutesOf(start)/60); target.set(Calendar.MINUTE,minutesOf(start)%60); target.set(Calendar.SECOND,0); target.set(Calendar.MILLISECOND,0);
            long trigger=target.getTimeInMillis()-lead*60000L; if(trigger<=now.getTimeInMillis()) continue;
            intent.putExtra("shift",name);
            PendingIntent alarm=PendingIntent.getBroadcast(this,400,intent,PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT>=23?PendingIntent.FLAG_IMMUTABLE:0));
            if(Build.VERSION.SDK_INT>=23) manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,trigger,alarm); else manager.set(AlarmManager.RTC_WAKEUP,trigger,alarm);
            return;
        }
    }

    private void addMenuButton(String label, int color, View.OnClickListener listener) {
        Button b = button(label, color);
        b.setOnClickListener(listener);
        card(b);
    }

    private void showCalendarDialog() {
        final Calendar cal = Calendar.getInstance();
        final int[] shown = getPersianDate(cal.getTime());
        final int jy = shown[0], jm = shown[1];
        LinearLayout panel = column();
        panel.setPadding(12, 8, 12, 8);
        panel.addView(txt(monthLabel(jm) + " " + fa(String.valueOf(jy)), 20, WHITE, true));
        String[] weeks = {"ش", "ی", "د", "س", "چ", "پ", "ج"};
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        for (String w : weeks) { TextView t=txt(w,13,MUTED,true); head.addView(t,new LinearLayout.LayoutParams(0,-2,1)); }
        panel.addView(head);
        int first = jalaliWeekday(jy, jm, 1);
        int len = jm <= 6 ? 31 : (jm <= 11 ? 30 : (isJalaliLeap(jy) ? 30 : 29));
        int cell = 0;
        for (int r=0; r<6; r++) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            for (int c=0; c<7; c++) {
                cell++;
                int n = cell-first;
                String value = (n>=1 && n<=len) ? fa(String.valueOf(n)) : " ";
                TextView t = txt(value, 14, WHITE, n>=1 && n<=len);
                t.setPadding(2,10,2,10);
                if (n>=1 && n<=len) {
                    int cyc = cycleDayForJalali(jy,jm,n);
                    int color = cyc==0 ? GREEN : (cyc==2 ? BLUE : MUTED);
                    t.setTextColor(color);
                    final int dayNum=n;
                    t.setOnClickListener(new View.OnClickListener(){
                        @Override public void onClick(View v) {
                            String key="attendance_"+jy+"_"+jm+"_"+dayNum;
                            String status=prefs.getString(key,"-");
                            Toast.makeText(MainActivity.this, fa(dayNum+" "+monthLabel(jm)+" | "+cycleName(cycleDayForJalali(jy,jm,dayNum))+" | حضور: "+status), Toast.LENGTH_LONG).show();
                        }
                    });
                }
                row.addView(t,new LinearLayout.LayoutParams(0,-2,1));
            }
            panel.addView(row);
            if (cell-first+1>=len) break;
        }
        panel.addView(txt("سبز: روزکار   آبی: شب‌کار   خاکستری: استراحت",12,MUTED,false));
        new AlertDialog.Builder(this).setTitle("تقویم کاری شمسی").setView(panel).setPositiveButton("بستن",null).show();
    }

    private String monthLabel(int m) {
        String[] names={"فروردین","اردیبهشت","خرداد","تیر","مرداد","شهریور","مهر","آبان","آذر","دی","بهمن","اسفند"};
        return names[m-1];
    }

    private String cycleName(int c) { return c==0?"روزکار":(c==2?"شب‌کار":"استراحت"); }

    private int cycleDayForJalali(int jy,int jm,int jd) {
        int[] g=jalaliToGregorian(jy,jm,jd);
        Calendar c=new GregorianCalendar(TimeZone.getTimeZone("UTC"),Locale.US); c.clear(); c.set(g[0],g[1]-1,g[2]);
        return (int)Math.floorMod(Math.floorDiv(c.getTimeInMillis(),86400000L)-anchorDay(),shiftPattern().length);
    }

    private int jalaliWeekday(int jy,int jm,int jd) {
        int[] g=jalaliToGregorian(jy,jm,jd);
        Calendar c=Calendar.getInstance(); c.clear(); c.set(g[0],g[1]-1,g[2]);
        return (c.get(Calendar.DAY_OF_WEEK)+5)%7;
    }

    private int[] jalaliToGregorian(int jy,int jm,int jd) {
        jy += 1595;
        int days = -355668 + 365*jy + (jy/33)*8 + ((jy%33+3)/4) + jd;
        if (jm < 7) days += (jm-1)*31; else days += 186+(jm-7)*30;
        int gy=400*(days/146097); days%=146097;
        if (days>36524) { gy+=100*((--days)/36524); days%=36524; if(days>=365) days++; }
        gy+=4*(days/1461); days%=1461;
        if(days>365){gy+=(days-1)/365;days=(days-1)%365;}
        int gd=days+1;
        int[] md={31,(gy%4==0 && gy%100!=0)||gy%400==0?29:28,31,30,31,30,31,31,30,31,30,31};
        int gm=0; while(gm<12 && gd>md[gm]) gd-=md[gm++];
        return new int[]{gy,gm+1,gd};
    }

    private boolean isJalaliLeap(int y) { return ((y+12)%33==1 || (y+12)%33==5 || (y+12)%33==9 || (y+12)%33==13 || (y+12)%33==17 || (y+12)%33==22 || (y+12)%33==26 || (y+12)%33==30); }

    private JSONArray loadSalaryItems() {
        try {
            String raw=prefs.getString("salary_items_v1", null);
            if(raw!=null) return new JSONArray(raw);
        } catch(Exception ignored) {}
        JSONArray a=new JSONArray();
        try {
            addSalaryJson(a,"حقوق پایه",prefs.getInt("salary_base",16625500),false);
            addSalaryJson(a,"بن ماهانه",prefs.getInt("salary_food",2200000),false);
            addSalaryJson(a,"حق مسکن",prefs.getInt("salary_house",2000000),false);
            addSalaryJson(a,"نرخ هر ساعت اضافه‌کاری",prefs.getInt("salary_ot_rate",105800),true);
        } catch(Exception ignored) {}
        saveSalaryItems(a); return a;
    }
    private void addSalaryJson(JSONArray a,String title,int amount,boolean rate) throws Exception {
        JSONObject o=new JSONObject(); o.put("title",title); o.put("amount",amount); o.put("rate",rate); a.put(o);
    }
    private void saveSalaryItems(JSONArray a) { prefs.edit().putString("salary_items_v1",a.toString()).apply(); }
    private void showSalaryDialog() { showSalaryManager(); }
    private void showSalaryManager() {
        final JSONArray items=loadSalaryItems(); final ArrayList<String> labels=new ArrayList<String>();
        long fixed=0; int rate=0;
        for(int i=0;i<items.length();i++) try { JSONObject o=items.getJSONObject(i); String title=o.getString("title"); int amount=o.getInt("amount"); boolean r=o.optBoolean("rate",false); boolean deduct=o.optBoolean("deduct",false); labels.add(title+"  —  "+fa(String.valueOf(amount))+" تومان"+(r?" / ساعت":(deduct?" / کسری":""))); if(r)rate=amount; else fixed+=(deduct?-amount:amount); } catch(Exception ignored) {}
        String[] rows=labels.toArray(new String[labels.size()]);
        new AlertDialog.Builder(this).setTitle("حقوق و مزایا؛ قابل شخصی‌سازی")
            .setItems(rows,new android.content.DialogInterface.OnClickListener(){@Override public void onClick(android.content.DialogInterface d,int which){editSalaryItem(which);}})
            .setPositiveButton("محاسبه جمع",new android.content.DialogInterface.OnClickListener(){@Override public void onClick(android.content.DialogInterface d,int w){calculateSalary();}})
            .setNeutralButton("＋ افزودن عنوان جدید",new android.content.DialogInterface.OnClickListener(){@Override public void onClick(android.content.DialogInterface d,int w){editSalaryItem(-1);}})
            .setNegativeButton("بستن",null).show();
    }
    private void editSalaryItem(final int index) {
        final JSONArray items=loadSalaryItems(); JSONObject old=index>=0?items.optJSONObject(index):null;
        LinearLayout box=column(); box.setPadding(12,4,12,4);
        final EditText title=new EditText(this); title.setSingleLine(true); title.setHint("عنوان؛ مثلاً حق شیفت"); if(old!=null) title.setText(old.optString("title"));
        final EditText amount=numberInput(old==null?"":""+old.optInt("amount"),"مبلغ به تومان");
        final CheckBox rate=new CheckBox(this); rate.setText("این مورد نرخ ساعتی اضافه‌کاری است"); rate.setChecked(old!=null&&old.optBoolean("rate",false));
        final CheckBox deduct=new CheckBox(this); deduct.setText("این مورد کسورات است و از جمع کم شود"); deduct.setChecked(old!=null&&old.optBoolean("deduct",false));
        box.addView(title); box.addView(amount); box.addView(rate); box.addView(deduct);
        AlertDialog.Builder b=new AlertDialog.Builder(this).setTitle(index<0?"افزودن مزایا یا کسورات":"ویرایش مورد حقوقی").setView(box)
            .setPositiveButton("ذخیره",new android.content.DialogInterface.OnClickListener(){@Override public void onClick(android.content.DialogInterface d,int w){try{
                String t=title.getText().toString().trim(); int v=Integer.parseInt(amount.getText().toString().trim()); if(t.isEmpty()||v<0)throw new Exception();
                JSONObject o=new JSONObject();o.put("title",t);o.put("amount",v);o.put("rate",rate.isChecked());o.put("deduct",deduct.isChecked()); if(index>=0)items.put(index,o);else items.put(o);saveSalaryItems(items);showSalaryManager();
            }catch(Exception e){Toast.makeText(MainActivity.this,"عنوان و مبلغ معتبر وارد کن",Toast.LENGTH_SHORT).show();}}})
            .setNegativeButton("انصراف",null);
        if(index>=0) b.setNeutralButton("حذف",new android.content.DialogInterface.OnClickListener(){@Override public void onClick(android.content.DialogInterface d,int w){JSONArray n=new JSONArray();for(int i=0;i<items.length();i++)if(i!=index)n.put(items.opt(i));saveSalaryItems(n);showSalaryManager();}});
        b.show();
    }
    private void calculateSalary() {
        JSONArray items=loadSalaryItems(); long fixed=0; int rate=0; StringBuilder detail=new StringBuilder();
        for(int i=0;i<items.length();i++)try{JSONObject o=items.getJSONObject(i);int v=o.getInt("amount");String t=o.getString("title");if(o.optBoolean("rate",false)){rate=v;detail.append(t).append(": ").append(fa(String.valueOf(v))).append(" تومان/ساعت\n");}else{boolean deduct=o.optBoolean("deduct",false);fixed+=(deduct?-v:v);detail.append(t).append(deduct?" (کسری): ":": ").append(fa(String.valueOf(v))).append(" تومان\n");}}catch(Exception ignored){}
        float ot=prefs.getFloat(monthKey,0f); long otPay=(long)(ot*rate); long total=fixed+otPay;
        detail.append("اضافه‌کاری ثبت‌شده: ").append(fa(String.format(Locale.US,"%.1f",ot))).append(" ساعت\nمبلغ اضافه‌کاری: ").append(fa(String.valueOf(otPay))).append(" تومان\n\nجمع تقریبی پس از ردیف‌های کسری: ").append(fa(String.valueOf(total))).append(" تومان\n\nاین برآورد بر اساس ردیف‌هایی است که خودت تعریف کرده‌ای؛ بیمه و مالیات را فقط در صورت افزودن ردیف مربوط لحاظ می‌کند.");
        new AlertDialog.Builder(this).setTitle("برآورد حقوق و مزایا").setMessage(detail.toString()).setPositiveButton("مدیریت ردیف‌ها",new android.content.DialogInterface.OnClickListener(){@Override public void onClick(android.content.DialogInterface d,int w){showSalaryManager();}}).setNegativeButton("بستن",null).show();
    }
    private EditText numberInput(String value,String hint) {
        EditText e=new EditText(this);e.setSingleLine(true);e.setInputType(InputType.TYPE_CLASS_NUMBER);e.setText(value);e.setHint(hint);e.setTextDirection(View.TEXT_DIRECTION_LTR);return e;
    }
    private int parseMoney(EditText e) { return Integer.parseInt(e.getText().toString().replace(",", "").trim()); }

    private void showPayslipDialog() {
        final EditText net=numberInput(String.valueOf(prefs.getInt("last_net",0)),"مبلغ خالص دریافتی (تومان)");
        final EditText note= new EditText(this);note.setHint("توضیحات (اختیاری)");
        LinearLayout box=column();box.setPadding(10,4,10,4);box.addView(net);box.addView(note);
        new AlertDialog.Builder(this).setTitle("ثبت فیش ماهانه: "+monthName()+" "+fa(String.valueOf(year))).setView(box)
        .setPositiveButton("ثبت فیش",new android.content.DialogInterface.OnClickListener(){
            @Override public void onClick(android.content.DialogInterface d,int w){try{
                int n=parseMoney(net); if(n<=0)throw new Exception();
                String k="payslip_"+year+"_"+month;
                prefs.edit().putInt(k,n).putString(k+"_note",note.getText().toString()).putInt("last_net",n).apply();
                Toast.makeText(MainActivity.this,"فیش ذخیره شد",Toast.LENGTH_SHORT).show();
            }catch(Exception e){Toast.makeText(MainActivity.this,"مبلغ معتبر نیست",Toast.LENGTH_SHORT).show();}}
        }).setNegativeButton("انصراف",null).show();
    }

    private void showReportDialog() {
        float ot=prefs.getFloat(monthKey,0f);int present=0,absent=0;
        for(int i=1;i<=31;i++){String k="attendance_"+year+"_"+month+"_"+i;String v=attendanceStatus(k);if("حاضر".equals(v))present++;if("غایب".equals(v))absent++;}
        int net=prefs.getInt("payslip_"+year+"_"+month,0);
        String report="ماه: "+monthName()+" "+fa(String.valueOf(year))+"\nحضورهای ثبت‌شده: "+fa(String.valueOf(present))+"\nغیبت‌های ثبت‌شده: "+fa(String.valueOf(absent))+"\nاضافه‌کاری: "+fa(String.format(Locale.US,"%.1f",ot))+" ساعت\nفیش ثبت‌شده: "+(net>0?fa(String.valueOf(net))+" تومان":"ثبت نشده");
        new AlertDialog.Builder(this).setTitle("گزارش ماهانه").setMessage(report).setPositiveButton("بستن",null).show();
    }

    private void showBackupDialog() {
        final String[] actions={"تهیه نسخه پشتیبان و اشتراک‌گذاری","بازیابی از فایل پشتیبان"};
        new AlertDialog.Builder(this).setTitle("مدیریت پشتیبان").setItems(actions,new android.content.DialogInterface.OnClickListener(){
            @Override public void onClick(android.content.DialogInterface d,int which){if(which==0)exportBackup();else openBackup();}
        }).show();
    }

    private void exportBackup() {
        try {
            JSONObject obj=new JSONObject();
            Map<String,?> all=prefs.getAll();
            for(String key:all.keySet()) obj.put(key,all.get(key));
            Intent send=new Intent(Intent.ACTION_SEND);send.setType("application/json");send.putExtra(Intent.EXTRA_SUBJECT,"پشتیبان نادیا شیفت");send.putExtra(Intent.EXTRA_TEXT,obj.toString(2));
            startActivity(Intent.createChooser(send,"ذخیره یا ارسال نسخه پشتیبان"));
        } catch(Exception e){Toast.makeText(this,"ساخت پشتیبان ناموفق بود",Toast.LENGTH_LONG).show();}
    }

    private void openBackup() {
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("application/json");i.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,702);
    }

    @Override protected void onActivityResult(int requestCode,int resultCode,Intent data) {
        super.onActivityResult(requestCode,resultCode,data);
        if(requestCode==702 && resultCode==RESULT_OK && data!=null){
            try {
                InputStream in=getContentResolver().openInputStream(data.getData());ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buf=new byte[4096];int n;while((n=in.read(buf))>0)out.write(buf,0,n);in.close();
                JSONObject obj=new JSONObject(new String(out.toByteArray(),"UTF-8"));java.util.Iterator<String> it=obj.keys();android.content.SharedPreferences.Editor ed=prefs.edit();
                while(it.hasNext()){String k=it.next();Object v=obj.get(k);if(v instanceof Boolean)ed.putBoolean(k,(Boolean)v);else if(v instanceof Integer)ed.putInt(k,(Integer)v);else if(v instanceof Long)ed.putLong(k,(Long)v);else if(v instanceof Double)ed.putFloat(k,((Double)v).floatValue());else if(v instanceof String)ed.putString(k,(String)v);}
                ed.apply();Toast.makeText(this,"بازیابی انجام شد؛ برنامه را دوباره باز کن.",Toast.LENGTH_LONG).show();
            }catch(Exception e){Toast.makeText(this,"فایل پشتیبان معتبر نیست",Toast.LENGTH_LONG).show();}
        }
    }

    private String attendanceStatus(String key) {
        try { Object value = prefs.getAll().get(key); if (value instanceof Boolean) return ((Boolean)value) ? "حاضر" : "-"; if (value instanceof String) return (String)value; } catch(Exception ignored) {}
        return "-";
    }

    private void updateAttendance() {
        String status = attendanceStatus(dateKey);
        attendanceText.setText("وضعیت امروز: " + ("-".equals(status) ? "ثبت نشده" : status));
        attendanceText.setTextColor("حاضر".equals(status) ? GREEN : ("غایب".equals(status) ? Color.RED : MUTED));
    }

    private void updateOvertime() {
        overtimeText.setText(fa(String.format(
                Locale.US, "%.1f ساعت", overtime)));
    }

    private void showOvertimeDialog() {
        final EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_NUMBER |
                InputType.TYPE_NUMBER_FLAG_DECIMAL);
        input.setHint("مثلاً ۲ یا ۱.۵");
        input.setGravity(Gravity.CENTER);
        input.setTextDirection(View.TEXT_DIRECTION_LTR);

        new AlertDialog.Builder(this)
                .setTitle("ثبت اضافه‌کاری")
                .setMessage("تعداد ساعت اضافه‌کاری را وارد کن")
                .setView(input)
                .setPositiveButton("ثبت", new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface dialog, int which) {
                        try {
                            String value = input.getText().toString()
                                    .trim().replace(',', '.')
                                    .replace('٫', '.');
                            float h = Float.parseFloat(value);

                            if (h <= 0 || h > 24) {
                                Toast.makeText(MainActivity.this,
                                        "عدد باید بین ۰ تا ۲۴ باشد",
                                        Toast.LENGTH_SHORT).show();
                                return;
                            }

                            overtime += h;
                            prefs.edit().putFloat(monthKey, overtime).apply();
                            updateOvertime();

                            Toast.makeText(MainActivity.this,
                                    "اضافه‌کاری ثبت شد",
                                    Toast.LENGTH_SHORT).show();
                        } catch (Exception e) {
                            Toast.makeText(MainActivity.this,
                                    "عدد معتبر نیست",
                                    Toast.LENGTH_SHORT).show();
                        }
                    }
                })
                .setNegativeButton("انصراف", null)
                .show();
    }
}
