package com.vasim.fixedlocation;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.SharedPreferences;
import android.location.Location;
import android.location.LocationManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;

import java.util.ArrayList;
import java.util.List;

/** Replaces the phone's location providers with test providers that report one fixed point. */
public class MockLocationService extends Service {

    static final String PREFS = "settings";
    static final String KEY_COORDS = "coords";
    static final String ACTION_STOP = "com.vasim.fixedlocation.STOP";

    /** Read by the activity, which runs in the same process. */
    static volatile boolean running;
    static volatile String lastError;

    private static final String CHANNEL = "mock";
    private static final int NOTIFICATION_ID = 1;
    private static final long INTERVAL_MS = 1000;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final List<String> active = new ArrayList<>();
    private LocationManager locationManager;
    private double latitude;
    private double longitude;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (pushLocation()) {
                handler.postDelayed(this, INTERVAL_MS);
            } else {
                fail("Android stopped accepting the location. Check that Fixed Location is still "
                        + "the selected mock location app.");
            }
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        locationManager = (LocationManager) getSystemService(LOCATION_SERVICE);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }

        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        double[] point = CoordinateParser.parse(prefs.getString(KEY_COORDS, null));

        // Must come first: Android kills the app if a foreground service skips this call.
        startForeground(NOTIFICATION_ID, buildNotification(point));

        if (point == null) {
            fail("No location saved.");
            return START_NOT_STICKY;
        }
        latitude = point[0];
        longitude = point[1];
        lastError = null;

        handler.removeCallbacks(tick);
        if (active.isEmpty()) addProviders();
        if (active.isEmpty()) {
            fail("Fixed Location is not selected as the mock location app.");
            return START_NOT_STICKY;
        }
        running = true;
        tick.run();
        return START_STICKY;
    }

    private void addProviders() {
        List<String> names = new ArrayList<>();
        names.add(LocationManager.GPS_PROVIDER);
        names.add(LocationManager.NETWORK_PROVIDER);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            names.add(LocationManager.FUSED_PROVIDER);
        }
        for (String name : names) {
            try {
                try {
                    // Clears a leftover from an earlier run that was killed.
                    locationManager.removeTestProvider(name);
                } catch (IllegalArgumentException ignored) {
                    // There was none.
                }
                // The two 1s are POWER_LOW and ACCURACY_FINE.
                locationManager.addTestProvider(name, false, false, false, false,
                        true, true, true, 1, 1);
                locationManager.setTestProviderEnabled(name, true);
                active.add(name);
            } catch (SecurityException | IllegalArgumentException ignored) {
                // Not permitted, or this phone lacks the provider. Others may still work.
            }
        }
    }

    private boolean pushLocation() {
        boolean any = false;
        for (String name : active) {
            Location l = new Location(name);
            l.setLatitude(latitude);
            l.setLongitude(longitude);
            l.setAltitude(0);
            l.setAccuracy(3f);
            l.setSpeed(0f);
            l.setTime(System.currentTimeMillis());
            l.setElapsedRealtimeNanos(SystemClock.elapsedRealtimeNanos());
            try {
                locationManager.setTestProviderLocation(name, l);
                any = true;
            } catch (SecurityException | IllegalArgumentException ignored) {
                // Handled by the caller if every provider refuses.
            }
        }
        return any;
    }

    private void fail(String message) {
        lastError = message;
        running = false;
        stopSelf();
    }

    private Notification buildNotification(double[] point) {
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(
                CHANNEL, "Fixed location active", NotificationManager.IMPORTANCE_LOW));

        PendingIntent open = PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        PendingIntent stop = PendingIntent.getService(this, 1,
                new Intent(this, MockLocationService.class).setAction(ACTION_STOP),
                PendingIntent.FLAG_IMMUTABLE);

        return new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_pin)
                .setContentTitle("Location is fixed")
                .setContentText(point == null ? "" : point[0] + ", " + point[1])
                .setContentIntent(open)
                .setOngoing(true)
                .addAction(new Notification.Action.Builder(null, "Stop", stop).build())
                .build();
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacks(tick);
        for (String name : active) {
            try {
                locationManager.removeTestProvider(name);
            } catch (SecurityException | IllegalArgumentException ignored) {
                // Already gone.
            }
        }
        active.clear();
        running = false;
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
