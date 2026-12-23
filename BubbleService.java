package com.meyer.unified;
import android.app.*; import android.content.*; import android.graphics.*; import android.os.*;
import android.provider.Settings; import android.view.*; import android.widget.*;
import org.json.*;
public class BubbleService extends Service{
 static BubbleService inst; WindowManager wm; TextView tv; View view;
 public IBinder onBind(Intent i){return null;}
 static void show(Context c){try{c.startService(new Intent(c,BubbleService.class));}catch(Exception e){}}
 static void hide(Context c){try{c.stopService(new Intent(c,BubbleService.class));}catch(Exception e){}}
 static void update(Context c){if(inst!=null)inst.refresh();}
 public int onStartCommand(Intent i,int f,int id){refresh();return START_STICKY;}
 public void onCreate(){super.onCreate();inst=this;
  if(Build.VERSION.SDK_INT>=26){NotificationManager nm=(NotificationManager)getSystemService(NOTIFICATION_SERVICE);
   nm.createNotificationChannel(new NotificationChannel("sender","Meyer Life Sender",NotificationManager.IMPORTANCE_LOW));}
  Notification n=new Notification.Builder(this,Build.VERSION.SDK_INT>=26?"sender":null)
   .setContentTitle("Meyer Life — السندر").setContentText("الإرسال شغال في الخلفية")
   .setSmallIcon(android.R.drawable.sym_action_chat).build();
  try{if(Build.VERSION.SDK_INT>=29)startForeground(7,n,android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);else startForeground(7,n);}catch(Exception e){try{startForeground(7,n);}catch(Exception e2){}}
  if(Build.VERSION.SDK_INT>=23&&!Settings.canDrawOverlays(this)){refresh();return;}
  wm=(WindowManager)getSystemService(WINDOW_SERVICE);
  tv=new TextView(this);tv.setTextColor(Color.parseColor("#F2F6FC"));tv.setTextSize(13);
  tv.setPadding(28,18,28,18);tv.setMaxWidth(760);
  android.graphics.drawable.GradientDrawable bg=new android.graphics.drawable.GradientDrawable();
  bg.setColor(Color.parseColor("#0F161C"));bg.setCornerRadius(36);
  bg.setStroke(3,Color.parseColor("#96BDF6"));tv.setBackground(bg);
  tv.setOnClickListener(new View.OnClickListener(){public void onClick(View v){
   if(SenderEngine.running(BubbleService.this))SenderEngine.stop(BubbleService.this,"وقفته من الفقاعة");
   Intent i=new Intent(BubbleService.this,MainActivity.class);
   i.putExtra("section","sender");i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);startActivity(i);}});
  WindowManager.LayoutParams lp=new WindowManager.LayoutParams(
   WindowManager.LayoutParams.WRAP_CONTENT,WindowManager.LayoutParams.WRAP_CONTENT,
   Build.VERSION.SDK_INT>=26?WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY:WindowManager.LayoutParams.TYPE_PHONE,
   WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,PixelFormat.TRANSLUCENT);
  lp.gravity=Gravity.TOP|Gravity.START;lp.x=24;lp.y=180;
  view=tv;try{wm.addView(view,lp);}catch(Exception e){}
  refresh();}
 void refresh(){if(tv==null)return;
  String t;try{JSONObject st=SenderEngine.state(this);
   JSONObject cur=st.optJSONObject("current");JSONObject nxt=st.optJSONObject("next");
   t=(st.optBoolean("running")?"▶ بيبعت":"⏸ واقف")+" · "+st.optInt("idx")+"/"+st.optInt("queue")
     +" · النهاردة "+st.optInt("sentToday")+"/"+st.optInt("cap")+"\n"
     +(cur!=null?("دلوقتي: "+cur.optString("name",cur.optString("number"))+" · "+cur.optString("tier")+"\n"):"")
     +(nxt!=null?("اللي بعده: "+nxt.optString("name",nxt.optString("number"))+"\n"):"")
     +st.optString("last")+"\nدوس للإيقاف";
  }catch(Exception e){t="Meyer Life Sender";}
  final String ft=t;
  new Handler(Looper.getMainLooper()).post(new Runnable(){public void run(){if(tv!=null)tv.setText(ft);}});}
 public void onDestroy(){inst=null;try{if(view!=null&&wm!=null)wm.removeView(view);}catch(Exception e){}super.onDestroy();}
}
