package com.crmusic.legacy.util;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import java.io.File;
import java.io.FileNotFoundException;

public class ApkProvider extends ContentProvider {

    public static final String AUTHORITY = "com.crmusic.legacy.apk";

    @Override
    public boolean onCreate() {
        return true;
    }

    public static Uri getUriForFile(File file) {
        return new Uri.Builder()
                .scheme("content")
                .authority(AUTHORITY)
                .path(file.getName())
                .build();
    }

    public static Uri getUriForDownloadFile(File file) {
        return new Uri.Builder()
                .scheme("content")
                .authority(AUTHORITY)
                .appendPath("files")
                .appendPath(file.getName())
                .build();
    }

    private static boolean isSafeName(String name) {
        return name != null && name.length() > 0
                && name.indexOf('/') < 0 && name.indexOf('\\') < 0
                && name.indexOf("..") < 0;
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {

        java.util.List<String> segs = uri.getPathSegments();
        if (segs != null && segs.size() == 2 && "files".equals(segs.get(0))) {
            String fileName = segs.get(1);
            if (!isSafeName(fileName)) throw new FileNotFoundException("Bad uri path: " + fileName);
            File f = new File(com.crmusic.legacy.util.CRDownloadManager.getDownloadDir(getContext()), fileName);
            if (!f.exists()) throw new FileNotFoundException(fileName);
            return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
        }
        String name = uri.getPath();
        if (name != null && name.startsWith("/")) {
            name = name.substring(1);
        }

        if (name == null || !name.endsWith(".apk")
                || name.indexOf('/') >= 0 || name.indexOf('\\') >= 0
                || name.indexOf("..") >= 0) {
            throw new FileNotFoundException("Bad uri path: " + name);
        }

        File file = new File(com.crmusic.legacy.util.CRDownloadManager.getUpdateDir(getContext()), name);
        if (!file.exists()) {

            File downloadDir = new File(getContext().getExternalFilesDir(null), "CRMusicDownload");
            file = new File(downloadDir, name);
        }
        if (!file.exists()) {
            throw new FileNotFoundException(name);
        }
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
        return null;
    }

    @Override
    public String getType(Uri uri) {
        return "application/vnd.android.package-archive";
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        return null;
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        return 0;
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        return 0;
    }
}
