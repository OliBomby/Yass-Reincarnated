# Performous BPM Changes

## Status

Implemented in Yass Reincarnated.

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
- [Tracks](sequential-tracks.md) share the header BPM and gap. Each track has independent
  changes, including changes at the same beat and changes at beat zero.
  A track with no changes stays at the header BPM. A shared section
  applies to all tracks.
- Saving or autosaving preserves each track's grid, notes and page breaks.
  Changes appear in beat order before the notes in the relevant player section.
  Save remains available from any track while the song has unsaved edits.
  Switching tracks before closing must not discard an edit without warning.
- Switching tracks keeps the audio position, visible time range and zoom.
  All tracks stay aligned by audio time. The ruler, snapping and BPM editor
  follow the active track. The editor identifies the track, and applying,
  undoing or redoing changes affects only that track.
- **Changes…** beside the BPM field opens the list of beats, BPM values and
  song timestamps. The dialog selects the change active at the playhead
  and scrolls it into view. Before the first change, the header BPM applies
  and no change is selected. **Add** starts at the playhead or the next unused beat.
  Users can edit the beat and BPM directly, or remove a selected change.
  Timestamps update as the user edits. Duplicate positions and invalid
  values prevent applying the draft. Cancel leaves the song unchanged.
- The BPM changes dialog opens with both timing options checked. Turning
  both off keeps note positions and lengths in beats when applying changes.
  Cancel discards the preview. Undo and redo restore the tempo and affected
  notes and page breaks together. Removing the last change restores
  fixed-tempo timing.
- **Keep later sections in sync** keeps later tempo changes, notes and page
  breaks at their original audio times when inserting or editing a tempo.
  The dialog previews the new beats and the nearest BPM that fits a whole
  number of grid beats before the next change. Fitted tempos are saved
  without tiny rounding errors. Unedited sections retain their original
  precision. The entered values remain editable. With no following change,
  the requested BPM applies directly.
  If the new positions cannot fit the grid, Apply is unavailable.
- **Snap notes to original times** places note starts and ends in edited
  sections on the beats closest to their original audio times, keeping
  notes at least one grid beat long. Without snapping, notes follow the
  beats of the edited section, within its new bounds.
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
- With changes at beats 8 and 16, open **Changes…** just before beat 16.
  Beat 8 is selected. Open it at beat 16 and beat 16 is selected instead.
- At 120 BPM with a change at beat 24, insert 151 BPM at beat 8 with
  both options enabled. The preview shows 150 BPM and moves the next
  change to beat 28, still two seconds after beat 8. A note from beats
  11 to 15 snaps to beats 12 to 17. A note starting at beat 24 moves
  to beat 28 and keeps its original start and end times after reopening.
- If keeping later sections in sync gives a fitted tempo of `203.99999998`
  BPM, applying the change and reopening the song shows `204` BPM.
- In a duet with the same header, give P1 `B 8 240` and P2 `B 8 60`.
  P1's beat 16 and P2's beat 10 line up at 1750 ms. Switch tracks there.
  The playhead stays still and the editor shows the new beat. Edit only P2,
  switch to P1, then save and reopen. P1 retains its original change and P2
  has the edit.
- Open a song without changes and save it without adding any. No `B` lines
  are introduced.
