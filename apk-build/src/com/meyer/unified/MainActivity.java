package com.meyer.unified;

import android.app.Activity;
import android.os.Bundle;
import android.content.Intent;
import android.view.KeyEvent;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.JavascriptInterface;
import android.content.Context;

public class MainActivity extends Activity {
    private WebView webView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        webView = new WebView(this);
        WebSettings s = webView.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setAllowFileAccess(true);
        s.setAllowContentAccess(true);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setSupportZoom(false);
        webView.setWebViewClient(new WebViewClient());
        webView.setWebChromeClient(new android.webkit.WebChromeClient(){
            // Never show the ugly file:// system dialog: route JS dialogs to the in-app toast.
            @Override public boolean onJsAlert(WebView v,String url,String message,android.webkit.JsResult result){
                v.evaluateJavascript("window.showMsg&&showMsg("+org.json.JSONObject.quote(message)+")",null);
                result.confirm(); return true; }
            @Override public boolean onJsConfirm(WebView v,String url,String message,android.webkit.JsResult result){
                v.evaluateJavascript("window.showMsg&&showMsg("+org.json.JSONObject.quote(message)+")",null);
                result.cancel(); return true; }
            @Override public boolean onJsPrompt(WebView v,String url,String message,String def,android.webkit.JsPromptResult result){
                result.cancel(); return true; }
        });
        webView.addJavascriptInterface(new Object(){
            @JavascriptInterface public void setTasks(String tasks){
                getSharedPreferences("meyer_widget",Context.MODE_PRIVATE).edit().putString("tasks_json",tasks).apply();
                MeyerWidget.updateAll(MainActivity.this);
            }
            @JavascriptInterface public String getPending(){
                android.content.SharedPreferences p=getSharedPreferences("meyer_widget",Context.MODE_PRIVATE);
                String v=p.getString("pending","[]"); p.edit().remove("pending").apply(); return v;
            }
        },"MeyerWidget");
        webView.addJavascriptInterface(new SenderBridge(),"MeyerSender");
        webView.addJavascriptInterface(new Object(){
            @JavascriptInterface public void test(){ runOnUiThread(new Runnable(){public void run(){ sendTestNotification(); }}); }
            @JavascriptInterface public void setReminder(String key,String title,long when){ ReminderReceiver.schedule(MainActivity.this,key,title,when); }
            @JavascriptInterface public void cancelReminder(String key){ ReminderReceiver.cancel(MainActivity.this,key); }
            @JavascriptInterface public void setReminderRule(String key,String title,long when,int repeatDays,long until){
                ReminderReceiver.scheduleRule(MainActivity.this,key,title,when,repeatDays,until); }
            @JavascriptInterface public void pickTime(final int hour,final int minute){
                runOnUiThread(new Runnable(){public void run(){
                    new android.app.TimePickerDialog(MainActivity.this,
                        new android.app.TimePickerDialog.OnTimeSetListener(){
                            public void onTimeSet(android.widget.TimePicker view,int h,int m){
                                webView.evaluateJavascript("window.onReminderTimePicked&&onReminderTimePicked("+h+","+m+")",null);
                            }},hour,minute,true).show();
                }}); }
        },"MeyerNotify");
        if (android.os.Build.VERSION.SDK_INT>=33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},77);
        setContentView(webView);
        autoRefreshDrive(false);
        final String section=getIntent()!=null?getIntent().getStringExtra("section"):null;
        final String taskId=getIntent()!=null?getIntent().getStringExtra("taskId"):null;
        final String taskDate=getIntent()!=null?getIntent().getStringExtra("date"):null;
        webView.setWebViewClient(new WebViewClient(){
            @Override public void onPageFinished(WebView view,String url){
                if(taskId!=null&&!taskId.isEmpty()) view.evaluateJavascript("window.openTaskById&&openTaskById("+org.json.JSONObject.quote(taskId)+","+org.json.JSONObject.quote(taskDate==null?"":taskDate)+")",null);
                else if(section!=null) view.evaluateJavascript("window.openSection&&openSection("+org.json.JSONObject.quote(section)+")",null);
            }
        });
        if (savedInstanceState != null && section==null) {
            webView.restoreState(savedInstanceState);
        } else {
            webView.loadUrl("file:///android_asset/index.html");
        }
    }

    @Override protected void onNewIntent(Intent intent){
        super.onNewIntent(intent); setIntent(intent);
        String section=intent!=null?intent.getStringExtra("section"):null;
        String taskId=intent!=null?intent.getStringExtra("taskId"):null;
        String taskDate=intent!=null?intent.getStringExtra("date"):null;
        if(webView!=null && taskId!=null && !taskId.isEmpty())
            webView.evaluateJavascript("window.openTaskById&&openTaskById("+org.json.JSONObject.quote(taskId)+","+org.json.JSONObject.quote(taskDate==null?"":taskDate)+")",null);
        else if(webView!=null && section!=null)
            webView.evaluateJavascript("window.openSection&&openSection("+org.json.JSONObject.quote(section)+")",null);
    }
    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (webView != null) webView.saveState(outState);
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK && webView != null && webView.canGoBack()) {
            webView.goBack();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    void sendTestNotification(){
        android.app.NotificationManager nm=(android.app.NotificationManager)getSystemService(NOTIFICATION_SERVICE);
        if(nm==null)return;
        if(android.os.Build.VERSION.SDK_INT>=26){
            android.app.NotificationChannel ch=new android.app.NotificationChannel(
                "meyer_life","Meyer Life",android.app.NotificationManager.IMPORTANCE_HIGH);
            ch.setDescription("تنبيهات Meyer Life");
            nm.createNotificationChannel(ch);
        }
        Intent open=new Intent(this,MainActivity.class).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
        android.app.PendingIntent pi=android.app.PendingIntent.getActivity(this,9001,open,
            android.app.PendingIntent.FLAG_UPDATE_CURRENT|android.app.PendingIntent.FLAG_IMMUTABLE);
        android.app.Notification.Builder b=android.os.Build.VERSION.SDK_INT>=26
            ? new android.app.Notification.Builder(this,"meyer_life")
            : new android.app.Notification.Builder(this);
        b.setSmallIcon(android.R.drawable.ic_lock_idle_lock)
         .setContentTitle("Meyer Life")
         .setContentText("ده تنبيه تجريبي، الإشعارات شغالة ✅")
         .setContentIntent(pi).setAutoCancel(true);
        try{ nm.notify(9001,b.build()); }catch(Exception ignored){}
    }
    public class SenderBridge{
        LeadsDb db(){return new LeadsDb(MainActivity.this);}
        @JavascriptInterface public String state(){return SenderEngine.state(MainActivity.this).toString();}
        @JavascriptInterface public String tiers(){return db().tiers().toString();}
        @JavascriptInterface public String query(String tier,String search,int limit,int offset){
            return db().query(tier,search,limit,offset).toString();}
        @JavascriptInterface public void pickFile(){
            runOnUiThread(new Runnable(){public void run(){
                Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);
                i.setType("*/*");i.addCategory(Intent.CATEGORY_OPENABLE);
                i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
                startActivityForResult(i,42);}});}
        @JavascriptInterface public String driveState(){return driveStateJson().toString();}
        @JavascriptInterface public void refreshDrive(){autoRefreshDrive(true);}
        @JavascriptInterface public String queueTier(String tier,int limit){
            java.util.Set<String> sent=getSharedPreferences("meyer_sender",Context.MODE_PRIVATE)
                .getStringSet("sent_before",new java.util.HashSet<String>());
            org.json.JSONArray leads=db().queryUnsent(tier,limit>0?limit:50,sent);
            SenderEngine.setQueue(MainActivity.this,leads.toString());
            return SenderEngine.state(MainActivity.this).toString();}
        @JavascriptInterface public void start(String msg,int cap,int delay){
            SenderEngine.start(MainActivity.this,msg,cap,delay);}
        @JavascriptInterface public void stop(){SenderEngine.stop(MainActivity.this,"وقفته من التطبيق");}
        @JavascriptInterface public String setWa(String pkg){
            SenderEngine.setWaPackage(MainActivity.this,pkg);
            return SenderEngine.state(MainActivity.this).toString();}
        @JavascriptInterface public void manual(String num,String msg){
            SenderEngine.manualOpen(MainActivity.this,num,msg);}
        @JavascriptInterface public void markSent(String num){SenderEngine.markSent(MainActivity.this,num);}
        @JavascriptInterface public void openAccessibility(){
            runOnUiThread(new Runnable(){public void run(){
                startActivity(new Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS));}});}
        @JavascriptInterface public void openOverlay(){
            runOnUiThread(new Runnable(){public void run(){
                startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                 android.net.Uri.parse("package:"+getPackageName())));}});}
    }
    android.content.SharedPreferences drivePrefs(){return getSharedPreferences("meyer_drive",Context.MODE_PRIVATE);}
    org.json.JSONObject driveStateJson(){org.json.JSONObject o=new org.json.JSONObject();try{
        String uri=drivePrefs().getString("uri","");
        int leads=new LeadsDb(this).total();
        o.put("linked",!uri.isEmpty()||leads>0);
        o.put("name",drivePrefs().getString("name",uri.isEmpty()?"الداتا المضمّنة في التطبيق":""));
        o.put("lastSync",drivePrefs().getLong("last_sync",0));
        o.put("leads",leads);
        o.put("error",drivePrefs().getString("error",""));}catch(Exception e){}return o;}
    String displayName(android.net.Uri uri){String n="";
        try{android.database.Cursor c=getContentResolver().query(uri,null,null,null,null);
         if(c!=null){if(c.moveToFirst()){int i=c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME);
          if(i>=0)n=c.getString(i);}c.close();}}catch(Exception e){}
        return n==null?"":n;}
    void importDriveUri(final android.net.Uri uri,final boolean notify){
        new Thread(new Runnable(){public void run(){
            String out;boolean ok=false;
            try{java.io.InputStream in=getContentResolver().openInputStream(uri);
                if(in==null)throw new Exception("مش قادر أفتح ملف الدرايف");
                out=new LeadsDb(MainActivity.this).importXlsx(in).toString();ok=true;
            }catch(Exception e){out="{\"error\":\""+String.valueOf(e.getMessage()).replace("\"","")+"\"}";}
            drivePrefs().edit().putLong("last_sync",System.currentTimeMillis())
                .putString("error",ok?"":out).apply();
            if(notify||ok){final String js="window.onDriveSync&&onDriveSync("+org.json.JSONObject.quote(out)+","+driveStateJson().toString()+")";
                runOnUiThread(new Runnable(){public void run(){if(webView!=null)webView.evaluateJavascript(js,null);}});}
        }}).start();}
    void autoRefreshDrive(boolean notify){
        String uri=drivePrefs().getString("uri","");
        if(uri.isEmpty()){ensureBundledData(notify);return;}
        importDriveUri(android.net.Uri.parse(uri),notify);}
    // Data file is bundled in the APK (private assets): tiers ready on install,
    // no linking/import step. Only seeds an empty DB, so a user-updated file
    // (picker) and local sent-tracking are never overwritten.
    void ensureBundledData(final boolean notify){
        if(new LeadsDb(this).total()>0){
            if(notify&&webView!=null)webView.evaluateJavascript(
                "window.onDriveSync&&onDriveSync(null,"+driveStateJson().toString()+")",null);
            return;}
        new Thread(new Runnable(){public void run(){
            String out;boolean ok=false;
            try{
                // Fast path: prebuilt DB seeded from the same bundled file.
                try{java.io.File dbFile=getDatabasePath("meyer_leads.db");
                    if(dbFile.getParentFile()!=null)dbFile.getParentFile().mkdirs();
                    java.io.InputStream din=getAssets().open("datavip.db");
                    java.io.OutputStream dout=new java.io.FileOutputStream(dbFile);
                    byte[] buf=new byte[16384];int r;
                    while((r=din.read(buf))>0)dout.write(buf,0,r);
                    dout.close();din.close();
                }catch(Exception ignored){}
                int seeded=new LeadsDb(MainActivity.this).total();
                if(seeded>0){out="{\"total\":"+seeded+"}";ok=true;}
                else{java.io.InputStream in=getAssets().open("datavip.xlsx");
                    out=new LeadsDb(MainActivity.this).importXlsx(in).toString();ok=true;}
            }catch(Exception e){out="{\"error\":\""+String.valueOf(e.getMessage()).replace("\"","")+"\"}";}
            drivePrefs().edit().putLong("last_sync",System.currentTimeMillis())
                .putString("error",ok?"":out).apply();
            final String js="window.onDriveSync&&onDriveSync("+org.json.JSONObject.quote(out)+","+driveStateJson().toString()+")";
            runOnUiThread(new Runnable(){public void run(){if(webView!=null)webView.evaluateJavascript(js,null);}});
        }}).start();}
    @Override protected void onActivityResult(int req,int res,Intent data){
        super.onActivityResult(req,res,data);
        if(req==42&&res==RESULT_OK&&data!=null&&data.getData()!=null){
            final android.net.Uri uri=data.getData();
            try{getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(Exception ignored){}
            drivePrefs().edit().putString("uri",uri.toString()).putString("name",displayName(uri)).apply();
            importDriveUri(uri,true);
        }
    }
    @Override
    protected void onDestroy() {
        if (webView != null) webView.destroy();
        super.onDestroy();
    }
}
