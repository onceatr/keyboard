package com.smartkeyboard.app;

import android.content.Intent;
import android.os.Bundle;
import android.provider.Settings;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import androidx.appcompat.app.AppCompatActivity;

public class MainActivity extends AppCompatActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(48, 64, 48, 48);

        Button btnEnable = new Button(this);
        btnEnable.setText("1. تفعيل الكيبورد في الإعدادات");
        btnEnable.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)));

        Button btnPick = new Button(this);
        btnPick.setText("2. اختيار الكيبورد الذكي");
        btnPick.setOnClickListener(v -> {
            InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            if (imm != null) imm.showInputMethodPicker();
        });

        EditText testBox = new EditText(this);
        testBox.setHint("جرّب الكتابة هنا...");

        layout.addView(btnEnable);
        layout.addView(btnPick);
        layout.addView(testBox);
        setContentView(layout);
    }
}
