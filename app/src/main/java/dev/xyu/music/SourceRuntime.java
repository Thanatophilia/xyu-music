package dev.xyu.music;

import android.annotation.SuppressLint;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import org.json.JSONObject;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.Response;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

public final class SourceRuntime {
    public interface Listener { void changed(); }
    public interface Result { void complete(Object value, String error); }
    private final Context context;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Map<String, Result> pending = new HashMap<>();
    private final Map<String, Call> calls = new HashMap<>();
    private WebView web;
    private Listener listener;
    private int generation;
    private long sequence;
    public JSONObject capabilities = new JSONObject();
    public String status = "未启用音源";
    public boolean ready;
    public String update = "";

    public SourceRuntime(Context context, Listener listener) { this.context = context; this.listener = listener; }
    @SuppressLint({"SetJavaScriptEnabled", "JavascriptInterface"})
    public void load(JSONObject source) {
        close();
        if (source == null) { status = "未启用音源"; changed(); return; }
        int current = generation;
        status = "正在初始化音源…"; changed();
        try {
            String preload;
            try (java.io.InputStream input = context.getAssets().open("runtime.js")) {
                java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
                byte[] buffer = new byte[8192]; int count;
                while ((count = input.read(buffer)) != -1) out.write(buffer, 0, count);
                preload = out.toString(java.nio.charset.StandardCharsets.UTF_8.name());
            }
            final String runtime = preload;
            web = new WebView(context);
            web.getSettings().setJavaScriptEnabled(true);
            web.getSettings().setAllowFileAccess(false);
            web.getSettings().setAllowContentAccess(false);
            web.getSettings().setDomStorageEnabled(false);
            web.getSettings().setBlockNetworkLoads(true);
            web.addJavascriptInterface(new Bridge(current), "XyuHost");
            web.setWebViewClient(new WebViewClient() {
                @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) { return true; }
                @Override public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                    return new WebResourceResponse("text/plain", "UTF-8", new ByteArrayInputStream(new byte[0]));
                }
                @Override public boolean onRenderProcessGone(WebView view, android.webkit.RenderProcessGoneDetail detail) {
                    if (generation == current) { close(); status = "音源运行环境已停止，请重新启用"; changed(); }
                    return true;
                }
                @Override public void onPageFinished(WebView view, String url) {
                    if (current != generation || view != web) return;
                    view.evaluateJavascript(runtime, ignored -> {
                        if (current != generation || web == null) return;
                        web.evaluateJavascript("__xyuSetup(" + source + ");__xyuRun(" + JSONObject.quote(source.optString("rawScript")) + ");", null);
                    });
                }
            });
            web.loadDataWithBaseURL("https://xyu-runtime.invalid/", "<html><head><meta http-equiv='Content-Security-Policy' content=\"default-src 'none'; script-src 'unsafe-inline' 'unsafe-eval'; connect-src 'none'\"></head><body></body></html>", "text/html", "UTF-8", null);
            main.postDelayed(() -> {
                if (current == generation && !ready) { close(); status = "音源初始化超时，请检查脚本或网络"; changed(); }
            }, 20000);
        } catch (Exception e) { close(); status = "初始化失败：" + e.getMessage(); changed(); }
    }
    private void changed() { if (listener != null) listener.changed(); }
    public boolean supports(String source, String action) {
        JSONObject info = capabilities.optJSONObject(source);
        org.json.JSONArray actions = info == null ? null : info.optJSONArray("actions");
        if (!ready || actions == null) return false;
        for (int i = 0; i < actions.length(); i++) if (action.equals(actions.optString(i))) return true;
        return false;
    }
    public void request(String source, String action, JSONObject info, Result callback) {
        if (!supports(source, action) || web == null) { callback.complete(null, "当前音源不支持 " + source + " 的 " + action); return; }
        String id = String.valueOf(++sequence);
        pending.put(id, callback);
        try {
            JSONObject data = new JSONObject().put("source", source).put("action", action).put("info", info);
            web.evaluateJavascript("__xyuRequest(" + JSONObject.quote(id) + "," + data + ")", null);
            main.postDelayed(() -> {
                Result result = pending.remove(id);
                if (result != null) result.complete(null, "音源解析超时");
            }, 30000);
        } catch (Exception e) { pending.remove(id); callback.complete(null, e.getMessage()); }
    }
    public void close() {
        generation++; ready = false; capabilities = new JSONObject(); update = "";
        for (Call call : calls.values()) call.cancel(); calls.clear();
        Map<String, Result> old = new HashMap<>(pending); pending.clear();
        if (web != null) { web.removeJavascriptInterface("XyuHost"); web.destroy(); web = null; }
        for (Result result : old.values()) result.complete(null, "音源已切换或停用");
    }
    private void httpResult(int current, String id, String error, JSONObject response) {
        main.post(() -> {
            if (generation != current || web == null) return;
            calls.remove(id);
            web.evaluateJavascript("__xyuHttp(" + JSONObject.quote(id) + "," + (error == null ? "null" : JSONObject.quote(error)) + "," + (response == null ? "null" : response) + ")", null);
        });
    }
    private final class Bridge {
        private final int current;
        Bridge(int current) { this.current = current; }
        @JavascriptInterface public String crypto(String input) { return CryptoBridge.call(input); }
        @JavascriptInterface public void post(String message) {
            if (message == null || message.length() > 4 * 1024 * 1024) return;
            main.post(() -> {
                if (current != generation) return;
                try {
                    JSONObject value = new JSONObject(message);
                    String id = value.optString("id");
                    switch (value.optString("type")) {
                        case "event": {
                            JSONObject data = value.optJSONObject("data");
                            if (data == null) break;
                            if (value.optString("event").equals("inited") && !ready) {
                                JSONObject sources = data.optJSONObject("sources");
                                if (sources == null || sources.length() == 0) throw new Exception("音源未声明可用平台");
                                capabilities = sources; ready = true; status = "音源已就绪"; changed();
                            } else if (value.optString("event").equals("updateAlert") && update.isEmpty()) {
                                update = data.optString("log");
                                if (update.length() > 1024) update = update.substring(0, 1024);
                                changed();
                            }
                            break;
                        }
                        case "result": {
                            Result result = pending.remove(id);
                            if (result != null) result.complete(value.opt("value"), value.has("error") ? value.optString("error") : null);
                            break;
                        }
                        case "cancel": { Call call = calls.remove(id); if (call != null) call.cancel(); break; }
                        case "http": {
                            if (calls.size() >= 16) { httpResult(current, id, "音源并发请求过多", null); break; }
                            try {
                                JSONObject options = value.optJSONObject("options");
                                Call call = HttpTools.call(value.getString("url"), options == null ? new JSONObject() : options);
                                calls.put(id, call);
                                call.enqueue(new Callback() {
                                    @Override public void onFailure(Call call, IOException e) { httpResult(current, id, e.getMessage(), null); }
                                    @Override public void onResponse(Call call, Response response) {
                                        try (Response received = response) { httpResult(current, id, null, HttpTools.response(received)); }
                                        catch (Exception e) { httpResult(current, id, e.getMessage(), null); }
                                    }
                                });
                            } catch (Exception e) { httpResult(current, id, e.getMessage(), null); }
                            break;
                        }
                        case "error": {
                            String error = value.optString("message", "脚本错误");
                            if (!ready) close(); status = "脚本错误：" + error; changed(); break;
                        }
                    }
                } catch (Exception e) { if (!ready) close(); status = "音源错误：" + e.getMessage(); changed(); }
            });
        }
    }
}
