package com.example.selfierec;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.Toast;

public class MainActivity extends Activity {
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        Button start = new Button(this);
        start.setText("شروع ضبط");
        start.setOnClickListener(v -> start());
        Button stop = new Button(this);
        stop.setText("توقف و ذخیره");
        stop.setOnClickListener(v -> stopService(new Intent(this, RecordService.class)));
        root.addView(start);
        root.addView(stop);
        setContentView(root);
    }

    private boolean granted(String p) {
        return checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED;
    }

    private void start() {
        if (!granted(Manifest.permission.CAMERA) || !granted(Manifest.permission.RECORD_AUDIO)) {
            String[] perms = Build.VERSION.SDK_INT >= 33
                ? new String[]{Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS}
                : new String[]{Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO};
            requestPermissions(perms, 1);
            Toast.makeText(this, "اجازه بده، دوباره بزن", Toast.LENGTH_LONG).show();
            return;
        }
        Intent i = new Intent(this, RecordService.class);
        i.putExtra("rotation", getDisplay().getRotation() * 90);
        startForegroundService(i);
    }
}
