package dev.xyu.music;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class Lyrics {
    public static final class Line {
        public final long time;
        public final String text;
        Line(long time, String text) { this.time = time; this.text = text; }
    }
    private static final Pattern TIME = Pattern.compile("\\[(\\d+):(\\d{2})(?:[.:](\\d{1,3}))?\\]");
    private static final Pattern OFFSET = Pattern.compile("\\[offset:([+-]?\\d+)\\]");
    public static List<Line> parse(String text) {
        List<Line> lines = new ArrayList<>();
        long offset = 0;
        Matcher offsetMatch = OFFSET.matcher(text);
        if (offsetMatch.find()) {
            try { offset = Long.parseLong(offsetMatch.group(1)); } catch (NumberFormatException ignored) { }
        }
        for (String raw : text.split("\\r?\\n")) {
            Matcher match = TIME.matcher(raw);
            String words = TIME.matcher(raw).replaceAll("").trim();
            while (match.find()) {
                try {
                    String fraction = match.group(3);
                    long millis = fraction == null ? 0 : Integer.parseInt((fraction + "000").substring(0, 3));
                    long time = Long.parseLong(match.group(1)) * 60000 + Integer.parseInt(match.group(2)) * 1000 + millis + offset;
                    lines.add(new Line(Math.max(0, time), words));
                } catch (NumberFormatException ignored) { }
            }
        }
        lines.sort(Comparator.comparingLong(line -> line.time));
        return lines;
    }
    public static int current(List<Line> lines, long position) {
        int low = 0, high = lines.size() - 1, found = -1;
        while (low <= high) {
            int middle = (low + high) >>> 1;
            if (lines.get(middle).time <= position) { found = middle; low = middle + 1; }
            else high = middle - 1;
        }
        return found;
    }
}
