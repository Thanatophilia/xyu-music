package dev.xyu.music;

import org.json.JSONArray;
import org.json.JSONObject;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.UUID;

public final class BackupData {
    public static final int MAX_BYTES = 8 * 1024 * 1024;
    public final JSONArray favorites, queue, playlists, sources;
    public final String mode;
    private BackupData(JSONArray favorites, JSONArray queue, JSONArray playlists, JSONArray sources, String mode) {
        this.favorites = favorites; this.queue = queue; this.playlists = playlists; this.sources = sources; this.mode = mode;
    }
    public static BackupData parse(String text) throws Exception {
        if (text.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) throw new Exception("备份文件超过 8 MB");
        JSONObject root = new JSONObject(text);
        if (!"xyu-music-backup".equals(root.optString("format")) || root.optInt("version") != 1) throw new Exception("不支持的备份格式或版本");
        String mode = root.optString("playMode", "sequence");
        if (!PlayOrder.valid(mode)) throw new Exception("备份的播放模式无效");
        JSONArray favorites = tracks(root.getJSONArray("favorites")), queue = tracks(root.getJSONArray("queue"));
        JSONArray rawLists = root.getJSONArray("playlists"), playlists = new JSONArray();
        if (rawLists.length() > 100) throw new Exception("备份歌单数量超过 100");
        int total = favorites.length() + queue.length();
        if (total > 10000) throw new Exception("备份歌曲条目超过 10000");
        for (int i = 0; i < rawLists.length(); i++) {
            JSONObject raw = rawLists.getJSONObject(i); String name = raw.getString("name").trim();
            if (name.isEmpty() || name.length() > 60) throw new Exception("歌单名称无效");
            JSONArray songs = tracks(raw.getJSONArray("tracks")); total += songs.length();
            if (total > 10000) throw new Exception("备份歌曲条目超过 10000");
            playlists.put(new JSONObject().put("id", UUID.randomUUID().toString()).put("name", name).put("tracks", songs));
        }
        JSONArray scripts = root.optJSONArray("sources"), sources = new JSONArray();
        if (root.has("sources") && scripts == null) throw new Exception("备份音源格式无效");
        if (scripts != null) {
            if (scripts.length() > 100) throw new Exception("备份音源数量超过 100");
            for (int i = 0; i < scripts.length(); i++) sources.put(Library.sourceInfo(scripts.getJSONObject(i).getString("rawScript")));
        }
        return new BackupData(favorites, queue, playlists, sources, mode);
    }
    public static JSONArray tracks(JSONArray input) throws Exception {
        if (input.length() > 10000) throw new Exception("歌曲条目超过 10000");
        LinkedHashMap<String, JSONObject> songs = new LinkedHashMap<>();
        for (int i = 0; i < input.length(); i++) {
            JSONObject value = input.getJSONObject(i); String source = value.getString("source");
            JSONObject info = value.getJSONObject("info");
            String id = info.optString("songmid", info.optString("id")), name = info.optString("name");
            if (!source.matches("[a-zA-Z0-9_-]{1,32}") || id.isEmpty() || id.length() > 512 || name.trim().isEmpty()
                    || name.length() > 512 || info.toString().length() > 65536) throw new Exception("备份包含无效歌曲信息");
            Track track = new Track(source, new JSONObject(info.toString())); songs.putIfAbsent(track.key(), track.json());
        }
        JSONArray values = new JSONArray(); for (JSONObject value : songs.values()) values.put(value); return values;
    }
    public String summary() { return "收藏 " + favorites.length() + " 首，队列 " + queue.length() + " 首，歌单 " + playlists.length() + " 个，音源脚本 " + sources.length() + " 个"; }
}
