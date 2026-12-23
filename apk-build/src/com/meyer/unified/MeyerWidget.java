package com.meyer.unified;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.widget.RemoteViews;
import java.util.Calendar;
import java.util.concurrent.TimeUnit;
public class MeyerWidget extends AppWidgetProvider {
    public static void updateAll(Context ctx){
        AppWidgetManager m=AppWidgetManager.getInstance(ctx);
        int[] ids=m.getAppWidgetIds(new ComponentName(ctx,MeyerWidget.class));
        for(int id:ids) update(ctx,m,id);
    }
    static void update(Context ctx,AppWidgetManager m,int id){
        String pkg=ctx.getPackageName();
        int layout=ctx.getResources().getIdentifier("widget_meyer","layout",pkg);
        RemoteViews v=new RemoteViews(pkg,layout);
        Calendar start=Calendar.getInstance(); start.set(2026,11,23,0,0,0); start.set(Calendar.MILLISECOND,0);
        Calendar now=Calendar.getInstance(); now.set(Calendar.HOUR_OF_DAY,0); now.set(Calendar.MINUTE,0); now.set(Calendar.SECOND,0); now.set(Calendar.MILLISECOND,0);
        long day=TimeUnit.MILLISECONDS.toDays(now.getTimeInMillis()-start.getTimeInMillis())+1;
        String dayText = day<1 ? "الرود ماب تبدأ 23 ديسمبر 2026" : ("يوم "+day+" من 742 في الرود ماب"+(day<=28?" · تدريبات عملية":""));
        v.setTextViewText(ctx.getResources().getIdentifier("widget_day","id",pkg),dayText);
        SharedPreferences p=ctx.getSharedPreferences("meyer_widget",Context.MODE_PRIVATE);
        String tasks=p.getString("tasks","افتح التطبيق عشان مهامك تظهر هنا");
        v.setTextViewText(ctx.getResources().getIdentifier("widget_tasks","id",pkg),tasks);
        Intent i=new Intent(ctx,MainActivity.class); i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi=PendingIntent.getActivity(ctx,id,i,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        v.setOnClickPendingIntent(ctx.getResources().getIdentifier("widget_root","id",pkg),pi);
        m.updateAppWidget(id,v);
    }
    @Override public void onUpdate(Context ctx,AppWidgetManager m,int[] ids){ for(int id:ids) update(ctx,m,id); }
}
