package com.erenaltun.offmusic;

import android.Manifest;
import android.app.RecoverableSecurityException;
import android.app.PendingIntent;
import android.content.Intent;
import android.net.Uri;
import android.provider.MediaStore;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.IntentSenderRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MediaMetadata;
import androidx.media3.common.Player;
import androidx.media3.session.MediaController;

import com.google.android.material.bottomnavigation.BottomNavigationView;

import org.schabi.newpipe.extractor.NewPipe;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Ana ekran: alttaki 3 sekme (Ara, Kütüphane, Listeler) + küçük çalar çubuğu.
 * Çalar çubuğuna dokununca büyük çalar ekranı (NowPlayingActivity) açılır.
 */
public class MainActivity extends AppCompatActivity {

    private static final String TAG_SEARCH = "search";
    private static final String TAG_LIBRARY = "library";
    private static final String TAG_PLAYLISTS = "playlists";

    private SearchFragment searchFragment;
    private LibraryFragment libraryFragment;
    private PlaylistsFragment playlistsFragment;

    private final PlayerConnection player = new PlayerConnection();

    private View miniPlayer;
    private ImageView miniCover;
    private TextView nowPlayingTitle;
    private TextView nowPlayingArtist;
    private ImageButton playPauseButton;
    private ProgressBar miniProgress;
    private String shownCoverKey = "";
    /** Sistem silme onayı beklenen şarkı */
    private Song pendingDelete;

