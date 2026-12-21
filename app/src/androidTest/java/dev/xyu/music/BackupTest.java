package dev.xyu.music;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.Collections;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class BackupTest {
    private android.content.Context context;
    private Library library;
    @Before public void setup() {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        context.getSharedPreferences("library",0).edit().clear().commit(); library = new Library(context);
    }
    @After public void clean() { context.getSharedPreferences("library",0).edit().clear().commit(); }
    private Track track(String id) throws Exception { return new Track("wy",new JSONObject().put("songmid",id).put("name","歌曲 " + id).put("singer","歌手")); }
    private void fixture() throws Exception {
        Track song = track("one"); library.toggleFavorite(song); library.saveTracks("queue",Collections.singletonList(song));
        String id = library.createPlaylist("通勤"); library.addToPlaylist(id,song); library.playMode("shuffle");
        library.importSource("/**\n * @name 测试备份音源\n */\nlx.send('inited',{});");
    }
    @Test public void exportsAndRestoresFavoritesPlaylistsQueueAndMode() throws Exception {
        fixture(); String backup = library.exportBackup(false); assertFalse(new JSONObject(backup).has("sources"));
        context.getSharedPreferences("library",0).edit().clear().commit();
        library.restoreBackup(BackupData.parse(backup),false);
        assertEquals("one",library.tracks("favorites").get(0).info.getString("songmid"));
        assertEquals(1,library.tracks("queue").size()); assertEquals("shuffle",library.playMode());
        JSONObject list = library.playlists().getJSONObject(0); assertEquals("通勤",list.getString("name"));
        assertEquals(1,library.playlistTracks(list.getString("id")).size()); assertEquals(0,library.sources().length());
    }
    @Test public void repeatedRestoreMergesSameNameListsAndKeepsExistingSongs() throws Exception {
        fixture(); BackupData backup = BackupData.parse(library.exportBackup(false));
        Track second = track("two"); library.toggleFavorite(second); String id = library.playlists().getJSONObject(0).getString("id");
        library.addToPlaylist(id,second); library.restoreBackup(backup,false); library.restoreBackup(backup,false);
        assertEquals(2,library.tracks("favorites").size()); assertEquals(1,library.playlists().length()); assertEquals(2,library.playlistTracks(id).size());
    }
    @Test public void importedSourcesRequireOptInAndRemainDisabled() throws Exception {
        fixture(); BackupData backup = BackupData.parse(library.exportBackup(true));
        context.getSharedPreferences("library",0).edit().clear().commit();
        library.restoreBackup(backup,false); assertEquals(0,library.sources().length());
        library.restoreBackup(backup,true); library.restoreBackup(backup,true);
        assertEquals(1,library.sources().length()); assertNull(library.activeSource());
    }
    @Test public void invalidBackupCannotMutateExistingLibrary() throws Exception {
        fixture(); String before = library.exportBackup(false); JSONObject invalid = new JSONObject(before);
        invalid.getJSONArray("favorites").getJSONObject(0).getJSONObject("info").put("name", "");
        try { library.restoreBackup(BackupData.parse(invalid.toString()),true); fail(); } catch (Exception expected) { assertTrue(expected.getMessage().contains("无效")); }
        assertEquals("one",library.tracks("favorites").get(0).info.getString("songmid")); assertEquals(1,library.sources().length());
        try { BackupData.parse("{\"format\":\"xyu-music-backup\",\"version\":99}"); fail(); } catch (Exception expected) { assertTrue(expected.getMessage().contains("版本")); }
    }
    @Test public void playlistRenameRemoveAndDeleteKeepFavorites() throws Exception {
        Track song = track("one"); library.toggleFavorite(song); String id = library.createPlaylist("旧名");
        assertTrue(library.addToPlaylist(id,song)); assertFalse(library.addToPlaylist(id,song));
        library.renamePlaylist(id,"新名"); assertEquals("新名",library.playlist(id).getString("name"));
        library.removeFromPlaylist(id,song.key()); assertTrue(library.playlistTracks(id).isEmpty());
        library.deletePlaylist(id); assertNull(library.playlist(id)); assertTrue(library.favorite(song));
    }
    @Test public void playModePersistsAndRejectsUnknownMode() {
        library.playMode("loop"); library.playMode("invalid"); assertEquals("loop",new Library(context).playMode());
    }
}
