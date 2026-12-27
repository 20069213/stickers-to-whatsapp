package com.khalafsaad.stickers;

import android.content.Context;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Reads a .wastickers file (a zip with contents.json inside) and stores its packs. */
public final class Importer {

    public static final String CONTENTS = "contents.json";
    private static final String TAG = "Importer";
    private static final Charset UTF8 = Charset.forName("UTF-8");

    private static final int MIN_STICKERS = 3;
    private static final int MAX_STICKERS = 30;
    private static final long MAX_STATIC_BYTES = 100L * 1024L;
    private static final long MAX_ANIMATED_BYTES = 500L * 1024L;
    private static final long MAX_SOUND_BYTES = 256L * 1024L;

    public static class Result {
        public final List<Pack> packs = new ArrayList<Pack>();
        public final List<String> warnings = new ArrayList<String>();
        public String error;
    }

    private Importer() {
    }

    public static Result importZip(Context ctx, InputStream input) {
        Result result = new Result();
        File tmp = null;
        try {
            tmp = File.createTempFile("wastickers", ".zip", ctx.getCacheDir());
            OutputStream out = new FileOutputStream(tmp);
            try {
                copy(input, out);
            } finally {
                out.close();
            }
            ZipFile zip = new ZipFile(tmp);
            try {
                readZip(ctx, zip, result);
            } finally {
                zip.close();
            }
        } catch (Exception e) {
            Log.e(TAG, "import failed", e);
            if (result.error == null) result.error = ctx.getString(R.string.err_zip);
        } finally {
            if (input != null) {
                try {
                    input.close();
                } catch (IOException ignored) {
                }
            }
            if (tmp != null) tmp.delete();
        }
        return result;
    }

