# Editor Playback Display

## Status

Implemented for song playback in the Yass Reincarnated editor.

## Purpose

After leaving a song open and returning to edit it, the user can follow
playback without old red cursor lines obscuring the notes.

## Functional Requirements

- The sheet shows one playback cursor at the current position. As it moves,
  the notes and grid at its previous position become visible again.
- When the display becomes available again, the editor resumes drawing
  the sheet without a persistent “Paint Error: Backbuffer Lost” message.

## Acceptance Scenarios

- Leave a song open while the display sleeps. Wake the display, edit a note,
  and start playback. The red line advances without leaving a trail or
  showing a paint error.
- Resize the editor during playback and let the cursor cross a page boundary.
  The new view shows the current cursor and no lines from earlier positions.
