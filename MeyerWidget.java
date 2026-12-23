package com.meyer.unified;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.StrikethroughSpan;
import android.view.View;
import android.widget.RemoteViews;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.Calendar;
import java.util.concurrent.TimeUnit;
public class MeyerWidget extends AppWidgetProvider {
    public static final String ACTION_TOGGLE = "com.meyer.unified.WIDGET_TOGGLE";
    public static void updateAll(Context ctx){
        AppWidgetManager m=AppWidgetManager.getInstance(ctx);
        int[] ids=m.getAppWidgetIds(new ComponentName(ctx,MeyerWidget.class));
        for(int id:ids) update(ctx,m,id);
    }
    static int rid(Context c,String n){ return c.getResources().getIdentifier(n,"id",c.getPackageName()); }
    static void update(Context ctx,AppWidgetManager m,int id){
        String pkg=ctx.getPackageName();
        RemoteViews v=new RemoteViews(pkg,ctx.getResources().getIdentifier("widget_meyer","layout",pkg));
        Calendar start=Calendar.getInstance(); start.set(2026,11,23,0,0,0); start.set(Calendar.MILLISECOND,0);
        Calendar now=Calendar.getInstance(); now.set(Calendar.HOUR_OF_DAY,0); now.set(Calendar.MINUTE,0);
        now.set(Calendar.SECOND,0); now.set(Calendar.MILLISECOND,0);
        long day=TimeUnit.MILLISECONDS.toDays(now.getTimeInMillis()-start.getTimeInMillis())+1;
        v.setTextViewText(rid(ctx,"widget_day"), day<1 ? "الرود ماب تبدأ 23 ديسمبر 2026" : "يوم "+day+" من 742 في الرود ماب"+(day<=28?" · تدريبات عملية":""));
        SharedPreferences p=ctx.getSharedPreferences("meyer_widget",Context.MODE_PRIVATE);
        JSONArray arr; try{ arr=new JSONArray(p.getString("tasks_json","[]")); }catch(Exception e){ arr=new JSONArray(); }
        for(int i=0;i<8;i++){
            int row=rid(ctx,"row"+i), check=rid(ctx,"check"+i), task=rid(ctx,"task"+i);
            if(i>=arr.length()){
                v.setViewVisibility(row, i==0?View.VISIBLE:View.GONE);
                if(i==0){ v.setTextViewText(check,""); v.setTextViewText(task,"افتح التطبيق عشان مهامك تظهر هنا"); }
                continue;
            }
            v.setViewVisibility(row,View.VISIBLE);
            JSONObject t=arr.optJSONObject(i); if(t==null) continue;
            boolean done=t.optBoolean("done",false); String text=t.optString("text","");
            v.setTextViewText(check, done?"☑":"☐");
            if(done){ SpannableString ss=new SpannableString(text);
                ss.setSpan(new StrikethroughSpan(),0,text.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                v.setTextViewText(task,ss);
            } else v.setTextViewText(task,text);
            Intent ti=new Intent(ctx,MeyerWidget.class).setAction(ACTION_TOGGLE).putExtra("index",i);
            v.setOnClickPendingIntent(check,PendingIntent.getBroadcast(ctx,1000+i,ti,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE));
            Intent oi=new Intent(ctx,MainActivity.class).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra("section",t.optString("section","daily")).putExtra("taskId",t.optString("id","")).putExtra("date",t.optString("date",""));
            v.setOnClickPendingIntent(task,PendingIntent.getActivity(ctx,2000+i,oi,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE));
        }
        Intent home=new Intent(ctx,MainActivity.class).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
        v.setOnClickPendingIntent(rid(ctx,"widget_title"),PendingIntent.getActivity(ctx,3000,home,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE));
        m.updateAppWidget(id,v);
    }
    @Override public void onReceive(Context ctx,Intent intent){
        super.onReceive(ctx,intent);
        if(ACTION_TOGGLE.equals(intent.getAction())){
            int idx=intent.getIntExtra("index",-1); if(idx<0) return;
            SharedPreferences p=ctx.getSharedPreferences("meyer_widget",Context.MODE_PRIVATE);
            try{
                JSONArray arr=new JSONArray(p.getString("tasks_json","[]"));
                if(idx>=arr.length()) return;
                JSONObject t=arr.getJSONObject(idx);
                boolean done=!t.optBoolean("done",false); t.put("done",done);
                JSONArray pending; try{ pending=new JSONArray(p.getString("pending","[]")); }catch(Exception e){ pending=new JSONArray(); }
                JSONObject act=new JSONObject();
                act.put("src",t.optString("src","daily")); act.put("date",t.optString("date",""));
                act.put("id",t.optString("id","")); act.put("done",done); pending.put(act);
                p.edit().putString("tasks_json",arr.toString()).putString("pending",pending.toString()).apply();
            }catch(Exception ignored){}
            updateAll(ctx);
        }
    }
    @Override public void onUpdate(Context ctx,AppWidgetManager m,int[] ids){ for(int id:ids) update(ctx,m,id); }
}
