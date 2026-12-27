package com.khalafsaad.stickers;

import android.content.ContentResolver;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ProviderInfo;
import android.database.Cursor;
import android.net.Uri;

/** Asks WhatsApp whether a pack of ours has been added already. */
final class WhitelistCheck {

    static final String CONSUMER_WHATSAPP_PACKAGE_NAME = "com.whatsapp";
    static final String SMB_WHATSAPP_PACKAGE_NAME = "com.whatsapp.w4b";

    private static final String AUTHORITY_QUERY_PARAM = "authority";
    private static final String IDENTIFIER_QUERY_PARAM = "identifier";
    private static final String STICKER_APP_AUTHORITY = BuildConfig.CONTENT_PROVIDER_AUTHORITY;
    private static final String CONTENT_PROVIDER = ".provider.sticker_whitelist_check";
    private static final String QUERY_PATH = "is_whitelisted";
    private static final String QUERY_RESULT_COLUMN_NAME = "result";

    private WhitelistCheck() {
    }

    static boolean isWhitelisted(Context context, String identifier) {
        try {
            boolean consumer = isWhatsAppConsumerAppInstalled(context.getPackageManager());
            boolean smb = isWhatsAppSmbAppInstalled(context.getPackageManager());
            if (!consumer && !smb) return false;
            boolean consumerResult = !consumer
                    || isWhitelistedFromProvider(context, identifier, CONSUMER_WHATSAPP_PACKAGE_NAME);
            boolean smbResult = !smb
                    || isWhitelistedFromProvider(context, identifier, SMB_WHATSAPP_PACKAGE_NAME);
            return consumerResult && smbResult;
        } catch (Exception e) {
            return false;
        }
    }

    private static boolean isWhitelistedFromProvider(Context context, String identifier,
                                                     String whatsappPackageName) {
        PackageManager packageManager = context.getPackageManager();
        if (!isPackageInstalled(whatsappPackageName, packageManager)) return true;
        String providerAuthority = whatsappPackageName + CONTENT_PROVIDER;
        ProviderInfo info = packageManager.resolveContentProvider(providerAuthority,
                PackageManager.GET_META_DATA);
        if (info == null) return false;
        Uri queryUri = new Uri.Builder()
                .scheme(ContentResolver.SCHEME_CONTENT)
                .authority(providerAuthority)
                .appendPath(QUERY_PATH)
                .appendQueryParameter(AUTHORITY_QUERY_PARAM, STICKER_APP_AUTHORITY)
                .appendQueryParameter(IDENTIFIER_QUERY_PARAM, identifier)
                .build();
        Cursor cursor = null;
        try {
            cursor = context.getContentResolver().query(queryUri, null, null, null, null);
            if (cursor != null && cursor.moveToFirst()) {
                int index = cursor.getColumnIndex(QUERY_RESULT_COLUMN_NAME);
                if (index < 0) return false;
                return cursor.getInt(index) == 1;
            }
        } catch (Exception ignored) {
        } finally {
            if (cursor != null) cursor.close();
        }
        return false;
    }

    static boolean isPackageInstalled(String packageName, PackageManager packageManager) {
        try {
            ApplicationInfo info = packageManager.getApplicationInfo(packageName, 0);
            return info != null && info.enabled;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    static boolean isWhatsAppConsumerAppInstalled(PackageManager packageManager) {
        return isPackageInstalled(CONSUMER_WHATSAPP_PACKAGE_NAME, packageManager);
    }

    static boolean isWhatsAppSmbAppInstalled(PackageManager packageManager) {
        return isPackageInstalled(SMB_WHATSAPP_PACKAGE_NAME, packageManager);
    }
}
