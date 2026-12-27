package com.khalafsaad.stickers;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.res.AssetFileDescriptor;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.text.TextUtils;

import java.io.File;
import java.io.FileNotFoundException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Serves sticker packs to WhatsApp. Column names and URI shapes come from the
 * official WhatsApp sticker documentation and must not be changed.
 */
public class StickerContentProvider extends ContentProvider {

    public static final String STICKER_PACK_IDENTIFIER_IN_QUERY = "sticker_pack_identifier";
    public static final String STICKER_PACK_NAME_IN_QUERY = "sticker_pack_name";
    public static final String STICKER_PACK_PUBLISHER_IN_QUERY = "sticker_pack_publisher";
    public static final String STICKER_PACK_ICON_IN_QUERY = "sticker_pack_icon";
    public static final String ANDROID_APP_DOWNLOAD_LINK_IN_QUERY = "android_play_store_link";
    public static final String IOS_APP_DOWNLOAD_LINK_IN_QUERY = "ios_app_download_link";
    public static final String PUBLISHER_EMAIL = "sticker_pack_publisher_email";
    public static final String PUBLISHER_WEBSITE = "sticker_pack_publisher_website";
    public static final String PRIVACY_POLICY_WEBSITE = "sticker_pack_privacy_policy_website";
    public static final String LICENSE_AGREEMENT_WEBSITE = "sticker_pack_license_agreement_website";
    public static final String IMAGE_DATA_VERSION = "image_data_version";
    public static final String AVOID_CACHE = "whatsapp_will_not_cache_stickers";
    public static final String ANIMATED_STICKER_PACK = "animated_sticker_pack";

    public static final String STICKER_FILE_NAME_IN_QUERY = "sticker_file_name";
    public static final String STICKER_FILE_EMOJI_IN_QUERY = "sticker_emoji";
    public static final String STICKER_FILE_ACCESSIBILITY_TEXT_IN_QUERY = "sticker_accessibility_text";
    public static final String STICKER_SOUND_FILE_NAME_IN_QUERY = "sticker_sound_file_name";

