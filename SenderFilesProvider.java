package com.meyer.unified;
import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import java.io.*;
import java.util.Locale;

/**
 * Minimal FileProvider for the sender gaps (no androidx in this build),
 * same pattern as ReportProvider but with correct MIME types.
 *
 * Serves two cache sub-directories only:
 *   content://com.meyer.unified.senderfiles/images/<file>  (WhatsApp share)
 *   content://com.meyer.unified.senderfiles/files/<file>   (CSV/XLSX export share)
 * Path traversal is rejected: only the last path segment is ever used.
 *
 * Manifest entry needed (see INTEGRATION.md):
 *   <provider android:name=".SenderFilesProvider"
 *       android:authorities="com.meyer.unified.senderfiles"
 *       android:exported="false" android:grantUriPermissions="true"/>
 */
public class SenderFilesProvider extends ContentProvider {
    static final String AUTHORITY = "com.meyer.unified.senderfiles";

    static Uri imageUri(String fileName) {
        return Uri.parse("content://" + AUTHORITY + "/images/" + Uri.encode(safeName(fileName)));
    }
    static Uri fileUri(String fileName) {
        return Uri.parse("content://" + AUTHORITY + "/files/" + Uri.encode(safeName(fileName)));
    }
    static String safeName(String n) {
        String s = n == null ? "" : n.replace("\\", "/");
        int slash = s.lastIndexOf('/');
        if (slash >= 0) s = s.substring(slash + 1);
        s = s.replaceAll("[^A-Za-z0-9._\\-\\u0600-\\u06FF ]", "_");
        return s.isEmpty() || s.equals(".") || s.equals("..") ? "file" : s;
    }
    static String mimeFor(String name) {
        String n = name == null ? "" : name.toLowerCase(Locale.US);
        if (n.endsWith(".png")) return "image/png";
        if (n.endsWith(".webp")) return "image/webp";
        if (n.endsWith(".gif")) return "image/gif";
        if (n.endsWith(".jpg") || n.endsWith(".jpeg")) return "image/jpeg";
        if (n.endsWith(".csv")) return "text/csv";
        if (n.endsWith(".tsv")) return "text/tab-separated-values";
        if (n.endsWith(".xlsx"))
            return "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
        if (n.endsWith(".json")) return "application/json";
        return "application/octet-stream";
    }

    public boolean onCreate() { return true; }

    File fileFor(Uri u) {
        String kind = u.getPathSegments().size() > 0 ? u.getPathSegments().get(0) : "";
        String sub = "images".equals(kind) ? "sender-images" : "sender-files";
        File dir = new File(getContext().getCacheDir(), sub);
        if (!dir.exists()) dir.mkdirs();
        return new File(dir, safeName(u.getLastPathSegment()));
    }

    public Cursor query(Uri u, String[] p, String s, String[] a, String o) {
        MatrixCursor c = new MatrixCursor(new String[]{"_display_name", "_size"});
        File f = fileFor(u);
        c.addRow(new Object[]{f.getName(), f.length()});
        return c;
    }
    public String getType(Uri u) { return mimeFor(u.getLastPathSegment()); }
    public Uri insert(Uri u, ContentValues v) { return null; }
    public int delete(Uri u, String s, String[] a) { return 0; }
    public int update(Uri u, ContentValues v, String s, String[] a) { return 0; }
    public ParcelFileDescriptor openFile(Uri u, String mode) throws FileNotFoundException {
        return ParcelFileDescriptor.open(fileFor(u), ParcelFileDescriptor.MODE_READ_ONLY);
    }
}
