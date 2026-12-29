package app.folio;

import android.app.*;
import android.content.Context;
import android.content.Intent;
import android.location.Location;
import android.location.LocationManager;
import android.location.provider.ProviderProperties;
import android.os.*;
import org.json.*;
import java.util.ArrayList;
import java.util.List;

public final class SimulationService extends Service {
    static final String START = "start", STOP = "stop", PAUSE = "pause", RESUME = "resume";
    private static final String CHANNEL = "simulation";
    private static final int ID = 17;
    private static volatile String state = "{}";
    private static volatile String plan;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final List<String> installed = new ArrayList<>();
    private LocationManager manager;
    private PowerManager.WakeLock lock;
    private Route route;
    private long epoch, elapsed;
    private boolean paused, finished;

    static String status() { return state; }
    static void clearError() { if (plan == null) state = "{}"; }
    static String currentPlan() { return plan; }

    static boolean selected(Context context) {
        AppOpsManager ops = context.getSystemService(AppOpsManager.class);
        return ops.checkOpNoThrow(AppOpsManager.OPSTR_MOCK_LOCATION, android.os.Process.myUid(),
                context.getPackageName()) == AppOpsManager.MODE_ALLOWED;
    }

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override public void onCreate() {
        manager = getSystemService(LocationManager.class);
        NotificationChannel channel = new NotificationChannel(CHANNEL, "Mock location",
                NotificationManager.IMPORTANCE_LOW);
        getSystemService(NotificationManager.class).createNotificationChannel(channel);
    }

    @Override public int onStartCommand(Intent intent, int flags, int id) {
        String action = intent == null ? STOP : intent.getAction();
        try {
            if (STOP.equals(action)) {
                close(null);
            } else if (START.equals(action)) {
                startForeground(ID, notification("Starting mock location"));
                if (route == null) begin(intent.getStringExtra("plan"));
            } else if (route == null) {
                close(null);
            } else {
                long now = SystemClock.elapsedRealtime();
                if (PAUSE.equals(action) && !paused) {
                    elapsed += now - epoch;
                    paused = true;
                } else if (RESUME.equals(action) && paused) {
                    epoch = now;
                    paused = false;
                }
                updateNotification();
                handler.removeCallbacksAndMessages(null);
                tick();
            }
        } catch (SecurityException e) {
            close("Select Folio as your mock location app in Developer options.");
        } catch (IllegalArgumentException e) {
            close(e.getMessage() == null ? "Check your route." : e.getMessage());
        } catch (Exception e) {
            close("Could not start the Android test provider. Check location and Developer options.");
        }
        return START_NOT_STICKY;
    }

