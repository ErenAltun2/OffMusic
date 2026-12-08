package com.erenaltun.offmusic;

import android.content.ContentUris;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.media3.common.MediaMetadata;
import androidx.media3.common.Player;
import androidx.media3.session.MediaController;

import com.google.android.material.color.MaterialColors;

/**
 * Büyük çalar ekranı: kapak, ilerleme çubuğu (ileri/geri sarma),
 * önceki / oynat / sonraki, karışık çalma ve tekrar modu.
 */
public class NowPlayingActivity extends AppCompatActivity {

    private final PlayerConnection player = new PlayerConnection();

    private ImageView cover;
    private TextView title;
    private TextView artist;
    private SeekBar seekBar;
    private TextView elapsed;
    private TextView total;
    private ImageButton playPause;
    private ImageButton shuffle;
    private ImageButton repeat;

    private boolean userIsSeeking = false;
    private String shownCoverKey = "";

    private final Player.Listener listener = new Player.Listener() {
        @Override
        public void onEvents(Player p, Player.Events events) {
            updateUi();
        }
    };

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            updateProgress();
            seekBar.postDelayed(this, 500);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.enableEdgeToEdge(getWindow());
        setContentView(R.layout.activity_now_playing);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.nowPlayingRoot), (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return WindowInsetsCompat.CONSUMED;
        });

        cover = findViewById(R.id.bigCover);
        title = findViewById(R.id.bigTitle);
        artist = findViewById(R.id.bigArtist);
        seekBar = findViewById(R.id.seekBar);
        elapsed = findViewById(R.id.elapsedTime);
        total = findViewById(R.id.totalTime);
        playPause = findViewById(R.id.bigPlayPause);
        shuffle = findViewById(R.id.shuffleButton);
        repeat = findViewById(R.id.repeatButton);

        title.setSelected(true); // uzun başlıklar kayan yazı olsun

        findViewById(R.id.closeButton).setOnClickListener(v -> finish());

        playPause.setOnClickListener(v -> {
            MediaController c = player.get();
            if (c == null) {
                return;
            }
            if (c.isPlaying()) {
                c.pause();
            } else {
                c.play();
            }
        });
        findViewById(R.id.bigNext).setOnClickListener(v -> {
            MediaController c = player.get();
            if (c != null && c.hasNextMediaItem()) {
                c.seekToNextMediaItem();
            }
        });
        findViewById(R.id.bigPrevious).setOnClickListener(v -> {
            MediaController c = player.get();
            if (c != null) {
                c.seekToPrevious(); // 3 sn'den sonra: şarkı başı, önce: önceki şarkı
            }
        });
        shuffle.setOnClickListener(v -> {
            MediaController c = player.get();
            if (c != null) {
                c.setShuffleModeEnabled(!c.getShuffleModeEnabled());
            }
        });
        repeat.setOnClickListener(v -> {
            MediaController c = player.get();
            if (c == null) {
                return;
            }
            // Kapalı -> Tüm liste -> Tek şarkı -> Kapalı
            int next;
            switch (c.getRepeatMode()) {
                case Player.REPEAT_MODE_OFF:
                    next = Player.REPEAT_MODE_ALL;
                    break;
                case Player.REPEAT_MODE_ALL:
                    next = Player.REPEAT_MODE_ONE;
                    break;
                default:
                    next = Player.REPEAT_MODE_OFF;
            }
            c.setRepeatMode(next);
        });
        findViewById(R.id.addToPlaylistButton).setOnClickListener(v -> {
            MediaController c = player.get();
            if (c == null) {
                return;
            }
            long id = MainActivity.currentSongId(c);
            if (id < 0) {
                android.widget.Toast.makeText(this,
                        "Bu bir önizleme. Beğendiysen önce Ara sekmesinden indir.",
                        android.widget.Toast.LENGTH_LONG).show();
                return;
            }
            MediaMetadata m = c.getMediaMetadata();
            Uri uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id);
            Song song = new Song(id, m.title != null ? m.title.toString() : "",
                    m.artist != null ? m.artist.toString() : "", 0, uri);
            PlaylistDialogs.showAddToPlaylist(this, song);
        });

        seekBar.setMax(1000);
        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                if (fromUser) {
                    MediaController c = player.get();
                    if (c != null && c.getDuration() > 0) {
                        elapsed.setText(Format.time(c.getDuration() * progress / 1000));
                    }
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar bar) {
                userIsSeeking = true;
            }

            @Override
            public void onStopTrackingTouch(SeekBar bar) {
                userIsSeeking = false;
                MediaController c = player.get();
                if (c != null && c.getDuration() > 0) {
                    c.seekTo(c.getDuration() * bar.getProgress() / 1000);
                }
            }
        });
    }

    @Override
    protected void onStart() {
        super.onStart();
        player.connect(this, controller -> {
            controller.addListener(listener);
            updateUi();
        });
        seekBar.post(ticker);
    }

    @Override
    protected void onStop() {
        seekBar.removeCallbacks(ticker);
        MediaController c = player.get();
        if (c != null) {
            c.removeListener(listener);
        }
        player.release();
        super.onStop();
    }

    private void updateUi() {
        MediaController c = player.get();
        if (c == null) {
            return;
        }
        if (c.getMediaItemCount() == 0) {
            finish(); // çalacak bir şey yok
            return;
        }
        MediaMetadata m = c.getMediaMetadata();
        title.setText(m.title != null ? m.title : "");
        artist.setText(m.artist != null ? m.artist : "");
        playPause.setImageResource(c.isPlaying() ? R.drawable.ic_pause : R.drawable.ic_play);

        androidx.media3.common.MediaItem current = c.getCurrentMediaItem();
        String key = current != null ? current.mediaId : "";
        if (!key.equals(shownCoverKey)) {
            shownCoverKey = key;
            ImageLoader.loadPlayerCover(cover, c);
        }

        setActive(shuffle, c.getShuffleModeEnabled());
        int mode = c.getRepeatMode();
        repeat.setImageResource(mode == Player.REPEAT_MODE_ONE
                ? R.drawable.ic_repeat_one : R.drawable.ic_repeat);
        setActive(repeat, mode != Player.REPEAT_MODE_OFF);
        repeat.setContentDescription(mode == Player.REPEAT_MODE_OFF ? "Tekrar kapalı"
                : mode == Player.REPEAT_MODE_ALL ? "Listeyi tekrarla" : "Şarkıyı tekrarla");

        updateProgress();
    }

    private void updateProgress() {
        MediaController c = player.get();
        if (c == null || userIsSeeking) {
            return;
        }
        long duration = c.getDuration();
        long position = c.getCurrentPosition();
        if (duration > 0) {
            seekBar.setProgress((int) (position * 1000 / duration));
            total.setText(Format.time(duration));
        } else {
            seekBar.setProgress(0);
            total.setText("0:00");
        }
        elapsed.setText(Format.time(position));
    }

    /** Açık modlar ana renkte, kapalılar soluk görünsün. */
    private void setActive(ImageButton button, boolean active) {
        int attr = active ? com.google.android.material.R.attr.colorPrimary
                : com.google.android.material.R.attr.colorOnSurfaceVariant;
        button.setImageTintList(ColorStateList.valueOf(MaterialColors.getColor(button, attr)));
        button.setAlpha(active ? 1f : 0.6f);
    }
}
