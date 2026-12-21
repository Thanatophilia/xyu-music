package dev.xyu.music;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class SearchState {
    public final List<Track> tracks = new ArrayList<>();
    public String source = "wy", query = "", error = "";
    public int page, total;
    public boolean loading, hasMore;
    private long generation;
    private int requestedPage;
    public long begin(String source, String query, int page) {
        if (page < 1 || (page > 1 && (page != this.page + 1 || !this.source.equals(source) || !this.query.equals(query))))
            throw new IllegalArgumentException("无效搜索分页");
        generation++; loading = true; error = ""; requestedPage = page;
        if (page == 1) { this.source = source; this.query = query; this.page = 0; total = 0; hasMore = false; tracks.clear(); }
        return generation;
    }
    public boolean complete(long token, SearchRepository.Page result) {
        if (token != generation || !loading || result.page != requestedPage) return false;
        Set<String> ids = new HashSet<>();
        for (Track track : tracks) ids.add(track.key());
        for (Track track : result.tracks) if (ids.add(track.key())) tracks.add(track);
        loading = false; page = result.page; total = result.total; hasMore = result.hasMore; return true;
    }
    public boolean fail(long token, String message) {
        if (token != generation || !loading) return false;
        loading = false; error = message; return true;
    }
    public void cancel() { generation++; loading = false; }
    public void reset() { cancel(); tracks.clear(); query = ""; error = ""; page = 0; total = 0; hasMore = false; }
}
