package com.github.yohannestz.geoforge.data.net;

import com.github.yohannestz.geoforge.BuildConfig;

import org.json.JSONObject;
import org.json.JSONTokener;

import java.io.IOException;
import java.util.Collections;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;

/** Blocking JSON over HTTP. Call it off the main thread (see Bg). */
public final class Http {
    public static final String USER_AGENT = "GeoForge/" + BuildConfig.VERSION_NAME + " (Android)";
    private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");

    public static final OkHttpClient CLIENT = new OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .addInterceptor(chain -> chain.proceed(chain.request().newBuilder().header("User-Agent", USER_AGENT).build()))
            .build();

    /** Returns a JSONObject or JSONArray. */
    public static Object getJson(String url) throws IOException { return getJson(url, Collections.emptyMap()); }

    public static Object getJson(String url, Map<String, String> headers) throws IOException {
        Request.Builder b = new Request.Builder().url(url).get();
        for (Map.Entry<String, String> h : headers.entrySet()) b.header(h.getKey(), h.getValue());
        return execute(b.build());
    }

    public static Object postJson(String url, JSONObject body, Map<String, String> headers) throws IOException {
        Request.Builder b = new Request.Builder().url(url).post(RequestBody.create(body.toString(), JSON));
        for (Map.Entry<String, String> h : headers.entrySet()) b.header(h.getKey(), h.getValue());
        return execute(b.build());
    }

    private static Object execute(Request request) throws IOException {
        try (Response response = CLIENT.newCall(request).execute()) {
            ResponseBody rb = response.body();
            String text = rb == null ? "" : rb.string();
            if (!response.isSuccessful()) {
                String msg = googleErrorMessage(text);
                throw new HttpException(response.code(), msg != null ? msg : "HTTP " + response.code());
            }
            try {
                return new JSONTokener(text).nextValue();
            } catch (Exception e) {
                throw new IOException("Bad JSON from server", e);
            }
        }
    }

    /** Extracts error.message from Google-style error bodies, for friendlier messages. */
    private static String googleErrorMessage(String body) {
        try {
            Object error = new JSONObject(body).opt("error");
            if (error instanceof JSONObject) return ((JSONObject) error).optString("message", null);
            return error instanceof String ? (String) error : null;
        } catch (Exception e) {
            return null;
        }
    }

    private Http() {}
}
