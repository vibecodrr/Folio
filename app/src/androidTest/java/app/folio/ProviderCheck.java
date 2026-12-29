package app.folio;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.*;
import android.os.*;
import android.util.Log;
import org.json.JSONObject;

import java.io.*;
import java.nio.charset.StandardCharsets;

/** Run with am instrument on a test device where Folio is selected for mock locations. */
public final class ProviderCheck extends Instrumentation {
    private final StringBuilder report = new StringBuilder();

    @Override public void onCreate(Bundle args) {
        super.onCreate(args);
        start();
    }

    private void log(String line) {
        Log.i("ProviderCheck",line);
        report.append(line).append('\n');
    }

    private void command(String action, String points) {
        Context ctx = getTargetContext();
        Intent intent = new Intent(ctx, SimulationService.class).setAction(action);
        if (points != null) {
            intent.putExtra("plan","{\"points\":" + points + ",\"loop\":false,\"speed\":36}");
            ctx.startForegroundService(intent);
        } else {
            ctx.startService(intent);
        }
    }

    private JSONObject await(String key, boolean value) throws Exception {
        long until = SystemClock.elapsedRealtime() + 90000;
        while (SystemClock.elapsedRealtime() < until) {
            JSONObject state = new JSONObject(SimulationService.status());
            if (state.has("error")) throw new AssertionError(state.toString());
            if (state.optBoolean(key)==value) {
                log(state.toString());
                return state;
            }
            SystemClock.sleep(250);
        }
        throw new AssertionError("Timeout waiting for " + key + "=" + value);
    }

    private String dumpGps() throws Exception {
        ParcelFileDescriptor pipe = getUiAutomation().executeShellCommand("dumpsys location");
        StringBuilder dump = new StringBuilder();
        try (BufferedReader input = new BufferedReader(new InputStreamReader(
                new ParcelFileDescriptor.AutoCloseInputStream(pipe),StandardCharsets.UTF_8))) {
            String line;
            while ((line=input.readLine())!=null) {
                if (line.contains("gps") || line.contains("mock") || line.contains("Mock")) {
                    dump.append(line).append('\n');
                }
            }
        }
        return dump.toString();
    }

    @Override public void onStart() {
        int result = Activity.RESULT_CANCELED;
        try {
            if (!SimulationService.selected(getTargetContext()))
                throw new AssertionError("Select Folio in Developer options first");
            command("start","[[51.505,-0.125]]");
            JSONObject pin = await("active",true);
            if (!pin.getBoolean("arrived") || pin.getDouble("lat") != 51.505) throw new AssertionError("pin");
            String providers = dumpGps();
            log(providers);
            if (!providers.toLowerCase(java.util.Locale.ROOT).contains("mock"))
                throw new AssertionError("Android did not report a mock provider");
            command("stop",null);
            await("active",false);
            command("start","[[51.505,-0.125],[51.505,-0.025],[51.515,-0.025]]");
            await("active",true);
            SystemClock.sleep(2000);
            command("pause",null);
            JSONObject paused = await("paused",true);
            double distance = paused.getDouble("progress");
            SystemClock.sleep(1800);
            if (distance<=0 || await("paused",true).getDouble("progress")!=distance)
                throw new AssertionError("Position changed while paused");
            command("resume",null);
            await("paused",false);
            SystemClock.sleep(2000);
            if (await("active",true).getDouble("progress")<=distance)
                throw new AssertionError("No movement after resume");
            command("stop",null);
            await("active",false);
            String restored = dumpGps();
            log(restored);
            if (restored.contains("MockProvider") || restored.contains("MockLocationProvider"))
                throw new AssertionError("Test provider left installed");
            log("PASS: pin, route, pause, resume, stop");
            result = Activity.RESULT_OK;
        } catch (Throwable e) {
            log(Log.getStackTraceString(e));
        } finally {
            getTargetContext().stopService(new Intent(getTargetContext(), SimulationService.class));
            Bundle out = new Bundle();
            out.putString("stream",report.toString());
            finish(result,out);
        }
    }
}
