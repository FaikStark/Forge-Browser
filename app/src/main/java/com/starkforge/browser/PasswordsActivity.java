package com.starkforge.browser;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.KeyguardManager;
import android.content.ClipData;
import android.content.ClipDescription;
import android.content.ClipboardManager;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PersistableBundle;
import android.view.WindowManager;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;

public class PasswordsActivity extends Activity {
    private static final int UNLOCK = 1, IMPORT = 2, EXPORT = 3;
    private ListView listView;
    private boolean unlocked, picking;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.BG);
        root.setFitsSystemWindows(true);
        TextView title = new TextView(this);
        title.setText("Şifreler");
        title.setTextSize(24);
        title.setTextColor(Ui.TEXT);
        title.setPadding(Ui.dp(this, 20), Ui.dp(this, 16), 0, Ui.dp(this, 8));
        root.addView(title);
        LinearLayout bar = new LinearLayout(this);
        bar.addView(button("Ekle", () -> edit(-1)), new LinearLayout.LayoutParams(0, -2, 1));
        bar.addView(button("İçe aktar", this::pickImport), new LinearLayout.LayoutParams(0, -2, 1));
        bar.addView(button("Dışa aktar", this::confirmExport), new LinearLayout.LayoutParams(0, -2, 1));
        root.addView(bar);
        listView = new ListView(this);
        root.addView(listView, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);

        KeyguardManager km = getSystemService(KeyguardManager.class);
        if (km.isDeviceSecure()) {
            @SuppressWarnings("deprecation")
            Intent i = km.createConfirmDeviceCredentialIntent("Forge şifre kasası", "Kimliğini doğrula");
            startActivityForResult(i, UNLOCK);
        } else {
            unlocked = true;
            Ui.toast(this, "Telefonda ekran kilidi yok; kasayı korumak için bir kilit kur");
            refresh();
        }
    }

    @Override protected void onStop() {
        super.onStop();
        if (unlocked && !picking && getSystemService(KeyguardManager.class).isDeviceSecure()) finish();
    }

    private Button button(String text, Runnable r) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setOnClickListener(v -> { if (unlocked) r.run(); });
        return b;
    }

    private JSONArray data() {
        try { return Vault.load(this); }
        catch (Exception e) { Ui.toast(this, "Kasa okunamadı"); return null; }
    }

    private void refresh() {
        JSONArray a = data();
        if (a == null) return;
        List<String> rows = new ArrayList<>();
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            rows.add(Vault.host(o.optString("url")) + "\n" + o.optString("user"));
        }
        listView.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, rows));
        listView.setOnItemClickListener((p, v, pos, id) -> new AlertDialog.Builder(this)
                .setItems(new String[]{"Kullanıcı adını kopyala", "Şifreyi kopyala", "Düzenle", "Sil"}, (d, w) -> {
                    JSONObject o = a.optJSONObject(pos);
                    if (w == 0) copy(o.optString("user"));
                    else if (w == 1) copy(o.optString("pass"));
                    else if (w == 2) edit(pos);
                    else { a.remove(pos); store(a); }
                }).show());
    }

    private void store(JSONArray a) {
        try { Vault.save(this, a); }
        catch (Exception e) { Ui.toast(this, "Kaydedilemedi"); }
        refresh();
    }

    private void copy(String s) {
        ClipData clip = ClipData.newPlainText("Forge", s);
        if (Build.VERSION.SDK_INT >= 24) {
            PersistableBundle x = new PersistableBundle();
            x.putBoolean("android.content.extra.IS_SENSITIVE", true);
            ClipDescription d = clip.getDescription();
            d.setExtras(x);
        }
        getSystemService(ClipboardManager.class).setPrimaryClip(clip);
        Ui.toast(this, "Kopyalandı");
    }

    private String generate() {
        String abc = "abcdefghijkmnpqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ23456789!@#$%*-_";
        SecureRandom r = new SecureRandom();
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < 18; i++) s.append(abc.charAt(r.nextInt(abc.length())));
        return s.toString();
    }

    private void edit(int pos) {
        JSONArray a = data();
        if (a == null) return;
        JSONObject o = pos < 0 ? null : a.optJSONObject(pos);
        String[] values = o == null ? new String[]{"", "", generate()}
                : new String[]{o.optString("url"), o.optString("user"), o.optString("pass")};
        Ui.ask(this, pos < 0 ? "Yeni şifre" : "Düzenle", new String[]{"Site", "Kullanıcı adı", "Şifre"}, values, v -> {
            if (v[0].isEmpty() || v[2].isEmpty()) return;
            try {
                if (pos >= 0) a.remove(pos);
                Vault.put(a, v[0], v[1], v[2]);
                store(a);
            } catch (Exception e) { Ui.toast(this, "Kaydedilemedi"); }
        });
    }

    private void pickImport() {
        new AlertDialog.Builder(this).setTitle("Şifreleri içe aktar")
                .setMessage("Chrome: Ayarlar > Google Şifre Yöneticisi > Ayarlar > Şifreleri dışa aktar.\n"
                        + "Edge, Brave ve Firefox'ta da benzer şekilde CSV alınır. İndirdiğin dosyayı seç, sonra o dosyayı sil.")
                .setNegativeButton("Vazgeç", null)
                .setPositiveButton("Dosya seç", (d, w) -> {
                    picking = true;
                    Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
                    startActivityForResult(i, IMPORT);
                }).show();
    }

    private void confirmExport() {
        new AlertDialog.Builder(this).setTitle("Dışa aktar")
                .setMessage("CSV dosyasında şifreler açık yazılır. Kimseyle paylaşma, işin bitince sil.")
                .setNegativeButton("Vazgeç", null)
                .setPositiveButton("Devam", (d, w) -> {
                    picking = true;
                    Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                            .setType("text/csv").putExtra(Intent.EXTRA_TITLE, "forge-sifreler.csv");
                    startActivityForResult(i, EXPORT);
                }).show();
    }

    @Override protected void onActivityResult(int req, int res, Intent d) {
        picking = false;
        if (req == UNLOCK) {
            if (res == RESULT_OK) { unlocked = true; refresh(); } else finish();
            return;
        }
        if (res != RESULT_OK || d == null || d.getData() == null) return;
        Uri uri = d.getData();
        try {
            if (req == IMPORT) {
                try (InputStream in = getContentResolver().openInputStream(uri)) {
                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    byte[] buf = new byte[8192];
                    for (int n; (n = in.read(buf)) > 0; ) {
                        out.write(buf, 0, n);
                        if (out.size() > 5_000_000) throw new IllegalStateException();
                    }
                    int count = Vault.importCsv(this, new String(out.toByteArray(), StandardCharsets.UTF_8));
                    Ui.toast(this, count < 0 ? "Bu dosya şifre CSV'si değil" : count + " şifre aktarıldı");
                }
            } else {
                JSONArray a = Vault.load(this);
                StringBuilder s = new StringBuilder("url,username,password\r\n");
                for (int i = 0; i < a.length(); i++) {
                    JSONObject o = a.getJSONObject(i);
                    s.append(Csv.cell(o.getString("url"))).append(',').append(Csv.cell(o.getString("user")))
                            .append(',').append(Csv.cell(o.getString("pass"))).append("\r\n");
                }
                try (OutputStream out = getContentResolver().openOutputStream(uri)) {
                    out.write(s.toString().getBytes(StandardCharsets.UTF_8));
                }
                Ui.toast(this, "Dışa aktarıldı");
            }
        } catch (Exception e) { Ui.toast(this, "İşlem başarısız"); }
        refresh();
    }
}
