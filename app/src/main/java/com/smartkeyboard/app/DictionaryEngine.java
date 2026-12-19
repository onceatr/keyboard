package com.smartkeyboard.app;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * قاموس محلي للاقتراحات والتصحيح التقريبي أثناء الكتابة.
 * يعمل بالكامل على الجهاز دون إنترنت.
 */
public class DictionaryEngine {

    private static class TrieNode {
        Map<Character, TrieNode> children = new HashMap<>();
        boolean isWord = false;
    }

    private final TrieNode root = new TrieNode();
    private final List<String> allWords = new ArrayList<>();
    // فهرس بادئات: أول 3 أحرف مطبّعة ← كلماتها، فلا بحث خطي كامل عند كل ضغطة
    private final Map<String, List<String>> prefixIndex = new HashMap<>();

    private static final String ARABIC_WORDS =
            "السلام عليكم ورحمة الله وبركاته مرحبا شكرا جزيلا ممتاز تطبيق كيبورد ذكي صباح الخير مساء النور " +
            "أهلا وسهلا كيف حالك اليوم غدا أمس الآن بعد قبل عند لدى بين فوق تحت يمين يسار أمام خلف " +
            "أنا أنت هو هي نحن هم هذا هذه ذلك التي الذي ما من في إلى على عن مع بدون أيضا فقط جدا كثير قليل " +
            "نعم لا ربما يمكن يجب أريد أحتاج أقدر أعرف أفهم أقول أكتب أقرأ أعمل أذهب أجيء أرى أسمع " +
            "البيت العمل المدرسة الجامعة السوق المتجر المحل الطريق المدينة القرية الشارع السيارة الهاتف الكمبيوتر " +
            "الوقت الساعة اليوم الأسبوع الشهر السنة الصباح المساء الليل النهار الدقيقة " +
            "الطلب التوصيل السعر المبلغ الدفع النقد الاستلام المنتج البضاعة العميل الزبون البائع الشراء البيع " +
            "جديد قديم كبير صغير سريع بطيء جميل قبيح سهل صعب قريب بعيد طويل قصير عالي منخفض " +
            "الكتاب القلم الورقة الصورة الفيديو الرسالة البريد الرقم الاسم العنوان المكان " +
            "الأخ الأخت الأب الأم الصديق الجار المعلم الطالب الطبيب المهندس المدير " +
            "الطعام الماء القهوة الشاي الخبز الأرز اللحم الدجاج السمك الفاكهة الخضار الحليب السكر الملح " +
            "الحمد لله إن شاء الله ما شاء الله بارك فيك جزاك خيرا بالتوفيق مبروك " +
            "من فضلك لو سمحت عذرا آسف انتظر لحظة دقيقة واحدة " +
            "تم بنجاح جاهز متوفر غير موجود انتهى بدأ وصل خرج دخل رجع سافر " +
            "الأول الثاني الثالث الأخير التالي السابق نفس غير كل بعض أي شيء " +
            "الحساب البنك المال الراتب الشركة المكتب الاجتماع الموعد المقابلة المشروع التقرير " +
            "الصحة المرض الدواء المستشفى العيادة العلاج الألم الرأس القلب " +
            "الجو المطر الشمس الريح البرد الحر الغيم البحر الجبل النهر الشجر الزهر " +
            "اللغة العربية الإنجليزية الكلمة الجملة الحرف المعنى الترجمة السؤال الجواب " +
            "أحب أكره أفضل أتمنى أرجو أعتقد أظن أتذكر أنسى أعلم أتعلم " +
            "سعيد حزين متعب مشغول فاضي جائع عطشان نعسان مريض بخير تمام " +
            "واحد اثنان ثلاثة أربعة خمسة ستة سبعة ثمانية تسعة عشرة مئة ألف " +
            "الأحد الاثنين الثلاثاء الأربعاء الخميس الجمعة السبت " +
            "يناير فبراير مارس أبريل مايو يونيو يوليو أغسطس سبتمبر أكتوبر نوفمبر ديسمبر " +
            "الرياض جدة مكة المدينة الدمام اليمن صنعاء عدن تعز الحديدة ذمار " +
            "المملكة السعودية الإمارات قطر الكويت البحرين عمان الأردن مصر " +
            "خدمة خدمات جودة ضمان توصيل سريع مجاني خصم عرض سعر خاص " +
            "تواصل معنا اتصل بنا زورونا موقعنا صفحتنا حسابنا رسائلنا " +
            "أرسل استلم أكد احجز اطلب اشتر ادفع حول انتظر تابع راجع " +
            "النسخة الإصدار التحديث التحميل التثبيت الإعدادات الخصوصية الأمان كلمة السر " +
            "الصورة الفيديو الصوت النص الملف الرابط المجلد الشاشة الزر القائمة";

