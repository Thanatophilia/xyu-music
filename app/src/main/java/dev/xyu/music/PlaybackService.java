package dev.xyu.music;

import android.app.PendingIntent;
import android.content.Intent;
import android.os.Binder;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import androidx.media3.common.AudioAttributes;
import androidx.media3.common.C;
import androidx.media3.common.ForwardingPlayer;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MediaMetadata;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.session.MediaSession;
import androidx.media3.session.MediaSessionService;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@androidx.annotation.OptIn(markerClass = androidx.media3.common.util.UnstableApi.class)
public final class PlaybackService extends MediaSessionService {
    public interface Observer { void changed(); }
    public final class LocalBinder extends Binder { public PlaybackService service() { return PlaybackService.this; } }
    private final LocalBinder binder = new LocalBinder();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    public final List<Track> queue = new ArrayList<>();
    private final List<Observer> observers = new ArrayList<>();
    public Library library;
    public SourceRuntime runtime;
    public ExoPlayer player;
    public Track current;
    public String message = "导入音源，开始聆听";
    public String coverUrl = "";
    public String lyricStatus = "";
    public String lyric = "";
    public List<Lyrics.Line> lyricLines = new ArrayList<>();
    private MediaSession session;
    private long resolution;
    private boolean resolving;
    private final PlayOrder order = new PlayOrder();

