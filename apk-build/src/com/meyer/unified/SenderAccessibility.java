package com.meyer.unified;
import android.accessibilityservice.*; import android.view.accessibility.*; import java.util.*;
public class SenderAccessibility extends AccessibilityService{
 static boolean connected=false; static SenderAccessibility inst;
 protected void onServiceConnected(){connected=true;inst=this;}
 public void onInterrupt(){}
 public boolean onUnbind(android.content.Intent i){connected=false;inst=null;return super.onUnbind(i);}
 static void pressBack(){try{if(inst!=null)inst.performGlobalAction(GLOBAL_ACTION_BACK);}catch(Exception e){}}
 static String allText(AccessibilityNodeInfo n,StringBuilder b,int depth){
  if(n==null||depth>14||b.length()>4000)return b.toString();
  CharSequence t=n.getText(); if(t!=null)b.append(t).append('\n');
  CharSequence d=n.getContentDescription(); if(d!=null)b.append(d).append('\n');
  for(int i=0;i<n.getChildCount();i++)allText(n.getChild(i),b,depth+1);
  return b.toString();
 }
 static AccessibilityNodeInfo clickableAncestor(AccessibilityNodeInfo n){
  AccessibilityNodeInfo x=n;int i=0;
  while(x!=null&&i++<6){if(x.isClickable()&&x.isVisibleToUser())return x;x=x.getParent();}
  return null;
 }
 static boolean clickByText(AccessibilityNodeInfo root,String[] texts){
  for(String t:texts){List<AccessibilityNodeInfo> ns=root.findAccessibilityNodeInfosByText(t);
   for(AccessibilityNodeInfo n:ns){AccessibilityNodeInfo c=clickableAncestor(n);
    if(c!=null&&c.performAction(AccessibilityNodeInfo.ACTION_CLICK))return true;}}
  return false;
 }
 public void onAccessibilityEvent(AccessibilityEvent ev){
  if(!SenderEngine.running(this))return;
  String pkg=ev.getPackageName()==null?"":ev.getPackageName().toString();
  String wa=SenderEngine.waPackage(this);
  if(!pkg.equals(wa))return;
  if(SenderEngine.p(this).getBoolean("clicked",false))return;
  AccessibilityNodeInfo root=getRootInActiveWindow(); if(root==null)return;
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
   SenderEngine.onNoWhatsApp(this);return;
  }
  // find send button by id, description or text (EN/AR), click ancestor if needed
  List<AccessibilityNodeInfo> nodes=new ArrayList<>();
  nodes.addAll(root.findAccessibilityNodeInfosByViewId(wa+":id/send"));
  if(nodes.isEmpty())nodes.addAll(root.findAccessibilityNodeInfosByViewId(wa+":id/conversation_send_button"));
  if(nodes.isEmpty())nodes.addAll(root.findAccessibilityNodeInfosByText("Send"));
  if(nodes.isEmpty())nodes.addAll(root.findAccessibilityNodeInfosByText("إرسال"));
  for(AccessibilityNodeInfo n:nodes){
   AccessibilityNodeInfo c=clickableAncestor(n);
   if(c!=null&&c.performAction(AccessibilityNodeInfo.ACTION_CLICK)){
    SenderEngine.onSendClicked(this);return;}
  }
 }
}
