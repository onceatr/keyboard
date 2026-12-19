package com.smartkeyboard.app;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * أدوات عربية محلية: تشكيل، تصحيح همزات وتاء مربوطة، لهجات، فرانكو،
 * بحث إيموجي بالعربي، حاسبة، وكشف أرقام الهاتف/الروابط/البريد.
 * كل شيء يعمل على الجهاز دون إنترنت.
 */
public class ArabicTools {

    // ------------------------------------------------------------- التشكيل

    /** علامات التشكيل: {الرمز، الاسم}. تُدرج بعد الحرف مباشرة. */
    public static final String[][] DIACRITICS = {
            {"\u064E", "فتحة"}, {"\u064F", "ضمة"}, {"\u0650", "كسرة"},
            {"\u0652", "سكون"}, {"\u0651", "شدّة"}, {"\u064B", "تنوين فتح"},
            {"\u064C", "تنوين ضم"}, {"\u064D", "تنوين كسر"}, {"\u0640", "تطويل ـ"},
            {"\u0670", "ألف خنجرية"}, {"\u0654", "همزة فوق"}, {"\u0655", "همزة تحت"}
    };

    /** عبارات مشكولة جاهزة (تشكيل يدوي موثوق، لا ادعاء تشكيل آلي كامل). */
    public static final String[][] VOCALIZED = {
            {"السلام", "السَّلَامُ عَلَيْكُمْ وَرَحْمَةُ اللهِ وَبَرَكَاتُهُ"},
            {"بسم الله", "بِسْمِ اللهِ الرَّحْمَٰنِ الرَّحِيمِ"},
            {"الحمد لله", "الْحَمْدُ لِلَّهِ رَبِّ الْعَالَمِينَ"},
            {"إن شاء الله", "إِنْ شَاءَ اللهُ"},
            {"ما شاء الله", "مَا شَاءَ اللهُ"},
            {"بارك الله فيك", "بَارَكَ اللهُ فِيكَ"},
            {"جزاك الله خيراً", "جَزَاكَ اللهُ خَيْرًا"},
            {"صباح الخير", "صَبَاحُ الْخَيْرِ"},
            {"مساء الخير", "مَسَاءُ الْخَيْرِ"}
    };

    // ------------------------------------------- همزات وتاء مربوطة وأخطاء شائعة

    private static final Map<String, String> SPELLING_FIXES = new HashMap<>();

    static {
        String[][] pairs = {
                {"انشاء", "إنشاء"}, {"ان شاء", "إن شاء"}, {"انشاءالله", "إن شاء الله"},
                {"ماشاءالله", "ما شاء الله"}, {"الحمدلله", "الحمد لله"},
                {"اذا", "إذا"}, {"الى", "إلى"}, {"الا", "إلا"}, {"اما", "أما"},
                {"ان", "إن"}, {"انه", "إنه"}, {"انها", "إنها"}, {"انت", "أنت"},
                {"انا", "أنا"}, {"ايضا", "أيضاً"}, {"اولا", "أولاً"}, {"اخيرا", "أخيراً"},
                {"شكرا", "شكراً"}, {"مرحبا", "مرحباً"}, {"اهلا", "أهلاً"},
                {"جدا", "جداً"}, {"ابدا", "أبداً"}, {"دائما", "دائماً"},
                {"مدرسه", "مدرسة"}, {"جامعه", "جامعة"}, {"سياره", "سيارة"},
                {"رساله", "رسالة"}, {"صوره", "صورة"}, {"كلمه", "كلمة"},
                {"لغه", "لغة"}, {"قصه", "قصة"}, {"حقيقه", "حقيقة"},
                {"مسؤول", "مسؤول"}, {"مسئول", "مسؤول"}, {"رئيس", "رئيس"},
                {"شيئ", "شيء"}, {"شئ", "شيء"}, {"امرأة", "امرأة"},
                {"هاذا", "هذا"}, {"هذهي", "هذه"}, {"ذالك", "ذلك"},
                {"لاكن", "لكن"}, {"لاكنن", "لكن"},
                {"فيه", "فيه"}, {"معا", "معاً"}, {"غدا", "غداً"},
                {"امس", "أمس"}, {"الان", "الآن"}, {"اليوم", "اليوم"},
                {"اسلام", "إسلام"}, {"ايمان", "إيمان"}, {"احسان", "إحسان"},
                {"استاذ", "أستاذ"}, {"اخي", "أخي"}, {"اختي", "أختي"},
                {"امي", "أمي"}, {"ابي", "أبي"}, {"اولاد", "أولاد"},
                {"اصدقاء", "أصدقاء"}, {"احباب", "أحباب"}, {"امور", "أمور"},
                {"ايام", "أيام"}, {"اسعار", "أسعار"}, {"اعمال", "أعمال"},
                {"اخبار", "أخبار"}, {"افكار", "أفكار"}, {"اشياء", "أشياء"}
        };
        for (String[] p : pairs) {
            if (!p[0].equals(p[1])) SPELLING_FIXES.put(p[0], p[1]);
        }
    }

