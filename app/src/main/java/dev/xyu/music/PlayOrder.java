package dev.xyu.music;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

public final class PlayOrder {
    public static final String[] MODES = {"sequence", "loop", "single", "shuffle"};
    private final Random random;
    private final List<String> bag = new ArrayList<>(), history = new ArrayList<>();
    private int cursor = -1;
    public PlayOrder() { this(new Random()); }
    PlayOrder(Random random) { this.random = random; }
    public static boolean valid(String mode) { for (String value : MODES) if (value.equals(mode)) return true; return false; }
    public static String label(String mode) {
        switch (mode) { case "loop": return "列表循环"; case "single": return "单曲循环"; case "shuffle": return "随机播放"; default: return "顺序播放"; }
    }
    public void reset() { bag.clear(); history.clear(); cursor = -1; }
    public void selected(String key) {
        bag.remove(key);
        if (cursor >= 0 && history.get(cursor).equals(key)) return;
        while (history.size() > cursor + 1) history.remove(history.size() - 1);
        history.add(key); cursor = history.size() - 1;
        if (history.size() > 512) { history.remove(0); cursor--; }
    }
    public String next(List<String> keys, String current, int direction, boolean automatic, String mode) {
        if (keys.isEmpty()) return null;
        if (automatic && mode.equals("single") && current != null) return current;
        if (!mode.equals("shuffle")) {
            int index = keys.indexOf(current);
            if (automatic && mode.equals("sequence") && index == keys.size() - 1) return null;
            if (index < 0) return keys.get(direction < 0 ? keys.size() - 1 : 0);
            return keys.get(Math.floorMod(index + direction, keys.size()));
        }
        if (current != null && (cursor < 0 || !history.get(cursor).equals(current))) selected(current);
        if (direction < 0) {
            while (cursor > 0) { String key = history.get(--cursor); if (keys.contains(key)) return key; }
            return keys.contains(current) ? current : keys.get(0);
        }
        while (cursor + 1 < history.size()) { String key = history.get(++cursor); if (keys.contains(key)) return key; }
        bag.removeIf(key -> !keys.contains(key) || key.equals(current));
        if (bag.isEmpty()) {
            bag.addAll(keys); bag.remove(current); Collections.shuffle(bag, random);
        }
        String key = bag.isEmpty() ? keys.get(0) : bag.remove(bag.size() - 1);
        selected(key); return key;
    }
}
