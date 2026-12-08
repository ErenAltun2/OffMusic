package com.erenaltun.offmusic;

import android.content.Context;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.schabi.newpipe.extractor.stream.StreamInfoItem;

import java.util.List;

/** "Ara" sekmesi: YouTube'da arama ve indirme. */
public class SearchFragment extends Fragment {

    private static final String TAG = "OffMusic";

    private EditText searchInput;
    private ProgressBar progress;
    private TextView emptyText;
    private SearchAdapter adapter;
    private ProgressBar loadMoreProgress;
    private LinearLayoutManager layoutManager;

    /** Şu anki arama; kaydırdıkça devam sayfaları buradan gelir */
    private YoutubeRepository.SearchSession session;
    private boolean loadingMore = false;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_search, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        searchInput = view.findViewById(R.id.searchInput);
        progress = view.findViewById(R.id.searchProgress);
        emptyText = view.findViewById(R.id.searchEmpty);

        loadMoreProgress = view.findViewById(R.id.loadMoreProgress);
        RecyclerView list = view.findViewById(R.id.searchResults);
        layoutManager = new LinearLayoutManager(requireContext());
        list.setLayoutManager(layoutManager);
        // Listenin sonuna yaklaşınca devamını yükle (sınırsız kaydırma)
        list.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull RecyclerView rv, int dx, int dy) {
                if (dy <= 0) {
                    return;
                }
                int last = layoutManager.findLastVisibleItemPosition();
                if (last >= adapter.getItemCount() - 5) {
                    loadMore();
                }
            }
        });
        adapter = new SearchAdapter(new SearchAdapter.Listener() {
            @Override
            public void onDownloadClick(int position) {
                download(position);
            }

            @Override
            public void onPreviewClick(int position) {
                preview(position);
            }
        });
        list.setAdapter(adapter);

        view.findViewById(R.id.searchButton).setOnClickListener(v -> search());
        searchInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                search();
                return true;
            }
            return false;
        });
    }

    private void search() {
        String query = searchInput.getText().toString().trim();
        if (query.isEmpty()) {
            return;
        }
        hideKeyboard();
        progress.setVisibility(View.VISIBLE);
        emptyText.setVisibility(View.GONE);

        adapter.setItems(new java.util.ArrayList<>());
        loadingMore = false;
        loadMoreProgress.setVisibility(View.GONE);

        AppExecutors.io(() -> {
            try {
                YoutubeRepository.SearchSession newSession = new YoutubeRepository.SearchSession(query);
                List<StreamInfoItem> results = newSession.loadNext();
                runOnUi(() -> {
                    session = newSession;
                    progress.setVisibility(View.GONE);
                    adapter.setItems(results);
                    if (results.isEmpty()) {
                        emptyText.setText("Sonuç bulunamadı");
                        emptyText.setVisibility(View.VISIBLE);
                    }
                });
            } catch (Exception e) {
                Log.e(TAG, "Arama hatası", e);
                runOnUi(() -> {
                    progress.setVisibility(View.GONE);
                    toast("Arama başarısız: " + e.getMessage());
                });
            }
        });
    }

    /** Sonraki sayfayı getirip listenin sonuna ekler. */
    private void loadMore() {
        YoutubeRepository.SearchSession current = session;
        if (current == null || loadingMore || !current.hasMore()) {
            return;
        }
        loadingMore = true;
        loadMoreProgress.setVisibility(View.VISIBLE);
        AppExecutors.io(() -> {
            try {
                List<StreamInfoItem> more = current.loadNext();
                runOnUi(() -> {
                    if (current != session) {
                        return; // bu arada yeni arama yapıldı
                    }
                    loadingMore = false;
                    loadMoreProgress.setVisibility(View.GONE);
                    adapter.addItems(more);
                });
            } catch (Exception e) {
                Log.e(TAG, "Devam sayfası hatası", e);
                runOnUi(() -> {
                    loadingMore = false;
                    loadMoreProgress.setVisibility(View.GONE);
                });
            }
        });
    }

    /** İndirmeden dinle: ses adresini bul, çalara gönder. */
    private void preview(int position) {
        StreamInfoItem item = adapter.getItem(position);
        String url = item.getUrl();
        adapter.setStatus(url, "Açılıyor...");
        AppExecutors.io(() -> {
            try {
                YoutubeRepository.Preview preview = YoutubeRepository.resolvePreview(url);
                runOnUi(() -> {
                    adapter.setStatus(url, null);
                    adapter.setPreviewing(url);
                    ((MainActivity) requireActivity()).playPreview(url, preview);
                });
            } catch (Exception e) {
                Log.e(TAG, "Önizleme hatası", e);
                runOnUi(() -> {
                    adapter.setStatus(url, null);
                    toast("Önizleme açılamadı: " + e.getMessage());
                });
            }
        });
    }

    private void download(int position) {
        StreamInfoItem item = adapter.getItem(position);
        String url = item.getUrl();
        if (adapter.isBusyOrDone(url)) {
            return; // zaten indiriliyor / indirildi
        }
        adapter.setStatus(url, "İndirme hazırlanıyor...");
        Context appContext = requireContext().getApplicationContext();

        AppExecutors.io(() -> {
            try {
                YoutubeRepository.downloadAudio(appContext, url, item.getName(),
                        (downloaded, total) -> runOnUi(() -> {
                            String text = total > 0
                                    ? "İndiriliyor %" + (downloaded * 100 / total)
                                    : "İndiriliyor " + Format.megabytes(downloaded);
                            adapter.setStatus(url, text);
                        }));
                runOnUi(() -> {
                    adapter.markDownloaded(url);
                    toast("İndirildi: " + item.getName());
                    if (getActivity() instanceof MainActivity) {
                        ((MainActivity) getActivity()).onSongDownloaded();
                    }
                });
            } catch (Exception e) {
                Log.e(TAG, "İndirme hatası", e);
                runOnUi(() -> {
                    adapter.setStatus(url, null);
                    toast("İndirme başarısız: " + e.getMessage());
                });
            }
        });
    }

    /** Arka plandan gelen sonucu ekrana güvenle uygular (fragment kapandıysa atlar). */
    private void runOnUi(Runnable action) {
        AppExecutors.main(() -> {
            if (isAdded() && getView() != null) {
                action.run();
            }
        });
    }

    private void toast(String message) {
        Toast.makeText(requireContext(), message, Toast.LENGTH_LONG).show();
    }

    private void hideKeyboard() {
        InputMethodManager imm = (InputMethodManager) requireContext()
                .getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.hideSoftInputFromWindow(searchInput.getWindowToken(), 0);
        }
        searchInput.clearFocus();
    }
}
