package com.meyer.unified;
import android.app.*;
import android.content.*;
import android.os.Build;
import org.json.JSONObject;
import java.util.Iterator;
public class ReminderReceiver extends BroadcastReceiver {
    public static void schedule(Context ctx,String key,String title,long when){
        SharedPreferences p=ctx.getSharedPreferences("meyer_reminders",Context.MODE_PRIVATE);
        try{ JSONObject o=new JSONObject(p.getString("all","{}"));
            JSONObject r=new JSONObject(); r.put("title",title); r.put("when",when); o.put(key,r);
            p.edit().putString("all",o.toString()).apply(); }catch(Exception ignored){}
        arm(ctx,key,title,when);
    }
    public static void cancel(Context ctx,String key){
        SharedPreferences p=ctx.getSharedPreferences("meyer_reminders",Context.MODE_PRIVATE);
        try{ JSONObject o=new JSONObject(p.getString("all","{}")); o.remove(key);
            p.edit().putString("all",o.toString()).apply(); }catch(Exception ignored){}
        AlarmManager am=(AlarmManager)ctx.getSystemService(Context.ALARM_SERVICE);
        if(am!=null) am.cancel(pending(ctx,key,""));
    }
    static PendingIntent pending(Context ctx,String key,String title){
        Intent i=new Intent(ctx,ReminderReceiver.class).setAction("com.meyer.unified.REMINDER")
            .putExtra("key",key).putExtra("title",title);
        return PendingIntent.getBroadcast(ctx,key.hashCode(),i,
            PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
    }
    static void arm(Context ctx,String key,String title,long when){
        if(when<=System.currentTimeMillis()) return;
        AlarmManager am=(AlarmManager)ctx.getSystemService(Context.ALARM_SERVICE);
        if(am==null) return;
        PendingIntent pi=pending(ctx,key,title);
        try{
            if(Build.VERSION.SDK_INT>=31 && !am.canScheduleExactAlarms())
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,when,pi);
            else if(Build.VERSION.SDK_INT>=23)
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,when,pi);
            else am.setExact(AlarmManager.RTC_WAKEUP,when,pi);
        }catch(Exception e){ try{am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,when,pi);}catch(Exception ignored){} }
    }
    @Override public void onReceive(Context ctx,Intent intent){
        if(Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())){
            SharedPreferences p=ctx.getSharedPreferences("meyer_reminders",Context.MODE_PRIVATE);
            try{ JSONObject o=new JSONObject(p.getString("all","{}"));
                Iterator<String> it=o.keys();
                while(it.hasNext()){ String k=it.next(); JSONObject r=o.getJSONObject(k);
                    arm(ctx,k,r.optString("title","مهمة"),r.optLong("when",0)); }
            }catch(Exception ignored){}
            return;
        }
        String title=intent.getStringExtra("title"); if(title==null) title="مهمة";
        NotificationManager nm=(NotificationManager)ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if(nm==null) return;
        if(Build.VERSION.SDK_INT>=26){
            NotificationChannel ch=new NotificationChannel("meyer_life","Meyer Life",NotificationManager.IMPORTANCE_HIGH);
            ch.setDescription("تنبيهات Meyer Life"); nm.createNotificationChannel(ch);
        }
        Intent open=new Intent(ctx,MainActivity.class).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi=PendingIntent.getActivity(ctx,9002,open,
            PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b=Build.VERSION.SDK_INT>=26
            ? new Notification.Builder(ctx,"meyer_life") : new Notification.Builder(ctx);
        b.setSmallIcon(android.R.drawable.ic_lock_idle_lock).setContentTitle("Meyer Life ⏰")
         .setContentText(title).setContentIntent(pi).setAutoCancel(true);
        try{ nm.notify((int)(System.currentTimeMillis()%100000),b.build()); }catch(Exception ignored){}
    }
}
