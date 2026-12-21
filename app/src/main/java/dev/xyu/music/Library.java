package dev.xyu.music;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class Library {
    private final SharedPreferences prefs;
    public Library(Context context) { prefs = context.getSharedPreferences("library", Context.MODE_PRIVATE); }

    public List<Track> tracks(String name) {
        List<Track> result = new ArrayList<>();
        try {
            JSONArray array = new JSONArray(prefs.getString(name, "[]"));
            for (int i = 0; i < array.length(); i++) result.add(Track.from(array.getJSONObject(i)));
        } catch (Exception ignored) { }
        return result;
    }

    public void saveTracks(String name, List<Track> tracks) {
        JSONArray array = new JSONArray();
        for (Track track : tracks) array.put(track.json());
        prefs.edit().putString(name, array.toString()).apply();
    }

    public boolean favorite(Track track) {
        for (Track value : tracks("favorites")) if (value.key().equals(track.key())) return true;
        return false;
    }

    public void toggleFavorite(Track track) {
        List<Track> values = tracks("favorites");
        boolean removed = values.removeIf(value -> value.key().equals(track.key()));
        if (!removed) values.add(track);
        saveTracks("favorites", values);
    }

    public JSONArray sources() {
        try { return new JSONArray(prefs.getString("sources", "[]")); }
        catch (Exception e) { return new JSONArray(); }
    }

    public JSONObject importSource(String script) throws Exception {
        JSONObject source = sourceInfo(script);
        JSONArray values = sources(); values.put(source);
        prefs.edit().putString("sources", values.toString()).apply(); return source;
    }
    static JSONObject sourceInfo(String script) throws Exception {
        if (script.length() > 2 * 1024 * 1024) throw new Exception("音源脚本超过 2 MB");
        Matcher header = Pattern.compile("^\\s*/\\*([\\s\\S]*?)\\*/").matcher(script.replace("\ufeff", ""));
        if (!header.find()) throw new Exception("缺少洛雪音源头部注释");
        JSONObject source = new JSONObject();
        for (String field : new String[]{"name", "description", "version", "author", "homepage"}) {
            Matcher match = Pattern.compile("(?m)^\\s*\\*?\\s*@" + field + "\\s+([^\\r\\n]+)").matcher(header.group(1));
            source.put(field, match.find() ? match.group(1).trim() : "");
        }
        if (source.optString("name").isEmpty()) throw new Exception("音源没有 @name");
        source.put("id", UUID.randomUUID().toString());
        source.put("rawScript", script);
        return source;
    }

    public void removeSource(String id) {
        JSONArray values = new JSONArray();
        JSONArray all = sources();
        for (int i = 0; i < all.length(); i++) {
            JSONObject source = all.optJSONObject(i);
            if (source != null && !source.optString("id").equals(id)) values.put(source);
        }
        SharedPreferences.Editor edit = prefs.edit().putString("sources", values.toString());
        if (activeId().equals(id)) edit.remove("active");
        edit.apply();
    }

    public String activeId() { return prefs.getString("active", ""); }
    public void setActive(String id) { prefs.edit().putString("active", id).apply(); }
    public JSONObject activeSource() {
        JSONArray values = sources();
        for (int i = 0; i < values.length(); i++) {
            JSONObject value = values.optJSONObject(i);
            if (value != null && value.optString("id").equals(activeId())) return value;
        }
        return null;
    }
    public String quality() { return prefs.getString("quality", "128k"); }
    public void quality(String quality) { prefs.edit().putString("quality", quality).apply(); }

    public String searchSource() {
        String source = prefs.getString("searchSource", "wy");
        return SearchRepository.validSource(source) ? source : "wy";
    }
    public void searchSource(String source) {
        if (SearchRepository.validSource(source)) prefs.edit().putString("searchSource", source).apply();
    }
    public List<String> history() {
        List<String> values = new ArrayList<>();
        try {
            JSONArray items = new JSONArray(prefs.getString("searchHistory", "[]"));
            for (int i = 0; i < items.length(); i++) if (!items.optString(i).isEmpty()) values.add(items.optString(i));
        } catch (Exception ignored) { }
        return values;
    }
    public void rememberSearch(String query) {
        query = query.trim(); if (query.isEmpty()) return;
        List<String> values = history(); values.remove(query); values.add(0, query);
        if (values.size() > 12) values = values.subList(0, 12);
        prefs.edit().putString("searchHistory", new JSONArray(values).toString()).apply();
    }
    public void clearHistory() { prefs.edit().remove("searchHistory").apply(); }

    public String playMode() { String mode = prefs.getString("playMode", "sequence"); return PlayOrder.valid(mode) ? mode : "sequence"; }
    public void playMode(String mode) { if (PlayOrder.valid(mode)) prefs.edit().putString("playMode", mode).apply(); }
    public JSONArray playlists() {
        try { return new JSONArray(prefs.getString("playlists", "[]")); } catch (Exception e) { return new JSONArray(); }
    }
    public JSONObject playlist(String id) {
        JSONArray values = playlists();
        for (int i = 0; i < values.length(); i++) { JSONObject value = values.optJSONObject(i); if (value != null && value.optString("id").equals(id)) return value; }
        return null;
    }
    private void savePlaylists(JSONArray lists) { prefs.edit().putString("playlists", lists.toString()).apply(); }
    public String createPlaylist(String name) throws Exception {
        name = listName(name); JSONArray lists = playlists();
        if (lists.length() >= 100) throw new Exception("最多创建 100 个歌单");
        for (int i = 0; i < lists.length(); i++) if (lists.getJSONObject(i).optString("name").equals(name)) throw new Exception("歌单名称已存在");
        String id = UUID.randomUUID().toString(); lists.put(new JSONObject().put("id", id).put("name", name).put("tracks", new JSONArray()));
        savePlaylists(lists); return id;
    }
    private String listName(String name) throws Exception { name = name.trim(); if (name.isEmpty() || name.length() > 60) throw new Exception("歌单名称需为 1–60 字"); return name; }
    public void renamePlaylist(String id, String name) throws Exception {
        name = listName(name); JSONArray lists = playlists();
        for (int i = 0; i < lists.length(); i++) { JSONObject value = lists.getJSONObject(i); if (!value.optString("id").equals(id) && value.optString("name").equals(name)) throw new Exception("歌单名称已存在"); }
        for (int i = 0; i < lists.length(); i++) if (lists.getJSONObject(i).optString("id").equals(id)) lists.getJSONObject(i).put("name", name);
        savePlaylists(lists);
    }
    public void deletePlaylist(String id) {
        JSONArray lists = playlists(), kept = new JSONArray();
        for (int i = 0; i < lists.length(); i++) { JSONObject value = lists.optJSONObject(i); if (value != null && !value.optString("id").equals(id)) kept.put(value); }
        savePlaylists(kept);
    }
    public List<Track> playlistTracks(String id) {
        List<Track> songs = new ArrayList<>(); JSONObject list = playlist(id); JSONArray values = list == null ? null : list.optJSONArray("tracks");
        if (values != null) for (int i = 0; i < values.length(); i++) { JSONObject value = values.optJSONObject(i); if (value != null) songs.add(Track.from(value)); } return songs;
    }
    public boolean addToPlaylist(String id, Track track) throws Exception {
        JSONArray lists = playlists();
        for (int i = 0; i < lists.length(); i++) {
            JSONObject list = lists.getJSONObject(i); if (!list.optString("id").equals(id)) continue;
            JSONArray songs = list.getJSONArray("tracks");
            for (int j = 0; j < songs.length(); j++) if (Track.from(songs.getJSONObject(j)).key().equals(track.key())) return false;
            songs.put(track.json()); savePlaylists(lists); return true;
        }
        throw new Exception("歌单已删除");
    }
    public void removeFromPlaylist(String id, String key) throws Exception {
        JSONArray lists = playlists();
        for (int i = 0; i < lists.length(); i++) {
            JSONObject list = lists.getJSONObject(i); if (!list.optString("id").equals(id)) continue;
            JSONArray songs = list.getJSONArray("tracks"), kept = new JSONArray();
            for (int j = 0; j < songs.length(); j++) if (!Track.from(songs.getJSONObject(j)).key().equals(key)) kept.put(songs.getJSONObject(j));
            list.put("tracks", kept);
        }
        savePlaylists(lists);
    }
    private JSONArray trackArray(String name) { JSONArray values = new JSONArray(); for (Track track : tracks(name)) values.put(track.json()); return values; }
    public String exportBackup(boolean includeSources) throws Exception {
        JSONObject data = new JSONObject().put("format", "xyu-music-backup").put("version", 1).put("createdAt", System.currentTimeMillis())
                .put("favorites", trackArray("favorites")).put("queue", trackArray("queue")).put("playlists", playlists()).put("playMode", playMode());
        if (includeSources) data.put("sources", sources());
        String text = data.toString(2); BackupData.parse(text); return text;
    }
    private JSONArray mergeSongs(JSONArray original, JSONArray incoming) throws Exception {
        java.util.LinkedHashMap<String, JSONObject> songs = new java.util.LinkedHashMap<>();
        for (JSONArray array : new JSONArray[]{original, incoming}) for (int i = 0; i < array.length(); i++) {
            JSONObject value = array.getJSONObject(i); songs.putIfAbsent(Track.from(value).key(), value);
        }
        JSONArray result = new JSONArray(); for (JSONObject value : songs.values()) result.put(value); return result;
    }
    public void restoreBackup(BackupData data, boolean includeSources) throws Exception {
        JSONArray lists = playlists();
        for (int i = 0; i < data.playlists.length(); i++) {
            JSONObject incoming = data.playlists.getJSONObject(i), target = null;
            for (int j = 0; j < lists.length(); j++) if (lists.getJSONObject(j).optString("name").equals(incoming.optString("name"))) { target = lists.getJSONObject(j); break; }
            if (target == null) lists.put(new JSONObject(incoming.toString()));
            else target.put("tracks", mergeSongs(target.getJSONArray("tracks"), incoming.getJSONArray("tracks")));
        }
        JSONArray scripts = sources(); java.util.Set<String> existing = new java.util.HashSet<>();
        for (int i = 0; i < scripts.length(); i++) existing.add(scripts.getJSONObject(i).optString("rawScript"));
        if (includeSources) for (int i = 0; i < data.sources.length(); i++) {
            JSONObject value = data.sources.getJSONObject(i); if (existing.add(value.optString("rawScript"))) scripts.put(value);
        }
        JSONArray favorites = mergeSongs(trackArray("favorites"), data.favorites), queue = mergeSongs(trackArray("queue"), data.queue);
        // Validate the entire merged payload before one atomic preference commit.
        BackupData.parse(new JSONObject().put("format", "xyu-music-backup").put("version", 1).put("favorites", favorites)
                .put("queue", queue).put("playlists", lists).put("sources", scripts).put("playMode", data.mode).toString());
        if (!prefs.edit().putString("favorites", favorites.toString()).putString("queue", queue.toString()).putString("playlists", lists.toString())
                .putString("sources", scripts.toString()).putString("playMode", data.mode).commit()) throw new Exception("保存恢复数据失败");
    }
}
