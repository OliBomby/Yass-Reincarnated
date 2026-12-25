/*
 * Yass - Karaoke Editor
 * Copyright (C) 2009 Saruta
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <http://www.gnu.org/licenses/>.
 */

package yass;

import java.awt.*;
import java.util.Vector;

/**
 * Description of the Class
 *
 * @author Saruta
 */
public class YassUndoElement {
    public final Vector<YassRow> data;
    final TempoMap tempoMap;
    // Page-break edits refresh selection after navigation and row insertion/removal.
    public int[] selectedRows;
    public final Point sheetViewPosition;
    public final double sheetBeatSize, bpm, gap, start, end, vgap;
    public final boolean absolutePitchViewEnabled;
    public final int absolutePitchWindowStart;
    public final int absolutePitchWindowSpan;
    public final boolean isRelative, isSaved;
    // Track numbers belong to the current roster, not the undo history of one part.
    public final int duetTrackCount;
    public final String duetTrackName;

    public YassUndoElement(Vector<YassRow> d, int[] r, Point p, double w, boolean absolutePitchViewEnabled, int absolutePitchWindowStart, int absolutePitchWindowSpan, double b, double g, double s, double e, double vg, boolean rel, boolean saved, int duetTrackCount, String duetTrackName, TempoMap tempoMap) {
        data = d;
        this.tempoMap = tempoMap;
        selectedRows = r;
        sheetViewPosition = new Point(p.x, p.y);
        sheetBeatSize = w;
        this.absolutePitchViewEnabled = absolutePitchViewEnabled;
        this.absolutePitchWindowStart = absolutePitchWindowStart;
        this.absolutePitchWindowSpan = absolutePitchWindowSpan;
        bpm = b;
        gap = g;
        start = s;
        end = e;
        vgap = vg;
        isRelative = rel;
        isSaved = saved;
        this.duetTrackCount = duetTrackCount;
        this.duetTrackName = duetTrackName;
    }
}

