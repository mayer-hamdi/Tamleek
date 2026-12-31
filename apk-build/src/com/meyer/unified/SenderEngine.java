package com.meyer.unified;
import android.content.*; import android.net.Uri; import android.os.*;
import org.json.*; import java.net.*; import java.text.SimpleDateFormat; import java.util.*;
public class SenderEngine {
 static SharedPreferences p(Context c){return c.getSharedPreferences("meyer_sender",Context.MODE_PRIVATE);}
 static String today(){return MeyerWidget.logicalTodayIso();} // day starts 06:00
 static String nowTime(){return new SimpleDateFormat("HH:mm:ss",Locale.US).format(new Date());}
 static int sentToday(Context c){SharedPreferences p=p(c);return today().equals(p.getString("day",""))?p.getInt("day_count",0):0;}
 static boolean running(Context c){return p(c).getBoolean("running",false);}
 // Keep the screen awake (dim) while sending: a locked screen pauses the
 // virtual display / WhatsApp and stops the batch. Default ON; user toggle
 // in the sender tab. BubbleService holds the actual wake locks + overlay
 // flags, and releases them the moment sending stops or the toggle goes off.
 static boolean keepAwake(Context c){return p(c).getBoolean("keep_awake",true);}
 // Phone locked (power button / timeout) or panel off?
 static boolean deviceLocked(Context c){
  try{android.app.KeyguardManager km=(android.app.KeyguardManager)
    c.getSystemService(Context.KEYGUARD_SERVICE);
   if(km!=null&&km.isKeyguardLocked())return true;}catch(Exception e){}
  try{android.os.PowerManager pm=(android.os.PowerManager)
    c.getSystemService(Context.POWER_SERVICE);
   if(pm!=null&&!pm.isInteractive())return true;}catch(Exception e){}
  return false;}
 // Background VD created with ALWAYS_UNLOCKED: sending may continue locked.
 static boolean canSendWhileLocked(Context c){
  return SenderVd.active(c)&&p(c).getBoolean("vd_always_unlocked",false);}
 // WhatsApp open on the MAIN display (user typing there): the batch must
 // fully pause -- no VD chat launches, no reopen, no accessibility press --
 // or every launch churns the same WhatsApp process and drops the user's
 // keyboard. The timestamp is refreshed by SenderAccessibility scans for
 // as long as WhatsApp stays in front, so a 4.5s window only expires after
 // the user actually leaves WhatsApp. A locked phone is NOT "WhatsApp in
 // front of the user": the WA window can stay focused under the keyguard
 // and refreshing the timestamp there paused locked sending forever.
 static boolean mainWaForeground(Context c){
  return !deviceLocked(c)
   &&System.currentTimeMillis()-p(c).getLong("main_wa_at",0)<4500;}
 static boolean batteryUnrestricted(Context c){
  try{android.os.PowerManager pm=(android.os.PowerManager)
    c.getSystemService(Context.POWER_SERVICE);
   return pm==null||pm.isIgnoringBatteryOptimizations(c.getPackageName());
  }catch(Exception e){return true;}}
 static boolean lockWaitScheduled=false;
 static void setKeepAwake(Context c,boolean on){
  p(c).edit().putBoolean("keep_awake",on)
   .putString("last",on?"في الإرسال العادي الشاشة هتفضل صاحية خافتة — وفي الخلفية اقفل الموبايل عادي والإرسال يكمل"
                       :"إبقاء الشاشة صاحية مقفول — في الإرسال العادي الشاشة ممكن تقفل وتوقف الإرسال").apply();
  if(on&&running(c))BubbleService.show(c);
  BubbleService.update(c);}
 static boolean accessibilityEnabled(Context c){
  if(SenderAccessibility.connected)return true;
  try{String v=android.provider.Settings.Secure.getString(c.getContentResolver(),
    android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
   return v!=null&&(v.contains(c.getPackageName()+"/"+SenderAccessibility.class.getName())||v.contains(c.getPackageName()+"/.SenderAccessibility"));
  }catch(Exception e){return false;}}
 static final String WA="com.whatsapp", W4B="com.whatsapp.w4b";
 static String waPackage(Context c){String v=p(c).getString("wa_package","");
  if(W4B.equals(v)||WA.equals(v))return v;
  return isInstalled(c,W4B)&&!isInstalled(c,WA)?W4B:WA;}
 static String waName(String pkg){return W4B.equals(pkg)?"واتساب بيزنس":"واتساب عادي";}
 static void setWaPackage(Context c,String pkg){
  if(!W4B.equals(pkg)&&!WA.equals(pkg))return;
  p(c).edit().putString("wa_package",pkg).putString("last","الإرسال من "+waName(pkg)).apply(); BubbleService.update(c);}
 static String queueCacheSrc=null; static JSONArray queueCache=null;
 static synchronized JSONArray queue(Context c){
  String src=p(c).getString("queue","[]");
  if(queueCache!=null&&src.equals(queueCacheSrc))return queueCache;
  try{queueCache=new JSONArray(src);}catch(Exception e){queueCache=new JSONArray();}
  queueCacheSrc=src;return queueCache;}
 static String enc(String s){try{return URLEncoder.encode(s==null?"":s,"UTF-8");}catch(Exception e){return "";}}
 static String digits(String s){return s==null?"":s.replaceAll("[^0-9]","");}
 // Numbers were stored as INTEGERs in the rebuilt DB, so leading zeros were
 // lost: Saudi mobiles 0502350829 arrived as 502350829 (9 digits) and the
 // VD launcher rejected them as "bad number", stopping the whole batch on
 // the first lead. Restore the country code; Egyptian 01... -> 201...
 static String normalizeNumber(String raw){
  String n=digits(raw);
  if(n.startsWith("00"))n=n.substring(2);
  if(n.length()==9&&n.startsWith("5"))return "966"+n;          // Saudi 05x
  if(n.length()==10&&n.startsWith("05"))return "966"+n.substring(1);
  if(n.length()==11&&n.startsWith("01"))return "20"+n.substring(1); // Egypt
  return n;}
 static boolean validNumber(String raw){
  String n=normalizeNumber(raw);
  if(n.length()<11||n.length()>13)return false;
  if(n.startsWith("966"))return n.length()==12;
  if(n.startsWith("965"))return n.length()==11;
  if(n.startsWith("20"))return n.length()==12;
  if(n.startsWith("971"))return n.length()==11||n.length()==12;
  return true;}
 static JSONObject leadAt(JSONArray q,int i){try{return i>=0&&i<q.length()?q.getJSONObject(i):null;}catch(Exception e){return null;}}
 static void setQueue(Context c,String json){setQueue(c,json,"");}
 static void setQueue(Context c,String json,String tier){
  try{JSONArray in=new JSONArray(json),out=new JSONArray();Set<String> seen=new HashSet<>();
   Set<String> sent=p(c).getStringSet("sent_before",new HashSet<String>());
   Set<String> blocked=p(c).getStringSet("blocked",new HashSet<String>());
   int skipped=0;
   for(int i=0;i<in.length();i++){JSONObject o=in.getJSONObject(i);
    String rawN=digits(o.optString("number",o.optString("phone",o.optString("mobile",""))));
    String n=normalizeNumber(rawN);
    // never let a lead from another tier into this queue
    if(tier!=null&&!tier.isEmpty()&&!tier.equals(o.optString("tier",""))){skipped++;continue;}
    if(!validNumber(n)||seen.contains(n)||sent.contains(n)||sent.contains(rawN)
       ||blocked.contains(n)||blocked.contains(rawN)){skipped++;continue;}
    seen.add(n);o.put("number",n);out.put(o);}
   p(c).edit().putString("queue",out.toString()).putInt("idx",0).putInt("skipped",skipped)
    .remove("current").remove("current_lead").putBoolean("clicked",false).remove("opened_at")
    .putInt("send_attempts",0).putLong("send_attempt_at",0).putBoolean("draft_seen",false)
    .putBoolean("chat_seen",false).putInt("watchdog_retries",0).putInt("identity_gen",-1).remove("launched_at")
    .putInt("gen",p(c).getInt("gen",0)+1)
    .putInt("batch_sent",0).putInt("batch_skipped",0).putInt("batch_nowa",0)
    .putString("queue_tier",tier==null?"":tier).putString("phase","ready").putString("last","الطابور جاهز من "+(tier==null||tier.isEmpty()?"التير المختار":tier)+": "+out.length()+" رقم").apply();
  }catch(Exception e){p(c).edit().putString("last","غلطة تجهيز الطابور: "+e.getMessage()).apply();}
 }
 // ---- daily report (persisted on device only) ----
 static String reportCacheKey=null,reportCacheSrc=null; static JSONArray reportCache=null;
 static synchronized JSONArray report(Context c,String date){
  String src=p(c).getString("report_"+date,"[]");
  if(reportCache!=null&&date.equals(reportCacheKey)&&src.equals(reportCacheSrc))return reportCache;
  try{reportCache=new JSONArray(src);}catch(Exception e){reportCache=new JSONArray();}
  reportCacheKey=date;reportCacheSrc=src;return reportCache;}
 static void addReport(Context c,JSONObject lead,String status,String note){
  try{JSONArray a=report(c,today());JSONObject o=new JSONObject();
   o.put("ts",System.currentTimeMillis());o.put("time",nowTime());o.put("date",today());
   if(lead!=null){o.put("name",lead.optString("name",""));o.put("number",lead.optString("number",""));
    o.put("tier",lead.optString("tier",""));o.put("area",lead.optString("area",""));
    o.put("project",lead.optString("project",""));}
   o.put("source","الداتا المضمّنة في التطبيق");o.put("status",status);
   o.put("note",(note==null?"":note)+(SenderVd.active(c)?" (إرسال في الخلفية)":""));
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
   // state() is a pure read: it must NEVER return null or start work.
   // (v4.25 returned null while the VD was not ready -> NPE in every
   //  @JavascriptInterface state()/vdSetup() -> "Error invoking vdSetup"
   //  and showSender() never ran, so enabled buttons never hid.)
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
   o.put("keepAwake",keepAwake(c));o.put("screenAwake",BubbleService.awakeHeld());
   o.put("cpuAwake",BubbleService.cpuHeld());o.put("deviceLocked",deviceLocked(c));
   o.put("canSendWhileLocked",canSendWhileLocked(c));
   o.put("diag",p(c).getString("diag","لسه مفيش فحص"));
   o.put("batteryUnrestricted",batteryUnrestricted(c));
   JSONObject vd=SenderVd.state(c);
   java.util.Iterator<String> vk=vd.keys();while(vk.hasNext()){String k=vk.next();o.put(k,vd.opt(k));}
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
   .putInt("cap",cap>0?cap:50).putInt("delay",Math.max(3,delaySec))
   .putString("phase","sending").putString("last","بدأ الإرسال…").apply();
  BubbleService.show(c);
  if(SenderVd.modeOn(c)){
   setPhase(c,"preparing","بيجهّز الشاشة الافتراضية للإرسال في الخلفية…");
   SenderVd.ensure(c,new Runnable(){public void run(){
     if(!running(c))return;
     SenderVd.setKeepAwake(c,true);
     setPhase(c,"sending",canSendWhileLocked(c)
       ?"بيبعت في الخلفية — اقفل الموبايل بزر الباور عادي والإرسال هيكمل"
       :"بيبعت في الخلفية — شاشتك حرة تستخدم الموبايل");
     next(c);}},
    new Runnable(){public void run(){
     if(!running(c))return;
     stop(c,"الإرسال في الخلفية ما بدأش: "+SenderVd.status+" — ما فتحناش واتساب قدامك. شغّل Shizuku (Wi-Fi + Wireless debugging) ووافق على الصلاحية ودوس ابدأ تاني");}});
   return "بيجهّز الإرسال في الخلفية…";
  }
  String err=next(c);
  if(err!=null)return err;
  return running(c)?"بدأ الإرسال — بيبعت دلوقتي":"ما بدأش: "+p(c).getString("last","");
 }
 static void stop(Context c,String why){
  // Suspend, don't tear the VD down: release() cleared the
  // always-unlocked capability and raced the next start, which then
  // paused as "cannot send while locked" or lost the display mid-batch.
  SenderVd.suspend(c);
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
  // Locked and this display cannot send while locked (normal mode, or the
  // VD fell back without ALWAYS_UNLOCKED): pause in place. Never open chats
  // behind the keyguard and never skip leads for being locked; resume by
  // itself once the phone is unlocked.
  if(deviceLocked(c)&&!canSendWhileLocked(c)){
   setPhase(c,"paused_locked","الموبايل مقفول — الإرسال واقف مؤقتًا وهيكمل لوحده لما تفتحه، مفيش ليد هيتخطى");
   if(!lockWaitScheduled){lockWaitScheduled=true;
    new Handler(Looper.getMainLooper()).postDelayed(new Runnable(){public void run(){
     lockWaitScheduled=false;if(running(c))next(c);}},10000);}
   return null;}
  if(sentToday(c)>=p(c).getInt("cap",50)){String m="وصلت حد النهاردة: اتبعت "+sentToday(c)+" من "+p(c).getInt("cap",50)+" — زوّد «حد النهاردة» ودوس ابدأ تاني";stop(c,m);return m;}
  // User is looking at WhatsApp on the main screen: launching the next
  // chat on the virtual display competes in the same WhatsApp process
  // and makes opening/using WhatsApp lag badly. Pause between leads
  // (current lead already finished) and resume by itself once they leave.
  if(SenderVd.active(c)&&mainWaForeground(c)){
   setPhase(c,"paused_whatsapp","واقف مؤقتًا عشان واتساب مفتوح قدامك — اكتب براحتك، هيكمل لوحده أول ما تخرج منه، مفيش ليد هيتخطى");
   if(!lockWaitScheduled){lockWaitScheduled=true;
    new Handler(Looper.getMainLooper()).postDelayed(new Runnable(){public void run(){
     lockWaitScheduled=false;if(running(c))next(c);}},1500);}
   return null;}
  JSONArray q=queue(c);int idx=p(c).getInt("idx",0);
  if(idx>=q.length()){String m="الطابور خلص — اتبعت "+p(c).getInt("batch_sent",0)+" في الدفعة دي";stop(c,m);return m;}
  // VD died mid-batch (Shizuku disconnected): stop with a clear reason.
  // openChatAuto would no-op in VD mode and the watchdog would then burn
  // the whole queue as "skipped" — never foreground, never skip leads.
  if(SenderVd.modeOn(c)&&!SenderVd.active(c)){String m="الإرسال في الخلفية وقف: الشاشة الافتراضية مش شغالة ("+SenderVd.status+") — وقفنا من غير ما نفتح واتساب قدامك ومن غير ما نتخطى أي رقم. شغّل Shizuku ودوس ابدأ تاني";stop(c,m);return m;}
  try{final JSONObject lead=q.getJSONObject(idx);
   final String num=normalizeNumber(lead.getString("number"));
   if(!validNumber(num)){
    // One malformed number must never stop the batch (v4.46: first lead
    // 502350829 killed the run). Skip just this lead and move on.
    addReport(c,lead,"اتخطى","رقم غير صالح: "+lead.optString("number"));
    p(c).edit().putInt("idx",idx+1)
     .putInt("batch_skipped",p(c).getInt("batch_skipped",0)+1).apply();
    setPhase(c,"skipped","اتخطى رقم غير صالح "+lead.optString("number")+" — اللي بعده…");
    new Handler(Looper.getMainLooper()).postDelayed(new Runnable(){public void run(){next(c);}},300);
    return null;}
   lead.put("number",num);
   // Re-check duplicate protection at open time, not only when the queue
   // was prepared: a queue can outlive the batch that sent this number
   // (stopped, resumed next day, goPrev), and reopening it with the text
   // plants a duplicate Draft under a message already sent.
   Set<String> sentBefore=p(c).getStringSet("sent_before",new HashSet<String>());
   Set<String> blockedNow=p(c).getStringSet("blocked",new HashSet<String>());
   if(sentBefore.contains(num)||blockedNow.contains(num)){
    addReport(c,lead,"اتبعت قبل كده","اتخطى عند الفتح — الرقم في سجل المبعوت/المحظور");
    p(c).edit().putInt("idx",idx+1)
     .putInt("batch_skipped",p(c).getInt("batch_skipped",0)+1).apply();
    setPhase(c,"skipped",lead.optString("name",num)+" اتبعتله قبل كده — اتخطى من غير ما نفتح الشات، اللي بعده…");
    new Handler(Looper.getMainLooper()).postDelayed(new Runnable(){public void run(){next(c);}},300);
    return null;}
   // Restarting after a Draft stop on this same lead: the composer may
   // already hold our text. Reopen payload-free and inspect/press the
   // existing draft; re-injecting the text is what created the duplicate
   // draft under an already-sent message.
   boolean resumeDraft=num.equals(p(c).getString("current",""))
    &&(p(c).getBoolean("draft_seen",false)||p(c).getInt("send_attempts",0)>0)
    &&!p(c).getBoolean("clicked",false);
   final int gen=p(c).getInt("gen",0)+1;
   p(c).edit().putInt("gen",gen).putString("current",num).putString("current_lead",lead.toString())
    .putLong("opened_at",System.currentTimeMillis()).putBoolean("clicked",false)
    .putInt("send_attempts",0).putLong("send_attempt_at",0).putBoolean("draft_seen",resumeDraft)
    .putBoolean("chat_seen",resumeDraft).putInt("watchdog_retries",0).putInt("identity_gen",-1).remove("launched_at")
    .putString("phase","opening")
    .putString("last","بيفتح شات "+lead.optString("name",num)+" ("+(idx+1)+"/"+q.length()+")").apply();
   BubbleService.show(c);BubbleService.update(c);
   if(resumeDraft)SenderImages.reopenChatAuto(c,num);
   else SenderImages.openChatAuto(c,num,p(c).getString("message",""));
   setPhase(c,"waiting_send",resumeDraft
     ?"بيكمل عند "+lead.optString("name",num)+" — بيفتح الشات من غير ما يزرع الرسالة تاني وبيتأكد من الـDraft…"
     :"فاتح شات "+lead.optString("name",num)+" — مستني يدوس إرسال…");
   new Handler(Looper.getMainLooper()).postDelayed(new Runnable(){public void run(){
    watchdog(c,gen,lead,num);}},SenderImages.openTimeoutMs(c));
   return null;
  }catch(Exception e){String m="غلطة فتح شات واتساب: "+e.getMessage();stop(c,m);return m;}
 }
 // "No send happened" watchdog. If the phone is locked and this display
 // cannot send while locked, the lead is NOT skipped: wait and re-check,
 // so a power-button press can never burn through the queue as skips.
 static void watchdog(final Context c,final int gen,final JSONObject lead,final String num){
  if(!running(c)||p(c).getInt("gen",0)!=gen||p(c).getBoolean("clicked",false))return;
  if(SenderVd.modeOn(c)&&!SenderVd.active(c)){stop(c,"الإرسال في الخلفية وقف: الشاشة الافتراضية مش شغالة ("+SenderVd.status+") — وقفنا من غير ما نفتح واتساب قدامك ومن غير ما نتخطى أي رقم. شغّل Shizuku ودوس ابدأ تاني");return;}
  if(deviceLocked(c)&&!canSendWhileLocked(c)){
   setPhase(c,"paused_locked","الموبايل مقفول — مستني تفتحه عشان يكمل من نفس الرقم، مفيش ليد هيتخطى");
   new Handler(Looper.getMainLooper()).postDelayed(new Runnable(){public void run(){
    watchdog(c,gen,lead,num);}},15000);
   return;}
  if(SenderVd.active(c)&&mainWaForeground(c)){
   // User is typing in WhatsApp: reopening the VD chat now drops their
   // keyboard. Wait without consuming a retry; scans keep verifying.
   setPhase(c,"paused_whatsapp","واقف مؤقتًا عشان واتساب مفتوح قدامك — هيكمل لوحده أول ما تخرج منه، مفيش ليد هيتخطى");
   new Handler(Looper.getMainLooper()).postDelayed(new Runnable(){public void run(){
    watchdog(c,gen,lead,num);}},3000);
   return;}
  if(deviceLocked(c)&&SenderVd.active(c)){
   // Locked: accessibility verification can go quiet under the keyguard
   // even on the always-unlocked VD. Give this lead a grace window
   // instead of burning watchdog retries and stopping the whole batch;
   // scans still press/verify meanwhile, and unlocking ends the wait.
   long since=p(c).getInt("locked_wait_gen",-1)==gen?p(c).getLong("locked_wait_at",0):0;
   if(since==0){since=System.currentTimeMillis();
    p(c).edit().putInt("locked_wait_gen",gen).putLong("locked_wait_at",since).apply();}
   long waited=(System.currentTimeMillis()-since)/1000;
   if(waited<45){
    SenderVd.pulse(c);
    setPhase(c,"paused_locked","الموبايل مقفول — مستني تأكيد الرسالة الحالية (مهلة قفل 45 ثانية، عدّى "+waited+" ثانية) ومش هيوقف الدفعة قبلها، هيكمل لوحده");
    new Handler(Looper.getMainLooper()).postDelayed(new Runnable(){public void run(){
     watchdog(c,gen,lead,num);}},15000);
    return;}}
  int retries=p(c).getInt("watchdog_retries",0);
  boolean draftSeen=p(c).getBoolean("draft_seen",false);
  int attempts=p(c).getInt("send_attempts",0);
  if((draftSeen||attempts>0||retries<1)&&retries<2){
   // A draft was seen (or send was pressed) but not verified: reopen the
   // SAME chat and keep trying. Never count it sent, never skip it --
   // skipping here is exactly how unsent Drafts piled up in the chat list.
   p(c).edit().putInt("watchdog_retries",retries+1).putLong("opened_at",System.currentTimeMillis())
    .remove("launched_at").apply();
   setPhase(c,"waiting_send",draftSeen||attempts>0
     ?"الرسالة لسه Draft — بيفتح نفس الشات تاني ويدوس إرسال ويتأكد…"
     :"الشات لسه ما ظهرش — بيحاول يفتحه تاني…");
   // NEVER reopen with the message once a draft/press exists: the text
   // may already have been sent, and re-inserting it sends it twice
   // (v4.37 duplicate). Reopen payload-free and inspect the entry.
   if(draftSeen||attempts>0)SenderImages.reopenChatAuto(c,num);
   else SenderImages.openChatAuto(c,num,p(c).getString("message",""));
   new Handler(Looper.getMainLooper()).postDelayed(new Runnable(){public void run(){
    watchdog(c,gen,lead,num);}},SenderImages.openTimeoutMs(c));
   return;}
  if(draftSeen||attempts>0){
   stop(c,"وقفنا عند "+lead.optString("name",num)+" — الرسالة لسه Draft وما اتأكدناش إنها اتبعتت، فما عدناهاش مبعوتة ولا تخطيناها. افتح الشات وابعتها يدوي أو دوس ابدأ تاني");
   return;}
  // no chat/draft ever seen: likely no WhatsApp / dialog / chat didn't open
  addReport(c,lead,"اتخطى","الشات ما اتبعتش (مفيش واتساب أو ما فتحش)");
  p(c).edit().putInt("idx",p(c).getInt("idx",0)+1)
   .putInt("batch_skipped",p(c).getInt("batch_skipped",0)+1).apply();
  SenderVd.pressBack(c);
  setPhase(c,"skipped","اتخطى "+lead.optString("name",num)+" — اللي بعده…");
  new Handler(Looper.getMainLooper()).postDelayed(new Runnable(){public void run(){next(c);}},700);
 }
 static boolean isInstalled(Context c,String pkg){try{c.getPackageManager().getPackageInfo(pkg,0);return true;}catch(Exception e){return false;}}
 static JSONObject currentLead(Context c){
  JSONObject ql=leadAt(queue(c),p(c).getInt("idx",0));
  try{String s=p(c).getString("current_lead","");if(!s.isEmpty()){JSONObject o=new JSONObject(s);
   if(ql!=null&&digits(o.optString("number")).equals(digits(ql.optString("number"))))return o;}}catch(Exception e){}
  return ql;
 }
 // A press on WhatsApp's send button is NOT proof of sending: ACTION_CLICK
 // can return true while the message stays as a Draft. Record the attempt;
 // SenderAccessibility only calls onSendClicked() after it sees the draft
 // gone from the entry field (verified), retrying the press meanwhile.
 static void onSendAttempt(Context c,String method){
  int a=p(c).getInt("send_attempts",0)+1;
  p(c).edit().putInt("send_attempts",a).putLong("send_attempt_at",System.currentTimeMillis())
   .putBoolean("draft_seen",true).apply();
  JSONObject lead=currentLead(c);String num=p(c).getString("current","");
  setPhase(c,"verifying_send","داس إرسال لـ "+(lead!=null?lead.optString("name",num):num)
   +" وبيتأكد إنها اتبعتت فعلًا… (محاولة "+a+")");}
 static void onDraftSeen(Context c){
  if(!p(c).getBoolean("draft_seen",false))
   p(c).edit().putBoolean("draft_seen",true).putBoolean("chat_seen",true).apply();}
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
  // In VD mode launch the next chat directly: pressBack only adds a
  // WhatsApp transition (lag) before the next launch replaces it anyway.
  if(!SenderVd.active(c))new Handler(Looper.getMainLooper()).postDelayed(new Runnable(){public void run(){
   SenderVd.pressBack(c);}},500);
  int delay=p(c).getInt("delay",8)*1000;
  new Handler(Looper.getMainLooper()).postDelayed(new Runnable(){public void run(){next(c);}},Math.max(2500,delay));
 }
 // The exact message is already a bubble in this chat and the composer
 // holds a duplicate draft of it (sent in an earlier batch / by hand, so
 // sent_before never learned it). Never press send: record it as sent
 // before, advance, and let the accessibility layer clear the draft.
 static void onAlreadySent(final Context c,boolean countAsSent,boolean draftCleared){
  if(!running(c)||p(c).getBoolean("clicked",false))return;
  JSONObject lead=currentLead(c);String num=p(c).getString("current","");
  Set<String> sent=new HashSet<>(p(c).getStringSet("sent_before",new HashSet<String>()));
  sent.add(num);
  SharedPreferences.Editor e=p(c).edit().putBoolean("clicked",true)
   .putStringSet("sent_before",sent).putInt("idx",p(c).getInt("idx",0)+1);
  if(countAsSent)e.putString("day",today()).putInt("day_count",sentToday(c)+1)
   .putInt("batch_sent",p(c).getInt("batch_sent",0)+1);
  else e.putInt("batch_skipped",p(c).getInt("batch_skipped",0)+1);
  e.apply();
  addReport(c,lead,"اتبعت قبل كده",draftCleared
    ?"الرسالة موجودة في الشات أصلًا — اتشالت المسودة المكررة وما اتبعتتش تاني"
    :"الرسالة موجودة في الشات أصلًا — ما اتبعتتش تاني، امسح المسودة من الشات يدوي");
  String nm=lead!=null?lead.optString("name",num):num;
  setPhase(c,"skipped",nm+" اتبعتله الرسالة دي قبل كده — ما بعتينهاش تاني"
   +(draftCleared?" وشيلنا المسودة المكررة":"، امسح المسودة من الشات")+"، اللي بعده…");
  int delay=countAsSent?Math.max(2500,p(c).getInt("delay",8)*1000):900;
  new Handler(Looper.getMainLooper()).postDelayed(new Runnable(){public void run(){next(c);}},delay);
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
   SenderVd.pressBack(c);
   new Handler(Looper.getMainLooper()).postDelayed(new Runnable(){public void run(){next(c);}},350);
  }},350);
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
