import android.content.*;
import android.content.pm.*;
import android.os.Looper;
import java.io.*;
import java.net.*;
import java.util.*;
import org.json.JSONObject;

public class Daemon {
    static final String DATA = "/data/adb/remoteku/";
    static final String VERSION = "2.1";
    static OutputStream vin;
    static Context ctx;
    static int fails;
    static long lockedUntil;
    static Timer sleeper;
    // kode tombol Android -> Linux
    static final Map<Integer, Integer> KEY = new HashMap<>(), PAD = new HashMap<>();
    static {
        int[] k = {19,103, 20,108, 21,105, 22,106, 23,353, 4,158, 3,172, 82,139, 26,116, 24,115, 25,114, 164,113,
                85,164, 87,163, 88,165, 89,168, 90,208, 66,28, 67,14, 166,402, 167,403, 219,583, 84,217};
        for (int i = 0; i < k.length; i += 2) KEY.put(k[i], k[i + 1]);
        int[] p = {96,304, 97,305, 99,307, 100,308, 102,310, 103,311, 104,312, 105,313, 109,314, 108,315, 106,317, 107,318};
        for (int i = 0; i < p.length; i += 2) PAD.put(p[i], p[i + 1]);
    }

    static void log(String s) { System.out.println(new Date() + "  " + s); }

