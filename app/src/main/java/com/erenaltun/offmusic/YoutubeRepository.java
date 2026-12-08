package com.erenaltun.offmusic;

import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;

import org.schabi.newpipe.extractor.Image;
import org.schabi.newpipe.extractor.InfoItem;
import org.schabi.newpipe.extractor.ListExtractor;
import org.schabi.newpipe.extractor.Page;
import org.schabi.newpipe.extractor.MediaFormat;
import org.schabi.newpipe.extractor.ServiceList;
import org.schabi.newpipe.extractor.search.SearchExtractor;
import org.schabi.newpipe.extractor.stream.AudioStream;
import org.schabi.newpipe.extractor.stream.DeliveryMethod;
import org.schabi.newpipe.extractor.stream.StreamInfo;
import org.schabi.newpipe.extractor.stream.StreamInfoItem;
import org.schabi.newpipe.extractor.stream.StreamType;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * YouTube işleri: arama ve sesi telefona indirme.
 * Bu metotlar internete bağlandığı için ANA THREAD'DE ÇAĞRILMAMALI.
 */
public final class YoutubeRepository {

    public interface ProgressListener {
        /** total bilinmiyorsa -1 gelir */
        void onProgress(long downloadedBytes, long totalBytes);
    }

    /** Önizleme için gereken bilgiler. */
    public static class Preview {
        public final String streamUrl;
        public final String title;
        public final String uploader;
        public final String thumbnailUrl;

        Preview(String streamUrl, String title, String uploader, String thumbnailUrl) {
            this.streamUrl = streamUrl;
            this.title = title;
            this.uploader = uploader;
            this.thumbnailUrl = thumbnailUrl;
        }
    }