    private static final String METADATA = "metadata";
    private static final String STICKERS = "stickers";
    private static final String STICKERS_ASSET = "stickers_asset";

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs,
                        String sortOrder) {
        List<String> segments = uri.getPathSegments();
        if (segments.isEmpty()) throw new IllegalArgumentException("Unknown URI: " + uri);
        PackStore store = new PackStore(getContext());
        String first = segments.get(0);

        if (METADATA.equals(first)) {
            List<Pack> packs;
            if (segments.size() == 1) {
                packs = store.loadAll();
            } else {
                packs = new ArrayList<Pack>();
                Pack pack = store.find(segments.get(1));
                if (pack != null) packs.add(pack);
            }
            return packInfoCursor(uri, packs);
        }

        if (STICKERS.equals(first) && segments.size() >= 2) {
            Pack pack = store.find(segments.get(1));
            MatrixCursor cursor = new MatrixCursor(new String[]{
                    STICKER_FILE_NAME_IN_QUERY,
                    STICKER_FILE_EMOJI_IN_QUERY,
                    STICKER_FILE_ACCESSIBILITY_TEXT_IN_QUERY,
                    STICKER_SOUND_FILE_NAME_IN_QUERY});
            if (pack != null) {
                for (Sticker sticker : pack.stickers) {
                    cursor.addRow(new Object[]{
                            sticker.fileName,
                            TextUtils.join(",", sticker.emojis),
                            sticker.accessibilityText,
                            sticker.soundFile});
                }
            }
            cursor.setNotificationUri(getContext().getContentResolver(), uri);
            return cursor;
        }

        throw new IllegalArgumentException("Unknown URI: " + uri);
    }

    private Cursor packInfoCursor(Uri uri, List<Pack> packs) {
        MatrixCursor cursor = new MatrixCursor(new String[]{
                STICKER_PACK_IDENTIFIER_IN_QUERY,
                STICKER_PACK_NAME_IN_QUERY,
                STICKER_PACK_PUBLISHER_IN_QUERY,
                STICKER_PACK_ICON_IN_QUERY,
                ANDROID_APP_DOWNLOAD_LINK_IN_QUERY,
                IOS_APP_DOWNLOAD_LINK_IN_QUERY,
                PUBLISHER_EMAIL,
                PUBLISHER_WEBSITE,
                PRIVACY_POLICY_WEBSITE,
                LICENSE_AGREEMENT_WEBSITE,
                IMAGE_DATA_VERSION,
                AVOID_CACHE,
                ANIMATED_STICKER_PACK});
        for (Pack pack : packs) {
            MatrixCursor.RowBuilder row = cursor.newRow();
            row.add(pack.identifier);
            row.add(pack.name);
            row.add(pack.publisher);
            row.add(pack.trayFile);
            row.add(pack.androidPlayStoreLink);
            row.add(pack.iosAppStoreLink);
            row.add(pack.publisherEmail);
            row.add(pack.publisherWebsite);
            row.add(pack.privacyPolicyWebsite);
            row.add(pack.licenseAgreementWebsite);
            row.add(pack.imageDataVersion);
            row.add(0);
            row.add(pack.animated ? 1 : 0);
        }
        cursor.setNotificationUri(getContext().getContentResolver(), uri);
        return cursor;
    }

    @Override
    public AssetFileDescriptor openAssetFile(Uri uri, String mode) throws FileNotFoundException {
        List<String> segments = uri.getPathSegments();
        if (segments.size() != 3 || !STICKERS_ASSET.equals(segments.get(0))) {
            throw new FileNotFoundException("Unknown uri: " + uri);
        }
        String identifier = segments.get(1);
        String fileName = segments.get(2);
        PackStore store = new PackStore(getContext());
        Pack pack = store.find(identifier);
        if (pack == null) throw new FileNotFoundException("No pack: " + identifier);
        if (!serves(pack, fileName)) throw new FileNotFoundException("Not part of pack: " + fileName);
        File file = new File(store.packDir(pack), fileName);
        if (!file.isFile()) throw new FileNotFoundException("Missing file: " + file);
        ParcelFileDescriptor descriptor =
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
        return new AssetFileDescriptor(descriptor, 0, AssetFileDescriptor.UNKNOWN_LENGTH);
    }

    private boolean serves(Pack pack, String fileName) {
        if (fileName == null || fileName.length() == 0) return false;
        if (fileName.equals(pack.trayFile)) return true;
        for (Sticker sticker : pack.stickers) {
            if (fileName.equals(sticker.fileName)) return true;
            if (sticker.hasSound() && fileName.equals(sticker.soundFile)) return true;
        }
        return false;
    }

    @Override
    public String getType(Uri uri) {
        List<String> segments = uri.getPathSegments();
        if (segments.isEmpty()) return null;
        String first = segments.get(0);
        String authority = BuildConfig.CONTENT_PROVIDER_AUTHORITY;
        if (METADATA.equals(first)) {
            return segments.size() == 1
                    ? "vnd.android.cursor.dir/vnd." + authority + "." + METADATA
                    : "vnd.android.cursor.item/vnd." + authority + "." + METADATA;
        }
        if (STICKERS.equals(first)) {
            return "vnd.android.cursor.dir/vnd." + authority + "." + STICKERS;
        }
        if (STICKERS_ASSET.equals(first) && segments.size() >= 3) {
            String name = segments.get(2).toLowerCase(Locale.US);
            if (name.endsWith(".webp")) return "image/webp";
            if (name.endsWith(".png")) return "image/png";
            if (name.endsWith(".m4a")) return "audio/mp4";
            return "audio/ogg";
        }
        return null;
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException("Not supported");
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        throw new UnsupportedOperationException("Not supported");
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException("Not supported");
    }
}
