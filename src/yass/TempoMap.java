package yass;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;

/** Immutable UltraStar grid. Times here are relative to GAP, including the inverse lookup. */
public final class TempoMap {
    public static final int MAX_BEAT = 262144;

    private record Segment(int beat, double ms, double bpm) {
        double time(double target) {
            return ms + (target - beat) * 15000d / bpm;
        }
    }

    private final NavigableMap<Integer, Double> changes;
    private final NavigableMap<Integer, Segment> byBeat = new TreeMap<>();
    private final NavigableMap<Double, Segment> byTime = new TreeMap<>();

    public TempoMap(double base, Map<Integer, Double> changes) {
        this.changes = Collections.unmodifiableNavigableMap(new TreeMap<>(changes));
        Segment previous = new Segment(0, 0, base);
        add(previous);
        for (var entry : this.changes.entrySet()) {
            int beat = entry.getKey();
            double bpm = entry.getValue();
            if (beat < 0 || beat > MAX_BEAT || !validBpm(bpm)) {
                throw new IllegalArgumentException("Invalid tempo change at beat " + beat);
            }
            previous = new Segment(beat, beat == 0 ? 0 : previous.time(beat), bpm);
            add(previous);
        }
    }

    private void add(Segment segment) {
        byBeat.put(segment.beat, segment);
        byTime.put(segment.ms, segment);
    }

    public static boolean validBpm(double bpm) {
        return bpm >= 1 && bpm < 1e12;
    }

    public NavigableMap<Integer, Double> changes() {
        return changes;
    }

    private Segment segment(double beat) {
        return byBeat.floorEntry(Math.max(0, (int) beat)).getValue();
    }

    public double bpmAt(double beat) {
        return segment(beat).bpm;
    }

    public double millis(double beat) {
        return segment(beat).time(beat);
    }

    public double beat(double millis) {
        Segment s = byTime.floorEntry(Math.max(0d, millis)).getValue();
        double result = s.beat + (millis - s.ms) * s.bpm / 15000d;
        // Don't let floating point noise push exact boundaries into the next ceil/floor bucket.
        double nearest = Math.rint(result);
        return Math.abs(result - nearest) < 1e-9 ? nearest : result;
    }

    static String format(double bpm) {
        return BigDecimal.valueOf(bpm).stripTrailingZeros().toPlainString();
    }
}
