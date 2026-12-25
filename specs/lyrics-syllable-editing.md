# Lyric Syllable Editing

## Status

Implemented in Yass Reincarnated.

## Purpose

Let authors paste, split, join, and roll lyrics while retaining the existing
notes and their timing.

## Functional Requirements

- In lyrics editing mode (`F4`), `Ctrl+V` pastes text at the caret, preserving
  the surrounding lyrics. The editor and timeline show the same updated text.
- While typing lyrics, `Ctrl+Space` inserts a literal space and `Ctrl+Minus`
  inserts a literal minus within the current syllable. The Lyrics menu shows
  these shortcuts beside Insert Space and Insert Minus.
- Pressing `-` inside a syllable splits its text at the
  caret and shifts subsequent lyrics one note right. It does not insert `~`
  before the whole syllable.
- Space inside a syllable also splits at the caret and shifts following lyrics
  right, adding a word boundary rather than a hyphen before the second part.
- Text splitting preserves note count, timing, duration, and pitch.
- At a syllable start immediately after a hyphen or word space, `-` and Space
  act on that preceding separator. The caret remains at the syllable start.
  Pressing the key matching the existing separator leaves text and caret unchanged.
- Delete before a hyphen or Backspace after it joins the syllables on the earlier
  note and rolls later lyrics one note left, preserving timed notes.
- Delete before a word space or Backspace after it joins the neighboring text
  without introducing a hyphen.
- Rolling a syllable right on the timeline (`R`) preserves the word boundary
  before it. The inserted `~` keeps syllables of the same word together and
  retains a space before a separate word.
- Rolling left (`Shift+R`) on a `~` removes that continuation and preserves
  the spacing before the next syllable, even when it is on the last note
  or the preceding note is another `~`.
- These actions support spaces after words and legacy spaces before words,
  including word boundaries, line boundaries, and the start of a song.
- A required [spacing confirmation](lyrics-edit-spacing.md) appears only once
  for the action. The same keystroke must not also split a timed note.
- One Undo reverses a split, join, or separator change; Redo reapplies it,
  without an empty lyric state or an extra step with no visible change.
  Editing context follows [Undo And Redo Context](editor-undo-redo-context.md).

## Acceptance Scenarios

- Paste `∞` at `One|`. The lyrics editor and the corresponding timeline note
  both show `One∞`. The caret follows the pasted symbol.
- At `so|u`, press `Ctrl+Space` or `Ctrl+Minus`. The same note now contains
  `so u` or `so-u`. Later lyrics stay in place, playback stays stopped, and
  BPM stays unchanged. On the timeline the shortcuts still play the selection
  with instrument and audio or decrease BPM by 0.1, respectively.
- With `sou` followed by a `~` continuation, press `-` at `so|u`.
  The existing notes contain `so` and `u`, with later lyrics shifted right.
  Repeat with both spacing conventions, including after a word boundary.
- Press Space at `so|u`. The editor displays `so u`, without a hyphen
  before `u`.
- Press Space at `ru-|les`. The text becomes `ru |les`. Press `-` there
  to restore `ru-|les`. The caret stays at the start of `les`.
- Press Delete at `ru|-les` or Backspace at `ru-|les`. The earlier note
  contains `rules` and subsequent lyrics roll left. One Undo restores the
  division and Redo removes it again.
- Press Delete at `ru| les` or Backspace at `ru |les`. The text becomes
  `rules` without a replacement hyphen, under either spacing convention.
- Select `na` in `min-na` on the timeline and press `R`. The three notes
  contain `min`, `~`, and `na`, with no space before `na`. Starting with
  `min na` instead keeps the space before `na`.
- With `na` on the last note, roll left on the `~` in `min-~ na`. The
  lyrics become `min na-~`. Starting with `min-~-na` gives `min-na-~`.
- Roll left on the second `~` in `min-~-~ na go`. The result is
  `min-~ na go-~`, with `na` on its own note.
- Press `-` at `r|u` with a following `~`. If spacing conversion is
  required, accept its single prompt. Existing notes now contain `r` and `u`;
  no timed note or extra `~` is added. One Undo restores the original state.

## Scope And Constraints

These actions edit lyrics across existing notes.
[Note Splitting And Merging](splitting.md) covers changes to timed note structure.
