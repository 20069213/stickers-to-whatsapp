package com.khalafsaad.stickers;

import android.content.Context;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

public final class PackStore {

    public static final String META_FILE = "meta.json";
    private static final String TAG = "PackStore";
    private static final Charset UTF8 = Charset.forName("UTF-8");

    private final Context context;

    public PackStore(Context context) {
        this.context = context.getApplicationContext();
    }

    public File packsDir() {
        File dir = new File(context.getFilesDir(), "packs");
        if (!dir.exists()) {
            dir.mkdirs();
        }
        return dir;
    }

    public File packDir(Pack pack) {
        return new File(packsDir(), pack.identifier);
    }

    public List<Pack> loadAll() {
        List<Pack> out = new ArrayList<Pack>();
        File[] dirs = packsDir().listFiles();
        if (dirs == null) return out;
        for (File d : dirs) {
            if (!d.isDirectory()) continue;
            Pack p = load(d);
            if (p != null) out.add(p);
        }
        Collections.sort(out, new Comparator<Pack>() {
            @Override
            public int compare(Pack a, Pack b) {
                return a.name.compareToIgnoreCase(b.name);
            }
        });
        return out;
    }

    public Pack find(String identifier) {
        if (identifier == null || identifier.length() == 0) return null;
        File dir = new File(packsDir(), identifier);
        if (!dir.isDirectory()) return null;
        return load(dir);
    }

    public Pack load(File dir) {
        File meta = new File(dir, META_FILE);
        if (!meta.isFile()) return null;
        try {
            JSONObject o = new JSONObject(readText(meta));
            Pack p = new Pack();
            p.identifier = o.optString("identifier", dir.getName());
            p.name = o.optString("name", p.identifier);
            p.publisher = o.optString("publisher", "");
            p.publisherEmail = o.optString("publisher_email", "");
            p.publisherWebsite = o.optString("publisher_website", "");
            p.privacyPolicyWebsite = o.optString("privacy_policy_website", "");
            p.licenseAgreementWebsite = o.optString("license_agreement_website", "");
            p.androidPlayStoreLink = o.optString("android_play_store_link", "");
            p.iosAppStoreLink = o.optString("ios_app_store_link", "");
            p.imageDataVersion = o.optString("image_data_version", "1");
            p.trayFile = o.optString("tray_image_file", "");
            p.animated = o.optBoolean("animated", false);
            JSONArray warn = o.optJSONArray("warnings");
            if (warn != null) {
                for (int i = 0; i < warn.length(); i++) {
                    String w = warn.optString(i, "");
                    if (w.length() > 0) p.warnings.add(w);
                }
            }
            JSONArray st = o.optJSONArray("stickers");
            if (st != null) {
                for (int i = 0; i < st.length(); i++) {
                    JSONObject so = st.optJSONObject(i);
                    if (so == null) continue;
                    Sticker s = new Sticker();
                    s.fileName = so.optString("image_file", "");
                    s.accessibilityText = so.optString("accessibility_text", "");
                    s.soundFile = so.optString("sound_file", "");
                    JSONArray em = so.optJSONArray("emojis");
                    if (em != null) {
                        for (int j = 0; j < em.length(); j++) {
                            String e = em.optString(j, "");
                            if (e.length() > 0) s.emojis.add(e);
                        }
                    }
                    if (s.fileName.length() > 0) p.stickers.add(s);
                }
            }
            return p;
        } catch (Exception e) {
            Log.e(TAG, "cannot read " + dir, e);
            return null;
        }
    }

    public void save(Pack p) {
        File dir = packDir(p);
        if (!dir.exists()) dir.mkdirs();
        try {
            JSONObject o = new JSONObject();
            o.put("identifier", p.identifier);
            o.put("name", p.name);
            o.put("publisher", p.publisher);
            o.put("publisher_email", p.publisherEmail);
            o.put("publisher_website", p.publisherWebsite);
            o.put("privacy_policy_website", p.privacyPolicyWebsite);
            o.put("license_agreement_website", p.licenseAgreementWebsite);
            o.put("android_play_store_link", p.androidPlayStoreLink);
            o.put("ios_app_store_link", p.iosAppStoreLink);
            o.put("image_data_version", p.imageDataVersion);
            o.put("tray_image_file", p.trayFile);
            o.put("animated", p.animated);
            JSONArray warn = new JSONArray();
            for (String w : p.warnings) warn.put(w);
            o.put("warnings", warn);
            JSONArray arr = new JSONArray();
            for (Sticker s : p.stickers) {
                JSONObject so = new JSONObject();
                so.put("image_file", s.fileName);
                so.put("accessibility_text", s.accessibilityText);
                so.put("sound_file", s.soundFile);
                JSONArray em = new JSONArray();
                for (String e : s.emojis) em.put(e);
                so.put("emojis", em);
                arr.put(so);
            }
            o.put("stickers", arr);
            writeText(new File(dir, META_FILE), o.toString(2));
        } catch (Exception e) {
            Log.e(TAG, "cannot save " + p.identifier, e);
        }
    }

    static String readText(File file) throws Exception {
        InputStream in = new FileInputStream(file);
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

    static void writeText(File file, String text) throws Exception {
        OutputStream out = new FileOutputStream(file);
        try {
            out.write(text.getBytes(UTF8));
        } finally {
            out.close();
        }
    }
}
