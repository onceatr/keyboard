package com.smartkeyboard.app;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.inputmethodservice.InputMethodService;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * خدمة «الكيبورد الذكي» v1.1 — كل الميزات محلية ومجانية:
 * تخطيط عربي بالاتجاه المعتاد، بدائل بالضغط المطوّل، صف أرقام،
 * تعلّم محلي واقتراحات وتصحيح، قوالب واختصارات، حافظة متعددة مع تثبيت،
 * وضع خاص للحقول الحساسة، إيموجي، كتابة صوتية، وزر «اسأل ميوز» بالمشاركة
 * أو بالبريد إلى عنوان يكتبه المستخدم في الإعدادات. لا إنترنت ولا مفاتيح.
 * v1.1.1: مظهر زجاجي محاكى بتدرّجات وشفافية خفيفة (دون blur مكلف)
 * وأنيميشن خفيف للضغط والانتقالات، وكلاهما قابل للإيقاف من الإعدادات.
 */
public class SmartKeyboardService extends InputMethodService {

    private enum Mode { ARABIC, ENGLISH, SYMBOLS, EMOJI }

    private Mode mode = Mode.ARABIC;
    private boolean shift = false;
    private boolean capsLock = false;
    private long lastShiftTime = 0;
    private String lastCorrectionOriginal = null;
    private String lastCorrectionApplied = null;
    private String calculatorExpr = "";
    // سجل مفاتيح الحروف الحالي لمطابقة الكتابة بالسحب Glide
    private final Map<View, String> letterKeys = new HashMap<>();
    private boolean privateMode = false;
    private boolean windowShown = false;
    private boolean panelOpen = false;
    private long lastSpaceTime = 0;

    private DictionaryEngine dictionary;
    private LearningStore store;
    private ClipboardManager clipboardManager;

    private View rootView;
    private LinearLayout keysContainer;
    private LinearLayout suggestionsContainer;

    private int colorBg, colorBgEnd, colorBar, colorKey, colorKeyText;
    private int colorAccent, colorChip, colorGlassStroke;
    private boolean animEnabled = true;
    private boolean glassEnabled = true;
    private String lastSuggestionsSignature = null;

    private final Handler repeatHandler = new Handler(Looper.getMainLooper());
    private Runnable repeatDeleteRunnable;

    // ------------------------------------------------------------ دورة الحياة

    @Override
    public void onCreate() {
        super.onCreate();
        store = new LearningStore(this);
        dictionary = new DictionaryEngine(store.dialect());
        clipboardManager = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        // خصوصية: لا قراءة تلقائية للحافظة أبداً؛ تُقرأ فقط عند ضغط زر الحافظة،
        // ولا يدخل محتواها التعلّم ولا النسخة السحابية.
    }

    @Override
    public void onDestroy() {
        stopRepeatDelete();
        if (store != null) store.flushLearned();
        letterKeys.clear();
        rootView = null;
        keysContainer = null;
        suggestionsContainer = null;
        super.onDestroy();
    }

    @Override
    public View onCreateInputView() {
        rootView = getLayoutInflater().inflate(R.layout.keyboard_view, null);
        keysContainer = rootView.findViewById(R.id.keysContainer);
        suggestionsContainer = rootView.findViewById(R.id.suggestionsContainer);

        TextView btnAsk = rootView.findViewById(R.id.btnAskMuse);
        btnAsk.setOnClickListener(v -> askMuseShare());
        btnAsk.setOnLongClickListener(v -> {
            askMuseEmail();
            return true;
        });

        TextView btnTemplates = rootView.findViewById(R.id.btnTemplates);
        btnTemplates.setOnClickListener(v -> showTemplates());

        TextView btnClipboard = rootView.findViewById(R.id.btnClipboard);
        btnClipboard.setOnClickListener(v -> showClipboard());

        TextView btnEmoji = rootView.findViewById(R.id.btnEmoji);
        btnEmoji.setOnClickListener(v -> {
            mode = (mode == Mode.EMOJI) ? Mode.ARABIC : Mode.EMOJI;
            renderKeyboard();
        });

        TextView btnVoice = rootView.findViewById(R.id.btnVoice);
        btnVoice.setOnClickListener(v -> startVoiceInput());

        TextView btnTools = rootView.findViewById(R.id.btnTools);
        btnTools.setOnClickListener(v -> showTools());

        for (TextView b : new TextView[]{btnAsk, btnTemplates, btnClipboard,
                btnEmoji, btnVoice, btnTools}) {
            attachPressAnimation(b);
        }

        applyTheme();
        renderKeyboard();
        updateSuggestions();
        return rootView;
    }

    @Override
    public void onStartInput(EditorInfo info, boolean restarting) {
        super.onStartInput(info, restarting);
        privateMode = isPrivateField(info);
    }

    @Override
    public void onStartInputView(EditorInfo info, boolean restarting) {
        super.onStartInputView(info, restarting);
        privateMode = isPrivateField(info);
        dictionary = new DictionaryEngine(store.dialect());
        if (keysContainer != null) {
            applyTheme();
            renderKeyboard();
            updateSuggestions();
        }
    }

    @Override
    public void onWindowShown() {
        super.onWindowShown();
        windowShown = true;
        // انزلاق خفيف من الأسفل عند الظهور
        if (rootView != null && store != null && store.animationEnabled()) {
            rootView.animate().cancel();
            rootView.setAlpha(0.55f);
            rootView.setTranslationY(dp(18));
            rootView.animate().alpha(1f).translationY(0f).setDuration(180).start();
        }
        commitPendingVoiceText();
    }

    @Override
    public void onWindowHidden() {
        windowShown = false;
        stopRepeatDelete();
        if (store != null) store.flushLearned();
        if (rootView != null) {
            rootView.animate().cancel();
            rootView.setAlpha(1f);
            rootView.setTranslationY(0f);
        }
        super.onWindowHidden();
    }

