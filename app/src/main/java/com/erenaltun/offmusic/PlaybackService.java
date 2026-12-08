package com.erenaltun.offmusic;

import android.content.Intent;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.Nullable;
import androidx.annotation.OptIn;
import androidx.media3.common.AudioAttributes;
import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.Player;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.datasource.DefaultDataSource;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import androidx.media3.session.MediaSession;
import androidx.media3.session.MediaSessionService;

/**
 * Müziği çalan arka plan servisi.
 * Uygulama kapalıyken / ekran kilitliyken çalmaya devam eder,
 * bildirimde ve kilit ekranında oynat/durdur/ileri/geri kontrollerini Media3 otomatik gösterir.
 */
public class PlaybackService extends MediaSessionService {

    /** Bir şarkı "dinlendi" sayılması için en az bu kadar çalmalı (kısa şarkılarda yarısı) */
    private static final long MIN_LISTEN_MS = 30_000;

    private MediaSession mediaSession;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private String currentMediaId;
    private boolean currentCounted;

    /** 3 saniyede bir: çalan şarkı yeterince dinlendiyse sayacı artır */
    private final Runnable listenCheck = new Runnable() {
        @Override
        public void run() {
            checkListened();
            handler.postDelayed(this, 3000);
        }
    };

    @OptIn(markerClass = UnstableApi.class)
    @Override
    public void onCreate() {
        super.onCreate();
        AudioAttributes audioAttributes = new AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .build();

        // Önizlemede YouTube'a indirmedeki ile aynı kimlikle bağlan
        DefaultHttpDataSource.Factory http = new DefaultHttpDataSource.Factory()
                .setUserAgent(YoutubeRepository.USER_AGENT_PUBLIC)
                .setAllowCrossProtocolRedirects(true);
        DefaultDataSource.Factory dataSource = new DefaultDataSource.Factory(this, http);

        ExoPlayer player = new ExoPlayer.Builder(this)
                .setMediaSourceFactory(new DefaultMediaSourceFactory(dataSource))
                .setAudioAttributes(audioAttributes, true) // telefon çalınca vs. otomatik dur
                .setHandleAudioBecomingNoisy(true)          // kulaklık çıkınca dur
                .build();

        player.addListener(new Player.Listener() {
            @Override
            public void onMediaItemTransition(@Nullable MediaItem mediaItem, int reason) {
                // Yeni şarkıya geçildi (ya da tek şarkı tekrarı başa döndü)
                currentMediaId = mediaItem != null ? mediaItem.mediaId : null;
                currentCounted = false;
            }
        });

        mediaSession = new MediaSession.Builder(this, player).build();
        handler.post(listenCheck);
    }

    /** Atlanan şarkılar sayılmasın diye sadece gerçekten dinlenenleri kaydeder. */
    private void checkListened() {
        if (mediaSession == null || currentCounted || currentMediaId == null) {
            return;
        }
        Player player = mediaSession.getPlayer();
        MediaItem current = player.getCurrentMediaItem();
        if (current == null || !currentMediaId.equals(current.mediaId)) {
            return;
        }
        long duration = player.getDuration();
        long threshold = duration > 0 ? Math.min(MIN_LISTEN_MS, duration / 2) : MIN_LISTEN_MS;
        if (player.getCurrentPosition() < threshold) {
            return;
        }
        currentCounted = true;
        long audioId;
        try {
            audioId = Long.parseLong(currentMediaId);
        } catch (NumberFormatException e) {
            return; // önizlemeler (YouTube) sayılmaz
        }
        AppExecutors.io(() -> PlaylistDb.get(this).recordPlay(audioId));
    }

    @Nullable
    @Override
    public MediaSession onGetSession(MediaSession.ControllerInfo controllerInfo) {
        return mediaSession;
    }

    /** Uygulama son kullanılanlardan kaydırılınca: çalmıyorsa servisi kapat. */
    @Override
    public void onTaskRemoved(@Nullable Intent rootIntent) {
        if (mediaSession != null) {
            Player player = mediaSession.getPlayer();
            if (!player.getPlayWhenReady() || player.getMediaItemCount() == 0) {
                stopSelf();
            }
        }
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacks(listenCheck);
        if (mediaSession != null) {
            mediaSession.getPlayer().release();
            mediaSession.release();
            mediaSession = null;
        }
        super.onDestroy();
    }
}
