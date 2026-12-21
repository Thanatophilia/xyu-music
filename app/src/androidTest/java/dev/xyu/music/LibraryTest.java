package dev.xyu.music;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.json.JSONObject;
import java.util.Collections;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class LibraryTest {
    @Test public void sourceMetadataAndActiveSelectionPersist() throws Exception {
        Library library = new Library(InstrumentationRegistry.getInstrumentation().getTargetContext());
        JSONObject source = library.importSource("/**\n * @name 测试音乐源\n * @version 1.0\n */\n");
        assertEquals("测试音乐源", source.getString("name"));
        library.setActive(source.getString("id"));
        assertEquals("1.0", library.activeSource().getString("version"));
        library.removeSource(source.getString("id")); assertNull(library.activeSource());
    }
    @Test public void rejectsNonSourceFiles() {
        Library library = new Library(InstrumentationRegistry.getInstrumentation().getTargetContext());
        try { library.importSource("<html>not javascript</html>"); fail("应该拒绝非音源文件"); }
        catch (Exception expected) { assertTrue(expected.getMessage().contains("头部")); }
    }
    @Test public void favoritesUsePlatformAndIdAndQueuePersists() throws Exception {
        Library library = new Library(InstrumentationRegistry.getInstrumentation().getTargetContext());
        Track track = new Track("wy", new JSONObject().put("songmid", "fixture-1").put("name", "测试"));
        library.toggleFavorite(track); assertTrue(library.favorite(track));
        library.toggleFavorite(track); assertFalse(library.favorite(track));
        library.saveTracks("test-queue", Collections.singletonList(track));
        assertEquals(track.key(), library.tracks("test-queue").get(0).key());
    }

    @Test public void searchHistoryIsDeduplicatedAndBoundedAndPlatformPersists() {
        Library library = new Library(InstrumentationRegistry.getInstrumentation().getTargetContext());
        library.clearHistory();
        for (int i = 0; i < 15; i++) library.rememberSearch("query-" + i);
        library.rememberSearch(" query-10 ");
        assertEquals(12,library.history().size()); assertEquals("query-10",library.history().get(0));
        assertEquals(1,java.util.Collections.frequency(library.history(),"query-10"));
        library.searchSource("tx"); assertEquals("tx",library.searchSource());
        library.searchSource("invalid"); assertEquals("tx",library.searchSource());
        library.searchSource("wy"); library.clearHistory(); assertTrue(library.history().isEmpty());
    }
}
