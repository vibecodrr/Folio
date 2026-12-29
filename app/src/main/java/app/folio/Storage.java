package app.folio;

import android.Manifest;
import android.content.*;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.webkit.MimeTypeMap;
import androidx.core.content.FileProvider;
import org.json.*;

import java.io.*;
import java.util.*;

/** Read-only directory and category browser. All local paths stay in native code. */
final class Storage {
    static final String ROOT = "device";
    private final Context context;
    private final File root;
    private final Map<String, File> entries = new HashMap<>();

    Storage(Context context) {
        this.context = context;
        this.root = Environment.getExternalStorageDirectory();
    }

    boolean allowed() {
        return Build.VERSION.SDK_INT >= 30 ? Environment.isExternalStorageManager() :
                context.checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
    }

    boolean handles(String key) { return key.startsWith("local:") || ROOT.equals(key); }

    synchronized void reset() { entries.clear(); }

    private File checked(File file) throws IOException {
        if (!allowed() || file == null) throw new SecurityException();
        File safe = file.getCanonicalFile();
        String base = root.getCanonicalPath();
        if (!safe.getPath().equals(base) && !safe.getPath().startsWith(base + File.separator))
            throw new SecurityException();
        return safe;
    }

    synchronized Uri share(String key) throws IOException {
        File file = checked(entries.get(key));
        if (!file.isFile()) throw new FileNotFoundException();
        return FileProvider.getUriForFile(context,context.getPackageName()+".files",file);
    }

    private void add(JSONArray result, File file) throws JSONException {
        String key = "local:" + UUID.randomUUID();
        String name = file.getName();
        String suffix = name.substring(name.lastIndexOf('.')+1).toLowerCase(Locale.ROOT);
        boolean directory = file.isDirectory();
        String type = MimeTypeMap.getSingleton().getMimeTypeFromExtension(suffix);
        entries.put(key, file);
        result.put(new JSONObject().put("key",key).put("name",name).put("folder",directory)
                .put("size",directory ? -1 : file.length()).put("time", file.lastModified())
                .put("type",type == null ? "application/octet-stream" : type));
    }

    synchronized JSONArray list(String key) throws JSONException, IOException {
        JSONArray result = new JSONArray();
        File folder = checked(ROOT.equals(key) ? root : entries.get(key));
        File[] children = folder.listFiles();
        if (children == null) throw new IOException();
        for (File child : children) {
            if (child.canRead()) add(result, child);
        }
        return result;
    }

    // Query Android's media index rather than recursively scanning the filesystem.
    @SuppressWarnings("deprecation")
    synchronized JSONArray category(String key, boolean hidden) throws JSONException {
        if (!allowed()) throw new SecurityException();
        String match;
        switch (key) {
            case "image/*": match = "mime_type LIKE 'image/%'"; break;
            case "video/*": match = "mime_type LIKE 'video/%'"; break;
            case "audio/*": match = "mime_type LIKE 'audio/%'"; break;
            case "application/*": match = "(mime_type LIKE 'text/%' OR mime_type='application/pdf' OR "
                    + "mime_type LIKE 'application/vnd.%' OR mime_type='application/msword')"; break;
            default: throw new IllegalArgumentException();
        }
        JSONArray result = new JSONArray();
        try (Cursor c = context.getContentResolver().query(MediaStore.Files.getContentUri("external"),
                new String[]{MediaStore.MediaColumns.DATA},match,null,"date_modified DESC")) {
            if (c == null) throw new IllegalStateException();
            while (c.moveToNext()) {
                String path = c.getString(0);
                if (path == null || (!hidden && path.contains("/."))) continue;
                File file = new File(path);
                if (file.getPath().startsWith(root.getPath()+File.separator) && file.isFile() && file.canRead())
                    add(result,file);
            }
        }
        return result;
    }
}
