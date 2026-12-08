package com.erenaltun.offmusic;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;

/** Çalma listelerini listeler. Tıkla: aç, uzun bas: sil. */
public class PlaylistAdapter extends RecyclerView.Adapter<PlaylistAdapter.ViewHolder> {

    public interface Listener {
        void onPlaylistClick(Playlist playlist);

        void onPlaylistLongClick(Playlist playlist);
    }

    private final List<Playlist> playlists = new ArrayList<>();
    private final Listener listener;

    public PlaylistAdapter(Listener listener) {
        this.listener = listener;
    }

    public void setPlaylists(List<Playlist> newPlaylists) {
        playlists.clear();
        playlists.addAll(newPlaylists);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_playlist, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        Playlist playlist = playlists.get(position);
        holder.name.setText(playlist.name);
        holder.count.setText(playlist.songCount + " şarkı");
        holder.itemView.setOnClickListener(v -> listener.onPlaylistClick(playlist));
        holder.itemView.setOnLongClickListener(v -> {
            listener.onPlaylistLongClick(playlist);
            return true;
        });
    }

    @Override
    public int getItemCount() {
        return playlists.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        final TextView name;
        final TextView count;

        ViewHolder(View itemView) {
            super(itemView);
            name = itemView.findViewById(R.id.playlistName);
            count = itemView.findViewById(R.id.playlistCount);
        }
    }
}
