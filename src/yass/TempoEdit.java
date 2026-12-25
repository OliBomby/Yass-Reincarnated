package yass;

import java.util.NavigableMap;
import java.util.TreeMap;

/** A draft uses the original beat numbers until Apply, even after several edits. */
final class TempoEdit {
    private final TempoMap original;
    private final TempoMap result;
    private final NavigableMap<Integer, Integer> boundaries = new TreeMap<>();
    private boolean shifted;

    TempoEdit(TempoMap original, double base, TempoMap requested, boolean keepLater) {
        this.original = original;
        var changes = requested.changes();
        if (!keepLater || changes.isEmpty()) {
            changes.keySet().forEach(beat -> boundaries.put(beat, beat));
            result = requested;
            return;
        }

        var fitted = new TreeMap<Integer, Double>();
        // Removing the first change can leave a span at the fixed header BPM.
        double first = original.millis(changes.firstKey()) * base / 15000d;
        if (Math.abs(first - Math.rint(first)) > 1e-8 || first > TempoMap.MAX_BEAT + 1e-8) {
            throw new IllegalArgumentException("First change cannot fit the header grid");
        }
        int at = (int) Math.round(first);
        for (var entry : changes.entrySet()) {
            int beat = entry.getKey();
            boundaries.put(beat, at);
            shifted |= beat != at;
            double bpm = entry.getValue();
            Integer next = changes.higherKey(beat);
            if (next == null) {
                fitted.put(at, bpm);
                break;
            }
            // Fit a whole number of beats into the original audio interval.
            int span = next - beat;
            boolean singleTempo = original.changes().subMap(beat, false, next, false).isEmpty();
            double oldBpm = original.bpmAt(beat);
            double duration = singleTempo ? span * 15000d / oldBpm : original.millis(next) - original.millis(beat);
            long count = Math.max((long) Math.ceil(duration / 15000d), Math.round(duration * bpm / 15000d));
            if (count > TempoMap.MAX_BEAT - at) {
                throw new IllegalArgumentException("Fitted beat out of range");
            }
            // Preserve the exact stored BPM for sections whose grid did not change.
            double adjusted = singleTempo ? (count == span ? oldBpm : oldBpm * count / span)
                    : count * 15000d / duration;
            if (adjusted != oldBpm || bpm != oldBpm) {
                // Clean up near-decimal fits without truncating repeating BPMs needed for sync.
                double rounded = Math.rint(adjusted * 1000d) / 1000d;
                if (Math.abs(adjusted - rounded) <= 1e-7) adjusted = rounded;
            }
            fitted.put(at, adjusted);
            at += (int) count;
        }
        result = new TempoMap(base, fitted);
    }

    TempoMap result() {
        return result;
    }

    int boundary(int beat) {
        return boundaries.get(beat);
    }

    private enum Edge { START, END, BREAK }

    private int mapBeat(int beat, boolean snap, Edge edge) {
        if (beat < 0) return beat;
        // A note ending exactly at a change belongs to the preceding section.
        int section = edge == Edge.END && beat > 0 ? beat - 1 : beat;
        var start = boundaries.floorEntry(section);
        var next = boundaries.higherEntry(section);
        int from = start == null ? 0 : start.getKey();
        int to = start == null ? 0 : start.getValue();
        long mapped = (long) beat - from + to;
        if (snap && original.bpmAt(section) != result.bpmAt(to)) {
            mapped = Math.round(result.beat(original.millis(beat)));
        }
        // A shorter section must still leave room for the last note.
        int limit = next == null ? Integer.MAX_VALUE - 1 : next.getValue() - (edge == Edge.START ? 1 : 0);
        return Math.clamp(mapped, to, limit);
    }

    void retime(YassRow row, boolean snap) {
        if ((!shifted && !snap) || !row.isNoteOrPageBreak()) return;
        int beat = row.getBeatInt();
        int start = mapBeat(beat, snap, row.isNote() ? Edge.START : Edge.BREAK);
        row.setBeat(start);
        if (row.isNote()) {
            int end = mapBeat(beat + row.getLengthInt(), snap, Edge.END);
            row.setLength(Math.max(1, end - start));
        } else if (row.hasSecondBeat()) {
            row.setSecondBeat(mapBeat(row.getSecondBeatInt(), snap, Edge.BREAK));
        }
    }
}
