package com.erenaltun.offmusic;

import android.content.Context;
import android.text.InputType;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;

import java.util.List;
import java.util.function.Consumer;

/** "Listeye ekle" ve "Yeni liste" pencereleri. */
public final class PlaylistDialogs {

    private PlaylistDialogs() {
    }

    /** Şarkıyı hangi listeye ekleyeceğini sorar. En altta "Yeni liste oluştur" seçeneği var. */
    public static void showAddToPlaylist(Context context, Song song) {
        PlaylistDb db = PlaylistDb.get(context);
        List<Playlist> playlists = db.getPlaylists();

        String[] options = new String[playlists.size() + 1];
        for (int i = 0; i < playlists.size(); i++) {
            options[i] = playlists.get(i).name;
        }
        options[playlists.size()] = "+ Yeni liste oluştur";

        new AlertDialog.Builder(context)
                .setTitle("\"" + song.title + "\" hangi listeye eklensin?")
                .setItems(options, (dialog, which) -> {
                    if (which == playlists.size()) {
                        showCreatePlaylist(context, newId -> addAndNotify(context, newId, song));
                    } else {
                        addAndNotify(context, playlists.get(which).id, song);
                    }
                })
                .setNegativeButton("Vazgeç", null)
                .show();
    }

    private static void addAndNotify(Context context, long playlistId, Song song) {
        boolean added = PlaylistDb.get(context).addSong(playlistId, song.id);
        Toast.makeText(context, added ? "Listeye eklendi" : "Bu şarkı zaten listede",
                Toast.LENGTH_SHORT).show();
    }

    /** İsim sorup yeni liste oluşturur. Başarılı olursa onCreated'a yeni listenin id'si gelir. */
    public static void showCreatePlaylist(Context context, Consumer<Long> onCreated) {
        EditText input = new EditText(context);
        input.setHint("Örn. Gym");
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setSingleLine(true);

        FrameLayout container = new FrameLayout(context);
        int padding = (int) (20 * context.getResources().getDisplayMetrics().density);
        container.setPadding(padding, padding / 2, padding, 0);
        container.addView(input);

        new AlertDialog.Builder(context)
                .setTitle("Yeni çalma listesi")
                .setView(container)
                .setPositiveButton("Oluştur", (dialog, which) -> {
                    String name = input.getText().toString().trim();
                    if (name.isEmpty()) {
                        Toast.makeText(context, "Liste adı boş olamaz", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    long id = PlaylistDb.get(context).createPlaylist(name);
                    if (id == -1) {
                        Toast.makeText(context, "Bu isimde bir liste zaten var",
                                Toast.LENGTH_SHORT).show();
                    } else if (onCreated != null) {
                        onCreated.accept(id);
                    }
                })
                .setNegativeButton("Vazgeç", null)
                .show();
    }
}
