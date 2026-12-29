package app.folio;

import android.app.AppOpsManager;
import android.content.Intent;
import android.location.Location;
import android.location.LocationManager;
import android.os.Looper;
import android.os.Process;
import org.json.JSONObject;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import java.time.Duration;
import java.util.*;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

/** Exercises the real service and its timers against a recording LocationManager. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = {30, 35}, shadows = PlaybackTest.Providers.class)
public class PlaybackTest {
    @Implements(LocationManager.class)
    public static class Providers {
        static final Map<String, Location> last = new HashMap<>();
        static final Set<String> registered = new HashSet<>();

        @Implementation protected boolean isLocationEnabled() { return true; }

        @Implementation protected List<String> getAllProviders() {
            return Arrays.asList("gps", "network", "fused");
        }

        @Implementation protected void addTestProvider(String name, boolean network, boolean satellite,
                boolean cell, boolean cost, boolean altitude, boolean speed, boolean bearing,
                int power, int accuracy) {
            registered.add(name);
        }

        @Implementation protected void setTestProviderEnabled(String name, boolean enabled) {
            assertTrue(registered.contains(name));
        }

        @Implementation protected void setTestProviderLocation(String name, Location value) {
            assertTrue(registered.contains(name));
            last.put(name, value);
        }

        @Implementation protected void removeTestProvider(String name) {
            registered.remove(name);
            last.remove(name);
        }
    }

    private SimulationService service;

    @Before public void init() {
        Providers.registered.clear();
        Providers.last.clear();
        service = Robolectric.buildService(SimulationService.class).create().get();
        permission(AppOpsManager.MODE_ALLOWED);
    }

    private void permission(int mode) {
        shadowOf(service.getSystemService(AppOpsManager.class)).setMode(
                AppOpsManager.OPSTR_MOCK_LOCATION, Process.myUid(), service.getPackageName(), mode);
    }

    private void command(String action, String points) {
        Intent intent = new Intent(service, SimulationService.class).setAction(action);
        intent.putExtra("plan", "{\"points\":" + points + ",\"speed\":36,\"loop\":false}");
        service.onStartCommand(intent, 0, 1);
    }

    private void advance(int seconds) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(seconds));
    }

    @Test public void routeMovesOnlyWhenPlaying() throws Exception {
        command("start", "[[51.50,-0.13],[51.51,-0.13]]");
        assertTrue(new JSONObject(SimulationService.status()).optBoolean("active"));
        assertEquals(3, Providers.last.size());
        Location start = Providers.last.get("gps");
        assertEquals(51.50, start.getLatitude(), 1e-5);
        assertEquals(10, start.getSpeed(), .01);

        advance(5);
        command("pause", null);
        Location paused = Providers.last.get("gps");
        assertEquals(50, start.distanceTo(paused), 1);
        assertEquals(0, paused.getSpeed(), 0);
        advance(5);
        assertEquals(0, paused.distanceTo(Providers.last.get("gps")), 0);

        command("resume", null);
        advance(5);
        assertEquals(50, paused.distanceTo(Providers.last.get("gps")), 1);
        command("stop", null);
        assertTrue(Providers.registered.isEmpty());
        assertEquals("{}", SimulationService.status());
    }

    @Test public void missingAccessPreventsRegistration() throws Exception {
        permission(AppOpsManager.MODE_IGNORED);
        command("start", "[[0,0]]");
        assertTrue(Providers.registered.isEmpty());
        assertTrue(new JSONObject(SimulationService.status()).has("error"));
    }

    @Test public void revokedAccessTriggersCleanup() throws Exception {
        command("start", "[[0,0]]");
        assertTrue(Providers.registered.contains("gps"));
        permission(AppOpsManager.MODE_IGNORED);
        advance(2);
        assertTrue(Providers.registered.isEmpty());
        assertTrue(new JSONObject(SimulationService.status()).has("error"));
    }

    @Test public void pinIsStationaryAndTimestamped() {
        command("start", "[[-20.25,110.75]]");
        advance(5);
        Location fix = Providers.last.get("gps");
        assertEquals(-20.25, fix.getLatitude(), 0);
        assertEquals(110.75, fix.getLongitude(), 0);
        assertEquals(0, fix.getSpeed(), 0);
        assertTrue(fix.hasAccuracy());
        assertTrue(fix.getTime() > 0);
        assertTrue(fix.getElapsedRealtimeNanos() > 0);
        service.onDestroy();
        assertTrue(Providers.registered.isEmpty());
    }
}
