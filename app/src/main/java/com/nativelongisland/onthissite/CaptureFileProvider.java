package com.nativelongisland.onthissite;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Build;
import android.os.ParcelFileDescriptor;
import java.io.OutputStream;
import android.provider.OpenableColumns;
import java.io.File;
import java.io.FileNotFoundException;
import java.util.List;

/**
 * Narrow provider for camera output owned by the app. Keeping captures
 * in app-private storage avoids MediaStore ownership and READ_MEDIA_IMAGES
 * changes across Android/Samsung camera releases.
 */
public class CaptureFileProvider extends ContentProvider {
    static final String AUTHORITY = BuildConfig.APPLICATION_ID + ".capture";
    private static final String CAPTURE_DIRECTORY = "camera-captures";

    static Uri createCommentCaptureUri(Context context) throws Exception {
        return createCaptureUri(context, "comment-photo-");
    }

    static Uri createPlantCaptureUri(Context context) throws Exception {
        return createCaptureUri(context, "plant-photo-");
    }

    static Uri createWebCaptureUri(Context context) throws Exception {
        return createCaptureUri(context, "web-photo-");
    }

    /** Where an AR video records; kept for sharing if the phone won't let it into Photos. */
    static File createArVideoFile(Context context) throws Exception {
        File directory = new File(context.getCacheDir(), CAPTURE_DIRECTORY);
        if (!directory.exists() && !directory.mkdirs()) {
            throw new Exception("Could not create the private camera directory.");
        }
        return File.createTempFile("ar-video-", ".mp4", directory);
    }

    static Uri uriFor(File file) {
        return new Uri.Builder()
            .scheme("content")
            .authority(AUTHORITY)
            .appendPath(file.getName())
            .build();
    }

    /** An AR photo kept for sharing when the phone won't let it into Photos. */
    static Uri createArPhotoUri(Context context) throws Exception {
        return createCaptureUri(context, "ar-photo-");
    }

    private static Uri createCaptureUri(Context context, String prefix) throws Exception {
        File directory = new File(context.getCacheDir(), CAPTURE_DIRECTORY);
        if (!directory.exists() && !directory.mkdirs()) {
            throw new Exception("Could not create the private camera directory.");
        }
        File file = File.createTempFile(prefix, ".jpg", directory);
        return new Uri.Builder()
            .scheme("content")
            .authority(AUTHORITY)
            .appendPath(file.getName())
            .build();
    }

    /** Saves a JPEG to Photos in an "On This Site" album; null when this phone won't allow it. */
    static Uri savePhotoToGallery(Context context, byte[] jpeg, String name) {
        android.content.ContentResolver resolver = context.getContentResolver();
        android.content.ContentValues values = new android.content.ContentValues();
        values.put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, name);
        values.put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
        values.put(android.provider.MediaStore.Images.Media.DATE_TAKEN, System.currentTimeMillis());
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            values.put(android.provider.MediaStore.Images.Media.RELATIVE_PATH, "Pictures/On This Site");
            values.put(android.provider.MediaStore.Images.Media.IS_PENDING, 1);
        }
        Uri uri = null;
        try {
            uri = resolver.insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
            if (uri == null) return null;
            try (OutputStream output = resolver.openOutputStream(uri)) {
                if (output == null) throw new java.io.IOException("no output stream");
                output.write(jpeg);
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                android.content.ContentValues ready = new android.content.ContentValues();
                ready.put(android.provider.MediaStore.Images.Media.IS_PENDING, 0);
                if (resolver.update(uri, ready, null, null) != 1) throw new java.io.IOException("Photo not published");
            }
            return uri;
        } catch (Exception error) {
            // Before Android 10 saving to Photos needs a storage permission this app doesn't ask for.
            android.util.Log.w("OnThisSite", "Photo not saved to Photos: " + error.getMessage());
            if (uri != null) {
                try {
                    resolver.delete(uri, null, null);
                } catch (RuntimeException ignored) {
                }
            }
            return null;
        }
    }

    /** A private copy that can still be shared when Photos is off limits. */
    static Uri savePhotoForSharing(Context context, byte[] jpeg) {
        try {
            Uri uri = CaptureFileProvider.createArPhotoUri(context);
            try (OutputStream output = context.getContentResolver().openOutputStream(uri)) {
                if (output == null) throw new java.io.IOException("no output stream");
                output.write(jpeg);
            }
            return uri;
        } catch (Exception error) {
            android.util.Log.w("OnThisSite", "Photo not kept for sharing: " + error.getMessage());
            return null;
        }
    }

    private File resolveCaptureFile(Uri uri) throws FileNotFoundException {
        if (uri == null || !AUTHORITY.equals(uri.getAuthority())) {
            throw new FileNotFoundException("Unknown capture URI.");
        }
        List<String> segments = uri.getPathSegments();
        if (segments.size() != 1) throw new FileNotFoundException("Invalid capture path.");
        String name = segments.get(0);
        if (!name.matches("(?:comment|plant|web|ar)-photo-[A-Za-z0-9._-]+\\.jpg|ar-video-[A-Za-z0-9._-]+\\.mp4")) {
            throw new FileNotFoundException("Invalid capture filename.");
        }
        File directory = new File(getContext().getCacheDir(), CAPTURE_DIRECTORY);
        File file = new File(directory, name);
        try {
            if (!file.getCanonicalPath().startsWith(directory.getCanonicalPath() + File.separator)) {
                throw new FileNotFoundException("Capture path escaped its directory.");
            }
        } catch (Exception error) {
            throw new FileNotFoundException("Could not resolve capture file.");
        }
        return file;
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public String getType(Uri uri) {
        String path = uri == null ? null : uri.getLastPathSegment();
        return path != null && path.endsWith(".mp4") ? "video/mp4" : "image/jpeg";
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        File file = resolveCaptureFile(uri);
        int flags = mode != null && mode.contains("w")
            ? ParcelFileDescriptor.MODE_CREATE | ParcelFileDescriptor.MODE_TRUNCATE | ParcelFileDescriptor.MODE_READ_WRITE
            : ParcelFileDescriptor.MODE_READ_ONLY;
        return ParcelFileDescriptor.open(file, flags);
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
        try {
            File file = resolveCaptureFile(uri);
            String[] columns = projection == null
                ? new String[] { OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE }
                : projection;
            MatrixCursor cursor = new MatrixCursor(columns, 1);
            MatrixCursor.RowBuilder row = cursor.newRow();
            for (String column : columns) {
                if (OpenableColumns.DISPLAY_NAME.equals(column)) row.add(file.getName());
                else if (OpenableColumns.SIZE.equals(column)) row.add(file.length());
                else row.add(null);
            }
            return cursor;
        } catch (FileNotFoundException error) {
            return new MatrixCursor(projection == null ? new String[0] : projection, 0);
        }
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        try {
            return resolveCaptureFile(uri).delete() ? 1 : 0;
        } catch (FileNotFoundException error) {
            return 0;
        }
    }

    @Override public Uri insert(Uri uri, ContentValues values) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) { return 0; }
}
