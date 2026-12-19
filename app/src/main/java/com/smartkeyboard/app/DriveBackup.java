package com.smartkeyboard.app;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.Context;
import android.content.IntentSender;

import com.google.android.gms.auth.api.identity.AuthorizationClient;
import com.google.android.gms.auth.api.identity.AuthorizationRequest;
import com.google.android.gms.auth.api.identity.AuthorizationResult;
import com.google.android.gms.auth.api.identity.Identity;
import com.google.android.gms.common.api.ApiException;
import com.google.android.gms.common.api.Scope;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * نسخ احتياطي اختياري إلى Google Drive الخاص بالمستخدم فقط.
 *
 * - النطاق الأضيق drive.appdata: التطبيق لا يرى إلا مجلد بياناته الخاص
 *   المخفي (appDataFolder)، ولا يصل إلى أي ملف آخر في Drive المستخدم.
 * - لا خوادم وسيطة: الاتصال مباشرة من الجهاز إلى Google.
 * - المحتوى المرفوع مشفر أصلاً بـ BackupCrypto قبل أن يصل هنا.
 * - يتطلب تسجيل عميل OAuth (Android) في Google Cloud بحزمة التطبيق
 *   وبصمة SHA-1 لمفتاح التوقيع؛ قبل التسجيل تظهر رسالة عربية واضحة.
 */
public class DriveBackup {

    public static final String SCOPE_DRIVE_APPDATA =
            "https://www.googleapis.com/auth/drive.appdata";
    public static final String BACKUP_FILE_NAME = "smart-keyboard-backup.json";
    private static final String API = "https://www.googleapis.com/drive/v3";
    private static final String UPLOAD_API = "https://www.googleapis.com/upload/drive/v3";

    public interface Callback {
        void onSuccess(String result);

        void onError(String arabicMessage);
    }

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private String accessToken;

    /**
     * يطلب إذن Google. عند الحاجة لموافقة المستخدم تُفتح شاشة Google
     * عبر startIntentSenderForResult برقم الطلب المعطى، ثم يُستدعى
     * handleAuthorizationResult في onActivityResult.
     */
    public void authorize(Activity activity, int requestCode, Callback callback) {
        AuthorizationRequest request = AuthorizationRequest.builder()
                .setRequestedScopes(Collections.singletonList(new Scope(SCOPE_DRIVE_APPDATA)))
                .build();
        AuthorizationClient client = Identity.getAuthorizationClient(activity);
        client.authorize(request)
                .addOnSuccessListener(result -> {
                    if (result.hasResolution()) {
                        PendingIntent pending = result.getPendingIntent();
                        if (pending == null) {
                            callback.onError("تعذّر فتح شاشة موافقة Google");
                            return;
                        }
                        try {
                            activity.startIntentSenderForResult(
                                    pending.getIntentSender(), requestCode,
                                    null, 0, 0, 0);
                        } catch (IntentSender.SendIntentException e) {
                            callback.onError("تعذّر فتح شاشة موافقة Google");
                        }
                    } else {
                        accessToken = result.getAccessToken();
                        if (accessToken == null || accessToken.isEmpty()) {
                            callback.onError("لم يصل رمز وصول من Google");
                        } else {
                            callback.onSuccess("authorized");
                        }
                    }
                })
                .addOnFailureListener(e -> callback.onError(friendlyAuthError(e)));
    }

    /** معالجة نتيجة شاشة موافقة Google داخل onActivityResult. */
    public void handleAuthorizationResult(Context context, android.content.Intent data,
                                          Callback callback) {
        try {
            AuthorizationResult result =
                    Identity.getAuthorizationClient(context)
                            .getAuthorizationResultFromIntent(data);
            accessToken = result.getAccessToken();
            if (accessToken == null || accessToken.isEmpty()) {
                callback.onError("لم يصل رمز وصول من Google");
            } else {
                callback.onSuccess("authorized");
            }
        } catch (ApiException e) {
            callback.onError(friendlyAuthError(e));
        }
    }

    public boolean isAuthorized() {
        return accessToken != null && !accessToken.isEmpty();
    }

    private String friendlyAuthError(Exception e) {
        String msg = e.getMessage() == null ? "" : e.getMessage();
        if (msg.contains("10") || msg.toLowerCase().contains("developer")
                || msg.contains("DEVELOPER_ERROR")) {
            return "ربط Google غير مفعّل بعد: يلزم تسجيل عميل OAuth في Google Cloud "
                    + "بحزمة com.smartkeyboard.app وبصمة SHA-1 لمفتاح التوقيع، "
                    + "ثم يعمل الرفع مباشرة دون تحديث التطبيق.";
        }
        if (msg.contains("7") || msg.toLowerCase().contains("network")) {
            return "لا يوجد اتصال بالإنترنت الآن";
        }
        return "تعذّر ربط حساب Google: " + msg;
    }

