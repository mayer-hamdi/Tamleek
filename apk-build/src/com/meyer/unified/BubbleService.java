package com.meyer.unified;
import android.app.*; import android.content.*; import android.graphics.*; import android.os.*;
import android.provider.Settings; import android.view.*; import android.widget.*;
import org.json.*;
public class BubbleService extends Service{
 static BubbleService inst; WindowManager wm; TextView tv; View view;
 WindowManager.LayoutParams lp; float downX,downY; int startX,startY; boolean moved;
 // While sending: PARTIAL_WAKE_LOCK always (CPU + timers + accessibility
 // keep working with the panel off / phone locked). The SCREEN_DIM lock +
 // FLAG_KEEP_SCREEN_ON dim overlay are ONLY for the normal on-screen mode:
 // in background (virtual display) mode the VD is ALWAYS_UNLOCKED in its
 // own power group, so holding the physical panel awake would defeat the
 // user's power-button lock for no reason. Released when sending stops.
 PowerManager.WakeLock screenLock,cpuLock; long lockAt=0,brightUntil=0;
 Handler tick=new Handler(Looper.getMainLooper());
 Runnable ticker=new Runnable(){public void run(){applyKeepAwake();
  tick.postDelayed(this,15000);}};
 Runnable scanner=new Runnable(){public void run(){
  if(SenderEngine.running(BubbleService.this))SenderAccessibility.scanNow();
  boolean mainWa=SenderEngine.mainWaForeground(BubbleService.this);
  String ph=SenderEngine.p(BubbleService.this).getString("phase","");
  boolean active="opening".equals(ph)||"waiting_send".equals(ph)||"verifying_send".equals(ph);
  // while the user is in WhatsApp, scan often enough to keep the
  // main-WA timestamp (and thus the keyboard-safe pause) refreshed
  tick.postDelayed(this,mainWa?1500:(active?750:1800));}};
 public IBinder onBind(Intent i){return null;}
 static void show(Context c){try{c.startService(new Intent(c,BubbleService.class));}catch(Exception e){}}
 static void hide(Context c){try{c.stopService(new Intent(c,BubbleService.class));}catch(Exception e){}}
 static void update(Context c){if(inst!=null)inst.refresh();}
 static boolean awakeHeld(){return inst!=null&&inst.screenLock!=null&&inst.screenLock.isHeld();}
 static boolean cpuHeld(){return inst!=null&&inst.cpuLock!=null&&inst.cpuLock.isHeld();}
 void applyKeepAwake(){
  boolean running=SenderEngine.running(this);
  boolean wantCpu=running;
  boolean want=running&&SenderEngine.keepAwake(this)&&!SenderVd.active(this);
  try{
   PowerManager pm=(PowerManager)getSystemService(POWER_SERVICE);
   if(screenLock==null){screenLock=pm.newWakeLock(
     PowerManager.SCREEN_DIM_WAKE_LOCK,"MeyerLife:SenderScreen");
    screenLock.setReferenceCounted(false);}
   if(cpuLock==null){cpuLock=pm.newWakeLock(
     PowerManager.PARTIAL_WAKE_LOCK,"MeyerLife:SenderCpu");
    cpuLock.setReferenceCounted(false);}
   // safety timeout, renewed hourly by the ticker while sending
   if(wantCpu&&(!cpuLock.isHeld()||System.currentTimeMillis()-lockAt>3600000)){
    cpuLock.acquire(6*3600000L);lockAt=System.currentTimeMillis();}
   if(!wantCpu&&cpuLock.isHeld())cpuLock.release();
   if(want&&!screenLock.isHeld())screenLock.acquire(6*3600000L);
   if(!want&&screenLock.isHeld())screenLock.release();
  }catch(Exception e){}
  if(view!=null&&lp!=null&&wm!=null){
   int before=lp.flags;float bright=lp.screenBrightness;
   if(want){lp.flags|=WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON;
    // dim, but a tap/drag on the bubble brightens for 90s so the phone
    // stays usable while sending; then it dims again on its own
    lp.screenBrightness=System.currentTimeMillis()<brightUntil?-1f:0.08f;
   }else{lp.flags&=~WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON;
    lp.screenBrightness=-1f;}
   if(lp.flags!=before||lp.screenBrightness!=bright){
    try{wm.updateViewLayout(view,lp);}catch(Exception e){}}
  }
 }
 public int onStartCommand(Intent i,int f,int id){refresh();return START_STICKY;}
 int dp(int v){return (int)(v*getResources().getDisplayMetrics().density);}
 public void onCreate(){super.onCreate();inst=this;
  if(Build.VERSION.SDK_INT>=26){NotificationManager nm=(NotificationManager)getSystemService(NOTIFICATION_SERVICE);
   nm.createNotificationChannel(new NotificationChannel("sender","Meyer Life Sender",NotificationManager.IMPORTANCE_LOW));}
  Notification n=new Notification.Builder(this,Build.VERSION.SDK_INT>=26?"sender":null)
   .setContentTitle("Meyer Life — السندر").setContentText("الإرسال شغال في الخلفية")
   .setSmallIcon(android.R.drawable.sym_action_chat).build();
  try{if(Build.VERSION.SDK_INT>=29)startForeground(7,n,android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);else startForeground(7,n);}catch(Exception e){try{startForeground(7,n);}catch(Exception e2){}}
  tick.postDelayed(ticker,15000);tick.postDelayed(scanner,750);applyKeepAwake();
  if(Build.VERSION.SDK_INT>=23&&!Settings.canDrawOverlays(this)){refresh();return;}
  wm=(WindowManager)getSystemService(WINDOW_SERVICE);
  // compact pill: status text + explicit stop button only
  LinearLayout box=new LinearLayout(this);box.setOrientation(LinearLayout.HORIZONTAL);
  box.setGravity(Gravity.CENTER_VERTICAL);box.setPadding(dp(10),dp(6),dp(6),dp(6));
  android.graphics.drawable.GradientDrawable bg=new android.graphics.drawable.GradientDrawable();
  bg.setColor(Color.parseColor("#E60F161C"));bg.setCornerRadius(dp(18));
  bg.setStroke(dp(1),Color.parseColor("#96BDF6"));box.setBackground(bg);
  tv=new TextView(this);tv.setTextColor(Color.parseColor("#F2F6FC"));tv.setTextSize(11);
  tv.setMaxWidth(dp(150));tv.setMaxLines(2);tv.setEllipsize(android.text.TextUtils.TruncateAt.END);
  box.addView(tv,new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT,LinearLayout.LayoutParams.WRAP_CONTENT));
  TextView stop=new TextView(this);stop.setText("⏹");stop.setTextSize(15);
  stop.setTextColor(Color.parseColor("#96BDF6"));stop.setGravity(Gravity.CENTER);
  stop.setPadding(dp(8),dp(4),dp(6),dp(4));
  stop.setOnClickListener(new View.OnClickListener(){public void onClick(View v){
   if(SenderEngine.running(BubbleService.this))SenderEngine.stop(BubbleService.this,"وقفته من زرار الفقاعة");
   refresh();}});
  box.addView(stop,new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT,LinearLayout.LayoutParams.WRAP_CONTENT));
  // drag anywhere on the pill; a plain tap opens the sender, never stops it
  box.setOnTouchListener(new View.OnTouchListener(){public boolean onTouch(View v,MotionEvent e){
   switch(e.getActionMasked()){
    case MotionEvent.ACTION_DOWN:
     downX=e.getRawX();downY=e.getRawY();startX=lp.x;startY=lp.y;moved=false;
     brightUntil=System.currentTimeMillis()+90000;applyKeepAwake();return true;
    case MotionEvent.ACTION_MOVE:
     int dx=(int)(e.getRawX()-downX),dy=(int)(e.getRawY()-downY);
     if(Math.abs(dx)>dp(6)||Math.abs(dy)>dp(6))moved=true;
     if(moved){lp.x=startX+dx;lp.y=startY+dy;
      try{wm.updateViewLayout(view,lp);}catch(Exception ex){}}
     return true;
    case MotionEvent.ACTION_UP:
     if(moved){getSharedPreferences("bubble",MODE_PRIVATE).edit().putInt("x",lp.x).putInt("y",lp.y).apply();}
     else{Intent i=new Intent(BubbleService.this,MainActivity.class);
      i.putExtra("section","sender");i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);startActivity(i);}
     return true;
   }
   return false;}});
  lp=new WindowManager.LayoutParams(
   WindowManager.LayoutParams.WRAP_CONTENT,WindowManager.LayoutParams.WRAP_CONTENT,
   Build.VERSION.SDK_INT>=26?WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY:WindowManager.LayoutParams.TYPE_PHONE,
   WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,PixelFormat.TRANSLUCENT);
  lp.gravity=Gravity.TOP|Gravity.START;
  SharedPreferences p=getSharedPreferences("bubble",MODE_PRIVATE);
  lp.x=p.getInt("x",dp(12));lp.y=p.getInt("y",dp(120));
  view=box;try{wm.addView(view,lp);}catch(Exception e){}
  refresh();}
 void refresh(){applyKeepAwake();if(tv==null)return;
  String t;try{JSONObject st=SenderEngine.state(this);
   JSONObject cur=st.optJSONObject("current");
   t=(st.optBoolean("running")?"▶ ":"⏸ ")+st.optInt("idx")+"/"+st.optInt("queue")
     +" · "+st.optInt("sentToday")+"/"+st.optInt("cap")
     +(cur!=null?("\n"+cur.optString("name",cur.optString("number"))):"");
  }catch(Exception e){t="Meyer Life Sender";}
  final String ft=t;
  new Handler(Looper.getMainLooper()).post(new Runnable(){public void run(){if(tv!=null)tv.setText(ft);}});}
 public void onDestroy(){tick.removeCallbacks(ticker);tick.removeCallbacks(scanner);
  try{if(screenLock!=null&&screenLock.isHeld())screenLock.release();}catch(Exception e){}
  try{if(cpuLock!=null&&cpuLock.isHeld())cpuLock.release();}catch(Exception e){}
  inst=null;try{if(view!=null&&wm!=null)wm.removeView(view);}catch(Exception e){}super.onDestroy();}
}
