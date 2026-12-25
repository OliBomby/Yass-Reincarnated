# Sequential Tracks

## Status

Implemented in Yass Reincarnated for Performous songs.

## Purpose

Edit a song with any number of tracks and reopen it in Performous with
each track's name, words and timing intact.

## Functional Requirements

- Track numbers start at one and continue as P1, P2, P3, P4 and so on.
  A positive player marker selects one track. P3 always selects the third
  track, even in a file without track names.
- Each track has a matching name header such as `#P3:Kasane Teto`.
  Numbers can have multiple digits. Two tracks can share a name.
  An empty name leaves the track identifiable by number.
- Song info in the library includes notes and lyrics from all tracks.
- Creating a multitrack song keeps the original solo as P1. Additional
  tracks start empty, as do tracks added to an existing song.
- Both dialogs open with **Copy notes** unchecked. Checking it copies
  the current part (P1 for a solo) to each new track, including lyrics,
  page breaks and tempo changes. Shared song headers apply either way.
- The editor shows each track's number and name. Users can reach every
  part, rename it with **Rename Track** and edit it independently.
  **Swap Tracks** exchanges two parts. With more than two tracks,
  **Reorder Tracks** lets the user choose the order. Each name stays
  with its part.
- **File → Remove Track** asks for confirmation before removing the active
  track and its notes. Cancel leaves the song unchanged. The remaining
  tracks keep their order and are renumbered consecutively from P1,
  including the matching name headers. The change is saved with the song.
- The last track keeps its P1 marker and header and cannot be removed.
  **Delete File** applies to the whole song file.
- **Save Song** and **Close Song** apply to the whole song. **Save Track
  as Solo** saves just the active part in a separate file.
- Saving or autosaving from any track preserves the full set of parts,
  including lyrics, note types, pitches, timing, page breaks and
  [tempo changes](performous-bpm-changes.md). Returning to a track later
  in the file continues that track.

## Acceptance Scenarios

- Create three tracks from a solo with the default settings. Reopen the
  song and find the original part on P1 and empty parts on P2 and P3.
- With P2 active, add P4 with **Copy notes** checked. P4 starts with P2's
  part. Changing P4 leaves P2 unchanged. Open the dialog again and find
  the checkbox unchecked.
- Open a song with four tracks. Edit P3 and save from P1. Reopen it and
  find the edit only in P3, with one `#P3:Kasane Teto` header and P4 intact.
- Add a tenth track. Save and reopen the song. P10 and P1 have distinct
  names and parts.
- Remove P2 from a four-track song. P3 and P4 become P2 and P3. Save and
  reopen the song. The new P2 has the former P3's name, notes and timing.
  There is no P4 marker or header.
- Remove P1 from a duet. The other track becomes P1 and retains its
  name when the song is reopened. Another track can be added as P2.
- Exchange two tracks with the same name but different lyrics. Reopen the
  song and confirm each part appears under the new number.
- Open a duet using spaced player markers and `#DUETSINGERP1` and
  `#DUETSINGERP2` names. Both parts remain available for editing.
- Select a duet in the library with one note per singer on separate lines.
  Song info counts two notes and shows both lines of lyrics.
