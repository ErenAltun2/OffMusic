package com.erenaltun.offmusic;

import android.content.res.ColorStateList;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.color.MaterialColors;

import java.util.ArrayList;
import java.util.List;

/**
 * Telefondaki şarkıları listeler (Kütüphane ve çalma listesi ekranı).
 * Satırda: kapak, şarkı adı, sanatçı · süre, sağda bir işlem butonu (+ ya da çöp kutusu).
 * O an çalan şarkının adı renkli görünür.
 */
public class SongAdapter extends RecyclerView.Adapter<SongAdapter.ViewHolder> {

    public interface Listener {
        void onSongClick(int position);

        void onActionClick(int position, View anchor);
    }

    private final List<Song> songs = new ArrayList<>();
    private final Listener listener;
    private final int actionIcon;
    private final String actionDescription;
    private long playingId = -1;

    public SongAdapter(@DrawableRes int actionIcon, String actionDescription, Listener listener) {
        this.actionIcon = actionIcon;
        this.actionDescription = actionDescription;
        this.listener = listener;
    }

    public void setSongs(List<Song> newSongs) {
        songs.clear();
        songs.addAll(newSongs);
        notifyDataSetChanged();
    }

    public void setPlayingId(long id) {
        if (id == playingId) {
            return;
        }
        playingId = id;
        notifyDataSetChanged();
    }

    public Song getSong(int position) {
        return songs.get(position);
    }

    public List<Song> getSongs() {
        return new ArrayList<>(songs);
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_song, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        Song song = songs.get(position);
        holder.title.setText(song.title);
        String duration = Format.duration(song.durationMs / 1000);
        holder.info.setText(duration.isEmpty() ? song.artist : song.artist + " · " + duration);
        ImageLoader.loadSongCover(holder.cover, song.id);

        if (song.id == playingId) {
            holder.title.setTextColor(MaterialColors.getColor(holder.title,
                    com.google.android.material.R.attr.colorPrimary));
        } else {
            holder.title.setTextColor(holder.defaultTitleColors);
        }

        holder.action.setImageResource(actionIcon);
        holder.action.setContentDescription(actionDescription);

        holder.itemView.setOnClickListener(v -> {
            int pos = holder.getBindingAdapterPosition();
            if (pos != RecyclerView.NO_POSITION) {
                listener.onSongClick(pos);
            }
        });
        holder.action.setOnClickListener(v -> {
            int pos = holder.getBindingAdapterPosition();
            if (pos != RecyclerView.NO_POSITION) {
                listener.onActionClick(pos, v);
            }
        });
    }

    @Override
    public int getItemCount() {
        return songs.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        final ImageView cover;
        final TextView title;
        final TextView info;
        final ImageButton action;
        final ColorStateList defaultTitleColors;

        ViewHolder(View itemView) {
            super(itemView);
            cover = itemView.findViewById(R.id.songCover);
            title = itemView.findViewById(R.id.songTitle);
            info = itemView.findViewById(R.id.songInfo);
            action = itemView.findViewById(R.id.songAction);
            defaultTitleColors = title.getTextColors();
        }
    }
}
