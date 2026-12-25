# Yass Reincarnated 2026.13 Release Notes

You can now edit Performous songs that change tempo or have more than two vocal parts. Each singer can follow a different beat grid while everyone stays on the same audio timeline.

## Tempo changes

- Choose **Changes…** beside the BPM field to add, edit, or remove Performous `B` lines. The dialog opens at the tempo change active at the playhead and previews the timing of your edits.
- **Keep later sections in sync** and **Snap notes to original times** are on by default. The first keeps later sections at the same audio times. The second moves note starts and ends to the nearest beats in the edited section. Turn both off to keep the original beat positions.
- The ruler marks tempo changes, and snapping follows the local tempo. Switching tracks keeps the playhead and zoom in place while showing the new track’s grid.

## Vocal tracks

- Add, rename, reorder, and remove tracks. New tracks start empty unless you select **Copy notes** to include the current part’s notes, lyrics, page breaks, and tempo changes.
- In Performous files, `P3` now selects the third singer. Each track keeps its matching name header, such as `#P3`.
- Saving and autosaving preserve all parts from any track. Use **Save Track as Solo** to export just the active part.
- Fixed a problem opening duet song info in the library. Song info now includes notes and lyrics from every track.

## Lyrics and timeline

- In lyrics editing mode (`F4`), use `Ctrl+V` to paste at the cursor. Use `Ctrl+Space` or `Ctrl+Minus` to type a space or hyphen without splitting the syllable.
- Rolling lyrics right (`R`) or left (`Shift+R`) preserves spaces between words and keeps syllables of the same word together.
- When a single page is fitted to the timeline, moving or resizing a note past either edge keeps the whole page visible.
- Fixed red playback cursor trails and a persistent paint error after the display wakes from sleep.

## Downloads

The About window and download packages now show the same release version on Windows, macOS, and Linux.

[Compare all changes since v2026.12](https://github.com/OliBomby/Yass-Reincarnated/compare/v2026.12...v2026.13)
