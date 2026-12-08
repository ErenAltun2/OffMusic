package com.erenaltun.offmusic;

import android.content.ContentUris;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.provider.MediaStore;
import android.util.LruCache;
import android.widget.ImageView;

import androidx.media3.common.MediaItem;
import androidx.media3.common.Player;

import java.io.File;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.Callable;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * Kapak resimlerini arka planda yükleyip ImageView'e koyar ve bellekte saklar.
 *  - YouTube arama sonuçları: internetten (url)
 *  - Telefondaki şarkılar: önce OffMusic'in kaydettiği kapak, yoksa dosyanın içindeki gömülü kapak
 */
public final class ImageLoader {

    private static final int MAX_SIZE = 512;
    private static final OkHttpClient CLIENT = new OkHttpClient();

    /** Belleğin 1/8'i kadar resim önbelleği (KB cinsinden) */
    private static final LruCache<String, Bitmap> CACHE =
            new LruCache<String, Bitmap>((int) (Runtime.getRuntime().maxMemory() / 1024 / 8)) {
                @Override
                protected int sizeOf(String key, Bitmap value) {
                    return value.getByteCount() / 1024;
                }
            };

    /** Kapağı olmadığını bildiğimiz şarkılar (tekrar tekrar denemeyelim) */
    private static final Set<String> MISSING = Collections.synchronizedSet(new HashSet<>());

    private ImageLoader() {
    }

    public static void loadUrl(ImageView view, String url) {
        if (url == null) {
            view.setTag(R.id.image_key, null);
            view.setImageResource(R.drawable.ic_cover_placeholder);
            return;
        }
        load(view, "url:" + url, () -> downloadBitmap(url));
    }

    public static void loadSongCover(ImageView view, long audioId) {
        Context context = view.getContext().getApplicationContext();
        load(view, "song:" + audioId, () -> loadSongCoverSync(context, audioId));
    }

    /**
     * Çalardaki şarkının kapağı: telefondaki şarkıysa kaydedilen/gömülü kapak,
     * önizlemeyse YouTube kapağı.
     */
    public static void loadPlayerCover(ImageView view, Player player) {
        MediaItem item = player.getCurrentMediaItem();
        if (item == null) {
            loadUrl(view, null);
            return;
        }
        try {
            loadSongCover(view, Long.parseLong(item.mediaId));
        } catch (NumberFormatException e) {
            Uri artwork = player.getMediaMetadata().artworkUri;
            loadUrl(view, artwork != null ? artwork.toString() : null);
        }
    }

    /** Yeni kapak kaydedilince eski "kapak yok" bilgisini unut. */
    public static void invalidateSong(long audioId) {
        String key = "song:" + audioId;
        MISSING.remove(key);
        CACHE.remove(key);
    }

    private static void load(ImageView view, String key, Callable<Bitmap> loader) {
        view.setTag(R.id.image_key, key);
        Bitmap cached = CACHE.get(key);
        if (cached != null) {
            view.setImageBitmap(cached);
            return;
        }
        view.setImageResource(R.drawable.ic_cover_placeholder);
        if (MISSING.contains(key)) {
            return;
        }
        AppExecutors.io(() -> {
            Bitmap bitmap = null;
            try {
                bitmap = loader.call();
            } catch (Exception ignored) {
                // resim yüklenemedi: yer tutucu kalsın
            }
            if (bitmap == null) {
                MISSING.add(key);
                return;
            }
            CACHE.put(key, bitmap);
            Bitmap result = bitmap;
            AppExecutors.main(() -> {
                // Satır bu arada başka bir şarkıya geçtiyse yanlış resmi koyma
                if (key.equals(view.getTag(R.id.image_key))) {
                    view.setImageBitmap(result);
                }
            });
        });
    }

    private static Bitmap downloadBitmap(String url) throws Exception {
        Request request = new Request.Builder().url(url).build();
        try (Response response = CLIENT.newCall(request).execute()) {
            ResponseBody body = response.body();
            if (!response.isSuccessful() || body == null) {
                return null;
            }
            return decodeSampled(body.bytes());
        }
    }

    private static Bitmap loadSongCoverSync(Context context, long audioId) {
        File saved = CoverStore.file(context, audioId);
        if (saved.exists()) {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(saved.getPath(), bounds);
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight);
            return BitmapFactory.decodeFile(saved.getPath(), options);
        }

        Uri uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, audioId);
        MediaMetadataRetriever retriever = new MediaMetadataRetriever();
        try {
            retriever.setDataSource(context, uri);
            byte[] art = retriever.getEmbeddedPicture();
            return art != null ? decodeSampled(art) : null;
        } catch (Exception e) {
            return null;
        } finally {
            try {
                retriever.release();
            } catch (Exception ignored) {
                // önemsiz
            }
        }
    }

    private static Bitmap decodeSampled(byte[] bytes) {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(bytes, 0, bytes.length, bounds);
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight);
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.length, options);
    }

    private static int sampleSize(int width, int height) {
        int sample = 1;
        while (width / (sample * 2) >= MAX_SIZE && height / (sample * 2) >= MAX_SIZE) {
            sample *= 2;
        }
        return sample;
    }
}
