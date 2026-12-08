package com.erenaltun.offmusic;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.PopupMenu;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** "Kütüphane" sekmesi: telefondaki tüm şarkılar. Dokun: çal, + : listeye ekle. */
public class LibraryFragment extends Fragment {

    private final List<Song> allSongs = new ArrayList<>();
    private SongAdapter adapter;
    private EditText filterInput;
    private TextView infoText;
    private Button grantButton;
    private View topSection;
    private TopSongAdapter topAdapter;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_library, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        filterInput = view.findViewById(R.id.filterInput);
        infoText = view.findViewById(R.id.libraryInfo);
        grantButton = view.findViewById(R.id.grantButton);
        topSection = view.findViewById(R.id.topSection);

        // En çok dinlediklerin şeridi (yatay)
        RecyclerView topList = view.findViewById(R.id.topSongsList);
        topList.setLayoutManager(new LinearLayoutManager(requireContext(),
                LinearLayoutManager.HORIZONTAL, false));
        topAdapter = new TopSongAdapter(position ->
                ((MainActivity) requireActivity()).playSongs(topAdapter.getSongs(), position));
        topList.setAdapter(topAdapter);
        view.findViewById(R.id.playTopButton).setOnClickListener(v -> {
            List<Song> top = topAdapter.getSongs();
            if (!top.isEmpty()) {
                ((MainActivity) requireActivity()).playSongs(top, 0);
            }
        });

        RecyclerView list = view.findViewById(R.id.librarySongs);
        list.setLayoutManager(new LinearLayoutManager(requireContext()));
        adapter = new SongAdapter(R.drawable.ic_more_vert, "Seçenekler",
                new SongAdapter.Listener() {
                    @Override
                    public void onSongClick(int position) {
                        MainActivity activity = (MainActivity) requireActivity();
                        activity.playSongs(adapter.getSongs(), position);
                    }

                    @Override
                    public void onActionClick(int position, View anchor) {
                        showSongMenu(adapter.getSong(position), anchor);
                    }
                });
        list.setAdapter(adapter);

        view.findViewById(R.id.shuffleAllButton).setOnClickListener(v -> {
            List<Song> songs = adapter.getSongs();
            if (!songs.isEmpty()) {
                ((MainActivity) requireActivity()).playShuffled(songs);
            }
        });

        grantButton.setOnClickListener(v ->
                ((MainActivity) requireActivity()).requestAudioPermission());

        filterInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                applyFilter();
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        reload();
    }

    @Override
    public void onHiddenChanged(boolean hidden) {
        super.onHiddenChanged(hidden);
        if (!hidden) {
            reload();
        }
    }

    /** ⋮ menüsü: Listeye ekle / Telefondan sil */
    private void showSongMenu(Song song, View anchor) {
        PopupMenu menu = new PopupMenu(requireContext(), anchor);
        menu.inflate(R.menu.song_options);
        menu.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == R.id.action_add_to_playlist) {
                PlaylistDialogs.showAddToPlaylist(requireContext(), song);
                return true;
            } else if (item.getItemId() == R.id.action_delete) {
                ((MainActivity) requireActivity()).deleteSong(song);
                return true;
            }
            return false;
        });
        menu.show();
    }

    /** Çalan şarkı değişince listede vurgula. */
    public void setPlayingId(long id) {
        if (adapter != null) {
            adapter.setPlayingId(id);
        }
    }

    /** Şarkıları MediaStore'dan yeniden okur. */
    public void reload() {
        if (getView() == null) {
            return;
        }
        MainActivity activity = (MainActivity) requireActivity();
        if (!activity.hasAudioPermission()) {
            infoText.setText("Telefondaki şarkılarını görmek için müzik dosyalarına erişim izni gerekiyor.");
            grantButton.setVisibility(View.VISIBLE);
            adapter.setSongs(new ArrayList<>());
            return;
        }
        grantButton.setVisibility(View.GONE);
        infoText.setText("Yükleniyor...");

        android.content.Context appContext = requireContext().getApplicationContext();
        AppExecutors.io(() -> {
            List<Song> songs = MusicRepository.loadAllSongs(appContext);

            // En çok dinlenen 20 şarkı (telefonda hâlâ duranlar)
            Map<Long, Song> byId = new HashMap<>();
            for (Song song : songs) {
                byId.put(song.id, song);
            }
            List<Song> top = new ArrayList<>();
            Map<Long, Long> counts = new HashMap<>();
            for (long[] row : PlaylistDb.get(appContext).getTopPlayed(20)) {
                Song song = byId.get(row[0]);
                if (song != null) {
                    top.add(song);
                    counts.put(song.id, row[1]);
                }
            }

            AppExecutors.main(() -> {
                if (!isAdded() || getView() == null) {
                    return;
                }
                allSongs.clear();
                allSongs.addAll(songs);
                topAdapter.setData(top, counts);
                applyFilter();
            });
        });
    }

    private void applyFilter() {
        String query = filterInput.getText().toString().trim().toLowerCase(Locale.getDefault());
        List<Song> filtered = new ArrayList<>();
        for (Song song : allSongs) {
            if (query.isEmpty()
                    || song.title.toLowerCase(Locale.getDefault()).contains(query)
                    || song.artist.toLowerCase(Locale.getDefault()).contains(query)) {
                filtered.add(song);
            }
        }
        adapter.setSongs(filtered);
        // Arama yaparken şeridi gizle, listeye yer kalsın
        boolean showTop = query.isEmpty() && topAdapter.getItemCount() > 0;
        topSection.setVisibility(showTop ? View.VISIBLE : View.GONE);
        if (allSongs.isEmpty()) {
            infoText.setText("Telefonda şarkı bulunamadı. Ara sekmesinden indirebilirsin.");
        } else {
            infoText.setText(filtered.size() + " şarkı");
        }
    }
}