    private final ActivityResultLauncher<String[]> permissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(),
                    result -> {
                        if (libraryFragment != null) {
                            libraryFragment.reload();
                        }
                    });

    /** Android'in "Bu dosya silinsin mi?" onay penceresinin sonucu */
    private final ActivityResultLauncher<IntentSenderRequest> deleteLauncher =
            registerForActivityResult(new ActivityResultContracts.StartIntentSenderForResult(),
                    result -> {
                        Song song = pendingDelete;
                        pendingDelete = null;
                        if (song == null || result.getResultCode() != RESULT_OK) {
                            return;
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            onSongDeleted(song); // sistem dosyayı zaten sildi
                        } else {
                            deleteDirectly(song); // Android 10: izin alındı, şimdi sil
                        }
                    });

    private final Player.Listener playerListener = new Player.Listener() {
        @Override
        public void onEvents(Player p, Player.Events events) {
            updateMiniPlayer();
        }
    };

    /** Çalarken ilerleme çubuğunu yarım saniyede bir günceller. */
    private final Runnable progressTicker = new Runnable() {
        @Override
        public void run() {
            updateProgress();
            miniPlayer.postDelayed(this, 500);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.enableEdgeToEdge(getWindow());
        setContentView(R.layout.activity_main);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.ime());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return WindowInsetsCompat.CONSUMED;
        });

        NewPipe.init(new OkHttpDownloader());

        setUpFragments(savedInstanceState);
        setUpMiniPlayer();

        if (!hasAudioPermission()) {
            requestAudioPermission();
        }
    }

    // ---------------------------------------------------------------- Sekmeler

    private void setUpFragments(Bundle savedInstanceState) {
        FragmentManager fm = getSupportFragmentManager();
        if (savedInstanceState == null) {
            searchFragment = new SearchFragment();
            libraryFragment = new LibraryFragment();
            playlistsFragment = new PlaylistsFragment();
            fm.beginTransaction()
                    .add(R.id.fragmentContainer, searchFragment, TAG_SEARCH)
                    .add(R.id.fragmentContainer, playlistsFragment, TAG_PLAYLISTS)
                    .add(R.id.fragmentContainer, libraryFragment, TAG_LIBRARY)
                    .hide(searchFragment)
                    .hide(playlistsFragment)
                    .commitNow();
        } else {
            searchFragment = (SearchFragment) fm.findFragmentByTag(TAG_SEARCH);
            libraryFragment = (LibraryFragment) fm.findFragmentByTag(TAG_LIBRARY);
            playlistsFragment = (PlaylistsFragment) fm.findFragmentByTag(TAG_PLAYLISTS);
        }

        BottomNavigationView nav = findViewById(R.id.bottomNav);
        if (savedInstanceState == null) {
            nav.setSelectedItemId(R.id.nav_library);
        }
        nav.setOnItemSelectedListener(item -> {
            int id = item.getItemId();
            if (id == R.id.nav_search) {
                showTab(searchFragment);
            } else if (id == R.id.nav_library) {
                showTab(libraryFragment);
            } else if (id == R.id.nav_playlists) {
                showTab(playlistsFragment);
            }
            return true;
        });
    }

    private void showTab(Fragment target) {
        getSupportFragmentManager().beginTransaction()
                .hide(searchFragment)
                .hide(libraryFragment)
                .hide(playlistsFragment)
                .show(target)
                .commit();
    }

    /** Ara sekmesinde bir şarkı inince kütüphaneyi tazele. */
    public void onSongDownloaded() {
        if (libraryFragment != null) {
            // MediaStore'un dosyayı işlemesi için kısa bir süre bekle
            findViewById(R.id.main).postDelayed(() -> libraryFragment.reload(), 1500);
        }
    }

    // ---------------------------------------------------------------- İzinler

    private String audioPermission() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                ? Manifest.permission.READ_MEDIA_AUDIO
                : Manifest.permission.READ_EXTERNAL_STORAGE;
    }

    public boolean hasAudioPermission() {
        return ContextCompat.checkSelfPermission(this, audioPermission())
                == PackageManager.PERMISSION_GRANTED;
    }

    public void requestAudioPermission() {
        List<String> permissions = new ArrayList<>();
        permissions.add(audioPermission());
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissions.add(Manifest.permission.POST_NOTIFICATIONS);
        }
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) {
            permissions.add(Manifest.permission.WRITE_EXTERNAL_STORAGE);
        }
        permissionLauncher.launch(permissions.toArray(new String[0]));
    }

    // ---------------------------------------------------------------- Çalar

    @Override
    protected void onStart() {
        super.onStart();
        player.connect(this, controller -> {
            controller.addListener(playerListener);
            updateMiniPlayer();
        });
        miniPlayer.post(progressTicker);
    }

    @Override
    protected void onStop() {
        miniPlayer.removeCallbacks(progressTicker);
        MediaController controller = player.get();
        if (controller != null) {
            controller.removeListener(playerListener);
        }
        player.release();
        super.onStop();
    }

    // ---------------------------------------------------------------- Silme

    /** Şarkıyı telefondan siler (Android sistem onayı ister). */
    public void deleteSong(Song song) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            // Android 11+: sistemin kendi "silinsin mi?" penceresi açılır
            PendingIntent request = MediaStore.createDeleteRequest(getContentResolver(),
                    Collections.singletonList(song.uri));
            pendingDelete = song;
            deleteLauncher.launch(new IntentSenderRequest.Builder(request.getIntentSender()).build());
        } else {
            new AlertDialog.Builder(this)
                    .setTitle("Şarkı silinsin mi?")
                    .setMessage("\"" + song.title + "\" telefondan kalıcı olarak silinecek.")
                    .setPositiveButton("Sil", (d, w) -> deleteDirectly(song))
                    .setNegativeButton("Vazgeç", null)
                    .show();
        }
    }

    private void deleteDirectly(Song song) {
        try {
            getContentResolver().delete(song.uri, null, null);
            onSongDeleted(song);
        } catch (SecurityException e) {
            // Android 10: başka uygulamanın dosyası, kullanıcıdan izin iste
            if (Build.VERSION.SDK_INT == Build.VERSION_CODES.Q
                    && e instanceof RecoverableSecurityException) {
                pendingDelete = song;
                deleteLauncher.launch(new IntentSenderRequest.Builder(
                        ((RecoverableSecurityException) e).getUserAction()
                                .getActionIntent().getIntentSender()).build());
            } else {
                Toast.makeText(this, "Silinemedi: " + e.getMessage(), Toast.LENGTH_LONG).show();
            }
        }
    }

    /** Silme sonrası temizlik: listelerden çıkar, kapağı sil, çalıyorsa sıradan çıkar. */
    private void onSongDeleted(Song song) {
        PlaylistDb.get(this).removeSongEverywhere(song.id);
        //noinspection ResultOfMethodCallIgnored
        CoverStore.file(this, song.id).delete();
        ImageLoader.invalidateSong(song.id);

        MediaController c = player.get();
        if (c != null) {
            String id = String.valueOf(song.id);
            for (int i = c.getMediaItemCount() - 1; i >= 0; i--) {
                if (id.equals(c.getMediaItemAt(i).mediaId)) {
                    c.removeMediaItem(i);
                }
            }
        }
        Toast.makeText(this, "Silindi: " + song.title, Toast.LENGTH_SHORT).show();
        if (libraryFragment != null) {
            libraryFragment.reload();
        }
    }

    // ---------------------------------------------------------------- Çalma

    /** YouTube'dan indirmeden dinletir (önizleme). */
    public void playPreview(String videoUrl, YoutubeRepository.Preview preview) {
        MediaController controller = player.get();
        if (controller == null) {
            Toast.makeText(this, "Çalar hazırlanıyor, tekrar dene", Toast.LENGTH_SHORT).show();
            return;
        }
        MediaMetadata metadata = new MediaMetadata.Builder()
                .setTitle(preview.title)
                .setArtist("Önizleme · " + (preview.uploader != null ? preview.uploader : ""))
                .setArtworkUri(preview.thumbnailUrl != null ? Uri.parse(preview.thumbnailUrl) : null)
                .build();
        MediaItem item = new MediaItem.Builder()
                .setMediaId("yt:" + videoUrl)
                .setUri(preview.streamUrl)
                .setMediaMetadata(metadata)
                .build();
        controller.setShuffleModeEnabled(false);
        controller.setMediaItem(item);
        controller.prepare();
        controller.play();
    }

    /** Listeyi sırayla, index'teki şarkıdan başlayarak çalar. */
    public void playSongs(List<Song> songs, int startIndex) {
        MediaController controller = player.get();
        if (controller == null) {
            Toast.makeText(this, "Çalar hazırlanıyor, tekrar dene", Toast.LENGTH_SHORT).show();
            return;
        }
        controller.setShuffleModeEnabled(false);
        controller.setMediaItems(toMediaItems(songs), startIndex, 0);
        controller.prepare();
        controller.play();
    }

    /** Listeyi karışık sırayla çalar. */
    public void playShuffled(List<Song> songs) {
        MediaController controller = player.get();
        if (controller == null) {
            Toast.makeText(this, "Çalar hazırlanıyor, tekrar dene", Toast.LENGTH_SHORT).show();
            return;
        }
        controller.setMediaItems(toMediaItems(songs), new Random().nextInt(songs.size()), 0);
        controller.setShuffleModeEnabled(true);
        controller.prepare();
        controller.play();
    }

    private List<MediaItem> toMediaItems(List<Song> songs) {
        List<MediaItem> items = new ArrayList<>();
        for (Song song : songs) {
            MediaMetadata metadata = new MediaMetadata.Builder()
                    .setTitle(song.title)
                    .setArtist(song.artist)
                    .setArtworkUri(CoverStore.uriOrNull(this, song.id)) // bildirim/kilit ekranı
                    .build();
            items.add(new MediaItem.Builder()
                    .setMediaId(String.valueOf(song.id))
                    .setUri(song.uri)
                    .setMediaMetadata(metadata)
                    .build());
        }
        return items;
    }

    private void setUpMiniPlayer() {
        miniPlayer = findViewById(R.id.miniPlayer);
        miniCover = findViewById(R.id.miniCover);
        nowPlayingTitle = findViewById(R.id.nowPlayingTitle);
        nowPlayingArtist = findViewById(R.id.nowPlayingArtist);
        playPauseButton = findViewById(R.id.playPauseButton);
        miniProgress = findViewById(R.id.miniProgress);

        miniPlayer.setOnClickListener(v ->
                startActivity(new Intent(this, NowPlayingActivity.class)));

        playPauseButton.setOnClickListener(v -> {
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
        findViewById(R.id.nextButton).setOnClickListener(v -> {
            MediaController c = player.get();
            if (c != null && c.hasNextMediaItem()) {
                c.seekToNextMediaItem();
            }
        });
    }

    private void updateMiniPlayer() {
        MediaController c = player.get();
        if (c == null || c.getMediaItemCount() == 0) {
            miniPlayer.setVisibility(View.GONE);
            notifyPlaying(-1);
            return;
        }
        miniPlayer.setVisibility(View.VISIBLE);
        MediaMetadata metadata = c.getMediaMetadata();
        nowPlayingTitle.setText(metadata.title != null ? metadata.title : "");
        nowPlayingArtist.setText(metadata.artist != null ? metadata.artist : "");
        playPauseButton.setImageResource(c.isPlaying() ? R.drawable.ic_pause : R.drawable.ic_play);

        MediaItem current = c.getCurrentMediaItem();
        String key = current != null ? current.mediaId : "";
        if (!key.equals(shownCoverKey)) {
            shownCoverKey = key;
            ImageLoader.loadPlayerCover(miniCover, c);
        }
        notifyPlaying(currentSongId(c));
        updateProgress();
    }

    private void updateProgress() {
        MediaController c = player.get();
        if (c == null || miniPlayer.getVisibility() != View.VISIBLE) {
            return;
        }
        long duration = c.getDuration();
        int progress = duration > 0 ? (int) (c.getCurrentPosition() * 1000 / duration) : 0;
        miniProgress.setProgress(progress);
    }

    private void notifyPlaying(long songId) {
        if (libraryFragment != null) {
            libraryFragment.setPlayingId(songId);
        }
        if (playlistsFragment != null) {
            playlistsFragment.setPlayingId(songId);
        }
    }

    static long currentSongId(Player p) {
        MediaItem item = p.getCurrentMediaItem();
        if (item == null) {
            return -1;
        }
        try {
            return Long.parseLong(item.mediaId);
        } catch (NumberFormatException e) {
            return -1;
        }
    }
}
