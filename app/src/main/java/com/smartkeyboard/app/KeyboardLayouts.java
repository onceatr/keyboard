package com.smartkeyboard.app;

import java.util.HashMap;
import java.util.Map;

/**
 * تخطيطات الكيبورد والقوالب والاختصارات.
 *
 * الصفوف العربية مكتوبة بترتيبها المنطقي المعتاد (ض أولاً)، والخدمة تعكسها
 * عند العرض فتظهر «ض» أقصى اليمين و«د» أقصى اليسار كما في الكيبورد العربي
 * المعتاد، ويظهر الحذف أقصى اليسار في الصف السفلي.
 */
public class KeyboardLayouts {

    public static final String[] NUMBER_ROW = {
            "1", "2", "3", "4", "5", "6", "7", "8", "9", "0"
    };

    public static final String[][] ARABIC_ROWS = {
            {"ض", "ص", "ث", "ق", "ف", "غ", "ع", "ه", "خ", "ح", "ج", "د"},
            {"ش", "س", "ي", "ب", "ل", "ا", "ت", "ن", "م", "ك", "ط", "ذ"},
            {"ئ", "ء", "ؤ", "ر", "لا", "ى", "ة", "و", "ز", "ظ", "DEL"}
    };

    public static final String[][] ENGLISH_ROWS = {
            {"q", "w", "e", "r", "t", "y", "u", "i", "o", "p"},
            {"a", "s", "d", "f", "g", "h", "j", "k", "l"},
            {"SHIFT", "z", "x", "c", "v", "b", "n", "m", "DEL"}
    };

    public static final String[][] SYMBOLS_ROWS = {
            {"1", "2", "3", "4", "5", "6", "7", "8", "9", "0"},
            {"@", "#", "$", "%", "&", "-", "+", "(", ")", "/"},
            {"*", "\"", "'", ":", ";", "!", "?", "،", "؟", "DEL"}
    };

    public static final String[][] EMOJI_ROWS = {
            {"😀", "😂", "🥰", "😍", "🤔", "😎", "😢", "😡", "👍", "👏"},
            {"🙏", "💪", "🔥", "✨", "🎉", "❤️", "💚", "⭐", "🌙", "☀️"},
            {"🍔", "☕", "🚗", "🏠", "📱", "💰", "🛒", "📦", "✅", "❌"}
    };

    /** بدائل الحروف عند الضغط المطوّل. */
    private static final Map<String, String[]> ALTERNATIVES = new HashMap<>();

    static {
        ALTERNATIVES.put("ا", new String[]{"أ", "إ", "آ", "ٱ"});
        ALTERNATIVES.put("ه", new String[]{"ة", "هٰ"});
        ALTERNATIVES.put("ي", new String[]{"ى", "ئ", "يٰ"});
        ALTERNATIVES.put("و", new String[]{"ؤ", "وٰ"});
        ALTERNATIVES.put("د", new String[]{"ذ"});
        ALTERNATIVES.put("ذ", new String[]{"د"});
        ALTERNATIVES.put("ت", new String[]{"ة", "ث"});
        ALTERNATIVES.put("س", new String[]{"ش", "ص"});
        ALTERNATIVES.put("ص", new String[]{"ض", "س"});
        ALTERNATIVES.put("ط", new String[]{"ظ"});
        ALTERNATIVES.put("ظ", new String[]{"ط"});
        ALTERNATIVES.put("ع", new String[]{"غ"});
        ALTERNATIVES.put("غ", new String[]{"ع"});
        ALTERNATIVES.put("ح", new String[]{"خ", "ج"});
        ALTERNATIVES.put("خ", new String[]{"ح", "ج"});
        ALTERNATIVES.put("ج", new String[]{"ح", "خ"});
        ALTERNATIVES.put("ر", new String[]{"ز"});
        ALTERNATIVES.put("ز", new String[]{"ر"});
        ALTERNATIVES.put("ب", new String[]{"پ", "ن"});
        ALTERNATIVES.put("ف", new String[]{"ڤ"});
        ALTERNATIVES.put("ك", new String[]{"گ"});
        ALTERNATIVES.put("ء", new String[]{"ؤ", "ئ"});
        ALTERNATIVES.put("ة", new String[]{"ه"});
        ALTERNATIVES.put("ى", new String[]{"ي"});
        ALTERNATIVES.put("لا", new String[]{"لأ", "لإ", "لآ"});
        ALTERNATIVES.put("e", new String[]{"é", "è", "ê", "ë"});
        ALTERNATIVES.put("a", new String[]{"à", "á", "â", "ä"});
        ALTERNATIVES.put("o", new String[]{"ò", "ó", "ô", "ö"});
        ALTERNATIVES.put("u", new String[]{"ù", "ú", "û", "ü"});
        ALTERNATIVES.put("i", new String[]{"ì", "í", "î", "ï"});
        ALTERNATIVES.put("c", new String[]{"ç"});
        ALTERNATIVES.put("n", new String[]{"ñ"});
        ALTERNATIVES.put(".", new String[]{"،", "؟", "!", "…"});
        ALTERNATIVES.put("؟", new String[]{"?", "؟؟"});
        ALTERNATIVES.put("!", new String[]{"‼️", "⁉️"});
    }

