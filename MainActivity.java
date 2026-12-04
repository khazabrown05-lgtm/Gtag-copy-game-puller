package com.gtaginfopuller;

import android.app.Activity;
import android.os.Bundle;
import android.content.Intent;
import android.net.Uri;
import android.database.Cursor;
import android.provider.OpenableColumns;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;

import java.io.*;
import java.util.*;
import java.util.regex.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

public class MainActivity extends Activity {
    private static final int PICK_APK = 42;
    private TextView status, results;
    private String lastReport = "No scan results yet.";

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        buildUi();
    }

    private int dp(int n) { return (int)(n * getResources().getDisplayMetrics().density); }

    private TextView label(String text, int size, int color) {
        TextView v = new TextView(this);
        v.setText(text); v.setTextSize(size); v.setTextColor(color);
        return v;
    }

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(20), dp(28), dp(20), dp(24));
        page.setBackgroundColor(0xFF101318);
        scroll.addView(page);

        TextView title = label("GTAG INFO PULLER", 25, 0xFF66F2A3);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        page.addView(title);

        TextView sub = label("Photon + PlayFab configuration scanner", 14, 0xFFB8C2CC);
        sub.setPadding(0, dp(6), 0, dp(22));
        page.addView(sub);

        Button choose = button("SELECT GAME APK");
        page.addView(choose);
        choose.setOnClickListener(v -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.setType("application/vnd.android.package-archive");
            i.addCategory(Intent.CATEGORY_OPENABLE);
            startActivityForResult(i, PICK_APK);
        });

        status = label("Choose an APK you own or are authorized to inspect.", 14, 0xFFE0E6ED);
        status.setPadding(0, dp(16), 0, dp(16));
        page.addView(status);

        TextView p = label("PHOTON", 18, 0xFF69B7FF);
        p.setTypeface(null, Typeface.BOLD);
        p.setPadding(0, dp(12), 0, dp(6));
        page.addView(p);

        TextView pf = label("PLAYFAB", 18, 0xFF66F2A3);
        pf.setTypeface(null, Typeface.BOLD);
        pf.setPadding(0, dp(14), 0, dp(6));
        page.addView(pf);

        results = label("No scan results yet.", 13, 0xFFE0E6ED);
        results.setTextIsSelectable(true);
        results.setPadding(dp(12), dp(12), dp(12), dp(12));
        results.setBackgroundColor(0xFF1B222B);
        page.addView(results);

        Button copy = button("COPY RESULTS");
        page.addView(copy);
        copy.setOnClickListener(v -> {
            ClipboardManager cm = (ClipboardManager)getSystemService(Context.CLIPBOARD_SERVICE);
            cm.setPrimaryClip(ClipData.newPlainText("GTAG scan results", lastReport));
            Toast.makeText(this, "Results copied", Toast.LENGTH_SHORT).show();
        });

        Button share = button("EXPORT / SHARE TXT");
        page.addView(share);
        share.setOnClickListener(v -> shareReport());

        TextView note = label("This tool reports public configuration identifiers only. It does not extract passwords, session tickets, private keys, or authentication tokens. Some APK values may be compiled, encrypted, or absent.", 12, 0xFF9AA7B5);
        note.setPadding(0, dp(18), 0, 0);
        page.addView(note);

        setContentView(scroll);
    }

    private Button button(String text) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextColor(0xFF101318);
        b.setTextSize(14);
        b.setAllCaps(false);
        b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFF66F2A3));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(52));
        lp.setMargins(0, dp(6), 0, dp(6));
        b.setLayoutParams(lp);
        return b;
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == PICK_APK && resultCode == RESULT_OK && data != null) {
            Uri uri = data.getData();
            status.setText("Scanning " + getName(uri) + " ...");
            new Thread(() -> {
                String report = scanApk(uri);
                runOnUiThread(() -> {
                    lastReport = report;
                    results.setText(report);
                    status.setText("Scan complete. Review the results below.");
                });
            }).start();
        }
    }

    private String getName(Uri uri) {
        String name = "selected APK";
        try (Cursor c = getContentResolver().query(uri, null, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                int ix = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (ix >= 0) name = c.getString(ix);
            }
        } catch (Exception ignored) {}
        return name;
    }

    private String scanApk(Uri uri) {
        Set<String> photonIds = new LinkedHashSet<>();
        Set<String> photonRegions = new LinkedHashSet<>();
        Set<String> playfabTitles = new LinkedHashSet<>();
        Set<String> playfabEndpoints = new LinkedHashSet<>();
        int inspected = 0;

        Pattern photon = Pattern.compile("(?i)(?:photon(?:app)?id|app[_-]?id)\\s*[=:\"' ]+\\s*([a-f0-9]{32})");
        Pattern title = Pattern.compile("(?i)(?:titleid|title[_-]?id)\\s*[=:\"' ]+\\s*([a-z0-9]{5,20})");
        Pattern region = Pattern.compile("(?i)(?:fixedregion|region)\\s*[=:\"' ]+\\s*([a-z]{2,12})");
        Pattern endpoint = Pattern.compile("(?i)(https?://[a-z0-9.-]*playfab[a-z0-9.-]*/[a-z0-9_./?=&-]*)");

        try (InputStream raw = getContentResolver().openInputStream(uri);
             ZipInputStream zis = new ZipInputStream(new BufferedInputStream(raw))) {
            ZipEntry entry;
            byte[] buffer = new byte[8192];
            while ((entry = zis.getNextEntry()) != null) {
                if (entry.isDirectory()) continue;
                String name = entry.getName().toLowerCase(Locale.US);
                if (!(name.endsWith(".json") || name.endsWith(".xml") ||
                      name.endsWith(".txt") || name.endsWith(".properties") ||
                      name.endsWith(".config") || name.endsWith(".bytes"))) continue;

                ByteArrayOutputStream out = new ByteArrayOutputStream();
                int total = 0, n;
                while ((n = zis.read(buffer)) > 0 && total < 2 * 1024 * 1024) {
                    out.write(buffer, 0, n); total += n;
                }
                String content = new String(out.toByteArray(), java.nio.charset.StandardCharsets.UTF_8);
                inspected++;
                collect(photon, content, photonIds);
                collect(title, content, playfabTitles);
                collect(region, content, photonRegions);
                collect(endpoint, content, playfabEndpoints);
            }
        } catch (Exception e) {
            return "Could not scan this file.\n" + e.getClass().getSimpleName() + ": " + e.getMessage()
                    + "\nMake sure it is a valid APK and try again.";
        }

        StringBuilder r = new StringBuilder();
        r.append("SCAN SUMMARY\nFiles inspected: ").append(inspected).append("\n\n");
        r.append("PHOTON\nApp IDs: ").append(show(photonIds)).append("\n");
        r.append("Regions: ").append(show(photonRegions)).append("\n\n");
        r.append("PLAYFAB\nTitle IDs: ").append(show(playfabTitles)).append("\n");
        r.append("API endpoints: ").append(show(playfabEndpoints)).append("\n\n");
        r.append("Note: No match does not prove the game does not use Photon or PlayFab. Values may be stored in binary/compiled assets or fetched remotely.");
        return r.toString();
    }

    private void collect(Pattern p, String text, Set<String> out) {
        Matcher m = p.matcher(text);
        while (m.find() && out.size() < 100) out.add(m.group(1));
    }

    private String show(Set<String> values) {
        if (values.isEmpty()) return "No public configuration match found";
        StringBuilder b = new StringBuilder();
        for (String s : values) {
            if (b.length() > 0) b.append(", ");
            b.append(s);
        }
        return b.toString();
    }

    private void shareReport() {
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("text/plain");
        send.putExtra(Intent.EXTRA_SUBJECT, "GTAG Info Puller scan");
        send.putExtra(Intent.EXTRA_TEXT, lastReport);
        startActivity(Intent.createChooser(send, "Export scan results"));
    }
}
