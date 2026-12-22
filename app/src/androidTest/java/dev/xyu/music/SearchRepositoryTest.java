package dev.xyu.music;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import okhttp3.Call;
import okhttp3.HttpUrl;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.util.Arrays;
import java.util.Collections;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class SearchRepositoryTest {
    private JSONObject json(String value) throws Exception { return new JSONObject(value); }
    private JSONObject qq() throws Exception {
        return json("{\"code\":0,\"req\":{\"code\":0,\"data\":{\"meta\":{\"sum\":61},\"body\":{\"song\":{\"list\":[{\"id\":42,\"mid\":\"song-mid\",\"title\":\"测试 &amp; 歌曲\",\"interval\":125,\"singer\":[{\"name\":\"甲\"},{\"name\":\"乙\"}],\"album\":{\"mid\":\"album-mid\",\"name\":\"专辑\"},\"file\":{\"media_mid\":\"media-mid\",\"size_128mp3\":1024,\"size_320mp3\":2048,\"size_flac\":4096}}]}}}}}");
    }
    private JSONObject kg() throws Exception {
        return json("{\"status\":1,\"errcode\":0,\"data\":{\"total\":1,\"info\":[{\"audio_id\":7,\"hash\":\"abc123\",\"songname\":\"歌\",\"singername\":\"歌手\",\"duration\":65,\"album_id\":\"9\",\"filesize\":1000,\"320hash\":\"def456\",\"320filesize\":2000,\"sqhash\":\"aaa999\",\"sqfilesize\":4000,\"trans_param\":{\"union_cover\":\"https://example.com/{size}/cover.jpg\"}}]}}");
    }
    @Test public void qqKeepsSongMediaAndAlbumMids() throws Exception {
        SearchRepository.Page page = SearchRepository.parse("tx",qq(),1); Track track = page.tracks.get(0);
        assertEquals("song-mid",track.info.getString("songmid")); assertEquals(42,track.info.getInt("songId"));
        assertEquals("media-mid",track.info.getString("strMediaMid")); assertEquals("album-mid",track.info.getString("albumId"));
        assertEquals("测试 & 歌曲",track.title()); assertEquals("甲 / 乙",track.artist());
        assertEquals("02:05",track.info.getString("interval")); assertEquals(3,track.info.getJSONArray("types").length());
        assertTrue(page.hasMore); assertEquals(61,page.total);
    }
    @Test public void kugouKeepsHashesForEachQuality() throws Exception {
        Track track = SearchRepository.parse("kg",kg(),1).tracks.get(0);
        assertEquals("ABC123",track.info.getString("hash")); assertEquals(7,track.info.getInt("songmid"));
        assertEquals("DEF456",track.info.getJSONObject("_types").getJSONObject("320k").getString("hash"));
        assertEquals("AAA999",track.info.getJSONObject("_types").getJSONObject("flac").getString("hash"));
        assertEquals("https://example.com/400/cover.jpg",track.info.getString("img"));
        assertEquals("kg:7:ABC123",track.key());
    }
    @Test public void kuwoRemovesMusicPrefixAndReadsQualitys() throws Exception {
        JSONObject body = json("{\"TOTAL\":\"1\",\"SHOW\":\"1\",\"abslist\":[{\"MUSICRID\":\"MUSIC_123\",\"SONGNAME\":\"测试\",\"ARTIST\":\"甲&乙\",\"DURATION\":\"90\",\"N_MINFO\":\"level:p,bitrate:320,format:mp3,size:3.1Mb;level:ff,bitrate:2000,format:flac,size:20Mb\"}]}");
        Track track = SearchRepository.parse("kw",body,1).tracks.get(0);
        assertEquals("123",track.info.getString("songmid")); assertEquals("甲 / 乙",track.artist());
        assertTrue(track.info.getJSONObject("_types").has("flac")); assertEquals("01:30",track.info.getString("interval"));
    }
    @Test public void neteaseKeepsNumericSongAndAlbumIds() throws Exception {
        JSONObject body = json("{\"code\":200,\"result\":{\"songCount\":1,\"songs\":[{\"id\":11,\"name\":\"歌曲\",\"duration\":125000,\"artists\":[{\"name\":\"歌手\"}],\"album\":{\"id\":22,\"name\":\"专辑\"}}]}}");
        Track track = SearchRepository.parse("wy",body,1).tracks.get(0);
        assertEquals(11,track.info.getInt("songmid")); assertEquals(22,track.info.getInt("albumId")); assertEquals("02:05",track.info.getString("interval"));
    }
    @Test public void discoveryParsesChartTracksAndNewAlbumMetadata() throws Exception {
        JSONObject chart = json("{\"playlist\":{\"tracks\":[{\"id\":11,\"name\":\"热歌\",\"dt\":125000,\"ar\":[{\"name\":\"歌手\"}],\"al\":{\"id\":22,\"name\":\"专辑\",\"picUrl\":\"https://example.com/cover.jpg\"}}]}}");
        Track track = DiscoveryRepository.parseTracks(chart).get(0);
        assertEquals("热歌",track.title()); assertEquals("歌手",track.artist()); assertEquals(22,track.info.getInt("albumId"));
        assertEquals("https://example.com/cover.jpg",track.info.getString("img")); assertEquals("02:05",track.info.getString("interval"));
        String page = "<textarea id=\"song-list-pre-data\">[{\"id\":12,\"name\":\"页面曲目\",\"dt\":65000,\"ar\":[{\"name\":\"歌手\"}],\"al\":{\"id\":23,\"name\":\"专辑\"}}]</textarea>";
        assertEquals("页面曲目",DiscoveryRepository.parseEmbeddedSongs(page).get(0).title());
        JSONObject albums = json("{\"albums\":[{\"id\":22,\"name\":\"专辑\",\"picUrl\":\"https://example.com/cover.jpg\",\"publishTime\":1234,\"artists\":[{\"name\":\"歌手甲\"},{\"name\":\"歌手乙\"}]}]}");
        DiscoveryRepository.Album album = DiscoveryRepository.parseAlbums(albums).get(0);
        assertEquals("22",album.id); assertEquals("专辑",album.name); assertEquals("歌手甲 / 歌手乙",album.artist);
        assertEquals("https://example.com/cover.jpg",album.cover);
    }
    @Test public void emptyResultsAreSuccessfulButMalformedResultsFail() throws Exception {
        assertTrue(SearchRepository.parse("wy",json("{\"code\":200,\"result\":{\"songCount\":0}}"),1).tracks.isEmpty());
        try { SearchRepository.parse("tx",json("{\"code\":0}"),1); fail(); } catch (Exception expected) { assertTrue(expected.getMessage().contains("暂不可用")); }
        try { SearchRepository.parse("kg",json("{\"status\":1,\"errcode\":0,\"data\":{\"total\":10}}"),1); fail(); }
        catch (Exception expected) { assertTrue(expected.getMessage().contains("列表")); }
    }
    @Test public void serviceErrorsAreNotReportedAsEmptyResults() throws Exception {
        try { SearchRepository.parse("wy",json("{\"code\":403}"),1); fail(); } catch (Exception expected) { assertTrue(expected.getMessage().contains("403")); }
        try { SearchRepository.parse("kw",json("{\"TOTAL\":\"100\",\"SHOW\":\"0\"}"),1); fail(); }
        catch (Exception expected) { assertTrue(expected.getMessage().contains("暂不可用")); }
    }
    @Test public void requestsUsePlatformPaginationAndEncodedQuery() throws Exception {
        String query = "甲&乙 + 歌曲";
        assertEquals(30,SearchRepository.searchOptions("wy",query,2).getJSONObject("form").getInt("offset"));
        assertEquals(2,SearchRepository.searchOptions("tx",query,2).getJSONObject("body").getJSONObject("req").getJSONObject("param").getInt("page_num"));
        HttpUrl kg = HttpUrl.get(SearchRepository.searchUrl("kg",query,2));
        assertEquals(query,kg.queryParameter("keyword")); assertEquals("2",kg.queryParameter("page"));
        HttpUrl kw = HttpUrl.get(SearchRepository.searchUrl("kw",query,2));
        assertEquals(query,kw.queryParameter("all")); assertEquals("1",kw.queryParameter("pn"));
    }
    @Test public void cancelledRepositoryNeverStartsNetworkRequest() throws Exception {
        SearchRepository repository = new SearchRepository((url,options) -> { throw new AssertionError("取消后不应创建请求"); });
        repository.cancel();
        try { repository.search("wy","test",1); fail(); } catch (java.io.InterruptedIOException expected) { assertTrue(expected.getMessage().contains("取消")); }
    }
    @Test public void cancellingInFlightSearchStopsTheCall() throws Exception {
        try (java.net.ServerSocket server = new java.net.ServerSocket(0)) {
            server.setSoTimeout(10000); CountDownLatch accepted = new CountDownLatch(1), finished = new CountDownLatch(1);
            AtomicReference<Call> call = new AtomicReference<>(); AtomicReference<Exception> failure = new AtomicReference<>();
            SearchRepository repository = new SearchRepository((url,options) -> {
                Call value = HttpTools.call("http://127.0.0.1:" + server.getLocalPort(),options); call.set(value); return value;
            });
            Thread listener = new Thread(() -> {
                try (java.net.Socket socket = server.accept()) {
                    accepted.countDown(); socket.setSoTimeout(10000);
                    while (socket.getInputStream().read() != -1) { }
                } catch (Exception ignored) { }
            }); listener.start();
            Thread search = new Thread(() -> { try { repository.search("wy","test",1); } catch (Exception e) { failure.set(e); } finally { finished.countDown(); } }); search.start();
            assertTrue(accepted.await(5,TimeUnit.SECONDS)); repository.cancel();
            assertTrue(finished.await(5,TimeUnit.SECONDS)); assertTrue(call.get().isCanceled()); assertNotNull(failure.get()); listener.join(1000);
        }
    }
    @Test public void stalePlatformResponsesCannotReplaceCurrentSearch() throws Exception {
        SearchState state = new SearchState(); long old = state.begin("tx","歌",1), current = state.begin("kg","歌",1);
        assertFalse(state.complete(old,SearchRepository.parse("tx",qq(),1)));
        assertTrue(state.complete(current,SearchRepository.parse("kg",kg(),1)));
        assertEquals("kg",state.tracks.get(0).source); assertFalse(state.fail(old,"旧错误"));
    }
    @Test public void paginationDeduplicatesAndFailurePreservesLoadedSongs() throws Exception {
        Track track = SearchRepository.parse("kg",kg(),1).tracks.get(0);
        SearchState state = new SearchState(); long first = state.begin("kg","歌",1);
        assertTrue(state.complete(first,new SearchRepository.Page(Collections.singletonList(track),1,90,true)));
        long second = state.begin("kg","歌",2); assertTrue(state.fail(second,"网络失败"));
        assertEquals(1,state.page); assertEquals(1,state.tracks.size()); assertTrue(state.hasMore);
        Track variant = new Track("kg",new JSONObject(track.info.toString()).put("hash","other"));
        long retry = state.begin("kg","歌",2);
        assertTrue(state.complete(retry,new SearchRepository.Page(Arrays.asList(track,variant),2,90,true)));
        assertEquals(2,state.tracks.size()); assertEquals(2,state.page);
        long cancelled = state.begin("kg","歌",3); state.cancel();
        assertFalse(state.complete(cancelled,new SearchRepository.Page(Collections.emptyList(),3,90,false)));
    }
    @Test public void pluginReceivesMediaMidAndSelectedQualityHash() throws Exception {
        JSONObject source = new JSONObject().put("name","搜索接口测试").put("rawScript",
                "lx.on('request',async({source,info})=>source==='tx'?info.musicInfo.strMediaMid:info.musicInfo._types[info.type].hash);"
                + "lx.send('inited',{sources:{tx:{actions:['musicUrl'],qualitys:['320k']},kg:{actions:['musicUrl'],qualitys:['320k']}}});");
        CountDownLatch ready = new CountDownLatch(1); AtomicReference<SourceRuntime> holder = new AtomicReference<>();
        android.app.Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
        instrumentation.runOnMainSync(() -> {
            SourceRuntime runtime = new SourceRuntime(instrumentation.getTargetContext(),() -> { if (holder.get().ready) ready.countDown(); });
            holder.set(runtime); runtime.load(source);
        });
        try {
            assertTrue(ready.await(15,TimeUnit.SECONDS));
            for (String platform : new String[]{"tx","kg"}) {
                Track track = SearchRepository.parse(platform,platform.equals("tx") ? qq() : kg(),1).tracks.get(0);
                JSONObject info = new JSONObject().put("musicInfo",track.info).put("type","320k");
                CountDownLatch completed = new CountDownLatch(1); AtomicReference<Object> result = new AtomicReference<>(); AtomicReference<String> error = new AtomicReference<>();
                instrumentation.runOnMainSync(() -> holder.get().request(platform,"musicUrl",info,(value,failure) -> { result.set(value); error.set(failure); completed.countDown(); }));
                assertTrue(completed.await(5,TimeUnit.SECONDS)); assertNull(error.get()); assertEquals(platform.equals("tx") ? "media-mid" : "DEF456",result.get());
            }
        } finally { instrumentation.runOnMainSync(() -> holder.get().close()); }
    }
}
