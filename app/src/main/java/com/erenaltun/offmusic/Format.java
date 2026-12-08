package com.erenaltun.offmusic;

import java.util.Locale;

/** Süre ve boyut biçimlendirme yardımcıları. */
public final class Format {

    private Format() {
    }

    /** 245 saniye -> "4:05" (0 veya bilinmiyorsa boş metin) */
    public static String duration(long seconds) {
        if (seconds <= 0) {
            return "";
        }
        return clock(seconds);
    }

    /** Çalar ekranı için: 65000 ms -> "1:05" (bilinmiyorsa "0:00") */
    public static String time(long millis) {
        if (millis <= 0) {
            return "0:00";
        }
        return clock(millis / 1000);
    }

    private static String clock(long seconds) {
        long h = seconds / 3600;
        long m = (seconds % 3600) / 60;
        long s = seconds % 60;
        if (h > 0) {
            return String.format(Locale.US, "%d:%02d:%02d", h, m, s);
        }
        return String.format(Locale.US, "%d:%02d", m, s);
    }

    /** 3_400_000 bayt -> "3,2 MB" */
    public static String megabytes(long bytes) {
        return String.format(Locale.getDefault(), "%.1f MB", bytes / 1024.0 / 1024.0);
    }
}