    @Override public void onCreate() {
        super.onCreate();
        library = new Library(this);
        queue.addAll(library.tracks("queue"));
        player = new ExoPlayer.Builder(this).build();
        player.setAudioAttributes(new AudioAttributes.Builder().setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), true);
        player.setHandleAudioBecomingNoisy(true);
        player.setWakeMode(C.WAKE_MODE_LOCAL);
        player.addListener(new Player.Listener() {
            @Override public void onPlaybackStateChanged(int state) {
                if (state == Player.STATE_ENDED && !resolving) advance(1, true);
                changed();
            }
            @Override public void onIsPlayingChanged(boolean playing) {
                if (!resolving && player.getPlayerError() == null && player.getPlaybackState() != Player.STATE_ENDED)
                    message = playing ? "正在播放" : "已暂停";
                changed();
            }
            @Override public void onPlaybackSuppressionReasonChanged(int reason) {
                if (reason != Player.PLAYBACK_SUPPRESSION_REASON_NONE) message = "播放暂时中断"; changed();
            }
            @Override public void onPlayerError(PlaybackException error) { message = "播放失败：" + error.getErrorCodeName(); changed(); }
        });
        ForwardingPlayer controls = new ForwardingPlayer(player) {
            @Override public Player.Commands getAvailableCommands() {
                return super.getAvailableCommands().buildUpon().add(Player.COMMAND_SEEK_TO_NEXT)
                        .add(Player.COMMAND_SEEK_TO_PREVIOUS).add(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                        .add(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM).build();
            }
            @Override public boolean isCommandAvailable(int command) { return getAvailableCommands().contains(command); }
            @Override public void seekToNext() { next(1); }
            @Override public void seekToNextMediaItem() { next(1); }
            @Override public void seekToPrevious() { next(-1); }
            @Override public void seekToPreviousMediaItem() { next(-1); }
        };
        PendingIntent activity = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        session = new MediaSession.Builder(this, controls).setSessionActivity(activity).build();
        runtime = new SourceRuntime(this, this::changed);
        runtime.load(library.activeSource());
    }
    @Override public MediaSession onGetSession(MediaSession.ControllerInfo controllerInfo) { return session; }
    @Override public IBinder onBind(Intent intent) {
        if ("dev.xyu.music.BIND".equals(intent.getAction())) return binder;
        return super.onBind(intent);
    }
    public void observe(Observer observer) { if (!observers.contains(observer)) observers.add(observer); }
    public void unobserve(Observer observer) { observers.remove(observer); }
    public void changed() { for (Observer observer : new ArrayList<>(observers)) observer.changed(); }
    public boolean resolving() { return resolving; }
    public void activate(JSONObject source) {
        resolution++; resolving = false;
        library.setActive(source == null ? "" : source.optString("id"));
        runtime.load(source); changed();
    }
    public void enqueue(Track track) {
        for (Track value : queue) if (value.key().equals(track.key())) return;
        queue.add(track); library.saveTracks("queue", queue); changed();
    }
    public void remove(int index) {
        if (index < 0 || index >= queue.size()) return;
        queue.remove(index); library.saveTracks("queue", queue); changed();
    }
    public void play(Track track) {
        if (!runtime.supports(track.source, "musicUrl")) {
            message = runtime.ready ? "当前音源不支持该歌曲平台，请更换音源" : "请先在音源页面启用一个可用音源";
            changed(); return;
        }
        enqueue(track);
        order.selected(track.key());
        startService(new Intent(this, PlaybackService.class));
        long request = ++resolution;
        resolving = true; current = track; coverUrl = track.info.optString("img"); lyric = ""; lyricLines.clear(); lyricStatus = "正在获取歌词…";
        player.stop(); player.clearMediaItems();
        message = "正在解析：" + track.title(); changed();
        try {
            String quality = library.quality();
            JSONObject capability = runtime.capabilities.optJSONObject(track.source);
            JSONArray qualities = capability == null ? null : capability.optJSONArray("qualitys");
            boolean found = false;
            if (qualities != null) for (int i = 0; i < qualities.length(); i++) if (qualities.optString(i).equals(quality)) found = true;
            if (!found && qualities != null && qualities.length() > 0) quality = qualities.optString(0);
            JSONObject info = new JSONObject().put("musicInfo", track.info)
                    .put("type", track.source.equals("local") ? JSONObject.NULL : quality);
            runtime.request(track.source, "musicUrl", info, (value, error) -> {
                if (request != resolution) return;
                resolving = false;
                if (error != null) { message = "解析失败：" + error; changed(); return; }
                String url = value instanceof JSONObject ? ((JSONObject) value).optString("url") : String.valueOf(value);
                okhttp3.HttpUrl parsed = okhttp3.HttpUrl.parse(url);
                if (parsed == null) { message = "音源未返回有效的 HTTP 播放地址"; changed(); return; }
                MediaMetadata.Builder meta = new MediaMetadata.Builder().setTitle(track.title()).setArtist(track.artist());
                if (okhttp3.HttpUrl.parse(coverUrl) != null) meta.setArtworkUri(android.net.Uri.parse(coverUrl));
                MediaMetadata metadata = meta.build();
                player.setMediaItem(new MediaItem.Builder().setMediaId(track.key()).setUri(url).setMediaMetadata(metadata).build());
                player.prepare(); player.play();
                message = "正在播放"; changed();
                loadLyric(track, request);
                loadCover(track, request);
            });
        } catch (Exception e) { resolving = false; message = "解析失败：" + e.getMessage(); changed(); }
    }
    public void toggle() {
        if (resolving) { resolution++; resolving = false; message = "已取消解析"; changed(); return; }
        if (player.getPlayerError() != null && current != null) { play(current); return; }
        if (player.getPlaybackState() == Player.STATE_ENDED) player.seekTo(0);
        if (player.getMediaItemCount() == 0) { if (current != null) play(current); else if (!queue.isEmpty()) play(queue.get(0)); }
        else if (player.isPlaying()) player.pause(); else player.play();
    }
    public void next(int direction) { advance(direction, false); }
    private void advance(int direction, boolean automatic) {
        List<String> keys = new ArrayList<>(); for (Track track : queue) keys.add(track.key());
        String next = order.next(keys, current == null ? null : current.key(), direction, automatic, library.playMode());
        if (next == null) { player.pause(); message = "播放队列已结束"; changed(); return; }
        if (current != null && next.equals(current.key()) && player.getMediaItemCount() > 0) {
            player.seekTo(0); player.play(); message = "正在播放"; changed(); return;
        }
        for (Track track : queue) if (track.key().equals(next)) { play(track); return; }
    }
    public void setMode(String mode) { library.playMode(mode); order.reset(); if (current != null) order.selected(current.key()); changed(); }
    public void reloadLibrary() { queue.clear(); queue.addAll(library.tracks("queue")); order.reset(); changed(); }
    public void replaceQueue(List<Track> tracks) {
        queue.clear(); order.reset();
        java.util.Set<String> keys = new java.util.HashSet<>();
        for (Track track : tracks) if (keys.add(track.key())) queue.add(track);
        library.saveTracks("queue", queue);
        if (!queue.isEmpty()) play(queue.get(0)); else changed();
    }
    private void loadCover(Track track, long request) {
        if (!coverUrl.isEmpty() || !runtime.supports(track.source, "pic")) return;
        try {
            runtime.request(track.source, "pic", new JSONObject().put("musicInfo", track.info), (value, error) -> {
                if (request != resolution || error != null) return;
                String url = value instanceof JSONObject ? ((JSONObject) value).optString("url") : String.valueOf(value);
                if (okhttp3.HttpUrl.parse(url) != null) { coverUrl = url; changed(); }
            });
        } catch (Exception ignored) { }
    }
    private void loadLyric(Track track, long request) {
        if (runtime.supports(track.source, "lyric")) {
            try {
                runtime.request(track.source, "lyric", new JSONObject().put("musicInfo", track.info), (value, error) -> {
                    if (request != resolution) return;
                    String text = value instanceof JSONObject ? ((JSONObject) value).optString("lyric", ((JSONObject) value).optString("lryic")) : "";
                    if (error == null && !text.isEmpty()) setLyric(text, ""); else fallbackLyric(track, request);
                });
            } catch (Exception e) { fallbackLyric(track, request); }
        } else fallbackLyric(track, request);
    }
    private void fallbackLyric(Track track, long request) {
        worker.execute(() -> {
            try {
                String text = new SearchRepository().lyric(track);
                main.post(() -> { if (request == resolution) setLyric(text, text.isEmpty() ? "暂无歌词" : ""); });
            } catch (Exception e) { main.post(() -> { if (request == resolution) setLyric("", "歌词获取失败：" + e.getMessage()); }); }
        });
    }
    private void setLyric(String text, String status) { lyric = text; lyricLines = Lyrics.parse(text); lyricStatus = status; changed(); }
    @Override public void onTaskRemoved(Intent intent) {
        if (!player.getPlayWhenReady() && !resolving) stopSelf();
    }
    @Override public void onDestroy() {
        resolution++;
        if (runtime != null) runtime.close();
        worker.shutdownNow();
        if (session != null) session.release();
        if (player != null) player.release();
        observers.clear(); super.onDestroy();
    }
}
