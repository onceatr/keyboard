package com.smartkeyboard.app;

import android.Manifest;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

/**
 * شاشة التفعيل والإعدادات: الثيم، حجم المفاتيح، صف الأرقام، الاهتزاز،
 * وضع يد واحدة، التعلّم المحلي، بريد ميوز (يكتبه المستخدم ويُحفظ محلياً)،
 * إذن الميكروفون للكتابة الصوتية، ومسح البيانات المتعلمة والحافظة.
 */
public class MainActivity extends AppCompatActivity {

    private LearningStore store;
    private SharedPreferences prefs;
    private LinearLayout layout;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        store = new LearningStore(this);
        prefs = store.prefs();

        ScrollView scroll = new ScrollView(this);
        layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        layout.setPadding(dp(20), dp(24), dp(20), dp(32));
        scroll.addView(layout);
        setContentView(scroll);

        addTitle("⌨️ الكيبورد الذكي");
        addText("الإصدار 1.1.1 — كل الميزات محلية ومجانية، دون إنترنت ودون مفاتيح.");

        Button btnEnable = addButton("1. تفعيل الكيبورد في الإعدادات");
        btnEnable.setOnClickListener(v ->
                startActivity(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)));

        Button btnPick = addButton("2. اختيار الكيبورد الذكي");
        btnPick.setOnClickListener(v -> {
            InputMethodManager imm =
                    (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            if (imm != null) imm.showInputMethodPicker();
        });

        EditText testBox = new EditText(this);
        testBox.setHint("جرّب الكتابة هنا…");
        testBox.setMinLines(2);
        layout.addView(testBox);

        // الثيم
        addSection("الثيم");
        LinearLayout themeRow = addRow();
        addChoice(themeRow, "داكن", "dark".equals(store.theme()),
                () -> saveTheme("dark"));
        addChoice(themeRow, "فاتح", "light".equals(store.theme()),
                () -> saveTheme("light"));
        addChoice(themeRow, "زمردي", "emerald".equals(store.theme()),
                () -> saveTheme("emerald"));
        addChoice(themeRow, "بنفسجي", "violet".equals(store.theme()),
                () -> saveTheme("violet"));

        // حجم المفاتيح
        addSection("حجم المفاتيح");
        LinearLayout sizeRow = addRow();
        addChoice(sizeRow, "صغير", store.keySize() == 0, () -> saveKeySize(0));
        addChoice(sizeRow, "متوسط", store.keySize() == 1, () -> saveKeySize(1));
        addChoice(sizeRow, "كبير", store.keySize() == 2, () -> saveKeySize(2));

        // مفاتيح تبديل
        addSection("خيارات الكتابة");
        addSwitch("صف أرقام دائم", store.numberRow(),
                (v, checked) -> prefs.edit()
                        .putBoolean(LearningStore.KEY_NUMBER_ROW, checked).apply());
        addSwitch("اهتزاز عند الضغط", store.vibration(),
                (v, checked) -> prefs.edit()
                        .putBoolean(LearningStore.KEY_VIBRATION, checked).apply());
        addSwitch("التعلّم المحلي واقتراح الكلمات", store.learningEnabled(),
                (v, checked) -> prefs.edit()
                        .putBoolean(LearningStore.KEY_LEARNING, checked).apply());

        addSection("المظهر والحركة");
        addSwitch("مظهر زجاجي", store.glassEnabled(),
                (v, checked) -> prefs.edit()
                        .putBoolean(LearningStore.KEY_GLASS, checked).apply());
        addSwitch("أنيميشن خفيف", store.animationEnabled(),
                (v, checked) -> prefs.edit()
                        .putBoolean(LearningStore.KEY_ANIMATION, checked).apply());
        addText("يسري التغيير عند ظهور الكيبورد التالي.");

        Button btnOneHand = addButton(oneHandLabel());
        btnOneHand.setOnClickListener(v -> {
            int next = (store.oneHand() + 1) % 3;
            prefs.edit().putInt(LearningStore.KEY_ONE_HAND, next).apply();
            btnOneHand.setText(oneHandLabel());
        });

        // اسأل ميوز بالبريد
        addSection("اسأل ميوز بالبريد");
        addText("زر «✨ اسأل ميوز» يشارك النص عبر التطبيقات، والضغط المطوّل عليه "
                + "يرسله بالبريد إلى العنوان التالي. اكتبه بنفسك؛ يُحفظ على جهازك فقط "
                + "ولا يوجد أي عنوان مدمج في التطبيق.");
        EditText emailBox = new EditText(this);
        emailBox.setHint("بريد ميوز الخاص بك");
        emailBox.setText(store.museEmail());
        emailBox.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        layout.addView(emailBox);
        Button btnSaveEmail = addButton("حفظ البريد");
        btnSaveEmail.setOnClickListener(v -> {
            String email = emailBox.getText().toString().trim();
            if (!email.isEmpty() && !email.contains("@")) {
                Toast.makeText(this, "هذا لا يبدو بريداً صحيحاً", Toast.LENGTH_SHORT).show();
                return;
            }
            prefs.edit().putString(LearningStore.KEY_MUSE_EMAIL, email).apply();
            Toast.makeText(this,
                    email.isEmpty() ? "تم مسح البريد" : "تم حفظ البريد على جهازك",
                    Toast.LENGTH_SHORT).show();
        });

        // الكتابة الصوتية
        addSection("الكتابة الصوتية");
        Button btnMic = addButton(micLabel());
        btnMic.setOnClickListener(v -> {
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                    == PackageManager.PERMISSION_GRANTED) {
                Toast.makeText(this, "إذن الميكروفون ممنوح ✓", Toast.LENGTH_SHORT).show();
            } else {
                requestPermissions(
                        new String[]{Manifest.permission.RECORD_AUDIO}, 201);
            }
        });

        // البيانات
        addSection("البيانات المحلية");
        Button btnClearLearned = addButton("مسح الكلمات والعبارات المتعلمة");
        btnClearLearned.setOnClickListener(v -> {
            store.clearLearned();
            Toast.makeText(this, "تم مسح البيانات المتعلمة", Toast.LENGTH_SHORT).show();
        });
        Button btnClearClip = addButton("مسح سجل الحافظة والمثبتات");
        btnClearClip.setOnClickListener(v -> {
            store.clearClipboard();
            Toast.makeText(this, "تم مسح الحافظة", Toast.LENGTH_SHORT).show();
        });

        addSection("تلميحات سريعة");
        addText("• ضغط مطوّل على حرف = بدائله (ا ← أ إ آ)\n"
                + "• سحب الحذف لليسار = حذف كلمة، وضغطه مطوّلاً = حذف مستمر\n"
                + "• مسح على المسافة = تحريك المؤشر\n"
                + "• مسافتان = نقطة ومسافة\n"
                + "• اختصارات: اكتب «سلامم» أو «شكراا» ثم مسافة\n"
                + "• الحافظة: ضغط مطوّل على عنصر لتثبيته 📌\n"
                + "• حقول كلمات السر تعمل بوضع خاص: لا تعلّم ولا اقتراحات");
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions,
                                           int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == 201) {
            boolean granted = grantResults.length > 0
                    && grantResults[0] == PackageManager.PERMISSION_GRANTED;
            Toast.makeText(this,
                    granted ? "تم منح إذن الميكروفون ✓" : "لم يُمنح إذن الميكروفون",
                    Toast.LENGTH_SHORT).show();
            recreate();
        }
    }

    private void saveTheme(String theme) {
        prefs.edit().putString(LearningStore.KEY_THEME, theme).apply();
        recreate();
    }

    private void saveKeySize(int size) {
        prefs.edit().putInt(LearningStore.KEY_KEY_SIZE, size).apply();
        recreate();
    }

    private String oneHandLabel() {
        switch (store.oneHand()) {
            case 1: return "وضع يد واحدة: يمين (اضغط للتبديل)";
            case 2: return "وضع يد واحدة: يسار (اضغط للتبديل)";
            default: return "وضع يد واحدة: إيقاف (اضغط للتبديل)";
        }
    }

    private String micLabel() {
        return checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED
                ? "إذن الميكروفون: ممنوح ✓"
                : "منح إذن الميكروفون للكتابة الصوتية";
    }

    // ------------------------------------------------------------- عناصر الواجهة

    private void addTitle(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(24);
        tv.setPadding(0, 0, 0, dp(8));
        layout.addView(tv);
    }

    private void addSection(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(17);
        tv.setPadding(0, dp(20), 0, dp(8));
        layout.addView(tv);
    }

    private void addText(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(14);
        tv.setPadding(0, 0, 0, dp(8));
        layout.addView(tv);
    }

    private Button addButton(String text) {
        Button b = new Button(this);
        b.setText(text);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        params.setMargins(0, dp(4), 0, dp(4));
        b.setLayoutParams(params);
        layout.addView(b);
        return b;
    }

    private LinearLayout addRow() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        layout.addView(row);
        return row;
    }

    private void addChoice(LinearLayout row, String label, boolean selected, Runnable action) {
        Button b = new Button(this);
        b.setText(selected ? "✓ " + label : label);
        LinearLayout.LayoutParams params =
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        params.setMargins(dp(3), dp(3), dp(3), dp(3));
        b.setLayoutParams(params);
        b.setOnClickListener(v -> action.run());
        row.addView(b);
    }

    private void addSwitch(String label, boolean checked,
                           android.widget.CompoundButton.OnCheckedChangeListener listener) {
        Switch sw = new Switch(this);
        sw.setText(label);
        sw.setChecked(checked);
        sw.setTextSize(15);
        sw.setPadding(0, dp(6), 0, dp(6));
        sw.setOnCheckedChangeListener(listener);
        layout.addView(sw);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