    /**
     * Flick لأسفل على حرف الصف العلوي = رقم/رمز دون تبديل التخطيط.
     * العربية: ض=1 ص=2 ث=3 ق=4 ف=5 غ=6 ع=7 ه=8 خ=9 ح=0، والإنجليزية q..p = 1..0.
     */
    private static final Map<String, String> FLICK = new HashMap<>();

    static {
        String[] arabicTop = {"ض","ص","ث","ق","ف","غ","ع","ه","خ","ح"};
        String[] englishTop = {"q","w","e","r","t","y","u","i","o","p"};
        String[] digits = {"1","2","3","4","5","6","7","8","9","0"};
        for (int i = 0; i < digits.length; i++) {
            FLICK.put(arabicTop[i], digits[i]);
            FLICK.put(englishTop[i], digits[i]);
        }
        FLICK.put("ج", "@"); FLICK.put("د", "#");
        FLICK.put("ش", "!"); FLICK.put("س", "؟");
        FLICK.put("ي", "،"); FLICK.put("ب", ".");
        FLICK.put("ل", "-"); FLICK.put("ا", "_");
        FLICK.put("ت", "("); FLICK.put("ن", ")");
        FLICK.put("م", "/"); FLICK.put("ك", ":");
        FLICK.put("ط", ";"); FLICK.put("ذ", "\"");
    }

    public static String flickFor(String key) {
        return key == null ? null : FLICK.get(key.toLowerCase(java.util.Locale.ROOT));
    }

    public static String[] alternativesFor(String key) {
        if (key == null) return null;
        String[] alt = ALTERNATIVES.get(key);
        if (alt == null && key.length() == 1) {
            alt = ALTERNATIVES.get(key.toLowerCase());
        }
        return alt;
    }

    /** قوالب ذكية جاهزة: {العنوان، النص}. دون أي بيانات شخصية. */
    public static final String[][] TEMPLATES = {
            {"ترحيب", "أهلاً وسهلاً بك، كيف أقدر أساعدك اليوم؟"},
            {"سلام", "السلام عليكم ورحمة الله وبركاته"},
            {"صباح", "صباح الخير، أتمنى لك يوماً سعيداً"},
            {"مساء", "مساء الخير، أتمنى لك أمسية طيبة"},
            {"شكر", "شكراً جزيلاً لك، ممتن لتعاونك"},
            {"استلام طلب", "تم استلام طلبك بنجاح، وسنبدأ بتجهيزه الآن"},
            {"تأكيد طلب", "طلبك مؤكد، وسنعلمك عند خروجه للتوصيل"},
            {"في الطريق", "طلبك في الطريق إليك الآن، شكراً لانتظارك"},
            {"اعتذار تأخير", "نعتذر عن التأخير، ونعمل على إتمام طلبك في أسرع وقت"},
            {"موعد", "هل يناسبك أن نحدد موعداً غداً في الوقت الذي تفضّله؟"},
            {"متابعة", "أردت فقط المتابعة معك بخصوص موضوعنا السابق"},
            {"وداع", "سعدت بالحديث معك، إلى اللقاء قريباً"}
    };

    /**
     * اختصارات نصية: كتابة المفتاح ثم مسافة تستبدله بالنص الكامل.
     * المفاتيح مختارة بحيث لا تصطدم بكلمات عادية أثناء الكتابة.
     */
    public static final Map<String, String> SHORTCUTS = new HashMap<>();

    static {
        SHORTCUTS.put("سلامم", "السلام عليكم ورحمة الله وبركاته");
        SHORTCUTS.put("شكراا", "شكراً جزيلاً لك");
        SHORTCUTS.put("اهلاا", "أهلاً وسهلاً بك، كيف أقدر أساعدك اليوم؟");
        SHORTCUTS.put("طلبكك", "تم استلام طلبك بنجاح، وسنبدأ بتجهيزه الآن");
        SHORTCUTS.put("توصيلل", "طلبك في الطريق إليك الآن، شكراً لانتظارك");
        SHORTCUTS.put("اعتذارر", "نعتذر عن التأخير، ونعمل على إتمام طلبك في أسرع وقت");
        SHORTCUTS.put("صباحح", "صباح الخير، أتمنى لك يوماً سعيداً");
        SHORTCUTS.put("مساءا", "مساء الخير، أتمنى لك أمسية طيبة");
    }
}
