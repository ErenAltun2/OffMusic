package com.erenaltun.offmusic;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Kütüphanenin üstündeki yatay "En çok dinlediklerin" şeridi. */
public class TopSongAdapter extends RecyclerView.Adapter<TopSongAdapter.ViewHolder> {

    public interface Listener {
        void onTopSongClick(int position);
    }

    private final List<Song> songs = new ArrayList<>();
    private final Map<Long, Long> playCounts = new HashMap<>();
    private final Listener listener;

    public TopSongAdapter(Listener listener) {
        this.listener = listener;
    }

    public void setData(List<Song> newSongs, Map<Long, Long> counts) {
        songs.clear();
        songs.addAll(newSongs);
        playCounts.clear();
        playCounts.putAll(counts);
        notifyDataSetChanged();
    }

    public List<Song> getSongs() {
        return new ArrayList<>(songs);
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_top_song, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        Song song = songs.get(position);
        holder.rank.setText(String.valueOf(position + 1));
        holder.title.setText(song.title);
        Long count = playCounts.get(song.id);
        holder.count.setText((count != null ? count : 0) + " kez dinlendi");
        ImageLoader.loadSongCover(holder.cover, song.id);
        holder.itemView.setOnClickListener(v -> {
            int pos = holder.getBindingAdapterPosition();
            if (pos != RecyclerView.NO_POSITION) {
                listener.onTopSongClick(pos);
            }
        });
    }

    @Override
    public int getItemCount() {
        return songs.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        final ImageView cover;
        final TextView rank;
        final TextView title;
        final TextView count;

        ViewHolder(View itemView) {
            super(itemView);
            cover = itemView.findViewById(R.id.topCover);
            rank = itemView.findViewById(R.id.topRank);
            title = itemView.findViewById(R.id.topTitle);
            count = itemView.findViewById(R.id.topCount);
        }
    }
}
