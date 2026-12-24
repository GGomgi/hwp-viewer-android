package io.github.ggomgi.hannun;

import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.*;
import java.util.List;

public final class ShareProvider extends ContentProvider {
    static final String AUTH = "io.github.ggomgi.hannun.share";
    static Uri uri(File f, String name) {
        return new Uri.Builder().scheme("content").authority(AUTH)
            .appendPath(f.getName()).appendPath(name).build();
    }
    private File file(Uri uri) {
        List<String> parts = uri.getPathSegments();
        if (parts.size()!=2 || !parts.get(0).matches("[0-9a-f-]{36}\\.(hwp|hwpx|apk)"))
            throw new IllegalArgumentException("Unknown file");
        return new File(getContext().getCacheDir(),parts.get(0));
    }
    @Override public boolean onCreate(){ return true; }
    @Override public String getType(Uri uri){
        String path=file(uri).getName();
        if(path.endsWith(".apk")) return "application/vnd.android.package-archive";
        return path.endsWith(".hwpx")?"application/vnd.hancom.hwpx":"application/x-hwp";
    }
    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if(!"r".equals(mode)) throw new FileNotFoundException();
        return ParcelFileDescriptor.open(file(uri),ParcelFileDescriptor.MODE_READ_ONLY);
    }
    @Override public Cursor query(Uri uri,String[] columns,String where,String[] args,String sort){
        if(columns==null) columns=new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE};
        MatrixCursor c=new MatrixCursor(columns);
        MatrixCursor.RowBuilder row=c.newRow();
        for(String col:columns) {
            if(OpenableColumns.DISPLAY_NAME.equals(col)) row.add(uri.getLastPathSegment());
            else if(OpenableColumns.SIZE.equals(col)) row.add(file(uri).length());
            else row.add(null);
        }
        return c;
    }
    @Override public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
    @Override public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
    @Override public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
}
