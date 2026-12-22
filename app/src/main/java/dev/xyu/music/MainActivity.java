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
public final class MainActivity extends androidx.activity.ComponentActivity implements PlaybackService.Observer {
    private Ui ui;
    private int INK, MUTED, GREEN;
    private String libraryDetail = "";
    private String discoveryDetail = "";
    private String discoveryHeading = "";
    private long discoveryRequest;
    private boolean albumsLoaded;
    private List<DiscoveryRepository.Album> newAlbums = new ArrayList<>();
    private boolean albumsLoading;
    private String albumsError = "";
    private List<Track> discoveryTracks = new ArrayList<>();
    private boolean discoveryLoading;
    private String discoveryError = "";
    private String loadedDiscoveryDetail = "";
    private final List<CoverLoader> discoveryCovers = new ArrayList<>();
    private LinearLayout mini;
    private android.widget.ImageView miniArt;
    private android.widget.ImageButton miniToggle;
    private final CoverLoader miniCover = new CoverLoader();
    private String miniCoverKey = "";
    private android.widget.ImageButton clearSearch;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newFixedThreadPool(2);
    private Library library;
    private PlaybackService service;
    private boolean bound, alive;
    private int tab = 3;
    private String searchSource = "wy";
    private final SearchState searchState = new SearchState();
    private SearchRepository searchRepository;
    private Future<?> searchTask;
    private Button searchButton;
    private String query = "", searchStatus = "搜索歌曲，再交给你选择的音源播放";

