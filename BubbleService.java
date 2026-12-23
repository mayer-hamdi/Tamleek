package com.meyer.unified;
import android.app.*; import android.content.*; import android.graphics.*; import android.os.*;
import android.provider.Settings; import android.view.*; import android.widget.*;
public class BubbleService extends Service{
 static BubbleService inst; WindowManager wm; TextView tv; View view;
 public IBinder onBind(Intent i){return null;}
 static void show(Context c){try{
  if(Build.VERSION.SDK_INT>=23&&!Settings.canDrawOverlays(c))return;
  c.startService(new Intent(c,BubbleService.class));}catch(Exception e){}}
 static void hide(Context c){try{c.stopService(new Intent(c,BubbleService.class));}catch(Exception e){}}
 static void update(Context c){if(inst!=null)inst.refresh();}
 public void onCreate(){super.onCreate();inst=this;
  if(Build.VERSION.SDK_INT>=26){NotificationManager nm=(NotificationManager)getSystemService(NOTIFICATION_SERVICE);
   nm.createNotificationChannel(new NotificationChannel("sender","Meyer Life Sender",NotificationManager.IMPORTANCE_LOW));}
  Notification n=new Notification.Builder(this,Build.VERSION.SDK_INT>=26?"sender":null)
   .setContentTitle("Meyer Life — السندر شغال").setContentText("الإرسال شغال، دوس على الفقاعة للإيقاف")
   .setSmallIcon(android.R.drawable.sym_action_chat).build();
  try{startForeground(7,n);}catch(Exception e){}
  wm=(WindowManager)getSystemService(WINDOW_SERVICE);
  tv=new TextView(this);tv.setTextColor(Color.parseColor("#F2F6FC"));tv.setTextSize(13);
  tv.setPadding(28,18,28,18);
  android.graphics.drawable.GradientDrawable bg=new android.graphics.drawable.GradientDrawable();
  bg.setColor(Color.parseColor("#0F161C"));bg.setCornerRadius(36);
  bg.setStroke(3,Color.parseColor("#96BDF6"));tv.setBackground(bg);
  tv.setOnClickListener(new View.OnClickListener(){public void onClick(View v){
   SenderEngine.stop(BubbleService.this,"وقفته من الفقاعة");
   Intent i=new Intent(BubbleService.this,MainActivity.class);
   i.putExtra("section","sender");i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);startActivity(i);}});
  WindowManager.LayoutParams lp=new WindowManager.LayoutParams(
   WindowManager.LayoutParams.WRAP_CONTENT,WindowManager.LayoutParams.WRAP_CONTENT,
   Build.VERSION.SDK_INT>=26?WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY:WindowManager.LayoutParams.TYPE_PHONE,
   WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,PixelFormat.TRANSLUCENT);
  lp.gravity=Gravity.TOP|Gravity.START;lp.x=24;lp.y=180;
  view=tv;try{wm.addView(view,lp);}catch(Exception e){}
  refresh();}
 void refresh(){if(tv==null)return;final String t="Meyer Life ⏸ إيقاف\n"+
  SenderEngine.sentToday(this)+" النهاردة · "+SenderEngine.p(this).getString("last","");
  new Handler(Looper.getMainLooper()).post(new Runnable(){public void run(){tv.setText(t);}});}
 public void onDestroy(){inst=null;try{if(view!=null)wm.removeView(view);}catch(Exception e){}super.onDestroy();}
}
