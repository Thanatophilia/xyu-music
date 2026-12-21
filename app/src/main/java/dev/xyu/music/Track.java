package dev.xyu.music;

import org.json.JSONObject;

public final class Track {
    public final String source;
    public final JSONObject info;

    public Track(String source, JSONObject info) {
        this.source = source;
        this.info = info;
    }

    public String title() { return info.optString("name", "未命名歌曲"); }
    public String artist() { return info.optString("singer", "未知歌手"); }
    public String key() {
        String id = info.optString("songmid", info.optString("id"));
        return source + ":" + id + (source.equals("kg") && !info.optString("hash").isEmpty()
                ? ":" + info.optString("hash").toUpperCase(java.util.Locale.ROOT) : "");
    }

    public JSONObject json() {
        try { return new JSONObject().put("source", source).put("info", info); }
        catch (Exception e) { throw new IllegalStateException(e); }
    }

    public static Track from(JSONObject json) {
        return new Track(json.optString("source", "wy"), json.optJSONObject("info") == null
                ? new JSONObject() : json.optJSONObject("info"));
    }
}
