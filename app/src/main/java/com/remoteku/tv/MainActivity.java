package com.remoteku.tv;

import android.app.*;
import android.app.UiModeManager;
import android.content.*;
import android.content.res.Configuration;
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

    static String pin(Context c) {
        SharedPreferences s = c.getSharedPreferences("r", 0);
        String p = s.getString("pin", null);
        if (p == null) {
            p = String.valueOf(100000 + new java.security.SecureRandom().nextInt(900000));
            s.edit().putString("pin", p).apply();
        }
        return p;
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        UiModeManager m = (UiModeManager) getSystemService(UI_MODE_SERVICE);
        if (m.getCurrentModeType() != Configuration.UI_MODE_TYPE_TELEVISION) {
            WebView w = new WebView(this);
            w.getSettings().setJavaScriptEnabled(true);
            w.getSettings().setDomStorageEnabled(true);
            w.addJavascriptInterface(new Object() {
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
            return;
        }
        new Thread(() -> {
            String m2 = Root.setupIme() ? "Root OK: keyboard RemoteKu aktif" : "Root ditolak, aktifkan keyboard manual";
            runOnUiThread(() -> Toast.makeText(this, m2, 1).show());
        }).start();
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(80, 60, 80, 60);
        TextView t = new TextView(this);
        t.setTextSize(28);
        t.setText("IP TV: " + ip() + "\nPIN: " + pin(this) + "\n\n1. Aktifkan keyboard RemoteKu\n2. Pilih sebagai keyboard aktif\n");
        l.addView(t);
        Button a = new Button(this);
        a.setText("1. Aktifkan keyboard");
        a.setOnClickListener(v -> {
            try { startActivity(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)); }
            catch (Exception e) { Toast.makeText(this, "Buka lewat Setelan TV > Keyboard", 1).show(); }
        });
        l.addView(a);
        Button p = new Button(this);
        p.setText("2. Pilih keyboard");
        p.setOnClickListener(v -> ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).showInputMethodPicker());
        l.addView(p);
        setContentView(l);
    }

    static String ip() {
        try {
            for (NetworkInterface n : Collections.list(NetworkInterface.getNetworkInterfaces()))
                for (InetAddress a : Collections.list(n.getInetAddresses()))
                    if (a instanceof Inet4Address && a.isSiteLocalAddress()) return a.getHostAddress();
        } catch (Exception ignored) {}
        return "tidak ditemukan";
    }
}
