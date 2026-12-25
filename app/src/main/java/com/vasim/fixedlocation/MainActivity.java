package com.vasim.fixedlocation;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.AppOpsManager;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.location.LocationManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.provider.Settings;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Locale;

public class MainActivity extends Activity {

    private final Handler handler = new Handler(Looper.getMainLooper());
    private SharedPreferences prefs;
    private TextView status;
    private EditText coords;
    private Button toggle;

    private final Runnable refresh = new Runnable() {
        @Override
        public void run() {
            boolean on = MockLocationService.running;
            if (on) {
                status.setText("Fixed at "
                        + prefs.getString(MockLocationService.KEY_COORDS, ""));
            } else if (MockLocationService.lastError != null) {
                status.setText(MockLocationService.lastError);
            } else {
                status.setText("Off. The phone is using its real location.");
            }
            toggle.setText(on ? "Stop" : "Start");
            coords.setEnabled(!on);
            handler.postDelayed(this, 500);
        }
    };

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_main);
        prefs = getSharedPreferences(MockLocationService.PREFS, MODE_PRIVATE);
        status = findViewById(R.id.status);
        coords = findViewById(R.id.coords);
        toggle = findViewById(R.id.toggle);

        if (state == null) {
            coords.setText(prefs.getString(MockLocationService.KEY_COORDS, ""));
        }
        toggle.setOnClickListener(v -> {
            if (MockLocationService.running) {
                stopService(new Intent(this, MockLocationService.class));
            } else {
                start();
            }
        });
        findViewById(R.id.map).setOnClickListener(v -> showOnMap());

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[] {Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh.run();
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(refresh);
        super.onPause();
    }

    private double[] readPoint() {
        double[] p = CoordinateParser.parse(coords.getText().toString());
        coords.setError(p == null ? "Enter it like 19.0760, 72.8777" : null);
        return p;
    }

    private void start() {
        double[] p = readPoint();
        if (p == null) return;

        // The permission is what counts. If it was granted by an adb command, Android
        // accepts mock locations even while Developer options is off.
        if (!isMockApp()) {
            boolean devOn = Settings.Global.getInt(getContentResolver(),
                    Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) != 0;
            if (devOn) {
                ask("Select this app",
                        "In Developer options, open \"Select mock location app\" and choose "
                                + "Fixed Location. Then come back here.",
                        Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS);
            } else {
                ask("Turn on Developer options",
                        "In About phone, tap Build number 7 times. On some phones it is under "
                                + "Software information. Then come back here.",
                        Settings.ACTION_DEVICE_INFO_SETTINGS);
            }
            return;
        }
        LocationManager lm = (LocationManager) getSystemService(LOCATION_SERVICE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && !lm.isLocationEnabled()) {
            ask("Turn on Location",
                    "Other apps get no position at all while Location is off.",
                    Settings.ACTION_LOCATION_SOURCE_SETTINGS);
            return;
        }

        String clean = String.format(Locale.US, "%.7f, %.7f", p[0], p[1]);
        prefs.edit().putString(MockLocationService.KEY_COORDS, clean).commit();
        coords.setText(clean);
        startForegroundService(new Intent(this, MockLocationService.class));
    }

    @SuppressWarnings("deprecation")
    private boolean isMockApp() {
        AppOpsManager ops = (AppOpsManager) getSystemService(APP_OPS_SERVICE);
        return ops.checkOpNoThrow(AppOpsManager.OPSTR_MOCK_LOCATION,
                Process.myUid(), getPackageName()) == AppOpsManager.MODE_ALLOWED;
    }

    private void ask(String title, String message, String settingsAction) {
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton("Open settings", (d, w) -> open(new Intent(settingsAction)))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showOnMap() {
        double[] p = readPoint();
        if (p == null) return;
        String at = String.format(Locale.US, "%.7f,%.7f", p[0], p[1]);
        open(new Intent(Intent.ACTION_VIEW, Uri.parse("geo:" + at + "?q=" + at)));
    }

    private void open(Intent intent) {
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "This phone has no screen for that.", Toast.LENGTH_LONG).show();
        }
    }
}