    // ------------------------------------------------------------ عمليات Drive

    /** رفع النسخة المشفرة (استبدال النسخة السابقة إن وجدت). */
    public void upload(String encryptedContainer, Callback callback) {
        run(callback, () -> {
            String existingId = findBackupId();
            if (existingId != null) {
                http("PATCH", UPLOAD_API + "/files/" + existingId
                                + "?uploadType=media",
                        encryptedContainer, "application/json");
            } else {
                String boundary = "smartkb" + System.currentTimeMillis();
                JSONObject meta = new JSONObject();
                meta.put("name", BACKUP_FILE_NAME);
                meta.put("parents", new JSONArray().put("appDataFolder"));
                String body = "--" + boundary + "\r\n"
                        + "Content-Type: application/json; charset=UTF-8\r\n\r\n"
                        + meta.toString() + "\r\n"
                        + "--" + boundary + "\r\n"
                        + "Content-Type: application/json\r\n\r\n"
                        + encryptedContainer + "\r\n"
                        + "--" + boundary + "--";
                http("POST", UPLOAD_API + "/files?uploadType=multipart",
                        body, "multipart/related; boundary=" + boundary);
            }
            return "تم رفع النسخة المشفرة إلى Drive حسابك ✓";
        });
    }

    /** تنزيل النسخة المشفرة أو خطأ عربي إن لم توجد. */
    public void download(Callback callback) {
        run(callback, () -> {
            String id = findBackupId();
            if (id == null) throw new IllegalStateException("لا توجد نسخة سحابية بعد");
            return http("GET", API + "/files/" + id + "?alt=media", null, null);
        });
    }

    /** حذف النسخة السحابية نهائياً من Drive المستخدم. */
    public void delete(Callback callback) {
        run(callback, () -> {
            String id = findBackupId();
            if (id == null) return "لا توجد نسخة سحابية لحذفها";
            http("DELETE", API + "/files/" + id, null, null);
            return "تم حذف النسخة السحابية من Drive ✓";
        });
    }

    private String findBackupId() throws Exception {
        String q = URLEncoder.encode("name='" + BACKUP_FILE_NAME + "'", "UTF-8");
        String json = http("GET",
                API + "/files?spaces=appDataFolder&q=" + q + "&fields=files(id,name,modifiedTime)",
                null, null);
        JSONArray files = new JSONObject(json).optJSONArray("files");
        if (files == null || files.length() == 0) return null;
        return files.getJSONObject(0).optString("id", null);
    }

    private interface Task {
        String run() throws Exception;
    }

    private void run(Callback callback, Task task) {
        if (!isAuthorized()) {
            callback.onError("اربط حساب Google أولاً");
            return;
        }
        executor.execute(() -> {
            try {
                String result = task.run();
                post(() -> callback.onSuccess(result));
            } catch (Exception e) {
                String msg = e.getMessage() == null ? "خطأ غير معروف" : e.getMessage();
                post(() -> callback.onError(msg));
            }
        });
    }

    private void post(Runnable r) {
        new android.os.Handler(android.os.Looper.getMainLooper()).post(r);
    }

    private String http(String method, String urlText, String body, String contentType)
            throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlText).openConnection();
        conn.setRequestMethod(method);
        conn.setConnectTimeout(20000);
        conn.setReadTimeout(30000);
        conn.setRequestProperty("Authorization", "Bearer " + accessToken);
        if (body != null) {
            conn.setDoOutput(true);
            if (contentType != null) conn.setRequestProperty("Content-Type", contentType);
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            conn.setRequestProperty("Content-Length", String.valueOf(bytes.length));
            try (OutputStream out = conn.getOutputStream()) {
                out.write(bytes);
            }
        }
        int code = conn.getResponseCode();
        InputStream stream = code >= 200 && code < 300
                ? conn.getInputStream() : conn.getErrorStream();
        StringBuilder sb = new StringBuilder();
        if (stream != null) {
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(stream, StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) sb.append(line);
            }
        }
        if (code < 200 || code >= 300) {
            if (code == 401 || code == 403) {
                accessToken = null;
                throw new IllegalStateException(
                        "انتهت جلسة Google أو رُفض الإذن — اربط الحساب من جديد");
            }
            throw new IllegalStateException("خطأ من Drive (" + code + ")");
        }
        return sb.toString();
    }
}