    private static void readZip(Context ctx, ZipFile zip, Result result) throws IOException {
        String contentsName = findContentsEntry(zip);
        if (contentsName == null) {
            result.error = ctx.getString(R.string.err_no_contents);
            return;
        }
        String base = "";
        int slash = contentsName.lastIndexOf('/');
        if (slash >= 0) base = contentsName.substring(0, slash + 1);

        JSONObject root;
        try {
            root = new JSONObject(readEntry(zip, contentsName));
        } catch (Exception e) {
            result.error = ctx.getString(R.string.err_no_contents);
            return;
        }
        JSONArray packs = root.optJSONArray("sticker_packs");
        if (packs == null || packs.length() == 0) {
            result.error = ctx.getString(R.string.err_no_packs);
            return;
        }

        PackStore store = new PackStore(ctx);
        String sharedPlayLink = root.optString("android_play_store_link", "");
        String sharedIosLink = root.optString("ios_app_store_link", "");

        for (int i = 0; i < packs.length(); i++) {
            JSONObject po = packs.optJSONObject(i);
            if (po == null) continue;

            Pack pack = new Pack();
            pack.identifier = sanitizeIdentifier(po.optString("identifier", "pack" + (i + 1)));
            pack.name = trim(po.optString("name", pack.identifier), 128);
            pack.publisher = trim(po.optString("publisher", ""), 128);
            pack.publisherEmail = po.optString("publisher_email", "");
            pack.publisherWebsite = po.optString("publisher_website", "");
            pack.privacyPolicyWebsite = po.optString("privacy_policy_website", "");
            pack.licenseAgreementWebsite = po.optString("license_agreement_website", "");
            pack.androidPlayStoreLink = po.optString("android_play_store_link", sharedPlayLink);
            pack.iosAppStoreLink = po.optString("ios_app_store_link", sharedIosLink);
            pack.imageDataVersion = po.optString("image_data_version", "1");
            boolean declaredAnimated = po.optBoolean("animated_sticker_pack", false);

            File dir = new File(store.packsDir(), pack.identifier);
            boolean existed = dir.isDirectory();
            if (!existed && !dir.mkdirs()) {
                result.warnings.add(ctx.getString(R.string.err_no_packs));
                continue;
            }

            int warnStart = result.warnings.size();
            JSONArray stickers = po.optJSONArray("stickers");
            boolean anyAnimated = false;
            if (stickers != null) {
                for (int j = 0; j < stickers.length(); j++) {
                    JSONObject so = stickers.optJSONObject(j);
                    if (so == null) continue;
                    String image = basename(so.optString("image_file", ""));
                    if (image.length() == 0) continue;
                    if (!extract(zip, base, image, dir)) {
                        result.warnings.add(ctx.getString(R.string.warn_missing, image));
                        continue;
                    }
                    Sticker s = new Sticker();
                    s.fileName = image;
                    s.accessibilityText = so.optString("accessibility_text", "");
                    JSONArray em = so.optJSONArray("emojis");
                    if (em != null) {
                        for (int k = 0; k < em.length() && s.emojis.size() < 3; k++) {
                            String e = em.optString(k, "");
                            if (e.length() > 0) s.emojis.add(e);
                        }
                    }
                    File imageFile = new File(dir, image);
                    WebPInfo info = readWebPInfo(imageFile);
                    if (info == null) {
                        result.warnings.add(ctx.getString(R.string.warn_not_webp, image));
                    } else if (info.animated) {
                        anyAnimated = true;
                    }
                    String sound = basename(so.optString("sound_file", ""));
                    if (sound.length() > 0) {
                        String lower = sound.toLowerCase(Locale.US);
                        if (!lower.endsWith(".opus") && !lower.endsWith(".m4a")) {
                            result.warnings.add(ctx.getString(R.string.warn_sound_ext, sound));
                        } else if (!extract(zip, base, sound, dir)) {
                            result.warnings.add(ctx.getString(R.string.warn_missing, sound));
                        } else {
                            s.soundFile = sound;
                            if (new File(dir, sound).length() > MAX_SOUND_BYTES) {
                                result.warnings.add(ctx.getString(R.string.warn_sound, sound));
                            }
                        }
                    }
                    pack.stickers.add(s);
                }
            }

            String tray = basename(po.optString("tray_image_file", ""));
            if (tray.length() > 0 && extract(zip, base, tray, dir)) {
                pack.trayFile = tray;
            } else if (!pack.stickers.isEmpty()) {
                pack.trayFile = pack.stickers.get(0).fileName;
                result.warnings.add(ctx.getString(R.string.warn_tray));
            }

            pack.animated = declaredAnimated || anyAnimated;

            if (pack.stickers.size() < MIN_STICKERS || pack.stickers.size() > MAX_STICKERS) {
                result.warnings.add(ctx.getString(R.string.warn_sticker_count, pack.stickers.size()));
            }
            for (Sticker s : pack.stickers) {
                File f = new File(dir, s.fileName);
                long size = f.length();
                long max = pack.animated ? MAX_ANIMATED_BYTES : MAX_STATIC_BYTES;
                if (size > max) {
                    result.warnings.add(ctx.getString(R.string.warn_size, s.fileName, human(size)));
                }
                WebPInfo info = readWebPInfo(f);
                if (info != null && info.width > 0 && (info.width != 512 || info.height != 512)) {
                    result.warnings.add(ctx.getString(R.string.warn_dims, s.fileName, info.width, info.height));
                }
            }
            for (int w = warnStart; w < result.warnings.size(); w++) {
                pack.warnings.add(result.warnings.get(w));
            }

            // A fresh image_data_version makes WhatsApp pick up re-imported content.
            if (existed) {
                pack.imageDataVersion = pack.imageDataVersion + "." + (System.currentTimeMillis() / 1000L);
            }
            store.save(pack);
            result.packs.add(pack);
        }

        if (result.packs.isEmpty() && result.error == null) {
            result.error = ctx.getString(R.string.err_no_packs);
        }
    }

    private static String findContentsEntry(ZipFile zip) {
        ZipEntry direct = zip.getEntry(CONTENTS);
        if (direct != null && !direct.isDirectory()) return CONTENTS;
        String best = null;
        Enumeration<? extends ZipEntry> en = zip.entries();
        while (en.hasMoreElements()) {
            ZipEntry e = en.nextElement();
            if (e.isDirectory()) continue;
            String name = e.getName();
            if (!name.toLowerCase(Locale.US).endsWith(CONTENTS)) continue;
            if (best == null || name.length() < best.length()) best = name;
        }
        return best;
    }

