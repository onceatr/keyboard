package com.smartkeyboard.app;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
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

import java.util.ArrayList;
import java.util.List;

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
    private boolean privateMode = false;
    private boolean windowShown = false;
    private boolean panelOpen = false;
    private long lastSpaceTime = 0;

    private DictionaryEngine dictionary;
    private LearningStore store;
    private ClipboardManager clipboardManager;
    private ClipboardManager.OnPrimaryClipChangedListener clipListener;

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
        dictionary = new DictionaryEngine();
        store = new LearningStore(this);
        clipboardManager = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        clipListener = () -> {
            // نسجّل الحافظة فقط أثناء ظهور الكيبورد وخارج الوضع الخاص
            if (!windowShown || privateMode) return;
            String text = currentClipText();
            if (text != null) store.recordClipboard(text);
        };
        if (clipboardManager != null) {
            clipboardManager.addPrimaryClipChangedListener(clipListener);
        }
    }

    @Override
    public void onDestroy() {
        if (clipboardManager != null && clipListener != null) {
            clipboardManager.removePrimaryClipChangedListener(clipListener);
        }
        stopRepeatDelete();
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

        for (TextView b : new TextView[]{btnAsk, btnTemplates, btnClipboard,
                btnEmoji, btnVoice}) {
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
        boolean noLearning = (info.imeOptions & EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING) != 0;
        boolean noSuggestions = (type & InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS) != 0;
        return password || noLearning || noSuggestions;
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
            rootView.setBackground(glassEnabled
                    ? gradient(colorBg, colorBgEnd, GradientDrawable.Orientation.TOP_BOTTOM)
                    : solid(colorBg));
            View bar = rootView.findViewById(R.id.topBar);
            if (bar != null) {
                bar.setBackground(glassEnabled
                        ? glassDrawable(colorBar, 0)
                        : solid(colorBar));
            }
            int[] buttonIds = {R.id.btnAskMuse, R.id.btnTemplates, R.id.btnClipboard,
                    R.id.btnEmoji, R.id.btnVoice};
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

    private int keyHeight() {
        switch (store.keySize()) {
            case 0: return 46;
            case 2: return 58;
            default: return 52;
        }
    }

    // ------------------------------------------------------------------ الرسم

    private void renderKeyboard() {
        if (keysContainer == null) return;
        panelOpen = false;
        keysContainer.removeAllViews();
        applyOneHandPadding();

        if (mode != Mode.EMOJI && store.numberRow()) {
            LinearLayout numRow = newRow();
            for (String n : KeyboardLayouts.NUMBER_ROW) {
                numRow.addView(makeKey(n, 1f, keyHeight() - 14, false));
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
                // الاتجاه المعتاد: ض أقصى اليمين، د والحذف أقصى اليسار
                reverseRows = true;
                break;
        }

        for (String[] row : rows) {
            LinearLayout rowLayout = newRow();
            if (reverseRows) {
                for (int i = row.length - 1; i >= 0; i--) {
                    rowLayout.addView(makeKey(row[i], keyWeight(row[i]), keyHeight(), isAccentKey(row[i])));
                }
            } else {
                for (String key : row) {
                    rowLayout.addView(makeKey(key, keyWeight(key), keyHeight(), isAccentKey(key)));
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
                renderKeyboard();
            }));
            bottom.addView(makeActionKey("🌐", 1f, v -> {
                mode = (mode == Mode.ARABIC) ? Mode.ENGLISH : Mode.ARABIC;
                shift = false;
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
        key.setTextSize(16);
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

    /** مفتاح حرف/رقم/رمز عادي مع بدائل بالضغط المطوّل. */
    private TextView makeKey(String label, float weight, int heightDp, boolean accent) {
        TextView key = baseKey(displayLabel(label), weight, heightDp, accent);
        if ("DEL".equals(label)) {
            attachDeleteTouch(key);
            return key;
        }
        attachPressAnimation(key);
        key.setOnClickListener(v -> {
            haptic(v);
            handleKey(label);
        });
        String[] alternatives = KeyboardLayouts.alternativesFor(label);
        if (alternatives != null && alternatives.length > 0) {
            key.setOnLongClickListener(v -> {
                haptic(v);
                showAlternatives(label, alternatives);
                return true;
            });
        }
        return key;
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
        if ("SHIFT".equals(key)) return shift ? "⬆" : "⇧";
        if (mode == Mode.ENGLISH && shift && key.length() == 1) return key.toUpperCase();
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
            shift = !shift;
            renderKeyboard();
            return;
        }
        String text = key;
        if (mode == Mode.ENGLISH && shift && key.length() == 1) {
            text = key.toUpperCase();
            shift = false;
            renderKeyboard();
        }
        commit(text);
    }

    private void commit(String text) {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        ic.commitText(text, 1);
        updateSuggestions();
    }

    private void commitSpace() {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;

        String word = currentWord();
        // اختصارات نصية: استبدال المفتاح بالنص الكامل
        String expansion = KeyboardLayouts.SHORTCUTS.get(word);
        if (expansion != null) {
            ic.deleteSurroundingText(word.length(), 0);
            ic.commitText(expansion + " ", 1);
            updateSuggestions();
            return;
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
        chip.setTextSize(14);
        chip.setGravity(Gravity.CENTER);
        int radius = glassEnabled ? 15 : 8;
        chip.setBackground(drawableFor(colorChip, radius));
        chip.setTag(encodeTag(colorChip, radius));
        chip.setPadding(dp(12), 0, dp(12), 0);
        LinearLayout.LayoutParams params =
                new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(30));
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
