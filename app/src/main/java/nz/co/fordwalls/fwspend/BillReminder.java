package nz.co.fordwalls.fwspend;
import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.os.Build;
import android.widget.*;
import java.time.*;
import java.time.format.DateTimeFormatter;

public final class BillReminder extends BroadcastReceiver {
    static final int PERMISSION=205, ALARM=207, NOTICE=208;
    static final String CHANNEL="fw_spend_bills", ACTION="nz.co.fordwalls.fwspend.BILL_CHECK", ENABLED="bill_reminders", MINUTE="bill_reminder_minute", LEAD="bill_reminder_lead", LAST="bill_reminder_last_day", NEXT="bill_reminder_next";
    static SharedPreferences prefs(Context c){return c.getSharedPreferences("fw_spend_settings",Context.MODE_PRIVATE);}
    static boolean allowed(Context c){return (Build.VERSION.SDK_INT<33||c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED)&&c.getSystemService(NotificationManager.class).areNotificationsEnabled();}
    static String status(Context c){return !prefs(c).getBoolean(ENABLED,false)?"Off":allowed(c)?"On":"Permission needed";}
    static PendingIntent alarm(Context c){return PendingIntent.getBroadcast(c,ALARM,new Intent(c,BillReminder.class).setAction(ACTION),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);}
    static void channel(Context c){NotificationChannel ch=new NotificationChannel(CHANNEL,"Bill reminders",NotificationManager.IMPORTANCE_DEFAULT);ch.setDescription("Optional daily check for unpaid bills");ch.setLockscreenVisibility(Notification.VISIBILITY_PRIVATE);c.getSystemService(NotificationManager.class).createNotificationChannel(ch);}
    static void disable(Context c){prefs(c).edit().putBoolean(ENABLED,false).remove(NEXT).apply();c.getSystemService(AlarmManager.class).cancel(alarm(c));c.getSystemService(NotificationManager.class).cancel(NOTICE);}
    static void schedule(Context c){
        if(!prefs(c).getBoolean(ENABLED,false)||!allowed(c)){c.getSystemService(AlarmManager.class).cancel(alarm(c));prefs(c).edit().remove(NEXT).apply();return;}
        long next=LimitMath.nextAlarm(ZonedDateTime.now(),Math.max(0,Math.min(1439,prefs(c).getInt(MINUTE,480))));
        c.getSystemService(AlarmManager.class).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,next,alarm(c));prefs(c).edit().putLong(NEXT,next).apply();
    }
    static void ensure(Context c){
        if(!prefs(c).getBoolean(ENABLED,false)||!allowed(c)){schedule(c);return;}
        long next=prefs(c).getLong(NEXT,0),now=System.currentTimeMillis();
        if(next<=0||next>now+26*3600000L||next<now-24*3600000L)schedule(c);
    }
    static void settings(MainActivity a){
        SharedPreferences prefs=prefs(a);LinearLayout root=a.column();root.setPadding(a.dp(18),a.dp(8),a.dp(18),a.dp(16));
        root.addView(a.text("Daily local notification when an unpaid bill is overdue or approaching its due date. No exact alarm permission; Android may delay delivery.",14,a.MUTED));
        Switch enabled=new Switch(a);enabled.setText("Enable bill reminders");enabled.setChecked(prefs.getBoolean(ENABLED,false));a.wide(root,enabled);
        final int[] minute={Math.max(0,Math.min(1439,prefs.getInt(MINUTE,480)))};
        Button time=a.button("",false);Runnable label=()->time.setText("Around "+LocalTime.of(minute[0]/60,minute[0]%60).format(DateTimeFormatter.ofPattern(android.text.format.DateFormat.is24HourFormat(a)?"HH:mm":"h:mm a")));label.run();a.wide(root,time);time.setOnClickListener(v->new TimePickerDialog(a,(d,h,m)->{minute[0]=h*60+m;label.run();},minute[0]/60,minute[0]%60,android.text.format.DateFormat.is24HourFormat(a)).show());
        Spinner lead=new Spinner(a);lead.setAdapter(new ArrayAdapter<String>(a,android.R.layout.simple_spinner_dropdown_item,new String[]{"On due date","1 day before","3 days before","7 days before"}));int[] days={0,1,3,7};int selected=2;for(int i=0;i<days.length;i++)if(days[i]==prefs.getInt(LEAD,3))selected=i;lead.setSelection(selected);a.label(root,"REMINDER WINDOW",lead);
        root.addView(a.text("Notification contains only a general reminder, not merchant names or amounts.",12,a.MUTED));
        new AlertDialog.Builder(a).setTitle("Bill reminders").setView(root).setNegativeButton("Cancel",null).setPositiveButton("Save",(d,w)->{
            prefs.edit().putInt(MINUTE,minute[0]).putInt(LEAD,days[lead.getSelectedItemPosition()]).apply();
            if(!enabled.isChecked()){disable(a);return;}
            channel(a);
            if(Build.VERSION.SDK_INT>=33&&a.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED){a.requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},PERMISSION);return;}
            if(!allowed(a)){disable(a);Toast.makeText(a,"Enable FW Spend notifications in Android settings first.",Toast.LENGTH_LONG).show();return;}
            prefs.edit().putBoolean(ENABLED,true).apply();schedule(a);Toast.makeText(a,"Bill reminders enabled",Toast.LENGTH_SHORT).show();
        }).show();
    }
    static void permissionResult(Context c){if(allowed(c)){prefs(c).edit().putBoolean(ENABLED,true).apply();channel(c);schedule(c);Toast.makeText(c,"Bill reminders enabled",Toast.LENGTH_SHORT).show();}else{disable(c);Toast.makeText(c,"Bill reminders remain off",Toast.LENGTH_SHORT).show();}}
    @Override public void onReceive(Context context,Intent intent){
        Context c=context.getApplicationContext();
        if(!ACTION.equals(intent.getAction())){schedule(c);return;}
        if(!prefs(c).getBoolean(ENABLED,false)||!allowed(c)){schedule(c);return;}
        PendingResult result=goAsync();new Thread(()->{
            try{
                LocalDate today=LocalDate.now();if(today.toString().equals(prefs(c).getString(LAST,"")))return;
                LocalDate through=today.plusDays(Math.max(0,Math.min(7,prefs(c).getInt(LEAD,3))));int count=0;
                try(MainActivity.Store store=new MainActivity.Store(c);Cursor rows=store.getReadableDatabase().rawQuery("SELECT due FROM plans WHERE kind=2 AND done=0",null)){while(rows.moveToNext()){try{if(!LocalDate.parse(rows.getString(0)).isAfter(through))count++;}catch(Exception ignored){}}}
                if(count>0&&prefs(c).getBoolean(ENABLED,false)&&allowed(c)){
                    channel(c);PendingIntent open=PendingIntent.getActivity(c,NOTICE,new Intent(c,MainActivity.class).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
                    Notification n=new Notification.Builder(c,CHANNEL).setSmallIcon(R.drawable.ic_settings).setContentTitle("FW Spend · Bills").setContentText("You have unpaid bills due or approaching. Open Spend to review.").setVisibility(Notification.VISIBILITY_PRIVATE).setContentIntent(open).setAutoCancel(true).build();
                    c.getSystemService(NotificationManager.class).notify(NOTICE,n);prefs(c).edit().putString(LAST,today.toString()).apply();
                }
            }catch(Exception ignored){}finally{try{schedule(c);}finally{result.finish();}}
        },"fw-bill-check").start();
    }
}
