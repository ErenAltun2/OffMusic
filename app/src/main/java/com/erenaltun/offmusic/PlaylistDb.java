package com.erenaltun.offmusic;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.List;

/**
 * Çalma listelerini telefondaki SQLite veritabanında tutar.
 *
 * Tablolar:
 *   playlists      (id, name)
 *   playlist_songs (playlist_id, audio_id, added_at)  -> audio_id = MediaStore'daki şarkı id'si
 *   play_history   (audio_id, play_count, last_played) -> dinleme istatistikleri (sürüm 2)
 */
public class PlaylistDb extends SQLiteOpenHelper {

    private static final String DB_NAME = "offmusic.db";
    private static final int DB_VERSION = 2;

    private static PlaylistDb instance;

    public static synchronized PlaylistDb get(Context context) {
        if (instance == null) {
            instance = new PlaylistDb(context.getApplicationContext());
        }
        return instance;
    }

    private PlaylistDb(Context context) {
        super(context, DB_NAME, null, DB_VERSION);
    }

    @Override
    public void onConfigure(SQLiteDatabase db) {
        super.onConfigure(db);
        db.setForeignKeyConstraintsEnabled(true);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE playlists ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "name TEXT NOT NULL UNIQUE)");
        db.execSQL("CREATE TABLE playlist_songs ("
                + "playlist_id INTEGER NOT NULL, "
                + "audio_id INTEGER NOT NULL, "
                + "added_at INTEGER NOT NULL, "
                + "PRIMARY KEY (playlist_id, audio_id), "
                + "FOREIGN KEY (playlist_id) REFERENCES playlists(id) ON DELETE CASCADE)");
        createPlayHistory(db);
    }

    /** Eski sürümü kullananların veritabanına yeni tabloyu ekler, listeleri silinmez. */
    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion < 2) {
            createPlayHistory(db);
        }
    }

    private void createPlayHistory(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS play_history ("
                + "audio_id INTEGER PRIMARY KEY, "
                + "play_count INTEGER NOT NULL DEFAULT 0, "
                + "last_played INTEGER NOT NULL)");
    }

    // ------------------------------------------------------------ Dinleme istatistikleri

    /** Şarkı bir kez dinlendi: sayacı 1 artır (ilk kez dinleniyorsa satır ekle). */
    public void recordPlay(long audioId) {
        // Not: "ON CONFLICT DO UPDATE" eski Android sürümlerindeki SQLite'ta yok,
        // o yüzden önce güncellemeyi deniyoruz, satır yoksa ekliyoruz.
        SQLiteDatabase db = getWritableDatabase();
        long now = System.currentTimeMillis();
        db.beginTransaction();
        try {
            db.execSQL("UPDATE play_history SET play_count = play_count + 1, last_played = ? "
                    + "WHERE audio_id = ?", new Object[]{now, audioId});
            db.execSQL("INSERT OR IGNORE INTO play_history (audio_id, play_count, last_played) "
                    + "VALUES (?, 1, ?)", new Object[]{audioId, now});
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    /** En çok dinlenen şarkılar: [audio_id, play_count] çiftleri, çoktan aza. */
    public List<long[]> getTopPlayed(int limit) {
        List<long[]> result = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT audio_id, play_count FROM play_history "
                        + "ORDER BY play_count DESC, last_played DESC LIMIT ?",
                new String[]{String.valueOf(limit)})) {
            while (c.moveToNext()) {
                result.add(new long[]{c.getLong(0), c.getLong(1)});
            }
        }
        return result;
    }

    /** Yeni liste oluşturur. Aynı isimde liste varsa -1 döner. */
    public long createPlaylist(String name) {
        ContentValues values = new ContentValues();
        values.put("name", name);
        return getWritableDatabase().insertWithOnConflict(
                "playlists", null, values, SQLiteDatabase.CONFLICT_IGNORE);
    }

    public void deletePlaylist(long playlistId) {
        getWritableDatabase().delete("playlists", "id = ?",
                new String[]{String.valueOf(playlistId)});
    }

    public List<Playlist> getPlaylists() {
        List<Playlist> result = new ArrayList<>();
        String sql = "SELECT p.id, p.name, COUNT(ps.audio_id) "
                + "FROM playlists p "
                + "LEFT JOIN playlist_songs ps ON ps.playlist_id = p.id "
                + "GROUP BY p.id "
                + "ORDER BY p.name COLLATE NOCASE";
        try (Cursor c = getReadableDatabase().rawQuery(sql, null)) {
            while (c.moveToNext()) {
                result.add(new Playlist(c.getLong(0), c.getString(1), c.getInt(2)));
            }
        }
        return result;
    }

    /** Şarkıyı listeye ekler. Şarkı zaten listedeyse false döner. */
    public boolean addSong(long playlistId, long audioId) {
        ContentValues values = new ContentValues();
        values.put("playlist_id", playlistId);
        values.put("audio_id", audioId);
        values.put("added_at", System.currentTimeMillis());
        long row = getWritableDatabase().insertWithOnConflict(
                "playlist_songs", null, values, SQLiteDatabase.CONFLICT_IGNORE);
        return row != -1;
    }

    public void removeSong(long playlistId, long audioId) {
        getWritableDatabase().delete("playlist_songs", "playlist_id = ? AND audio_id = ?",
                new String[]{String.valueOf(playlistId), String.valueOf(audioId)});
    }

    /** Şarkı telefondan silinince bütün listelerden de çıkar. */
    public void removeSongEverywhere(long audioId) {
        String[] args = {String.valueOf(audioId)};
        getWritableDatabase().delete("playlist_songs", "audio_id = ?", args);
        getWritableDatabase().delete("play_history", "audio_id = ?", args);
    }

    public List<Long> getSongIds(long playlistId) {
        List<Long> ids = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT audio_id FROM playlist_songs WHERE playlist_id = ? ORDER BY added_at",
                new String[]{String.valueOf(playlistId)})) {
            while (c.moveToNext()) {
                ids.add(c.getLong(0));
            }
        }
        return ids;
    }
}