    private static final String ENGLISH_WORDS =
            "hello thanks please good morning evening night welcome sorry yes no maybe " +
            "the and for you are with this that from have will would can could should " +
            "today tomorrow yesterday now later soon always never sometimes " +
            "home work school market shop store price order delivery payment cash " +
            "phone computer message email address number name place time day week month year " +
            "new old big small fast slow easy hard near far long short high low " +
            "book paper picture video letter word sentence language question answer " +
            "friend family brother sister father mother teacher student doctor " +
            "food water coffee tea bread rice meat chicken fish fruit " +
            "happy sad tired busy hungry thirsty sick fine great excellent " +
            "one two three four five six seven eight nine ten hundred thousand " +
            "monday tuesday wednesday thursday friday saturday sunday " +
            "january february march april may june july august september october november december " +
            "service quality guarantee free discount offer special contact visit " +
            "send receive confirm book buy pay wait follow check update download install " +
            "settings privacy security password account profile screen button menu " +
            "smart keyboard android application version update feature design";

    public DictionaryEngine() {
        this("");
    }

    /** قاموس مع كلمات اللهجة المختارة إضافة إلى الفصحى والإنجليزية. */
    public DictionaryEngine(String dialect) {
        for (String w : ARABIC_WORDS.split("\\s+")) insert(w);
        for (String w : ENGLISH_WORDS.split("\\s+")) insert(w);
        String dialectWords = ArabicTools.dialectWords(dialect);
        if (!dialectWords.isEmpty()) {
            for (String w : dialectWords.split("\\s+")) insert(w);
        }
    }

    public void insert(String word) {
        if (word == null || word.isEmpty()) return;
        String key = normalize(word);
        if (key.isEmpty()) return;
        if (!allWords.contains(word)) {
            allWords.add(word);
            String bucket = key.substring(0, Math.min(3, key.length()));
            List<String> list = prefixIndex.get(bucket);
            if (list == null) {
                list = new ArrayList<>();
                prefixIndex.put(bucket, list);
            }
            list.add(word);
        }
        TrieNode curr = root;
        for (char c : key.toCharArray()) {
            TrieNode next = curr.children.get(c);
            if (next == null) {
                next = new TrieNode();
                curr.children.put(c, next);
            }
            curr = next;
        }
        curr.isWord = true;
    }

    /** تطبيع عربي للمطابقة: توحيد الهمزات والتاء المربوطة والألف المقصورة. */
    public static String normalize(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder(s.length());
        for (char c : s.toLowerCase(Locale.ROOT).toCharArray()) {
            switch (c) {
                case 'إ':
                case 'أ':
                case 'آ':
                case 'ٱ':
                    sb.append('ا');
                    break;
                case 'ة':
                    sb.append('ه');
                    break;
                case 'ى':
                    sb.append('ي');
                    break;
                case 'ؤ':
                    sb.append('و');
                    break;
                case 'ئ':
                    sb.append('ي');
                    break;
                case 'ـ':
                    break;
                default:
                    sb.append(c);
            }
        }
        return sb.toString();
    }

