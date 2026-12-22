package dev.xyu.music;

import okhttp3.Call;
import okhttp3.HttpUrl;
import okhttp3.Response;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.InterruptedIOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class SearchRepository {
    public static final String[] SOURCES = {"wy", "tx", "kg", "kw"};
    public static final int LIMIT = 30;
    public static final class Page {
        public final List<Track> tracks;
        public final int page, total;
        public final boolean hasMore;
        Page(List<Track> tracks, int page, int total, boolean hasMore) {
            this.tracks = tracks; this.page = page; this.total = total; this.hasMore = hasMore;
        }
    }
    interface Transport { Call create(String url, JSONObject options) throws Exception; }
    private final Transport transport;
    private final Object lock = new Object();
    private boolean cancelled;
    private Call active;

    public SearchRepository() { this(HttpTools::call); }
    SearchRepository(Transport transport) { this.transport = transport; }
    public static String name(String source) {
        switch (source) {
            case "wy": return "网易云";
            case "tx": return "QQ音乐";
            case "kg": return "酷狗";
            case "kw": return "酷我";
            default: return source;
        }
    }
    public static boolean validSource(String source) {
        for (String value : SOURCES) if (value.equals(source)) return true;
        return false;
    }
    public void cancel() {
        synchronized (lock) { cancelled = true; if (active != null) active.cancel(); }
    }
    private JSONObject get(String url, JSONObject options) throws Exception {
        Call call;
        synchronized (lock) {
            if (cancelled) throw new InterruptedIOException("搜索已取消");
            call = transport.create(url, options); active = call;
        }
        try (Response response = call.execute()) {
            if (!response.isSuccessful()) throw new Exception("搜索服务返回 HTTP " + response.code());
            JSONObject data = new JSONObject(HttpTools.read(response.body(), 4 * 1024 * 1024));
            synchronized (lock) { if (cancelled) throw new InterruptedIOException("搜索已取消"); }
            return data;
        } finally {
            synchronized (lock) { if (active == call) active = null; }
        }
    }
    public List<Track> search(String query) throws Exception { return search("wy", query, 1).tracks; }
    public Page search(String source, String query, int page) throws Exception {
        if (!validSource(source)) throw new IllegalArgumentException("不支持的搜索平台");
        query = query.trim();
        if (query.isEmpty()) throw new IllegalArgumentException("请输入歌曲或歌手");
        if (page < 1) throw new IllegalArgumentException("无效页码");
        return parse(source, get(searchUrl(source, query, page), searchOptions(source, query, page)), page);
    }
    static String searchUrl(String source, String query, int page) {
        switch (source) {
            case "wy": return "https://music.163.com/api/search/get/web";
            case "tx": return "https://u.y.qq.com/cgi-bin/musicu.fcg";
            case "kg": return HttpUrl.get("https://mobileservice.kugou.com/api/v3/search/song").newBuilder()
                    .addQueryParameter("format", "json").addQueryParameter("keyword", query)
                    .addQueryParameter("page", String.valueOf(page)).addQueryParameter("pagesize", String.valueOf(LIMIT))
                    .addQueryParameter("showtype", "1").build().toString();
            case "kw": return HttpUrl.get("https://search.kuwo.cn/r.s").newBuilder()
                    .addQueryParameter("client", "kt").addQueryParameter("all", query)
                    .addQueryParameter("pn", String.valueOf(page - 1)).addQueryParameter("rn", String.valueOf(LIMIT))
                    .addQueryParameter("ver", "kwplayer_ar_9.2.2.1").addQueryParameter("vipver", "1")
                    .addQueryParameter("show_copyright_off", "1").addQueryParameter("newver", "1")
                    .addQueryParameter("ft", "music").addQueryParameter("cluster", "0").addQueryParameter("strategy", "2012")
                    .addQueryParameter("encoding", "utf8").addQueryParameter("rformat", "json")
                    .addQueryParameter("vermerge", "1").addQueryParameter("mobi", "1").addQueryParameter("issubtitle", "1")
                    .build().toString();
            default: throw new IllegalArgumentException("不支持的搜索平台");
        }
    }
    static JSONObject searchOptions(String source, String query, int page) throws Exception {
        JSONObject options = new JSONObject();
        if (source.equals("wy")) {
            options.put("method", "POST").put("form", new JSONObject().put("s", query).put("type", 1)
                    .put("limit", LIMIT).put("offset", (page - 1) * LIMIT))
                    .put("headers", new JSONObject().put("Referer", "https://music.163.com/"));
        } else if (source.equals("tx")) {
            JSONObject param = new JSONObject().put("grp", 1).put("num_per_page", LIMIT).put("page_num", page)
                    .put("query", query).put("remoteplace", "txt.newclient.top").put("search_type", 0)
                    .put("searchid", UUID.randomUUID().toString().replace("-", "").toUpperCase(Locale.ROOT) + "00000");
            JSONObject payload = new JSONObject().put("comm", new JSONObject().put("ct", "19").put("cv", "2151")
                    .put("uin", "0").put("tmeAppID", "qqmusic").put("tmeLoginType", 0))
                    .put("req", new JSONObject().put("module", "music.search.SearchCgiService")
                            .put("method", "DoSearchForQQMusicDesktop").put("param", param));
            options.put("method", "POST").put("body", payload).put("headers", new JSONObject()
                    .put("User-Agent", "QQMusic 14090508(android 12)").put("Referer", "https://y.qq.com/")
                    .put("Content-Type", "application/json"));
        } else options.put("headers", new JSONObject().put("User-Agent", "Mozilla/5.0"));
        return options;
    }

    public static Page parse(String source, JSONObject body, int page) throws Exception {
        JSONArray songs;
        int total;
        switch (source) {
            case "wy": {
                if (body.optInt("code", -1) != 200) throw serviceError(source, body.optInt("code", -1));
                JSONObject result = body.optJSONObject("result");
                if (result == null) throw new Exception("网易云搜索响应缺少 result");
                total = result.optInt("songCount", 0); songs = result.optJSONArray("songs");
                break;
            }
            case "tx": {
                if (body.optInt("code", -1) != 0) throw serviceError(source, body.optInt("code", -1));
                JSONObject request = body.optJSONObject("req");
                if (request == null) request = body.optJSONObject("music.search.SearchCgiService");
                if (request == null || request.optInt("code", -1) != 0)
                    throw serviceError(source, request == null ? -1 : request.optInt("code", -1));
                JSONObject data = request.optJSONObject("data");
                JSONObject result = data == null ? null : data.optJSONObject("body");
                JSONObject song = result == null ? null : result.optJSONObject("song");
                JSONObject meta = data == null ? null : data.optJSONObject("meta");
                if (song == null || meta == null) throw new Exception("QQ音乐搜索响应格式已变化");
                songs = song.optJSONArray("list"); total = meta.optInt("sum", 0);
                break;
            }
            case "kg": {
                if (body.optInt("status", -1) != 1 || body.optInt("errcode", -1) != 0)
                    throw serviceError(source, body.optInt("errcode", -1));
                JSONObject data = body.optJSONObject("data");
                if (data == null) throw new Exception("酷狗搜索响应缺少 data");
                songs = data.optJSONArray("info"); total = data.optInt("total", 0);
                break;
            }
            case "kw": {
                if (!body.has("TOTAL")) throw new Exception("酷我搜索响应格式已变化");
                total = body.optInt("TOTAL", 0); songs = body.optJSONArray("abslist");
                if (total > 0 && body.optInt("SHOW", -1) == 0) throw new Exception("酷我搜索服务暂不可用");
                break;
            }
            default: throw new IllegalArgumentException("不支持的搜索平台");
        }
        if (songs == null) {
            if (total > 0) throw new Exception(name(source) + "没有返回歌曲列表");
            songs = new JSONArray();
        }
        LinkedHashMap<String, Track> tracks = new LinkedHashMap<>();
        for (int i = 0; i < songs.length(); i++) {
            JSONObject raw = songs.optJSONObject(i);
            if (raw == null) continue;
            Track track = normalize(source, raw);
            if (track != null) tracks.putIfAbsent(track.key(), track);
            if (source.equals("kg")) {
                JSONArray group = raw.optJSONArray("group");
                if (group != null) for (int j = 0; j < group.length(); j++) {
                    JSONObject child = group.optJSONObject(j);
                    if (child == null) continue;
                    Track variant = normalize(source, child);
                    if (variant != null) tracks.putIfAbsent(variant.key(), variant);
                }
            }
        }
        if (songs.length() > 0 && tracks.isEmpty()) throw new Exception(name(source) + "歌曲信息不完整，请稍后重试");
        return new Page(new ArrayList<>(tracks.values()), page, Math.max(0, total),
                songs.length() > 0 && (long) page * LIMIT < total);
    }
    private static Exception serviceError(String source, int code) {
        return new Exception(name(source) + "搜索服务暂不可用（" + code + "）");
    }
    private static JSONObject base(String source, Object id, String title, String artist, long seconds) throws Exception {
        return new JSONObject().put("source", source).put("songmid", id).put("name", title).put("singer", artist)
                .put("interval", duration(seconds)).put("_interval", seconds).put("types", new JSONArray())
                .put("_types", new JSONObject()).put("typeUrl", new JSONObject())
                .put("lrc", JSONObject.NULL).put("otherSource", JSONObject.NULL);
    }
    private static void quality(JSONObject info, String type, Object size, String hash) throws Exception {
        JSONObject detail = new JSONObject().put("size", size);
        if (!hash.isEmpty()) detail.put("hash", hash);
        info.getJSONObject("_types").put(type, detail);
        JSONObject entry = new JSONObject(detail.toString()).put("type", type);
        info.getJSONArray("types").put(entry);
    }
    private static void fileQuality(JSONObject info, JSONObject file, String type, String sizeKey, String hash) throws Exception {
        long bytes = file.optLong(sizeKey);
        if (bytes > 0) quality(info, type, size(bytes), hash);
    }
    private static Track normalize(String source, JSONObject raw) throws Exception {
        JSONObject info;
        switch (source) {
            case "wy": {
                if (!raw.has("id")) return null;
                JSONObject album = raw.optJSONObject("album");
                info = base(source, raw.get("id"), clean(raw.optString("name")), singers(raw.optJSONArray("artists")), raw.optLong("duration") / 1000);
                info.put("id", raw.get("id")).put("songId", raw.get("id")).put("albumName", album == null ? "" : clean(album.optString("name")))
                        .put("albumId", album == null ? 0 : album.optLong("id")).put("img", album == null ? "" : album.optString("picUrl"));
                quality(info, "128k", "", ""); quality(info, "320k", "", ""); quality(info, "flac", "", "");
                break;
            }
            case "tx": {
                if (raw.optString("mid").isEmpty()) return null;
                JSONObject album = raw.optJSONObject("album"), file = raw.optJSONObject("file");
                String albumMid = album == null ? "" : album.optString("mid");
                info = base(source, raw.getString("mid"), clean(raw.optString("title", raw.optString("name"))),
                        singers(raw.optJSONArray("singer")), raw.optLong("interval"));
                info.put("songId", raw.optLong("id")).put("albumId", albumMid).put("albumMid", albumMid)
                        .put("albumName", album == null ? "" : clean(album.optString("name")))
                        .put("strMediaMid", file == null ? "" : file.optString("media_mid"))
                        .put("img", albumMid.isEmpty() ? "" : "https://y.gtimg.cn/music/photo_new/T002R500x500M000" + albumMid + ".jpg");
                if (file != null) {
                    fileQuality(info, file, "128k", "size_128mp3", "");
                    fileQuality(info, file, "320k", "size_320mp3", "");
                    fileQuality(info, file, "flac", "size_flac", "");
                    fileQuality(info, file, "flac24bit", "size_hires", "");
                }
                break;
            }
            case "kg": {
                String hash = raw.optString("hash").toUpperCase(Locale.ROOT);
                if (hash.isEmpty()) return null;
                Object id = raw.opt("audio_id");
                if (id == null || JSONObject.NULL.equals(id) || String.valueOf(id).equals("0")) id = hash;
                info = base(source, id, clean(raw.optString("songname_original", raw.optString("songname"))),
                        clean(raw.optString("singername")).replace("、", " / "), raw.optLong("duration"));
                info.put("hash", hash).put("albumId", raw.optString("album_id")).put("albumAudioId", raw.opt("album_audio_id"))
                        .put("albumName", clean(raw.optString("album_name")));
                JSONObject trans = raw.optJSONObject("trans_param");
                String cover = trans == null ? "" : trans.optString("union_cover").replace("{size}", "400");
                info.put("img", cover.startsWith("http://") ? "https://" + cover.substring(7) : cover);
                fileQuality(info, raw, "128k", "filesize", hash);
                String hq = raw.optString("320hash").toUpperCase(Locale.ROOT);
                String sq = raw.optString("sqhash").toUpperCase(Locale.ROOT);
                String hires = raw.optString("reshash").toUpperCase(Locale.ROOT);
                if (!hq.isEmpty()) fileQuality(info, raw, "320k", "320filesize", hq);
                if (!sq.isEmpty()) fileQuality(info, raw, "flac", "sqfilesize", sq);
                if (!hires.isEmpty()) fileQuality(info, raw, "flac24bit", "resfilesize", hires);
                break;
            }
            case "kw": {
                String id = raw.optString("MUSICRID").replaceFirst("^MUSIC_", "");
                if (id.isEmpty()) return null;
                info = base(source, id, clean(raw.optString("SONGNAME", raw.optString("NAME"))),
                        clean(raw.optString("ARTIST")).replace("&", " / "), raw.optLong("DURATION"));
                info.put("albumId", raw.optString("ALBUMID")).put("albumName", clean(raw.optString("ALBUM")));
                String cover = raw.optString("web_albumpic_short");
                info.put("img", cover.isEmpty() ? "" : "https://img1.kuwo.cn/star/albumcover/" + cover);
                Matcher details = Pattern.compile("bitrate:(\\d+),format:([^,;]+),size:([^;]+)").matcher(raw.optString("N_MINFO", raw.optString("MINFO")));
                while (details.find()) {
                    String rate = details.group(1), type;
                    switch (rate) { case "128": type = "128k"; break; case "320": type = "320k"; break;
                        case "2000": type = "flac"; break; case "4000": type = "flac24bit"; break; default: continue; }
                    if (!info.getJSONObject("_types").has(type)) quality(info, type, details.group(3).toUpperCase(Locale.ROOT), "");
                }
                break;
            }
            default: return null;
        }
        if (info.optString("name").trim().isEmpty()) return null;
        return new Track(source, info);
    }
    static Track normalizeNetEase(JSONObject raw) throws Exception { return normalize("wy", raw); }
    private static String singers(JSONArray artists) {
        StringBuilder result = new StringBuilder();
        if (artists != null) for (int i = 0; i < artists.length(); i++) {
            JSONObject artist = artists.optJSONObject(i);
            if (artist == null || artist.optString("name").isEmpty()) continue;
            if (result.length() > 0) result.append(" / "); result.append(clean(artist.optString("name")));
        }
        return result.toString();
    }
    static String clean(String value) {
        return android.text.Html.fromHtml(value, android.text.Html.FROM_HTML_MODE_LEGACY).toString().trim();
    }
    private static String size(long bytes) { return String.format(Locale.ROOT, "%.2f MB", bytes / 1048576.0); }
    private static String duration(long seconds) { return String.format(Locale.ROOT, "%02d:%02d", Math.max(0, seconds) / 60, Math.max(0, seconds) % 60); }
    public String lyric(Track track) throws Exception {
        if (!track.source.equals("wy")) return "";
        HttpUrl url = HttpUrl.get("https://music.163.com/api/song/lyric").newBuilder()
                .addQueryParameter("id", track.info.optString("songmid")).addQueryParameter("lv", "-1").addQueryParameter("tv", "-1").build();
        JSONObject body = get(url.toString(), new JSONObject());
        JSONObject lyric = body.optJSONObject("lrc");
        return lyric == null ? "" : lyric.optString("lyric");
    }
}