    private static String readEntry(ZipFile zip, String name) throws IOException {
        InputStream in = zip.getInputStream(zip.getEntry(name));
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return new String(out.toByteArray(), UTF8);
        } finally {
            in.close();
        }
    }

    private static boolean extract(ZipFile zip, String base, String name, File dir) throws IOException {
        ZipEntry entry = null;
        if (base.length() > 0) entry = zip.getEntry(base + name);
        if (entry == null || entry.isDirectory()) entry = zip.getEntry(name);
        if (entry == null || entry.isDirectory()) {
            Enumeration<? extends ZipEntry> en = zip.entries();
            while (en.hasMoreElements()) {
                ZipEntry cand = en.nextElement();
                if (cand.isDirectory()) continue;
                String cn = cand.getName();
                if (cn.equals(name) || cn.endsWith("/" + name)) {
                    entry = cand;
                    break;
                }
            }
        }
        if (entry == null || entry.isDirectory()) return false;
        File out = new File(dir, name);
        InputStream in = zip.getInputStream(entry);
        OutputStream os = new FileOutputStream(out);
        try {
            copy(in, os);
        } finally {
            in.close();
            os.close();
        }
        return true;
    }

    static String basename(String raw) {
        if (raw == null) return "";
        String s = raw.trim().replace('\\', '/');
        int slash = s.lastIndexOf('/');
        if (slash >= 0) s = s.substring(slash + 1);
        if (s.equals(".") || s.equals("..") || s.indexOf("..") >= 0) return "";
        return s;
    }

    static String sanitizeIdentifier(String raw) {
        StringBuilder sb = new StringBuilder();
        if (raw != null) {
            for (int i = 0; i < raw.length() && sb.length() < 100; i++) {
                char c = raw.charAt(i);
                if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9')
                        || c == '_' || c == '-') {
                    sb.append(c);
                } else if (c == ' ' || c == '.') {
                    sb.append('_');
                }
            }
        }
        if (sb.length() == 0) sb.append("pack");
        return sb.toString();
    }

    private static String trim(String s, int max) {
        if (s == null) return "";
        s = s.trim();
        return s.length() > max ? s.substring(0, max) : s;
    }

    static String human(long bytes) {
        if (bytes >= 1024L * 1024L) return String.format(Locale.US, "%.1fMB", bytes / 1048576.0);
        return String.format(Locale.US, "%dKB", Math.max(1, bytes / 1024L));
    }

    static void copy(InputStream in, OutputStream out) throws IOException {
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
    }

    public static class WebPInfo {
        public int width;
        public int height;
        public boolean animated;
    }

    /** Reads size and animation flag from a WebP header without decoding the image. */
    static WebPInfo readWebPInfo(File file) {
        if (file == null || !file.isFile()) return null;
        byte[] h = new byte[40];
        int read = 0;
        try {
            InputStream in = new FileInputStream(file);
            try {
                while (read < h.length) {
                    int n = in.read(h, read, h.length - read);
                    if (n <= 0) break;
                    read += n;
                }
            } finally {
                in.close();
            }
        } catch (IOException e) {
            return null;
        }
        if (read < 30) return null;
        if (!(h[0] == 'R' && h[1] == 'I' && h[2] == 'F' && h[3] == 'F')) return null;
        if (!(h[8] == 'W' && h[9] == 'E' && h[10] == 'B' && h[11] == 'P')) return null;
        String chunk = new String(h, 12, 4, UTF8);
        WebPInfo info = new WebPInfo();
        if ("VP8X".equals(chunk)) {
            int flags = h[20] & 0xFF;
            info.animated = (flags & 0x02) != 0;
            info.width = 1 + ((h[24] & 0xFF) | ((h[25] & 0xFF) << 8) | ((h[26] & 0xFF) << 16));
            info.height = 1 + ((h[27] & 0xFF) | ((h[28] & 0xFF) << 8) | ((h[29] & 0xFF) << 16));
        } else if ("VP8 ".equals(chunk)) {
            info.width = ((h[26] & 0xFF) | ((h[27] & 0xFF) << 8)) & 0x3FFF;
            info.height = ((h[28] & 0xFF) | ((h[29] & 0xFF) << 8)) & 0x3FFF;
        } else if ("VP8L".equals(chunk)) {
            int b = (h[21] & 0xFF) | ((h[22] & 0xFF) << 8) | ((h[23] & 0xFF) << 16) | ((h[24] & 0xFF) << 24);
            info.width = (b & 0x3FFF) + 1;
            info.height = ((b >> 14) & 0x3FFF) + 1;
        } else {
            return null;
        }
        return info;
    }
}
