package com.example.hello;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import java.util.Calendar;
import java.util.GregorianCalendar;
import java.util.Locale;
import java.util.TimeZone;

public class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent bootIntent) {
        schedule(context);
    }

    public static void schedule(Context context) {
        SharedPreferences prefs=context.getSharedPreferences("nadia_data",Context.MODE_PRIVATE);
        AlarmManager manager=(AlarmManager)context.getSystemService(Context.ALARM_SERVICE);
        Intent empty=new Intent(context,AlarmReceiver.class);
        PendingIntent old=PendingIntent.getBroadcast(context,400,empty,PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT>=23?PendingIntent.FLAG_IMMUTABLE:0));
        manager.cancel(old);
        if(!prefs.getBoolean("alarm_enabled",true)) return;

        String raw=prefs.getString("shift_pattern","روزکار,استراحت,شب‌کار,استراحت");
        String[] parts=raw.split(",");
        java.util.ArrayList<String> pattern=new java.util.ArrayList<String>();
        for(String p:parts) if(!p.trim().isEmpty()) pattern.add(p.trim());
        if(pattern.size()==0) { pattern.add("روزکار"); pattern.add("استراحت"); pattern.add("شب‌کار"); pattern.add("استراحت"); }

        long anchorDay=prefs.getLong("shift_anchor_day", defaultAnchorDay());
        int lead=prefs.getInt("alarm_minutes",30);
        Calendar now=Calendar.getInstance();
        for(int i=0;i<16;i++) {
            Calendar target=(Calendar)now.clone(); target.add(Calendar.DAY_OF_YEAR,i);
            Calendar utc=new GregorianCalendar(TimeZone.getTimeZone("UTC"),Locale.US);
            utc.clear(); utc.set(target.get(Calendar.YEAR),target.get(Calendar.MONTH),target.get(Calendar.DAY_OF_MONTH));
            long day=Math.floorDiv(utc.getTimeInMillis(),86400000L);
            int cycle=(int)Math.floorMod(day-anchorDay,pattern.size());
            String shift=pattern.get(cycle);
            String lower=shift.toLowerCase(Locale.ROOT);
            if(lower.contains("استراحت")||lower.contains("تعطیل")||lower.contains("مرخصی")||lower.equals("off")||lower.equals("rest")) continue;
            boolean night=lower.contains("شب")||lower.contains("night");
            String time=prefs.getString(night?"night_start":"day_start",night?"20:00":"08:00");
            int hh=8,mm=0;
            try { String[] hm=time.split(":"); hh=Integer.parseInt(hm[0]); mm=Integer.parseInt(hm[1]); } catch(Exception ignored) {}
            if(hh<0||hh>23||mm<0||mm>59) { hh=night?20:8; mm=0; }
            target.set(Calendar.HOUR_OF_DAY,hh); target.set(Calendar.MINUTE,mm); target.set(Calendar.SECOND,0); target.set(Calendar.MILLISECOND,0);
            long trigger=target.getTimeInMillis()-lead*60000L;
            if(trigger<=now.getTimeInMillis()) continue;
            Intent alarm=new Intent(context,AlarmReceiver.class); alarm.putExtra("shift",shift);
            PendingIntent pi=PendingIntent.getBroadcast(context,400,alarm,PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT>=23?PendingIntent.FLAG_IMMUTABLE:0));
            if(Build.VERSION.SDK_INT>=23) manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,trigger,pi);
            else manager.set(AlarmManager.RTC_WAKEUP,trigger,pi);
            return;
        }
    }

    private static long defaultAnchorDay() {
        Calendar a=new GregorianCalendar(TimeZone.getTimeZone("UTC"),Locale.US);
        a.clear(); a.set(2026,Calendar.SEPTEMBER,24);
        return Math.floorDiv(a.getTimeInMillis(),86400000L);
    }
}
