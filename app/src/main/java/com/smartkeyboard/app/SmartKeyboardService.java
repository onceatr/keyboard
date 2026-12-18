package com.smartkeyboard.app;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.inputmethodservice.InputMethodService;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

/**
 * خدمة لوحة المفاتيح الذكية.
 *
 * تعرض التخطيطات العربية والإنجليزية والرموز من {@link KeyboardLayouts}،
 * واقتراحات الكلمات من {@link DictionaryEngine}، مع أزرار الحافظة والصياغة
 * الموجودة في تصميم keyboard_view.xml.
 */
public class SmartKeyboardService extends InputMethodService {

    private enum Mode { ARABIC, ENGLISH, SYMBOLS }

    private Mode mode = Mode.ARABIC;
    private boolean shift = false;
    private final DictionaryEngine dictionary = new DictionaryEngine();

    private LinearLayout keysContainer;
    private LinearLayout suggestionsContainer;

    @Override
    public View onCreateInputView() {
        View root = getLayoutInflater().inflate(R.layout.keyboard_view, null);
        keysContainer = root.findViewById(R.id.keysContainer);
        suggestionsContainer = root.findViewById(R.id.suggestionsContainer);

        TextView btnClipboard = root.findViewById(R.id.btnClipboard);
        btnClipboard.setOnClickListener(v -> pasteFromClipboard());

        TextView btnAiRewrite = root.findViewById(R.id.btnAiRewrite);
        btnAiRewrite.setOnClickListener(v ->
                Toast.makeText(this, "الصياغة بالذكاء الاصطناعي غير مفعّلة بعد", Toast.LENGTH_SHORT).show());

        renderKeyboard();
        updateSuggestions();
        return root;
    }

    @Override
    public void onStartInputView(EditorInfo info, boolean restarting) {
        super.onStartInputView(info, restarting);
        if (keysContainer != null) {
            renderKeyboard();
            updateSuggestions();
        }
    }

    @Override
    public void onUpdateSelection(int oldSelStart, int oldSelEnd,
                                  int newSelStart, int newSelEnd,
                                  int candidatesStart, int candidatesEnd) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd,
                candidatesStart, candidatesEnd);
        updateSuggestions();
    }

    // ------------------------------------------------------------------ الرسم

    private void renderKeyboard() {
        if (keysContainer == null) return;
        keysContainer.removeAllViews();

        String[][] rows;
        switch (mode) {
            case ENGLISH:
                rows = KeyboardLayouts.ENGLISH_ROWS;
                break;
            case SYMBOLS:
                rows = KeyboardLayouts.SYMBOLS_ROWS;
                break;
            case ARABIC:
            default:
                rows = KeyboardLayouts.ARABIC_ROWS;
                break;
        }

        for (String[] row : rows) {
            LinearLayout rowLayout = newRow();
            for (String key : row) {
                float weight = ("DEL".equals(key) || "SHIFT".equals(key)) ? 1.5f : 1f;
                rowLayout.addView(makeKey(displayLabel(key), weight, v -> handleKey(key)));
            }
            keysContainer.addView(rowLayout);
        }

        // الصف السفلي: رموز / لغة / مسافة / نقطة / إدخال
        LinearLayout bottom = newRow();
        bottom.addView(makeKey(mode == Mode.SYMBOLS ? "ABC" : "123", 1.2f, v -> {
            mode = (mode == Mode.SYMBOLS) ? Mode.ARABIC : Mode.SYMBOLS;
            shift = false;
            renderKeyboard();
        }));
        bottom.addView(makeKey("🌐", 1f, v -> {
            mode = (mode == Mode.ARABIC) ? Mode.ENGLISH : Mode.ARABIC;
            shift = false;
            renderKeyboard();
        }));
        bottom.addView(makeKey("مسافة", 4f, v -> commit(" ")));
        bottom.addView(makeKey(".", 1f, v -> commit(".")));
        bottom.addView(makeKey("↵", 1.2f, v -> sendEnter()));
        keysContainer.addView(bottom);
    }

    private LinearLayout newRow() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
        return row;
    }

    private TextView makeKey(String label, float weight, View.OnClickListener listener) {
        TextView key = new TextView(this);
        key.setText(label);
        key.setTextColor(Color.parseColor("#F8FAFC"));
        key.setTextSize(16);
        key.setGravity(Gravity.CENTER);
        key.setBackgroundColor(Color.parseColor("#232B3A"));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, dp(52), weight);
        params.setMargins(dp(2), dp(2), dp(2), dp(2));
        key.setLayoutParams(params);
        key.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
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

    // --------------------------------------------------------------- الإدخال

    private void handleKey(String key) {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;

        if ("DEL".equals(key)) {
            CharSequence selected = ic.getSelectedText(0);
            if (selected != null && selected.length() > 0) {
                ic.commitText("", 1);
            } else {
                ic.deleteSurroundingText(1, 0);
            }
            updateSuggestions();
            return;
        }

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

    private void sendEnter() {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        ic.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER));
        ic.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER));
        updateSuggestions();
    }

    private void pasteFromClipboard() {
        ClipboardManager clipboard =
                (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard == null || !clipboard.hasPrimaryClip()) {
            Toast.makeText(this, "الحافظة فارغة", Toast.LENGTH_SHORT).show();
            return;
        }
        ClipData clip = clipboard.getPrimaryClip();
        if (clip == null || clip.getItemCount() == 0) {
            Toast.makeText(this, "الحافظة فارغة", Toast.LENGTH_SHORT).show();
            return;
        }
        CharSequence text = clip.getItemAt(0).coerceToText(this);
        if (text == null || text.length() == 0) {
            Toast.makeText(this, "الحافظة فارغة", Toast.LENGTH_SHORT).show();
            return;
        }
        commit(text.toString());
    }

    // ------------------------------------------------------------- الاقتراحات

    private String currentWord() {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return "";
        CharSequence before = ic.getTextBeforeCursor(50, 0);
        if (before == null) return "";
        int end = before.length();
        int start = end;
        while (start > 0 && Character.isLetter(before.charAt(start - 1))) {
            start--;
        }
        return before.subSequence(start, end).toString();
    }

    private void updateSuggestions() {
        if (suggestionsContainer == null) return;
        suggestionsContainer.removeAllViews();

        String word = currentWord();
        if (word.isEmpty()) return;

        List<String> suggestions = dictionary.suggest(word, 8);
        for (String suggestion : suggestions) {
            if (suggestion.equals(word)) continue;
            TextView chip = new TextView(this);
            chip.setText(suggestion);
            chip.setTextColor(Color.parseColor("#F8FAFC"));
            chip.setTextSize(14);
            chip.setGravity(Gravity.CENTER);
            chip.setBackgroundColor(Color.parseColor("#2A3447"));
            chip.setPadding(dp(12), 0, dp(12), 0);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, dp(30));
            params.setMarginEnd(dp(6));
            chip.setLayoutParams(params);
            chip.setOnClickListener(v -> {
                InputConnection ic = getCurrentInputConnection();
                if (ic == null) return;
                String prefix = currentWord();
                if (!prefix.isEmpty()) {
                    ic.deleteSurroundingText(prefix.length(), 0);
                }
                ic.commitText(suggestion + " ", 1);
                updateSuggestions();
            });
            suggestionsContainer.addView(chip);
        }
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
