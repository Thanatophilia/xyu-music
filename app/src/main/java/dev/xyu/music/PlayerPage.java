package dev.xyu.music;

import android.app.AlertDialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

@androidx.annotation.OptIn(markerClass = androidx.media3.common.util.UnstableApi.class)
public final class PlayerPage extends LinearLayout {
    private final Ui ui;
    private final PlaybackService service;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final CoverLoader loader = new CoverLoader();
    private final TextView title, artist, elapsed, remaining, status;
    private final ImageButton toggle, favorite, mode, lyricToggle;
    private final ImageView cover, placeholder;
    private final SeekBar seek;
    private final View artwork, lyricPage;
    private final ScrollView lyricScroll;
    private final LinearLayout lyrics;
    private final List<TextView> lines = new ArrayList<>();
    private String displayedKey = "", displayedCover = "", displayedLyric = "";
    private int activeLine = -2;
    private long manualScrollUntil;
    private boolean dragging, showingLyrics;
    private final Runnable tick = new Runnable() {
        @Override public void run() { refresh(); main.postDelayed(this,400); }
    };
    public PlayerPage(Context context,PlaybackService service,Runnable close,Runnable queue,java.util.function.Consumer<Track> addPlaylist) {
        super(context); this.service = service; ui = new Ui(context); setOrientation(VERTICAL); setPadding(0,0,0,ui.dp(12));
        LinearLayout top = ui.row();
        ImageButton collapse = ui.iconButton("down","收起播放页",close); collapse.setTag("player-close"); top.addView(collapse,iconSize());
        TextView heading = ui.text("正在播放",17,ui.secondary,true); heading.setGravity(Gravity.CENTER); top.addView(heading,new LayoutParams(0,-2,1));
        top.addView(ui.iconButton("more","歌曲操作",() -> {
            AlertDialog dialog = new AlertDialog.Builder(context).setTitle(service.current == null ? "歌曲" : service.current.title())
                .setItems(new String[]{"加入歌单","播放队列"},(d,index) -> { if (index == 0 && service.current != null) addPlaylist.accept(service.current); else if (index == 1) queue.run(); })
                .setNegativeButton("取消",null).create(); dialog.show(); ui.styleDialog(dialog);
        }),iconSize()); addView(top);
        FrameLayout stage = new FrameLayout(context);
        ArtworkSpace art = new ArtworkSpace(context); FrameLayout artCard = new FrameLayout(context); artCard.setBackground(ui.shape(ui.tint,14)); artCard.setClipToOutline(true); artCard.setElevation(ui.dp(4));
        cover = new ImageView(context); cover.setScaleType(ImageView.ScaleType.CENTER_CROP); cover.setContentDescription("歌曲封面"); artCard.addView(cover,new FrameLayout.LayoutParams(-1,-1));
        placeholder = ui.image("note",ui.accent); placeholder.setPadding(ui.dp(64),ui.dp(64),ui.dp(64),ui.dp(64)); artCard.addView(placeholder,new FrameLayout.LayoutParams(-1,-1)); art.addView(artCard);
        artwork = art; stage.addView(art,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout lyricContainer = ui.column(); LinearLayout lyricHeader = ui.row();
        lyricHeader.addView(ui.text("歌词",22,ui.ink,true),new LayoutParams(0,-2,1));
        lyricHeader.addView(ui.plain("跟随",() -> { manualScrollUntil = 0; activeLine = -2; refresh(); })); lyricContainer.addView(lyricHeader);
        lyricScroll = new ScrollView(context); lyricScroll.setVerticalScrollBarEnabled(false); lyrics = ui.column(); lyrics.setPadding(ui.dp(8),ui.dp(24),ui.dp(8),ui.dp(60));
        lyricScroll.addView(lyrics); lyricContainer.addView(lyricScroll,new LayoutParams(-1,0,1));
        lyricScroll.setOnTouchListener((view,event) -> {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN || event.getActionMasked() == MotionEvent.ACTION_MOVE) manualScrollUntil = android.os.SystemClock.elapsedRealtime() + 5000;
            return false;
        });
        lyricPage = lyricContainer; lyricPage.setVisibility(GONE); stage.addView(lyricContainer,new FrameLayout.LayoutParams(-1,-1)); addView(stage,new LayoutParams(-1,0,1));
        ui.gap(this,16);
        LinearLayout metadata = ui.row(); LinearLayout names = ui.column(); title = ui.text("",26,ui.ink,true); title.setMaxLines(2); title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        artist = ui.text("",19,ui.secondary,false); artist.setMaxLines(1); artist.setEllipsize(android.text.TextUtils.TruncateAt.END); names.addView(title); ui.gap(names,5); names.addView(artist);
        metadata.addView(names,new LayoutParams(0,-2,1)); favorite = ui.iconButton("heart","收藏",() -> { if (service.current != null) service.library.toggleFavorite(service.current); refresh(); });
        metadata.addView(favorite,iconSize()); addView(metadata);
        status = ui.text("",17,ui.accent,false); addView(status); ui.gap(this,8);
        seek = new SeekBar(context); seek.setContentDescription("播放进度"); seek.setMax(1000); seek.setPadding(ui.dp(2),ui.dp(8),ui.dp(2),ui.dp(8));
        seek.setProgressTintList(ColorStateList.valueOf(ui.ink)); seek.setThumbTintList(ColorStateList.valueOf(ui.ink)); seek.setProgressBackgroundTintList(ColorStateList.valueOf(ui.line));
        addView(seek,new LayoutParams(-1,ui.dp(36)));
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar view,int progress,boolean user) { }
            @Override public void onStartTrackingTouch(SeekBar view) { dragging = true; }
            @Override public void onStopTrackingTouch(SeekBar view) { dragging = false; long duration = service.player.getDuration(); if (duration > 0) service.player.seekTo(duration * view.getProgress() / 1000); }
        });
        LinearLayout times = ui.row(); elapsed = ui.text("",16,ui.secondary,false); remaining = ui.text("",16,ui.secondary,false); remaining.setGravity(Gravity.END);
        times.addView(elapsed,new LayoutParams(0,-2,1)); times.addView(remaining,new LayoutParams(0,-2,1)); addView(times);
        LinearLayout controls = ui.row(); controls.setGravity(Gravity.CENTER); controls.setPadding(0,ui.dp(12),0,ui.dp(8));
        ImageButton previous = ui.iconButton("previous","上一首",() -> service.next(-1)); previous.setImageDrawable(ui.icon("previous",ui.ink));
        controls.addView(previous,new LayoutParams(ui.dp(64),ui.dp(64)));
        toggle = ui.iconButton("play","播放",service::toggle); toggle.setPadding(ui.dp(18),ui.dp(18),ui.dp(18),ui.dp(18)); toggle.setBackground(ui.ripple(ui.fill,36));
        LayoutParams center = new LayoutParams(ui.dp(72),ui.dp(72)); center.leftMargin = ui.dp(30); center.rightMargin = ui.dp(30); controls.addView(toggle,center);
        ImageButton next = ui.iconButton("next","下一首",() -> service.next(1)); next.setImageDrawable(ui.icon("next",ui.ink)); controls.addView(next,new LayoutParams(ui.dp(64),ui.dp(64))); addView(controls);
        LinearLayout tools = ui.row(); lyricToggle = ui.iconButton("lyrics","显示歌词",() -> setLyricsVisible(!showingLyrics)); lyricToggle.setTag("player-lyrics"); tools.addView(lyricToggle,weighted());
        mode = ui.iconButton("sequence","播放模式",() -> {
            AlertDialog dialog = new AlertDialog.Builder(context).setTitle("播放模式").setSingleChoiceItems(
                new String[]{"顺序播放","列表循环","单曲循环","随机播放"},java.util.Arrays.asList(PlayOrder.MODES).indexOf(service.library.playMode()),
                (d,index) -> { service.setMode(PlayOrder.MODES[index]); refresh(); d.dismiss(); }).setNegativeButton("取消",null).create(); dialog.show(); ui.styleDialog(dialog);
        }); tools.addView(mode,weighted());
        tools.addView(ui.iconButton("folder","加入歌单",() -> { if (service.current != null) addPlaylist.accept(service.current); }),weighted());
        tools.addView(ui.iconButton("queue","播放队列",queue),weighted()); addView(tools); refresh();
    }
    private LayoutParams iconSize() { return new LayoutParams(ui.dp(48),ui.dp(48)); }
    private LayoutParams weighted() { return new LayoutParams(0,ui.dp(48),1); }
    public void setLyricsVisible(boolean visible) {
        showingLyrics = visible; artwork.setVisibility(visible ? GONE : VISIBLE); lyricPage.setVisibility(visible ? VISIBLE : GONE);
        lyricToggle.setBackground(ui.ripple(visible ? ui.tint : android.graphics.Color.TRANSPARENT,12)); lyricToggle.setSelected(visible);
        lyricToggle.setContentDescription(visible ? "显示封面" : "显示歌词"); activeLine = -2; refresh();
    }
    private String time(long value) { long seconds = Math.max(0,value/1000); return String.format(java.util.Locale.ROOT,"%02d:%02d",seconds/60,seconds%60); }
    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); main.post(tick); }
    @Override protected void onDetachedFromWindow() { main.removeCallbacksAndMessages(null); loader.cancel(); super.onDetachedFromWindow(); }
    public void refresh() {
        Track track = service.current; if (track == null) return;
        title.setText(track.title()); artist.setText(track.artist()); artist.setVisibility(track.artist().isEmpty() ? GONE : VISIBLE);
        boolean showStatus = service.resolving() || service.player.getPlayerError() != null || service.player.getMediaItemCount() == 0;
        status.setText(service.message); status.setVisibility(showStatus ? VISIBLE : GONE);
        String action = service.resolving() ? "取消解析" : service.player.isPlaying() ? "暂停" : "播放";
        toggle.setImageDrawable(ui.icon(service.resolving() ? "close" : service.player.isPlaying() ? "pause" : "play",ui.ink)); toggle.setContentDescription(action); toggle.setTooltipText(action);
        String selectedMode = service.library.playMode(); mode.setImageDrawable(ui.icon(selectedMode,selectedMode.equals("sequence") ? ui.secondary : ui.accent)); mode.setContentDescription(PlayOrder.label(selectedMode)); mode.setTooltipText(PlayOrder.label(selectedMode));
        boolean collected = service.library.favorite(track); favorite.setImageDrawable(ui.icon(collected ? "heart.fill" : "heart",ui.accent)); favorite.setContentDescription(collected ? "取消收藏" : "收藏"); favorite.setSelected(collected);
        long duration = Math.max(0,service.player.getDuration()), current = service.player.getCurrentPosition();
        elapsed.setText(time(current)); remaining.setText(time(duration)); if (!dragging) seek.setProgress(duration == 0 ? 0 : (int)(current*1000/duration));
        if (!displayedKey.equals(track.key()) || !displayedCover.equals(service.coverUrl)) {
            displayedKey = track.key(); displayedCover = service.coverUrl; cover.setImageDrawable(null); cover.setVisibility(GONE); placeholder.setVisibility(VISIBLE);
            loader.load(displayedCover,image -> { if (image != null) { cover.setImageBitmap(image); cover.setVisibility(VISIBLE); placeholder.setVisibility(GONE); } });
        }
        String lyricKey = track.key() + "\n" + service.lyric + "\n" + service.lyricStatus;
        if (!displayedLyric.equals(lyricKey)) {
            displayedLyric = lyricKey; lyrics.removeAllViews(); lines.clear(); activeLine = -2;
            if (service.lyricLines.isEmpty()) {
                TextView empty = ui.text(service.lyric.isEmpty() ? service.lyricStatus : service.lyric,22,ui.secondary,true); lyrics.addView(empty);
            } else for (Lyrics.Line line : service.lyricLines) {
                TextView view = ui.text(line.text.isEmpty() ? "♪" : line.text,26,ui.secondary,true); view.setPadding(0,ui.dp(14),0,ui.dp(14));
                String key = track.key(); view.setOnClickListener(v -> {
                    if (service.current != null && service.current.key().equals(key) && service.player.getMediaItemCount() > 0) {
                        service.player.seekTo(line.time); manualScrollUntil = 0; activeLine = -2; refresh();
                    }
                }); lines.add(view); lyrics.addView(view,new LayoutParams(-1,-2));
            }
        }
        if (!showingLyrics) return;
        int index = Lyrics.current(service.lyricLines,current);
        if (index != activeLine || (manualScrollUntil > 0 && android.os.SystemClock.elapsedRealtime() >= manualScrollUntil)) {
            for (int i = 0; i < lines.size(); i++) lines.get(i).setTextColor(i == index ? ui.ink : ui.secondary);
            activeLine = index;
            if (index >= 0 && index < lines.size() && android.os.SystemClock.elapsedRealtime() >= manualScrollUntil) {
                manualScrollUntil = 0; TextView target = lines.get(index);
                lyricScroll.post(() -> lyricScroll.smoothScrollTo(0,Math.max(0,target.getTop()-lyricScroll.getHeight()/2+target.getHeight()/2)));
            }
        }
    }
    private final class ArtworkSpace extends FrameLayout {
        ArtworkSpace(Context context) { super(context); }
        @Override protected void onMeasure(int widthSpec,int heightSpec) {
            super.onMeasure(widthSpec,heightSpec);
            int side = Math.max(0,Math.min(ui.dp(300),Math.min(getMeasuredWidth()-ui.dp(24),getMeasuredHeight()-ui.dp(24))));
            if (getChildCount() > 0) getChildAt(0).measure(MeasureSpec.makeMeasureSpec(side,MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(side,MeasureSpec.EXACTLY));
        }
        @Override protected void onLayout(boolean changed,int left,int top,int right,int bottom) {
            if (getChildCount() == 0) return; View card = getChildAt(0); int x = (getWidth()-card.getMeasuredWidth())/2, y = (getHeight()-card.getMeasuredHeight())/2;
            card.layout(x,y,x+card.getMeasuredWidth(),y+card.getMeasuredHeight());
        }
    }
}