    private LinearLayout body, list;
    private TextView miniTitle, miniStatus;
    private boolean playerOpen;
    private final androidx.activity.OnBackPressedCallback playerBack = new androidx.activity.OnBackPressedCallback(false) {
        @Override public void handleOnBackPressed() {
            if (playerOpen) playerOpen = false;
            else if (!discoveryDetail.isEmpty()) { discoveryRequest++; discoveryLoading = false; discoveryDetail = ""; }
            else libraryDetail = "";
            render();
        }
    };
    private PlayerPage playerPage;
    private String exportText;
    private EditText searchInput;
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
        super.onCreate(state); getOnBackPressedDispatcher().addCallback(this,playerBack); alive = true; ui = new Ui(this); INK = ui.ink; MUTED = ui.secondary; GREEN = ui.accent; library = new Library(this);
        int flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
        if (!ui.dark) { flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR; if (Build.VERSION.SDK_INT >= 26) flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR; }
        getWindow().getDecorView().setSystemUiVisibility(flags);
        getWindow().setStatusBarColor(Color.TRANSPARENT); getWindow().setNavigationBarColor(ui.surface);
        searchSource = library.searchSource();
        if (state != null) { tab = state.getInt("tab"); query = state.getString("query", ""); playerOpen = state.getBoolean("playerOpen"); libraryDetail = state.getString("libraryDetail",""); discoveryDetail = state.getString("discoveryDetail",""); discoveryHeading = state.getString("discoveryHeading",""); }
        bound = bindService(new Intent(this,PlaybackService.class).setAction("dev.xyu.music.BIND"),connection,BIND_AUTO_CREATE);
        render(); main.post(ticker);
    }
    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state); state.putInt("tab",tab); state.putBoolean("playerOpen",playerOpen); state.putString("libraryDetail",libraryDetail); state.putString("discoveryDetail",discoveryDetail); state.putString("discoveryHeading",discoveryHeading);
        state.putString("query",searchInput == null ? query : searchInput.getText().toString());
    }
    @Override protected void onDestroy() {
        alive = false; miniCover.cancel(); clearDiscoveryCovers(); cancelSearch(); main.removeCallbacksAndMessages(null); worker.shutdownNow();
        if (service != null) service.unobserve(this); if (bound) unbindService(connection); super.onDestroy();
    }
    private int dp(int value) { return ui.dp(value); }
    private LinearLayout column() { return ui.column(); }
    private LinearLayout row() { return ui.row(); }
    private GradientDrawable rounded(int color) { return ui.shape(color,12); }
    private TextView text(String value,int size,int color,boolean bold) { return ui.text(value,Math.max(17,size),color,bold); }
    private Button button(String value,Runnable action) { return ui.button(value,action); }
    private EditText input(String hint,boolean multiline) { return ui.input(hint,multiline); }
    private void gap(LinearLayout view,int height) { ui.gap(view,height); }
    private void ellipsize(TextView view,int lines) { view.setMaxLines(lines); view.setEllipsize(android.text.TextUtils.TruncateAt.END); }
    private LinearLayout.LayoutParams iconSize() { return new LinearLayout.LayoutParams(dp(48),dp(48)); }
    private void showDialog(AlertDialog dialog) { dialog.show(); ui.styleDialog(dialog); }
    private void toast(String value) { Toast.makeText(this,value,Toast.LENGTH_SHORT).show(); }
    private void render() {
        if (!alive) return;
        clearDiscoveryCovers();
        playerBack.setEnabled(playerOpen || !libraryDetail.isEmpty() || !discoveryDetail.isEmpty());
        if (searchInput != null) query = searchInput.getText().toString();
        miniCover.cancel(); miniCoverKey = ""; miniTitle = null; mini = null; list = null; searchButton = null; searchInput = null; clearSearch = null;
        boolean detail = tab == 1 && !libraryDetail.isEmpty();
        if (detail && !libraryDetail.equals("@favorites") && library.playlist(libraryDetail) == null) { libraryDetail = ""; detail = false; }
        LinearLayout root = column(); root.setBackgroundColor(tab == 0 ? ui.background : ui.grouped);
        root.setOnApplyWindowInsetsListener((view,insets) -> {
            int top,bottom;
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.ime());
                top = bars.top; bottom = bars.bottom;
            } else { top = insets.getSystemWindowInsetTop(); bottom = insets.getSystemWindowInsetBottom(); }
            int side = playerOpen ? dp(20) : 0; view.setPadding(side,top + dp(8),side,bottom); return insets;
        });
        if (playerOpen && service != null && service.current != null) {
            root.setBackgroundColor(ui.grouped);
            playerPage = new PlayerPage(this,service,() -> { playerOpen = false; render(); },this::showQueue,this::choosePlaylist);
            ScrollView playerScroll = new ScrollView(this); playerScroll.setFillViewport(true); playerScroll.setVerticalScrollBarEnabled(false);
            playerPage.setMinimumHeight(Math.round(dp(560) * Math.max(1,getResources().getConfiguration().fontScale)));
            playerScroll.addView(playerPage); root.addView(playerScroll,new LinearLayout.LayoutParams(-1,-1));
            setContentView(root); root.requestApplyInsets(); return;
        }
        playerPage = null;
        LinearLayout heading = row(); heading.setPadding(dp(detail ? 8 : 20),dp(6),dp(12),dp(8));
        String title = tab == 3 && !discoveryDetail.isEmpty() ? discoveryHeading : new String[]{"搜索","资料库","音源","发现"}[tab];
        if (tab == 3 && !discoveryDetail.isEmpty())
            heading.addView(ui.iconButton("back","返回发现",() -> { discoveryDetail = ""; render(); }),iconSize());
        if (detail) {
            title = libraryDetail.equals("@favorites") ? "收藏" : library.playlist(libraryDetail).optString("name");
            heading.addView(ui.iconButton("back","返回资料库",() -> { libraryDetail = ""; render(); }),iconSize());
        }
        TextView largeTitle = text(title,detail ? 22 : 34,INK,true); ellipsize(largeTitle,1);
        if (!detail) largeTitle.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));
        heading.addView(largeTitle,new LinearLayout.LayoutParams(0,-2,1));
        if (tab == 0) heading.addView(ui.iconButton("clock","搜索历史",this::showHistory),iconSize());
        if (tab == 1 && !detail) heading.addView(ui.iconButton("plus","新建歌单",() -> playlistName(null,null)),iconSize());
        heading.addView(ui.iconButton("more","更多",() -> {
            if (!libraryDetail.isEmpty() && !libraryDetail.equals("@favorites") && tab == 1) managePlaylist(libraryDetail);
            else showHomeMenu();
        }),iconSize()); root.addView(heading);
        ScrollView scroll = new ScrollView(this); scroll.setFillViewport(true); scroll.setVerticalScrollBarEnabled(false);
        body = column(); body.setPadding(dp(20),dp(8),dp(20),dp(24)); scroll.addView(body);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        if (tab == 0) renderSearch(); else if (tab == 1) renderLibrary(); else if (tab == 2) renderSources(); else renderDiscovery();
        mini = row(); mini.setTag("mini-player"); mini.setPadding(dp(12),dp(10),dp(8),dp(10));
        GradientDrawable miniBackground = ui.shape(ui.surface,18); miniBackground.setStroke(dp(1),ui.line); mini.setBackground(miniBackground); mini.setElevation(dp(2));
        miniArt = ui.image("note",ui.accent); miniArt.setBackground(ui.shape(ui.tint,8)); miniArt.setClipToOutline(true); miniArt.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
        mini.addView(miniArt,new LinearLayout.LayoutParams(dp(48),dp(48)));
        LinearLayout metadata = column(); metadata.setPadding(dp(12),0,dp(4),0);
        miniTitle = text("",17,INK,true); ellipsize(miniTitle,1); miniStatus = text("",17,MUTED,false); ellipsize(miniStatus,1);
        metadata.addView(miniTitle); metadata.addView(miniStatus); metadata.setOnClickListener(v -> showPlayer()); miniArt.setOnClickListener(v -> showPlayer());
        mini.addView(metadata,new LinearLayout.LayoutParams(0,-2,1));
        miniToggle = ui.iconButton("play","播放",() -> { if (service != null) service.toggle(); }); mini.addView(miniToggle,iconSize());
        mini.addView(ui.iconButton("next","下一首",() -> { if (service != null) service.next(1); }),iconSize());
        LinearLayout.LayoutParams miniParams = new LinearLayout.LayoutParams(-1,-2); miniParams.setMargins(dp(12),dp(6),dp(12),dp(8)); root.addView(mini,miniParams);
        ui.divider(root,0); LinearLayout tabs = row(); tabs.setPadding(dp(8),dp(4),dp(8),dp(6)); tabs.setBackgroundColor(ui.surface);
        String[] names = {"发现","搜索","资料库","音源"}, icons = {"discover","search","library","source"};
        int[] pages = {3,0,1,2};
        for (int i = 0; i < names.length; i++) {
            int selected = pages[i]; LinearLayout item = column(); item.setTag("tab-" + selected); item.setGravity(Gravity.CENTER); item.setMinimumHeight(dp(68));
            int color = tab == selected ? ui.accent : ui.secondary; item.addView(ui.image(icons[i],color),new LinearLayout.LayoutParams(dp(27),dp(27))); gap(item,4);
            TextView caption = ui.text(names[i],16,color,tab == selected); caption.setGravity(Gravity.CENTER); item.addView(caption);
            item.setContentDescription(names[i]); item.setSelected(tab == selected);
            item.setBackground(ui.ripple(Color.TRANSPARENT,12)); item.setOnClickListener(v -> { discoveryRequest++; discoveryLoading = false; tab = selected; libraryDetail = ""; discoveryDetail = ""; render(); });
            tabs.addView(item,new LinearLayout.LayoutParams(0,-2,1));
        }
        root.addView(tabs); setContentView(root); root.requestApplyInsets(); updatePlayer();
    }
    private void showHomeMenu() {
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle("更多")
            .setItems(new String[]{"播放队列","录入歌曲","备份与恢复"},(d,index) -> {
                if (index == 0) showQueue(); else if (index == 1) manualTrack(); else backupMenu();
            }).setNegativeButton("取消",null).create(); showDialog(dialog);
    }
    private void renderSearch() {
        LinearLayout search = row(); search.setPadding(dp(8),0,0,0); search.setBackground(ui.shape(ui.fill,10));
        search.addView(ui.image("search",MUTED),new LinearLayout.LayoutParams(dp(24),dp(24)));
        searchInput = input("歌曲或歌手",false); searchInput.setBackgroundColor(Color.TRANSPARENT); searchInput.setText(query);
        searchInput.setPadding(dp(10),dp(12),0,dp(12)); searchInput.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        searchInput.setOnEditorActionListener((v,action,event) -> {
            if (action == android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH) { doSearch(); return true; } return false;
        });
        searchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence value,int start,int count,int after) { }
            @Override public void onTextChanged(CharSequence value,int start,int before,int count) { }
            @Override public void afterTextChanged(Editable value) {
                query = value.toString();
                if (searchState.loading && !query.trim().equals(searchState.query)) { cancelSearch(); searchStatus = "搜索已取消"; }
                if (clearSearch != null) clearSearch.setVisibility(query.isEmpty() ? View.GONE : View.VISIBLE); renderResults();
            }
        });
        search.addView(searchInput,new LinearLayout.LayoutParams(0,-2,1));
        clearSearch = ui.iconButton("close","清空搜索",() -> searchInput.setText("")); clearSearch.setVisibility(query.isEmpty() ? View.GONE : View.VISIBLE);
        search.addView(clearSearch,iconSize()); body.addView(search); gap(body,12);
        LinearLayout controls = row(); LinearLayout platforms = row(); platforms.setPadding(dp(3),dp(3),dp(3),dp(3)); platforms.setBackground(ui.shape(ui.fill,10));
        for (String source : SearchRepository.SOURCES) {
            String label = source.equals("wy") ? "网易云" : source.equals("tx") ? "QQ" : SearchRepository.name(source);
            Button choice = ui.plain(label,() -> {
                if (searchSource.equals(source)) return;
                if (searchInput != null) query = searchInput.getText().toString();
                cancelSearch(); searchState.reset(); searchSource = source; library.searchSource(source); searchStatus = ""; render();
                if (!query.trim().isEmpty()) doSearch();
            });
            choice.setTextSize(17); choice.setPadding(dp(3),dp(8),dp(3),dp(8)); choice.setContentDescription(SearchRepository.name(source)); choice.setTextColor(INK);
            if (source.equals(searchSource)) { choice.setBackground(ui.ripple(ui.surface,8)); choice.setElevation(dp(1)); }
            else choice.setBackground(ui.ripple(Color.TRANSPARENT,8));
            platforms.addView(choice,new LinearLayout.LayoutParams(0,-2,1));
        }
        body.addView(platforms); gap(body,10);
        controls.addView(text("音乐",22,INK,true),new LinearLayout.LayoutParams(0,-2,1));
        searchButton = ui.plain(searchState.loading ? "取消" : "搜索",() -> {
            if (searchState.loading) { cancelSearch(); searchStatus = "搜索已取消"; renderResults(); } else doSearch();
        }); controls.addView(searchButton); body.addView(controls);
        list = column(); body.addView(list); renderResults();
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
        list.removeAllViews();
        boolean matches = query.trim().equals(searchState.query);
        if (searchState.loading) { list.addView(text("正在搜索…",17,MUTED,false)); gap(list,16); }
        else if (!searchState.error.isEmpty() && matches) { list.addView(text(searchStatus,17,INK,false)); gap(list,12); }
        if (matches && !searchState.tracks.isEmpty()) {
            for (Track track : searchState.tracks) trackCard(list,track);
            if (searchState.hasMore) {
                Button more = ui.plain(searchState.loading ? "正在加载…" : searchState.error.isEmpty() ? "加载更多" : "重试",() -> startSearch(searchState.page + 1));
                more.setEnabled(!searchState.loading); list.addView(more,new LinearLayout.LayoutParams(-1,-2));
            }
        } else if (!searchState.loading && searchState.error.isEmpty()) {
            if (matches && searchState.page > 0) list.addView(ui.empty("search","没有找到歌曲"));
            else {
                List<String> history = library.history();
                if (history.isEmpty()) list.addView(ui.empty("note","搜索音乐"));
                else {
                    gap(list,12); LinearLayout header = row(); header.addView(text("最近搜索",22,INK,true),new LinearLayout.LayoutParams(0,-2,1));
                    header.addView(ui.plain("清空",() -> { library.clearHistory(); renderResults(); })); list.addView(header);
                    for (int i = 0; i < Math.min(6,history.size()); i++) { String value = history.get(i);
                        list.addView(ui.navigationRow("clock",value,"",() -> { searchInput.setText(value); doSearch(); })); ui.divider(list,54);
                    }
                }
            }
        }
        if (matches && searchState.page == 0 && !searchState.loading && !searchState.error.isEmpty()) list.addView(ui.plain("重试",this::doSearch));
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
        LinearLayout item = row(); item.setMinimumHeight(dp(78)); item.setPadding(0,dp(10),0,dp(10)); item.setBackground(ui.ripple(Color.TRANSPARENT,10));
        android.widget.ImageView cover = ui.image("note",ui.accent); cover.setPadding(dp(12),dp(12),dp(12),dp(12)); cover.setBackground(ui.shape(ui.tint,8));
        item.addView(cover,new LinearLayout.LayoutParams(dp(52),dp(52)));
        LinearLayout detail = column(); detail.setPadding(dp(12),0,dp(6),0);
        TextView title = text(track.title(),17,INK,true); ellipsize(title,2); detail.addView(title);
        TextView artist = text(track.artist(),17,MUTED,false); ellipsize(artist,1); detail.addView(artist);
        item.addView(detail,new LinearLayout.LayoutParams(0,-2,1)); detail.setOnClickListener(v -> play(track)); cover.setOnClickListener(v -> play(track)); item.setOnClickListener(v -> play(track));
        String playlist = tab == 1 && !libraryDetail.isEmpty() && !libraryDetail.equals("@favorites") ? libraryDetail : null;
        item.addView(ui.iconButton("more",track.title() + " 的更多操作",() -> trackMenu(track,playlist)),iconSize()); container.addView(item); ui.divider(container,64);
    }
    private void openDiscovery(String key,String title) {
        discoveryRequest++; discoveryLoading = false; discoveryDetail = key; discoveryHeading = title; discoveryTracks.clear(); discoveryError = ""; loadedDiscoveryDetail = ""; render();
    }
    private void renderDiscovery() {
        if (!discoveryDetail.isEmpty()) { renderDiscoveryDetail(); return; }
        LinearLayout hero = column(); hero.setPadding(dp(20),dp(22),dp(20),dp(20)); hero.setBackground(ui.shape(ui.tint,20));
        hero.addView(text("今天想听点什么？",26,INK,true)); gap(hero,8);
        hero.addView(text("热歌、新歌、榜单和专辑，为你继续发现。",17,MUTED,false)); gap(hero,14);
        hero.addView(ui.primary("打开热歌榜  ›",() -> openDiscovery("chart:3778678","热歌榜")));
        body.addView(hero); gap(body,24);
        LinearLayout section = row(); section.addView(text("音乐榜单",22,INK,true),new LinearLayout.LayoutParams(0,-2,1));
        section.addView(ui.plain("全部榜单  ›",() -> openDiscovery("charts","排行榜"))); body.addView(section); gap(body,12);
        LinearLayout rowOne = row(), rowTwo = row();
        discoveryChartTile(rowOne,DiscoveryRepository.CHARTS[0],"热歌精选",ui.tint);
        discoveryChartTile(rowOne,DiscoveryRepository.CHARTS[1],"近期上升",ui.fill);
        discoveryChartTile(rowTwo,DiscoveryRepository.CHARTS[2],"最新发布",ui.fill);
        discoveryChartTile(rowTwo,DiscoveryRepository.CHARTS[3],"原创音乐",ui.tint);
        body.addView(rowOne); gap(body,10); body.addView(rowTwo); gap(body,24);
        LinearLayout albumsHeader = row(); albumsHeader.addView(text("新专辑",22,INK,true),new LinearLayout.LayoutParams(0,-2,1));
        albumsHeader.addView(ui.plain("更多  ›",() -> openDiscovery("albums","新专辑"))); body.addView(albumsHeader); gap(body,12);
        if (albumsLoading) body.addView(text("正在获取新专辑…",17,MUTED,false));
        else if (!albumsError.isEmpty()) { body.addView(text(albumsError,17,MUTED,false)); body.addView(ui.plain("重试",this::retryNewAlbums)); }
        else if (!albumsLoaded) { body.addView(text("正在获取新专辑…",17,MUTED,false)); loadNewAlbums(); }
        else if (newAlbums.isEmpty()) body.addView(text("暂时没有专辑信息",17,MUTED,false));
        else { LinearLayout albums = column(); for (int i = 0; i < Math.min(5,newAlbums.size()); i++) albumRow(albums,newAlbums.get(i)); body.addView(albums); }
        gap(body,24);
        LinearLayout listsHeader = row(); listsHeader.addView(text("我的歌单",22,INK,true),new LinearLayout.LayoutParams(0,-2,1));
        listsHeader.addView(ui.plain("管理  ›",() -> { tab = 1; discoveryDetail = ""; render(); })); body.addView(listsHeader); gap(body,12);
        JSONArray playlists = library.playlists();
        if (playlists.length() == 0) { body.addView(ui.navigationRow("plus","创建你的第一个歌单","",() -> { tab = 1; discoveryDetail = ""; playlistName(null,null); })); }
        else { LinearLayout group = ui.group(); for (int i = 0; i < Math.min(4,playlists.length()); i++) {
            JSONObject playlist = playlists.optJSONObject(i); if (playlist == null) continue; if (group.getChildCount() > 0) ui.divider(group,54);
            JSONArray tracks = playlist.optJSONArray("tracks"); int count = tracks == null ? 0 : tracks.length(); String id = playlist.optString("id");
            group.addView(ui.navigationRow("folder",playlist.optString("name"),count + " 首",() -> showPlaylist(id)));
        } body.addView(group); }
    }
    private void discoveryChartTile(LinearLayout container,DiscoveryRepository.Chart chart,String subtitle,int color) {
        LinearLayout tile = column(); tile.setGravity(Gravity.CENTER_VERTICAL); tile.setPadding(dp(16),dp(15),dp(12),dp(14)); tile.setBackground(ui.ripple(color,14));
        tile.addView(text(chart.name,19,INK,true)); gap(tile,5); TextView hint = text(subtitle,17,MUTED,false); ellipsize(hint,1); tile.addView(hint);
        tile.setOnClickListener(v -> openDiscovery("chart:" + chart.id,chart.name)); LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0,-2,1);
        if (container.getChildCount() > 0) params.leftMargin = dp(10); container.addView(tile,params);
    }
    private void albumRow(LinearLayout container,DiscoveryRepository.Album album) {
        LinearLayout item = row(); item.setMinimumHeight(dp(82)); item.setPadding(0,dp(8),0,dp(8)); item.setBackground(ui.ripple(Color.TRANSPARENT,10));
        android.widget.ImageView cover = ui.image("album",ui.accent); cover.setBackground(ui.shape(ui.fill,8)); cover.setClipToOutline(true);
        item.addView(cover,new LinearLayout.LayoutParams(dp(62),dp(62))); loadDiscoveryCover(album.cover,cover);
        LinearLayout labels = column(); labels.setPadding(dp(12),0,dp(4),0); TextView name = text(album.name,17,INK,true); ellipsize(name,1); labels.addView(name);
        TextView artist = text(album.artist.isEmpty() ? "专辑" : album.artist,17,MUTED,false); ellipsize(artist,1); labels.addView(artist);
        item.addView(labels,new LinearLayout.LayoutParams(0,-2,1)); item.addView(ui.image("chevron",MUTED),new LinearLayout.LayoutParams(dp(22),dp(22)));
        item.setOnClickListener(v -> openDiscovery("album:" + album.id,album.name)); container.addView(item); ui.divider(container,74);
    }
    private void renderDiscoveryDetail() {
        if (discoveryDetail.equals("charts")) {
            body.addView(text("查看各类热门歌曲榜单。",17,MUTED,false)); gap(body,12); LinearLayout group = ui.group();
            for (DiscoveryRepository.Chart chart : DiscoveryRepository.CHARTS) { if (group.getChildCount() > 0) ui.divider(group,54);
                group.addView(ui.navigationRow("chart",chart.name,chart.description,() -> openDiscovery("chart:" + chart.id,chart.name))); } body.addView(group); return;
        }
        if (discoveryDetail.equals("albums")) {
            if (albumsLoading) body.addView(text("正在获取新专辑…",17,MUTED,false));
            else if (!albumsError.isEmpty()) { body.addView(text(albumsError,17,MUTED,false)); body.addView(ui.primary("重试",this::retryNewAlbums)); }
            else if (!albumsLoaded) { body.addView(text("正在获取新专辑…",17,MUTED,false)); loadNewAlbums(); }
            else if (newAlbums.isEmpty()) body.addView(ui.empty("album","暂无专辑"));
            else { LinearLayout group = ui.group(); for (DiscoveryRepository.Album album : newAlbums) albumRow(group,album); body.addView(group); } return;
        }
        if (discoveryDetail.startsWith("chart:") || discoveryDetail.startsWith("album:")) {
            if (discoveryDetail.startsWith("chart:")) body.addView(text("网易云音乐 · 实时榜单",17,MUTED,false));
            else { DiscoveryRepository.Album album = albumById(discoveryDetail.substring(6)); if (album != null) {
                LinearLayout coverBlock = column(); coverBlock.setGravity(Gravity.CENTER); coverBlock.setPadding(dp(20),dp(14),dp(20),dp(22));
                android.widget.ImageView cover = ui.image("album",ui.accent); cover.setBackground(ui.shape(ui.fill,18)); cover.setClipToOutline(true);
                coverBlock.addView(cover,new LinearLayout.LayoutParams(dp(170),dp(170))); loadDiscoveryCover(album.cover,cover);
                gap(coverBlock,12); coverBlock.addView(text(album.artist,18,MUTED,true)); if (!album.date.isEmpty()) coverBlock.addView(text(album.date,17,MUTED,false));
                body.addView(coverBlock);
            } }
            if (discoveryLoading) body.addView(text("正在加载歌曲…",17,MUTED,false));
            else if (!discoveryError.isEmpty()) { body.addView(text(discoveryError,17,MUTED,false)); body.addView(ui.primary("重试",() -> retryDiscoverySongs(discoveryDetail))); }
            else if (loadedDiscoveryDetail.isEmpty()) { body.addView(text("正在加载歌曲…",17,MUTED,false)); loadDiscoverySongs(discoveryDetail); }
            else if (discoveryTracks.isEmpty()) body.addView(ui.empty("note","暂无歌曲"));
            else { body.addView(ui.primary("播放全部",() -> { if (service != null) service.replaceQueue(discoveryTracks); }),new LinearLayout.LayoutParams(-1,-2)); gap(body,12); for (Track track : discoveryTracks) trackCard(body,track); }
        }
    }
    private DiscoveryRepository.Album albumById(String id) { for (DiscoveryRepository.Album album : newAlbums) if (album.id.equals(id)) return album; return null; }
    private void loadNewAlbums() {
        if (albumsLoading) return; albumsLoading = true; albumsError = "";
        worker.execute(() -> { try { List<DiscoveryRepository.Album> result = new DiscoveryRepository().newAlbums(); main.post(() -> { if (!alive) return; newAlbums = result; albumsLoaded = true; albumsLoading = false; albumsError = ""; render(); }); }
            catch (Exception error) { main.post(() -> { if (!alive) return; albumsLoading = false; albumsError = "新专辑加载失败：" + error.getMessage(); render(); }); } });
    }
    private void retryNewAlbums() { loadNewAlbums(); render(); }
    private void retryDiscoverySongs(String key) { loadDiscoverySongs(key); render(); }
    private void loadDiscoverySongs(String key) {
        if (discoveryLoading) return; discoveryLoading = true; discoveryError = ""; discoveryTracks.clear(); long token = ++discoveryRequest;
        worker.execute(() -> { try { DiscoveryRepository repository = new DiscoveryRepository(); List<Track> result = key.startsWith("chart:")
                    ? repository.chartSongs(key.substring(6)) : repository.albumSongs(key.substring(6));
            main.post(() -> { if (!alive || token != discoveryRequest) return; discoveryTracks = result; loadedDiscoveryDetail = key; discoveryLoading = false; discoveryError = ""; render(); }); }
            catch (Exception error) { main.post(() -> { if (!alive || token != discoveryRequest) return; discoveryLoading = false; discoveryError = "歌曲加载失败：" + error.getMessage(); render(); }); } });
    }
    private void loadDiscoveryCover(String url,android.widget.ImageView image) {
        if (url == null || url.isEmpty()) return; CoverLoader loader = new CoverLoader(); discoveryCovers.add(loader);
        loader.load(url,bitmap -> { if (bitmap != null && image.getParent() != null) image.setImageBitmap(bitmap); });
    }
    private void clearDiscoveryCovers() { for (CoverLoader loader : discoveryCovers) loader.cancel(); discoveryCovers.clear(); }
    private void trackMenu(Track track,String playlist) {
        List<String> actions = new ArrayList<>(); actions.add("播放"); actions.add(library.favorite(track) ? "取消收藏" : "收藏"); actions.add("加入队列"); actions.add("加入歌单");
        if (playlist != null) actions.add("从歌单移除");
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle(track.title()).setItems(actions.toArray(new String[0]),(d,index) -> {
            if (index == 0) play(track);
            else if (index == 1) { library.toggleFavorite(track); if (playerPage != null) playerPage.refresh(); else render(); }
            else if (index == 2) { if (service != null) { service.enqueue(track); toast("已加入队列"); } }
            else if (index == 3) choosePlaylist(track);
            else try { library.removeFromPlaylist(playlist,track.key()); render(); } catch (Exception e) { toast(e.getMessage()); }
        }).setNegativeButton("取消",null).create(); showDialog(dialog);
    }
    private void renderLibrary() {
        if (!libraryDetail.isEmpty()) {
            List<Track> tracks = libraryDetail.equals("@favorites") ? library.tracks("favorites") : library.playlistTracks(libraryDetail);
            if (!tracks.isEmpty()) {
                body.addView(ui.primary("播放全部",() -> { if (service != null) service.replaceQueue(tracks); }),new LinearLayout.LayoutParams(-1,-2)); gap(body,16);
                for (Track track : tracks) trackCard(body,track);
            } else body.addView(ui.empty("note","暂无歌曲"));
            return;
        }
        LinearLayout shortcuts = ui.group(); shortcuts.addView(ui.navigationRow("heart","收藏",String.valueOf(library.tracks("favorites").size()),() -> { libraryDetail = "@favorites"; render(); }));
        ui.divider(shortcuts,54); shortcuts.addView(ui.navigationRow("queue","播放队列",service == null ? "" : String.valueOf(service.queue.size()),this::showQueue));
        ui.divider(shortcuts,54); shortcuts.addView(ui.navigationRow("backup","备份与恢复","",this::backupMenu)); body.addView(shortcuts); gap(body,24);
        LinearLayout section = row(); section.addView(text("歌单",22,INK,true),new LinearLayout.LayoutParams(0,-2,1));
        body.addView(section); gap(body,12);
        JSONArray lists = library.playlists(); LinearLayout group = ui.group();
        for (int i = 0; i < lists.length(); i++) {
            JSONObject value = lists.optJSONObject(i); if (value == null) continue;
            if (group.getChildCount() > 0) ui.divider(group,54);
            int count = value.optJSONArray("tracks") == null ? 0 : value.optJSONArray("tracks").length();
            group.addView(ui.navigationRow("folder",value.optString("name"),count + " 首",() -> showPlaylist(value.optString("id"))));
        }
        body.addView(lists.length() == 0 ? ui.empty("folder","暂无歌单") : group);
    }
    private void playlistName(String id, Track add) {
        EditText name = input("歌单名称",false);
        JSONObject existing = id == null ? null : library.playlist(id); if (existing != null) name.setText(existing.optString("name"));
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle(id == null ? "新建歌单" : "重命名歌单").setView(name)
                .setNegativeButton("取消",null).setPositiveButton("保存",null).create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            try {
                if (id == null) { String created = library.createPlaylist(name.getText().toString()); if (add != null) library.addToPlaylist(created,add); }
                else library.renamePlaylist(id,name.getText().toString());
                dialog.dismiss(); if (playerPage != null) playerPage.refresh(); else render();
            } catch (Exception e) { name.setError(e.getMessage()); }
        })); dialog.show();
    }
    private void choosePlaylist(Track track) {
        JSONArray lists = library.playlists(); String[] names = new String[lists.length() + 1];
        for (int i = 0; i < lists.length(); i++) names[i] = lists.optJSONObject(i).optString("name");
        names[lists.length()] = "新建歌单";
        new AlertDialog.Builder(this).setTitle("加入歌单").setItems(names,(dialog,index) -> {
            if (index == lists.length()) { playlistName(null,track); return; }
            try { boolean added = library.addToPlaylist(lists.optJSONObject(index).optString("id"),track); toast(added ? "已加入歌单" : "歌单里已有这首歌"); }
            catch (Exception e) { toast(e.getMessage()); }
        }).setNegativeButton("取消",null).show();
    }
    private void showPlaylist(String id) {
        if (library.playlist(id) == null) return;
        libraryDetail = id; tab = 1; playerOpen = false; render();
    }
    private void managePlaylist(String id) {
        new AlertDialog.Builder(this).setTitle("歌单管理").setItems(new String[]{"重命名","删除歌单"},(dialog,index) -> {
            if (index == 0) playlistName(id,null);
            else new AlertDialog.Builder(this).setTitle("删除歌单？").setMessage("收藏和其他歌单中的歌曲会保留。")
                    .setNegativeButton("取消",null).setPositiveButton("删除",(d,w) -> { library.deletePlaylist(id); render(); }).show();
        }).show();
    }
    private void backupMenu() {
        new AlertDialog.Builder(this).setTitle("备份与恢复").setItems(new String[]{"导出收藏、歌单和队列","导出数据与音源脚本","从备份合并恢复"},(dialog,index) -> {
            if (index == 2) startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE),103);
            else if (index == 1) new AlertDialog.Builder(this).setTitle("备份音源脚本")
                    .setMessage("脚本可能含音源提供方的令牌或私人配置。备份以明文 JSON 保存，请存放在可信位置。")
                    .setNegativeButton("取消",null).setPositiveButton("继续",(d,w) -> exportBackup(true)).show();
            else exportBackup(false);
        }).show();
    }
    private void exportBackup(boolean scripts) {
        worker.execute(() -> {
            try {
                String text = library.exportBackup(scripts);
                main.post(() -> { if (!alive) return; exportText = text;
                    startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/json").addCategory(Intent.CATEGORY_OPENABLE)
                            .putExtra(Intent.EXTRA_TITLE,"xyu-music-backup.json"),102); });
            } catch (Exception e) { main.post(() -> { if (alive) toast("备份失败：" + e.getMessage()); }); }
        });
    }
    private String readDocument(Uri uri,int max) throws Exception {
        try (InputStream input = getContentResolver().openInputStream(uri)) {
            if (input == null) throw new Exception("无法读取文件");
            ByteArrayOutputStream out = new ByteArrayOutputStream(); byte[] buffer = new byte[8192]; int count;
            while ((count = input.read(buffer)) != -1) { if (out.size() + count > max) throw new Exception("文件过大"); out.write(buffer,0,count); }
            return out.toString(StandardCharsets.UTF_8.name());
        }
    }
    private void confirmRestore(BackupData data) {
        boolean[] scripts = {false};
        LinearLayout summary = column(); summary.setPadding(dp(20),dp(12),dp(20),dp(12));
        summary.addView(text(data.summary(),17,INK,false));
        if (data.sources.length() > 0) {
            android.widget.CheckBox check = new android.widget.CheckBox(this); check.setText("导入音源脚本"); check.setTextSize(17);
            check.setOnCheckedChangeListener((view,checked) -> scripts[0] = checked); summary.addView(check);
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(this).setTitle("合并恢复备份").setView(summary);
        builder.setNegativeButton("取消",null).setPositiveButton("恢复",(dialog,which) -> {
            worker.execute(() -> {
                try { library.restoreBackup(data,scripts[0]); main.post(() -> {
                    if (!alive) return; if (service != null) service.reloadLibrary(); toast("备份已合并恢复"); render();
                }); } catch (Exception e) { main.post(() -> { if (alive) toast("恢复失败：" + e.getMessage()); }); }
            });
        }).show();
    }
    private void renderSources() {
        LinearLayout imports = row(); imports.addView(ui.primary("导入文件",() -> startActivityForResult(
                new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE),100)),new LinearLayout.LayoutParams(0,-2,1));
        LinearLayout.LayoutParams url = new LinearLayout.LayoutParams(0,-2,1); url.leftMargin = dp(12);
        imports.addView(button("导入网址",this::importUrl),url); body.addView(imports); gap(body,24);
        LinearLayout settings = ui.group(); settings.addView(ui.navigationRow("note","音质",library.quality(),() -> new AlertDialog.Builder(this)
                .setTitle("音质").setItems(new String[]{"128k","320k","flac","flac24bit"},(d,i) -> {
                    library.quality(new String[]{"128k","320k","flac","flac24bit"}[i]); render(); }).show()));
        body.addView(settings); gap(body,24); body.addView(text("已导入",22,INK,true)); gap(body,12);
        JSONArray values = library.sources(); LinearLayout group = ui.group();
        if (values.length() == 0) { body.addView(ui.empty("source","暂无音源")); return; }
        for (int i = 0; i < values.length(); i++) {
            JSONObject source = values.optJSONObject(i); if (source == null) continue;
            boolean active = library.activeId().equals(source.optString("id"));
            if (group.getChildCount() > 0) ui.divider(group,54);
            String state = active ? service != null && service.runtime.ready ? "已启用" : "已选择" : "";
            group.addView(ui.navigationRow("source",source.optString("name"),state,() -> sourceMenu(source,active)));
        }
        body.addView(group);
        if (service != null && !library.activeId().isEmpty() && !service.runtime.ready) {
            gap(body,16); body.addView(text(service.runtime.status,17,INK,false));
        }
        if (service != null && !service.runtime.update.isEmpty()) { gap(body,16); body.addView(button("查看更新",() -> showDialog(new AlertDialog.Builder(this).setTitle("音源更新").setMessage(service.runtime.update).setPositiveButton("关闭",null).create()))); }
    }
    private void sourceMenu(JSONObject source,boolean active) {
        String[] actions = active ? new String[]{"重新启用","停用","详情"} : new String[]{"启用","详情","删除"};
        showDialog(new AlertDialog.Builder(this).setTitle(source.optString("name")).setItems(actions,(dialog,index) -> {
            if (index == 0) { if (service != null) { service.activate(source); render(); } }
            else if (active && index == 1) { if (service != null) service.activate(null); render(); }
            else if (active || index == 1) {
                StringBuilder info = new StringBuilder(); String version = source.optString("version"), author = source.optString("author");
                if (!version.isEmpty()) info.append("版本 ").append(version); if (!author.isEmpty()) info.append("\n").append(author);
                if (active && service != null && service.runtime.ready) { Iterator<String> keys = service.runtime.capabilities.keys();
                    while (keys.hasNext()) { String key = keys.next(); info.append("\n").append(SearchRepository.name(key)); }
                }
                if (info.length() == 0) info.append(source.optString("name"));
                showDialog(new AlertDialog.Builder(this).setTitle("音源详情").setMessage(info.toString().trim()).setPositiveButton("关闭",null).create());
            } else showDialog(new AlertDialog.Builder(this).setTitle("删除音源").setMessage(source.optString("name"))
                    .setNegativeButton("取消",null).setPositiveButton("删除",(d,w) -> { library.removeSource(source.optString("id")); render(); }).create());
        }).setNegativeButton("取消",null).create());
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
        if (result != RESULT_OK || data == null || data.getData() == null) { if (request == 102) exportText = null; return; }
        Uri uri = data.getData();
        if (request == 102) {
            String text = exportText; exportText = null;
            if (text == null) { toast("备份已过期，请重新导出"); return; }
            worker.execute(() -> {
                try (java.io.OutputStream output = getContentResolver().openOutputStream(uri,"wt")) {
                    if (output == null) throw new Exception("无法写入文件"); output.write(text.getBytes(StandardCharsets.UTF_8));
                    main.post(() -> { if (alive) toast("备份已保存"); });
                } catch (Exception e) { main.post(() -> { if (alive) toast("备份失败：" + e.getMessage()); }); }
            }); return;
        }
        if (request == 103) {
            worker.execute(() -> {
                try { BackupData backup = BackupData.parse(readDocument(uri,BackupData.MAX_BYTES)); main.post(() -> { if (alive) confirmRestore(backup); }); }
                catch (Exception e) { main.post(() -> { if (alive) toast("备份无效：" + e.getMessage()); }); }
            }); return;
        }
        if (request == 100) worker.execute(() -> {
            try { String script = readDocument(uri,2 * 1024 * 1024); main.post(() -> { if (alive) confirmImport(script); }); }
            catch (Exception e) { main.post(() -> { if (alive) toast("导入失败：" + e.getMessage()); }); }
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
        if (!service.runtime.ready) { toast("请先启用音源"); return; }
        if (!service.runtime.supports(track.source,"musicUrl")) { toast("当前音源不支持 " + SearchRepository.name(track.source)); return; }
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},101);
        service.play(track); updatePlayer();
    }
    private void showQueue() {
        if (service == null) return;
        LinearLayout values = column(); values.setPadding(dp(20),dp(8),dp(12),dp(20)); ScrollView scroll = new ScrollView(this); scroll.addView(values);
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle("播放队列").setView(scroll).setPositiveButton("关闭",null).create();
        if (service.queue.isEmpty()) values.addView(ui.empty("queue","暂无歌曲"));
        for (int i = 0; i < service.queue.size(); i++) {
            int index = i; Track track = service.queue.get(i); LinearLayout item = row(); item.setMinimumHeight(dp(72)); LinearLayout labels = column();
            TextView title = text(track.title(),17,INK,true); ellipsize(title,2); TextView artist = text(track.artist(),17,MUTED,false); ellipsize(artist,1); labels.addView(title); labels.addView(artist);
            item.addView(labels,new LinearLayout.LayoutParams(0,-2,1)); labels.setOnClickListener(v -> { play(track); dialog.dismiss(); });
            item.addView(ui.iconButton("close","移除 " + track.title(),() -> { service.remove(index); dialog.dismiss(); showQueue(); }),iconSize()); values.addView(item); ui.divider(values,0);
        }
        showDialog(dialog);
    }
    void showPlayer() {
        if (service == null || service.current == null) { toast("先选一首歌吧"); return; }
        playerOpen = true; render();
    }
    private void updatePlayer() {
        if (service == null) return;
        if (playerPage != null) { playerPage.refresh(); return; }
        if (miniTitle == null || mini == null) return;
        mini.setVisibility(service.current == null ? View.GONE : View.VISIBLE);
        if (service.current == null) return;
        miniTitle.setText(service.current.title());
        boolean notice = service.resolving() || service.player.getPlayerError() != null || service.player.getMediaItemCount() == 0;
        String subtitle = notice ? service.message : service.current.artist(); miniStatus.setText(subtitle); miniStatus.setVisibility(subtitle.isEmpty() ? View.GONE : View.VISIBLE);
        String action = service.resolving() ? "取消解析" : service.player.isPlaying() ? "暂停" : "播放";
        miniToggle.setImageDrawable(ui.icon(service.resolving() ? "close" : service.player.isPlaying() ? "pause" : "play",INK)); miniToggle.setContentDescription(action); miniToggle.setTooltipText(action);
        String key = service.current.key() + "\n" + service.coverUrl;
        if (!key.equals(miniCoverKey)) {
            miniCoverKey = key; miniArt.setImageDrawable(ui.icon("note",ui.accent));
            miniArt.setPadding(dp(10),dp(10),dp(10),dp(10));
            miniCover.load(service.coverUrl,bitmap -> { if (bitmap != null) { miniArt.setPadding(0,0,0,0); miniArt.setImageBitmap(bitmap); } });
        }
    }
    @Override public void changed() {
        updatePlayer();
        if (playerPage != null) return;
        if (tab == 2 && body != null) { body.removeAllViews(); renderSources(); }
    }
}
