package dev.xyu.music;

import okhttp3.Call;
import okhttp3.FormBody;
import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONTokener;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;
import java.util.concurrent.TimeUnit;

public final class HttpTools {
    public static final OkHttpClient CLIENT = new OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS).readTimeout(20, TimeUnit.SECONDS).build();
    public static Call call(String url, JSONObject options) throws Exception {
        HttpUrl parsed = HttpUrl.parse(url);
        if (parsed == null || (!parsed.scheme().equals("http") && !parsed.scheme().equals("https")))
            throw new Exception("只支持 HTTP / HTTPS 地址");
        Request.Builder builder = new Request.Builder().url(parsed).header("User-Agent", "XYU-Music/0.1");
        JSONObject headers = options.optJSONObject("headers");
        if (headers != null) {
            Iterator<String> keys = headers.keys();
            while (keys.hasNext()) { String key = keys.next(); builder.header(key, headers.optString(key)); }
        }
        RequestBody body = null;
        JSONObject form = options.optJSONObject("form");
        JSONObject formData = options.optJSONObject("formData");
        if (form != null) {
            FormBody.Builder values = new FormBody.Builder();
            Iterator<String> keys = form.keys();
            while (keys.hasNext()) { String key = keys.next(); values.add(key, form.optString(key)); }
            body = values.build();
        } else if (formData != null) {
            MultipartBody.Builder values = new MultipartBody.Builder().setType(MultipartBody.FORM);
            Iterator<String> keys = formData.keys();
            while (keys.hasNext()) { String key = keys.next(); values.addFormDataPart(key, formData.optString(key)); }
            body = values.build();
        } else if (options.has("body") && !options.isNull("body")) {
            Object value = options.get("body");
            byte[] bytes;
            if (value instanceof JSONArray) {
                JSONArray data = (JSONArray) value; bytes = new byte[data.length()];
                for (int i = 0; i < bytes.length; i++) bytes[i] = (byte) data.getInt(i);
            } else bytes = value.toString().getBytes(StandardCharsets.UTF_8);
            String contentType = headers == null ? "" : headers.optString("Content-Type", headers.optString("content-type"));
            if (contentType.isEmpty()) contentType = value instanceof JSONObject ? "application/json" : "text/plain; charset=utf-8";
            body = RequestBody.create(bytes, MediaType.parse(contentType));
        }
        String method = options.optString("method", "GET").toUpperCase(java.util.Locale.ROOT);
        if (method.equals("GET") || method.equals("HEAD")) body = null;
        else if (body == null) body = RequestBody.create(new byte[0], null);
        builder.method(method, body);
        int timeout = Math.max(1000, Math.min(60000, options.optInt("timeout", 20000)));
        return CLIENT.newBuilder().callTimeout(timeout, TimeUnit.MILLISECONDS).build().newCall(builder.build());
    }
    public static String read(ResponseBody body, int limit) throws Exception {
        if (body == null) return "";
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (InputStream input = body.byteStream()) {
            byte[] buffer = new byte[8192]; int count;
            while ((count = input.read(buffer)) != -1) {
                if (out.size() + count > limit) throw new Exception("响应内容过大");
                out.write(buffer, 0, count);
            }
        }
        Charset charset = body.contentType() == null ? StandardCharsets.UTF_8 : body.contentType().charset(StandardCharsets.UTF_8);
        return out.toString(charset.name());
    }
    public static JSONObject response(Response response) throws Exception {
        String text = read(response.body(), 4 * 1024 * 1024);
        Object body = text;
        try {
            Object value = new JSONTokener(text).nextValue();
            if (value instanceof JSONObject || value instanceof JSONArray) body = value;
        } catch (Exception ignored) { }
        JSONObject headers = new JSONObject();
        for (String name : response.headers().names()) headers.put(name.toLowerCase(java.util.Locale.ROOT), response.header(name));
        return new JSONObject().put("statusCode", response.code()).put("statusMessage", response.message())
                .put("headers", headers).put("body", body);
    }
}
