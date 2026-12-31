package com.meyer.unified;
import android.accessibilityservice.*; import android.graphics.Path; import android.graphics.Rect;
import android.os.Build; import android.os.Handler; import android.os.HandlerThread; import android.util.SparseArray;
import android.view.accessibility.*; import java.util.*;
public class SenderAccessibility extends AccessibilityService{
 static boolean connected=false; static SenderAccessibility inst; static long lastScanAt=0,lastNoWaScanAt=0;
 // On the virtual display only: while the phone is locked the VD power
 // group can report nodes isVisibleToUser=false even though the chat is
 // there. Relaxing visibility there is safe because every press still
 // requires the exact draft text, a non-mic send label and chat identity.
 static volatile boolean relaxedVisibility=false;
 static long lastDiagAt=0; static String lastDiag="";
 static void diag(android.content.Context c,String s){
  long now=System.currentTimeMillis();
  if(s.equals(lastDiag)&&now-lastDiagAt<8000)return;
  lastDiag=s;lastDiagAt=now;
  SenderEngine.p(c).edit().putString("diag",
   new java.text.SimpleDateFormat("HH:mm:ss",java.util.Locale.US).format(new java.util.Date(now))
   +" "+s).apply();}
 static HandlerThread scanThread; static Handler scanHandler; static boolean scanQueued=false; static long lastMainCheckAt=0; static String msgCacheRaw=null,msgCacheNorm="";
 protected void onServiceConnected(){connected=true;inst=this;
  if(scanThread==null||!scanThread.isAlive()){scanThread=new HandlerThread("meyer-sender-scan");scanThread.start();scanHandler=new Handler(scanThread.getLooper());}}
 public void onInterrupt(){}
 public boolean onUnbind(android.content.Intent i){connected=false;inst=null;return super.onUnbind(i);}
 static void pressBack(){try{if(inst!=null)inst.performGlobalAction(GLOBAL_ACTION_BACK);}catch(Exception e){}}
 static int nodeBudget;
 static String allText(AccessibilityNodeInfo n,StringBuilder b,int depth){
  if(n==null||depth>14||b.length()>2500||nodeBudget--<=0)return b.toString();
  CharSequence t=n.getText(); if(t!=null)b.append(t).append('\n');
  CharSequence d=n.getContentDescription(); if(d!=null)b.append(d).append('\n');
  for(int i=0;i<n.getChildCount();i++)allText(n.getChild(i),b,depth+1);
  return b.toString();
 }
 static AccessibilityNodeInfo clickableAncestor(AccessibilityNodeInfo n){
  AccessibilityNodeInfo x=n;int i=0;
  while(x!=null&&i++<6){if(x.isClickable()&&(relaxedVisibility||x.isVisibleToUser()))return x;x=x.getParent();}
  return null;
 }
 static boolean clickByText(AccessibilityNodeInfo root,String[] texts){
  for(String t:texts){List<AccessibilityNodeInfo> ns=root.findAccessibilityNodeInfosByText(t);
   for(AccessibilityNodeInfo n:ns){AccessibilityNodeInfo c=clickableAncestor(n);
    if(c!=null&&c.performAction(AccessibilityNodeInfo.ACTION_CLICK))return true;}}
  return false;
 }
 // Periodic scan (BubbleService, every 2s while sending): accessibility
 // events can be suppressed while the phone is locked even when the
 // always-unlocked virtual display is still rendering WhatsApp, so do not
 // rely on events alone to find/click the send button.
 static void scanNow(){try{if(inst!=null)inst.queueScan(true);}catch(Exception e){}}
 void queueScan(final boolean force){
  // Accessibility tree walks force WhatsApp to serialise its view tree.
  // Keep them off the main thread and coalesce bursts, otherwise opening
  // WhatsApp on the main screen stutters while a batch is running.
  synchronized(SenderAccessibility.class){if(scanQueued)return;scanQueued=true;}
  Handler h=scanHandler;
  if(h==null){synchronized(SenderAccessibility.class){scanQueued=false;}scan(force);return;}
  h.post(new Runnable(){public void run(){
   synchronized(SenderAccessibility.class){scanQueued=false;}
   try{scan(force);}catch(Exception ignored){}}});}
 void scan(){queueScan(false);}
 void scan(boolean force){
  long now=System.currentTimeMillis();
  boolean mainWa=SenderEngine.mainWaForeground(this);
  if(!force&&now-lastScanAt<(mainWa?2500:700))return;
  lastScanAt=now;
  if(!SenderEngine.running(this))return;
  String wa=SenderEngine.waPackage(this);
  if(SenderVd.active(this)&&Build.VERSION.SDK_INT>=30){
   // background mode: only the virtual display's WhatsApp window counts,
   // never whatever WhatsApp the user may open on the main screen
   SparseArray<List<AccessibilityWindowInfo>> all=getWindowsOnAllDisplays();
   // Is the user looking at WhatsApp on the main display right now? This
   // check must run BEFORE the clicked early-return and keep refreshing
   // while they type in one chat: window-state events stop once the chat
   // is open, so the old 3s timestamp went stale mid-typing, the pause
   // expired, and launching the next VD chat dropped their keyboard.
   // A locked phone does not count (WA window stays focused under the
   // keyguard and used to pause locked sending forever).
   if(now-lastMainCheckAt>=1200){lastMainCheckAt=now;
   if(!SenderEngine.deviceLocked(this))
   for(int di=0;di<all.size();di++){int did=all.keyAt(di);
    if(did==SenderVd.displayId)continue;
    List<AccessibilityWindowInfo> mw=all.get(did);
    if(mw!=null)for(AccessibilityWindowInfo w:mw){
     if(w.isFocused()||w.isActive()){
      AccessibilityNodeInfo mr=w.getRoot();
      if(mr!=null&&mr.getPackageName()!=null&&wa.equals(mr.getPackageName().toString()))
       SenderEngine.p(this).edit().putLong("main_wa_at",System.currentTimeMillis()).apply();
     }}}}
   // Hard pause while the user is in WhatsApp: no VD tree walk, no press,
   // no launch -- nothing that churns their keyboard. The timestamp
   // refresh above keeps this alive until they leave WhatsApp.
   if(SenderEngine.mainWaForeground(this))return;
   if(SenderEngine.p(this).getBoolean("clicked",false))return;
   List<AccessibilityWindowInfo> wins=all.get(SenderVd.displayId);
   relaxedVisibility=true;
   try{
    if(wins==null||wins.isEmpty())
     diag(this,"فحص: مفيش نوافذ على الشاشة الافتراضية "+SenderVd.displayId
       +(SenderEngine.deviceLocked(this)?" والموبايل مقفول":""));
    else for(AccessibilityWindowInfo w:wins){
     AccessibilityNodeInfo r=w.getRoot();
     if(r!=null&&handleRoot(r,wa))return;
    }
   }finally{relaxedVisibility=false;}
   return;
  }
  if(SenderEngine.p(this).getBoolean("clicked",false))return;
  AccessibilityNodeInfo root=getRootInActiveWindow(); if(root==null)return;
  handleRoot(root,wa);
 }
 public void onAccessibilityEvent(AccessibilityEvent ev){
  String pkg=ev.getPackageName()==null?"":ev.getPackageName().toString();
  if(!pkg.equals(SenderEngine.waPackage(this)))return;
  // Background mode: ignore WhatsApp on the user's main display entirely,
  // so typing there never triggers a scan of the virtual display.
  if(SenderVd.active(this)&&Build.VERSION.SDK_INT>=30
     &&ev.getDisplayId()!=SenderVd.displayId){
   if(!SenderEngine.deviceLocked(this))
    SenderEngine.p(this).edit().putLong("main_wa_at",System.currentTimeMillis()).apply();
   return;}
  scan();
 }
 // ---- send-button verification -------------------------------------------
 // Pressing send is not proof: ACTION_CLICK can return true while WhatsApp
 // keeps the text as a Draft (the pile-up the user screenshotted). So:
 // draft in entry + send button -> press, record attempt, DON'T advance.
 // Next scans: entry empty / send button gone -> verified, advance.
 // CRITICAL (v4.37 bug): WhatsApp reuses the same FAB for Send and Mic.
 // After the text goes out the button becomes the microphone, so pressing
 // "the send button" again recorded voice notes, verification never saw
 // send==null, and the watchdog reopened the chat WITH the text, sending
 // it twice. Hence: press ONLY while the entry still holds our exact
 // message and the button is not labelled voice/record; an empty entry
 // after a press is verified sent even though the mic FAB is present.
 static final String[] SEND_IDS={"send","conversation_send_button","media_send_button"};
 static final String[] ENTRY_IDS={"entry","caption_entry"};
 List<AccessibilityNodeInfo> byIds(AccessibilityNodeInfo root,String wa,String[] ids){
  List<AccessibilityNodeInfo> out=new ArrayList<>();
  for(String id:ids){out.addAll(root.findAccessibilityNodeInfosByViewId(wa+":id/"+id));
   if(!out.isEmpty())return out;}
  return out;}
 static String nodeText(AccessibilityNodeInfo n){
  CharSequence t=n==null?null:n.getText();return t==null?"":t.toString().trim();}
 static boolean usable(AccessibilityNodeInfo n,Rect rootB){
  if(n==null||(!relaxedVisibility&&!n.isVisibleToUser())||!n.isEnabled())return false;
  Rect b=new Rect();n.getBoundsInScreen(b);
  if(b.width()<24||b.height()<24)return false;
  // asleep VD can report an empty root rect; don't reject on position then
  if(rootB.width()<=0||rootB.height()<=0)return relaxedVisibility;
  return b.centerY()>rootB.top+rootB.height()*0.4f;}
 AccessibilityNodeInfo findEntry(AccessibilityNodeInfo root,String wa,Rect rootB){
  for(AccessibilityNodeInfo n:byIds(root,wa,ENTRY_IDS))
   if(relaxedVisibility||n.isVisibleToUser())return n;
  return null;}
 static String norm(String t){return t==null?"":t.replaceAll("\\s+"," ").trim();}
 boolean exactDraft(String draft){
  String raw=SenderEngine.p(this).getString("message","");
  if(!raw.equals(msgCacheRaw)){msgCacheRaw=raw;msgCacheNorm=norm(raw);}
  String msg=msgCacheNorm;
  String d=norm(draft);
  if(msg.isEmpty()||d.isEmpty())return false;
  if(d.equals(msg))return true;
  // entry may expose a truncated / re-wrapped copy of a long message
  String head=msg.substring(0,Math.min(80,msg.length()));
  return d.startsWith(head)||msg.startsWith(d.substring(0,Math.min(80,d.length())));}
 static boolean isHint(String draft){
  String d=norm(draft).toLowerCase(Locale.US);
  return d.isEmpty()||d.equals("message")||d.equals("رسالة")||d.equals("اكتب رسالة")
   ||d.startsWith("type a message")||d.startsWith("add a caption")||d.startsWith("أضف تعليق");}
 static String labelOf(AccessibilityNodeInfo n){
  StringBuilder b=new StringBuilder();
  CharSequence d=n.getContentDescription();if(d!=null)b.append(d).append(' ');
  b.append(nodeText(n));
  AccessibilityNodeInfo c=clickableAncestor(n);
  if(c!=null&&c!=n){CharSequence cd=c.getContentDescription();if(cd!=null)b.append(' ').append(cd);}
  return b.toString().trim().toLowerCase(Locale.US);}
 static boolean isVoiceLabel(String l){
  return l.contains("voice")||l.contains("record")||l.contains("microphone")
   ||l.contains("mic")||l.contains("صوت")||l.contains("تسجيل")||l.contains("ميكروفون");}
 static boolean isSendLabel(String l){
  return l.equals("send")||l.equals("إرسال")||l.startsWith("send message")
   ||l.startsWith("send ")||l.startsWith("إرسال الرسالة")||l.startsWith("إرسال ");}
 AccessibilityNodeInfo findSend(AccessibilityNodeInfo root,String wa,Rect rootB,boolean allowUnlabelled){
  AccessibilityNodeInfo unlabelled=null;
  for(String id:SEND_IDS){
   for(AccessibilityNodeInfo n:root.findAccessibilityNodeInfosByViewId(wa+":id/"+id)){
    if(!usable(n,rootB))continue;
    String l=labelOf(n);
    if(isVoiceLabel(l))continue; // the mic FAB: NEVER press it
    if(isSendLabel(l))return n;
    if(unlabelled==null)unlabelled=n;
   }}
  if(allowUnlabelled&&unlabelled!=null)return unlabelled;
  if(!allowUnlabelled)return null;
  List<AccessibilityNodeInfo> found=new ArrayList<>();
  collectSend(root,found,0,new int[]{160});
  for(AccessibilityNodeInfo n:found)
   if(usable(n,rootB)&&!isVoiceLabel(labelOf(n)))return n;
  return null;}
 void collectSend(AccessibilityNodeInfo n,List<AccessibilityNodeInfo> out,int depth,int[] budget){
  if(n==null||depth>14||budget[0]--<=0||out.size()>=4)return;
  CharSequence d=n.getContentDescription();String ds=d==null?"":d.toString().trim();
  String ts=nodeText(n);
  if(ds.equals("Send")||ds.equals("إرسال")||ts.equals("Send")||ts.equals("إرسال")
     ||ds.startsWith("Send message")||ds.startsWith("إرسال الرسالة"))out.add(n);
  for(int i=0;i<n.getChildCount();i++)collectSend(n.getChild(i),out,depth+1,budget);}
 // Is this chat really the current lead's? Header (top strip) should show
 // their number or name. A different phone number up there = stale chat
 // from the previous lead: never press send in it. Unknown header is
 // allowed only a few seconds after launch, once the chat has settled.
 boolean identityOk(AccessibilityNodeInfo root,Rect rootB){
  int gen=SenderEngine.p(this).getInt("gen",0);
  if(SenderEngine.p(this).getInt("identity_gen",-1)==gen)return true;
  String num=SenderEngine.digits(SenderEngine.p(this).getString("current",""));
  String suffix=num.length()>9?num.substring(num.length()-9):num;
  org.json.JSONObject lead=SenderEngine.currentLead(this);
  String name=lead==null?"":lead.optString("name","").trim().toLowerCase(Locale.US);
  List<String> top=new ArrayList<>();
  collectTop(root,top,rootB,0,new int[]{220});
  boolean otherPhone=false;
  for(String t:top){
   String d=SenderEngine.digits(t);
   if(!suffix.isEmpty()&&d.contains(suffix)){
    SenderEngine.p(this).edit().putInt("identity_gen",gen).apply();return true;}
   String tl=t.toLowerCase(Locale.US);
   // header may show a shorter saved-contact name than the lead record
   if(name.length()>=3&&(tl.contains(name)||(tl.length()>=4&&name.contains(tl)))){
    SenderEngine.p(this).edit().putInt("identity_gen",gen).apply();return true;}
   if(d.length()>=9)otherPhone=true;}
  if(otherPhone)return false;
  long launched=SenderEngine.p(this).getLong("launched_at",0);
  long opened=SenderEngine.p(this).getLong("opened_at",0);
  long base=launched>0?launched:opened;
  return base>0&&System.currentTimeMillis()-base>1600;}
 void collectTop(AccessibilityNodeInfo n,List<String> out,Rect rootB,int depth,int[] budget){
  if(n==null||depth>12||budget[0]--<=0||out.size()>=24)return;
  Rect b=new Rect();n.getBoundsInScreen(b);
  if(b.top<rootB.top+rootB.height()*0.16f){
   String t=nodeText(n);if(!t.isEmpty())out.add(t);
   CharSequence d=n.getContentDescription();
   if(d!=null&&!d.toString().trim().isEmpty())out.add(d.toString().trim());}
  for(int i=0;i<n.getChildCount();i++)collectTop(n.getChild(i),out,rootB,depth+1,budget);}
 boolean pressSend(AccessibilityNodeInfo send){
  // Caller has just verified, in this same scan, that the entry holds our
  // exact message and this button is not the mic. ACTION_CLICK first; a
  // gesture is only a same-scan fallback if the click was refused.
  AccessibilityNodeInfo c=clickableAncestor(send);
  if(c!=null&&c.performAction(AccessibilityNodeInfo.ACTION_CLICK))return true;
  if(send.performAction(AccessibilityNodeInfo.ACTION_CLICK))return true;
  Rect b=new Rect();send.getBoundsInScreen(b);
  try{Path path=new Path();path.moveTo(b.centerX(),b.centerY());
   GestureDescription.Builder gb=new GestureDescription.Builder()
    .addStroke(new GestureDescription.StrokeDescription(path,0,50));
   if(SenderVd.active(this)&&Build.VERSION.SDK_INT>=30)gb.setDisplayId(SenderVd.displayId);
   return dispatchGesture(gb.build(),null,null);
  }catch(Exception ignored){return false;}}
 // Is our exact message already a bubble in this chat (outside the
 // composer)? Bounded walk on the scan thread; text nodes only.
 boolean historyHasMessage(AccessibilityNodeInfo root,AccessibilityNodeInfo entry){
  String raw=SenderEngine.p(this).getString("message","");
  if(!raw.equals(msgCacheRaw)){msgCacheRaw=raw;msgCacheNorm=norm(raw);}
  String msg=msgCacheNorm; if(msg.length()<40)return false;
  String head=msg.substring(0,Math.min(80,msg.length()));
  Rect eb=new Rect(); entry.getBoundsInScreen(eb);
  return historyWalk(root,msg,head,eb,0,new int[]{260});}
 boolean historyWalk(AccessibilityNodeInfo n,String msg,String head,Rect eb,int depth,int[] budget){
  if(n==null||depth>14||budget[0]--<=0)return false;
  Rect b=new Rect(); n.getBoundsInScreen(b);
  boolean inEntry=b.width()>0&&eb.contains(b.centerX(),b.centerY());
  if(!inEntry){
   String t=norm(nodeText(n));
   if(t.length()>=40&&(t.equals(msg)||t.startsWith(head)
      ||msg.startsWith(t.substring(0,Math.min(80,t.length())))))return true;}
  for(int i=0;i<n.getChildCount();i++)
   if(historyWalk(n.getChild(i),msg,head,eb,depth+1,budget))return true;
  return false;}
 boolean clearEntry(AccessibilityNodeInfo entry){
  try{android.os.Bundle args=new android.os.Bundle();
   args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,"");
   if(entry.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,args))return true;
  }catch(Exception ignored){}
  return isHint(nodeText(entry));}
 boolean handleRoot(AccessibilityNodeInfo root,String wa){
  if(root==null||root.getPackageName()==null
     ||!wa.equals(root.getPackageName().toString()))return false;
  Rect rootB=new Rect();root.getBoundsInScreen(rootB);
  if((rootB.width()<=0||rootB.height()<=0)&&!relaxedVisibility)return false;
  AccessibilityNodeInfo entry=findEntry(root,wa,rootB);
  String draft=entry==null?"":nodeText(entry);
  boolean hasDraft=exactDraft(draft);
  boolean images=SenderImages.hasImages(this);
  AccessibilityNodeInfo send=findSend(root,wa,rootB,hasDraft||images);
  diag(this,"فحص: شاشة "+(relaxedVisibility?SenderVd.displayId:"رئيسية")
   +" · نوافذ واتساب موجودة · خانة الكتابة "+(entry!=null?"اتلقت":"مش موجودة")
   +" · زرار الإرسال "+(send!=null?"اتلقى":"مش موجود")
   +" · المسودة "+(hasDraft?"مطابقة للرسالة":(isHint(draft)?"فاضية":"نص تاني"))
   +" · محاولات "+SenderEngine.p(this).getInt("send_attempts",0)
   +(SenderEngine.deviceLocked(this)?" · الموبايل مقفول":""));
  int attempts=SenderEngine.p(this).getInt("send_attempts",0);
  long attemptAt=SenderEngine.p(this).getLong("send_attempt_at",0);
  long now=System.currentTimeMillis();
  if(hasDraft)SenderEngine.onDraftSeen(this);
  if(attempts>0&&entry!=null&&!hasDraft&&isHint(draft)){
   // Entry cleared after our press = sent. The mic FAB being present is
   // expected now and must not block verification (v4.37 voice notes).
   SenderEngine.onSendClicked(this);return true;}
  if(send!=null&&(hasDraft||images)){
   long opened=SenderEngine.p(this).getLong("opened_at",0);
   if(attempts==0&&opened>0&&now-opened<400)return true; // chat transition
   if(!identityOk(root,rootB))return true; // stale/other chat: don't press
   // Already-sent guard: our exact message is already a bubble in this
   // (positively identified) chat and the composer holds a duplicate
   // draft -- sent in an earlier batch or by hand, so sent_before never
   // learned it. Pressing send would duplicate it. Clear the draft and
   // advance without sending. Positive identity only, never the
   // settled-chat fallback, so a stale chat cannot burn a lead.
   if(hasDraft&&entry!=null
      &&SenderEngine.p(this).getInt("identity_gen",-1)
        ==SenderEngine.p(this).getInt("gen",0)
      &&historyHasMessage(root,entry)){
    boolean cleared=clearEntry(entry);
    SenderEngine.onAlreadySent(this,attempts>0,cleared);
    return true;}
   if(attempts>=3)return true; // watchdog reopens payload-free / stops
   if(attempts>0&&now-attemptAt<1800)return true; // let the press land
   if(pressSend(send))SenderEngine.onSendAttempt(this,"click");
   return true;}
  // Draft was seen earlier, composer now empty, and our message is a
  // bubble in this positively identified chat: it was sent (by us or by
  // hand after a stop). Record + advance instead of watchdog-stopping.
  if(!hasDraft&&attempts==0&&entry!=null&&isHint(draft)
     &&SenderEngine.p(this).getBoolean("draft_seen",false)
     &&identityOk(root,rootB)
     &&SenderEngine.p(this).getInt("identity_gen",-1)
       ==SenderEngine.p(this).getInt("gen",0)
     &&historyHasMessage(root,entry)){
   SenderEngine.onAlreadySent(this,false,true);return true;}
  if(hasDraft||attempts>0)return true; // draft exists: never no-WhatsApp/skip
  // No draft and no press yet: only then look for the no-WhatsApp dialog,
  // with a hard node budget so a long chat list cannot stall the thread.
  long openedAt=SenderEngine.p(this).getLong("opened_at",0);
  if(now-openedAt<3500||now-lastNoWaScanAt<3500)return true;
  lastNoWaScanAt=now;
  nodeBudget=120;
  String text=allText(root,new StringBuilder(),0);
  String low=text.toLowerCase(Locale.US);
  boolean noWa=low.contains("not on whatsapp")||low.contains("isn't on whatsapp")
    ||low.contains("is not on whatsapp")||text.contains("مش موجود على واتساب")
    ||text.contains("غير موجود على واتساب")||text.contains("ليس على واتساب")
    ||low.contains("invite to whatsapp")||text.contains("دعوة إلى واتساب")
    ||low.contains("phone number shared via url is invalid")
    ||text.contains("رقم الهاتف")&&text.contains("غير صالح");
  if(noWa){
   clickByText(root,new String[]{"OK","موافق","حسنًا","حسنا","إلغاء","Cancel"});
   SenderEngine.onNoWhatsApp(this);return true;
  }
  return false;
 }
}
