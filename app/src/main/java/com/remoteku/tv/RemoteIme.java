package com.remoteku.tv;

import android.inputmethodservice.InputMethodService;
import android.os.*;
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

    private String handle(String line) throws Exception {
        if (line == null) return "400 Bad";
        String path = line.split(" ")[1];
        Map<String, String> q = new HashMap<>();
        for (String kv : path.substring(path.indexOf('?') + 1).split("&")) {
            String[] x = kv.split("=", 2);
            if (x.length == 2) q.put(x[0], URLDecoder.decode(x[1], "UTF-8"));
        }
        if (!MainActivity.pin(this).equals(q.get("p"))) return "403 Forbidden";
        ui.post(() -> {
            InputConnection c = getCurrentInputConnection();
            if (c == null) return;
            if (q.containsKey("t")) c.commitText(q.get("t"), 1);
            if (q.containsKey("k")) {
                int key = Integer.parseInt(q.get("k"));
                int action = "1".equals(q.get("u")) ? KeyEvent.ACTION_UP : KeyEvent.ACTION_DOWN;
                long now = SystemClock.uptimeMillis();
                int source = KeyEvent.isGamepadButton(key) ? InputDevice.SOURCE_GAMEPAD : InputDevice.SOURCE_DPAD;
                c.sendKeyEvent(new KeyEvent(now, now, action, key, 0, 0, KeyCharacterMap.VIRTUAL_KEYBOARD, 0, 0, source));
            }
        });
        return "200 OK";
    }
}
