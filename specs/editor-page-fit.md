# Keeping a Page Visible During Timing Edits

## Status

Implemented in the Yass Reincarnated timeline.

## Purpose

Keep the whole lyric page visible while adjusting a note so the user can
compare it with the other notes without repeatedly pressing Ctrl+Shift+Page Up.

## Functional Requirements

- When a single page is fitted, moving or extending notes beyond either edge
  expands the visible time range to include all notes on that page.
- The view follows the page during mouse drags and keyboard edits in both
  relative and absolute pitch views.
- Moving or shortening notes back to their original timing restores the
  original page framing.

## Acceptance Scenarios

- Fit a page and move its first note earlier. The last note remains visible.
  Move the first note back and the original view returns.
- Drag the end of the last note past the right edge. The first note and the
  extended end stay visible together, including before the mouse is released.
