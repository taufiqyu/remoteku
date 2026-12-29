package com.remoteku.tv;

import java.io.OutputStream;

class Root {
    private static OutputStream sh;

    // shell su yang tetap terbuka, supaya tidak minta su di tiap tombol
    static synchronized boolean send(String cmd) {
        for (int i = 0; i < 2; i++) try {
            if (sh == null) sh = new ProcessBuilder("su").redirectOutput(new java.io.File("/dev/null"))
                    .redirectErrorStream(true).start().getOutputStream();
            sh.write((cmd + "\n").getBytes());
            sh.flush();
            return true;
        } catch (Exception e) { sh = null; }
        return false;
    }

    static boolean setupIme() {
        String id = "com.remoteku.tv/.RemoteIme";
        try {
            return new ProcessBuilder("su", "-c", "ime enable " + id + " && ime set " + id).start().waitFor() == 0;
        } catch (Exception e) { return false; }
    }
}
