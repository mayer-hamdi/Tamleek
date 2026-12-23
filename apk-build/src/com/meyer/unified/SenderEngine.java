package com.meyer.unified;
import android.content.*; import android.net.Uri; import android.os.*;
import org.json.*; import java.io.*; import java.net.*; import java.text.SimpleDateFormat; import java.util.*;
public class SenderEngine {
 static SharedPreferences p(Context c){return c.getSharedPreferences("meyer_sender",Context.MODE_PRIVATE);}
 static String today(){return new SimpleDateFormat("yyyy-MM-dd",Locale.US).format(new Date());}
 static int sentToday(Context c){SharedPreferences p=p(c);return today().equals(p.getString("day",""))?p.getInt("day_count",0):0;}
 static boolean running(Context c){return p(c).getBoolean("running",false);}
 static final String WA="com.whatsapp", W4B="com.whatsapp.w4b";
 static String waPackage(Context c){String v=p(c).getString("wa_package","");
  if(W4B.equals(v)||WA.equals(v))return v;
  return isInstalled(c,W4B)&&!isInstalled(c,WA)?W4B:WA;}
 static String waName(String pkg){return W4B.equals(pkg)?"واتساب بيزنس":"واتساب عادي";}
 static void setWaPackage(Context c,String pkg){
  if(!W4B.equals(pkg)&&!WA.equals(pkg))return;
  p(c).edit().putString("wa_package",pkg)
   .putString("last","الإرسال من "+waName(pkg)).apply();}
 static JSONArray queue(Context c){try{return new JSONArray(p(c).getString("queue","[]"));}catch(Exception e){return new JSONArray();}}
 static String enc(String s){try{return URLEncoder.encode(s==null?"":s,"UTF-8");}catch(Exception e){return "";}}
 static String digits(String s){return s==null?"":s.replaceAll("[^0-9]","");}
 static void setQueue(Context c,String json){
  try{JSONArray in=new JSONArray(json),out=new JSONArray();Set<String> seen=new HashSet<>();
   Set<String> sent=p(c).getStringSet("sent_before",new HashSet<String>());
   Set<String> blocked=p(c).getStringSet("blocked",new HashSet<String>());
   int skipped=0;
   for(int i=0;i<in.length();i++){JSONObject o=in.getJSONObject(i);
    String n=digits(o.optString("number",o.optString("phone",o.optString("mobile",""))));
    if(n.isEmpty()||seen.contains(n)||sent.contains(n)||blocked.contains(n)){skipped++;continue;}
    seen.add(n);o.put("number",n);out.put(o);}
   p(c).edit().putString("queue",out.toString()).putInt("idx",0).putInt("skipped",skipped).apply();
  }catch(Exception e){}
 }
 static JSONObject state(Context c){
  JSONObject o=new JSONObject();try{
   o.put("running",running(c));o.put("queue",queue(c).length());o.put("idx",p(c).getInt("idx",0));
   o.put("sentToday",sentToday(c));o.put("cap",p(c).getInt("cap",50));
   o.put("skipped",p(c).getInt("skipped",0));o.put("leads",new LeadsDb(c).total());
   o.put("last",p(c).getString("last",""));o.put("accessibility",SenderAccessibility.connected);
   String wa=waPackage(c);o.put("wa",wa);o.put("waName",waName(wa));
   o.put("waInstalled",isInstalled(c,WA));o.put("w4bInstalled",isInstalled(c,W4B));
   o.put("overlay",Build.VERSION.SDK_INT<23||android.provider.Settings.canDrawOverlays(c));
  }catch(Exception e){} return o;
 }
 static void start(Context c,String message,int cap,int delaySec){
  p(c).edit().putBoolean("running",true).putString("message",message)
   .putInt("cap",cap>0?cap:50).putInt("delay",Math.max(8,delaySec)).apply();
  BubbleService.show(c); next(c);
 }
 static void stop(Context c,String why){
  p(c).edit().putBoolean("running",false).putString("last",why==null?"واقف":why).apply();
  BubbleService.hide(c);
 }
 static void next(final Context c){
  if(!running(c))return;
  if(sentToday(c)>=p(c).getInt("cap",50)){stop(c,"وصلت لحد النهاردة");return;}
  JSONArray q=queue(c);int idx=p(c).getInt("idx",0);
  if(idx>=q.length()){stop(c,"الطابور خلص");return;}
  try{JSONObject lead=q.getJSONObject(idx);String num=lead.getString("number");
   p(c).edit().putString("current",num).putLong("opened_at",System.currentTimeMillis())
    .putBoolean("clicked",false).putString("last","فاتح شات "+num).apply();
   String msg=p(c).getString("message","");String wa=waPackage(c);
   if(!isInstalled(c,wa)){stop(c,waName(wa)+" مش متثبت على الجهاز");return;}
   Intent i=new Intent(Intent.ACTION_VIEW,Uri.parse("https://wa.me/"+num+"?text="+enc(msg)));
   i.setPackage(wa);
   i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);c.startActivity(i);
   BubbleService.update(c);
   new Handler(Looper.getMainLooper()).postDelayed(new Runnable(){public void run(){
    if(running(c)&&!p(c).getBoolean("clicked",false)){
     // timeout: skip this lead, do not mark sent
     p(c).edit().putInt("idx",p(c).getInt("idx",0)+1).putString("last","ما اتبعتش، عدّينا اللي بعده").apply();
     next(c);}
   }},25000);
  }catch(Exception e){stop(c,"غلطة: "+e.getMessage());}
 }
 static boolean isInstalled(Context c,String pkg){try{c.getPackageManager().getPackageInfo(pkg,0);return true;}catch(Exception e){return false;}}
 static void onSendClicked(final Context c){
  if(!running(c)||p(c).getBoolean("clicked",false))return;
  String num=p(c).getString("current","");
  Set<String> sent=new HashSet<>(p(c).getStringSet("sent_before",new HashSet<String>()));
  sent.add(num);
  int dc=sentToday(c)+1;
  p(c).edit().putBoolean("clicked",true).putStringSet("sent_before",sent)
   .putString("day",today()).putInt("day_count",dc)
   .putInt("idx",p(c).getInt("idx",0)+1).putString("last","اتبعت لـ "+num).apply();
  BubbleService.update(c);
  int delay=p(c).getInt("delay",20)*1000;
  new Handler(Looper.getMainLooper()).postDelayed(new Runnable(){public void run(){next(c);}},delay);
 }
 static void manualOpen(Context c,String num,String msg){
  String wa=waPackage(c);
  if(!isInstalled(c,wa)){p(c).edit().putString("last",waName(wa)+" مش متثبت على الجهاز").apply();return;}
  Intent i=new Intent(Intent.ACTION_VIEW,Uri.parse("https://wa.me/"+digits(num)+"?text="+enc(msg)));
  i.setPackage(wa);
  i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);c.startActivity(i);
 }
 static void markSent(Context c,String num){
  Set<String> sent=new HashSet<>(p(c).getStringSet("sent_before",new HashSet<String>()));
  sent.add(digits(num));
  p(c).edit().putStringSet("sent_before",sent).putString("day",today())
   .putInt("day_count",sentToday(c)+1).apply();
 }
}
