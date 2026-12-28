package com.remoteku.tv;

import android.inputmethodservice.InputMethodService;
import android.content.Intent;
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
                try (Socket s = server.accept()) {
                    s.setSoTimeout(2000);
                    String line = new BufferedReader(new InputStreamReader(s.getInputStream(), "UTF-8")).readLine();
                    String code = handle(line);
                    if (code.startsWith("403")) Thread.sleep(1000); // perlambat tebak PIN
                    s.getOutputStream().write(("HTTP/1.1 " + code + "\r\nAccess-Control-Allow-Origin: *\r\nContent-Length: 0\r\nConnection: close\r\n\r\n").getBytes());
                } catch (Exception ignored) {}
            }
        } catch (IOException ignored) {}
    }

    private static int num(Map<String, String> q, String n) { return Integer.parseInt(q.get(n)); }

    private String handle(String line) throws Exception {
        if (line == null) return "400 Bad";
        String path = line.split(" ")[1];
        Map<String, String> q = new HashMap<>();
        for (String kv : path.substring(path.indexOf('?') + 1).split("&")) {
            String[] x = kv.split("=", 2);
            if (x.length == 2) q.put(x[0], URLDecoder.decode(x[1], "UTF-8"));
        }
        if (!MainActivity.pin(this).equals(q.get("p"))) return "403 Forbidden";
        Acc acc = Acc.me;
        boolean dpadA = false;
        if (q.containsKey("a") && Build.VERSION.SDK_INT >= 33 && acc != null) {
            int k = num(q, "k");
            dpadA = k >= 19 && k <= 23;
            if (dpadA && !"1".equals(q.get("u"))) acc.performGlobalAction(k - 3);
        }
        if (q.containsKey("g")) {
            int g = num(q, "g");
            if (acc == null) {
                if (g != 1) return "503 NoAccessibility";
                ui.post(() -> sendDownUpKeyEvents(KeyEvent.KEYCODE_BACK));
            } else if (g == 0) {
                startActivity(new Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } else acc.performGlobalAction(g);
        }
        AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
        if (q.containsKey("v")) am.adjustStreamVolume(AudioManager.STREAM_MUSIC, num(q, "v"), AudioManager.FLAG_SHOW_UI);
        if (q.containsKey("m")) {
            am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, num(q, "m")));
            am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, num(q, "m")));
        }
        final boolean skip = dpadA;
        ui.post(() -> {
            InputConnection c = getCurrentInputConnection();
            if (c == null) return;
            for (int i = q.containsKey("d") ? Math.min(num(q, "d"), 500) : 0; i > 0; i--) sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL);
            if (q.containsKey("t")) c.commitText(q.get("t"), 1);
            if (q.containsKey("e") && !sendDefaultEditorAction(true)) sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER);
            if (q.containsKey("k") && !skip) {
                int key = num(q, "k");
                int action = "1".equals(q.get("u")) ? KeyEvent.ACTION_UP : KeyEvent.ACTION_DOWN;
                long now = SystemClock.uptimeMillis();
                int source = KeyEvent.isGamepadButton(key) ? InputDevice.SOURCE_GAMEPAD : InputDevice.SOURCE_DPAD;
                c.sendKeyEvent(new KeyEvent(now, now, action, key, 0, 0, KeyCharacterMap.VIRTUAL_KEYBOARD, 0, 0, source));
            }
        });
        return "200 OK";
    }
}
