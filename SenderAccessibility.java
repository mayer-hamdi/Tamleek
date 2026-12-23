package com.meyer.unified;
import android.accessibilityservice.*; import android.view.accessibility.*; import java.util.*;
public class SenderAccessibility extends AccessibilityService{
 static boolean connected=false;
 protected void onServiceConnected(){connected=true;}
 public void onInterrupt(){}
 public boolean onUnbind(android.content.Intent i){connected=false;return super.onUnbind(i);}
 public void onAccessibilityEvent(AccessibilityEvent ev){
  if(!SenderEngine.running(this))return;
  String pkg=ev.getPackageName()==null?"":ev.getPackageName().toString();
  if(!pkg.contains("whatsapp"))return;
  AccessibilityNodeInfo root=getRootInActiveWindow(); if(root==null)return;
  // find send button by id or description (EN/AR)
  List<AccessibilityNodeInfo> nodes=new ArrayList<>();
  nodes.addAll(root.findAccessibilityNodeInfosByViewId("com.whatsapp:id/send"));
  nodes.addAll(root.findAccessibilityNodeInfosByViewId("com.whatsapp.w4b:id/send"));
  if(nodes.isEmpty())nodes.addAll(root.findAccessibilityNodeInfosByText("Send"));
  if(nodes.isEmpty())nodes.addAll(root.findAccessibilityNodeInfosByText("إرسال"));
  for(AccessibilityNodeInfo n:nodes){
   if(n!=null&&n.isClickable()&&n.isVisibleToUser()){
    if(n.performAction(AccessibilityNodeInfo.ACTION_CLICK)){SenderEngine.onSendClicked(this);return;}
   }
  }
 }
}
