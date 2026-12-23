package com.meyer.unified;
import android.content.*; import android.net.Uri; import android.os.*;
import org.json.*; import java.net.*; import java.text.SimpleDateFormat; import java.util.*;
public class SenderEngine {
 static SharedPreferences p(Context c){return c.getSharedPreferences("meyer_sender",Context.MODE_PRIVATE);}
 static String today(){return new SimpleDateFormat("yyyy-MM-dd",Locale.US).format(new Date());}
 static String nowTime(){return new SimpleDateFormat("HH:mm:ss",Locale.US).format(new Date());}
 static int sentToday(Context c){SharedPreferences p=p(c);return today().equals(p.getString("day",""))?p.getInt("day_count",0):0;}
 static boolean running(Context c){return p(c).getBoolean("running",false);}
 static boolean accessibilityEnabled(Context c){
  if(SenderAccessibility.connected)return true;
  try{String v=android.provider.Settings.Secure.getString(c.getContentResolver(),
    android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
   return v!=null&&v.contains(c.getPackageName()+"/"+SenderAccessibility.class.getName());
  }catch(Exception e){return false;}}
 static final String WA="com.whatsapp", W4B="com.whatsapp.w4b";
 static String waPackage(Context c){String v=p(c).getString("wa_package","");
  if(W4B.equals(v)||WA.equals(v))return v;
  return isInstalled(c,W4B)&&!isInstalled(c,WA)?W4B:WA;}
 static String waName(String pkg){return W4B.equals(pkg)?"واتساب بيزنس":"واتساب عادي";}
 static void setWaPackage(Context c,String pkg){
  if(!W4B.equals(pkg)&&!WA.equals(pkg))return;
  p(c).edit().putString("wa_package",pkg).putString("last","الإرسال من "+waName(pkg)).apply(); BubbleService.update(c);}
 static JSONArray queue(Context c){try{return new JSONArray(p(c).getString("queue","[]"));}catch(Exception e){return new JSONArray();}}
 static String enc(String s){try{return URLEncoder.encode(s==null?"":s,"UTF-8");}catch(Exception e){return "";}}
 static String digits(String s){return s==null?"":s.replaceAll("[^0-9]","");}
 static JSONObject leadAt(JSONArray q,int i){try{return i>=0&&i<q.length()?q.getJSONObject(i):null;}catch(Exception e){return null;}}
 static void setQueue(Context c,String json){setQueue(c,json,"");}
 static void setQueue(Context c,String json,String tier){
  try{JSONArray in=new JSONArray(json),out=new JSONArray();Set<String> seen=new HashSet<>();
   Set<String> sent=p(c).getStringSet("sent_before",new HashSet<String>());
   Set<String> blocked=p(c).getStringSet("blocked",new HashSet<String>());
   int skipped=0;
   for(int i=0;i<in.length();i++){JSONObject o=in.getJSONObject(i);
    String n=digits(o.optString("number",o.optString("phone",o.optString("mobile",""))));
    // never let a lead from another tier into this queue
    if(tier!=null&&!tier.isEmpty()&&!tier.equals(o.optString("tier",""))){skipped++;continue;}
    if(n.isEmpty()||seen.contains(n)||sent.contains(n)||blocked.contains(n)){skipped++;continue;}
    seen.add(n);o.put("number",n);out.put(o);}
   p(c).edit().putString("queue",out.toString()).putInt("idx",0).putInt("skipped",skipped)
    .remove("current").remove("current_lead").putBoolean("clicked",false).remove("opened_at")
    .putInt("gen",p(c).getInt("gen",0)+1)
    .putInt("batch_sent",0).putInt("batch_skipped",0).putInt("batch_nowa",0)
    .putString("queue_tier",tier==null?"":tier).putString("phase","ready").putString("last","الطابور جاهز من "+(tier==null||tier.isEmpty()?"التير المختار":tier)+": "+out.length()+" رقم").apply();
  }catch(Exception e){p(c).edit().putString("last","غلطة تجهيز الطابور: "+e.getMessage()).apply();}
 }
 // ---- daily report (persisted on device only) ----
 static JSONArray report(Context c,String date){
  try{return new JSONArray(p(c).getString("report_"+date,"[]"));}catch(Exception e){return new JSONArray();}}
 static void addReport(Context c,JSONObject lead,String status,String note){
  try{JSONArray a=report(c,today());JSONObject o=new JSONObject();
   o.put("ts",System.currentTimeMillis());o.put("time",nowTime());o.put("date",today());
   if(lead!=null){o.put("name",lead.optString("name",""));o.put("number",lead.optString("number",""));
    o.put("tier",lead.optString("tier",""));o.put("area",lead.optString("area",""));
    o.put("project",lead.optString("project",""));}
   o.put("source","الداتا المضمّنة في التطبيق");o.put("status",status);o.put("note",note==null?"":note);
   o.put("wa",waName(waPackage(c)));
   // de-dupe same number+status within a minute (double accessibility events)
   for(int i=Math.max(0,a.length()-3);i<a.length();i++){JSONObject x=a.getJSONObject(i);
    if(x.optString("number").equals(o.optString("number"))&&x.optString("status").equals(status)
       &&System.currentTimeMillis()-x.optLong("ts")<60000)return;}
   a.put(o);p(c).edit().putString("report_"+today(),a.toString()).apply();
  }catch(Exception e){}
 }
 static JSONArray reportSearch(Context c,String date,String q){
  JSONArray a=report(c,date),out=new JSONArray();String s=q==null?"":q.trim().toLowerCase(Locale.US);
  String sd=digits(s);
  for(int i=a.length()-1;i>=0;i--){try{JSONObject o=a.getJSONObject(i);
   if(s.isEmpty()||o.optString("name").toLowerCase(Locale.US).contains(s)
      ||o.optString("number").contains(sd.isEmpty()?s:sd)
      ||o.optString("tier").toLowerCase(Locale.US).contains(s))out.put(o);
  }catch(Exception e){}}
  return out;
 }
 static String reportCsv(Context c,String date){
  StringBuilder b=new StringBuilder("\ufeffالوقت,الاسم,الرقم,التير,المنطقة,المشروع,مصدر الداتا,الحالة,واتساب,ملاحظة\n");
  JSONArray a=report(c,date);
  for(int i=0;i<a.length();i++){try{JSONObject o=a.getJSONObject(i);
   String[] f={o.optString("time"),o.optString("name"),o.optString("number"),o.optString("tier"),
    o.optString("area"),o.optString("project"),o.optString("source"),o.optString("status"),
    o.optString("wa"),o.optString("note")};
   for(int j=0;j<f.length;j++){if(j>0)b.append(',');b.append('"').append(f[j].replace("\"","\"\"")).append('"');}
   b.append('\n');}catch(Exception e){}}
  return b.toString();
 }
 static JSONObject state(Context c){
  JSONObject o=new JSONObject();try{
   JSONArray q=queue(c);int idx=p(c).getInt("idx",0);
   o.put("running",running(c));o.put("queue",q.length());o.put("idx",idx);o.put("queueTier",p(c).getString("queue_tier",""));
   o.put("remaining",Math.max(0,q.length()-idx));
   o.put("sentToday",sentToday(c));o.put("cap",p(c).getInt("cap",50));
   o.put("skipped",p(c).getInt("skipped",0));o.put("leads",new LeadsDb(c).total());
   o.put("batchSent",p(c).getInt("batch_sent",0));
   o.put("batchSkipped",p(c).getInt("batch_skipped",0));
   o.put("batchNoWa",p(c).getInt("batch_nowa",0));
   o.put("phase",p(c).getString("phase",running(c)?"sending":"idle"));
   o.put("last",p(c).getString("last",""));o.put("accessibility",accessibilityEnabled(c));o.put("accessibilityConnected",SenderAccessibility.connected);
   JSONObject cur=leadAt(q,Math.min(idx,q.length()-1));
   // current = the one being sent (idx points at it while opening; after send idx advances)
   JSONObject cur2=null;try{String cs=p(c).getString("current_lead","");if(!cs.isEmpty())cur2=new JSONObject(cs);}catch(Exception e){}
   // stale current_lead from a previous queue/tier must never override queue[idx]
   String qt=p(c).getString("queue_tier","");
   if(cur2!=null&&(!running(c)||cur==null
      ||!digits(cur2.optString("number")).equals(digits(cur.optString("number")))
      ||(!qt.isEmpty()&&!qt.equals(cur2.optString("tier","")))))cur2=null;
   o.put("current",cur2!=null?cur2:(cur==null?JSONObject.NULL:cur));
   JSONObject nxt=leadAt(q,idx+1);
   o.put("next",nxt==null?JSONObject.NULL:nxt);
   JSONObject prv=leadAt(q,idx-1);o.put("prev",prv==null?JSONObject.NULL:prv);
   o.put("reportToday",report(c,today()).length());
   String wa=waPackage(c);o.put("wa",wa);o.put("waName",waName(wa));
   o.put("waInstalled",isInstalled(c,WA));o.put("w4bInstalled",isInstalled(c,W4B));
   o.put("overlay",Build.VERSION.SDK_INT<23||android.provider.Settings.canDrawOverlays(c));
  }catch(Exception e){} return o;
 }
 static void setPhase(Context c,String phase,String last){
  p(c).edit().putString("phase",phase).putString("last",last).apply();BubbleService.update(c);}
 static String start(Context c,String message,int cap,int delaySec){
  if(message==null||message.trim().isEmpty()){setPhase(c,"idle","اكتب الرسالة الأول");return "اكتب الرسالة الأول";}
  if(queue(c).length()==0||p(c).getInt("idx",0)>=queue(c).length()){
   setPhase(c,"idle","الطابور فاضي — اختار التير والعدد ودوس ابدأ، هيتجهز لوحده");
   return "الطابور فاضي";}
  String wa=waPackage(c);
  if(!isInstalled(c,wa)){setPhase(c,"idle",waName(wa)+" مش متثبت على الجهاز");return waName(wa)+" مش متثبت";}
  if(sentToday(c)>=(cap>0?cap:50)){
   String m="وصلت حد النهاردة: اتبعت "+sentToday(c)+" من "+(cap>0?cap:50)+" — زوّد «حد النهاردة» فوق "+sentToday(c)+" ودوس ابدأ تاني";
   setPhase(c,"idle",m);return m;}
  if(!accessibilityEnabled(c)){
   setPhase(c,"idle","فعّل Accessibility لخدمة Meyer Life Sender الأول، من غيرها مش هيعرف يدوس إرسال");
   return "Accessibility مش مفعلة — فعّلها من الزرار اللي فوق";}
  if(!SenderAccessibility.connected){
   String m="Accessibility مفعلة بس الخدمة لسه ما اتصلتش — اقفلها وفعّلها تاني من إعدادات Accessibility";
   setPhase(c,"idle",m);return m;}
  p(c).edit().putBoolean("running",true).putString("message",message)
   .putInt("cap",cap>0?cap:50).putInt("delay",Math.max(5,delaySec))
   .putString("phase","sending").putString("last","بدأ الإرسال…").apply();
  BubbleService.show(c);
  String err=next(c);
  if(err!=null)return err;
  return running(c)?"بدأ الإرسال — بيبعت دلوقتي":"ما بدأش: "+p(c).getString("last","");
 }
 static void stop(Context c,String why){
  p(c).edit().putBoolean("running",false).putInt("gen",p(c).getInt("gen",0)+1)
   .putString("phase","stopped").putString("last",why==null?"واقف":why).apply();
  BubbleService.update(c);
  new Handler(Looper.getMainLooper()).postDelayed(new Runnable(){public void run(){
   if(!running(c))BubbleService.hide(c);}},4000);
 }
 static void openChat(Context c,String num,String msg){
  String wa=waPackage(c);
  String[] urls={"https://wa.me/"+num+"?text="+enc(msg),
                 "https://api.whatsapp.com/send?phone="+num+"&text="+enc(msg)};
  Exception last=null;
  for(String u:urls){try{Intent i=new Intent(Intent.ACTION_VIEW,Uri.parse(u));
    i.setPackage(wa);i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);c.startActivity(i);return;}
   catch(Exception e){last=e;}}
  try{Intent i=new Intent(Intent.ACTION_VIEW,Uri.parse(urls[0]));
   i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);c.startActivity(i);}
  catch(Exception e){throw new RuntimeException(last!=null?last.getMessage():e.getMessage());}
 }
 static String next(final Context c){
  if(!running(c))return "الإرسال واقف";
  if(sentToday(c)>=p(c).getInt("cap",50)){String m="وصلت حد النهاردة: اتبعت "+sentToday(c)+" من "+p(c).getInt("cap",50)+" — زوّد «حد النهاردة» ودوس ابدأ تاني";stop(c,m);return m;}
  JSONArray q=queue(c);int idx=p(c).getInt("idx",0);
  if(idx>=q.length()){String m="الطابور خلص — اتبعت "+p(c).getInt("batch_sent",0)+" في الدفعة دي";stop(c,m);return m;}
  try{final JSONObject lead=q.getJSONObject(idx);final String num=lead.getString("number");
   final int gen=p(c).getInt("gen",0)+1;
   p(c).edit().putInt("gen",gen).putString("current",num).putString("current_lead",lead.toString())
    .putLong("opened_at",System.currentTimeMillis()).putBoolean("clicked",false)
    .putString("phase","opening")
    .putString("last","بيفتح شات "+lead.optString("name",num)+" ("+(idx+1)+"/"+q.length()+")").apply();
   BubbleService.show(c);BubbleService.update(c);
   openChat(c,num,p(c).getString("message",""));
   setPhase(c,"waiting_send","فاتح شات "+lead.optString("name",num)+" — مستني يدوس إرسال…");
   new Handler(Looper.getMainLooper()).postDelayed(new Runnable(){public void run(){
    if(running(c)&&p(c).getInt("gen",0)==gen&&!p(c).getBoolean("clicked",false)){
     // no send happened: likely no WhatsApp / dialog / chat didn't open
     addReport(c,lead,"اتخطى","الشات ما اتبعتش (مفيش واتساب أو ما فتحش)");
     p(c).edit().putInt("idx",p(c).getInt("idx",0)+1)
      .putInt("batch_skipped",p(c).getInt("batch_skipped",0)+1).apply();
     SenderAccessibility.pressBack();
     setPhase(c,"skipped","اتخطى "+lead.optString("name",num)+" — اللي بعده…");
     new Handler(Looper.getMainLooper()).postDelayed(new Runnable(){public void run(){next(c);}},1500);
    }}},20000);
   return null;
  }catch(Exception e){String m="غلطة فتح شات واتساب: "+e.getMessage();stop(c,m);return m;}
 }
 static boolean isInstalled(Context c,String pkg){try{c.getPackageManager().getPackageInfo(pkg,0);return true;}catch(Exception e){return false;}}
 static JSONObject currentLead(Context c){
  JSONObject ql=leadAt(queue(c),p(c).getInt("idx",0));
  try{String s=p(c).getString("current_lead","");if(!s.isEmpty()){JSONObject o=new JSONObject(s);
   if(ql!=null&&digits(o.optString("number")).equals(digits(ql.optString("number"))))return o;}}catch(Exception e){}
  return ql;
 }
 static void onSendClicked(final Context c){
  if(!running(c)||p(c).getBoolean("clicked",false))return;
  JSONObject lead=currentLead(c);String num=p(c).getString("current","");
  Set<String> sent=new HashSet<>(p(c).getStringSet("sent_before",new HashSet<String>()));
  sent.add(num);
  int dc=sentToday(c)+1;
  p(c).edit().putBoolean("clicked",true).putStringSet("sent_before",sent)
   .putString("day",today()).putInt("day_count",dc)
   .putInt("batch_sent",p(c).getInt("batch_sent",0)+1)
   .putInt("idx",p(c).getInt("idx",0)+1).apply();
  addReport(c,lead,"اتبعت","");
  String nm=lead!=null?lead.optString("name",num):num;
  setPhase(c,"sent_wait","اتبعت لـ "+nm+" ✓ — بيخرج من الشات…");
  // exit chat, wait the chosen delay, then next number
  new Handler(Looper.getMainLooper()).postDelayed(new Runnable(){public void run(){
   SenderAccessibility.pressBack();}},1200);
  int delay=p(c).getInt("delay",20)*1000;
  new Handler(Looper.getMainLooper()).postDelayed(new Runnable(){public void run(){next(c);}},Math.max(3000,delay));
 }
 static void onNoWhatsApp(final Context c){
  if(!running(c)||p(c).getBoolean("clicked",false))return;
  JSONObject lead=currentLead(c);
  p(c).edit().putBoolean("clicked",true)
   .putInt("idx",p(c).getInt("idx",0)+1)
   .putInt("batch_nowa",p(c).getInt("batch_nowa",0)+1)
   .putInt("batch_skipped",p(c).getInt("batch_skipped",0)+1).apply();
  addReport(c,lead,"مفيش واتساب","الرقم مش على واتساب");
  String nm=lead!=null?lead.optString("name",""):"";
  setPhase(c,"skipped","مفيش واتساب عند "+nm+" — اتخطى، اللي بعده…");
  new Handler(Looper.getMainLooper()).postDelayed(new Runnable(){public void run(){
   SenderAccessibility.pressBack();
   new Handler(Looper.getMainLooper()).postDelayed(new Runnable(){public void run(){next(c);}},1200);
  }},600);
 }
 static void skipCurrent(Context c){
  if(!running(c))return;
  JSONObject lead=currentLead(c);
  p(c).edit().putBoolean("clicked",true).putInt("gen",p(c).getInt("gen",0)+1)
   .putInt("idx",p(c).getInt("idx",0)+1)
   .putInt("batch_skipped",p(c).getInt("batch_skipped",0)+1).apply();
  addReport(c,lead,"اتخطى يدوي","");
  setPhase(c,"skipped","اتخطى يدوي — اللي بعده…");next(c);
 }
 static void goPrev(Context c){
  int idx=Math.max(0,p(c).getInt("idx",0)-1);
  p(c).edit().putInt("idx",idx).putInt("gen",p(c).getInt("gen",0)+1)
   .remove("current").remove("current_lead").putBoolean("clicked",false).apply();
  setPhase(c,running(c)?"sending":"ready","رجعنا للرقم اللي قبله");
  if(running(c))next(c);
 }
 static void goNext(Context c){skipCurrent(c);}
 static void manualOpen(Context c,String num,String msg){
  String wa=waPackage(c);
  if(!isInstalled(c,wa)){p(c).edit().putString("last",waName(wa)+" مش متثبت على الجهاز").apply();return;}
  openChat(c,digits(num),msg==null?"":msg);
 }
 static void markSent(Context c,String num){
  Set<String> sent=new HashSet<>(p(c).getStringSet("sent_before",new HashSet<String>()));
  sent.add(digits(num));
  p(c).edit().putStringSet("sent_before",sent).putString("day",today())
   .putInt("day_count",sentToday(c)+1).apply();
 }
}
