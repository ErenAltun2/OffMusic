package com.erenaltun.offmusic;

import org.schabi.newpipe.extractor.downloader.Downloader;
import org.schabi.newpipe.extractor.downloader.Request;
import org.schabi.newpipe.extractor.downloader.Response;
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException;

import java.io.IOException;
import java.util.List;
import java.util.Map;

import okhttp3.OkHttpClient;
import okhttp3.RequestBody;

public class OkHttpDownloader extends Downloader {

    private static final String USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:128.0) Gecko/20100101 Firefox/128.0";

    private final OkHttpClient client = new OkHttpClient();

    @Override
    public Response execute(Request request) throws IOException, ReCaptchaException {
        String url = request.url();
        byte[] data = request.dataToSend();
        RequestBody body = data != null ? RequestBody.create(data) : null;

        okhttp3.Request.Builder builder = new okhttp3.Request.Builder()
                .method(request.httpMethod(), body)
                .url(url)
                .addHeader("User-Agent", USER_AGENT);

        for (Map.Entry<String, List<String>> header : request.headers().entrySet()) {
            builder.removeHeader(header.getKey());
            for (String value : header.getValue()) {
                builder.addHeader(header.getKey(), value);
            }
        }

        try (okhttp3.Response response = client.newCall(builder.build()).execute()) {
            if (response.code() == 429) {
                throw new ReCaptchaException("Çok fazla istek", url);
            }
            String responseBody = response.body() != null ? response.body().string() : null;
            return new Response(response.code(), response.message(),
                    response.headers().toMultimap(), responseBody,
                    response.request().url().toString());
        }
    }
}