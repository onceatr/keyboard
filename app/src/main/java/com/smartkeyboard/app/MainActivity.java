package com.smartkeyboard.app;

import android.Manifest;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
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

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * إعدادات الكيبورد الذكي منظمة بأقسام: التفعيل، المظهر والستايلات،
 * الكتابة والذكاء، الأدوات، الربط والسحابة، الخصوصية والبيانات، حول.
 *
 * الخصوصية خط أحمر: لا إعلانات ولا تتبع ولا تحليلات ولا خوادم وسيطة،
 * ولا يُرسل أي نص لأي جهة إلا بضغطة صريحة (اسأل ميوز) أو نسخة مشفرة
 * إلى Drive حساب المستخدم نفسه بموافقته. البيانات لا تُباع أبداً.
 */
public class MainActivity extends AppCompatActivity {

    private static final int REQ_DRIVE_AUTH = 301;
    private static final int REQ_EXPORT = 302;
    private static final int REQ_IMPORT = 303;
    private static final int REQ_PHOTO = 304;
    private static final int REQ_MIC = 201;

    private LearningStore store;
    private SharedPreferences prefs;
    private LinearLayout layout;
    private DriveBackup drive;
    private EditText drivePassword;
    private TextView driveStatus;
    private String pendingDriveAction = null;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        store = new LearningStore(this);
        prefs = store.prefs();
        drive = new DriveBackup();

        ScrollView scroll = new ScrollView(this);
        layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        layout.setPadding(dp(20), dp(24), dp(20), dp(32));
        scroll.addView(layout);
        setContentView(scroll);

        addTitle("⌨️ الكيبورد الذكي");
        addText("الإصدار 1.2.0 — عربي أولاً، ذكاء محلي، وبياناتك لك وحدك: "
                + "لا إعلانات، لا تتبع، ولا بيع بيانات أبداً.");

