package com.smartkeyboard.app;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.speech.RecognizerIntent;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Locale;

/**
 * نشاط وسيط شفاف للكتابة الصوتية العربية عبر خدمة التعرف على الكلام
 * في الجهاز نفسه. النتيجة تُحفظ محلياً وتُدرجها خدمة الكيبورد عند عودتها.
 */
public class VoiceInputActivity extends Activity {

    private static final int REQUEST_SPEECH = 101;
    private static final int REQUEST_MIC = 102;
    private boolean launched = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQUEST_MIC);
        } else {
            launchRecognizer();
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions,
                                           int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_MIC) {
            if (grantResults.length > 0
                    && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                launchRecognizer();
            } else {
                Toast.makeText(this, "الكتابة الصوتية تحتاج إذن الميكروفون",
                        Toast.LENGTH_SHORT).show();
                finish();
            }
        }
    }

    private void launchRecognizer() {
        if (launched) return;
        launched = true;
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-SA");
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ar-SA");
        intent.putExtra(RecognizerIntent.EXTRA_PROMPT, "تحدث الآن…");
        intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);
        try {
            startActivityForResult(intent, REQUEST_SPEECH);
        } catch (Exception e) {
            // بعض الأجهزة لا توفر خدمة تعرف؛ جرّب لغة الجهاز
            try {
                intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE,
                        Locale.getDefault().toLanguageTag());
                startActivityForResult(intent, REQUEST_SPEECH);
            } catch (Exception e2) {
                Toast.makeText(this, "لا توجد خدمة تعرّف على الكلام في هذا الجهاز",
                        Toast.LENGTH_LONG).show();
                finish();
            }
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_SPEECH && resultCode == RESULT_OK && data != null) {
            ArrayList<String> results =
                    data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if (results != null && !results.isEmpty()) {
                String text = results.get(0);
                if (text != null && !text.trim().isEmpty()) {
                    getSharedPreferences(LearningStore.PREFS, MODE_PRIVATE)
                            .edit()
                            .putString(LearningStore.KEY_PENDING_VOICE, text.trim())
                            .apply();
                }
            }
        }
        finish();
    }
}
