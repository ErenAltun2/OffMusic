package com.erenaltun.offmusic;

import android.net.Uri;

/** Telefondaki bir şarkı (MediaStore kaydı). */
public class Song {
    public final long id;
    public final String title;
    public final String artist;
    public final long durationMs;
    public final Uri uri;

    public Song(long id, String title, String artist, long durationMs, Uri uri) {
        this.id = id;
        this.title = title;
        this.artist = artist;
        this.durationMs = durationMs;
        this.uri = uri;
    }
}
