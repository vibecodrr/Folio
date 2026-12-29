package app.folio;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.Insets;
import android.location.*;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.webkit.*;
import android.widget.FrameLayout;
import org.json.*;

import java.io.*;
import java.util.*;
import java.util.concurrent.*;

public final class MainActivity extends Activity {
    private static final int TREE = 10, FILE = 11, NOTIFICATIONS = 12, STORAGE = 13;
    private static final String ORIGIN = "https://appassets.androidplatform.net/";
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final ExecutorService geocoding = Executors.newSingleThreadExecutor();
    private WebView web;
    private Files files;
    private Storage storage;
    private String requestedPlan;

    @Override @SuppressLint("SetJavaScriptEnabled")
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        files = new Files(this);
        storage = new Storage(this);
        web = new WebView(this);
        FrameLayout frame = new FrameLayout(this);
        frame.addView(web);
        if (Build.VERSION.SDK_INT >= 35) {
            frame.setOnApplyWindowInsetsListener((v, insets) -> {
                Insets edge = insets.getInsets(android.view.WindowInsets.Type.systemBars()
                        | android.view.WindowInsets.Type.displayCutout() | android.view.WindowInsets.Type.ime());
                v.setPadding(edge.left, edge.top, edge.right, edge.bottom);
                return android.view.WindowInsets.CONSUMED;
            });
        }
        setContentView(frame);
        WebSettings settings = web.getSettings();
        settings.setAllowContentAccess(false);
        settings.setAllowFileAccess(false);
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setGeolocationEnabled(false);
        settings.setUserAgentString(settings.getUserAgentString() + " Folio/1.1 (+https://github.com/vibecodrr/Folio)");
        web.setWebViewClient(new AssetClient());
        web.addJavascriptInterface(new Bridge(), "Folio");
        web.loadUrl(ORIGIN + "index.html");
    }

    // No remote HTML, script, subframes, file access or in-WebView navigation.
    private final class AssetClient extends WebViewClient {
        @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
            if (request.isForMainFrame() && request.hasGesture()
                    && "https://www.openstreetmap.org/copyright".equals(request.getUrl().toString())) {
                launch(new Intent(Intent.ACTION_VIEW,request.getUrl()));
            }
            return true;
        }

        @Override public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
            String url = request.getUrl().toString();
            if (url.startsWith(ORIGIN)) {
                String path = url.substring(ORIGIN.length());
                if (path.matches("[a-z]+\\.(html|css|js)")) {
                    String mime = path.endsWith(".js") ? "application/javascript" :
                            path.endsWith(".css") ? "text/css" : "text/html";
                    try {
                        return new WebResourceResponse(mime, "utf-8", getAssets().open(path));
                    } catch (IOException ignored) { }
                }
            } else if (!request.isForMainFrame() && url.matches("https://tile\\.openstreetmap\\.org/\\d+/\\d+/\\d+\\.png")) {
                return null;
            }
            return new WebResourceResponse("text/plain","utf-8",403,"Blocked",null,null);
        }
    }

    private void emit(String event, Object value) {
        runOnUiThread(() -> {
            if (!isDestroyed() && !isFinishing()) {
                web.evaluateJavascript("window.receive(" + JSONObject.quote(event) + ","
                        + JSONObject.quote(String.valueOf(value)) + ")", null);
            }
        });
    }

    private void launch(Intent intent) {
        try { startActivity(intent); }
        catch (RuntimeException e) { emit("message","No app is available to open this."); }
    }

    private void viewFile(Uri uri, String type) {
        runOnUiThread(() -> launch(new Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, type == null ? "*/*" : type)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)));
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request,result,data);
        if (request == STORAGE) {
            emit("access",storage.allowed());
            return;
        }
        if (result != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (!"content".equals(uri.getScheme())) return;
        io.execute(() -> {
            try {
                getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (SecurityException e) {
                emit("message","This provider does not support saved access.");
            }
            try {
                if (request == FILE) viewFile(uri, getContentResolver().getType(uri));
                emit("home",files.home());
            } catch (Exception e) { emit("fileError","Could not open that selection."); }
        });
    }

    private void startPlayback() {
        String plan = requestedPlan;
        requestedPlan = null;
        if (plan == null) return;
        try {
            startForegroundService(new Intent(this,SimulationService.class)
                    .setAction(SimulationService.START).putExtra("plan",plan));
        } catch (RuntimeException failure) {
            emit("startError","Android did not allow the service to start. Try again with Folio open.");
        }
    }

    @Override public void onRequestPermissionsResult(int request, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(request,permissions,results);
        if (request == NOTIFICATIONS) startPlayback();
        if (request == STORAGE) emit("access",storage.allowed());
    }

    private final class Bridge {
        @JavascriptInterface public boolean deviceAccess() { return storage.allowed(); }

        @JavascriptInterface public void manageFiles() {
            runOnUiThread(() -> {
                Uri app = Uri.parse("package:" + getPackageName());
                try {
                    if (Build.VERSION.SDK_INT >= 30) {
                        startActivityForResult(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, app), STORAGE);
                    } else if (storage.allowed()) {
                        startActivityForResult(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, app), STORAGE);
                    } else {
                        requestPermissions(new String[]{Manifest.permission.READ_EXTERNAL_STORAGE}, STORAGE);
                    }
                } catch (ActivityNotFoundException e) {
                    launch(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, app));
                }
            });
        }

        @JavascriptInterface public void browse(String key, boolean hidden) {
            io.execute(() -> {
                try {
                    if (key.isEmpty()) {
                        storage.reset();
                        emit("home",files.home());
                    } else if (storage.handles(key)) {
                        emit("children",storage.list(key));
                    } else if (key.startsWith("category:")) {
                        emit("children",storage.category(key.substring(9),hidden));
                    } else emit("children",files.children(key));
                } catch (Exception e) { emit("fileError","Folder unavailable. Try adding it again."); }
            });
        }

        @JavascriptInterface public void openFile(String key) {
            io.execute(() -> {
                try {
                    Uri uri = storage.handles(key) ? storage.share(key) : files.uri(key);
                    viewFile(uri, getContentResolver().getType(uri));
                } catch (RuntimeException | IOException e) { emit("message","File unavailable."); }
            });
        }

        @JavascriptInterface public void forget(String key) {
            io.execute(() -> {
                try {
                    files.forget(key);
                    emit("home",files.home());
                } catch (Exception e) { emit("message","Could not remove this shortcut."); }
            });
        }

        @JavascriptInterface public void pick(String type) {
            runOnUiThread(() -> {
                boolean tree = "folder".equals(type);
                Intent intent = new Intent(tree ? Intent.ACTION_OPEN_DOCUMENT_TREE : Intent.ACTION_OPEN_DOCUMENT)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
                if (!tree) {
                    intent.setType(type).addCategory(Intent.CATEGORY_OPENABLE);
                    if ("application/*".equals(type)) {
                        intent.setType("*/*").putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"application/*", "text/*"});
                    }
                }
                try { startActivityForResult(intent,tree ? TREE : FILE); }
                catch (RuntimeException e) { emit("message","This device has no system file picker."); }
            });
        }

        @JavascriptInterface public void find(String query) {
            geocoding.execute(() -> {
                JSONArray results = new JSONArray();
                try {
                    Geocoder geo = new Geocoder(MainActivity.this, Locale.getDefault());
                    List<Address> found = geo.getFromLocationName(query, 5);
                    if (found != null) for (Address a : found) {
                        if (a.hasLatitude() && a.hasLongitude()) results.put(new JSONObject()
                                .put("name", a.getAddressLine(0)).put("lat",a.getLatitude())
                                .put("lon",a.getLongitude()));
                    }
                } catch (Exception ignored) { }
                emit("places",results);
            });
        }

        @JavascriptInterface public String readiness() {
            if (!SimulationService.selected(MainActivity.this)) return "developer";
            if (!getSystemService(LocationManager.class).isLocationEnabled()) return "location";
            return "ready";
        }

        @JavascriptInterface public void settings(String page) {
            runOnUiThread(() -> launch(new Intent("location".equals(page)
                    ? Settings.ACTION_LOCATION_SOURCE_SETTINGS : Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)));
        }

        @JavascriptInterface public String status() { return SimulationService.status(); }
        @JavascriptInterface public String currentPlan() { return SimulationService.currentPlan(); }

        @JavascriptInterface public void start(String raw) {
            runOnUiThread(() -> {
                if (raw.length() > 65536) {
                    emit("startError","This route is too large.");
                    return;
                }
                SimulationService.clearError();
                requestedPlan = raw;
                if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                        != PackageManager.PERMISSION_GRANTED && !getPreferences(MODE_PRIVATE).getBoolean("asked",false)) {
                    getPreferences(MODE_PRIVATE).edit().putBoolean("asked",true).apply();
                    requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},NOTIFICATIONS);
                } else startPlayback();
            });
        }

        @JavascriptInterface public void control(String command) {
            if (!Arrays.asList("pause","resume","stop").contains(command)) return;
            runOnUiThread(() -> {
                try { startService(new Intent(MainActivity.this,SimulationService.class).setAction(command)); }
                catch (RuntimeException e) { emit("message","Could not change playback."); }
            });
        }
    }

    @SuppressWarnings("deprecation")
    @Override public void onBackPressed() {
        web.evaluateJavascript("window.goBack && window.goBack()", result -> {
            if (!"true".equals(result)) moveTaskToBack(true);
        });
    }

    @Override protected void onDestroy() {
        io.shutdownNow();
        geocoding.shutdownNow();
        web.destroy();
        super.onDestroy();
    }
}
