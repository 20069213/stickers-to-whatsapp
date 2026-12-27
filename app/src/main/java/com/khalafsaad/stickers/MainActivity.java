package com.khalafsaad.stickers;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.content.ActivityNotFoundException;
import android.content.DialogInterface;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.AdapterView;
import android.widget.Button;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Activity {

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

    /** Debug hook used by the build pipeline to open a bundled sample pack. */
    public static final String EXTRA_SAMPLE = "sample";
    public static final String SAMPLE_PACK_ID = "sample_hello";

    private static final int REQ_PICK = 1001;

    private PackStore store;
    private TextView emptyText;
    private PackListAdapter adapter;
    private final List<Pack> packs = new ArrayList<Pack>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        store = new PackStore(this);
        emptyText = (TextView) findViewById(R.id.emptyText);
        ListView listView = (ListView) findViewById(R.id.packList);
        Button pick = (Button) findViewById(R.id.pickButton);
        adapter = new PackListAdapter(this, packs, store);
        listView.setAdapter(adapter);
        listView.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                openPack(packs.get(position));
            }
        });
        pick.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pickFile();
            }
        });
        handleIntent(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIntent(intent);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    private void refresh() {
        packs.clear();
        packs.addAll(store.loadAll());
        adapter.notifyDataSetChanged();
        emptyText.setVisibility(packs.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void pickFile() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{
                "application/zip", "application/octet-stream",
                "application/x-wastickers", "application/wastickers"});
        try {
            startActivityForResult(intent, REQ_PICK);
        } catch (ActivityNotFoundException e) {
            showDialog(getString(R.string.import_failed), getString(R.string.err_no_picker));
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_PICK && resultCode == RESULT_OK && data != null) {
            Uri uri = data.getData();
            if (uri != null) importUri(uri);
        }
    }

    private void handleIntent(Intent intent) {
        if (intent == null) return;
        if (intent.getBooleanExtra(EXTRA_SAMPLE, false)) {
            importSample();
            return;
        }
        String action = intent.getAction();
        Uri uri = null;
        if (Intent.ACTION_SEND.equals(action)) {
            uri = (Uri) intent.getParcelableExtra(Intent.EXTRA_STREAM);
        } else if (Intent.ACTION_VIEW.equals(action)) {
            uri = intent.getData();
        }
        if (uri != null) importUri(uri);
    }

    private void openPack(Pack pack) {
        Intent intent = new Intent(this, PackActivity.class);
        intent.putExtra(PackActivity.EXTRA_ID, pack.identifier);
        startActivity(intent);
    }

    private void importSample() {
        Pack existing = store.find(SAMPLE_PACK_ID);
        if (existing != null) {
            openPack(existing);
            return;
        }
        final ProgressDialog dialog = ProgressDialog.show(this, "", getString(R.string.importing), true, false);
        new Thread(new Runnable() {
            @Override
            public void run() {
                Importer.Result result;
                try {
                    InputStream in = getAssets().open("sample.wastickers");
                    result = Importer.importZip(MainActivity.this, in);
                } catch (Exception e) {
                    result = new Importer.Result();
                    result.error = getString(R.string.err_zip);
                }
                final Importer.Result finalResult = result;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        dialog.dismiss();
                        afterImport(finalResult);
                    }
                });
            }
        }).start();
    }

    private void importUri(final Uri uri) {
        final ProgressDialog dialog = ProgressDialog.show(this, "", getString(R.string.importing), true, false);
        new Thread(new Runnable() {
            @Override
            public void run() {
                Importer.Result result;
                InputStream in = null;
                try {
                    in = getContentResolver().openInputStream(uri);
                    result = Importer.importZip(MainActivity.this, in);
                } catch (Exception e) {
                    result = new Importer.Result();
                    result.error = getString(R.string.err_zip);
                }
                final Importer.Result finalResult = result;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        dialog.dismiss();
                        afterImport(finalResult);
                    }
                });
            }
        }).start();
    }

    private void afterImport(Importer.Result result) {
        refresh();
        if (result.error != null) {
            showDialog(getString(R.string.import_failed), result.error);
            return;
        }
        if (result.packs.isEmpty()) {
            showDialog(getString(R.string.import_failed), getString(R.string.err_no_packs));
            return;
        }
        final Pack first = result.packs.get(0);
        if (result.warnings.isEmpty()) {
            openPack(first);
            return;
        }
        StringBuilder text = new StringBuilder();
        int shown = 0;
        for (String warning : result.warnings) {
            text.append("- ").append(warning).append("\n");
            if (++shown >= 6) {
                text.append("...");
                break;
            }
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.import_warnings)
                .setMessage(text.toString().trim())
                .setPositiveButton(R.string.ok, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        openPack(first);
                    }
                })
                .show();
    }

    private void showDialog(String title, String message) {
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton(R.string.ok, null)
                .show();
    }
}
