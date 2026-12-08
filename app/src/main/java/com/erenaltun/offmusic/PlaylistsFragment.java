package com.erenaltun.offmusic;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;

import java.util.List;

/**
 * "Listeler" sekmesi. İki modu var:
 *  1) Tüm çalma listeleri (Gym, Ders, ...)
 *  2) Seçilen listenin şarkıları
 */
public class PlaylistsFragment extends Fragment {

    private TextView header;
    private TextView emptyText;
    private MaterialButton actionButton;
    private MaterialButton shuffleButton;
    private RecyclerView list;

    private PlaylistAdapter playlistAdapter;
    private SongAdapter songAdapter;

    /** null ise liste görünümündeyiz, değilse bu listenin içindeyiz */
    private Playlist openPlaylist;

    private final OnBackPressedCallback backCallback = new OnBackPressedCallback(false) {
        @Override
        public void handleOnBackPressed() {
            showPlaylists();
        }
    };

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_playlists, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        header = view.findViewById(R.id.playlistHeader);
        emptyText = view.findViewById(R.id.playlistEmpty);
        actionButton = view.findViewById(R.id.playlistAction);
        shuffleButton = view.findViewById(R.id.playlistShuffle);
        list = view.findViewById(R.id.playlistList);
        list.setLayoutManager(new LinearLayoutManager(requireContext()));

        playlistAdapter = new PlaylistAdapter(new PlaylistAdapter.Listener() {
            @Override
            public void onPlaylistClick(Playlist playlist) {
                showPlaylistSongs(playlist);
            }

            @Override
            public void onPlaylistLongClick(Playlist playlist) {
                confirmDelete(playlist);
            }
        });

        songAdapter = new SongAdapter(R.drawable.ic_delete, "Listeden çıkar",
                new SongAdapter.Listener() {
                    @Override
                    public void onSongClick(int position) {
                        ((MainActivity) requireActivity())
                                .playSongs(songAdapter.getSongs(), position);
                    }

                    @Override
                    public void onActionClick(int position, View anchor) {
                        Song song = songAdapter.getSong(position);
                        PlaylistDb.get(requireContext()).removeSong(openPlaylist.id, song.id);
                        Toast.makeText(requireContext(), "Listeden çıkarıldı",
                                Toast.LENGTH_SHORT).show();
                        showPlaylistSongs(openPlaylist);
                    }
                });

        header.setOnClickListener(v -> {
            if (openPlaylist != null) {
                showPlaylists();
            }
        });

        requireActivity().getOnBackPressedDispatcher()
                .addCallback(getViewLifecycleOwner(), backCallback);

        showPlaylists();
    }

    @Override
    public void onHiddenChanged(boolean hidden) {
        super.onHiddenChanged(hidden);
        backCallback.setEnabled(!hidden && openPlaylist != null);
        if (!hidden) {
            refresh();
        }
    }

    private void refresh() {
        if (getView() == null) {
            return;
        }
        if (openPlaylist == null) {
            showPlaylists();
        } else {
            showPlaylistSongs(openPlaylist);
        }
    }

    private void showPlaylists() {
        openPlaylist = null;
        backCallback.setEnabled(false);
        header.setText("Çalma listeleri");
        shuffleButton.setVisibility(View.GONE);
        actionButton.setText("Yeni liste");
        actionButton.setIconResource(R.drawable.ic_playlist_add);
        actionButton.setOnClickListener(v ->
                PlaylistDialogs.showCreatePlaylist(requireContext(), id -> showPlaylists()));

        List<Playlist> playlists = PlaylistDb.get(requireContext()).getPlaylists();
        playlistAdapter.setPlaylists(playlists);
        list.setAdapter(playlistAdapter);

        emptyText.setText("Henüz liste yok. \"Yeni liste\" ile oluştur, sonra Kütüphane'de şarkıların yanındaki + ile ekle.");
        emptyText.setVisibility(playlists.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void showPlaylistSongs(Playlist playlist) {
        openPlaylist = playlist;
        backCallback.setEnabled(true);
        header.setText("← " + playlist.name);
        actionButton.setText("Çal");
        actionButton.setIconResource(R.drawable.ic_play);
        actionButton.setOnClickListener(null); // şarkılar yüklenince ayarlanacak
        shuffleButton.setVisibility(View.VISIBLE);
        shuffleButton.setOnClickListener(null);
        list.setAdapter(songAdapter);

        MainActivity activity = (MainActivity) requireActivity();
        if (!activity.hasAudioPermission()) {
            songAdapter.setSongs(new java.util.ArrayList<>());
            emptyText.setText("Şarkıları görmek için Kütüphane sekmesinden izin ver.");
            emptyText.setVisibility(View.VISIBLE);
            return;
        }

        android.content.Context appContext = requireContext().getApplicationContext();
        AppExecutors.io(() -> {
            List<Long> ids = PlaylistDb.get(appContext).getSongIds(playlist.id);
            List<Song> songs = MusicRepository.loadSongsByIds(appContext, ids);
            AppExecutors.main(() -> {
                if (!isAdded() || getView() == null || openPlaylist != playlist) {
                    return;
                }
                songAdapter.setSongs(songs);
                emptyText.setText("Bu liste boş. Kütüphane'de şarkıların yanındaki + ile ekle.");
                emptyText.setVisibility(songs.isEmpty() ? View.VISIBLE : View.GONE);
                actionButton.setOnClickListener(v -> {
                    if (!songs.isEmpty()) {
                        activity.playSongs(songs, 0);
                    }
                });
                shuffleButton.setOnClickListener(v -> {
                    if (!songs.isEmpty()) {
                        activity.playShuffled(songs);
                    }
                });
            });
        });
    }

    /** Çalan şarkı değişince listede vurgula. */
    public void setPlayingId(long id) {
        if (songAdapter != null) {
            songAdapter.setPlayingId(id);
        }
    }

    private void confirmDelete(Playlist playlist) {
        new AlertDialog.Builder(requireContext())
                .setTitle("\"" + playlist.name + "\" silinsin mi?")
                .setMessage("Sadece liste silinir, şarkılar telefonda kalır.")
                .setPositiveButton("Sil", (d, w) -> {
                    PlaylistDb.get(requireContext()).deletePlaylist(playlist.id);
                    showPlaylists();
                })
                .setNegativeButton("Vazgeç", null)
                .show();
    }
}
