package com.smartkeyboard.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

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
    public static final String KEY_DIALECT = "dialect";
    public static final String KEY_ARABIC_LAYOUT = "arabic_layout"; // standard101/mirrored
    public static final String KEY_GLIDE = "glide_typing";
    public static final String KEY_FLICK = "flick_numbers";
    public static final String KEY_AUTOCORRECT = "autocorrect";
    public static final String KEY_FRANCO = "franco";
    public static final String KEY_PHOTO_THEME = "photo_theme_path";
    public static final String KEY_DRIVE_ENABLED = "drive_backup_enabled";
    public static final String KEY_CUSTOM_TEMPLATES = "custom_templates";
    public static final String KEY_CUSTOM_SHORTCUTS = "custom_shortcuts";

    private static final String KEY_WORDS = "learned_words";
    private static final String KEY_BIGRAMS = "learned_bigrams";
    private static final String KEY_CLIP_HISTORY = "clip_history";
    private static final String KEY_CLIP_PINNED = "clip_pinned";
    private static final int MAX_CLIP_HISTORY = 20;
    private static final int MAX_LEARNED_WORDS = 2000;

    private final SharedPreferences prefs;
    // كتابات التعلّم مجمّعة في الذاكرة وتُحفظ بعد ثوانٍ أو عند الإخفاء،
    // فلا كتابة قرص عند كل كلمة.
    private JSONObject wordsCache;
    private JSONObject bigramsCache;
    private boolean learnDirty = false;
    private final Handler flushHandler = new Handler(Looper.getMainLooper());
    private final Runnable flushRunnable = this::flushLearned;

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
        return prefs.getInt(KEY_KEY_SIZE, 2); // الافتراضي كبير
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

    /** اتجاه الصفوف العربية: القياسي 101 افتراضياً (ض يساراً والحذف يميناً). */
    public String arabicLayout() {
        return prefs.getString(KEY_ARABIC_LAYOUT, "standard101");
    }

    public String dialect() {
        return prefs.getString(KEY_DIALECT, "فصحى");
    }

    public boolean glideEnabled() {
        return prefs.getBoolean(KEY_GLIDE, true);
    }

    public boolean flickEnabled() {
        return prefs.getBoolean(KEY_FLICK, true);
    }

    public boolean autocorrectEnabled() {
        return prefs.getBoolean(KEY_AUTOCORRECT, true);
    }

    public boolean francoEnabled() {
        return prefs.getBoolean(KEY_FRANCO, true);
    }

    public String photoThemePath() {
        return prefs.getString(KEY_PHOTO_THEME, "");
    }

    public boolean driveEnabled() {
        return prefs.getBoolean(KEY_DRIVE_ENABLED, false);
    }

    /** قوالب المستخدم الخاصة: قائمة {العنوان، النص}. */
    public List<String[]> customTemplates() {
        List<String[]> out = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(prefs.getString(KEY_CUSTOM_TEMPLATES, "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o != null) out.add(new String[]{o.optString("t"), o.optString("x")});
            }
        } catch (JSONException ignored) {
        }
        return out;
    }

    public void addCustomTemplate(String title, String text) {
        try {
            JSONArray arr = new JSONArray(prefs.getString(KEY_CUSTOM_TEMPLATES, "[]"));
            JSONObject o = new JSONObject();
            o.put("t", title);
            o.put("x", text);
            arr.put(o);
            prefs.edit().putString(KEY_CUSTOM_TEMPLATES, arr.toString()).apply();
        } catch (JSONException ignored) {
        }
    }

    /** اختصارات المستخدم الخاصة: مفتاح ← نص كامل. */
    public java.util.Map<String, String> customShortcuts() {
        java.util.Map<String, String> out = new java.util.HashMap<>();
        try {
            JSONObject obj = new JSONObject(prefs.getString(KEY_CUSTOM_SHORTCUTS, "{}"));
            Iterator<String> it = obj.keys();
            while (it.hasNext()) {
                String k = it.next();
                out.put(k, obj.optString(k, ""));
            }
        } catch (JSONException ignored) {
        }
        return out;
    }

    public void addCustomShortcut(String key, String text) {
        try {
            JSONObject obj = new JSONObject(prefs.getString(KEY_CUSTOM_SHORTCUTS, "{}"));
            obj.put(key, text);
            prefs.edit().putString(KEY_CUSTOM_SHORTCUTS, obj.toString()).apply();
        } catch (JSONException ignored) {
        }
    }

    // --------------------------------------------------------------- التعلّم

    private JSONObject words() {
        if (wordsCache == null) {
            try {
                wordsCache = new JSONObject(prefs.getString(KEY_WORDS, "{}"));
            } catch (JSONException e) {
                wordsCache = new JSONObject();
            }
        }
        return wordsCache;
    }

    private JSONObject bigrams() {
        if (bigramsCache == null) {
            try {
                bigramsCache = new JSONObject(prefs.getString(KEY_BIGRAMS, "{}"));
            } catch (JSONException e) {
                bigramsCache = new JSONObject();
            }
        }
        return bigramsCache;
    }

    /** حفظ التعلّم المجمّع إلى القرص (يُستدعى عند إخفاء الكيبورد أيضاً). */
    public void flushLearned() {
        flushHandler.removeCallbacks(flushRunnable);
        if (!learnDirty) return;
        learnDirty = false;
        SharedPreferences.Editor editor = prefs.edit();
        if (wordsCache != null) editor.putString(KEY_WORDS, wordsCache.toString());
        if (bigramsCache != null) editor.putString(KEY_BIGRAMS, bigramsCache.toString());
        editor.apply();
    }

    private void markLearnDirty() {
        learnDirty = true;
        flushHandler.removeCallbacks(flushRunnable);
        flushHandler.postDelayed(flushRunnable, 3000);
    }

    /**
     * تعلّم كلمة وعبارتها مع الكلمة السابقة لها.
     * قائمة منع صارمة: لا بريد ولا روابط ولا أرقام طويلة/OTP ولا رموز.
     */
    public void learn(String word, String previousWord) {
        if (!ArabicTools.isLearnable(word)) return;
        String w = word.trim();
        try {
            JSONObject words = words();
            if (words.length() >= MAX_LEARNED_WORDS && !words.has(w)) return;
            words.put(w, words.optInt(w, 0) + 1);
            if (ArabicTools.isLearnable(previousWord)) {
                String prev = previousWord.trim();
                JSONObject bigrams = bigrams();
                if (bigrams.length() < MAX_LEARNED_WORDS || bigrams.has(prev)) {
                    JSONObject next = bigrams.optJSONObject(prev);
                    if (next == null) next = new JSONObject();
                    if (next.length() < 50 || next.has(w)) {
                        next.put(w, next.optInt(w, 0) + 1);
                        bigrams.put(prev, next);
                    }
                }
            }
            markLearnDirty();
        } catch (JSONException ignored) {
            // بيانات تالفة: نتجاهل ولا نعطّل الكتابة
        }
    }

    /** كلمات متعلمة تبدأ بالبادئة، الأكثر استخداماً أولاً. */
    public List<String> learnedSuggestions(String prefix, int limit) {
        List<String> out = new ArrayList<>();
        if (prefix == null || prefix.isEmpty()) return out;
        JSONObject words = words();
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
        return out;
    }

    /** اقتراح الكلمة التالية بناءً على عبارات المستخدم السابقة. */
    public List<String> nextWords(String previousWord, int limit) {
        List<String> out = new ArrayList<>();
        if (previousWord == null || previousWord.trim().isEmpty()) return out;
        JSONObject next = bigrams().optJSONObject(previousWord.trim());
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
        return out;
    }

    public void clearLearned() {
        flushHandler.removeCallbacks(flushRunnable);
        learnDirty = false;
        wordsCache = new JSONObject();
        bigramsCache = new JSONObject();
        prefs.edit().remove(KEY_WORDS).remove(KEY_BIGRAMS).apply();
    }

    // ------------------------------------------------- النسخ الاحتياطي والتصدير

    /**
     * بيانات النسخة الاحتياطية: الإعدادات والكلمات المتعلمة والقوالب
     * والاختصارات فقط. لا حافظة، لا نصوص مكتوبة، لا بريد ميوز، لا صورة ثيم.
     */
    public JSONObject exportData() throws JSONException {
        flushLearned();
        JSONObject root = new JSONObject();
        root.put("app", "smart-keyboard");
        root.put("version", 1);
        JSONObject settings = new JSONObject();
        settings.put(KEY_THEME, theme());
        settings.put(KEY_KEY_SIZE, keySize());
        settings.put(KEY_NUMBER_ROW, numberRow());
        settings.put(KEY_VIBRATION, vibration());
        settings.put(KEY_ONE_HAND, oneHand());
        settings.put(KEY_LEARNING, learningEnabled());
        settings.put(KEY_ANIMATION, animationEnabled());
        settings.put(KEY_GLASS, glassEnabled());
        settings.put(KEY_DIALECT, dialect());
        settings.put(KEY_ARABIC_LAYOUT, arabicLayout());
        settings.put(KEY_GLIDE, glideEnabled());
        settings.put(KEY_FLICK, flickEnabled());
        settings.put(KEY_AUTOCORRECT, autocorrectEnabled());
        settings.put(KEY_FRANCO, francoEnabled());
        root.put("settings", settings);
        root.put("learned_words", words());
        root.put("learned_bigrams", bigrams());
        root.put("custom_templates",
                new JSONArray(prefs.getString(KEY_CUSTOM_TEMPLATES, "[]")));
        root.put("custom_shortcuts",
                new JSONObject(prefs.getString(KEY_CUSTOM_SHORTCUTS, "{}")));
        return root;
    }

    /** استعادة انتقائية: إعدادات/تعلّم/قوالب/اختصارات. الحافظة لا تُمس. */
    public void importData(JSONObject root) throws JSONException {
        if (!"smart-keyboard".equals(root.optString("app"))) {
            throw new JSONException("ليست نسخة كيبورد ذكي");
        }
        JSONObject settings = root.optJSONObject("settings");
        SharedPreferences.Editor editor = prefs.edit();
        if (settings != null) {
            if (settings.has(KEY_THEME)) editor.putString(KEY_THEME, settings.optString(KEY_THEME, "dark"));
            if (settings.has(KEY_KEY_SIZE)) editor.putInt(KEY_KEY_SIZE, settings.optInt(KEY_KEY_SIZE, 2));
            if (settings.has(KEY_NUMBER_ROW)) editor.putBoolean(KEY_NUMBER_ROW, settings.optBoolean(KEY_NUMBER_ROW, true));
            if (settings.has(KEY_VIBRATION)) editor.putBoolean(KEY_VIBRATION, settings.optBoolean(KEY_VIBRATION, true));
            if (settings.has(KEY_ONE_HAND)) editor.putInt(KEY_ONE_HAND, settings.optInt(KEY_ONE_HAND, 0));
            if (settings.has(KEY_LEARNING)) editor.putBoolean(KEY_LEARNING, settings.optBoolean(KEY_LEARNING, true));
            if (settings.has(KEY_ANIMATION)) editor.putBoolean(KEY_ANIMATION, settings.optBoolean(KEY_ANIMATION, true));
            if (settings.has(KEY_GLASS)) editor.putBoolean(KEY_GLASS, settings.optBoolean(KEY_GLASS, true));
            if (settings.has(KEY_DIALECT)) editor.putString(KEY_DIALECT, settings.optString(KEY_DIALECT, "فصحى"));
            if (settings.has(KEY_ARABIC_LAYOUT)) editor.putString(KEY_ARABIC_LAYOUT, settings.optString(KEY_ARABIC_LAYOUT, "standard101"));
            if (settings.has(KEY_GLIDE)) editor.putBoolean(KEY_GLIDE, settings.optBoolean(KEY_GLIDE, true));
            if (settings.has(KEY_FLICK)) editor.putBoolean(KEY_FLICK, settings.optBoolean(KEY_FLICK, true));
            if (settings.has(KEY_AUTOCORRECT)) editor.putBoolean(KEY_AUTOCORRECT, settings.optBoolean(KEY_AUTOCORRECT, true));
            if (settings.has(KEY_FRANCO)) editor.putBoolean(KEY_FRANCO, settings.optBoolean(KEY_FRANCO, true));
        }
        JSONObject words = root.optJSONObject("learned_words");
        JSONObject bigrams = root.optJSONObject("learned_bigrams");
        if (words != null) {
            wordsCache = words;
            editor.putString(KEY_WORDS, words.toString());
        }
        if (bigrams != null) {
            bigramsCache = bigrams;
            editor.putString(KEY_BIGRAMS, bigrams.toString());
        }
        JSONArray templates = root.optJSONArray("custom_templates");
        if (templates != null) editor.putString(KEY_CUSTOM_TEMPLATES, templates.toString());
        JSONObject shortcuts = root.optJSONObject("custom_shortcuts");
        if (shortcuts != null) editor.putString(KEY_CUSTOM_SHORTCUTS, shortcuts.toString());
        learnDirty = false;
        editor.apply();
    }

    /** حذف كل البيانات المحلية نهائياً (إعدادات وتعلّم وحافظة وقوالب). */
    public void clearAllData() {
        flushHandler.removeCallbacks(flushRunnable);
        learnDirty = false;
        wordsCache = null;
        bigramsCache = null;
        prefs.edit().clear().apply();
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
