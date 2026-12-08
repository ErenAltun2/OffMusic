package com.erenaltun.offmusic;

import android.content.ContentUris;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.MediaStore;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Telefondaki tüm şarkıları Android'in medya veritabanından (MediaStore) okur.
 * Daha önce indirdiğin şarkılar da, OffMusic ile indirdiklerin de burada görünür.
 */
public final class MusicRepository {

    private MusicRepository() {
    }

    public static List<Song> loadAllSongs(Context context) {
        List<Song> songs = new ArrayList<>();
        Uri collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI;
        String[] projection = {
                MediaStore.Audio.Media._ID,
                MediaStore.Audio.Media.TITLE,
                MediaStore.Audio.Media.ARTIST,
                MediaStore.Audio.Media.DURATION
        };
        String selection = MediaStore.Audio.Media.IS_MUSIC + " != 0";
        String sortOrder = MediaStore.Audio.Media.DATE_ADDED + " DESC";

        try (Cursor cursor = context.getContentResolver()
                .query(collection, projection, selection, null, sortOrder)) {
            if (cursor == null) {
                return songs;
            }
            int idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID);
            int titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE);
            int artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST);
            int durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION);

            while (cursor.moveToNext()) {
                long id = cursor.getLong(idCol);
                String title = cursor.getString(titleCol);
                String artist = cursor.getString(artistCol);
                if (artist == null || artist.equals("<unknown>")) {
                    artist = "Bilinmeyen sanatçı";
                }
                long duration = cursor.getLong(durationCol);
                Uri uri = ContentUris.withAppendedId(collection, id);
                songs.add(new Song(id, title, artist, duration, uri));
            }
        } catch (SecurityException e) {
            // İzin verilmemiş: boş liste dön
        }
        return songs;
    }

    /** Çalma listesindeki şarkı id'lerini, listedeki sırayla Song nesnelerine çevirir. */
    public static List<Song> loadSongsByIds(Context context, List<Long> ids) {
        Map<Long, Song> byId = new HashMap<>();
        for (Song song : loadAllSongs(context)) {
            byId.put(song.id, song);
        }
        List<Song> result = new ArrayList<>();
        for (Long id : ids) {
            Song song = byId.get(id);
            if (song != null) {
                result.add(song);
            }
        }
        return result;
    }
}
