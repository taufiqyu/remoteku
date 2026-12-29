package com.remoteku.tv;

import android.inputmethodservice.InputMethodService;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.os.Environment;
import android.provider.MediaStore;
import org.json.JSONObject;
import android.media.AudioManager;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.view.inputmethod.InputConnection;
import java.io.*;
import java.net.*;
import java.net.URLDecoder;
import java.util.*;

public class RemoteIme extends InputMethodService {
    private ServerSocket server;
    private final Handler ui = new Handler(Looper.getMainLooper());

    @Override public void onCreate() {
        super.onCreate();
        new Thread(this::serve).start();
    }

    @Override public void onDestroy() {
        try { if (server != null) server.close(); } catch (IOException ignored) {}
        super.onDestroy();
    }

    @Override public boolean onEvaluateInputViewShown() { super.onEvaluateInputViewShown(); return false; }
    @Override public boolean onEvaluateFullscreenMode() { return false; }

    private void serve() {
        try {
            server = new ServerSocket(8899);
            while (!server.isClosed()) {
                Socket s = server.accept();
                Runnable job = () -> client(s);
                // perintah tombol diproses berurutan, upload di thread sendiri
                new Thread(job).start();
            }
        } catch (IOException ignored) {}
    }

    private static String line(InputStream in) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        for (int c; (c = in.read()) != -1 && c != '\n' && b.size() < 8192; ) if (c != '\r') b.write(c);
        return b.toString("UTF-8");
    }

    private void client(Socket sock) {
        try (Socket s = sock) {
            s.setSoTimeout(15000);
            InputStream in = new BufferedInputStream(s.getInputStream());
            String[] first = line(in).split(" ");
            long len = 0;
            for (String h; !(h = line(in)).isEmpty(); )
                if (h.toLowerCase(Locale.ROOT).startsWith("content-length:")) len = Long.parseLong(h.substring(15).trim());
            String code = "200 OK", body = "";
            if (!first[0].equals("OPTIONS")) {
                Map<String, String> q = new HashMap<>();
                for (String kv : first[1].substring(first[1].indexOf('?') + 1).split("&")) {
                    String[] x = kv.split("=", 2);
                    if (x.length == 2) q.put(x[0], URLDecoder.decode(x[1], "UTF-8"));
                }
                if (!MainActivity.pin(this).equals(q.get("p"))) { Thread.sleep(1000); code = "403 Forbidden"; }
                else if (q.containsKey("f")) save(q.get("f"), in, len);
                else if (q.containsKey("apps")) body = apps();
                else handle(q);
            }
            byte[] out = body.getBytes("UTF-8");
            OutputStream o = s.getOutputStream();
            o.write(("HTTP/1.1 " + code + "\r\nAccess-Control-Allow-Origin: *\r\nAccess-Control-Allow-Headers: *\r\nAccess-Control-Allow-Methods: GET, POST\r\nContent-Length: " + out.length + "\r\nConnection: close\r\n\r\n").getBytes());
            o.write(out);
        } catch (Exception ignored) {}
    }

    private void save(String name, InputStream in, long len) throws IOException {
        name = new File(name).getName();
        Uri uri = null;
        OutputStream o;
        File file = null;
        if (Build.VERSION.SDK_INT >= 29) {
            ContentValues v = new ContentValues();
            v.put(MediaStore.Downloads.DISPLAY_NAME, name);
            uri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
            o = getContentResolver().openOutputStream(uri);
        } else o = new FileOutputStream(file = new File(getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), name));
        try (OutputStream out = o) {
            byte[] b = new byte[65536];
            while (len > 0) {
                int n = in.read(b, 0, (int) Math.min(b.length, len));
                if (n < 0) throw new EOFException();
                out.write(b, 0, n);
                len -= n;
            }
        } catch (IOException e) {
            if (uri != null) getContentResolver().delete(uri, null, null);
            if (file != null) file.delete();
            throw e;
        }
    }

    private String apps() throws Exception {
        PackageManager pm = getPackageManager();
        JSONObject j = new JSONObject();
        for (String cat : new String[]{Intent.CATEGORY_LAUNCHER, Intent.CATEGORY_LEANBACK_LAUNCHER})
            for (ResolveInfo r : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(cat), 0))
                j.put(r.activityInfo.packageName, r.loadLabel(pm).toString());
        return j.toString();
    }

    private void open(Intent i) {
        if (i != null) startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }

    private static int num(Map<String, String> q, String n) { return Integer.parseInt(q.get(n)); }

    private void handle(Map<String, String> q) {
        // tombol sistem lewat root
        if (q.containsKey("home") || q.containsKey("3")) Root.send("input keyevent 3");
        if (q.containsKey("82")) q.put("set", "1");
        if (q.containsKey("k")) {
            int k = num(q, "k");
            if (k == 26 || k == 219 || k == 3) {
                if (!"1".equals(q.get("u"))) Root.send("input keyevent " + k);
                return;
            }
        }
        if (q.containsKey("set")) open(new Intent(Settings.ACTION_SETTINGS));
        if (q.containsKey("app")) {
            Intent i = getPackageManager().getLeanbackLaunchIntentForPackage(q.get("app"));
            open(i != null ? i : getPackageManager().getLaunchIntentForPackage(q.get("app")));
        }
        AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
        if (q.containsKey("v")) am.adjustStreamVolume(AudioManager.STREAM_MUSIC, num(q, "v"), AudioManager.FLAG_SHOW_UI);
        if (q.containsKey("m")) {
            am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, num(q, "m")));
            am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, num(q, "m")));
        }
        ui.post(() -> {
            InputConnection c = getCurrentInputConnection();
            if (c == null) return;
            for (int i = q.containsKey("d") ? Math.min(num(q, "d"), 500) : 0; i > 0; i--) sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL);
            if (q.containsKey("t")) c.commitText(q.get("t"), 1);
            if (q.containsKey("e") && !sendDefaultEditorAction(true)) sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER);
            if (q.containsKey("k")) {
                int key = num(q, "k");
                int action = "1".equals(q.get("u")) ? KeyEvent.ACTION_UP : KeyEvent.ACTION_DOWN;
                long now = SystemClock.uptimeMillis();
                int source = KeyEvent.isGamepadButton(key) ? InputDevice.SOURCE_GAMEPAD : InputDevice.SOURCE_DPAD;
                c.sendKeyEvent(new KeyEvent(now, now, action, key, 0, 0, KeyCharacterMap.VIRTUAL_KEYBOARD, 0, 0, source));
            }
        });
    }
}