    private void begin(String raw) throws JSONException {
        if (!selected(this)) throw new SecurityException();
        JSONObject input = new JSONObject(raw);
        JSONArray points = input.getJSONArray("points");
        double[] lat = new double[points.length()], lon = new double[points.length()];
        for (int i = 0; i < lat.length; i++) {
            lat[i] = points.getJSONArray(i).getDouble(0);
            lon[i] = points.getJSONArray(i).getDouble(1);
        }
        route = new Route(lat, lon, input.getDouble("speed"), input.getBoolean("loop"));
        addProvider(LocationManager.GPS_PROVIDER);
        // ROMs may reserve one or both of the secondary providers.
        for (String name : new String[]{LocationManager.NETWORK_PROVIDER, "fused"}) {
            try {
                if (manager.getAllProviders().contains(name)) addProvider(name);
            } catch (RuntimeException ignored) { removeProvider(name); }
        }
        lock = getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,
                getPackageName() + ":playback");
        lock.acquire(60 * 60 * 1000L);
        plan = raw;
        paused = finished = false;
        elapsed = 0;
        epoch = SystemClock.elapsedRealtime();
        updateNotification();
        tick();
    }

    @SuppressWarnings("deprecation")
    // These inlined constants have the same values as the original Criteria API on 28–30.
    @android.annotation.SuppressLint("InlinedApi")
    private void addProvider(String name) {
        boolean gps = LocationManager.GPS_PROVIDER.equals(name);
        manager.addTestProvider(name, false, gps, false, false, true, true, true,
                ProviderProperties.POWER_USAGE_LOW, ProviderProperties.ACCURACY_FINE);
        installed.add(name);
        manager.setTestProviderEnabled(name, true);
    }

    private void tick() {
        try {
            if (!selected(this)) throw new SecurityException();
            if (!manager.isLocationEnabled()) {
                close("Turn on device location and start again.");
                return;
            }
            if (!lock.isHeld()) lock.acquire(60 * 60 * 1000L);
            long runtime = elapsed + (paused ? 0 : SystemClock.elapsedRealtime() - epoch);
            Route.Fix fix = route.at(runtime);
            for (String name : new ArrayList<>(installed)) {
                Location location = new Location(name);
                location.setLatitude(fix.lat);
                location.setLongitude(fix.lon);
                location.setAccuracy(5);
                location.setAltitude(0);
                location.setBearing(fix.bearing);
                location.setSpeed(paused || fix.arrived ? 0 : (float) route.speed);
                location.setTime(System.currentTimeMillis());
                location.setElapsedRealtimeNanos(SystemClock.elapsedRealtimeNanos());
                try {
                    manager.setTestProviderLocation(name, location);
                } catch (RuntimeException e) {
                    if (name.equals(LocationManager.GPS_PROVIDER)) throw e;
                    removeProvider(name);
                }
            }
            if (finished != fix.arrived) {
                finished = fix.arrived;
                updateNotification();
            }
            state = new JSONObject().put("active",true).put("paused",paused)
                    .put("arrived",finished).put("lat",fix.lat).put("lon",fix.lon)
                    .put("progress",fix.progress).put("providers",new JSONArray(installed)).toString();
            handler.postDelayed(this::tick, finished || paused ? 1000 : 500);
        } catch (SecurityException e) {
            close("Mock location access was removed. Select Folio in Developer options.");
        } catch (Exception e) {
            close("Android stopped accepting test locations. Check your location settings.");
        }
    }

    private void updateNotification() {
        String detail = route.lat.length == 1 ? "Holding a pin" :
                finished ? "Holding the last point" : paused ? "Route paused" : "Playing a route";
        getSystemService(NotificationManager.class).notify(ID, notification(detail));
    }

    private Notification notification(String message) {
        int flags = PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT;
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this,MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP), flags);
        PendingIntent stop = PendingIntent.getService(this, 1,
                new Intent(this, SimulationService.class).setAction(STOP), flags);
        return new Notification.Builder(this,CHANNEL).setContentTitle("Mock location active")
                .setContentText(message).setContentIntent(open).setSmallIcon(R.drawable.ic_location)
                .setOngoing(true).setOnlyAlertOnce(true)
                .addAction(new Notification.Action.Builder(null, "Stop", stop).build()).build();
    }

    private void removeProvider(String name) {
        if (!installed.remove(name)) return;
        try { manager.removeTestProvider(name); } catch (RuntimeException ignored) { }
    }

    private void cleanup() {
        handler.removeCallbacksAndMessages(null);
        for (String name : new ArrayList<>(installed)) removeProvider(name);
        if (lock != null && lock.isHeld()) lock.release();
        route = null;
        plan = null;
        stopForeground(STOP_FOREGROUND_REMOVE);
    }

    private void close(String error) {
        cleanup();
        state = error == null ? "{}" : "{\"error\":" + JSONObject.quote(error) + "}";
        stopSelf();
    }

    @Override public void onTaskRemoved(Intent rootIntent) { close(null); }
    @Override public void onDestroy() {
        if (route != null) state = "{}";
        cleanup();
        super.onDestroy();
    }
}
