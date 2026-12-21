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
        JSONArray values = sources();
        values.put(source);
        prefs.edit().putString("sources", values.toString()).apply();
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
}
