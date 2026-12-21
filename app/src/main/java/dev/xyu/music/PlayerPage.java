package dev.xyu.music;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

@androidx.annotation.OptIn(markerClass = androidx.media3.common.util.UnstableApi.class)
public final class PlayerPage extends LinearLayout {
    private static final int GREEN = Color.rgb(36,120,103), INK = Color.rgb(29,42,43), MUTED = Color.rgb(110,125,123);
    private final PlaybackService service;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final CoverLoader loader = new CoverLoader();
    private final TextView title, artist, status, position, placeholder;
    private final Button toggle, favorite, mode;
    private final ImageView cover;
    private final SeekBar seek;
    private final ScrollView lyricScroll;
    private final LinearLayout lyrics;
    private final List<TextView> lines = new ArrayList<>();
    private String displayedKey = "", displayedCover = "", displayedLyric = "";
    private int activeLine = -2;
    private long manualScrollUntil;
    private boolean dragging;
    private final Runnable tick = new Runnable() {
        @Override public void run() { refresh(); main.postDelayed(this,400); }
    };
    public PlayerPage(Context context, PlaybackService service, Runnable close, Runnable queue, java.util.function.Consumer<Track> addPlaylist) {
        super(context); this.service = service; setOrientation(VERTICAL);
        LinearLayout top = row(); top.addView(button("收起",close)); TextView heading = text("正在播放",17,INK,true); heading.setGravity(Gravity.CENTER);
        top.addView(heading,new LayoutParams(0,-2,1)); top.addView(button("队列",queue)); addView(top); gap(10);
        ScrollView details = new ScrollView(context); LinearLayout intro = new LinearLayout(context); intro.setOrientation(VERTICAL); intro.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout art = row(); art.setGravity(Gravity.CENTER); cover = new ImageView(context); cover.setScaleType(ImageView.ScaleType.CENTER_CROP); cover.setContentDescription("歌曲封面"); cover.setBackground(background(Color.rgb(225,236,226)));
        placeholder = text("♪",48,GREEN,true); placeholder.setGravity(Gravity.CENTER); placeholder.setBackground(background(Color.rgb(225,236,226)));
        art.addView(cover,new LayoutParams(dp(180),dp(180))); art.addView(placeholder,new LayoutParams(dp(180),dp(180))); cover.setVisibility(GONE); intro.addView(art);
        title = text("",23,INK,true); title.setGravity(Gravity.CENTER); title.setPadding(0,dp(12),0,0); intro.addView(title);
        artist = text("",13,MUTED,false); artist.setGravity(Gravity.CENTER); intro.addView(artist);
        status = text("",12,MUTED,false); status.setGravity(Gravity.CENTER); intro.addView(status);
        details.addView(intro); addView(details,new LayoutParams(-1,0,1));
        position = text("",12,MUTED,false); position.setGravity(Gravity.CENTER); addView(position);
        seek = new SeekBar(context); seek.setContentDescription("播放进度"); seek.setMax(1000); addView(seek);
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar view,int progress,boolean user) { }
            @Override public void onStartTrackingTouch(SeekBar view) { dragging = true; }
            @Override public void onStopTrackingTouch(SeekBar view) { dragging = false; long duration = service.player.getDuration(); if (duration > 0) service.player.seekTo(duration * view.getProgress() / 1000); }
        });
        LinearLayout controls = row(); controls.addView(button("上一首",() -> service.next(-1)),weighted());
        toggle = button("播放",service::toggle); LayoutParams center = weighted(); center.leftMargin = dp(8); center.rightMargin = dp(8); controls.addView(toggle,center);
        controls.addView(button("下一首",() -> service.next(1)),weighted()); addView(controls); gap(8);
        LinearLayout tools = row(); mode = button("",() -> new AlertDialog.Builder(context).setTitle("播放模式")
                .setSingleChoiceItems(new String[]{"顺序播放","列表循环","单曲循环","随机播放"},java.util.Arrays.asList(PlayOrder.MODES).indexOf(service.library.playMode()),(dialog,index) -> {
                    service.setMode(PlayOrder.MODES[index]); refresh(); dialog.dismiss(); }).show()); tools.addView(mode,weighted());
        favorite = button("收藏",() -> { if (service.current != null) { service.library.toggleFavorite(service.current); refresh(); } }); tools.addView(favorite,weighted());
        tools.addView(button("加入歌单",() -> { if (service.current != null) addPlaylist.accept(service.current); }),weighted()); addView(tools); gap(8);
        LinearLayout lyricHeader = row(); lyricHeader.addView(text("歌词 · 点击跳转",12,MUTED,false),new LayoutParams(0,-2,1));
        lyricHeader.addView(button("跟随播放",() -> { manualScrollUntil = 0; activeLine = -2; refresh(); })); addView(lyricHeader);
        lyricScroll = new ScrollView(context); lyricScroll.setBackground(background(Color.WHITE)); lyrics = new LinearLayout(context); lyrics.setOrientation(VERTICAL);
        lyrics.setPadding(dp(12),dp(16),dp(12),dp(16)); lyricScroll.addView(lyrics); addView(lyricScroll,new LayoutParams(-1,0,1));
        lyricScroll.setOnTouchListener((view,event) -> { if (event.getActionMasked() == MotionEvent.ACTION_DOWN || event.getActionMasked() == MotionEvent.ACTION_MOVE) manualScrollUntil = android.os.SystemClock.elapsedRealtime() + 5000; return false; });
        refresh();
    }
    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    private LinearLayout row() { LinearLayout value = new LinearLayout(getContext()); value.setGravity(Gravity.CENTER_VERTICAL); return value; }
    private LayoutParams weighted() { return new LayoutParams(0,dp(46),1); }
    private GradientDrawable background(int color) { GradientDrawable value = new GradientDrawable(); value.setColor(color); value.setCornerRadius(dp(16)); return value; }
    private TextView text(String value,int size,int color,boolean bold) { TextView view = new TextView(getContext()); view.setText(value); view.setTextSize(size); view.setTextColor(color); if (bold) view.setTypeface(null,Typeface.BOLD); return view; }
    private Button button(String value,Runnable action) { Button view = new Button(getContext()); view.setText(value); view.setAllCaps(false); view.setTextColor(GREEN); view.setTextSize(13); view.setBackground(background(Color.rgb(228,239,233))); view.setPadding(dp(8),dp(6),dp(8),dp(6)); view.setOnClickListener(v -> action.run()); return view; }
    private void gap(int value) { addView(new android.view.View(getContext()),new LayoutParams(1,dp(value))); }
    private String time(long value) { long seconds = Math.max(0,value / 1000); return String.format(java.util.Locale.ROOT,"%02d:%02d",seconds / 60,seconds % 60); }
    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); main.post(tick); }
    @Override protected void onDetachedFromWindow() { main.removeCallbacksAndMessages(null); loader.cancel(); super.onDetachedFromWindow(); }
    public void refresh() {
        Track track = service.current; if (track == null) return;
        title.setText(track.title()); artist.setText(track.artist() + " · " + SearchRepository.name(track.source)); status.setText(service.message);
        toggle.setText(service.resolving() ? "取消解析" : service.player.isPlaying() ? "暂停" : "播放");
        mode.setText(PlayOrder.label(service.library.playMode())); favorite.setText(service.library.favorite(track) ? "已收藏" : "收藏");
        long duration = Math.max(0,service.player.getDuration()), current = service.player.getCurrentPosition();
        position.setText(time(current) + " / " + time(duration)); if (!dragging) seek.setProgress(duration == 0 ? 0 : (int)(current * 1000 / duration));
        if (!displayedKey.equals(track.key()) || !displayedCover.equals(service.coverUrl)) {
            displayedKey = track.key(); displayedCover = service.coverUrl; cover.setImageDrawable(null); cover.setVisibility(GONE); placeholder.setVisibility(VISIBLE);
            loader.load(displayedCover,image -> { if (image != null) { cover.setImageBitmap(image); cover.setVisibility(VISIBLE); placeholder.setVisibility(GONE); } });
        }
        String lyricKey = track.key() + "\n" + service.lyric + "\n" + service.lyricStatus;
        if (!displayedLyric.equals(lyricKey)) {
            displayedLyric = lyricKey; lyrics.removeAllViews(); lines.clear(); activeLine = -2;
            if (service.lyricLines.isEmpty()) {
                TextView empty = text(service.lyric.isEmpty() ? service.lyricStatus : service.lyric,16,MUTED,false); empty.setGravity(Gravity.CENTER); lyrics.addView(empty);
            } else for (Lyrics.Line line : service.lyricLines) {
                TextView view = text(line.text.isEmpty() ? "♪" : line.text,17,MUTED,false); view.setGravity(Gravity.CENTER); view.setPadding(dp(6),dp(12),dp(6),dp(12));
                String key = track.key(); view.setOnClickListener(v -> { if (service.current != null && service.current.key().equals(key) && service.player.getMediaItemCount() > 0) { service.player.seekTo(line.time); manualScrollUntil = 0; activeLine = -2; refresh(); } });
                lines.add(view); lyrics.addView(view,new LayoutParams(-1,-2));
            }
        }
        int index = Lyrics.current(service.lyricLines,current);
        if (index != activeLine || (manualScrollUntil > 0 && android.os.SystemClock.elapsedRealtime() >= manualScrollUntil)) {
            for (int i = 0; i < lines.size(); i++) { lines.get(i).setTextColor(i == index ? GREEN : MUTED); lines.get(i).setTypeface(null,i == index ? Typeface.BOLD : Typeface.NORMAL); }
            activeLine = index;
            if (index >= 0 && index < lines.size() && android.os.SystemClock.elapsedRealtime() >= manualScrollUntil) {
                manualScrollUntil = 0; TextView target = lines.get(index); lyricScroll.post(() -> lyricScroll.smoothScrollTo(0,Math.max(0,target.getTop() - lyricScroll.getHeight()/2 + target.getHeight()/2)));
            }
        }
    }
}