    /** اقتراحات تبدأ بالبادئة المكتوبة (بالمطابقة المطبّعة). */
    public List<String> suggest(String prefix, int limit) {
        List<String> results = new ArrayList<>();
        if (prefix == null || prefix.isEmpty() || limit <= 0) return results;
        String key = normalize(prefix);
        String bucket = key.substring(0, Math.min(3, key.length()));
        List<String> candidates = prefixIndex.get(bucket);
        if (candidates == null) return results;
        for (String w : candidates) {
            if (results.size() >= limit) break;
            String nw = normalize(w);
            if (nw.startsWith(key) && !nw.equals(key)) {
                results.add(w);
            }
        }
        return results;
    }

    public boolean isKnown(String word) {
        if (word == null || word.isEmpty()) return false;
        String key = normalize(word);
        TrieNode curr = root;
        for (char c : key.toCharArray()) {
            curr = curr.children.get(c);
            if (curr == null) return false;
        }
        return curr.isWord;
    }

    /**
     * تصحيح تقريبي: أقرب كلمة قاموسية بمسافة تحرير صغيرة، أو null.
     */
    public String correct(String word) {
        if (word == null || word.isEmpty()) return null;
        String spelling = ArabicTools.spellingFix(word);
        if (spelling != null && !spelling.equals(word)) return spelling;
        if (word.length() < 3 || isKnown(word)) return null;
        String key = normalize(word);
        int maxDist = word.length() <= 4 ? 1 : 2;
        String best = null;
        int bestDist = maxDist + 1;
        for (String w : allWords) {
            String nw = normalize(w);
            if (Math.abs(nw.length() - key.length()) > maxDist) continue;
            int d = editDistance(key, nw, bestDist);
            if (d < bestDist) {
                bestDist = d;
                best = w;
                if (d == 1) break;
            }
        }
        return bestDist <= maxDist ? best : null;
    }

    public List<String> allWords() {
        return allWords;
    }

    /**
     * مطابقة الكتابة بالسحب: كلمة قاموسية حروفها متسلسلة داخل مسار
     * المفاتيح الملموسة وتبدأ وتنتهي بطرفي المسار. الأقرب طولاً أولاً.
     */
    public String glideMatch(List<String> path) {
        if (path == null || path.size() < 3) return null;
        String first = normalize(path.get(0));
        String last = normalize(path.get(path.size() - 1));
        StringBuilder pathText = new StringBuilder();
        for (String k : path) pathText.append(normalize(k));
        String pathStr = pathText.toString();
        String best = null;
        int bestScore = Integer.MAX_VALUE;
        for (String w : allWords) {
            String nw = normalize(w);
            if (nw.length() < 3 || nw.length() > pathStr.length() + 2) continue;
            if (!nw.startsWith(first) || !nw.endsWith(last)) continue;
            if (!isSubsequence(nw, pathStr)) continue;
            int score = Math.abs(pathStr.length() - nw.length()) * 2
                    + Math.abs(path.size() - nw.length());
            if (score < bestScore) {
                bestScore = score;
                best = w;
            }
        }
        return best;
    }

    private boolean isSubsequence(String needle, String haystack) {
        int i = 0;
        for (int j = 0; j < haystack.length() && i < needle.length(); j++) {
            if (needle.charAt(i) == haystack.charAt(j)) i++;
        }
        return i == needle.length();
    }

    private int editDistance(String a, String b, int cutoff) {
        int n = a.length(), m = b.length();
        int[] prev = new int[m + 1];
        int[] curr = new int[m + 1];
        for (int j = 0; j <= m; j++) prev[j] = j;
        for (int i = 1; i <= n; i++) {
            curr[0] = i;
            int rowMin = curr[0];
            for (int j = 1; j <= m; j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                curr[j] = Math.min(Math.min(curr[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost);
                rowMin = Math.min(rowMin, curr[j]);
            }
            if (rowMin >= cutoff) return cutoff;
            int[] tmp = prev; prev = curr; curr = tmp;
        }
        return prev[m];
    }
}