    /** تصحيح إملائي معروف (همزة/تاء مربوطة/تنوين) أو null. */
    public static String spellingFix(String word) {
        if (word == null) return null;
        String fix = SPELLING_FIXES.get(word.trim());
        if (fix != null) return fix;
        // تاء مربوطة: كلمات تنتهي بهاء بعد حرف مدّ غالباً ة (تقريب حذر بقائمة)
        return null;
    }

    // ---------------------------------------------------------------- اللهجات

    public static final String[] DIALECTS = {
            "فصحى", "خليجي", "شامي", "مصري", "عراقي", "يمني"
    };

    private static final Map<String, String> DIALECT_WORDS = new HashMap<>();

    static {
        DIALECT_WORDS.put("خليجي",
                "شلونك عساك طيب وايد زين حيل ابي ابغى الحين توه يالله هلا والله حياك "
                        + "ابشر سم طال عمرك وش اخبارك عسى ما شر يبه يمه خوي رفيج "
                        + "مبروك عسى الله يوفقك ترى بعدين الحينه مب لازم");
        DIALECT_WORDS.put("شامي",
                "كيفك شو اخبارك منيح كتير هلق بدي بدك ليش هيك هيكك يلا تكرم عيوني "
                        + "حبيب قلبي يسلمو الله يخليك انشالله بكرا مبارح اليومين "
                        + "شوي شوية عنجد معليش ولا يهمك تمام التمام");
        DIALECT_WORDS.put("مصري",
                "ازيك عامل ايه كده اوي عايز عاوز دلوقتي حالا بكره امبارح ماشي "
                        + "حاضر يا فندم تحت امرك ربنا يخليك معلش ولا يهمك "
                        + "جامد حلو اوي ايوه لأ طبعا اكيد ان شاء الله");
        DIALECT_WORDS.put("عراقي",
                "شلونك شخبارك هواية كلش هسه اريد تريد ليش هيج يابه عيوني "
                        + "تدلل بخدمتك الله يخليك باجر البارحة شوية معليش "
                        + "زين خوش حجي عفية بالعافية");
        DIALECT_WORDS.put("يمني",
                "كيف حالك مابه شي عساك طيب دحين اشتي تشتي ليش هكذا يا حيا "
                        + "حياك الله ابشر من عيوني الله يحفظك بكره امس شوية "
                        + "تمام زين مليح قوي بالعافية يا غالي");
    }

    public static String dialectWords(String dialect) {
        String w = DIALECT_WORDS.get(dialect);
        return w == null ? "" : w;
    }

    // ---------------------------------------------------------------- فرانكو

    private static final Map<String, String> FRANCO_WORDS = new HashMap<>();

    static {
        String[][] pairs = {
                {"salam", "سلام"}, {"alsalam", "السلام"}, {"shukran", "شكراً"},
                {"habibi", "حبيبي"}, {"habibti", "حبيبتي"}, {"ahlan", "أهلاً"},
                {"marhaba", "مرحباً"}, {"sabah", "صباح"}, {"masa", "مساء"},
                {"alkhair", "الخير"}, {"inshallah", "إن شاء الله"},
                {"mashallah", "ما شاء الله"}, {"alhamdulillah", "الحمد لله"},
                {"yalla", "يلا"}, {"tamam", "تمام"}, {"kwayes", "كويس"},
                {"zain", "زين"}, {"mumtaz", "ممتاز"}, {"jamil", "جميل"},
                {"sari3", "سريع"}, {"bukra", "بكرة"}, {"alyom", "اليوم"},
                {"al7in", "الحين"}, {"7abibi", "حبيبي"}, {"5alas", "خلاص"},
                {"3adi", "عادي"}, {"9aba7", "صباح"}, {"masaa", "مساء"},
                {"keifak", "كيفك"}, {"shlonak", "شلونك"}, {"ezayak", "إزيك"},
                {"ana", "أنا"}, {"anta", "أنت"}, {"anti", "أنتِ"},
                {"nahnu", "نحن"}, {"huna", "هنا"}, {"hunak", "هناك"},
                {"win", "وين"}, {"mata", "متى"}, {"limaza", "لماذا"},
                {"na3am", "نعم"}, {"la", "لا"}, {"mumkin", "ممكن"},
                {"lazem", "لازم"}, {"akid", "أكيد"}, {"tab3an", "طبعاً"},
                {"allah", "الله"}, {"ya", "يا"}, {"rabi", "ربي"}
        };
        for (String[] p : pairs) FRANCO_WORDS.put(p[0], p[1]);
    }

