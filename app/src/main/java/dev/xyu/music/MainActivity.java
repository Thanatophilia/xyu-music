package dev.xyu.music;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ComponentName;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;
import android.text.Editable;
import android.text.TextWatcher;
import java.util.concurrent.Future;
import org.json.JSONArray;
import org.json.JSONObject;
import okhttp3.Response;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Iterator;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@androidx.annotation.OptIn(markerClass = androidx.media3.common.util.UnstableApi.class)
public final class MainActivity extends Activity implements PlaybackService.Observer {
    private static final int INK = Color.rgb(29,42,43), MUTED = Color.rgb(110,125,123), GREEN = Color.rgb(36,120,103);
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newFixedThreadPool(2);
    private Library library;
    private PlaybackService service;
    private boolean bound, alive;
    private int tab;
    private String searchSource = "wy";
    private final SearchState searchState = new SearchState();
    private SearchRepository searchRepository;
    private Future<?> searchTask;
    private Button searchButton;
    private TextView sourceHint;
    private String query = "", searchStatus = "搜索歌曲，再交给你选择的音源播放";

    private LinearLayout body, list;
    private TextView miniTitle, miniStatus, playerStatus, lyricView, positionView;
    private Button miniToggle;
    private EditText searchInput;
    private AlertDialog playerDialog;
    private SeekBar seek;
    private boolean dragging;
    private final Runnable ticker = new Runnable() {
        @Override public void run() { if (alive) { updatePlayer(); main.postDelayed(this,500); } }
    };
    private final ServiceConnection connection = new ServiceConnection() {
        @Override public void onServiceConnected(ComponentName name, IBinder binder) {
            service = ((PlaybackService.LocalBinder) binder).service(); service.observe(MainActivity.this); render();
        }
        @Override public void onServiceDisconnected(ComponentName name) { service = null; render(); }
    };
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state); alive = true; library = new Library(this);
        searchSource = library.searchSource();
        if (state != null) { tab = state.getInt("tab"); query = state.getString("query", ""); }
        bound = bindService(new Intent(this,PlaybackService.class).setAction("dev.xyu.music.BIND"),connection,BIND_AUTO_CREATE);
        render(); main.post(ticker);
    }
    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state); state.putInt("tab",tab);
        state.putString("query",searchInput == null ? query : searchInput.getText().toString());
    }
    @Override protected void onDestroy() {
        alive = false; cancelSearch(); main.removeCallbacksAndMessages(null); worker.shutdownNow();
        if (playerDialog != null) playerDialog.dismiss();
        if (service != null) service.unobserve(this); if (bound) unbindService(connection); super.onDestroy();
    }
    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    private LinearLayout column() { LinearLayout value = new LinearLayout(this); value.setOrientation(LinearLayout.VERTICAL); return value; }
    private LinearLayout row() { LinearLayout value = new LinearLayout(this); value.setGravity(Gravity.CENTER_VERTICAL); return value; }
    private GradientDrawable rounded(int color) { GradientDrawable value = new GradientDrawable(); value.setColor(color); value.setCornerRadius(dp(16)); return value; }
    private TextView text(String value,int size,int color,boolean bold) {
        TextView view = new TextView(this); view.setText(value); view.setTextSize(size); view.setTextColor(color);
        view.setLineSpacing(dp(3),1); if (bold) view.setTypeface(null,Typeface.BOLD); return view;
    }
    private Button button(String value,Runnable action) {
        Button view = new Button(this); view.setText(value); view.setAllCaps(false); view.setTextSize(13); view.setTextColor(GREEN);
        view.setMinHeight(dp(42)); view.setMinimumHeight(dp(42)); view.setBackground(rounded(Color.rgb(228,239,233)));
        view.setPadding(dp(12),dp(8),dp(12),dp(8)); view.setOnClickListener(v -> action.run()); return view;
    }
    private EditText input(String hint,boolean multiline) {
        EditText view = new EditText(this); view.setTextColor(INK); view.setHintTextColor(MUTED); view.setTextSize(15); view.setHint(hint);
        view.setSingleLine(!multiline); view.setPadding(dp(16),dp(12),dp(16),dp(12)); view.setBackground(rounded(Color.WHITE)); return view;
    }
    private void gap(LinearLayout view,int height) { view.addView(new View(this),new LinearLayout.LayoutParams(1,dp(height))); }
    private void toast(String value) { Toast.makeText(this,value,Toast.LENGTH_SHORT).show(); }
    private void render() {
        if (!alive) return;
        if (searchInput != null) query = searchInput.getText().toString();
        LinearLayout root = column(); root.setBackgroundColor(Color.rgb(246,247,240));
        root.setPadding(dp(20),dp(12),dp(20),dp(12));
        root.setOnApplyWindowInsetsListener((view,insets) -> {
            int top,bottom;
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.ime());
                top = bars.top; bottom = bars.bottom;
            } else { top = insets.getSystemWindowInsetTop(); bottom = insets.getSystemWindowInsetBottom(); }
            view.setPadding(dp(20),top + dp(12),dp(20),bottom + dp(12)); return insets;
        });
        LinearLayout heading = row(); heading.addView(text("XYU Music",28,INK,true),new LinearLayout.LayoutParams(0,-2,1));
        heading.addView(button("播放队列",this::showQueue)); root.addView(heading); gap(root,5);
        root.addView(text("让每一次聆听，由你决定",13,MUTED,false)); gap(root,18);
        LinearLayout tabs = row(); String[] names = {"搜索","我的音乐","音源"};
        for (int i = 0; i < names.length; i++) {
            int selected = i; Button item = button(names[i],() -> { tab = selected; render(); });
            if (tab == i) { item.setTextColor(Color.WHITE); item.setBackground(rounded(GREEN)); }
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0,dp(44),1); if (i > 0) params.leftMargin = dp(8);
            tabs.addView(item,params);
        }
        root.addView(tabs); gap(root,16); ScrollView scroll = new ScrollView(this); scroll.setFillViewport(true);
        body = column(); scroll.addView(body); root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1)); searchInput = null; sourceHint = null;
        if (tab == 0) renderSearch(); else if (tab == 1) renderLibrary(); else renderSources(); gap(root,12);
        LinearLayout mini = row(); mini.setPadding(dp(14),dp(12),dp(12),dp(12)); mini.setBackground(rounded(Color.WHITE));
        LinearLayout detail = column(); miniTitle = text("还没有开始播放",15,INK,true); miniTitle.setMaxLines(1);
        miniStatus = text("导入音源，开始聆听",11,MUTED,false); miniStatus.setMaxLines(2);
        detail.addView(miniTitle); detail.addView(miniStatus); detail.setOnClickListener(v -> showPlayer());
        mini.addView(detail,new LinearLayout.LayoutParams(0,-2,1));
        miniToggle = button("播放",() -> { if (service != null) service.toggle(); }); mini.addView(miniToggle); root.addView(mini);
        setContentView(root); root.requestApplyInsets(); updatePlayer();
    }
    private void renderSearch() {
        body.addView(text("寻找你想听的",22,INK,true)); gap(body,12);
        LinearLayout platforms = row();
        for (String source : SearchRepository.SOURCES) {
            Button choice = button(SearchRepository.name(source),() -> {
                if (searchSource.equals(source)) return;
                if (searchInput != null) query = searchInput.getText().toString();
                cancelSearch(); searchState.reset(); searchSource = source; library.searchSource(source);
                searchStatus = "搜索歌曲，再交给你选择的音源播放"; render();
                if (!query.trim().isEmpty()) doSearch();
            });
            if (source.equals(searchSource)) { choice.setTextColor(Color.WHITE); choice.setBackground(rounded(GREEN)); }
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0,dp(42),1);
            if (platforms.getChildCount() > 0) params.leftMargin = dp(6);
            platforms.addView(choice,params);
        }
        body.addView(platforms); gap(body,10);
        sourceHint = text("",12,MUTED,false); body.addView(sourceHint); updateSourceHint(); gap(body,12);
        LinearLayout search = row(); searchInput = input("歌曲名或歌手",false); searchInput.setText(query);
        searchInput.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        searchInput.setOnEditorActionListener((v,action,event) -> {
            if (action == android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH) { doSearch(); return true; } return false;
        });
        searchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence value,int start,int count,int after) { }
            @Override public void onTextChanged(CharSequence value,int start,int before,int count) { }
            @Override public void afterTextChanged(Editable value) {
                query = value.toString();
                if (searchState.loading && !query.trim().equals(searchState.query)) {
                    cancelSearch(); searchStatus = "关键词已修改，请重新搜索";
                }
                renderResults();
            }
        });
        search.addView(searchInput,new LinearLayout.LayoutParams(0,dp(52),1));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-2,dp(48)); params.leftMargin = dp(8);
        searchButton = button(searchState.loading ? "取消" : "搜索",() -> {
            if (searchState.loading) { cancelSearch(); searchStatus = "已取消搜索"; renderResults(); }
            else doSearch();
        });
        search.addView(searchButton,params); body.addView(search); gap(body,10);
        LinearLayout tools = row(); tools.addView(button("搜索历史",this::showHistory));
        LinearLayout.LayoutParams manual = new LinearLayout.LayoutParams(-2,dp(42)); manual.leftMargin = dp(8);
        tools.addView(button("录入其他歌曲",this::manualTrack),manual); body.addView(tools); gap(body,16);
        list = column(); body.addView(list); renderResults();
    }
    private void updateSourceHint() {
        if (sourceHint == null) return;
        if (service == null || !service.runtime.ready) sourceHint.setText("搜索可直接使用；播放前请启用音源");
        else if (service.runtime.supports(searchSource,"musicUrl")) sourceHint.setText("当前音源支持播放 " + SearchRepository.name(searchSource) + " 的歌曲");
        else sourceHint.setText("当前音源未支持 " + SearchRepository.name(searchSource) + "，搜索后需更换音源播放");
    }
    private void showHistory() {
        List<String> values = library.history();
        if (values.isEmpty()) { toast("还没有搜索历史"); return; }
        new AlertDialog.Builder(this).setTitle("搜索历史").setItems(values.toArray(new String[0]),(dialog,index) -> {
            if (searchInput != null) { searchInput.setText(values.get(index)); doSearch(); }
        }).setNegativeButton("关闭",null).setNeutralButton("清空",(dialog,which) -> library.clearHistory()).show();
    }
    private void renderResults() {
        if (tab != 0 || list == null) return;
        if (searchButton != null) searchButton.setText(searchState.loading ? "取消" : "搜索");
        list.removeAllViews(); list.addView(text(searchStatus,13,MUTED,false)); gap(list,12);
        if (!searchState.tracks.isEmpty()) {
            list.addView(text("“" + searchState.query + "” · " + SearchRepository.name(searchState.source)
                    + " · 已加载 " + searchState.tracks.size() + " 首",12,MUTED,false)); gap(list,10);
        }
        for (Track track : searchState.tracks) trackCard(list,track);
        if (searchState.hasMore) {
            Button more = button(searchState.loading ? "正在加载…" : searchState.error.isEmpty() ? "加载更多" : "重试下一页",() -> startSearch(searchState.page + 1));
            more.setEnabled(!searchState.loading && query.trim().equals(searchState.query));
            list.addView(more);
        } else if (searchState.page > 0 && !searchState.tracks.isEmpty()) list.addView(text("已加载全部结果",12,MUTED,false));
        if (searchState.page == 0 && !searchState.loading && !searchState.error.isEmpty()) list.addView(button("重试搜索",this::doSearch));
    }
    private void cancelSearch() {
        searchState.cancel();
        if (searchRepository != null) { searchRepository.cancel(); searchRepository = null; }
        if (searchTask != null) { searchTask.cancel(true); searchTask = null; }
    }
    private void doSearch() {
        if (searchInput == null) return;
        query = searchInput.getText().toString().trim(); if (query.isEmpty()) { toast("请输入歌曲或歌手"); return; }
        ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(searchInput.getWindowToken(),0);
        library.rememberSearch(query); startSearch(1);
    }
    private void startSearch(int page) {
        String value = page == 1 ? query.trim() : searchState.query;
        String source = searchSource;
        cancelSearch();
        long token = searchState.begin(source,value,page);
        searchStatus = page == 1 ? "正在搜索 " + SearchRepository.name(source) + "…" : "正在加载第 " + page + " 页…"; renderResults();
        SearchRepository repository = new SearchRepository(); searchRepository = repository;
        searchTask = worker.submit(() -> {
            try {
                SearchRepository.Page found = repository.search(source,value,page);
                main.post(() -> {
                    if (!alive || !searchState.complete(token,found)) return;
                    searchRepository = null; searchTask = null;
                    searchStatus = searchState.tracks.isEmpty() ? "没有找到歌曲，试试其他关键词"
                            : "第 " + found.page + " 页 · 共 " + found.total + " 首 · 点击歌曲播放";
                    renderResults();
                });
            } catch (Exception e) {
                main.post(() -> {
                    if (!alive || !searchState.fail(token,e.getMessage())) return;
                    searchRepository = null; searchTask = null;
                    searchStatus = (page == 1 ? "搜索失败：" : "下一页加载失败：") + e.getMessage(); renderResults();
                });
            }
        });
    }
    private void trackCard(LinearLayout container,Track track) {
        LinearLayout card = column(); card.setPadding(dp(16),dp(14),dp(12),dp(12)); card.setBackground(rounded(Color.WHITE));
        TextView title = text(track.title(),16,INK,true); title.setMaxLines(2); card.addView(title);
        card.addView(text(track.artist() + " · " + SearchRepository.name(track.source),12,MUTED,false));
        title.setOnClickListener(v -> play(track)); card.setOnClickListener(v -> play(track)); gap(card,8);
        LinearLayout actions = row(); actions.addView(button("播放",() -> play(track)));
        Button favorite = button(library.favorite(track) ? "已收藏" : "收藏",() -> {});
        favorite.setOnClickListener(v -> { library.toggleFavorite(track); favorite.setText(library.favorite(track) ? "已收藏" : "收藏"); if (tab == 1) render(); });
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-2,dp(40)); params.leftMargin = dp(8); actions.addView(favorite,params);
        LinearLayout.LayoutParams add = new LinearLayout.LayoutParams(-2,dp(40)); add.leftMargin = dp(8);
        actions.addView(button("加入队列",() -> { if (service != null) { service.enqueue(track); toast("已加入队列"); } }),add);
        card.addView(actions); container.addView(card); gap(container,10);
    }
    private void renderLibrary() {
        List<Track> values = library.tracks("favorites"); body.addView(text("我的收藏",22,INK,true)); gap(body,8);
        body.addView(text(values.size() + " 首歌曲 · 保存在这台手机上",13,MUTED,false)); gap(body,18);
        if (values.isEmpty()) body.addView(text("在搜索结果里收藏喜欢的歌，它们就会出现在这里。",15,MUTED,false));
        for (Track track : values) trackCard(body,track);
    }
    private void renderSources() {
        body.addView(text("你的音源",22,INK,true)); gap(body,8);
        body.addView(text("导入洛雪移动端兼容的 .js 脚本，一次启用一个音源。",13,MUTED,false)); gap(body,14);
        LinearLayout imports = row(); imports.addView(button("从文件导入",() -> startActivityForResult(
                new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE),100)));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-2,dp(44)); params.leftMargin = dp(10);
        imports.addView(button("从网址导入",this::importUrl),params); body.addView(imports); gap(body,12);
        if (service != null) {
            body.addView(text(service.runtime.status,13,GREEN,false));
            if (!service.runtime.update.isEmpty()) body.addView(text("音源更新提示：" + service.runtime.update,13,MUTED,false));
        }
        gap(body,14); body.addView(button("首选音质：" + library.quality(),() -> new AlertDialog.Builder(this)
                .setTitle("首选音质").setItems(new String[]{"128k","320k","flac","flac24bit"},(d,i) -> {
                    library.quality(new String[]{"128k","320k","flac","flac24bit"}[i]); render(); }).show())); gap(body,18);
        JSONArray values = library.sources();
        if (values.length() == 0) body.addView(text("还没有音源。请从可信的提供方获取脚本后导入。",15,MUTED,false));
        for (int i = 0; i < values.length(); i++) {
            JSONObject source = values.optJSONObject(i); if (source == null) continue;
            boolean active = library.activeId().equals(source.optString("id"));
            LinearLayout card = column(); card.setPadding(dp(16),dp(16),dp(16),dp(14)); card.setBackground(rounded(Color.WHITE));
            card.addView(text(source.optString("name") + (active ? " · 已选择" : ""),17,INK,true));
            card.addView(text("v" + source.optString("version","—") + "  " + source.optString("author"),12,MUTED,false));
            if (!source.optString("description").isEmpty()) card.addView(text(source.optString("description"),13,MUTED,false));
            if (active && service != null && service.runtime.ready) {
                StringBuilder supported = new StringBuilder("支持："); Iterator<String> keys = service.runtime.capabilities.keys();
                while (keys.hasNext()) { String key = keys.next(); JSONObject cap = service.runtime.capabilities.optJSONObject(key);
                    supported.append(cap == null ? key : cap.optString("name",key)).append("  "); }
                card.addView(text(supported.toString(),12,GREEN,false));
            }
            gap(card,10); LinearLayout actions = row(); actions.addView(button(active ? "重新启用" : "启用",() -> {
                if (service != null) { service.activate(source); render(); } }));
            LinearLayout.LayoutParams stop = new LinearLayout.LayoutParams(-2,dp(42)); stop.leftMargin = dp(8);
            actions.addView(button(active ? "停用" : "删除",() -> {
                if (active) { if (service != null) service.activate(null); render(); }
                else new AlertDialog.Builder(this).setTitle("删除这个音源？").setMessage(source.optString("name"))
                        .setNegativeButton("取消",null).setPositiveButton("删除",(d,w) -> { library.removeSource(source.optString("id")); render(); }).show();
            }),stop); card.addView(actions); body.addView(card); gap(body,12);
        }
    }
    private void importUrl() {
        EditText value = input("https://…/source.js",false);
        new AlertDialog.Builder(this).setTitle("音源脚本网址").setView(value).setNegativeButton("取消",null)
                .setPositiveButton("获取",(d,w) -> { String url = value.getText().toString().trim(); toast("正在获取脚本…");
                    worker.execute(() -> {
                        try (Response response = HttpTools.call(url,new JSONObject()).execute()) {
                            if (!response.isSuccessful()) throw new Exception("HTTP " + response.code());
                            String script = HttpTools.read(response.body(),2 * 1024 * 1024);
                            main.post(() -> { if (alive) confirmImport(script); });
                        } catch (Exception e) { main.post(() -> { if (alive) toast("导入失败：" + e.getMessage()); }); }
                    }); }).show();
    }
    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if (request != 100 || result != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData(); worker.execute(() -> {
            try (InputStream input = getContentResolver().openInputStream(uri)) {
                if (input == null) throw new Exception("无法读取文件");
                ByteArrayOutputStream out = new ByteArrayOutputStream(); byte[] buffer = new byte[8192]; int count;
                while ((count = input.read(buffer)) != -1) { if (out.size() + count > 2 * 1024 * 1024) throw new Exception("脚本超过 2 MB"); out.write(buffer,0,count); }
                String script = out.toString(StandardCharsets.UTF_8.name()); main.post(() -> { if (alive) confirmImport(script); });
            } catch (Exception e) { main.post(() -> { if (alive) toast("导入失败：" + e.getMessage()); }); }
        });
    }
    private void confirmImport(String script) {
        new AlertDialog.Builder(this).setTitle("导入音源")
                .setMessage("音源脚本可以发起网络请求，并会收到待播放的歌曲信息。请确认脚本来自你信任的提供方。")
                .setNegativeButton("取消",null).setPositiveButton("导入并启用",(d,w) -> {
                    try { JSONObject source = library.importSource(script); if (service != null) service.activate(source); tab = 2; render(); }
                    catch (Exception e) { toast("导入失败：" + e.getMessage()); } }).show();
    }
    private void manualTrack() {
        EditText value = input("歌曲 JSON：source、songmid、name、singer",true); value.setMinLines(7);
        value.setText("{\n  \"source\": \"tx\",\n  \"songmid\": \"\",\n  \"name\": \"\",\n  \"singer\": \"\"\n}");
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle("录入歌曲信息")
                .setMessage("填写平台标识和歌曲 ID；酷狗等平台可能还需要 hash 或其他字段，可一并添加。")
                .setView(value).setNegativeButton("取消",null).setPositiveButton("加入队列",null).create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            try {
                JSONObject info = new JSONObject(value.getText().toString()); String source = info.optString("source");
                if (source.isEmpty() || info.optString("songmid").isEmpty() || info.optString("name").isEmpty()) throw new Exception("请填写 source、songmid 和 name");
                if (service == null) throw new Exception("播放器尚未就绪");
                service.enqueue(new Track(source,info)); dialog.dismiss(); showQueue();
            } catch (Exception e) { value.setError(e.getMessage()); }
        })); dialog.show();
    }
    private void play(Track track) {
        if (service == null) { toast("播放器尚未就绪"); return; }
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},101);
        service.play(track); updatePlayer();
    }
    private void showQueue() {
        if (service == null) return;
        LinearLayout values = column(); values.setPadding(dp(16),dp(10),dp(16),dp(10)); ScrollView scroll = new ScrollView(this); scroll.addView(values);
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle("播放队列 · " + service.queue.size() + " 首").setView(scroll).setPositiveButton("关闭",null).create();
        if (service.queue.isEmpty()) values.addView(text("从搜索结果加入歌曲，或录入其他平台的歌曲信息。",15,MUTED,false));
        for (int i = 0; i < service.queue.size(); i++) {
            int index = i; Track track = service.queue.get(i); LinearLayout row = row();
            TextView label = text(track.title() + "\n" + track.artist(),14,INK,false); row.addView(label,new LinearLayout.LayoutParams(0,-2,1));
            label.setOnClickListener(v -> { play(track); dialog.dismiss(); });
            row.addView(button("移除",() -> { service.remove(index); dialog.dismiss(); showQueue(); })); values.addView(row); gap(values,10);
        } dialog.show();
    }
    private void showPlayer() {
        if (service == null || service.current == null) { toast("先选一首歌吧"); return; }
        LinearLayout content = column(); content.setPadding(dp(20),dp(18),dp(20),dp(20));
        playerStatus = text(service.current.artist(),14,MUTED,false); content.addView(playerStatus); gap(content,14);
        positionView = text("00:00 / 00:00",12,MUTED,false); content.addView(positionView); seek = new SeekBar(this); seek.setMax(1000); content.addView(seek);
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar view,int progress,boolean user) { }
            @Override public void onStartTrackingTouch(SeekBar view) { dragging = true; }
            @Override public void onStopTrackingTouch(SeekBar view) { dragging = false; long duration = service.player.getDuration(); if (duration > 0) service.player.seekTo(duration * view.getProgress() / 1000); }
        });
        LinearLayout controls = row(); controls.setGravity(Gravity.CENTER); controls.addView(button("上一首",() -> service.next(-1)));
        LinearLayout.LayoutParams middle = new LinearLayout.LayoutParams(-2,dp(46)); middle.leftMargin = dp(8); middle.rightMargin = dp(8);
        controls.addView(button("播放 / 暂停",() -> service.toggle()),middle); controls.addView(button("下一首",() -> service.next(1))); content.addView(controls); gap(content,16);
        lyricView = text("",17,INK,false); lyricView.setGravity(Gravity.CENTER); lyricView.setMinHeight(dp(160)); content.addView(lyricView);
        playerDialog = new AlertDialog.Builder(this).setTitle(service.current.title()).setView(content).setPositiveButton("收起",null).create();
        playerDialog.setOnDismissListener(d -> { playerDialog = null; lyricView = null; seek = null; positionView = null; playerStatus = null; }); playerDialog.show(); updatePlayer();
    }
    private String time(long millis) { long seconds = Math.max(0,millis / 1000); return String.format(java.util.Locale.ROOT,"%02d:%02d",seconds / 60,seconds % 60); }
    private void updatePlayer() {
        if (miniTitle == null || service == null) return;
        miniTitle.setText(service.current == null ? "还没有开始播放" : service.current.title()); miniStatus.setText(service.message);
        miniToggle.setText(service.resolving() ? "取消" : service.player.isPlaying() ? "暂停" : "播放");
        if (playerDialog == null || service.current == null) return;
        playerDialog.setTitle(service.current.title()); playerStatus.setText(service.current.artist() + " · " + service.message);
        long position = service.player.getCurrentPosition(), duration = Math.max(0,service.player.getDuration());
        positionView.setText(time(position) + " / " + time(duration)); if (!dragging) seek.setProgress(duration <= 0 ? 0 : (int) (position * 1000 / duration));
        int line = Lyrics.current(service.lyricLines,position);
        if (service.lyricLines.isEmpty()) lyricView.setText(service.lyric.isEmpty() ? service.lyricStatus : service.lyric);
        else {
            int current = Math.max(0,line); StringBuilder lyrics = new StringBuilder();
            if (current > 0) lyrics.append(service.lyricLines.get(current - 1).text).append("\n\n"); lyrics.append("♪ ").append(service.lyricLines.get(current).text);
            if (current + 1 < service.lyricLines.size()) lyrics.append("\n\n").append(service.lyricLines.get(current + 1).text); lyricView.setText(lyrics.toString());
        }
    }
    @Override public void changed() { updatePlayer(); updateSourceHint(); if (tab == 2 && body != null) { body.removeAllViews(); renderSources(); } }
}
