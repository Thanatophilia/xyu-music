package dev.xyu.music;

import org.junit.Test;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import static org.junit.Assert.*;

public class PlayOrderTest {
    private final List<String> keys = Arrays.asList("a","b","c","d");
    @Test public void sequenceStopsAtEndAndManualNextStillWorks() {
        PlayOrder order = new PlayOrder();
        assertEquals("b",order.next(keys,"a",1,true,"sequence"));
        assertNull(order.next(keys,"d",1,true,"sequence"));
        assertEquals("a",order.next(keys,"d",1,false,"sequence"));
        assertEquals("d",order.next(keys,"a",-1,false,"sequence"));
        assertNull(order.next(Collections.emptyList(),null,1,true,"loop"));
    }
    @Test public void loopWrapsAndSingleAllowsManualSkip() {
        PlayOrder order = new PlayOrder();
        assertEquals("a",order.next(keys,"d",1,true,"loop"));
        assertEquals("b",order.next(keys,"b",1,true,"single"));
        assertEquals("c",order.next(keys,"b",1,false,"single"));
    }
    @Test public void shufflePlaysEachSongBeforeStartingAnotherRound() {
        PlayOrder order = new PlayOrder(new Random(7)); String current = "a"; Set<String> visited = new HashSet<>(); visited.add(current);
        for (int i = 0; i < 3; i++) { current = order.next(keys,current,1,true,"shuffle"); assertTrue(visited.add(current)); }
        assertEquals(new HashSet<>(keys),visited);
        assertNotEquals(current,order.next(keys,current,1,true,"shuffle"));
    }
    @Test public void shufflePreviousUsesHistoryAndSkipsRemovedSongs() {
        PlayOrder order = new PlayOrder(new Random(3)); String next = order.next(keys,"a",1,false,"shuffle");
        assertEquals("a",order.next(keys,next,-1,false,"shuffle"));
        assertEquals(next,order.next(keys,"a",1,false,"shuffle"));
        assertEquals("a",order.next(Collections.singletonList("a"),next,1,false,"shuffle"));
        order.reset(); assertEquals("a",order.next(Collections.singletonList("a"),"a",1,true,"shuffle"));
    }
}
