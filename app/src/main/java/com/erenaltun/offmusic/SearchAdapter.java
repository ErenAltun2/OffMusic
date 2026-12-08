package com.erenaltun.offmusic;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import org.schabi.newpipe.extractor.stream.StreamInfoItem;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** YouTube arama sonuçları: kapak, başlık, kanal · süre, indirme butonu. */
public class SearchAdapter extends RecyclerView.Adapter<SearchAdapter.ViewHolder> {

    public interface Listener {
        void onDownloadClick(int position);

        void onPreviewClick(int position);
    }

    private final List<StreamInfoItem> items = new ArrayList<>();
    /** video url -> "İndiriliyor %40" gibi durum metni */
    private final Map<String, String> statusByUrl = new HashMap<>();
    private final Set<String> downloaded = new HashSet<>();
    /** Şu an önizlemesi çalan video */
    private String previewingUrl;
    private final Listener listener;

    public SearchAdapter(Listener listener) {
        this.listener = listener;
    }

    public void setItems(List<StreamInfoItem> newItems) {
        items.clear();
        items.addAll(newItems);
        notifyDataSetChanged();
    }

    /** Sonraki sayfanın sonuçlarını listenin sonuna ekler (aynı videoyu iki kez eklemez). */
    public void addItems(List<StreamInfoItem> more) {
        Set<String> existing = new HashSet<>();
        for (StreamInfoItem item : items) {
            existing.add(item.getUrl());
        }
        int start = items.size();
        for (StreamInfoItem item : more) {
            if (existing.add(item.getUrl())) {
                items.add(item);
            }
        }
        notifyItemRangeInserted(start, items.size() - start);
    }

    public StreamInfoItem getItem(int position) {
        return items.get(position);
    }

    public boolean isBusyOrDone(String url) {
        return statusByUrl.containsKey(url) || downloaded.contains(url);
    }

    public void setStatus(String url, String status) {
        if (status == null) {
            statusByUrl.remove(url);
        } else {
            statusByUrl.put(url, status);
        }
        refresh(url);
    }

    public void setPreviewing(String url) {
        String old = previewingUrl;
        previewingUrl = url;
        if (old != null) {
            refresh(old);
        }
        if (url != null) {
            refresh(url);
        }
    }

    public void markDownloaded(String url) {
        statusByUrl.remove(url);
        downloaded.add(url);
        refresh(url);
    }

    private void refresh(String url) {
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i).getUrl().equals(url)) {
                notifyItemChanged(i);
            }
        }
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
        StreamInfoItem item = items.get(position);
        String url = item.getUrl();
        holder.title.setText(item.getName());
        ImageLoader.loadUrl(holder.cover, YoutubeRepository.thumbnailUrl(item.getThumbnails(), 180));

        String status = statusByUrl.get(url);
        boolean isDone = downloaded.contains(url);
        if (status != null) {
            holder.info.setText(status);
        } else if (url.equals(previewingUrl)) {
            holder.info.setText("▶ Önizleniyor · beğendiysen indir");
        } else if (isDone) {
            holder.info.setText("İndirildi · Kütüphanede");
        } else {
            String duration = Format.duration(item.getDuration());
            String uploader = item.getUploaderName() != null ? item.getUploaderName() : "";
            holder.info.setText(duration.isEmpty() ? uploader : uploader + " · " + duration);
        }

        holder.action.setImageResource(isDone ? R.drawable.ic_check : R.drawable.ic_download);
        holder.action.setContentDescription(isDone ? "İndirildi" : "İndir");
        boolean enabled = status == null && !isDone;
        holder.action.setEnabled(enabled);
        holder.action.setAlpha(status != null ? 0.3f : 1f);
        holder.action.setOnClickListener(v -> {
            int pos = holder.getBindingAdapterPosition();
            if (pos != RecyclerView.NO_POSITION) {
                listener.onDownloadClick(pos);
            }
        });
        // Satıra ya da ▶'ye dokun: indirmeden dinle
        holder.preview.setVisibility(View.VISIBLE);
        holder.preview.setOnClickListener(v -> {
            int pos = holder.getBindingAdapterPosition();
            if (pos != RecyclerView.NO_POSITION) {
                listener.onPreviewClick(pos);
            }
        });
        holder.itemView.setOnClickListener(v -> holder.preview.performClick());
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        final ImageView cover;
        final TextView title;
        final TextView info;
        final ImageButton action;
        final ImageButton preview;

        ViewHolder(View itemView) {
            super(itemView);
            preview = itemView.findViewById(R.id.songPreview);
            cover = itemView.findViewById(R.id.songCover);
            title = itemView.findViewById(R.id.songTitle);
            info = itemView.findViewById(R.id.songInfo);
            action = itemView.findViewById(R.id.songAction);
        }
    }
}
