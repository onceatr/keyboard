package com.smartkeyboard.app;

import android.util.Base64;

import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;

import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * تشفير النسخة الاحتياطية قبل أي رفع: AES-256-GCM بمفتاح مشتق
 * PBKDF2-HMAC-SHA256 من كلمة مرور يختارها المستخدم داخل التطبيق.
 * كلمة المرور لا تُحفظ ولا تُرسل لأي جهة؛ بدونها لا يمكن فك النسخة.
 */
public class BackupCrypto {

    private static final int ITERATIONS = 120_000;
    private static final int KEY_BITS = 256;
    private static final int SALT_BYTES = 16;
    private static final int IV_BYTES = 12;

    /** يشفر نصاً ويعيد حاوية JSON نصية آمنة للرفع/الحفظ كملف. */
    public static String encrypt(String plainText, char[] password) throws Exception {
        SecureRandom random = new SecureRandom();
        byte[] salt = new byte[SALT_BYTES];
        byte[] iv = new byte[IV_BYTES];
        random.nextBytes(salt);
        random.nextBytes(iv);

        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, deriveKey(password, salt),
                new GCMParameterSpec(128, iv));
        byte[] cipherBytes = cipher.doFinal(plainText.getBytes(StandardCharsets.UTF_8));

        JSONObject container = new JSONObject();
        container.put("app", "smart-keyboard-backup");
        container.put("v", 1);
        container.put("kdf", "PBKDF2-HMAC-SHA256");
        container.put("iterations", ITERATIONS);
        container.put("salt", Base64.encodeToString(salt, Base64.NO_WRAP));
        container.put("iv", Base64.encodeToString(iv, Base64.NO_WRAP));
        container.put("data", Base64.encodeToString(cipherBytes, Base64.NO_WRAP));
        return container.toString();
    }

    /** يفك حاوية مشفرة. يرمي استثناءً عند كلمة مرور خاطئة أو تلف البيانات. */
    public static String decrypt(String containerText, char[] password) throws Exception {
        JSONObject container = new JSONObject(containerText);
        if (!"smart-keyboard-backup".equals(container.optString("app"))) {
            throw new IllegalArgumentException("ليست نسخة كيبورد ذكي");
        }
        byte[] salt = Base64.decode(container.getString("salt"), Base64.NO_WRAP);
        byte[] iv = Base64.decode(container.getString("iv"), Base64.NO_WRAP);
        byte[] data = Base64.decode(container.getString("data"), Base64.NO_WRAP);
        int iterations = container.optInt("iterations", ITERATIONS);

        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, deriveKey(password, salt, iterations),
                new GCMParameterSpec(128, iv));
        return new String(cipher.doFinal(data), StandardCharsets.UTF_8);
    }

    private static SecretKeySpec deriveKey(char[] password, byte[] salt) throws Exception {
        return deriveKey(password, salt, ITERATIONS);
    }

    private static SecretKeySpec deriveKey(char[] password, byte[] salt, int iterations)
            throws Exception {
        PBEKeySpec spec = new PBEKeySpec(password, salt, iterations, KEY_BITS);
        try {
            byte[] key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                    .generateSecret(spec).getEncoded();
            return new SecretKeySpec(key, "AES");
        } finally {
            spec.clearPassword();
        }
    }
}