    /** تحويل فرانكو: قاموس أولاً، ثم تحويل حرفي بالأرقام الشائعة. */
    public static String francoToArabic(String word) {
        if (word == null || word.isEmpty()) return null;
        String lower = word.toLowerCase(java.util.Locale.ROOT);
        String known = FRANCO_WORDS.get(lower);
        if (known != null) return known;
        if (!lower.matches(".*[a-z].*")) return null;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < lower.length(); i++) {
            char c = lower.charAt(i);
            char next = i + 1 < lower.length() ? lower.charAt(i + 1) : 0;
            if (c == 's' && next == 'h') { sb.append('ش'); i++; continue; }
            if (c == 'k' && next == 'h') { sb.append('خ'); i++; continue; }
            if (c == 'g' && next == 'h') { sb.append('غ'); i++; continue; }
            if (c == 't' && next == 'h') { sb.append('ث'); i++; continue; }
            if (c == 'd' && next == 'h') { sb.append('ذ'); i++; continue; }
            switch (c) {
                case '2': sb.append('ء'); break;
                case '3': sb.append('ع'); break;
                case '5': sb.append('خ'); break;
                case '6': sb.append('ط'); break;
                case '7': sb.append('ح'); break;
                case '8': sb.append('ق'); break;
                case '9': sb.append('ص'); break;
                case 'a': sb.append('ا'); break;
                case 'b': sb.append('ب'); break;
                case 't': sb.append('ت'); break;
                case 'j': sb.append('ج'); break;
                case 'd': sb.append('د'); break;
                case 'r': sb.append('ر'); break;
                case 'z': sb.append('ز'); break;
                case 's': sb.append('س'); break;
                case 'f': sb.append('ف'); break;
                case 'q': sb.append('ق'); break;
                case 'k': sb.append('ك'); break;
                case 'l': sb.append('ل'); break;
                case 'm': sb.append('م'); break;
                case 'n': sb.append('ن'); break;
                case 'h': sb.append('ه'); break;
                case 'w': case 'o': case 'u': sb.append('و'); break;
                case 'y': case 'i': case 'e': sb.append('ي'); break;
                case 'p': sb.append('ب'); break;
                case 'v': sb.append('ف'); break;
                case 'g': sb.append('ج'); break;
                case 'c': sb.append('ك'); break;
                case 'x': sb.append("كس"); break;
                default: sb.append(c);
            }
        }
        String out = sb.toString();
        return out.equals(word) ? null : out;
    }

    // ---------------------------------------------------------- بحث الإيموجي

    /** فئات إيموجي بأسماء عربية قابلة للبحث: الفئة ← {اسم عربي، إيموجي}. */
    public static final Map<String, String[][]> EMOJI_CATEGORIES = new LinkedHashMap<>();

    static {
        EMOJI_CATEGORIES.put("وجوه", new String[][]{
                {"ابتسامة", "😀"}, {"ضحك", "😂"}, {"حب", "🥰"}, {"عيون قلب", "😍"},
                {"تفكير", "🤔"}, {"نظارة", "😎"}, {"بكاء", "😢"}, {"غضب", "😡"},
                {"نوم", "😴"}, {"دهشة", "😲"}, {"غمزة", "😉"}, {"قبلة", "😘"},
                {"حزن", "😔"}, {"خجل", "🥺"}, {"احتفال وجه", "🥳"}, {"مريض", "🤒"}
        });
        EMOJI_CATEGORIES.put("قلوب ومشاعر", new String[][]{
                {"قلب احمر", "❤️"}, {"قلب اخضر", "💚"}, {"قلب ازرق", "💙"},
                {"قلب اصفر", "💛"}, {"قلب بنفسجي", "💜"}, {"قلب اسود", "🖤"},
                {"قلب مكسور", "💔"}, {"اعجاب", "👍"}, {"تصفيق", "👏"},
                {"دعاء", "🙏"}, {"قوة عضلات", "💪"}, {"نار حماس", "🔥"},
                {"نجمة", "⭐"}, {"بريق", "✨"}, {"احتفال", "🎉"}, {"هدية", "🎁"}
        });
        EMOJI_CATEGORIES.put("طعام", new String[][]{
                {"قهوة", "☕"}, {"شاي", "🍵"}, {"برجر", "🍔"}, {"بيتزا", "🍕"},
                {"تمر", "🌴"}, {"عسل", "🍯"}, {"تفاح", "🍎"}, {"موز", "🍌"},
                {"عنب", "🍇"}, {"بطيخ", "🍉"}, {"كيك", "🍰"}, {"خبز", "🍞"},
                {"ارز", "🍚"}, {"دجاج", "🍗"}, {"سمك", "🐟"}, {"حليب", "🥛"}
        });
        EMOJI_CATEGORIES.put("أشياء وأماكن", new String[][]{
                {"هاتف", "📱"}, {"كمبيوتر", "💻"}, {"سيارة", "🚗"}, {"بيت منزل", "🏠"},
                {"مال فلوس", "💰"}, {"تسوق سلة", "🛒"}, {"طرد صندوق", "📦"},
                {"صح علامة", "✅"}, {"خطأ اكس", "❌"}, {"ساعة وقت", "⏰"},
                {"تقويم تاريخ", "📅"}, {"موقع مكان", "📍"}, {"كاميرا صورة", "📷"},
                {"كتاب", "📚"}, {"قلم", "✏️"}, {"مفتاح", "🔑"}
        });
        EMOJI_CATEGORIES.put("طبيعة", new String[][]{
                {"شمس", "☀️"}, {"قمر هلال", "🌙"}, {"مطر", "🌧️"}, {"ثلج", "❄️"},
                {"بحر موج", "🌊"}, {"شجرة", "🌳"}, {"وردة زهرة", "🌹"},
                {"جبل", "⛰️"}, {"نحلة", "🐝"}, {"فراشة", "🦋"},
                {"قطة", "🐱"}, {"كلب", "🐶"}, {"حصان", "🐴"}, {"جمل", "🐪"}
        });
        EMOJI_CATEGORIES.put("دين ومناسبات", new String[][]{
                {"مسجد", "🕌"}, {"كعبة مكة", "🕋"}, {"مسبحة", "📿"},
                {"هلال رمضان", "🌙"}, {"فانوس", "🏮"}, {"عيد", "🎉"},
                {"زواج خاتم", "💍"}, {"تخرج", "🎓"}, {"ميلاد كيك", "🎂"},
                {"علم", "🚩"}, {"كأس فوز", "🏆"}, {"ميدالية", "🏅"}
        });
    }

    /** بحث إيموجي بالاسم العربي (مطابقة مطبّعة للهمزات والتاء المربوطة). */
    public static List<String[]> searchEmoji(String query) {
        List<String[]> out = new ArrayList<>();
        if (query == null || query.trim().isEmpty()) return out;
        String q = DictionaryEngine.normalize(query.trim());
        for (String[][] items : EMOJI_CATEGORIES.values()) {
            for (String[] item : items) {
                if (DictionaryEngine.normalize(item[0]).contains(q)) {
                    out.add(item);
                    if (out.size() >= 24) return out;
                }
            }
        }
        return out;
    }

    // ---------------------------------------------------------------- الحاسبة

    /** تقييم تعبير حسابي آمن: + - × ÷ % وأقواس ونقطة عشرية. NaN عند الخطأ. */
    public static double calculate(String expr) {
        if (expr == null || expr.trim().isEmpty()) return Double.NaN;
        String s = expr.replace('×', '*').replace('÷', '/')
                .replace('−', '-').replace(",", "").replace(" ", "");
        int[] pos = {0};
        try {
            double value = parseExpr(s, pos);
            if (pos[0] != s.length()) return Double.NaN;
            return value;
        } catch (RuntimeException e) {
            return Double.NaN;
        }
    }

    private static double parseExpr(String s, int[] pos) {
        double value = parseTerm(s, pos);
        while (pos[0] < s.length() && (s.charAt(pos[0]) == '+' || s.charAt(pos[0]) == '-')) {
            char op = s.charAt(pos[0]++);
            double rhs = parseTerm(s, pos);
            value = op == '+' ? value + rhs : value - rhs;
        }
        return value;
    }

    private static double parseTerm(String s, int[] pos) {
        double value = parseFactor(s, pos);
        while (pos[0] < s.length() && (s.charAt(pos[0]) == '*' || s.charAt(pos[0]) == '/'
                || s.charAt(pos[0]) == '%')) {
            char op = s.charAt(pos[0]++);
            double rhs = parseFactor(s, pos);
            if (op == '*') value *= rhs;
            else if (op == '/') value /= rhs;
            else value %= rhs;
        }
        return value;
    }

    private static double parseFactor(String s, int[] pos) {
        if (pos[0] >= s.length()) throw new IllegalArgumentException();
        char c = s.charAt(pos[0]);
        if (c == '-') { pos[0]++; return -parseFactor(s, pos); }
        if (c == '+') { pos[0]++; return parseFactor(s, pos); }
        if (c == '(') {
            pos[0]++;
            double value = parseExpr(s, pos);
            if (pos[0] >= s.length() || s.charAt(pos[0]) != ')') {
                throw new IllegalArgumentException();
            }
            pos[0]++;
            return value;
        }
        int start = pos[0];
        boolean dot = false;
        while (pos[0] < s.length()) {
            char ch = s.charAt(pos[0]);
            if (Character.isDigit(ch)) pos[0]++;
            else if (ch == '.' && !dot) { dot = true; pos[0]++; }
            else break;
        }
        if (start == pos[0]) throw new IllegalArgumentException();
        return Double.parseDouble(s.substring(start, pos[0]));
    }

    public static String formatNumber(double value) {
        if (Double.isNaN(value) || Double.isInfinite(value)) return "خطأ";
        if (value == Math.floor(value) && Math.abs(value) < 1e15) {
            return String.valueOf((long) value);
        }
        String out = String.format(java.util.Locale.US, "%.6f", value);
        out = out.replaceAll("0+$", "").replaceAll("\\.$", "");
        return out;
    }

    // ------------------------------------------------- كشف الأنماط (حافظة ذكية)

    private static final Pattern PHONE =
            Pattern.compile("^[+]?[0-9][0-9\\s\\-()]{6,18}$");
    private static final Pattern EMAIL =
            Pattern.compile("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");
    private static final Pattern URL =
            Pattern.compile("^(https?://|www\\.)\\S+$", Pattern.CASE_INSENSITIVE);

    /** يعيد رقم هاتف منظفاً (+ وأرقام فقط) أو null. */
    public static String detectPhone(String text) {
        if (text == null) return null;
        String t = text.trim();
        if (!PHONE.matcher(t).matches()) return null;
        String digits = t.replaceAll("[^0-9+]", "");
        int digitCount = digits.replace("+", "").length();
        return digitCount >= 7 && digitCount <= 15 ? digits : null;
    }

    public static boolean isEmail(String text) {
        return text != null && EMAIL.matcher(text.trim()).matches();
    }

    public static boolean isUrl(String text) {
        return text != null && URL.matcher(text.trim()).matches();
    }

    /**
     * قائمة منع التعلّم: لا نتعلم بريداً أو روابط أو أرقاماً طويلة/OTP/بطاقات
     * أو كلمات مليئة بالأرقام والرموز. الكلمات العادية فقط.
     */
    public static boolean isLearnable(String word) {
        if (word == null) return false;
        String w = word.trim();
        if (w.length() < 2 || w.length() > 30) return false;
        if (isEmail(w) || isUrl(w) || detectPhone(w) != null) return false;
        int letters = 0, digits = 0, symbols = 0;
        for (char c : w.toCharArray()) {
            if (Character.isLetter(c)) letters++;
            else if (Character.isDigit(c)) digits++;
            else symbols++;
        }
        if (letters < 2) return false;
        if (digits > 0 && digits >= letters) return false;
        if (symbols > 1) return false;
        // سلسلة أرقام طويلة داخل الكلمة = احتمال OTP/بطاقة
        int run = 0;
        for (char c : w.toCharArray()) {
            run = Character.isDigit(c) ? run + 1 : 0;
            if (run >= 4) return false;
        }
        return true;
    }
}
