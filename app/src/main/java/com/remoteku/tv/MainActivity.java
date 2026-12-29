package com.remoteku.tv;

import android.app.*;
import android.content.*;
import android.os.Bundle;
import android.provider.Settings;
import android.view.inputmethod.InputMethodManager;
import android.webkit.WebView;
import android.widget.*;
import java.net.*;
import java.util.*;

public class MainActivity extends Activity {
    private android.webkit.ValueCallback<android.net.Uri[]> picker;

    @Override protected void onActivityResult(int req, int res, Intent d) {
        if (picker == null) return;
        picker.onReceiveValue(android.webkit.WebChromeClient.FileChooserParams.parseResult(res, d));
        picker = null;
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
            WebView w = new WebView(this);
            w.getSettings().setJavaScriptEnabled(true);
            w.getSettings().setDomStorageEnabled(true);
            w.addJavascriptInterface(new Object() {
                @android.webkit.JavascriptInterface public void dl(String url, String name) {
                    android.app.DownloadManager.Request r = new android.app.DownloadManager.Request(android.net.Uri.parse(url));
                    r.setTitle(name).setNotificationVisibility(1);
                    if (android.os.Build.VERSION.SDK_INT >= 29) r.setDestinationInExternalPublicDir("Download", name);
                    else r.setDestinationInExternalFilesDir(MainActivity.this, "Download", name);
                    ((android.app.DownloadManager) getSystemService(DOWNLOAD_SERVICE)).enqueue(r);
                }
                @android.webkit.JavascriptInterface public String net() {
                    try {
                        for (java.net.NetworkInterface n : java.util.Collections.list(java.net.NetworkInterface.getNetworkInterfaces()))
                            if (n.getName().startsWith("wlan") || n.getName().startsWith("eth"))
                                for (java.net.InetAddress a : java.util.Collections.list(n.getInetAddresses()))
                                    if (a instanceof java.net.Inet4Address) return a.getHostAddress();
                    } catch (Exception ignored) {}
                    return "";
                }
                @android.webkit.JavascriptInterface public void land(boolean on) {
                    setRequestedOrientation(on ? 6 : 1); // sensorLandscape : portrait
                }
            }, "App");
            w.setWebChromeClient(new android.webkit.WebChromeClient() {
                @Override public boolean onShowFileChooser(WebView v, android.webkit.ValueCallback<android.net.Uri[]> cb, FileChooserParams fp) {
                    if (picker != null) picker.onReceiveValue(null);
                    picker = cb;
                    startActivityForResult(fp.createIntent(), 1);
                    return true;
                }
            });
            w.loadUrl("file:///android_asset/remote.html");
            setContentView(w);
    }
}