    @Override
    public void onUpdateSelection(int oldSelStart, int oldSelEnd,
                                  int newSelStart, int newSelEnd,
                                  int candidatesStart, int candidatesEnd) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd,
                candidatesStart, candidatesEnd);
        updateSuggestions();
    }

    /** حقول كلمات السر أو المانعة للتعلّم/الاقتراحات = وضع خاص. */
    private boolean isPrivateField(EditorInfo info) {
        if (info == null) return false;
        int type = info.inputType;
        int variation = type & InputType.TYPE_MASK_VARIATION;
        int klass = type & InputType.TYPE_MASK_CLASS;
        boolean password =
                (klass == InputType.TYPE_CLASS_TEXT
                        && (variation == InputType.TYPE_TEXT_VARIATION_PASSWORD
                        || variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
                        || variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD))
                || (klass == InputType.TYPE_CLASS_NUMBER
                        && variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        boolean sensitiveVariation =
                variation == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
                || variation == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS
                || klass == InputType.TYPE_CLASS_PHONE;
        boolean noLearning = (info.imeOptions & EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING) != 0;
        boolean noSuggestions = (type & InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS) != 0;
        return password || sensitiveVariation || noLearning || noSuggestions;
    }

    // ---------------------------------------------------------------- الثيمات

    private void applyTheme() {
        animEnabled = store.animationEnabled();
        glassEnabled = store.glassEnabled();
        String theme = store.theme();
        switch (theme) {
            case "light":
                colorBg = Color.parseColor("#F2F5FA");
                colorBgEnd = Color.parseColor("#D9E4F2");
                colorBar = Color.parseColor("#E6EDF7");
                colorKey = Color.parseColor("#FFFFFF");
                colorKeyText = Color.parseColor("#111827");
                colorAccent = Color.parseColor("#C9D6E8");
                colorChip = Color.parseColor("#FFFFFF");
                colorGlassStroke = Color.parseColor("#5B7CA6");
                break;
            case "emerald":
                colorBg = Color.parseColor("#052019");
                colorBgEnd = Color.parseColor("#0B3D2E");
                colorBar = Color.parseColor("#0A3228");
                colorKey = Color.parseColor("#12503F");
                colorKeyText = Color.parseColor("#ECFDF5");
                colorAccent = Color.parseColor("#0B6B4F");
                colorChip = Color.parseColor("#166B54");
                colorGlassStroke = Color.parseColor("#A7F3D0");
                break;
            case "violet":
                colorBg = Color.parseColor("#190E2E");
                colorBgEnd = Color.parseColor("#2E1B52");
                colorBar = Color.parseColor("#2A1A47");
                colorKey = Color.parseColor("#412A6B");
                colorKeyText = Color.parseColor("#F5F0FF");
                colorAccent = Color.parseColor("#6D28D9");
                colorChip = Color.parseColor("#4E3280");
                colorGlassStroke = Color.parseColor("#DDD6FE");
                break;
            case "neon": // زجاجي نيون — ستايل المختبر أ
                colorBg = Color.parseColor("#070B1E");
                colorBgEnd = Color.parseColor("#14224D");
                colorBar = Color.parseColor("#101A3D");
                colorKey = Color.parseColor("#1D2C5E");
                colorKeyText = Color.parseColor("#E0F2FE");
                colorAccent = Color.parseColor("#0369A1");
                colorChip = Color.parseColor("#164E7E");
                colorGlassStroke = Color.parseColor("#38BDF8");
                break;
            case "simple": // بسيط فاتح نظيف — ستايل المختبر ب
                colorBg = Color.parseColor("#F8FAFC");
                colorBgEnd = Color.parseColor("#EEF2F7");
                colorBar = Color.parseColor("#FFFFFF");
                colorKey = Color.parseColor("#FFFFFF");
                colorKeyText = Color.parseColor("#0F172A");
                colorAccent = Color.parseColor("#E2E8F0");
                colorChip = Color.parseColor("#F1F5F9");
                colorGlassStroke = Color.parseColor("#94A3B8");
                break;
            case "neumorph": // نيومورفيك ناعم — ستايل المختبر ج
                colorBg = Color.parseColor("#E6EAF2");
                colorBgEnd = Color.parseColor("#D8DEEA");
                colorBar = Color.parseColor("#E2E7F0");
                colorKey = Color.parseColor("#E9EDF5");
                colorKeyText = Color.parseColor("#334155");
                colorAccent = Color.parseColor("#CBD5E1");
                colorChip = Color.parseColor("#EDF1F8");
                colorGlassStroke = Color.parseColor("#FFFFFF");
                break;
            case "gold": // عربي فاخر ذهبي — ستايل المختبر د
                colorBg = Color.parseColor("#14100A");
                colorBgEnd = Color.parseColor("#2A2114");
                colorBar = Color.parseColor("#241C10");
                colorKey = Color.parseColor("#382C18");
                colorKeyText = Color.parseColor("#FDE68A");
                colorAccent = Color.parseColor("#92400E");
                colorChip = Color.parseColor("#45351C");
                colorGlassStroke = Color.parseColor("#F59E0B");
                break;
            case "dark":
            default:
                colorBg = Color.parseColor("#0E1219");
                colorBgEnd = Color.parseColor("#1C2638");
                colorBar = Color.parseColor("#1A202E");
                colorKey = Color.parseColor("#27334A");
                colorKeyText = Color.parseColor("#F8FAFC");
                colorAccent = Color.parseColor("#33415C");
                colorChip = Color.parseColor("#2E3B54");
                colorGlassStroke = Color.parseColor("#CBD5E1");
                break;
        }
        lastSuggestionsSignature = null;
        if (rootView != null) {
            android.graphics.drawable.Drawable photoBg = photoBackground();
            if (photoBg != null) {
                rootView.setBackground(photoBg);
            } else {
                rootView.setBackground(glassEnabled
                        ? gradient(colorBg, colorBgEnd, GradientDrawable.Orientation.TOP_BOTTOM)
                        : solid(colorBg));
            }
            View bar = rootView.findViewById(R.id.topBar);
            if (bar != null) {
                bar.setBackground(glassEnabled
                        ? glassDrawable(colorBar, 0)
                        : solid(colorBar));
            }
            int[] buttonIds = {R.id.btnAskMuse, R.id.btnTemplates, R.id.btnClipboard,
                    R.id.btnEmoji, R.id.btnVoice, R.id.btnTools};
            for (int id : buttonIds) {
                TextView b = rootView.findViewById(id);
                if (b != null) {
                    int radius = glassEnabled ? 15 : 8;
                    b.setBackground(drawableFor(colorChip, radius));
                    b.setTag(encodeTag(colorChip, radius));
                    b.setTextColor(colorKeyText);
                }
            }
        }
    }

    /** ثيم من صورة يختارها المستخدم: خلفية مصغّرة مع طبقة تعتيم للقراءة. */
    private android.graphics.drawable.Drawable photoBackground() {
        String path = store.photoThemePath();
        if (path == null || path.isEmpty()) return null;
        File file = new File(path);
        if (!file.exists()) return null;
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(path, bounds);
            int sample = 1;
            while (bounds.outWidth / (sample * 2) >= 720) sample *= 2;
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            Bitmap bitmap = BitmapFactory.decodeFile(path, opts);
            if (bitmap == null) return null;
            BitmapDrawable image = new BitmapDrawable(getResources(), bitmap);
            image.setGravity(Gravity.FILL);
            GradientDrawable dim = solid(withAlpha(Color.BLACK, 120));
            return new LayerDrawable(new android.graphics.drawable.Drawable[]{image, dim});
        } catch (Exception e) {
            return null;
        }
    }

    // ------------------------------------------------------ الزجاج والحركة

    private GradientDrawable solid(int color) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        return d;
    }

    private GradientDrawable gradient(int from, int to,
                                      GradientDrawable.Orientation orientation) {
        return new GradientDrawable(orientation, new int[]{from, to});
    }

    /** زجاج محاكى: لمعة علوية، شفافية خفيفة، حدّ فاتح رفيع. دون blur حقيقي. */
    private GradientDrawable glassDrawable(int base, int radiusDp) {
        int top = withAlpha(blend(base, Color.WHITE, 0.20f), 242);
        int bottom = withAlpha(base, 218);
        GradientDrawable d = gradient(top, bottom,
                GradientDrawable.Orientation.TOP_BOTTOM);
        d.setCornerRadius(dp(radiusDp));
        d.setStroke(Math.max(1, dp(1)), withAlpha(colorGlassStroke, 88));
        return d;
    }

    private GradientDrawable drawableFor(int base, int radiusDp) {
        if (glassEnabled) return glassDrawable(base, radiusDp);
        GradientDrawable d = solid(base);
        d.setCornerRadius(dp(radiusDp));
        return d;
    }

    private int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | (alpha << 24);
    }

    private int blend(int color, int overlay, float ratio) {
        int r = Math.round(Color.red(color) * (1 - ratio) + Color.red(overlay) * ratio);
        int g = Math.round(Color.green(color) * (1 - ratio) + Color.green(overlay) * ratio);
        int b = Math.round(Color.blue(color) * (1 - ratio) + Color.blue(overlay) * ratio);
        return Color.rgb(r, g, b);
    }

    /** نخزّن لون الأساس ونصف القطر في tag لإعادة الرسم عند الضغط. */
    private long encodeTag(int color, int radiusDp) {
        return ((long) radiusDp << 32) | (color & 0xFFFFFFFFL);
    }

    private void pressVisualDown(View v) {
        if (!animEnabled) return;
        Object tag = v.getTag();
        if (tag instanceof Long) {
            long packed = (Long) tag;
            int base = (int) (packed & 0xFFFFFFFFL);
            int radius = (int) (packed >> 32);
            v.setBackground(drawableFor(blend(base, Color.WHITE, 0.22f), radius));
        }
        v.animate().cancel();
        v.animate().scaleX(0.96f).scaleY(0.96f).setDuration(70).start();
        // حماية من بقاء المفتاح منكمشاً إن ضاع حدث الرفع
        v.postDelayed(() -> pressVisualUp(v), 220);
    }

    private void pressVisualUp(View v) {
        Object tag = v.getTag();
        if (tag instanceof Long) {
            long packed = (Long) tag;
            int base = (int) (packed & 0xFFFFFFFFL);
            int radius = (int) (packed >> 32);
            v.setBackground(drawableFor(base, radius));
        }
        if (!animEnabled) {
            v.setScaleX(1f);
            v.setScaleY(1f);
            return;
        }
        v.animate().cancel();
        v.animate().scaleX(1f).scaleY(1f).setDuration(110).start();
    }

    /** أنيميشن ضغط لا يعيق النقر أو الضغط المطوّل: نعيد false دائماً. */
    private void attachPressAnimation(View v) {
        v.setOnTouchListener((view, event) -> {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    pressVisualDown(view);
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    pressVisualUp(view);
                    break;
                default:
                    break;
            }
            return false;
        });
    }

    /** تلاشي وانزلاق قصير لحاوية المفاتيح عند تبديل التخطيط أو فتح لوحة. */
    private void animateKeysIn() {
        if (keysContainer == null || !animEnabled) return;
        keysContainer.animate().cancel();
        keysContainer.setAlpha(0.35f);
        keysContainer.setTranslationY(dp(7));
        keysContainer.animate().alpha(1f).translationY(0f).setDuration(150).start();
    }

    /** ارتفاع المفتاح dp: الافتراضي كبير 68 (كان المتوسط 52) لقراءة بلمحة. */
    private int keyHeight() {
        switch (store.keySize()) {
            case 0: return 56;
            case 1: return 62;
            default: return 68;
        }
    }

    // ------------------------------------------------------------------ الرسم

    private void renderKeyboard() {
        if (keysContainer == null) return;
        panelOpen = false;
        letterKeys.clear();
        keysContainer.removeAllViews();
        applyOneHandPadding();

        if (mode != Mode.EMOJI && store.numberRow()) {
            LinearLayout numRow = newRow();
            for (String n : KeyboardLayouts.NUMBER_ROW) {
                numRow.addView(makeKey(n, 1f, keyHeight() - 10, false));
            }
            keysContainer.addView(numRow);
        }

        String[][] rows;
        boolean reverseRows = false;
        switch (mode) {
            case ENGLISH:
                rows = KeyboardLayouts.ENGLISH_ROWS;
                break;
            case SYMBOLS:
                rows = KeyboardLayouts.SYMBOLS_ROWS;
                break;
            case EMOJI:
                rows = KeyboardLayouts.EMOJI_ROWS;
                break;
            case ARABIC:
            default:
                rows = KeyboardLayouts.ARABIC_ROWS;
                // الافتراضي القياسي 101: ض يساراً، د يميناً، الحذف أقصى يمين
                // الصف العلوي. خيار «معكوس» في الإعدادات يعكس الصفوف كاملة.
                reverseRows = "mirrored".equals(store.arabicLayout());
                break;
        }

        for (int r = 0; r < rows.length; r++) {
            String[] row = rows[r];
            LinearLayout rowLayout = newRow();
            boolean standardArabic = mode == Mode.ARABIC && !reverseRows;
            if (reverseRows) {
                for (int i = row.length - 1; i >= 0; i--) {
                    rowLayout.addView(makeKey(row[i], keyWeight(row[i]), keyHeight(), isAccentKey(row[i])));
                }
            } else {
                for (String key : row) {
                    // في القياسي 101 ينتقل الحذف إلى أقصى يمين الصف العلوي
                    if (standardArabic && "DEL".equals(key)) continue;
                    rowLayout.addView(makeKey(key, keyWeight(key), keyHeight(), isAccentKey(key)));
                }
                if (standardArabic && r == 0) {
                    rowLayout.addView(makeKey("DEL", 1.3f, keyHeight(), true));
                }
                if (standardArabic && r == rows.length - 1) {
                    rowLayout.addView(makeKey("،", 1f, keyHeight(), false));
                    rowLayout.addView(makeKey("؟", 1f, keyHeight(), false));
                }
            }
            keysContainer.addView(rowLayout);
        }

        LinearLayout bottom = newRow();
        if (mode == Mode.EMOJI) {
            bottom.addView(makeActionKey("⌨️ عربي", 1.4f, v -> {
                mode = Mode.ARABIC;
                renderKeyboard();
            }));
            bottom.addView(makeSpaceKey(4f));
            bottom.addView(makeKey("DEL", 1.4f, keyHeight(), true));
            bottom.addView(makeActionKey("↵", 1.2f, v -> sendEnter()));
        } else {
            bottom.addView(makeActionKey(mode == Mode.SYMBOLS ? "ABC" : "123", 1.2f, v -> {
                mode = (mode == Mode.SYMBOLS) ? Mode.ARABIC : Mode.SYMBOLS;
                shift = false;
                capsLock = false;
                renderKeyboard();
            }));
            bottom.addView(makeActionKey("🌐", 1f, v -> {
                mode = (mode == Mode.ARABIC) ? Mode.ENGLISH : Mode.ARABIC;
                shift = false;
                capsLock = false;
                renderKeyboard();
            }));
            bottom.addView(makeSpaceKey(4f));
            bottom.addView(makeKey(".", 1f, keyHeight(), false));
            bottom.addView(makeActionKey("↵", 1.2f, v -> sendEnter()));
        }
        keysContainer.addView(bottom);
        animateKeysIn();
    }

    private void applyOneHandPadding() {
        int pad = dp(56);
        switch (store.oneHand()) {
            case 1: // يد يمنى: إزاحة لليمين
                keysContainer.setPadding(pad, 0, dp(4), 0);
                break;
            case 2: // يد يسرى: إزاحة لليسار
                keysContainer.setPadding(dp(4), 0, pad, 0);
                break;
            default:
                keysContainer.setPadding(dp(4), 0, dp(4), 0);
                break;
        }
    }

    private float keyWeight(String key) {
        return ("DEL".equals(key) || "SHIFT".equals(key)) ? 1.5f : 1f;
    }

    private boolean isAccentKey(String key) {
        return "DEL".equals(key) || "SHIFT".equals(key);
    }

    private LinearLayout newRow() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        row.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
        return row;
    }

    private TextView baseKey(String label, float weight, int heightDp, boolean accent) {
        TextView key = new TextView(this);
        key.setText(label);
        key.setTextColor(colorKeyText);
        key.setTextSize(label.length() <= 2 ? 20 : 15);
        key.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        key.setGravity(Gravity.CENTER);
        int base = accent ? colorAccent : colorKey;
        int radius = glassEnabled ? 12 : 8;
        key.setBackground(drawableFor(base, radius));
        key.setTag(encodeTag(base, radius));
        LinearLayout.LayoutParams params =
                new LinearLayout.LayoutParams(0, dp(heightDp), weight);
        params.setMargins(dp(2), dp(2), dp(2), dp(2));
        key.setLayoutParams(params);
        return key;
    }

    private void haptic(View v) {
        if (store.vibration()) {
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        }
    }

    /** مفتاح حرف/رقم/رمز: نقر، بدائل مطوّلة، Flick لأسفل، وكتابة بالسحب Glide. */
    private TextView makeKey(String label, float weight, int heightDp, boolean accent) {
        TextView key = baseKey(displayLabel(label), weight, heightDp, accent);
        if ("DEL".equals(label)) {
            attachDeleteTouch(key);
            return key;
        }
        if (label.length() <= 2 && !accent) {
            letterKeys.put(key, label);
        }
        final float[] downX = new float[1];
        final float[] downY = new float[1];
        final boolean[] consumed = new boolean[1];
        final List<String> glidePath = new ArrayList<>();
        key.setOnTouchListener((v, event) -> {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    pressVisualDown(v);
                    downX[0] = event.getRawX();
                    downY[0] = event.getRawY();
                    consumed[0] = false;
                    glidePath.clear();
                    glidePath.add(label);
                    return false;
                case MotionEvent.ACTION_MOVE: {
                    if (consumed[0]) return true;
                    float dx = event.getRawX() - downX[0];
                    float dy = event.getRawY() - downY[0];
                    // Flick لأسفل: رقم/رمز الصف العلوي دون تبديل التخطيط
                    if (store.flickEnabled() && dy > dp(38)
                            && Math.abs(dy) > Math.abs(dx) * 1.4f) {
                        String flick = KeyboardLayouts.flickFor(label);
                        if (flick != null) {
                            consumed[0] = true;
                            pressVisualUp(v);
                            haptic(v);
                            commit(flick);
                            return true;
                        }
                    }
                    // Glide: تتبّع المفاتيح التي يمر عليها الإصبع
                    if (store.glideEnabled() && !panelOpen
                            && (mode == Mode.ARABIC || mode == Mode.ENGLISH)
                            && Math.hypot(dx, dy) > dp(24)) {
                        String under = keyUnderFinger(event.getRawX(), event.getRawY());
                        if (under != null
                                && (glidePath.isEmpty()
                                || !under.equals(glidePath.get(glidePath.size() - 1)))) {
                            glidePath.add(under);
                        }
                        if (glidePath.size() >= 3) return true;
                    }
                    return false;
                }
                case MotionEvent.ACTION_UP:
                    pressVisualUp(v);
                    if (consumed[0]) return true;
                    if (store.glideEnabled() && glidePath.size() >= 3) {
                        String word = dictionary.glideMatch(glidePath);
                        glidePath.clear();
                        if (word != null) {
                            haptic(v);
                            if (!privateMode && store.learningEnabled()) {
                                store.learn(word, previousWord(""));
                            }
                            commit(word + " ");
                            return true;
                        }
                        return true; // سحب بلا مطابقة: لا نكتب حرفاً بالخطأ
                    }
                    return false;
                case MotionEvent.ACTION_CANCEL:
                    pressVisualUp(v);
                    glidePath.clear();
                    return false;
                default:
                    return false;
            }
        });
        key.setOnClickListener(v -> {
            haptic(v);
            handleKey(label);
        });
        String[] alternatives = KeyboardLayouts.alternativesFor(label);
        if (alternatives != null && alternatives.length > 0) {
            key.setOnLongClickListener(v -> {
                if (glidePath.size() >= 3) return true;
                haptic(v);
                showAlternatives(label, alternatives);
                return true;
            });
        }
        return key;
    }

    /** اسم المفتاح الحرفي تحت إحداثيات الشاشة، أو null. */
    private String keyUnderFinger(float rawX, float rawY) {
        Rect rect = new Rect();
        for (Map.Entry<View, String> e : letterKeys.entrySet()) {
            View view = e.getKey();
            if (!view.isShown()) continue;
            view.getGlobalVisibleRect(rect);
            if (rect.contains((int) rawX, (int) rawY)) return e.getValue();
        }
        return null;
    }

    private TextView makeActionKey(String label, float weight, View.OnClickListener listener) {
        TextView key = baseKey(label, weight, keyHeight(), true);
        attachPressAnimation(key);
        key.setOnClickListener(v -> {
            haptic(v);
            listener.onClick(v);
        });
        return key;
    }

    private String displayLabel(String key) {
        if ("DEL".equals(key)) return "⌫";
        if ("SHIFT".equals(key)) return capsLock ? "⇪" : (shift ? "⬆" : "⇧");
        if (mode == Mode.ENGLISH && (shift || capsLock) && key.length() == 1) {
            return key.toUpperCase();
        }
        return key;
    }

    /** حذف: ضغطة = حرف، مطوّل = حذف مستمر، سحب لليسار = حذف كلمة. */
    private void attachDeleteTouch(TextView key) {
        final float[] downX = new float[1];
        final boolean[] wordDeleted = new boolean[1];
        key.setOnTouchListener((v, event) -> {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    haptic(v);
                    pressVisualDown(v);
                    downX[0] = event.getX();
                    wordDeleted[0] = false;
                    deleteOne();
                    startRepeatDelete();
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (!wordDeleted[0] && event.getX() - downX[0] < -dp(70)) {
                        wordDeleted[0] = true;
                        stopRepeatDelete();
                        deleteWord();
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    stopRepeatDelete();
                    pressVisualUp(v);
                    return true;
                default:
                    return false;
            }
        });
    }

    private void startRepeatDelete() {
        stopRepeatDelete();
        repeatDeleteRunnable = new Runnable() {
            @Override
            public void run() {
                deleteOne();
                repeatHandler.postDelayed(this, 60);
            }
        };
        repeatHandler.postDelayed(repeatDeleteRunnable, 420);
    }

    private void stopRepeatDelete() {
        if (repeatDeleteRunnable != null) {
            repeatHandler.removeCallbacks(repeatDeleteRunnable);
            repeatDeleteRunnable = null;
        }
    }

    /** مسافة: ضغطة = مسافة، مسح أفقي = تحريك المؤشر. */
    private TextView makeSpaceKey(float weight) {
        TextView key = baseKey("مسافة", weight, keyHeight(), false);
        final float[] downX = new float[1];
        final float[] lastStepX = new float[1];
        final boolean[] swiped = new boolean[1];
        key.setOnTouchListener((v, event) -> {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    pressVisualDown(v);
                    downX[0] = event.getX();
                    lastStepX[0] = event.getX();
                    swiped[0] = false;
                    return true;
                case MotionEvent.ACTION_MOVE: {
                    float dx = event.getX() - lastStepX[0];
                    if (Math.abs(event.getX() - downX[0]) > dp(28)) swiped[0] = true;
                    if (swiped[0] && Math.abs(dx) >= dp(22)) {
                        moveCursor(dx > 0 ? 1 : -1);
                        lastStepX[0] = event.getX();
                    }
                    return true;
                }
                case MotionEvent.ACTION_UP:
                    pressVisualUp(v);
                    if (!swiped[0]) {
                        haptic(v);
                        commitSpace();
                    }
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    pressVisualUp(v);
                    return true;
                default:
                    return false;
            }
        });
        return key;
    }

    private void moveCursor(int direction) {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        int code = direction > 0 ? KeyEvent.KEYCODE_DPAD_RIGHT : KeyEvent.KEYCODE_DPAD_LEFT;
        ic.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, code));
        ic.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, code));
    }

    // --------------------------------------------------------------- الإدخال

    private void handleKey(String key) {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        if ("SHIFT".equals(key)) {
            long now = System.currentTimeMillis();
            if (now - lastShiftTime < 400) {
                capsLock = !capsLock; // ضغطتان = Caps Lock
                shift = false;
            } else {
                shift = !shift;
                if (capsLock) capsLock = false;
            }
            lastShiftTime = now;
            renderKeyboard();
            return;
        }
        String text = key;
        if (mode == Mode.ENGLISH && (shift || capsLock) && key.length() == 1) {
            text = key.toUpperCase();
            if (shift && !capsLock) {
                shift = false;
                renderKeyboard();
            }
        }
        commit(text);
    }

    private void commit(String text) {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        ic.commitText(text, 1);
        updateSuggestions();
    }

    private long now0() {
        return System.currentTimeMillis();
    }

    private void commitSpace() {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;

        String word = currentWord();
        // اختصارات نصية (مدمجة + خاصة بالمستخدم): استبدال المفتاح بالنص الكامل
        String expansion = store.customShortcuts().get(word);
        if (expansion == null) expansion = KeyboardLayouts.SHORTCUTS.get(word);
        if (expansion != null && !expansion.isEmpty()) {
            ic.deleteSurroundingText(word.length(), 0);
            ic.commitText(expansion + " ", 1);
            updateSuggestions();
            return;
        }
        // فرانكو: كلمة إنجليزية معروفة تتحول لعربية عند المسافة
        if (store.francoEnabled() && mode == Mode.ENGLISH && !privateMode) {
            String arabic = ArabicTools.francoToArabic(word);
            boolean knownFranco = arabic != null && word.length() >= 3
                    && arabic.length() >= 2
                    && !dictionary.isKnown(word.toLowerCase(java.util.Locale.ROOT));
            if (knownFranco) {
                ic.deleteSurroundingText(word.length(), 0);
                ic.commitText(arabic + " ", 1);
                lastCorrectionOriginal = word;
                lastCorrectionApplied = arabic;
                updateSuggestions();
                return;
            }
        }
        // تصحيح تلقائي عند المسافة مع إمكانية التراجع من شريط الاقتراحات
        if (store.autocorrectEnabled() && !privateMode && word.length() >= 2) {
            String corrected = dictionary.correct(word);
            if (corrected != null && !corrected.equals(word)) {
                ic.deleteSurroundingText(word.length(), 0);
                ic.commitText(corrected + " ", 1);
                lastCorrectionOriginal = word;
                lastCorrectionApplied = corrected;
                learnCurrentWord(corrected);
                lastSpaceTime = now0();
                updateSuggestions();
                return;
            }
        }

        // مسافتان متتاليتان = نقطة ومسافة
        long now = System.currentTimeMillis();
        CharSequence before = ic.getTextBeforeCursor(2, 0);
        if (before != null && before.length() == 2
                && before.charAt(1) == ' '
                && Character.isLetter(before.charAt(0))
                && now - lastSpaceTime < 900) {
            ic.deleteSurroundingText(1, 0);
            ic.commitText(". ", 1);
            lastSpaceTime = 0;
            updateSuggestions();
            return;
        }

        learnCurrentWord(word);
        ic.commitText(" ", 1);
        lastSpaceTime = now;
        updateSuggestions();
    }

    private void learnCurrentWord(String word) {
        if (privateMode || !store.learningEnabled()) return;
        if (word == null || word.length() < 2) return;
        store.learn(word, previousWord(word));
    }

    private void deleteOne() {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        CharSequence selected = ic.getSelectedText(0);
        if (selected != null && selected.length() > 0) {
            ic.commitText("", 1);
        } else {
            ic.deleteSurroundingText(1, 0);
        }
        updateSuggestions();
    }

    private void deleteWord() {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        CharSequence selected = ic.getSelectedText(0);
        if (selected != null && selected.length() > 0) {
            ic.commitText("", 1);
            updateSuggestions();
            return;
        }
        CharSequence before = ic.getTextBeforeCursor(80, 0);
        if (before == null || before.length() == 0) return;
        int i = before.length();
        while (i > 0 && Character.isWhitespace(before.charAt(i - 1))) i--;
        while (i > 0 && !Character.isWhitespace(before.charAt(i - 1))) i--;
        int count = before.length() - i;
        if (count > 0) ic.deleteSurroundingText(count, 0);
        updateSuggestions();
    }

    private void sendEnter() {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        learnCurrentWord(currentWord());
        ic.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER));
        ic.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER));
        updateSuggestions();
    }

    private String textBeforeCursor(int max) {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return "";
        CharSequence before = ic.getTextBeforeCursor(max, 0);
        return before == null ? "" : before.toString();
    }

    private String currentWord() {
        String before = textBeforeCursor(60);
        int end = before.length();
        int start = end;
        while (start > 0 && Character.isLetter(before.charAt(start - 1))) start--;
        return before.substring(start, end);
    }

    /** الكلمة التي تسبق الكلمة الحالية (لاقتراح الكلمة التالية والتعلّم). */
    private String previousWord(String current) {
        String before = textBeforeCursor(120);
        String trimmed = before.trim();
        if (!current.isEmpty() && trimmed.endsWith(current)) {
            trimmed = trimmed.substring(0, trimmed.length() - current.length()).trim();
        }
        if (trimmed.isEmpty()) return "";
        String[] parts = trimmed.split("\\s+");
        String last = parts[parts.length - 1];
        // إزالة علامات الترقيم من الطرفين
        int s = 0, e = last.length();
        while (s < e && !Character.isLetter(last.charAt(s))) s++;
        while (e > s && !Character.isLetter(last.charAt(e - 1))) e--;
        return last.substring(s, e);
    }

    // ------------------------------------------------------------- الاقتراحات

    private void updateSuggestions() {
        if (suggestionsContainer == null) return;
        if (privateMode) {
            String signature = "private|" + store.theme() + "|" + glassEnabled;
            if (signature.equals(lastSuggestionsSignature)) return;
            lastSuggestionsSignature = signature;
            suggestionsContainer.removeAllViews();
            suggestionsContainer.addView(makeChip("🔒 وضع خاص", null));
            return;
        }

        String word = currentWord();
        List<String> suggestions = new ArrayList<>();
        if (lastCorrectionOriginal != null && word.isEmpty()) {
            suggestions.add("↩ تراجع: " + lastCorrectionOriginal);
        }
        if (store.francoEnabled() && mode == Mode.ENGLISH && word.length() >= 2) {
            String arabic = ArabicTools.francoToArabic(word);
            if (arabic != null) suggestions.add(arabic);
        }
        if (!word.isEmpty()) {
            if (store.learningEnabled()) {
                addAllUnique(suggestions, store.learnedSuggestions(word, 4));
            }
            addAllUnique(suggestions, dictionary.suggest(word, 6));
            String corrected = dictionary.correct(word);
            if (corrected != null && !suggestions.contains(corrected)) {
                suggestions.add(0, corrected);
            }
        } else if (store.learningEnabled()) {
            String prev = previousWord("");
            if (!prev.isEmpty()) {
                addAllUnique(suggestions, store.nextWords(prev, 6));
            }
        }

        String signature = store.theme() + "|" + glassEnabled + "|" + animEnabled
                + "|" + (lastCorrectionOriginal == null ? "" : lastCorrectionOriginal)
                + "|" + String.join("", suggestions);
        if (signature.equals(lastSuggestionsSignature)) return;
        lastSuggestionsSignature = signature;
        suggestionsContainer.removeAllViews();

        int index = 0;
        for (String suggestion : suggestions) {
            if (index >= 8) break;
            final String text = suggestion;
            TextView chip = makeChip(text, v -> {
                InputConnection ic = getCurrentInputConnection();
                if (ic == null) return;
                if (text.startsWith("↩ تراجع: ") && lastCorrectionApplied != null) {
                    // استرجاع الكلمة الأصلية قبل التصحيح/التحويل إن كان المؤشر بعدها
                    String before = textBeforeCursor(lastCorrectionApplied.length() + 1);
                    if (!before.endsWith(lastCorrectionApplied + " ")) {
                        lastCorrectionOriginal = null;
                        lastCorrectionApplied = null;
                        lastSuggestionsSignature = null;
                        updateSuggestions();
                        return;
                    }
                    ic.deleteSurroundingText(lastCorrectionApplied.length() + 1, 0);
                    ic.commitText(lastCorrectionOriginal + " ", 1);
                    lastCorrectionOriginal = null;
                    lastCorrectionApplied = null;
                    lastSuggestionsSignature = null;
                    updateSuggestions();
                    return;
                }
                String prefix = currentWord();
                String prev = previousWord(prefix);
                if (!prefix.isEmpty()) ic.deleteSurroundingText(prefix.length(), 0);
                ic.commitText(text + " ", 1);
                if (!privateMode && store.learningEnabled()) store.learn(text, prev);
                updateSuggestions();
            });
            suggestionsContainer.addView(chip);
            if (animEnabled) {
                chip.setAlpha(0f);
                chip.setTranslationY(dp(5));
                chip.animate().alpha(1f).translationY(0f)
                        .setStartDelay(Math.min(index * 18L, 90L))
                        .setDuration(120).start();
            }
            index++;
        }
    }

    private void addAllUnique(List<String> target, List<String> source) {
        for (String s : source) {
            if (!target.contains(s)) target.add(s);
        }
    }

    private TextView makeChip(String text, View.OnClickListener listener) {
        TextView chip = new TextView(this);
        chip.setText(text);
        chip.setTextColor(colorKeyText);
        chip.setTextSize(16);
        chip.setGravity(Gravity.CENTER);
        int radius = glassEnabled ? 15 : 8;
        chip.setBackground(drawableFor(colorChip, radius));
        chip.setTag(encodeTag(colorChip, radius));
        chip.setPadding(dp(12), 0, dp(12), 0);
        LinearLayout.LayoutParams params =
                new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(36));
        params.setMarginEnd(dp(6));
        chip.setLayoutParams(params);
        if (listener != null) {
            attachPressAnimation(chip);
            chip.setOnClickListener(listener);
        }
        return chip;
    }

    // ---------------------------------------------------------------- اللوحات

    private void openPanel(String title) {
        panelOpen = true;
        letterKeys.clear();
        keysContainer.removeAllViews();
        applyOneHandPadding();
        LinearLayout header = newRow();
        header.addView(makeActionKey("↩ رجوع", 1.2f, v -> renderKeyboard()));
        TextView titleView = baseKey(title, 3f, keyHeight() - 10, false);
        header.addView(titleView);
        keysContainer.addView(header);
    }

    private void addPanelItem(String label, View.OnClickListener click,
                              View.OnLongClickListener longClick) {
        LinearLayout row = newRow();
        TextView item = baseKey(label, 1f, 44, false);
        item.setGravity(Gravity.CENTER_VERTICAL | Gravity.RIGHT);
        item.setPadding(dp(12), 0, dp(12), 0);
        item.setSingleLine(true);
        item.setEllipsize(TextUtils.TruncateAt.END);
        item.setTextSize(14);
        attachPressAnimation(item);
        item.setOnClickListener(v -> {
            haptic(v);
            click.onClick(v);
        });
        if (longClick != null) item.setOnLongClickListener(longClick);
        row.addView(item);
        keysContainer.addView(row);
    }

    private void showAlternatives(String base, String[] alternatives) {
        openPanel("بدائل «" + base + "»");
        LinearLayout row = newRow();
        row.addView(makeActionKey(base, 1f, v -> {
            commit(base);
            renderKeyboard();
        }));
        for (String alt : alternatives) {
            final String choice = alt;
            row.addView(makeActionKey(choice, 1f, v -> {
                commit(choice);
                renderKeyboard();
            }));
        }
        keysContainer.addView(row);
        LinearLayout bottom = newRow();
        bottom.addView(makeSpaceKey(4f));
        bottom.addView(makeKey("DEL", 1.4f, keyHeight(), true));
        keysContainer.addView(bottom);
        animateKeysIn();
    }

    private void showTemplates() {
        openPanel("📋 قوالب واختصارات");
        for (String[] template : store.customTemplates()) {
            final String text = template[1];
            addPanelItem("⭐ " + template[0] + " — " + text, v -> {
                commit(text + " ");
                renderKeyboard();
            }, null);
        }
        for (java.util.Map.Entry<String, String> e : store.customShortcuts().entrySet()) {
            addPanelItem("⭐ اختصارك: اكتب «" + e.getKey() + "» ثم مسافة ← " + e.getValue(),
                    v -> Toast.makeText(this,
                            "اكتب «" + e.getKey() + "» ثم مسافة", Toast.LENGTH_SHORT).show(),
                    null);
        }
        for (String[] template : KeyboardLayouts.TEMPLATES) {
            final String text = template[1];
            addPanelItem(template[0] + " — " + text, v -> {
                commit(text + " ");
                renderKeyboard();
            }, null);
        }
        for (java.util.Map.Entry<String, String> e : KeyboardLayouts.SHORTCUTS.entrySet()) {
            addPanelItem("اختصار: اكتب «" + e.getKey() + "» ثم مسافة ← " + e.getValue(),
                    v -> Toast.makeText(this,
                            "اكتب «" + e.getKey() + "» ثم مسافة", Toast.LENGTH_SHORT).show(),
                    null);
        }
        animateKeysIn();
    }

    private String currentClipText() {
        if (clipboardManager == null || !clipboardManager.hasPrimaryClip()) return null;
        ClipData clip = clipboardManager.getPrimaryClip();
        if (clip == null || clip.getItemCount() == 0) return null;
        CharSequence text = clip.getItemAt(0).coerceToText(this);
        return text == null ? null : text.toString();
    }

    private void showClipboard() {
        if (!privateMode) {
            String current = currentClipText();
            if (current != null) store.recordClipboard(current);
        }
        openPanel("📋 الحافظة — ضغط مطوّل للتثبيت");
        List<String> pinned = store.clipboardPinned();
        List<String> history = store.clipboardHistory();
        if (pinned.isEmpty() && history.isEmpty()) {
            addPanelItem("الحافظة فارغة — انسخ أي نص وسيظهر هنا",
                    v -> renderKeyboard(), null);
            animateKeysIn();
            return;
        }
        for (String item : pinned) addClipboardItem(item, true);
        for (String item : history) {
            if (!pinned.contains(item)) addClipboardItem(item, false);
        }
        addPanelItem("🗑 مسح سجل الحافظة والمثبتات", v -> {
            store.clearClipboard();
            renderKeyboard();
            Toast.makeText(this, "تم مسح الحافظة", Toast.LENGTH_SHORT).show();
        }, null);
        animateKeysIn();
    }

    private void addClipboardItem(String item, boolean pinned) {
        final String text = item;
        addPanelItem((pinned ? "📌 " : "") + text.replace('\n', ' '), v -> {
            commit(text);
            renderKeyboard();
        }, v -> {
            boolean nowPinned = store.togglePin(text);
            Toast.makeText(this, nowPinned ? "تم التثبيت 📌" : "أُلغي التثبيت",
                    Toast.LENGTH_SHORT).show();
            showClipboard();
            return true;
        });
        // حافظة ذكية: إجراءات مباشرة للأرقام والروابط والبريد
        String phone = ArabicTools.detectPhone(text);
        if (phone != null) {
            LinearLayout actions = newRow();
            actions.addView(makeActionKey("📞 اتصال " + phone, 1f, v -> {
                Intent call = new Intent(Intent.ACTION_DIAL,
                        Uri.parse("tel:" + phone));
                call.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                try { startActivity(call); } catch (Exception ignored) { }
            }));
            String waNumber = phone.replace("+", "");
            actions.addView(makeActionKey("💬 واتساب", 1f, v -> {
                Intent wa = new Intent(Intent.ACTION_VIEW,
                        Uri.parse("https://wa.me/" + waNumber));
                wa.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                try { startActivity(wa); } catch (Exception ignored) { }
            }));
            keysContainer.addView(actions);
        } else if (ArabicTools.isUrl(text)) {
            String url = text.trim().startsWith("www.")
                    ? "https://" + text.trim() : text.trim();
            addPanelItem("🌐 فتح الرابط", v -> {
                Intent open = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
                open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                try { startActivity(open); } catch (Exception ignored) { }
            }, null);
        } else if (ArabicTools.isEmail(text)) {
            addPanelItem("✉️ مراسلة " + text.trim(), v -> {
                Intent mail = new Intent(Intent.ACTION_SENDTO,
                        Uri.parse("mailto:" + text.trim()));
                mail.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                try { startActivity(mail); } catch (Exception ignored) { }
            }, null);
        }
    }

    // ------------------------------------------------------------- لوحة الأدوات

    private void showTools() {
        openPanel("🧰 أدوات الكيبورد");
        addPanelItem("🌍 ترجمة محلية داخل الكيبورد", v -> { translateSourceText = ""; translateResult = ""; showTranslate(); }, null);
        addPanelItem("🧮 حاسبة داخل الكيبورد", v -> showCalculator(), null);
        addPanelItem("✏️ لوحة تحرير ومؤشر", v -> showEditPanel(), null);
        addPanelItem("ً تشكيل وعبارات مشكولة", v -> showTashkeel(), null);
        addPanelItem("😀 بحث إيموجي بالعربي وفئات", v -> showEmojiSearch(), null);
        addPanelItem("🗣 اللهجة الحالية: " + store.dialect() + " (اضغط للتبديل)", v -> {
            String[] dialects = ArabicTools.DIALECTS;
            int idx = 0;
            for (int i = 0; i < dialects.length; i++) {
                if (dialects[i].equals(store.dialect())) idx = i;
            }
            String next = dialects[(idx + 1) % dialects.length];
            store.prefs().edit().putString(LearningStore.KEY_DIALECT, next).apply();
            dictionary = new DictionaryEngine(next);
            Toast.makeText(this, "اللهجة: " + next, Toast.LENGTH_SHORT).show();
            showTools();
        }, null);
        addPanelItem("🎨 الستايل الحالي: " + styleName(store.theme()) + " (اضغط للتبديل)", v -> {
            String[] styles = {"neon", "simple", "neumorph", "gold",
                    "dark", "light", "emerald", "violet"};
            int idx = 0;
            for (int i = 0; i < styles.length; i++) {
                if (styles[i].equals(store.theme())) idx = i;
            }
            String next = styles[(idx + 1) % styles.length];
            store.prefs().edit().putString(LearningStore.KEY_THEME, next).apply();
            applyTheme();
            showTools();
        }, null);
        animateKeysIn();
    }

    private String styleName(String theme) {
        switch (theme) {
            case "neon": return "زجاجي نيون";
            case "simple": return "بسيط فاتح";
            case "neumorph": return "نيومورفيك";
            case "gold": return "عربي فاخر ذهبي";
            case "light": return "فاتح";
            case "emerald": return "زمردي";
            case "violet": return "بنفسجي";
            default: return "داكن";
        }
    }

    // ---------------------------------------------------------------- الحاسبة

    private void showCalculator() {
        openPanel("🧮 الحاسبة");
        TextView display = baseKey(calculatorExpr.isEmpty() ? "0" : calculatorExpr,
                1f, 48, false);
        display.setGravity(Gravity.CENTER_VERTICAL | Gravity.LEFT);
        display.setPadding(dp(14), 0, dp(14), 0);
        display.setTextSize(20);
        LinearLayout displayRow = newRow();
        displayRow.addView(display);
        keysContainer.addView(displayRow);

        String[][] pad = {
                {"7", "8", "9", "÷"},
                {"4", "5", "6", "×"},
                {"1", "2", "3", "−"},
                {"0", ".", "%", "+"},
                {"(", ")", "⌫", "="}
        };
        for (String[] row : pad) {
            LinearLayout rowLayout = newRow();
            for (String label : row) {
                final String key = label;
                rowLayout.addView(makeActionKey(key, 1f, v -> {
                    if ("⌫".equals(key)) {
                        if (!calculatorExpr.isEmpty()) {
                            calculatorExpr = calculatorExpr.substring(
                                    0, calculatorExpr.length() - 1);
                        }
                    } else if ("=".equals(key)) {
                        double result = ArabicTools.calculate(calculatorExpr);
                        calculatorExpr = ArabicTools.formatNumber(result);
                    } else {
                        calculatorExpr += key;
                    }
                    showCalculator();
                }));
            }
            keysContainer.addView(rowLayout);
        }
        LinearLayout actions = newRow();
        actions.addView(makeActionKey("إدراج النتيجة", 2f, v -> {
            double result = ArabicTools.calculate(calculatorExpr);
            String text = Double.isNaN(result) ? calculatorExpr
                    : ArabicTools.formatNumber(result);
            if (!text.isEmpty() && !"خطأ".equals(text)) commit(text);
            calculatorExpr = "";
            renderKeyboard();
        }));
        actions.addView(makeActionKey("مسح", 1f, v -> {
            calculatorExpr = "";
            showCalculator();
        }));
        keysContainer.addView(actions);
        animateKeysIn();
    }

    // ---------------------------------------------------------- لوحة التحرير

    private void showEditPanel() {
        openPanel("✏️ تحرير ومؤشر");
        LinearLayout arrows = newRow();
        arrows.addView(makeActionKey("⏮ بداية", 1f, v -> sendKey(KeyEvent.KEYCODE_MOVE_HOME)));
        arrows.addView(makeActionKey("◀", 1f, v -> moveCursor(-1)));
        arrows.addView(makeActionKey("▶", 1f, v -> moveCursor(1)));
        arrows.addView(makeActionKey("نهاية ⏭", 1f, v -> sendKey(KeyEvent.KEYCODE_MOVE_END)));
        keysContainer.addView(arrows);
        LinearLayout words = newRow();
        words.addView(makeActionKey("كلمة ◀", 1f, v -> moveWord(-1)));
        words.addView(makeActionKey("كلمة ▶", 1f, v -> moveWord(1)));
        words.addView(makeActionKey("حذف كلمة", 1f, v -> deleteWord()));
        words.addView(makeActionKey("⌫", 1f, v -> deleteOne()));
        keysContainer.addView(words);
        LinearLayout edit = newRow();
        edit.addView(makeActionKey("تحديد الكل", 1f, v -> {
            InputConnection ic = getCurrentInputConnection();
            if (ic != null) ic.performContextMenuAction(android.R.id.selectAll);
        }));
        edit.addView(makeActionKey("نسخ", 1f, v -> {
            InputConnection ic = getCurrentInputConnection();
            if (ic != null) ic.performContextMenuAction(android.R.id.copy);
        }));
        edit.addView(makeActionKey("قص", 1f, v -> {
            InputConnection ic = getCurrentInputConnection();
            if (ic != null) ic.performContextMenuAction(android.R.id.cut);
        }));
        edit.addView(makeActionKey("لصق", 1f, v -> {
            InputConnection ic = getCurrentInputConnection();
            if (ic != null) ic.performContextMenuAction(android.R.id.paste);
        }));
        keysContainer.addView(edit);
        animateKeysIn();
    }

    private void sendKey(int code) {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        ic.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, code));
        ic.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, code));
    }

    private void moveWord(int direction) {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        int meta = KeyEvent.META_CTRL_ON | KeyEvent.META_CTRL_LEFT_ON;
        int code = direction > 0 ? KeyEvent.KEYCODE_DPAD_RIGHT : KeyEvent.KEYCODE_DPAD_LEFT;
        ic.sendKeyEvent(new KeyEvent(0, 0, KeyEvent.ACTION_DOWN, code, 0, meta));
        ic.sendKeyEvent(new KeyEvent(0, 0, KeyEvent.ACTION_UP, code, 0, meta));
    }

    // ---------------------------------------------------------------- التشكيل

    private void showTashkeel() {
        openPanel("ً تشكيل — اضغط العلامة بعد الحرف");
        LinearLayout row = newRow();
        int count = 0;
        for (String[] mark : ArabicTools.DIACRITICS) {
            final String symbol = mark[0];
            row.addView(makeActionKey("◌" + symbol, 1f, v -> commit(symbol)));
            count++;
            if (count % 6 == 0) {
                keysContainer.addView(row);
                row = newRow();
            }
        }
        if (count % 6 != 0) keysContainer.addView(row);
        for (String[] phrase : ArabicTools.VOCALIZED) {
            final String text = phrase[1];
            addPanelItem(phrase[0] + " — " + text, v -> {
                commit(text + " ");
                renderKeyboard();
            }, null);
        }
        animateKeysIn();
    }

    // ------------------------------------------------------------ بحث الإيموجي

    private void showEmojiSearch() {
        String word = currentWord();
        List<String[]> results = ArabicTools.searchEmoji(word);
        openPanel(word.isEmpty() ? "😀 إيموجي — فئات"
                : "😀 نتائج «" + word + "»");
        if (!word.isEmpty() && !results.isEmpty()) {
            addEmojiGrid(results, true);
        } else {
            if (!word.isEmpty()) {
                addPanelItem("لا نتائج لـ«" + word + "» — جرّب: قلب، قهوة، ضحك، مسجد",
                        v -> showEmojiSearch(), null);
            }
            for (String category : ArabicTools.EMOJI_CATEGORIES.keySet()) {
                final String cat = category;
                addPanelItem("📂 " + cat, v -> showEmojiCategory(cat), null);
            }
            addPanelItem("💡 اكتب كلمة في النص ثم افتح البحث: مثال «قلب»",
                    v -> renderKeyboard(), null);
        }
        animateKeysIn();
    }

    private void showEmojiCategory(String category) {
        openPanel("😀 " + category);
        String[][] items = ArabicTools.EMOJI_CATEGORIES.get(category);
        List<String[]> list = new ArrayList<>();
        if (items != null) {
            for (String[] item : items) list.add(item);
        }
        addEmojiGrid(list, false);
        animateKeysIn();
    }

    private void addEmojiGrid(List<String[]> items, boolean replaceWord) {
        LinearLayout row = newRow();
        int count = 0;
        for (String[] item : items) {
            final String emoji = item[1];
            TextView key = makeActionKey(emoji, 1f, v -> {
                InputConnection ic = getCurrentInputConnection();
                if (ic == null) return;
                if (replaceWord) {
                    String prefix = currentWord();
                    if (!prefix.isEmpty()) ic.deleteSurroundingText(prefix.length(), 0);
                }
                ic.commitText(emoji, 1);
                updateSuggestions();
            });
            key.setTextSize(20);
            row.addView(key);
            count++;
            if (count % 8 == 0) {
                keysContainer.addView(row);
                row = newRow();
            }
        }
        if (count % 8 != 0) keysContainer.addView(row);
    }

    // ---------------------------------------------------------------- الترجمة

    private String translateTarget = "en";
    private String translateSourceText = "";
    private String translateResult = "";

    private static final String[][] TRANSLATE_LANGS = {
            {"en", "الإنجليزية"}, {"ar", "العربية"}, {"ur", "الأردية"},
            {"hi", "الهندية"}, {"fr", "الفرنسية"}, {"es", "الإسبانية"},
            {"tr", "التركية"}
    };

    private String langName(String code) {
        for (String[] lang : TRANSLATE_LANGS) {
            if (lang[0].equals(code)) return lang[1];
        }
        return code;
    }

    /**
     * لوحة ترجمة محلية ML Kit: النص لا يغادر الجهاز، ونموذج اللغة
     * (~30MB) يُنزَّل مرة واحدة من Google بموافقة صريحة ثم يعمل دون إنترنت.
     * لا ترجمة تلقائية، ولا عمل في الحقول الحساسة.
     */
    private void showTranslate() {
        if (privateMode) {
            Toast.makeText(this, "الترجمة معطلة في الحقول الحساسة",
                    Toast.LENGTH_LONG).show();
            return;
        }
        if (translateSourceText.isEmpty()) {
            translateSourceText = textForMuse();
        }
        openPanel("🌍 ترجمة محلية — النص لا يغادر جهازك");
        String preview = translateSourceText.isEmpty()
                ? "اكتب أو حدّد نصاً أولاً ثم افتح الترجمة"
                : translateSourceText.replace('\n', ' ');
        addPanelItem("النص: " + preview, v -> { }, null);
        LinearLayout langRow = newRow();
        for (String[] lang : TRANSLATE_LANGS) {
            final String code = lang[0];
            String label = (code.equals(translateTarget) ? "✓ " : "") + lang[1];
            langRow.addView(makeActionKey(label, 1f, v -> {
                translateTarget = code;
                translateResult = "";
                showTranslate();
            }));
        }
        keysContainer.addView(langRow);
        if (!translateResult.isEmpty()) {
            addPanelItem("الترجمة: " + translateResult.replace('\n', ' '),
                    v -> { }, null);
            LinearLayout actions = newRow();
            actions.addView(makeActionKey("إدراج الترجمة", 2f, v -> {
                InputConnection ic = getCurrentInputConnection();
                if (ic != null) {
                    CharSequence selected = ic.getSelectedText(0);
                    if (selected != null && selected.length() > 0) {
                        ic.commitText(translateResult, 1);
                    } else {
                        ic.commitText(" " + translateResult, 1);
                    }
                }
                translateSourceText = "";
                translateResult = "";
                renderKeyboard();
            }));
            actions.addView(makeActionKey("نسخ", 1f, v -> {
                if (clipboardManager != null) {
                    clipboardManager.setPrimaryClip(
                            ClipData.newPlainText("translation", translateResult));
                    Toast.makeText(this, "نُسخت الترجمة", Toast.LENGTH_SHORT).show();
                }
            }));
            keysContainer.addView(actions);
        } else if (!translateSourceText.isEmpty()) {
            addPanelItem("⬇️ ترجم إلى " + langName(translateTarget)
                            + " (أول مرة يُنزَّل نموذج اللغة ~30MB من Google بموافقتك،"
                            + " ثم الترجمة على جهازك دون إنترنت)",
                    v -> runTranslation(), null);
        }
        addPanelItem("🗑 حذف نماذج الترجمة المنزلة من الجهاز",
                v -> deleteTranslateModels(), null);
        animateKeysIn();
    }

    private void runTranslation() {
        final String text = translateSourceText;
        if (text.isEmpty()) return;
        Toast.makeText(this, "جارٍ كشف اللغة والترجمة محلياً…",
                Toast.LENGTH_SHORT).show();
        com.google.mlkit.nl.languageid.LanguageIdentifier identifier =
                com.google.mlkit.nl.languageid.LanguageIdentification.getClient();
        identifier.identifyLanguage(text)
                .addOnSuccessListener(code -> {
                    String source = (code == null || "und".equals(code))
                            ? guessSourceLanguage(text) : code;
                    if (source.equals(translateTarget)) {
                        source = "ar".equals(source) ? "en" : "ar";
                    }
                    translateWithModel(text, source, translateTarget);
                })
                .addOnFailureListener(e ->
                        translateWithModel(text, guessSourceLanguage(text), translateTarget));
    }

    private String guessSourceLanguage(String text) {
        for (char c : text.toCharArray()) {
            if (c >= '\u0600' && c <= '\u06FF') return "ar";
        }
        return "en";
    }

    private void translateWithModel(String text, String source, String target) {
        com.google.mlkit.nl.translate.TranslatorOptions options =
                new com.google.mlkit.nl.translate.TranslatorOptions.Builder()
                        .setSourceLanguage(source)
                        .setTargetLanguage(target)
                        .build();
        final com.google.mlkit.nl.translate.Translator translator =
                com.google.mlkit.nl.translate.Translation.getClient(options);
        translator.downloadModelIfNeeded(
                        new com.google.mlkit.common.model.DownloadConditions.Builder().build())
                .addOnSuccessListener(unused -> translator.translate(text)
                        .addOnSuccessListener(result -> {
                            translateResult = result;
                            translator.close();
                            showTranslate();
                        })
                        .addOnFailureListener(e -> {
                            translator.close();
                            Toast.makeText(this, "تعذّرت الترجمة على الجهاز",
                                    Toast.LENGTH_LONG).show();
                        }))
                .addOnFailureListener(e -> {
                    translator.close();
                    Toast.makeText(this,
                            "تعذّر تنزيل نموذج اللغة — تحقق من الإنترنت وحاول مجدداً",
                            Toast.LENGTH_LONG).show();
                });
    }

    private void deleteTranslateModels() {
        com.google.mlkit.common.model.RemoteModelManager manager =
                com.google.mlkit.common.model.RemoteModelManager.getInstance();
        manager.getDownloadedModels(
                        com.google.mlkit.nl.translate.TranslateRemoteModel.class)
                .addOnSuccessListener(models -> {
                    if (models.isEmpty()) {
                        Toast.makeText(this, "لا نماذج منزلة", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    for (com.google.mlkit.nl.translate.TranslateRemoteModel model : models) {
                        manager.deleteDownloadedModel(model);
                    }
                    Toast.makeText(this, "حُذفت نماذج الترجمة من الجهاز",
                            Toast.LENGTH_LONG).show();
                })
                .addOnFailureListener(e -> Toast.makeText(this,
                        "تعذّر حذف النماذج", Toast.LENGTH_SHORT).show());
    }

    // ------------------------------------------------------------- اسأل ميوز

    /** النص المحدد، أو آخر نص قبل المؤشر إن لم يوجد تحديد. */
    private String textForMuse() {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return "";
        CharSequence selected = ic.getSelectedText(0);
        if (selected != null && selected.length() > 0) return selected.toString();
        String before = textBeforeCursor(1000).trim();
        return before;
    }

    /** مشاركة النص عبر Intent — يختار المستخدم تطبيق Muse من القائمة. */
    private void askMuseShare() {
        String text = textForMuse();
        if (text.isEmpty()) {
            Toast.makeText(this, "اكتب أو حدّد نصاً أولاً ثم اسأل ميوز",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        Intent share = new Intent(Intent.ACTION_SEND);
        share.setType("text/plain");
        share.putExtra(Intent.EXTRA_TEXT,
                "ميوز، ساعدني في هذا النص (صياغة أو تصحيح أو ترجمة):\n\n" + text);
        Intent chooser = Intent.createChooser(share, "اسأل ميوز عبر");
        chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(chooser);
        } catch (Exception e) {
            Toast.makeText(this, "لا يوجد تطبيق مشاركة متاح", Toast.LENGTH_SHORT).show();
        }
    }

    /**
     * إرسال بالبريد إلى عنوان يكتبه المستخدم بنفسه في الإعدادات
     * ويُحفظ على جهازه فقط — لا يوجد أي عنوان مدمج في التطبيق.
     */
    private void askMuseEmail() {
        String email = store.museEmail().trim();
        if (email.isEmpty()) {
            Toast.makeText(this,
                    "اكتب بريد ميوز أولاً في إعدادات التطبيق",
                    Toast.LENGTH_LONG).show();
            return;
        }
        String text = textForMuse();
        if (text.isEmpty()) {
            Toast.makeText(this, "اكتب أو حدّد نصاً أولاً ثم اسأل ميوز",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        Intent mail = new Intent(Intent.ACTION_SENDTO);
        mail.setData(Uri.parse("mailto:" + email));
        mail.putExtra(Intent.EXTRA_SUBJECT, "من الكيبورد الذكي");
        mail.putExtra(Intent.EXTRA_TEXT,
                "ميوز، ساعدني في هذا النص (صياغة أو تصحيح أو ترجمة):\n\n" + text);
        mail.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(mail);
        } catch (Exception e) {
            Toast.makeText(this, "لا يوجد تطبيق بريد متاح", Toast.LENGTH_SHORT).show();
        }
    }

    // ----------------------------------------------------------- الكتابة الصوتية

    private void startVoiceInput() {
        Intent intent = new Intent(this, VoiceInputActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(this, "تعذّر فتح الكتابة الصوتية", Toast.LENGTH_SHORT).show();
        }
    }

    /** النشاط الوسيط يترك النص المتعرّف عليه هنا، فنُدرجه عند عودة الكيبورد. */
    private void commitPendingVoiceText() {
        String pending = store.prefs().getString(LearningStore.KEY_PENDING_VOICE, "");
        if (pending == null || pending.isEmpty()) return;
        InputConnection ic = getCurrentInputConnection();
        if (ic != null) {
            store.prefs().edit().remove(LearningStore.KEY_PENDING_VOICE).apply();
            ic.commitText(pending + " ", 1);
            updateSuggestions();
        }
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