    /** ExoPlayer da aynı tarayıcı kimliğiyle bağlansın diye public. */
    public static final String USER_AGENT_PUBLIC =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:128.0) Gecko/20100101 Firefox/128.0";

    private static final String USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:128.0) Gecko/20100101 Firefox/128.0";
    private static final long CHUNK_SIZE = 2L * 1024 * 1024; // 2 MB'lık parçalarla indir

    private static final OkHttpClient CLIENT = new OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .build();

    private YoutubeRepository() {
    }

    /**
     * Bir aramanın sayfa sayfa sonuçları. İlk sayfa ~20 sonuç getirir,
     * liste aşağı kaydırıldıkça loadNext() ile devamı gelir.
     */
    public static class SearchSession {
        private final SearchExtractor extractor;
        private Page nextPage;
        private boolean started = false;

        public SearchSession(String query) throws Exception {
            extractor = ServiceList.YouTube.getSearchExtractor(query);
        }

        public boolean hasMore() {
            return !started || nextPage != null;
        }

        /** İlk çağrıda ilk sayfayı, sonrakilerde bir sonraki sayfayı getirir. */
        public List<StreamInfoItem> loadNext() throws Exception {
            ListExtractor.InfoItemsPage<InfoItem> page;
            if (!started) {
                extractor.fetchPage();
                page = extractor.getInitialPage();
                started = true;
            } else if (nextPage != null) {
                page = extractor.getPage(nextPage);
            } else {
                return new ArrayList<>();
            }
            nextPage = page.hasNextPage() ? page.getNextPage() : null;
            return onlySongs(page.getItems());
        }
    }

    /** Sadece videoları bırakır (kanal, playlist ve canlı yayınları eler). */
    private static List<StreamInfoItem> onlySongs(List<InfoItem> items) {
        List<StreamInfoItem> results = new ArrayList<>();
        for (InfoItem item : items) {
            if (item instanceof StreamInfoItem) {
                StreamInfoItem stream = (StreamInfoItem) item;
                StreamType type = stream.getStreamType();
                if (type != StreamType.LIVE_STREAM && type != StreamType.AUDIO_LIVE_STREAM) {
                    results.add(stream);
                }
            }
        }
        return results;
    }

    /** İndirmeden dinlemek için videonun ses adresini bulur. */
    public static Preview resolvePreview(String videoUrl) throws Exception {
        StreamInfo info = StreamInfo.getInfo(ServiceList.YouTube, videoUrl);
        AudioStream audio = pickBestAudio(info.getAudioStreams());
        if (audio == null) {
            throw new IOException("Bu videoda çalınabilir ses bulunamadı");
        }
        return new Preview(audio.getContent(), info.getName(), info.getUploaderName(),
                thumbnailUrl(info.getThumbnails(), 720));
    }

    /**
     * Videonun sesini bulur ve telefonun Müzik/OffMusic klasörüne kaydeder.
     * Kaydedilen dosya telefondaki diğer şarkılarla birlikte kütüphanede görünür.
     */
    public static void downloadAudio(Context context, String videoUrl, String title,
                                     ProgressListener listener) throws Exception {
        StreamInfo info = StreamInfo.getInfo(ServiceList.YouTube, videoUrl);
        AudioStream audio = pickBestAudio(info.getAudioStreams());
        if (audio == null) {
            throw new IOException("Bu videoda indirilebilir ses bulunamadı");
        }

        boolean isM4a = audio.getFormat() == MediaFormat.M4A;
        String extension = isM4a ? "m4a" : "webm";
        String mimeType = isM4a ? "audio/mp4" : "audio/webm";
        String fileName = safeFileName(title) + "." + extension;

        // Kapak resmini önce indir (küçük dosya)
        String coverUrl = thumbnailUrl(info.getThumbnails(), 720);
        byte[] coverBytes = coverUrl != null ? downloadBytesQuietly(coverUrl) : null;

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            long audioId = saveWithMediaStore(context, audio.getContent(), fileName, mimeType,
                    listener);
            saveCover(context, audioId, coverBytes);
        } else {
            saveToMusicFolder(context, audio.getContent(), fileName, mimeType, listener,
                    coverBytes);
        }
    }

    /**
     * Resim listesinden hedef yüksekliğe en uygun olanı seçer
     * (hedeften büyük olanların en küçüğü, yoksa en büyüğü).
     */
    public static String thumbnailUrl(List<Image> images, int targetHeight) {
        if (images == null || images.isEmpty()) {
            return null;
        }
        Image bestAbove = null;
        Image largest = null;
        for (Image image : images) {
            int h = image.getHeight();
            if (largest == null || h > largest.getHeight()) {
                largest = image;
            }
            if (h >= targetHeight && (bestAbove == null || h < bestAbove.getHeight())) {
                bestAbove = image;
            }
        }
        Image chosen = bestAbove != null ? bestAbove : largest;
        return chosen != null ? chosen.getUrl() : images.get(0).getUrl();
    }

    private static byte[] downloadBytesQuietly(String url) {
        Request request = new Request.Builder().url(url).header("User-Agent", USER_AGENT).build();
        try (Response response = CLIENT.newCall(request).execute()) {
            ResponseBody body = response.body();
            return response.isSuccessful() && body != null ? body.bytes() : null;
        } catch (IOException e) {
            return null;
        }
    }

    private static void saveCover(Context context, long audioId, byte[] coverBytes) {
        if (audioId < 0 || coverBytes == null) {
            return;
        }
        try {
            CoverStore.save(context, audioId, coverBytes);
            ImageLoader.invalidateSong(audioId);
        } catch (IOException ignored) {
            // kapak kaydedilemedi, şarkı yine de var
        }
    }

    /** M4A formatını ve en yüksek kaliteyi tercih eder. */
    private static AudioStream pickBestAudio(List<AudioStream> streams) {
        AudioStream best = null;
        for (AudioStream s : streams) {
            if (s.getDeliveryMethod() != DeliveryMethod.PROGRESSIVE_HTTP || !s.isUrl()) {
                continue;
            }
            if (best == null) {
                best = s;
                continue;
            }
            boolean sIsM4a = s.getFormat() == MediaFormat.M4A;
            boolean bestIsM4a = best.getFormat() == MediaFormat.M4A;
            if (sIsM4a && !bestIsM4a) {
                best = s;
            } else if (sIsM4a == bestIsM4a && s.getAverageBitrate() > best.getAverageBitrate()) {
                best = s;
            }
        }
        return best;
    }

    /** Android 10 ve üstü: MediaStore ile Music/OffMusic klasörüne yaz. Şarkının id'sini döner. */
    private static long saveWithMediaStore(Context context, String streamUrl, String fileName,
                                           String mimeType, ProgressListener listener)
            throws IOException {
        ContentResolver resolver = context.getContentResolver();
        ContentValues values = new ContentValues();
        values.put(MediaStore.Audio.Media.DISPLAY_NAME, fileName);
        values.put(MediaStore.Audio.Media.MIME_TYPE, mimeType);
        values.put(MediaStore.Audio.Media.RELATIVE_PATH,
                Environment.DIRECTORY_MUSIC + "/OffMusic");
        values.put(MediaStore.Audio.Media.IS_PENDING, 1);

        Uri collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
        Uri itemUri = resolver.insert(collection, values);
        if (itemUri == null) {
            throw new IOException("Dosya oluşturulamadı");
        }

        try (OutputStream out = resolver.openOutputStream(itemUri)) {
            if (out == null) {
                throw new IOException("Dosyaya yazılamadı");
            }
            downloadInChunks(streamUrl, out, listener);
        } catch (IOException e) {
            resolver.delete(itemUri, null, null); // yarım dosya kalmasın
            throw e;
        }

        ContentValues done = new ContentValues();
        done.put(MediaStore.Audio.Media.IS_PENDING, 0);
        resolver.update(itemUri, done, null, null);
        return ContentUris.parseId(itemUri);
    }

    /** Android 9 ve altı: doğrudan Music/OffMusic klasörüne yaz, sonra medya taramasına bildir. */
    private static void saveToMusicFolder(Context context, String streamUrl, String fileName,
                                          String mimeType, ProgressListener listener,
                                          byte[] coverBytes)
            throws IOException {
        File dir = new File(Environment.getExternalStoragePublicDirectory(
                Environment.DIRECTORY_MUSIC), "OffMusic");
        if (!dir.exists() && !dir.mkdirs()) {
            throw new IOException("Müzik klasörü oluşturulamadı");
        }
        File file = new File(dir, fileName);
        try (OutputStream out = new FileOutputStream(file)) {
            downloadInChunks(streamUrl, out, listener);
        } catch (IOException e) {
            //noinspection ResultOfMethodCallIgnored
            file.delete();
            throw e;
        }
        MediaScannerConnection.scanFile(context,
                new String[]{file.getAbsolutePath()}, new String[]{mimeType},
                (path, uri) -> {
                    if (uri != null) {
                        saveCover(context, ContentUris.parseId(uri), coverBytes);
                    }
                });
    }

    /**
     * Dosyayı 2 MB'lık parçalar halinde indirir (Range başlığıyla).
     * YouTube tek seferde büyük indirmeleri yavaşlatabildiği için parça parça indirmek daha hızlı.
     */
    private static void downloadInChunks(String url, OutputStream out, ProgressListener listener)
            throws IOException {
        long position = 0;
        long total = -1;
        byte[] buffer = new byte[64 * 1024];

        while (true) {
            long end = position + CHUNK_SIZE - 1;
            Request request = new Request.Builder()
                    .url(url)
                    .header("User-Agent", USER_AGENT)
                    .header("Range", "bytes=" + position + "-" + end)
                    .build();

            try (Response response = CLIENT.newCall(request).execute()) {
                if (response.code() == 416) {
                    break; // dosyanın sonuna gelindi
                }
                if (!response.isSuccessful()) {
                    throw new IOException("İndirme başarısız (HTTP " + response.code() + ")");
                }
                if (total < 0) {
                    total = parseTotal(response.header("Content-Range"));
                }

                ResponseBody body = response.body();
                if (body == null) {
                    throw new IOException("Boş cevap");
                }
                long chunkBytes = 0;
                try (InputStream in = body.byteStream()) {
                    int read;
                    while ((read = in.read(buffer)) != -1) {
                        out.write(buffer, 0, read);
                        chunkBytes += read;
                        position += read;
                        if (listener != null) {
                            listener.onProgress(position, total);
                        }
                    }
                }

                boolean serverIgnoredRange = response.code() == 200;
                boolean lastChunk = chunkBytes < CHUNK_SIZE || (total > 0 && position >= total);
                if (serverIgnoredRange || lastChunk || chunkBytes == 0) {
                    break;
                }
            }
        }
        out.flush();
    }

    /** "bytes 0-2097151/5242880" -> 5242880 */
    private static long parseTotal(String contentRange) {
        if (contentRange == null) {
            return -1;
        }
        int slash = contentRange.lastIndexOf('/');
        if (slash < 0) {
            return -1;
        }
        try {
            return Long.parseLong(contentRange.substring(slash + 1).trim());
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private static String safeFileName(String title) {
        String cleaned = title.replaceAll("[\\\\/:*?\"<>|]", "_").trim();
        if (cleaned.isEmpty()) {
            cleaned = "sarki_" + System.currentTimeMillis();
        }
        return cleaned.length() > 100 ? cleaned.substring(0, 100) : cleaned;
    }
}
