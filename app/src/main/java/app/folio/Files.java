package app.folio;

import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.Environment;
import android.os.StatFs;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import org.json.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** Only exposes opaque handles to entries granted through Android's document picker. */
final class Files {
    private final ContentResolver resolver;
    private final Map<String, Uri> handles = new ConcurrentHashMap<>();
    private static final String[] COLUMNS = {Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME,
            Document.COLUMN_MIME_TYPE, Document.COLUMN_SIZE, Document.COLUMN_LAST_MODIFIED};

    Files(Context context) { resolver = context.getContentResolver(); }

    private JSONObject entry(Cursor c, Uri uri, long time) throws JSONException {
        String key = UUID.randomUUID().toString();
        handles.put(key, uri);
        return new JSONObject().put("key", key).put("name", c.isNull(1) ? "Untitled" : c.getString(1))
                .put("folder", Document.MIME_TYPE_DIR.equals(c.getString(2)))
                .put("type", c.getString(2)).put("size", c.isNull(3) ? -1 : c.getLong(3))
                .put("time", time > 0 ? time : c.getLong(4));
    }

    JSONObject home() throws JSONException {
        handles.clear();
        StatFs fs = new StatFs(Environment.getDataDirectory().getPath());
        JSONArray items = new JSONArray();
        for (UriPermission permission : resolver.getPersistedUriPermissions()) {
            if (!permission.isReadPermission()) continue;
            Uri grant = permission.getUri();
            Uri item = DocumentsContract.isTreeUri(grant) ?
                    DocumentsContract.buildDocumentUriUsingTree(grant, DocumentsContract.getTreeDocumentId(grant)) : grant;
            try (Cursor c = resolver.query(item, COLUMNS, null, null, null)) {
                if (c != null && c.moveToFirst()) items.put(entry(c, item, permission.getPersistedTime()));
            } catch (RuntimeException unavailable) {
                // A disconnected cloud account or drive can be available again later.
            }
        }
        return new JSONObject().put("total",fs.getTotalBytes()).put("free",fs.getAvailableBytes())
                .put("items",items);
    }

    JSONArray children(String key) throws JSONException {
        Uri folder = uri(key);
        Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(folder,
                DocumentsContract.getDocumentId(folder));
        JSONArray items = new JSONArray();
        try (Cursor c = resolver.query(children,COLUMNS,null,null,null)) {
            if (c == null) throw new IllegalStateException();
            while (c.moveToNext()) {
                Uri file = DocumentsContract.buildDocumentUriUsingTree(folder,c.getString(0));
                items.put(entry(c,file,0));
            }
        }
        return items;
    }

    Uri uri(String key) {
        Uri item = handles.get(key);
        if (item == null) throw new IllegalStateException();
        return item;
    }

    void forget(String key) {
        Uri item = uri(key);
        Uri grant = DocumentsContract.isTreeUri(item) ?
                DocumentsContract.buildTreeDocumentUri(item.getAuthority(),DocumentsContract.getTreeDocumentId(item)) : item;
        resolver.releasePersistableUriPermission(grant, Intent.FLAG_GRANT_READ_URI_PERMISSION);
    }
}
