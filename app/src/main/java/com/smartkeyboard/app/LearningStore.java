package com.smartkeyboard.app;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;

/**
 * تخزين محلي فقط: إعدادات الكيبورد، الكلمات والعبارات المتعلمة،
 * وسجل الحافظة مع التثبيت. لا يغادر أي شيء الجهاز.
 */
public class LearningStore {

    public static final String PREFS = "smart_keyboard";

    public static final String KEY_THEME = "theme";           // dark/light/emerald/violet
    public static final String KEY_KEY_SIZE = "key_size";     // 0 صغير 1 متوسط 2 كبير
    public static final String KEY_NUMBER_ROW = "number_row";
    public static final String KEY_VIBRATION = "vibration";
    public static final String KEY_ONE_HAND = "one_hand";     // 0 إيقاف 1 يمين 2 يسار
    public static final String KEY_LEARNING = "learning";
    public static final String KEY_ANIMATION = "animation";
    public static final String KEY_GLASS = "glass";
    public static final String KEY_MUSE_EMAIL = "muse_email";
    public static final String KEY_PENDING_VOICE = "pending_voice_text";

    private static final String KEY_WORDS = "learned_words";
    private static final String KEY_BIGRAMS = "learned_bigrams";
    private static final String KEY_CLIP_HISTORY = "clip_history";
    private static final String KEY_CLIP_PINNED = "clip_pinned";
    private static final int MAX_CLIP_HISTORY = 20;
    private static final int MAX_LEARNED_WORDS = 2000;

    private final SharedPreferences prefs;

