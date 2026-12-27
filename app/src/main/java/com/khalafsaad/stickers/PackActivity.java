package com.khalafsaad.stickers;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.GridView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;

public class PackActivity extends Activity {

    /** The app is Arabic-only, so the UI is always laid out right to left. */
    @Override
    protected void attachBaseContext(android.content.Context base) {
        android.content.res.Configuration config =
                new android.content.res.Configuration(base.getResources().getConfiguration());
        java.util.Locale arabic = new java.util.Locale("ar", "EG");
        config.setLocale(arabic);
        config.setLayoutDirection(arabic);
        super.attachBaseContext(base.createConfigurationContext(config));
    }

    public static final String EXTRA_ID = "pack_id";

    private static final int REQ_ADD = 200;
    private static final String ACTION_ENABLE_STICKER_PACK = "com.whatsapp.intent.action.ENABLE_STICKER_PACK";

    private PackStore store;
    private Pack pack;
    private TextView statusText;
    private GridView grid;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_pack);
        store = new PackStore(this);
        String identifier = getIntent().getStringExtra(EXTRA_ID);
        pack = identifier == null ? null : store.find(identifier);
        if (pack == null) {
            Toast.makeText(this, R.string.open_failed, Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        TextView title = (TextView) findViewById(R.id.packTitle);
        TextView meta = (TextView) findViewById(R.id.packMeta);
        TextView warnings = (TextView) findViewById(R.id.warningText);
        statusText = (TextView) findViewById(R.id.statusText);
        grid = (GridView) findViewById(R.id.stickerGrid);
        Button addButton = (Button) findViewById(R.id.addButton);

        title.setText(pack.name);
        String count = getString(R.string.stickers_count, pack.stickers.size());
        String kind = getString(pack.animated ? R.string.pack_animated : R.string.pack_static);
        if (pack.hasSound()) {
            meta.setText(getString(R.string.pack_meta_three, count, kind,
                    getString(R.string.pack_has_sound)));
        } else {
            meta.setText(getString(R.string.pack_meta, count, kind));
        }

        if (pack.warnings.isEmpty()) {
            warnings.setVisibility(View.GONE);
        } else {
            warnings.setVisibility(View.VISIBLE);
            StringBuilder text = new StringBuilder();
            for (String warning : pack.warnings) {
                if (text.length() > 0) text.append("\n");
                text.append("- ").append(warning);
            }
            warnings.setText(text.toString());
        }

        grid.setAdapter(new StickerAdapter(this, pack, new File(store.packsDir(), pack.identifier)));
        addButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                addToWhatsApp();
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (pack != null) updateStatus();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_ADD) {
            grid.postDelayed(new Runnable() {
                @Override
                public void run() {
                    updateStatus();
                }
            }, 900);
        }
    }

    private void updateStatus() {
        boolean added = WhitelistCheck.isWhitelisted(this, pack.identifier);
        statusText.setText(added ? R.string.added : R.string.not_added);
        statusText.setTextColor(getResources().getColor(added ? R.color.green : R.color.muted));
    }

    private void addToWhatsApp() {
        boolean consumer = WhitelistCheck.isWhatsAppConsumerAppInstalled(getPackageManager());
        boolean smb = WhitelistCheck.isWhatsAppSmbAppInstalled(getPackageManager());
        if (!consumer && !smb) {
            showDialog(getString(R.string.add_to_whatsapp), getString(R.string.no_whatsapp));
            return;
        }
        if (consumer && smb) {
            new AlertDialog.Builder(this)
                    .setTitle(R.string.add_to_whatsapp)
                    .setItems(new String[]{"WhatsApp", "WhatsApp Business"},
                            new DialogInterface.OnClickListener() {
                                @Override
                                public void onClick(DialogInterface dialog, int which) {
                                    sendTo(which == 0
                                            ? WhitelistCheck.CONSUMER_WHATSAPP_PACKAGE_NAME
                                            : WhitelistCheck.SMB_WHATSAPP_PACKAGE_NAME);
                                }
                            })
                    .show();
            return;
        }
        sendTo(consumer
                ? WhitelistCheck.CONSUMER_WHATSAPP_PACKAGE_NAME
                : WhitelistCheck.SMB_WHATSAPP_PACKAGE_NAME);
    }

    private void sendTo(String packageName) {
        Intent intent = new Intent();
        intent.setAction(ACTION_ENABLE_STICKER_PACK);
        intent.putExtra("sticker_pack_id", pack.identifier);
        intent.putExtra("sticker_pack_authority", BuildConfig.CONTENT_PROVIDER_AUTHORITY);
        intent.putExtra("sticker_pack_name", pack.name);
        intent.setPackage(packageName);
        try {
            startActivityForResult(intent, REQ_ADD);
        } catch (ActivityNotFoundException e) {
            showDialog(getString(R.string.add_to_whatsapp), getString(R.string.no_whatsapp));
        } catch (SecurityException e) {
            showDialog(getString(R.string.add_to_whatsapp), getString(R.string.no_whatsapp));
        }
    }

    private void showDialog(String title, String message) {
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton(R.string.ok, null)
                .show();
    }
}
