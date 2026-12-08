package com.erenaltun.offmusic;

import android.content.Context;
import android.net.Uri;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;

/**
 * OffMusic ile indirilen şarkıların kapak resimlerini uygulamanın kendi klasöründe saklar.
 * Dosya adı = şarkının MediaStore id'si (ör. covers/1234.jpg).
 */
public final class CoverStore {

    private CoverStore() {
    }

    public static File file(Context context, long audioId) {
        File dir = new File(context.getFilesDir(), "covers");
        if (!dir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
        }
        return new File(dir, audioId + ".jpg");
    }

    /** Kapak varsa file:// adresi, yoksa null. Bildirimdeki ve kilit ekranındaki resim için. */
    public static Uri uriOrNull(Context context, long audioId) {
        File f = file(context, audioId);
        return f.exists() ? Uri.fromFile(f) : null;
    }

    public static void save(Context context, long audioId, byte[] imageBytes) throws IOException {
        try (FileOutputStream out = new FileOutputStream(file(context, audioId))) {
            out.write(imageBytes);
        }
    }
}
