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
        setContentView(webView);
        final String section=getIntent()!=null?getIntent().getStringExtra("section"):null;
        webView.setWebViewClient(new WebViewClient(){
            @Override public void onPageFinished(WebView view,String url){
                if(section!=null) view.evaluateJavascript("window.openSection&&openSection('"+section+"')",null);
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
        if(webView!=null && section!=null)
            webView.evaluateJavascript("window.openSection&&openSection('"+section+"')",null);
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

    @Override
    protected void onDestroy() {
        if (webView != null) webView.destroy();
        super.onDestroy();
    }
}