    public LearningStore(Context context) {
        prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public SharedPreferences prefs() {
        return prefs;
    }

    // ------------------------------------------------------------- الإعدادات

    public String theme() {
        return prefs.getString(KEY_THEME, "dark");
    }

    public int keySize() {
        return prefs.getInt(KEY_KEY_SIZE, 1);
    }

    public boolean numberRow() {
        return prefs.getBoolean(KEY_NUMBER_ROW, true);
    }

    public boolean vibration() {
        return prefs.getBoolean(KEY_VIBRATION, true);
    }

    public int oneHand() {
        return prefs.getInt(KEY_ONE_HAND, 0);
    }

    public boolean learningEnabled() {
        return prefs.getBoolean(KEY_LEARNING, true);
    }

    public boolean animationEnabled() {
        return prefs.getBoolean(KEY_ANIMATION, true);
    }

    public boolean glassEnabled() {
        return prefs.getBoolean(KEY_GLASS, true);
    }

    public String museEmail() {
        return prefs.getString(KEY_MUSE_EMAIL, "");
    }

    // --------------------------------------------------------------- التعلّم

    /** تعلّم كلمة وعبارتها مع الكلمة السابقة لها. */
    public void learn(String word, String previousWord) {
        if (word == null) return;
        String w = word.trim();
        if (w.length() < 2 || w.length() > 30) return;
        try {
            JSONObject words = new JSONObject(prefs.getString(KEY_WORDS, "{}"));
            if (words.length() >= MAX_LEARNED_WORDS && !words.has(w)) return;
            words.put(w, words.optInt(w, 0) + 1);
            SharedPreferences.Editor editor = prefs.edit().putString(KEY_WORDS, words.toString());

            if (previousWord != null && previousWord.trim().length() >= 2) {
                String prev = previousWord.trim();
                JSONObject bigrams = new JSONObject(prefs.getString(KEY_BIGRAMS, "{}"));
                JSONObject next = bigrams.optJSONObject(prev);
                if (next == null) next = new JSONObject();
                next.put(w, next.optInt(w, 0) + 1);
                bigrams.put(prev, next);
                editor.putString(KEY_BIGRAMS, bigrams.toString());
            }
            editor.apply();
        } catch (JSONException ignored) {
            // بيانات تالفة: نتجاهل ولا نعطّل الكتابة
        }
    }

    /** كلمات متعلمة تبدأ بالبادئة، الأكثر استخداماً أولاً. */
    public List<String> learnedSuggestions(String prefix, int limit) {
        List<String> out = new ArrayList<>();
        if (prefix == null || prefix.isEmpty()) return out;
        try {
            JSONObject words = new JSONObject(prefs.getString(KEY_WORDS, "{}"));
            String key = DictionaryEngine.normalize(prefix);
            List<String[]> scored = new ArrayList<>();
            Iterator<String> it = words.keys();
            while (it.hasNext()) {
                String w = it.next();
                String nw = DictionaryEngine.normalize(w);
                if (nw.startsWith(key) && !nw.equals(key)) {
                    scored.add(new String[]{w, String.valueOf(words.optInt(w, 0))});
                }
            }
            Collections.sort(scored, (a, b) ->
                    Integer.parseInt(b[1]) - Integer.parseInt(a[1]));
            for (String[] s : scored) {
                if (out.size() >= limit) break;
                out.add(s[0]);
            }
        } catch (JSONException ignored) {
        }
        return out;
    }

    /** اقتراح الكلمة التالية بناءً على عبارات المستخدم السابقة. */
    public List<String> nextWords(String previousWord, int limit) {
        List<String> out = new ArrayList<>();
        if (previousWord == null || previousWord.trim().isEmpty()) return out;
        try {
            JSONObject bigrams = new JSONObject(prefs.getString(KEY_BIGRAMS, "{}"));
            JSONObject next = bigrams.optJSONObject(previousWord.trim());
            if (next == null) return out;
            List<String[]> scored = new ArrayList<>();
            Iterator<String> it = next.keys();
            while (it.hasNext()) {
                String w = it.next();
                scored.add(new String[]{w, String.valueOf(next.optInt(w, 0))});
            }
            Collections.sort(scored, (a, b) ->
                    Integer.parseInt(b[1]) - Integer.parseInt(a[1]));
            for (String[] s : scored) {
                if (out.size() >= limit) break;
                out.add(s[0]);
            }
        } catch (JSONException ignored) {
        }
        return out;
    }

    public void clearLearned() {
        prefs.edit().remove(KEY_WORDS).remove(KEY_BIGRAMS).apply();
    }

    // -------------------------------------------------------------- الحافظة

    public void recordClipboard(String text) {
        if (text == null) return;
        String t = text.trim();
        if (t.isEmpty() || t.length() > 2000) return;
        try {
            JSONArray history = new JSONArray(prefs.getString(KEY_CLIP_HISTORY, "[]"));
            JSONArray updated = new JSONArray();
            updated.put(t);
            for (int i = 0; i < history.length() && updated.length() < MAX_CLIP_HISTORY; i++) {
                String item = history.optString(i, "");
                if (!item.isEmpty() && !item.equals(t)) updated.put(item);
            }
            prefs.edit().putString(KEY_CLIP_HISTORY, updated.toString()).apply();
        } catch (JSONException ignored) {
        }
    }

    public List<String> clipboardHistory() {
        return readArray(KEY_CLIP_HISTORY);
    }

    public List<String> clipboardPinned() {
        return readArray(KEY_CLIP_PINNED);
    }

    public boolean isPinned(String text) {
        return clipboardPinned().contains(text);
    }

    /** تثبيت عنصر أو إلغاء تثبيته. يعيد الحالة الجديدة. */
    public boolean togglePin(String text) {
        try {
            JSONArray pinned = new JSONArray(prefs.getString(KEY_CLIP_PINNED, "[]"));
            JSONArray updated = new JSONArray();
            boolean found = false;
            for (int i = 0; i < pinned.length(); i++) {
                String item = pinned.optString(i, "");
                if (item.equals(text)) {
                    found = true;
                } else if (!item.isEmpty()) {
                    updated.put(item);
                }
            }
            if (!found) {
                JSONArray withNew = new JSONArray();
                withNew.put(text);
                for (int i = 0; i < updated.length(); i++) withNew.put(updated.optString(i));
                updated = withNew;
            }
            prefs.edit().putString(KEY_CLIP_PINNED, updated.toString()).apply();
            return !found;
        } catch (JSONException e) {
            return false;
        }
    }

    public void clearClipboard() {
        prefs.edit().remove(KEY_CLIP_HISTORY).remove(KEY_CLIP_PINNED).apply();
    }

    private List<String> readArray(String key) {
        List<String> out = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(prefs.getString(key, "[]"));
            for (int i = 0; i < arr.length(); i++) {
                String item = arr.optString(i, "");
                if (!item.isEmpty()) out.add(item);
            }
        } catch (JSONException ignored) {
        }
        return out;
    }
}
