package dev.xyu.music;

import okhttp3.HttpUrl;
import okhttp3.Response;
import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONTokener;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Real NetEase catalog data used by the discovery screen. */
final class DiscoveryRepository {
    static final class Chart {
        final String id, name, description;
        Chart(String id, String name, String description) { this.id = id; this.name = name; this.description = description; }
    }
    static final class Album {
        final String id, name, artist, cover, date;
        Album(String id, String name, String artist, String cover, String date) {
            this.id = id; this.name = name; this.artist = artist; this.cover = cover; this.date = date;
        }
    }
    static final Chart[] CHARTS = {
            new Chart("3778678", "热歌榜", "大家都在听"),
            new Chart("19723756", "飙升榜", "近期热度上升"),
            new Chart("3779629", "新歌榜", "最近发行的新歌"),
            new Chart("2884035", "原创榜", "原创音乐精选")
    };

    List<Track> chartSongs(String id) throws Exception {
        HttpUrl page = HttpUrl.get("https://music.163.com/discover/toplist").newBuilder().addQueryParameter("id", id).build();
        try { return parseEmbeddedSongs(getText(page.toString())); }
        catch (Exception pageError) {
            HttpUrl fallback = HttpUrl.get("https://music.163.com/api/playlist/detail").newBuilder()
                    .addQueryParameter("id", id).addQueryParameter("n", "100").build();
            return parseTracks(get(fallback.toString()));
        }
    }

    List<Album> newAlbums() throws Exception {
        HttpUrl url = HttpUrl.get("https://music.163.com/api/discovery/newAlbum").newBuilder()
                .addQueryParameter("area", "ALL").addQueryParameter("limit", "30")
                .addQueryParameter("offset", "0").build();
        return parseAlbums(get(url.toString()));
    }

    List<Track> albumSongs(String id) throws Exception {
        HttpUrl url = HttpUrl.get("https://music.163.com/album").newBuilder().addQueryParameter("id", id).build();
        try { return parseEmbeddedSongs(getText(url.toString())); }
        catch (Exception pageError) {
            HttpUrl fallback = HttpUrl.get("https://music.163.com/api/album").newBuilder().addQueryParameter("id", id).build();
            return parseTracks(get(fallback.toString()));
        }
    }

    private String getText(String url) throws Exception {
        JSONObject options = new JSONObject().put("headers", new JSONObject().put("Referer", "https://music.163.com/"));
        try (Response response = HttpTools.call(url, options).execute()) {
            if (!response.isSuccessful()) throw new Exception("音乐目录返回 HTTP " + response.code());
            return HttpTools.read(response.body(), 4 * 1024 * 1024);
        }
    }

    private JSONObject get(String url) throws Exception {
        JSONObject options = new JSONObject().put("headers", new JSONObject().put("Referer", "https://music.163.com/"));
        try (Response response = HttpTools.call(url, options).execute()) {
            if (!response.isSuccessful()) throw new Exception("音乐目录返回 HTTP " + response.code());
            JSONObject body = new JSONObject(HttpTools.read(response.body(), 4 * 1024 * 1024));
            if (body.optInt("code", 200) != 200) throw new Exception("音乐目录暂不可用（" + body.optInt("code") + "）");
            return body;
        }
    }

    static List<Track> parseTracks(JSONObject body) throws Exception {
        JSONObject playlist = body.optJSONObject("playlist");
        JSONObject album = body.optJSONObject("album");
        JSONObject result = body.optJSONObject("result");
        if (playlist == null && result != null) playlist = result.optJSONObject("playlist");
        if (album == null && result != null) album = result.optJSONObject("album");
        JSONArray songs = playlist == null ? null : playlist.optJSONArray("tracks");
        if (songs == null && album != null) songs = album.optJSONArray("songs");
        if (songs == null) songs = body.optJSONArray("songs");
        if (songs == null) throw new Exception("音乐目录没有返回歌曲列表");
        List<Track> tracks = new ArrayList<>();
        for (int i = 0; i < songs.length(); i++) {
            JSONObject raw = songs.optJSONObject(i);
            if (raw == null) continue;
            JSONObject normalized = new JSONObject(raw.toString());
            if (!normalized.has("artists") && normalized.optJSONArray("ar") != null) normalized.put("artists", normalized.optJSONArray("ar"));
            if (!normalized.has("album") && normalized.optJSONObject("al") != null) normalized.put("album", normalized.optJSONObject("al"));
            if (!normalized.has("duration")) normalized.put("duration", normalized.optLong("dt"));
            Track track = SearchRepository.normalizeNetEase(normalized);
            if (track != null) tracks.add(track);
        }
        return tracks;
    }

    static List<Track> parseEmbeddedSongs(String html) throws Exception {
        Matcher matcher = Pattern.compile("(?s)<textarea[^>]*id=\"song-list-pre-data\"[^>]*>(.*?)</textarea>").matcher(html);
        if (!matcher.find()) throw new Exception("音乐页面没有返回歌曲详情");
        String json = SearchRepository.clean(matcher.group(1));
        Object value = new JSONTokener(json).nextValue();
        if (!(value instanceof JSONArray)) throw new Exception("音乐页面歌曲信息格式已变化");
        return parseTracks(new JSONObject().put("songs", value));
    }

    static List<Album> parseAlbums(JSONObject body) throws Exception {
        JSONArray rawAlbums = body.optJSONArray("albums");
        JSONObject data = body.optJSONObject("data"), result = body.optJSONObject("result");
        if (rawAlbums == null && data != null) rawAlbums = data.optJSONArray("albums");
        if (rawAlbums == null && result != null) rawAlbums = result.optJSONArray("albums");
        if (rawAlbums == null) throw new Exception("音乐目录没有返回专辑列表");
        List<Album> albums = new ArrayList<>();
        for (int i = 0; i < rawAlbums.length(); i++) {
            JSONObject raw = rawAlbums.optJSONObject(i);
            if (raw == null || raw.opt("id") == null) continue;
            JSONObject artist = raw.optJSONObject("artist");
            JSONArray artists = raw.optJSONArray("artists");
            StringBuilder names = new StringBuilder();
            if (artists != null) for (int j = 0; j < artists.length(); j++) {
                JSONObject value = artists.optJSONObject(j);
                if (value != null && !value.optString("name").isEmpty()) {
                    if (names.length() > 0) names.append(" / "); names.append(SearchRepository.clean(value.optString("name")));
                }
            }
            if (names.length() == 0 && artist != null) names.append(SearchRepository.clean(artist.optString("name")));
            String cover = raw.optString("picUrl", raw.optString("blurPicUrl", raw.optString("coverImgUrl")));
            String date = raw.optString("publishTime", raw.optString("publishTimeStr"));
            try {
                long timestamp = Long.parseLong(date);
                if (timestamp > 0) date = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT).format(new java.util.Date(timestamp));
            } catch (Exception ignored) { }
            albums.add(new Album(String.valueOf(raw.opt("id")), SearchRepository.clean(raw.optString("name")),
                    names.toString(), cover, date));
        }
        return albums;
    }
}
