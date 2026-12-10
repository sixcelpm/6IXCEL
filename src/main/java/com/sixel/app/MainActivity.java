package com.sixel.app;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.ContactsContract;
import android.speech.RecognizerIntent;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class MainActivity extends Activity {

    private static final int REQ_SPEECH = 1;
    private static final int REQ_PERM = 2;

    private EditText input;
    private TextView status;
    private String pending;
    private boolean permAsked = false;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        int p = dp(20);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(p, p * 2, p, p);

        TextView title = new TextView(this);
        title.setText("سیکسل");
        title.setTextSize(30);
        title.setGravity(Gravity.CENTER);
        root.addView(title);

        Button mic = new Button(this);
        mic.setText("🎤 فرمان صوتی");
        mic.setTextSize(20);
        mic.setOnClickListener(v -> listen());
        root.addView(mic, lp());

        input = new EditText(this);
        input.setHint("یا فرمان رو تایپ کن: به مهندس محمدی زنگ بزن");
        root.addView(input, lp());

        Button run = new Button(this);
        run.setText("اجرا");
        run.setOnClickListener(v -> handle(input.getText().toString()));
        root.addView(run, lp());

        status = new TextView(this);
        status.setTextSize(18);
        status.setText("آماده‌ام.");
        root.addView(status, lp());

        setContentView(root);
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    private LinearLayout.LayoutParams lp() {
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        l.topMargin = dp(16);
        return l;
    }

    private void listen() {
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fa-IR");
        i.putExtra(RecognizerIntent.EXTRA_PROMPT, "بگو: به ... زنگ بزن");
        try {
            startActivityForResult(i, REQ_SPEECH);
        } catch (Exception e) {
            status.setText("تشخیص گفتار روی گوشی پیدا نشد. اپ Google رو نصب/آپدیت کن یا فرمان رو تایپ کن.");
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_SPEECH && res == RESULT_OK && data != null) {
            ArrayList<String> r = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if (r != null && !r.isEmpty()) {
                input.setText(r.get(0));
                handle(r.get(0));
            }
        }
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        super.onRequestPermissionsResult(code, perms, results);
        if (pending != null) {
            String t = pending;
            pending = null;
            handle(t);
        }
    }

    private boolean has(String perm) {
        return checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED;
    }

    private String norm(String s) {
        return s.replace('ي', 'ی').replace('ك', 'ک').trim().replaceAll("\\s+", " ");
    }

    private String toArabic(String s) {
        return s.replace('ی', 'ي').replace('ک', 'ك');
    }

    private void handle(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            status.setText("فرمانی نشنیدم.");
            return;
        }
        if (!has(Manifest.permission.READ_CONTACTS) || !has(Manifest.permission.CALL_PHONE)) {
            if (!permAsked) {
                permAsked = true;
                pending = raw;
                requestPermissions(new String[]{
                        Manifest.permission.READ_CONTACTS,
                        Manifest.permission.CALL_PHONE}, REQ_PERM);
                return;
            }
        }
        if (!has(Manifest.permission.READ_CONTACTS)) {
            status.setText("دسترسی مخاطبین داده نشده. از تنظیمات گوشی بده.");
            return;
        }

        String t = norm(raw);
        String[] verbs = {"تماس بگیرید", "تماس بگیر", "زنگ بزنید", "زنگ بزن", "شماره بگیر"};
        boolean isCall = false;
        for (String v : verbs) {
            if (t.contains(v)) {
                isCall = true;
                t = t.replace(v, " ");
            }
        }
        if (!isCall) {
            status.setText("فعلاً فقط فرمان زنگ زدن رو بلدم. مثلاً: به مهندس محمدی زنگ بزن");
            return;
        }
        t = t.replace("لطفاً", " ").replace("لطفا", " ");
        t = t.trim().replaceAll("\\s+", " ");
        t = t.replaceAll("^(برو )?(به|با) ", "").replaceAll(" (رو|را)$", "").trim();

        if (t.isEmpty()) {
            status.setText("اسم رو نشنیدم.");
            return;
        }

        List<String[]> found = findContacts(t);
        if (found.isEmpty()) {
            status.setText("«" + t + "» توی مخاطبین پیدا نشد.");
        } else if (found.size() == 1) {
            call(found.get(0)[0], found.get(0)[1]);
        } else {
            String[] labels = new String[found.size()];
            for (int i = 0; i < found.size(); i++) {
                labels[i] = found.get(i)[0] + "  " + found.get(i)[1];
            }
            final List<String[]> list = found;
            new AlertDialog.Builder(this)
                    .setTitle("کدوم یکی؟")
                    .setItems(labels, (d, i) -> call(list.get(i)[0], list.get(i)[1]))
                    .show();
        }
    }

    private List<String[]> findContacts(String name) {
        Map<String, String[]> res = new LinkedHashMap<>();
        search(res, name);
        search(res, toArabic(name));
        if (res.isEmpty()) {
            for (String w : name.split(" ")) {
                if (w.length() < 3) continue;
                if (w.equals("مهندس") || w.equals("دکتر") || w.equals("آقای") || w.equals("خانم")) continue;
                search(res, w);
                search(res, toArabic(w));
            }
        }
        return new ArrayList<>(res.values());
    }

    private void search(Map<String, String[]> res, String q) {
        Cursor c = null;
        try {
            c = getContentResolver().query(
                    ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                    new String[]{
                            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                            ContactsContract.CommonDataKinds.Phone.NUMBER},
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " LIKE ?",
                    new String[]{"%" + q + "%"},
                    null);
            if (c != null) {
                while (c.moveToNext()) {
                    String n = c.getString(0);
                    String num = c.getString(1);
                    if (num != null) {
                        String key = num.replaceAll("[^0-9+]", "");
                        res.put(key, new String[]{n, num});
                    }
                }
            }
        } catch (Exception e) {
            status.setText("خطا در خوندن مخاطبین: " + e.getMessage());
        } finally {
            if (c != null) c.close();
        }
    }

    private void call(String name, String number) {
        status.setText("در حال تماس با " + name);
        String action = has(Manifest.permission.CALL_PHONE)
                ? Intent.ACTION_CALL : Intent.ACTION_DIAL;
        try {
            startActivity(new Intent(action, Uri.parse("tel:" + Uri.encode(number))));
        } catch (Exception e) {
            status.setText("تماس انجام نشد: " + e.getMessage());
        }
    }
          }
