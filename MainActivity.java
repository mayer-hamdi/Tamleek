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
    private MeyerTts meyerTts;
    private MeyerSpeech meyerSpeech;
    // HTML <input type=file> (Studio photos/PDF, sender import/images):
    // WebView does nothing on tap unless the host implements
    // onShowFileChooser and returns the picked Uri(s) to this callback.
    private android.webkit.ValueCallback<android.net.Uri[]> fileChooserCallback;
    private static final int REQ_FILE_CHOOSER = 45;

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
            @Override public void onPermissionRequest(final android.webkit.PermissionRequest req){
                // Waqfa recording (getUserMedia): grant audio only, after
                // the Android runtime permission is held.
                boolean audio=false;
                for(String r:req.getResources()) if(android.webkit.PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(r)) audio=true;
                if(audio && checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)
                        ==android.content.pm.PackageManager.PERMISSION_GRANTED){
                    req.grant(new String[]{android.webkit.PermissionRequest.RESOURCE_AUDIO_CAPTURE});
                }else{
                    if(audio) requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO},77);
                    req.deny();
                }
            }
            @Override public boolean onShowFileChooser(WebView v,
                    android.webkit.ValueCallback<android.net.Uri[]> callback,
                    android.webkit.WebChromeClient.FileChooserParams params){
                // A second tap while a chooser is open cancels the first.
                if(fileChooserCallback!=null) fileChooserCallback.onReceiveValue(null);
                fileChooserCallback=callback;
                try{
                    Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);
                    i.addCategory(Intent.CATEGORY_OPENABLE);
                    String[] accept=params!=null?params.getAcceptTypes():null;
                    java.util.List<String> mimes=new java.util.ArrayList<String>();
                    if(accept!=null) for(String a:accept){
                        if(a==null) continue;
                        for(String part:a.split(",")){
                            part=part.trim().toLowerCase(java.util.Locale.US);
                            if(part.contains("/")) mimes.add(part);
                            else if(part.equals(".pdf")) mimes.add("application/pdf");
                            else if(part.equals(".csv")) mimes.add("text/csv");
                            else if(part.equals(".tsv")) mimes.add("text/tab-separated-values");
                            else if(part.equals(".txt")) mimes.add("text/plain");
                            else if(part.equals(".xlsx")) mimes.add(
                                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
                        }
                    }
                    if(mimes.size()==1){
                        i.setType(mimes.get(0));
                    }else{
                        i.setType("*/*");
                        if(!mimes.isEmpty())
                            i.putExtra(Intent.EXTRA_MIME_TYPES,
                                mimes.toArray(new String[mimes.size()]));
                    }
                    if(params!=null && params.getMode()==android.webkit.WebChromeClient
                            .FileChooserParams.MODE_OPEN_MULTIPLE)
                        i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true);
                    i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    startActivityForResult(i,REQ_FILE_CHOOSER);
                    return true;
                }catch(Exception e){
                    fileChooserCallback=null;
                    if(callback!=null) callback.onReceiveValue(null);
                    android.widget.Toast.makeText(MainActivity.this,
                        "مش قادر أفتح اختيار الملفات",android.widget.Toast.LENGTH_LONG).show();
                    return false;
                }
            }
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
        webView.addJavascriptInterface(new SenderGaps.Bridge(this),"MeyerSenderGaps");
        meyerTts=new MeyerTts(this,webView); webView.addJavascriptInterface(meyerTts,"MeyerTTS");
        meyerSpeech=new MeyerSpeech(this,webView); webView.addJavascriptInterface(meyerSpeech,"MeyerSpeech");
        webView.addJavascriptInterface(new Object(){
            @JavascriptInterface public void test(){ runOnUiThread(new Runnable(){public void run(){ sendTestNotification(); }}); }
            @JavascriptInterface public void setReminder(String key,String title,long when){ ReminderReceiver.schedule(MainActivity.this,key,title,when); }
            @JavascriptInterface public void cancelReminder(String key){ ReminderReceiver.cancel(MainActivity.this,key); }
            @JavascriptInterface public void setReminderRule(String key,String title,long when,int repeatDays,long until){
                ReminderReceiver.scheduleRule(MainActivity.this,key,title,when,repeatDays,until); }
            @JavascriptInterface public void openReport(final String path){
                // Report PDFs are bundled deflated as reports/<name>.rpt.js
                // to keep the APK small; copy out and open as a real PDF.
                new Thread(new Runnable(){public void run(){try{
                    String name=path==null?"":path.replace("\\","/");
                    name=name.substring(name.lastIndexOf('/')+1);
                    if(!name.endsWith(".pdf"))return;
                    java.io.File dir=new java.io.File(getCacheDir(),"reports");dir.mkdirs();
                    java.io.File out=new java.io.File(dir,name);
                    java.io.InputStream in=getAssets().open("reports/"+name.substring(0,name.length()-4)+".rpt.js");
                    java.io.OutputStream os=new java.io.FileOutputStream(out);
                    byte[] buf=new byte[65536];int r;
                    while((r=in.read(buf))>0)os.write(buf,0,r);
                    os.flush();os.close();in.close();
                    final android.net.Uri uri=ReportProvider.uriFor(MainActivity.this,out);
                    runOnUiThread(new Runnable(){public void run(){
                        Intent i=new Intent(Intent.ACTION_VIEW);
                        i.setDataAndType(uri,"application/pdf");
                        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_ACTIVITY_NEW_TASK);
                        try{startActivity(i);}catch(Exception e){
                            android.widget.Toast.makeText(MainActivity.this,"مفيش قارئ PDF على الجهاز",android.widget.Toast.LENGTH_LONG).show();}
                    }});
                }catch(Exception ignored){}}}).start();
            }
            @JavascriptInterface public void openUrl(final String url){
                runOnUiThread(new Runnable(){public void run(){
                    try{Intent i=new Intent(Intent.ACTION_VIEW,android.net.Uri.parse(url));
                        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);startActivity(i);}catch(Exception ignored){}
                }}); }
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
        // v4.45: seed in background (was blocking first open for minutes
        // and, because seeded_v5 was never set, re-seeding every launch).
        // Bridge tiers/query return [] while seeding; JS polls + progress.
        // Always run the (fast) data check: v4.45 could set seeded_v5
        // while the DB still had user_version=0, which made every
        // LeadsDb open throw in onCreate and tiers never appear.
        ensureBundledData(false);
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

    @Override protected void onResume(){
        super.onResume();
        // Force widget refresh on every app open/foreground: regenerate
        // today's payload (not only when the daily page is drawn).
        try{ MeyerWidget.updateAll(this); MeyerWidget.scheduleDayRoll(this);
            if(webView!=null) webView.evaluateJavascript(
                "window.applyWidgetPending&&applyWidgetPending();window.pushWidget&&pushWidget()",null);
        }catch(Exception ignored){}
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
        if (keyCode == KeyEvent.KEYCODE_BACK && webView != null) {
            // Meyer structure: back from any page returns to the home hub first;
            // only on home does back leave the app.
            webView.evaluateJavascript("window.meyerBack?meyerBack():'0'",
                new android.webkit.ValueCallback<String>(){
                    @Override public void onReceiveValue(String v){
                        if (v == null || !v.contains("1")) finish();
                    }});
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
        @JavascriptInterface public String state(){return stateJson();}
        @JavascriptInterface public String tiers(){if(seeding)return "[]";return db().tiers().toString();}
        @JavascriptInterface public String compoundSearch(String q){if(seeding)return "{\"count\":0}";return db().compoundSearch(q).toString();}
        @JavascriptInterface public String query(String tier,String search,int limit,int offset){
            if(seeding)return "[]";return db().query(tier,search,limit,offset).toString();}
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
            org.json.JSONArray leads=tier!=null&&tier.startsWith("بحث:")?db().queryUnsentCompound(tier.substring(4),limit>0?limit:50,sent):db().queryUnsent(tier,limit>0?limit:50,sent);
            SenderEngine.setQueue(MainActivity.this,leads.toString(),tier);
            return stateJson();}
        @JavascriptInterface public String start(String msg,int cap,int delay){
            return SenderEngine.start(MainActivity.this,msg,cap,delay);}
        @JavascriptInterface public void skip(){SenderEngine.skipCurrent(MainActivity.this);}
        @JavascriptInterface public void prev(){SenderEngine.goPrev(MainActivity.this);}
        @JavascriptInterface public void nextLead(){SenderEngine.goNext(MainActivity.this);}
        @JavascriptInterface public String report(String date,String q){
            return SenderEngine.reportSearch(MainActivity.this,
              date==null||date.isEmpty()?SenderEngine.today():date,q).toString();}
        @JavascriptInterface public String exportReport(String date){
            final String d=date==null||date.isEmpty()?SenderEngine.today():date;
            runOnUiThread(new Runnable(){public void run(){
              try{java.io.File dir=new java.io.File(getCacheDir(),"reports");dir.mkdirs();
               java.io.File f=new java.io.File(dir,"meyer-life-report-"+d+".csv");
               java.io.FileOutputStream o=new java.io.FileOutputStream(f);
               o.write(SenderEngine.reportCsv(MainActivity.this,d).getBytes("UTF-8"));o.close();
               android.net.Uri uri=ReportProvider.uriFor(MainActivity.this,f);
               Intent i=new Intent(Intent.ACTION_SEND);i.setType("text/csv");
               i.putExtra(Intent.EXTRA_STREAM,uri);
               i.putExtra(Intent.EXTRA_SUBJECT,"تقرير Meyer Life اليومي "+d);
               i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
               startActivity(Intent.createChooser(i,"صدّر التقرير اليومي"));
              }catch(Exception e){
               if(webView!=null)webView.evaluateJavascript(
                 "window.showMsg&&showMsg("+org.json.JSONObject.quote("غلطة تصدير: "+e.getMessage())+")",null);}
            }});return "ok";}
        @JavascriptInterface public void stop(){SenderEngine.stop(MainActivity.this,"وقفته من التطبيق");}
        @JavascriptInterface public String setWa(String pkg){
            SenderEngine.setWaPackage(MainActivity.this,pkg);
            return stateJson();}
        @JavascriptInterface public void manual(String num,String msg){
            SenderEngine.manualOpen(MainActivity.this,num,msg);}
        @JavascriptInterface public void markSent(String num){SenderEngine.markSent(MainActivity.this,num);}
        String stateJson(){try{org.json.JSONObject o=SenderEngine.state(MainActivity.this);
            return o==null?"{}":o.toString();}
            catch(Throwable e){return "{\"vdStatus\":\"غلطة حالة: "+String.valueOf(e.getMessage()).replace("\"","'")+"\"}" ;}}
        @JavascriptInterface public String vdSetup(){SenderVd.setup(MainActivity.this);
            return stateJson();}
        @JavascriptInterface public String openShizuku(){
            try{Intent i=getPackageManager().getLaunchIntentForPackage("moe.shizuku.privileged.api");
                if(i==null)return "تطبيق Shizuku مش متثبت — نزّله من Google Play الأول";
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);startActivity(i);
                return "فتحنا Shizuku — دوس Start وبعدين ارجع هنا ودوس فعّل";}
            catch(Exception e){return "ما قدرناش نفتح Shizuku: "+e.getMessage();}}
        @JavascriptInterface public String setVdMode(boolean on){
            SenderVd.setMode(MainActivity.this,on);
            return stateJson();}
        @JavascriptInterface public String setKeepAwake(boolean on){
            SenderEngine.setKeepAwake(MainActivity.this,on);
            return stateJson();}
        @JavascriptInterface public void openAccessibility(){
            runOnUiThread(new Runnable(){public void run(){
                startActivity(new Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS));}});}
        @JavascriptInterface public void openBattery(){
            runOnUiThread(new Runnable(){public void run(){
                try{Intent i=new Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                     android.net.Uri.parse("package:"+getPackageName()));startActivity(i);}
                catch(Exception e){try{startActivity(new Intent(
                     android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                     android.net.Uri.parse("package:"+getPackageName())));}catch(Exception e2){}}}});}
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
        if(uri.isEmpty()||!drivePrefs().getBoolean("seeded_v5",false)){ensureBundledData(notify);return;}
        importDriveUri(android.net.Uri.parse(uri),notify);}
    // Data file is bundled in the APK (private assets): prebuilt SQLite DB
    // copied natively (27MB, uncompressed in APK) before the page loads, so
    // tiers appear within seconds on first open. Never parses the xlsx on
    // the seed path (that was the stuck "الداتا بتجهز" bug: the old code
    // opened an empty DB first, then overwrote its file underneath the open
    // connection, then fell back to slow DOM-parsing 117k xlsx rows).
    volatile boolean seeding=false;
    void dataProgress(int pct,String msg){
        if(webView==null)return;
        final String js="window.onDataProgress&&onDataProgress("+pct+","+org.json.JSONObject.quote(msg)+")";
        runOnUiThread(new Runnable(){public void run(){if(webView!=null)webView.evaluateJavascript(js,null);}});
    }
    int existingLeads(){
        java.io.File f=getDatabasePath("meyer_leads.db");
        if(!f.exists()||f.length()<1024)return 0;
        try{LeadsDb h=new LeadsDb(this);int n=h.total();h.close();return n;}
        catch(Exception e){return 0;}
    }
    // v4: merge the new «مدينتي 2022 VIP» tier into an existing install
    // without wiping sent-tracking: insert only numbers not already present
    // in any tier (duplicates untouched).
    void mergeBundledNewTier() throws Exception{
        java.io.File tmp=new java.io.File(getCacheDir(),"bundled_merge.db");
        java.io.InputStream din=getAssets().open("datavip.db");
        java.io.OutputStream dout=new java.io.FileOutputStream(tmp);
        byte[] buf=new byte[262144];int r;
        while((r=din.read(buf))>0)dout.write(buf,0,r);
        dout.flush();dout.close();din.close();
        LeadsDb h=new LeadsDb(this);
        android.database.sqlite.SQLiteDatabase db=h.getWritableDatabase();
        try{
            db.execSQL("ATTACH DATABASE '"+tmp.getAbsolutePath().replace("'","''")+"' AS bundled");
            db.beginTransaction();
            try{
                db.execSQL("INSERT OR IGNORE INTO leads(number,name,tier,area,project) "+
                    "SELECT l.number,l.name,t.tier,l.area,l.project FROM bundled.leads_compact l "+
                    "JOIN bundled.tiers t ON t.id=l.tier_id "+
                    "WHERE t.tier='مدينتي 2022 VIP' AND NOT EXISTS "+
                    "(SELECT 1 FROM leads WHERE leads.number=l.number)");
                db.setTransactionSuccessful();
            }finally{db.endTransaction();}
            db.execSQL("DETACH DATABASE bundled");
        }finally{h.close();tmp.delete();}
    }
    // Bundled DB is compact (tier dictionary, no secondary indexes) so the
    // APK stays small; expand to the full schema once, on first seed.
    void expandCompactDb(java.io.File dbFile) throws Exception{
        android.database.sqlite.SQLiteDatabase db=
            android.database.sqlite.SQLiteDatabase.openDatabase(dbFile.getPath(),null,
                android.database.sqlite.SQLiteDatabase.OPEN_READWRITE);
        try{
            boolean dict=false,compact=false,already=false;
            android.database.Cursor c=db.rawQuery("PRAGMA table_info(leads)",null);
            while(c.moveToNext()){
                if("name_id".equals(c.getString(1)))dict=true;
                if("tier_id".equals(c.getString(1)))compact=true;
            }
            c.close();
            c=db.rawQuery("SELECT name FROM sqlite_master WHERE type='table' AND name='leads_compact'",null);
            already=c.moveToFirst();c.close();
            if(already){ // prebuilt in the APK, or a previous seed finished:
                // just make sure the helper version + caches are right.
                db.execSQL("PRAGMA user_version=1");return;}
            if(!compact){db.execSQL("PRAGMA user_version=1");return;}
            db.execSQL("PRAGMA journal_mode=OFF");db.execSQL("PRAGMA synchronous=OFF");
            db.beginTransaction();
            try{
                db.execSQL("CREATE TABLE IF NOT EXISTS tier_order(tier TEXT PRIMARY KEY,ord INTEGER,cnt INTEGER)");
                db.execSQL("DELETE FROM tier_order");
                db.execSQL("INSERT INTO tier_order(tier,ord,cnt) SELECT t.tier,t.id,COUNT(*) FROM leads l JOIN tiers t ON t.id=l.tier_id GROUP BY t.id");
                if(dict){
                    // v5: keep the dictionary-compact DB on device (43MB
                    // instead of ~160MB expanded) behind a view with the
                    // exact old leads(number,name,tier,area,project) shape,
                    // so sender/data queries work unchanged.
                    db.execSQL("ALTER TABLE leads RENAME TO leads_compact");
                    db.execSQL("CREATE INDEX IF NOT EXISTS i_lc_tier ON leads_compact(tier_id,number)");
                    db.execSQL("CREATE INDEX IF NOT EXISTS i_tiers_tier ON tiers(tier)");
                    // no i_names_name: search is LIKE %x%, an index
                    // cannot help and building it on 488k names was
                    // part of the minutes-long "الداتا بتجهز".
                    db.execSQL("CREATE INDEX IF NOT EXISTS i_lc_project ON leads_compact(project_id,number)");
                    db.execSQL("CREATE INDEX IF NOT EXISTS i_lc_area ON leads_compact(area_id,number)");
                    db.execSQL("CREATE INDEX IF NOT EXISTS i_projects_project ON projects(project)");
                    db.execSQL("CREATE INDEX IF NOT EXISTS i_areas_area ON areas(area)");
                    db.execSQL("CREATE VIEW IF NOT EXISTS leads AS SELECT CAST(l.number AS TEXT) AS number,"+
                        "n.name AS name,t.tier AS tier,a.area AS area,p.project AS project "+
                        "FROM leads_compact l JOIN tiers t ON t.id=l.tier_id "+
                        "JOIN names n ON n.id=l.name_id JOIN areas a ON a.id=l.area_id "+
                        "JOIN projects p ON p.id=l.project_id");
                }else{
                    db.execSQL("CREATE TABLE leads_full(number TEXT,name TEXT,tier TEXT,area TEXT,project TEXT,PRIMARY KEY(number,tier))");
                    db.execSQL("INSERT INTO leads_full(number,name,tier,area,project) "+
                        "SELECT l.number,l.name,t.tier,l.area,l.project FROM leads l JOIN tiers t ON t.id=l.tier_id");
                    db.execSQL("DROP TABLE leads");
                    db.execSQL("DROP TABLE tiers");
                    db.execSQL("ALTER TABLE leads_full RENAME TO leads");
                    db.execSQL("CREATE INDEX i_tier ON leads(tier,name,number)");
                    db.execSQL("CREATE INDEX i_name ON leads(name)");
                    db.execSQL("CREATE INDEX i_number ON leads(number)");
                }
                db.setTransactionSuccessful();
            }finally{db.endTransaction();}
            // CRITICAL: match LeadsDb helper version (1). The bundled
            // DB shipped user_version=0, so the helper ran onCreate on
            // the full DB, CREATE TABLE leads threw, and every open
            // threw forever -> tiers [] -> stuck "الداتا بتجهز".
            db.execSQL("PRAGMA user_version=1");
        }finally{db.close();}
    }
    // Returns total leads, or -1 on error (error stored in prefs).
    int seedBundledSync(){
        // v5 (28 Dec 2026): full data rebuild from all Drive sources,
        // re-tiered and deduped per category. Replace the leads DB once;
        // sent_before / blocked / reports live in SharedPreferences and
        // are preserved, so nobody already sent gets messaged again.
        if(seeding)return -2;
        seeding=true;
        boolean v5Partial=false;
        try{
        // Rescue installs where v4.44/v4.45 seed actually finished but
        // the DB kept user_version=0 (helper onCreate threw on every
        // open, tiers stayed []): fix the version in place, no recopy.
        try{java.io.File f=getDatabasePath("meyer_leads.db");
         if(f.exists()&&f.length()>1000000){
          android.database.sqlite.SQLiteDatabase d=android.database.sqlite.SQLiteDatabase.openDatabase(f.getPath(),null,android.database.sqlite.SQLiteDatabase.OPEN_READWRITE);
          try{android.database.Cursor c=d.rawQuery("SELECT COUNT(*) FROM tiers",null);
           int tc=c.moveToFirst()?c.getInt(0):0;c.close();
           int n=0;
           try{c=d.rawQuery("SELECT COUNT(*) FROM leads_compact",null);
            n=c.moveToFirst()?c.getInt(0):0;c.close();}
           catch(Exception e){v5Partial=tc>=100;} // expand never finished
           if(tc>=100&&n>0){
            d.execSQL("PRAGMA user_version=1");
            try{d.close();}catch(Exception ignored){}
            try{LeadsDb h=new LeadsDb(this);h.ensureTierCounts();h.close();}catch(Exception ignored){}
            drivePrefs().edit().putBoolean("seeded_v5",true).putBoolean("seeded_v4",true).putString("error","").apply();
            dataProgress(100,"الداتا جاهزة");
            return n;}
          }finally{try{d.close();}catch(Exception ignored){}}
         }}catch(Exception ignored){}
        if(!v5Partial&&drivePrefs().getBoolean("seeded_v5",false)&&existingLeads()>0)return existingLeads();
        }finally{seeding=false;}
        seeding=true;
        try{
            java.io.File dbFile=getDatabasePath("meyer_leads.db");
            if(dbFile.getParentFile()!=null)dbFile.getParentFile().mkdirs();
            // Remove any empty DB + journals so no stale connection/file remains.
            for(String suf:new String[]{"","-journal","-wal","-shm"})
                new java.io.File(dbFile.getPath()+suf).delete();
            java.io.File tmp=new java.io.File(dbFile.getPath()+".tmp");
            android.content.res.AssetFileDescriptor afd=null;long totalLen=0;
            try{afd=getAssets().openFd("datavip.db");totalLen=afd.getLength();}catch(Exception ignored){}
            java.io.InputStream din=afd!=null?afd.createInputStream():getAssets().open("datavip.db");
            java.io.OutputStream dout=new java.io.FileOutputStream(tmp);
            byte[] buf=new byte[262144];int r;long done=0;int lastPct=-1;
            while((r=din.read(buf))>0){dout.write(buf,0,r);done+=r;
                if(totalLen>0){int pct=(int)(done*100/totalLen);
                    if(pct>=lastPct+10){lastPct=pct;dataProgress(pct,"الداتا بتجهز "+pct+"٪");}}}
            dout.flush();dout.close();din.close();if(afd!=null)afd.close();
            if(!tmp.renameTo(dbFile))throw new Exception("مش قادر أكتب قاعدة الداتا");
            dataProgress(90,"الداتا بتجهز ٩٠٪");
            expandCompactDb(dbFile);
            int seeded=existingLeads();
            if(seeded<=0)throw new Exception("قاعدة الداتا المضمّنة فاضية");
            drivePrefs().edit().putBoolean("seeded_v5",true).putBoolean("seeded_v4",true).putBoolean("seeded_v3",true).putString("error","")
                .putLong("last_sync",System.currentTimeMillis()).apply();
            dataProgress(100,"الداتا جاهزة");
            return seeded;
        }catch(Exception e){
            drivePrefs().edit().putString("error",String.valueOf(e.getMessage())).apply();
            dataProgress(-1,"غلطة في تجهيز الداتا: "+e.getMessage());
            return -1;
        }finally{seeding=false;}
    }
    void ensureBundledData(final boolean notify){
        new Thread(new Runnable(){public void run(){
            int seeded=seedBundledSync();
            String out=seeded==-2?"{\"total\":0}":seeded>0?("{\"total\":"+seeded+"}")
                :("{\"error\":\""+drivePrefs().getString("error","الداتا ما جهزتش").replace("\"","")+"\"}");
            final String js="window.onDriveSync&&onDriveSync("+org.json.JSONObject.quote(out)+","+driveStateJson().toString()+")";
            runOnUiThread(new Runnable(){public void run(){if(webView!=null)webView.evaluateJavascript(js,null);}});
        }}).start();}
    @Override protected void onActivityResult(int req,int res,Intent data){
        super.onActivityResult(req,res,data);
        if(req==REQ_FILE_CHOOSER){
            android.webkit.ValueCallback<android.net.Uri[]> cb=fileChooserCallback;
            fileChooserCallback=null;
            if(cb!=null){
                android.net.Uri[] uris=null;
                if(res==RESULT_OK && data!=null){
                    uris=android.webkit.WebChromeClient.FileChooserParams
                        .parseResult(res,data);
                    if((uris==null||uris.length==0) && data.getData()!=null)
                        uris=new android.net.Uri[]{data.getData()};
                }
                cb.onReceiveValue(uris);
            }
            return;
        }
        String gapsJs=SenderGaps.activityResultJs(this,req,res,data);
        if(gapsJs!=null){if(webView!=null)webView.evaluateJavascript(gapsJs,null);return;}
        if(req==42&&res==RESULT_OK&&data!=null&&data.getData()!=null){
            final android.net.Uri uri=data.getData();
            try{getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(Exception ignored){}
            drivePrefs().edit().putString("uri",uri.toString()).putString("name",displayName(uri)).apply();
            importDriveUri(uri,true);
        }
    }
    @Override
    protected void onDestroy() {
        if(fileChooserCallback!=null){fileChooserCallback.onReceiveValue(null);fileChooserCallback=null;}
        if(meyerTts!=null) meyerTts.shutdown();
        if(meyerSpeech!=null) meyerSpeech.shutdown();
        if (webView != null) webView.destroy();
        super.onDestroy();
    }
}
