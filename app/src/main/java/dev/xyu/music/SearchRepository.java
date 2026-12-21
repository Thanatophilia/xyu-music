package dev.xyu.music;

import org.json.JSONArray;
import org.json.JSONObject;
import okhttp3.Response;
import java.util.ArrayList;
import java.util.List;

public final class SearchRepository {
    public List<Track> search(String query) throws Exception {
        JSONObject form = new JSONObject().put("s", query).put("type", 1).put("limit", 30).put("offset", 0);
        JSONObject options = new JSONObject().put("method", "POST").put("form", form)
                .put("headers", new JSONObject().put("Referer", "https://music.163.com/"));
        try (Response response = HttpTools.call("https://music.163.com/api/search/get/web", options).execute()) {
            if (!response.isSuccessful()) throw new Exception("搜索服务返回 HTTP " + response.code());
            JSONObject result = new JSONObject(HttpTools.read(response.body(), 2 * 1024 * 1024));
            if (result.optInt("code") != 200) throw new Exception("搜索服务暂不可用（" + result.optInt("code") + "）");
            JSONObject data = result.optJSONObject("result");
            JSONArray songs = data == null ? null : data.optJSONArray("songs");
            List<Track> tracks = new ArrayList<>();
            if (songs == null) return tracks;
            for (int i = 0; i < songs.length(); i++) {
                JSONObject song = songs.getJSONObject(i);
                JSONArray artists = song.optJSONArray("artists");
                StringBuilder singer = new StringBuilder();
                if (artists != null) for (int j = 0; j < artists.length(); j++) {
                    if (j > 0) singer.append(" / "); singer.append(artists.getJSONObject(j).optString("name"));
                }
                JSONObject album = song.optJSONObject("album");
                JSONObject info = new JSONObject().put("name", song.optString("name"))
                        .put("singer", singer.toString()).put("songmid", song.getLong("id"))
                        .put("id", song.getLong("id")).put("source", "wy")
                        .put("interval", duration(song.optLong("duration")))
                        .put("albumName", album == null ? "" : album.optString("name"))
                        .put("albumId", album == null ? 0 : album.optLong("id"))
                        .put("img", album == null ? "" : album.optString("picUrl"));
                tracks.add(new Track("wy", info));
            }
            return tracks;
        }
    }
    public String lyric(Track track) throws Exception {
        if (!track.source.equals("wy")) return "";
        okhttp3.HttpUrl url = okhttp3.HttpUrl.get("https://music.163.com/api/song/lyric").newBuilder()
                .addQueryParameter("id", track.info.optString("songmid"))
                .addQueryParameter("lv", "-1").addQueryParameter("tv", "-1").build();
        try (Response response = HttpTools.call(url.toString(), new JSONObject()).execute()) {
            if (!response.isSuccessful()) throw new Exception("歌词服务返回 HTTP " + response.code());
            JSONObject body = new JSONObject(HttpTools.read(response.body(), 1024 * 1024));
            JSONObject lyric = body.optJSONObject("lrc");
            return lyric == null ? "" : lyric.optString("lyric");
        }
    }
    private String duration(long millis) {
        long seconds = millis / 1000;
        return String.format(java.util.Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60);
    }
}
