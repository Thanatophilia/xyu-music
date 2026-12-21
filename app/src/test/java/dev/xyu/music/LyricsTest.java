package dev.xyu.music;

import org.junit.Test;
import java.util.List;
import static org.junit.Assert.*;

public class LyricsTest {
    @Test public void parsesRepeatedTimestampsFractionsAndOffset() {
        List<Lyrics.Line> lines = Lyrics.parse("[offset:-100]\n[00:02.12][00:04.123]重复\n[00:01]开始\n[ar:歌手]");
        assertEquals(3, lines.size());
        assertEquals(900, lines.get(0).time);
        assertEquals(2020, lines.get(1).time);
        assertEquals(4023, lines.get(2).time);
        assertEquals("重复", lines.get(2).text);
    }
    @Test public void synchronizesBeforeBetweenAndAfterLines() {
        List<Lyrics.Line> lines = Lyrics.parse("[00:01]一\n[00:03]二");
        assertEquals(-1, Lyrics.current(lines, 999));
        assertEquals(0, Lyrics.current(lines, 1000));
        assertEquals(0, Lyrics.current(lines, 2999));
        assertEquals(1, Lyrics.current(lines, 3000));
        assertEquals(1, Lyrics.current(lines, 9999));
        assertEquals(-1, Lyrics.current(Lyrics.parse("无时间戳"), 1));
    }
}