        sectionActivation();
        sectionAppearance();
        sectionWriting();
        sectionTools();
        sectionCloud();
        sectionPrivacy();
        sectionAbout();
    }

    // --------------------------------------------------------------- التفعيل

    private void sectionActivation() {
        addSection("✅ التفعيل");
        Button btnEnable = addButton("1. تفعيل الكيبورد في إعدادات النظام");
        btnEnable.setOnClickListener(v ->
                startActivity(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)));
        Button btnPick = addButton("2. اختيار الكيبورد الذكي ككيبورد حالي");
        btnPick.setOnClickListener(v -> {
            InputMethodManager imm =
                    (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            if (imm != null) imm.showInputMethodPicker();
        });
        EditText testBox = new EditText(this);
        testBox.setHint("جرّب الكتابة هنا… جرّب السحب Glide وفليك الأرقام");
        testBox.setMinLines(2);
        layout.addView(testBox);
    }

    // ----------------------------------------------------- المظهر والستايلات

    private void sectionAppearance() {
        addSection("🎨 المظهر والستايلات");
        addText("ستايلات مختبر التصاميم الأربعة + الثيمات السابقة. يسري عند ظهور الكيبورد التالي.");
        LinearLayout row1 = addRow();
        addChoice(row1, "زجاجي نيون", "neon".equals(store.theme()), () -> saveTheme("neon"));
        addChoice(row1, "بسيط فاتح", "simple".equals(store.theme()), () -> saveTheme("simple"));
        LinearLayout row2 = addRow();
        addChoice(row2, "نيومورفيك", "neumorph".equals(store.theme()), () -> saveTheme("neumorph"));
        addChoice(row2, "عربي ذهبي", "gold".equals(store.theme()), () -> saveTheme("gold"));
        LinearLayout row3 = addRow();
        addChoice(row3, "داكن", "dark".equals(store.theme()), () -> saveTheme("dark"));
        addChoice(row3, "فاتح", "light".equals(store.theme()), () -> saveTheme("light"));
        addChoice(row3, "زمردي", "emerald".equals(store.theme()), () -> saveTheme("emerald"));
        addChoice(row3, "بنفسجي", "violet".equals(store.theme()), () -> saveTheme("violet"));

        Button btnPhoto = addButton(store.photoThemePath().isEmpty()
                ? "🖼 ثيم من صورة من جهازك"
                : "🖼 تغيير صورة الثيم (اضغط مطوّلاً للإزالة)");
        btnPhoto.setOnClickListener(v -> {
            Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            pick.setType("image/*");
            pick.addCategory(Intent.CATEGORY_OPENABLE);
            startActivityForResult(pick, REQ_PHOTO);
        });
        btnPhoto.setOnLongClickListener(v -> {
            prefs.edit().remove(LearningStore.KEY_PHOTO_THEME).apply();
            Toast.makeText(this, "أُزيلت صورة الثيم", Toast.LENGTH_SHORT).show();
            recreate();
            return true;
        });
        addText("الصورة تُنسخ داخل التطبيق فقط ولا تغادر جهازك.");

        addSection("حجم المفاتيح");
        LinearLayout sizeRow = addRow();
        addChoice(sizeRow, "صغير", store.keySize() == 0, () -> saveKeySize(0));
        addChoice(sizeRow, "متوسط", store.keySize() == 1, () -> saveKeySize(1));
        addChoice(sizeRow, "كبير", store.keySize() == 2, () -> saveKeySize(2));

        addSwitch("مظهر زجاجي", "مفاتيح شبه شفافة بلمعة وحدّ فاتح",
                store.glassEnabled(),
                (v, c) -> prefs.edit().putBoolean(LearningStore.KEY_GLASS, c).apply());
        addSwitch("أنيميشن خفيف", "انكماش المفتاح وانتقالات ناعمة دون إبطاء الكتابة",
                store.animationEnabled(),
                (v, c) -> prefs.edit().putBoolean(LearningStore.KEY_ANIMATION, c).apply());
        addSwitch("اهتزاز عند الضغط", "اهتزاز خفيف يؤكد كل ضغطة",
                store.vibration(),
                (v, c) -> prefs.edit().putBoolean(LearningStore.KEY_VIBRATION, c).apply());

        Button btnOneHand = addButton(oneHandLabel());
        btnOneHand.setOnClickListener(v -> {
            int next = (store.oneHand() + 1) % 3;
            prefs.edit().putInt(LearningStore.KEY_ONE_HAND, next).apply();
            btnOneHand.setText(oneHandLabel());
        });
    }

    // ------------------------------------------------------- الكتابة والذكاء

    private void sectionWriting() {
        addSection("✍️ الكتابة والذكاء المحلي");
        addSwitch("صف أرقام دائم", "صف 1-0 فوق الحروف دائماً",
                store.numberRow(),
                (v, c) -> prefs.edit().putBoolean(LearningStore.KEY_NUMBER_ROW, c).apply());
        addSwitch("التعلّم المحلي واقتراح الكلمات",
                "يتعلم كلماتك على جهازك فقط؛ لا يتعلم بريداً أو روابط أو أرقاماً حساسة",
                store.learningEnabled(),
                (v, c) -> prefs.edit().putBoolean(LearningStore.KEY_LEARNING, c).apply());
        addSwitch("تصحيح تلقائي عند المسافة",
                "يصلح الهمزات والتاء المربوطة والأخطاء القريبة، مع زر تراجع فوري",
                store.autocorrectEnabled(),
                (v, c) -> prefs.edit().putBoolean(LearningStore.KEY_AUTOCORRECT, c).apply());
        addSwitch("كتابة بالسحب Glide",
                "اسحب إصبعك عبر الحروف دون رفع لتكوين الكلمة",
                store.glideEnabled(),
                (v, c) -> prefs.edit().putBoolean(LearningStore.KEY_GLIDE, c).apply());
        addSwitch("Flick لأسفل للأرقام",
                "اسحب حرف الصف العلوي لأسفل لكتابة رقمه (ض=1 … ح=0)",
                store.flickEnabled(),
                (v, c) -> prefs.edit().putBoolean(LearningStore.KEY_FLICK, c).apply());
        addSwitch("تحويل فرانكو",
                "salam و7abibi تتحول لعربية عند المسافة في الوضع الإنجليزي",
                store.francoEnabled(),
                (v, c) -> prefs.edit().putBoolean(LearningStore.KEY_FRANCO, c).apply());

        addText("اتجاه الصفوف العربية:");
        LinearLayout layoutRow = addRow();
        addChoice(layoutRow, "قياسي 101 (ض يساراً، الحذف يميناً)",
                !"mirrored".equals(store.arabicLayout()), () -> {
                    prefs.edit().putString(LearningStore.KEY_ARABIC_LAYOUT,
                            "standard101").apply();
                    recreate();
                });
        addChoice(layoutRow, "معكوس (ض يميناً، الحذف يساراً)",
                "mirrored".equals(store.arabicLayout()), () -> {
                    prefs.edit().putString(LearningStore.KEY_ARABIC_LAYOUT,
                            "mirrored").apply();
                    recreate();
                });

        addText("اللهجة في الاقتراحات:");
        LinearLayout dialectRow1 = addRow();
        LinearLayout dialectRow2 = addRow();
        String[] dialects = ArabicTools.DIALECTS;
        for (int i = 0; i < dialects.length; i++) {
            final String dialect = dialects[i];
            addChoice(i < 3 ? dialectRow1 : dialectRow2, dialect,
                    dialect.equals(store.dialect()), () -> {
                        prefs.edit().putString(LearningStore.KEY_DIALECT, dialect).apply();
                        recreate();
                    });
        }

        Button btnMic = addButton(micLabel());
        btnMic.setOnClickListener(v -> {
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                    == PackageManager.PERMISSION_GRANTED) {
                Toast.makeText(this, "إذن الميكروفون ممنوح ✓", Toast.LENGTH_SHORT).show();
            } else {
                requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_MIC);
            }
        });
        addText("الميكروفون يُطلب عند الاستخدام فقط، والصوت تعالجه خدمة جهازك.");
    }

    // ---------------------------------------------------------------- الأدوات

    private void sectionTools() {
        addSection("🧰 الأدوات والقوالب الخاصة");
        addText("من زر «🧰 أدوات» داخل الكيبورد: ترجمة محلية، حاسبة، لوحة تحرير ومؤشر، "
                + "تشكيل، بحث إيموجي بالعربي، وتبديل اللهجة والستايل.");

        EditText templateTitle = new EditText(this);
        templateTitle.setHint("عنوان قالبك الخاص (مثال: رد المتجر)");
        layout.addView(templateTitle);
        EditText templateText = new EditText(this);
        templateText.setHint("نص القالب الكامل");
        layout.addView(templateText);
        Button btnAddTemplate = addButton("➕ إضافة قالب خاص");
        btnAddTemplate.setOnClickListener(v -> {
            String title = templateTitle.getText().toString().trim();
            String text = templateText.getText().toString().trim();
            if (title.isEmpty() || text.isEmpty()) {
                Toast.makeText(this, "اكتب العنوان والنص أولاً", Toast.LENGTH_SHORT).show();
                return;
            }
            store.addCustomTemplate(title, text);
            templateTitle.setText("");
            templateText.setText("");
            Toast.makeText(this, "أُضيف قالبك ⭐ يظهر في «📋 قوالب»", Toast.LENGTH_SHORT).show();
        });

        EditText shortcutKey = new EditText(this);
        shortcutKey.setHint("مفتاح اختصار (كلمة واحدة، مثال: عنوانيي)");
        layout.addView(shortcutKey);
        EditText shortcutText = new EditText(this);
        shortcutText.setHint("النص الذي يحل محله عند المسافة");
        layout.addView(shortcutText);
        Button btnAddShortcut = addButton("➕ إضافة اختصار خاص");
        btnAddShortcut.setOnClickListener(v -> {
            String key = shortcutKey.getText().toString().trim();
            String text = shortcutText.getText().toString().trim();
            if (key.isEmpty() || key.contains(" ") || text.isEmpty()) {
                Toast.makeText(this, "المفتاح كلمة واحدة والنص مطلوب",
                        Toast.LENGTH_SHORT).show();
                return;
            }
            store.addCustomShortcut(key, text);
            shortcutKey.setText("");
            shortcutText.setText("");
            Toast.makeText(this, "أُضيف اختصارك ⭐", Toast.LENGTH_SHORT).show();
        });

        addSection("🌍 الترجمة المحلية");
        addText("من «🧰 أدوات» داخل الكيبورد: ترجمة ML Kit تتم على هاتفك "
                + "ولا يخرج النص لأي خادم. نموذج كل لغة (~30MB) يُنزَّل مرة واحدة "
                + "من Google بموافقتك الصريحة عند أول استخدام، ثم يعمل دون إنترنت. "
                + "اللغات: العربية، الإنجليزية، الأردية، الهندية، الفرنسية، "
                + "الإسبانية، التركية، مع كشف لغة المصدر تلقائياً. "
                + "لا ترجمة تلقائية، ولا عمل في حقول كلمات السر.");
        Button btnDeleteModels = addButton("🗑 حذف نماذج الترجمة المنزلة");
        btnDeleteModels.setOnClickListener(v -> {
            com.google.mlkit.common.model.RemoteModelManager manager =
                    com.google.mlkit.common.model.RemoteModelManager.getInstance();
            manager.getDownloadedModels(
                            com.google.mlkit.nl.translate.TranslateRemoteModel.class)
                    .addOnSuccessListener(models -> {
                        if (models.isEmpty()) {
                            Toast.makeText(this, "لا نماذج منزلة",
                                    Toast.LENGTH_SHORT).show();
                            return;
                        }
                        for (com.google.mlkit.nl.translate.TranslateRemoteModel m : models) {
                            manager.deleteDownloadedModel(m);
                        }
                        Toast.makeText(this, "حُذفت نماذج الترجمة من الجهاز",
                                Toast.LENGTH_LONG).show();
                    })
                    .addOnFailureListener(e -> Toast.makeText(this,
                            "تعذّر حذف النماذج", Toast.LENGTH_SHORT).show());
        });

        addSection("✨ اسأل ميوز");
        addText("زر «✨ اسأل ميوز» يشارك النص بضغطتك الصريحة فقط عبر تطبيقاتك، "
                + "والضغط المطوّل يرسله بالبريد إلى العنوان التالي. اكتبه بنفسك؛ "
                + "يُحفظ على جهازك فقط ولا يوجد أي عنوان مدمج في التطبيق.");
        EditText emailBox = new EditText(this);
        emailBox.setHint("بريد ميوز الخاص بك");
        emailBox.setText(store.museEmail());
        emailBox.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        layout.addView(emailBox);
        Button btnSaveEmail = addButton("حفظ البريد على جهازي");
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
    }

    // --------------------------------------------------------- الربط والسحابة

    private void sectionCloud() {
        addSection("☁️ الربط والسحابة — Google Drive");
        addText("اختياري ومطفأ افتراضياً. النسخة تُشفّر على جهازك بكلمة مرورك "
                + "(AES-256-GCM) ثم تُرفع إلى مجلد التطبيق الخاص المخفي في Drive "
                + "حسابك فقط — التطبيق لا يرى أي ملف آخر في Drive، ولا خوادم وسيطة. "
                + "تشمل الإعدادات والكلمات المتعلمة وقوالبك واختصاراتك فقط: "
                + "لا حافظة، لا نصوص مكتوبة، لا كلمات سر. كلمة المرور لا تُحفظ ولا تُرسل؛ "
                + "إن نسيتها لا يمكن فك النسخة.");
        addSwitch("تفعيل النسخ السحابي", "بدون تفعيله لا يتصل التطبيق بالإنترنت أبداً",
                store.driveEnabled(),
                (v, c) -> prefs.edit().putBoolean(LearningStore.KEY_DRIVE_ENABLED, c).apply());

        drivePassword = new EditText(this);
        drivePassword.setHint("كلمة مرور النسخة (8 أحرف فأكثر) — لا تُحفظ");
        drivePassword.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        layout.addView(drivePassword);

        driveStatus = addTextView("الحالة: غير مرتبط بعد");
        Button btnUpload = addButton("⬆️ رفع نسخة مشفرة إلى Drive");
        btnUpload.setOnClickListener(v -> startDriveAction("upload"));
        Button btnRestore = addButton("⬇️ استعادة النسخة من Drive");
        btnRestore.setOnClickListener(v -> startDriveAction("restore"));
        Button btnDeleteCloud = addButton("🗑 حذف النسخة السحابية من Drive");
        btnDeleteCloud.setOnClickListener(v -> startDriveAction("delete"));

        addText("تصدير/استيراد ملف محلي (مشفر بنفس كلمة المرور أعلاه):");
        Button btnExport = addButton("💾 تصدير ملف نسخة إلى جهازي");
        btnExport.setOnClickListener(v -> {
            if (!validPassword()) return;
            Intent create = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            create.setType("application/json");
            create.putExtra(Intent.EXTRA_TITLE, "smart-keyboard-backup.json");
            create.addCategory(Intent.CATEGORY_OPENABLE);
            startActivityForResult(create, REQ_EXPORT);
        });
        Button btnImport = addButton("📂 استيراد ملف نسخة من جهازي");
        btnImport.setOnClickListener(v -> {
            if (!validPassword()) return;
            Intent open = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            open.setType("*/*");
            open.addCategory(Intent.CATEGORY_OPENABLE);
            startActivityForResult(open, REQ_IMPORT);
        });
    }

    private boolean validPassword() {
        if (drivePassword.getText().toString().length() < 8) {
            Toast.makeText(this, "كلمة مرور النسخة 8 أحرف فأكثر",
                    Toast.LENGTH_LONG).show();
            return false;
        }
        return true;
    }

    private char[] passwordChars() {
        char[] chars = new char[drivePassword.getText().length()];
        drivePassword.getText().getChars(0, chars.length, chars, 0);
        return chars;
    }

    private void startDriveAction(String action) {
        if (!store.driveEnabled()) {
            Toast.makeText(this, "فعّل «النسخ السحابي» أولاً من المفتاح أعلاه",
                    Toast.LENGTH_LONG).show();
            return;
        }
        if (!"delete".equals(action) && !validPassword()) return;
        pendingDriveAction = action;
        if (drive.isAuthorized()) {
            runDriveAction(action);
        } else {
            driveStatus.setText("الحالة: جارٍ ربط حساب Google…");
            drive.authorize(this, REQ_DRIVE_AUTH, new DriveBackup.Callback() {
                @Override
                public void onSuccess(String result) {
                    driveStatus.setText("الحالة: مرتبط بحساب Google ✓");
                    if (pendingDriveAction != null) runDriveAction(pendingDriveAction);
                }

                @Override
                public void onError(String message) {
                    driveStatus.setText("الحالة: " + message);
                }
            });
        }
    }

    private void runDriveAction(String action) {
        pendingDriveAction = null;
        if ("upload".equals(action)) {
            driveStatus.setText("الحالة: جارٍ التشفير والرفع…");
            new Thread(() -> {
                char[] password = passwordChars();
                try {
                    String plain = store.exportData().toString();
                    String encrypted = BackupCrypto.encrypt(plain, password);
                    runOnUiThread(() -> drive.upload(encrypted, statusCallback()));
                } catch (Exception e) {
                    runOnUiThread(() -> driveStatus.setText("الحالة: تعذّر التشفير"));
                } finally {
                    Arrays.fill(password, '\0');
                }
            }).start();
        } else if ("restore".equals(action)) {
            driveStatus.setText("الحالة: جارٍ تنزيل النسخة وفك تشفيرها…");
            drive.download(new DriveBackup.Callback() {
                @Override
                public void onSuccess(String encrypted) {
                    new Thread(() -> {
                        char[] password = passwordChars();
                        try {
                            String plain = BackupCrypto.decrypt(encrypted, password);
                            store.importData(new JSONObject(plain));
                            runOnUiThread(() -> {
                                driveStatus.setText("الحالة: استُعيدت النسخة ✓");
                                Toast.makeText(MainActivity.this,
                                        "تمت الاستعادة — أعد فتح الكيبورد",
                                        Toast.LENGTH_LONG).show();
                                recreate();
                            });
                        } catch (Exception e) {
                            runOnUiThread(() -> driveStatus.setText(
                                    "الحالة: كلمة المرور خاطئة أو النسخة تالفة"));
                        } finally {
                            Arrays.fill(password, '\0');
                        }
                    }).start();
                }

                @Override
                public void onError(String message) {
                    driveStatus.setText("الحالة: " + message);
                }
            });
        } else if ("delete".equals(action)) {
            driveStatus.setText("الحالة: جارٍ حذف النسخة السحابية…");
            drive.delete(statusCallback());
        }
    }

    private DriveBackup.Callback statusCallback() {
        return new DriveBackup.Callback() {
            @Override
            public void onSuccess(String result) {
                driveStatus.setText("الحالة: " + result);
            }

            @Override
            public void onError(String message) {
                driveStatus.setText("الحالة: " + message);
            }
        };
    }

    // ----------------------------------------------------- الخصوصية والبيانات

    private void sectionPrivacy() {
        addSection("🔒 الخصوصية والبيانات");
        addText("• بياناتك لا تُباع أبداً، ولا إعلانات ولا تتبع ولا تحليلات.\n"
                + "• كل الذكاء يعمل على جهازك؛ لا خوادم وسيطة إطلاقاً.\n"
                + "• لا يُرسل أي نص لأي جهة إلا بضغطتك الصريحة: «اسأل ميوز»، "
                + "أو نسختك المشفرة إلى Drive حسابك بموافقتك.\n"
                + "• الحافظة لا تُقرأ إلا عند ضغط زرها، ولا تدخل التعلّم ولا النسخة السحابية.\n"
                + "• حقول كلمات السر والبريد والهاتف تعمل بوضع خاص: لا تعلّم ولا اقتراحات.\n"
                + "• التعلّم يتجاهل البريد والروابط والأرقام الطويلة ورموز OTP.\n"
                + "• الترجمة محلية على الجهاز؛ تنزيل نموذج اللغة من Google "
                + "مرة واحدة بموافقتك ولا يُرسل نصك لأي خادم.\n"
                + "• إذن الإنترنت لغرضين فقط: نسخة Drive المشفرة الاختيارية، "
                + "وتنزيل نموذج الترجمة بموافقتك.");
        Button btnClearLearned = addButton("مسح الكلمات والعبارات المتعلمة");
        btnClearLearned.setOnClickListener(v -> {
            store.clearLearned();
            Toast.makeText(this, "تم مسح البيانات المتعلمة", Toast.LENGTH_SHORT).show();
        });
        Button btnClearClip = addButton("مسح سجل الحافظة والمثبتات فوراً");
        btnClearClip.setOnClickListener(v -> {
            store.clearClipboard();
            Toast.makeText(this, "تم مسح الحافظة", Toast.LENGTH_SHORT).show();
        });
        Button btnClearAll = addButton("🗑 حذف كل بيانات التطبيق المحلية نهائياً");
        btnClearAll.setOnClickListener(v -> {
            store.clearAllData();
            Toast.makeText(this, "حُذفت كل البيانات المحلية", Toast.LENGTH_LONG).show();
            recreate();
        });
    }

    // -------------------------------------------------------------------- حول

    private void sectionAbout() {
        addSection("ℹ️ حول وتلميحات");
        addText("الكيبورد الذكي 1.2.0 — عربي أولاً: تشكيل وهمزات ولهجات وفرانكو، "
                + "Glide وFlick، حاسبة وتحرير وبحث إيموجي بالعربي، وستايلات المختبر الأربعة.\n\n"
                + "• ضغط مطوّل على حرف = بدائله (ا ← أ إ آ)\n"
                + "• سحب عبر الحروف = Glide، وفليك لأسفل = رقم\n"
                + "• سحب الحذف لليسار = حذف كلمة، ومطوّل = حذف مستمر\n"
                + "• مسح على المسافة = تحريك المؤشر، ومسافتان = نقطة\n"
                + "• ضغطتا Shift = Caps Lock\n"
                + "• اختصارات: «سلامم» أو «شكراا» ثم مسافة\n"
                + "• الحافظة الذكية: رقم هاتف يعطيك اتصالاً وواتساب مباشرة\n"
                + "• الاتجاه الافتراضي قياسي 101: ض يساراً والحذف أقصى اليمين، "
                + "والمفاتيح كبيرة بخط عريض تُقرأ بلمحة");
    }

    // ----------------------------------------------------------- نتائج الأنشطة

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_DRIVE_AUTH) {
            if (resultCode == RESULT_OK && data != null) {
                drive.handleAuthorizationResult(this, data, new DriveBackup.Callback() {
                    @Override
                    public void onSuccess(String result) {
                        driveStatus.setText("الحالة: مرتبط بحساب Google ✓");
                        if (pendingDriveAction != null) runDriveAction(pendingDriveAction);
                    }

                    @Override
                    public void onError(String message) {
                        driveStatus.setText("الحالة: " + message);
                    }
                });
            } else {
                driveStatus.setText("الحالة: أُلغيت موافقة Google");
                pendingDriveAction = null;
            }
            return;
        }
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (requestCode == REQ_EXPORT) exportToFile(uri);
        else if (requestCode == REQ_IMPORT) importFromFile(uri);
        else if (requestCode == REQ_PHOTO) savePhotoTheme(uri);
    }

    private void exportToFile(Uri uri) {
        new Thread(() -> {
            char[] password = passwordChars();
            try {
                String encrypted = BackupCrypto.encrypt(
                        store.exportData().toString(), password);
                try (OutputStream out = getContentResolver().openOutputStream(uri)) {
                    if (out == null) throw new IllegalStateException("no stream");
                    out.write(encrypted.getBytes(StandardCharsets.UTF_8));
                }
                runOnUiThread(() -> Toast.makeText(this,
                        "صُدّرت النسخة المشفرة إلى ملفك ✓", Toast.LENGTH_LONG).show());
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this,
                        "تعذّر التصدير", Toast.LENGTH_LONG).show());
            } finally {
                Arrays.fill(password, '\0');
            }
        }).start();
    }

    private void importFromFile(Uri uri) {
        new Thread(() -> {
            char[] password = passwordChars();
            try {
                StringBuilder sb = new StringBuilder();
                try (InputStream in = getContentResolver().openInputStream(uri);
                     BufferedReader reader = new BufferedReader(
                             new InputStreamReader(in, StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = reader.readLine()) != null) sb.append(line);
                }
                String plain = BackupCrypto.decrypt(sb.toString(), password);
                store.importData(new JSONObject(plain));
                runOnUiThread(() -> {
                    Toast.makeText(this, "استُوردت النسخة ✓", Toast.LENGTH_LONG).show();
                    recreate();
                });
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this,
                        "كلمة المرور خاطئة أو الملف ليس نسخة كيبورد",
                        Toast.LENGTH_LONG).show());
            } finally {
                Arrays.fill(password, '\0');
            }
        }).start();
    }

    private void savePhotoTheme(Uri uri) {
        new Thread(() -> {
            try {
                File dest = new File(getFilesDir(), "photo-theme.jpg");
                try (InputStream in = getContentResolver().openInputStream(uri);
                     OutputStream out = new FileOutputStream(dest)) {
                    if (in == null) throw new IllegalStateException("no stream");
                    byte[] buffer = new byte[8192];
                    int read;
                    while ((read = in.read(buffer)) > 0) out.write(buffer, 0, read);
                }
                prefs.edit().putString(LearningStore.KEY_PHOTO_THEME,
                        dest.getAbsolutePath()).apply();
                runOnUiThread(() -> {
                    Toast.makeText(this, "طُبّق ثيم الصورة — افتح الكيبورد",
                            Toast.LENGTH_LONG).show();
                    recreate();
                });
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this,
                        "تعذّرت قراءة الصورة", Toast.LENGTH_LONG).show());
            }
        }).start();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions,
                                           int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_MIC) {
            boolean granted = grantResults.length > 0
                    && grantResults[0] == PackageManager.PERMISSION_GRANTED;
            Toast.makeText(this,
                    granted ? "تم منح إذن الميكروفون ✓"
                            : "لم يُمنح الإذن — الكتابة الصوتية ستطلب من جديد عند الحاجة",
                    Toast.LENGTH_LONG).show();
            recreate();
        }
    }

    // ------------------------------------------------------------- مساعدات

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
        tv.setTextSize(18);
        tv.setPadding(0, dp(24), 0, dp(8));
        layout.addView(tv);
    }

    private TextView addTextView(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(14);
        tv.setPadding(0, dp(4), 0, dp(8));
        layout.addView(tv);
        return tv;
    }

    private void addText(String text) {
        addTextView(text);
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

    private void addChoice(LinearLayout row, String label, boolean selected,
                           Runnable action) {
        Button b = new Button(this);
        b.setText(selected ? "✓ " + label : label);
        LinearLayout.LayoutParams params =
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        params.setMargins(dp(3), dp(3), dp(3), dp(3));
        b.setLayoutParams(params);
        b.setOnClickListener(v -> action.run());
        row.addView(b);
    }

    private void addSwitch(String label, String description, boolean checked,
                           android.widget.CompoundButton.OnCheckedChangeListener listener) {
        Switch sw = new Switch(this);
        sw.setText(label);
        sw.setChecked(checked);
        sw.setTextSize(15);
        sw.setPadding(0, dp(6), 0, dp(2));
        sw.setOnCheckedChangeListener(listener);
        layout.addView(sw);
        if (description != null && !description.isEmpty()) {
            TextView tv = new TextView(this);
            tv.setText(description);
            tv.setTextSize(12);
            tv.setPadding(0, 0, 0, dp(6));
            layout.addView(tv);
        }
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
