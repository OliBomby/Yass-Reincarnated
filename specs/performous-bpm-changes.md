# Performous BPM Changes

## Status

Implemented for a shared song tempo grid in Yass Reincarnated.

## Purpose

Edit songs that speed up or slow down without losing the relationship between
the notes, the audio and the beat grid when reopening a file.

## Functional Requirements

- The initial tempo comes from `#BPM`. A `B <beat> <BPM>` line changes the
  tempo starting at that absolute integer beat, including in songs with
  relative note positions. Beat zero starts at `#GAP`. Four grid beats take
  one musical beat. A change at zero overrides the initial tempo.
- The editor accepts change positions from 0 through 262144 and finite BPM
  values from 1 up to, but excluding, one trillion. At a repeated position,
  the last definition takes effect. Changes never appear as lyrics.
- Saving preserves the grid and the notes' beat positions. Changes appear in
  beat order before the notes, repeated after each player switch in a duet.
- **Changes…** beside the BPM field opens the list of beats, BPM values and
  song timestamps. **Add** starts at the playhead or the next unused beat.
  Users can edit the beat and BPM directly, or remove a selected change.
  Timestamps update as the user edits. Duplicate positions and invalid
  values prevent applying the draft. Cancel leaves the song unchanged.
- Applying changes keeps note positions and lengths in beats. Undo and redo
  restore tempo edits. Removing the last change restores fixed-tempo timing.
- The ruler marks tempo changes. Equal spans of audio occupy equal widths.
  The grid, note edges, page breaks, overview, playhead and playback agree
  across tempo boundaries. The ruler tooltip and status strip show local BPM.
- Beat-based edits including adding, moving, resizing, splitting, pasting and
  tapping notes snap to the local grid. Moving several notes preserves their
  beat offsets. Moving the gap shifts the grid origin.
- Doubling or halving the grid scales both the change positions and the BPM
  values with the notes.

## Acceptance Scenarios

- With `#BPM:120`, `#GAP:250` and `B 8 240`, beat 8 occurs at 1250 ms and
  beat 12 at 1500 ms. A note from beat 6 to beat 12 lasts 500 ms, including
  after saving and reopening.
- Move a four-beat note from beat 0 to beat 8 in that song. Its width halves
  and its end lands on beat 12. Clicking that edge selects the same time
  shown by the ruler.
- Add a change, edit its BPM, then cancel. No change is saved. Apply the
  same edit and undo it to return to the original grid.
- Open a song without changes and save it without adding any. No `B` lines
  are introduced.