    public static void main(String[] a) throws Exception {
        Looper.prepareMainLooper();
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            ctx = (Context) at.getMethod("getSystemContext").invoke(at.getMethod("systemMain").invoke(null));
        } catch (Throwable e) { log("daftar aplikasi tidak tersedia: " + e); }
        Process p = new ProcessBuilder(a[0] + "/vinput").redirectError(ProcessBuilder.Redirect.INHERIT).start();
        vin = p.getOutputStream();
        ServerSocket server = new ServerSocket(8899);
        log("siap di port 8899");
        while (true) {
            Socket s = server.accept();
            new Thread(() -> client(s)).start();
        }
    }

    static synchronized void ev(int dev, int type, int code, int val) throws IOException {
        vin.write((dev + " " + type + " " + code + " " + val + "\n").getBytes());
        vin.flush();
    }

    static void tap(int code) throws IOException { ev(0, 1, code, 1); ev(0, 1, code, 0); }

    static boolean run(String... cmd) throws Exception {
        Process p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
        BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()));
        StringBuilder out = new StringBuilder();
        for (String l; (l = r.readLine()) != null; ) out.append(l).append(' ');
        boolean ok = p.waitFor() == 0;
        if (!ok) log("gagal " + cmd[0] + " " + cmd[1] + ": " + out);
        return ok;
    }

    static synchronized int check(String pin) throws IOException {
        if (System.currentTimeMillis() < lockedUntil) return 429;
        try (BufferedReader r = new BufferedReader(new FileReader(DATA + "pin"))) {
            if (r.readLine().equals(pin)) { fails = 0; return 200; }
        }
        if (++fails >= 5) { fails = 0; lockedUntil = System.currentTimeMillis() + 300000; log("PIN salah 5x, dikunci 5 menit"); }
        return 403;
    }

    static String line(InputStream in) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        for (int c; (c = in.read()) != -1 && c != '\n' && b.size() < 8192; ) if (c != '\r') b.write(c);
        return b.toString("UTF-8");
    }

    static Map<String, String> parse(String query) throws Exception {
        Map<String, String> q = new HashMap<>();
        for (String kv : query.split("&")) {
            String[] x = kv.split("=", 2);
            if (x.length == 2) q.put(x[0], URLDecoder.decode(x[1], "UTF-8"));
        }
        return q;
    }

    // WebSocket: pesan masuk "id|query", balasan "id|kode|isi"
    static void socket(Socket s, InputStream raw, String key) throws Exception {
        String accept = android.util.Base64.encodeToString(java.security.MessageDigest.getInstance("SHA-1")
                .digest((key + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").getBytes()), android.util.Base64.NO_WRAP);
        OutputStream out = s.getOutputStream();
        out.write(("HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: " + accept + "\r\n\r\n").getBytes());
        s.setSoTimeout(3600000);
        s.setTcpNoDelay(true);
        DataInputStream in = new DataInputStream(raw);
        while (true) {
            int op = in.readUnsignedByte() & 15;
            int n = in.readUnsignedByte() & 127;
            if (n == 126) n = in.readUnsignedShort();
            else if (n == 127) return;
            byte[] mask = new byte[4], data = new byte[n];
            in.readFully(mask);
            in.readFully(data);
            for (int i = 0; i < n; i++) data[i] ^= mask[i % 4];
            if (op == 8) return;
            if (op != 1) continue;
            String[] msg = new String(data, "UTF-8").split("\\|", 2);
            if (msg.length < 2) continue;
            String reply;
            try { reply = msg[0] + "|200|" + handle(parse(msg[1])); }
            catch (Exception e) { log("error: " + e); reply = msg[0] + "|500|"; }
            byte[] r = reply.getBytes("UTF-8");
            ByteArrayOutputStream frame = new ByteArrayOutputStream();
            DataOutputStream f = new DataOutputStream(frame);
            f.writeByte(0x81);
            if (r.length < 126) f.writeByte(r.length);
            else if (r.length < 65536) { f.writeByte(126); f.writeShort(r.length); }
            else { f.writeByte(127); f.writeLong(r.length); }
            f.write(r);
            out.write(frame.toByteArray());
        }
    }

    static void client(Socket sock) {
        try (Socket s = sock) {
            s.setSoTimeout(15000);
            InputStream in = new BufferedInputStream(s.getInputStream());
            String[] first = line(in).split(" ");
            long len = 0;
            String wsKey = null;
            for (String h; !(h = line(in)).isEmpty(); ) {
                if (h.toLowerCase(Locale.ROOT).startsWith("sec-websocket-key:")) wsKey = h.substring(18).trim();
                if (h.toLowerCase(Locale.ROOT).startsWith("content-length:")) len = Long.parseLong(h.substring(15).trim());
            }
            int code = 200;
            String body = "";
            if (!first[0].equals("OPTIONS")) {
                Map<String, String> q = parse(first[1].substring(first[1].indexOf('?') + 1));
                if (q.containsKey("hello")) body = "RemoteKu " + VERSION;
                else {
                code = check(q.get("p"));
                if (code == 200 && wsKey != null) { socket(s, in, wsKey); return; }
                if (code == 200) try {
                    if (q.containsKey("f")) save(q.containsKey("dir") ? safe(q.get("dir")) : safe("/sdcard/Download"), q.get("f"), in, len);
                    else if (q.containsKey("dl")) { send(s.getOutputStream(), safe(q.get("dl"))); return; }
                    else body = handle(q);
                } catch (Exception e) { log("error: " + e); code = 500; }
                }
            }
            byte[] out = body.getBytes("UTF-8");
            s.getOutputStream().write(("HTTP/1.1 " + code + " X\r\nAccess-Control-Allow-Origin: *\r\nAccess-Control-Allow-Headers: *\r\nContent-Type: text/plain; charset=utf-8\r\nContent-Length: " + out.length + "\r\nConnection: close\r\n\r\n").getBytes());
            s.getOutputStream().write(out);
        } catch (Exception e) { log("koneksi: " + e); }
    }

    // hanya izinkan path di dalam /sdcard
    static File safe(String path) throws IOException {
        String root = new File("/sdcard").getCanonicalPath();
        File f = new File(path).getCanonicalFile();
        if (!f.getPath().equals(root) && !f.getPath().startsWith(root + "/")) throw new IOException("di luar /sdcard: " + path);
        return f;
    }

    static void send(OutputStream o, File f) throws IOException {
        try (InputStream in = new FileInputStream(f)) {
            o.write(("HTTP/1.1 200 OK\r\nContent-Type: application/octet-stream\r\nContent-Length: " + f.length() + "\r\nConnection: close\r\n\r\n").getBytes());
            byte[] b = new byte[65536];
            for (int n; (n = in.read(b)) > 0; ) o.write(b, 0, n);
        }
    }

    static void delete(File f) throws IOException {
        File[] kids = f.listFiles();
        if (kids != null) for (File k : kids) delete(k);
        if (!f.delete()) throw new IOException("gagal hapus " + f);
    }

    static void save(File dir, String name, InputStream in, long len) throws IOException {
        File f = new File(dir, new File(name).getName());
        try (OutputStream o = new FileOutputStream(f)) {
            byte[] b = new byte[65536];
            while (len > 0) {
                int n = in.read(b, 0, (int) Math.min(b.length, len));
                if (n < 0) { f.delete(); throw new EOFException("upload terputus"); }
                o.write(b, 0, n);
                len -= n;
            }
        }
    }

    static int num(Map<String, String> q, String n) { return q.containsKey(n) ? Integer.parseInt(q.get(n)) : 0; }

    static String handle(Map<String, String> q) throws Exception {
        if (q.containsKey("k")) {
            int k = num(q, "k"), down = "1".equals(q.get("u")) ? 0 : 1;
            if (PAD.containsKey(k)) ev(2, 1, PAD.get(k), down);
            else if (KEY.containsKey(k)) ev(0, 1, KEY.get(k), down);
            else if (down == 1) run("input", "keyevent", "" + k);
        }
        for (int i = Math.min(num(q, "d"), 500); i > 0; i--) tap(14);
        if (q.containsKey("t") && !q.get("t").isEmpty()) run("input", "text", q.get("t"));
        if (q.containsKey("e")) tap(28);
        if (q.containsKey("home") || q.containsKey("3")) tap(172);
        if (q.containsKey("v")) { int v = num(q, "v"); tap(v == 101 ? 113 : v > 0 ? 115 : 114); }
        if (q.containsKey("m") && KEY.containsKey(num(q, "m"))) tap(KEY.get(num(q, "m")));
        // mouse: mx,my gerak; w scroll; mb tombol (0 kiri, 1 kanan) dengan u=1 untuk lepas
        if (q.containsKey("mx")) ev(1, 2, 0, num(q, "mx"));
        if (q.containsKey("my")) ev(1, 2, 1, num(q, "my"));
        if (q.containsKey("w")) ev(1, 2, 8, num(q, "w"));
        if (q.containsKey("mb")) ev(1, 1, 272 + num(q, "mb"), "1".equals(q.get("u")) ? 0 : 1);
        // stik analog gamepad, -100..100
        String[] axis = {"lx", "ly", "rx", "ry", "hx", "hy"};
        int[] code = {0, 1, 2, 5, 16, 17};
        for (int i = 0; i < 6; i++) if (q.containsKey(axis[i])) ev(2, 3, code[i], num(q, axis[i]));
        if (q.containsKey("set") || q.containsKey("82")) run("am", "start", "-a", "android.settings.SETTINGS");
        String url = q.get("url");
        if (url != null && url.matches("(?i)https?://.+")) run("am", "start", "-a", "android.intent.action.VIEW", "-d", url);
        if (q.containsKey("sleep")) {
            if (sleeper != null) sleeper.cancel();
            int min = num(q, "sleep");
            if (min > 0) (sleeper = new Timer()).schedule(new TimerTask() {
                public void run() { try { Daemon.run("input", "keyevent", "223"); } catch (Exception e) { log("sleep: " + e); } }
            }, min * 60000L);
        }
        if (q.containsKey("app")) {
            PackageManager pm = ctx.getPackageManager();
            Intent i = pm.getLeanbackLaunchIntentForPackage(q.get("app"));
            if (i == null) i = pm.getLaunchIntentForPackage(q.get("app"));
            if (i != null) run("am", "start", "-n", i.getComponent().flattenToString());
        }
        if (q.containsKey("apps")) {
            PackageManager pm = ctx.getPackageManager();
            JSONObject j = new JSONObject();
            for (String c : new String[]{Intent.CATEGORY_LAUNCHER, Intent.CATEGORY_LEANBACK_LAUNCHER})
                for (ResolveInfo r : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(c), 0))
                    j.put(r.activityInfo.packageName, r.loadLabel(pm).toString());
            return j.toString();
        }
        if (q.containsKey("ls")) {
            File dir = safe(q.get("ls"));
            org.json.JSONArray list = new org.json.JSONArray();
            File[] kids = dir.listFiles();
            if (kids != null) {
                Arrays.sort(kids, (x, y) -> x.isDirectory() != y.isDirectory() ? (x.isDirectory() ? -1 : 1) : x.getName().compareToIgnoreCase(y.getName()));
                for (File k : kids) list.put(new JSONObject().put("n", k.getName()).put("d", k.isDirectory()).put("s", k.length()));
            }
            return new JSONObject().put("path", dir.getPath()).put("root", safe("/sdcard").getPath()).put("list", list).toString();
        }
        if (q.containsKey("rm")) {
            File f = safe(q.get("rm"));
            if (f.equals(safe("/sdcard"))) throw new IOException("tidak boleh hapus /sdcard");
            delete(f);
        }
        if (q.containsKey("mkdir") && !safe(q.get("mkdir")).mkdir()) throw new IOException("gagal buat folder");
        if (q.containsKey("mv")) {
            File to = safe(q.get("to"));
            if (to.exists() || !safe(q.get("mv")).renameTo(to)) throw new IOException("gagal ganti nama");
        }
        if (q.containsKey("apk")) {
            String tmp = "/data/local/tmp/remoteku.apk";
            boolean ok = run("cp", safe(q.get("apk")).getPath(), tmp) && run("pm", "install", "-r", tmp);
            new File(tmp).delete();
            if (!ok) throw new IOException("pemasangan APK gagal");
        }
        if (q.containsKey("log")) {
            try (RandomAccessFile f = new RandomAccessFile(DATA + "log.txt", "r")) {
                byte[] b = new byte[(int) Math.min(f.length(), 8000)];
                f.seek(f.length() - b.length);
                f.readFully(b);
                return new String(b, "UTF-8");
            }
        }
        return "";
    }
}
