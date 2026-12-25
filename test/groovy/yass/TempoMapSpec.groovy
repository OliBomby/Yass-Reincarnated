package yass

import spock.lang.Specification
import spock.lang.TempDir

import javax.swing.*
import java.awt.Dimension
import java.awt.KeyboardFocusManager

class TempoMapSpec extends Specification {
    @TempDir File folder

    private final String header = '#TITLE:Tempo\n#ARTIST:Test\n#BPM:120\n#GAP:250\n'

    def setup() {
        I18.setDefaultLanguage()
    }

    private YassTable song(String body) {
        def props = Stub(YassProperties) {
            getUsFormatVersion() >> UltrastarHeaderTagVersion.UNITY
            isUnityOrNewer() >> true
        }
        def table = new YassTable()
        table.init(props)
        assert table.setText(header + body + '\nE')
        table
    }

    def 'beat and time conversions agree across changes, including a note straddling a boundary'() {
        given:
        def table = song('B 8 240\n: 6 6 0 one\nB 16 60\n: 16 4 0 two')
        long[] range = new long[2]
        int row = table.modelData.findIndexOf { it.note }
        def clicks = table.getSelection(row, row, range, null, false)

        expect:
        [-2, 0, 7, 8, 9.5d, 16, 20].collect { table.beatToMs(it) } ==
                [0, 250, 1125, 1250, 1343.75d, 1750, 2750]
        (-3..50).every { table.msToBeat(table.beatToMs(it)) == it }
        table.msToBeatExact(1343.75) == 9.5
        range.toList() == [1000000L, 1500000L]
        clicks[0].start() == range[0]
        clicks[0].end() == range[1]
    }

    def 'file and text round trips retain sorted absolute changes before affected notes'() {
        given:
        def table = song(': 0 8 0 one\nB 8 180\nB 8 240.125\n- 12\nB 16 90,5\n: 20 4 0 two')
        def file = new File(folder, 'tempo.txt')

        when:
        def result = table.writeSongFile(file.path)
        def reopened = new YassTable()
        reopened.init(table.properties)

        then:
        result.written()
        result.verificationIssue() == null
        reopened.loadFile(file.path)
        reopened.tempoMap.changes() == [8:240.125d, 16:90.5d]
        reopened.modelData.count { it.note } == 2
        reopened.plainText.readLines().findAll { !it.startsWith('#') }[0..2] ==
                ['B 8 240.125', 'B 16 90.5', ': 0 8 0 one']
    }

    def 'tempo edits preserve rows and support undo, redo and clearing'() {
        given:
        def table = song('B 8 240\n: 12 4 0 test')
        table.resetUndo()
        table.addUndo()

        when:
        table.setBpmChanges([8:60d])
        then:
        table.beatToMs(12) == 2250
        table.firstNote.beatInt == 12

        when:
        table.undoRows()
        then:
        table.beatToMs(12) == 1500

        when:
        table.redoRows()
        then:
        table.beatToMs(12) == 2250

        when:
        table.setBpmChanges([:])
        then:
        table.beatToMs(12) == 1750
        !table.plainText.contains('B 8')
    }

    def 'invalid B lines fail instead of becoming notes'() {
        expect:
        !new YassTable().addRow(line)

        where:
        line << ['B -1 90', 'B 262145 90', 'B 8 0', 'B 8 NaN', 'B 8 Infinity', 'B 1.5 90', 'B 8']
    }

    def 'relative note offsets do not affect B line positions'() {
        given:
        def table = song('#RELATIVE:YES\n: 0 4 0 test\n- 8\nB 12 240\n: 8 4 0 next')

        expect:
        table.tempoMap.changes() == [12:240d]
        table.modelData.findAll { it.note }*.beatInt == [0, 16]
        table.beatToMs(16) == 2000
        table.plainText.readLines().contains('B 12 240')
    }

    def 'opening BPM changes selects the active section at playhead #playhead'() {
        given:
        def table = song('B 8 240\nB 16 60\n: 20 4 0 test')
        when:
        SwingUtilities.invokeAndWait {
            def editor = new TempoEditor(table, playhead)
            assert editor.grid.selectedRow == selected
            assert editor.status.text.endsWith(expectedBpm + ' BPM')
        }
        then:
        noExceptionThrown()

        where:
        playhead | selected | expectedBpm
        7.9d     | -1       | '120'
        8        | 0        | '240'
        15.9d    | 0        | '240'
        16       | 1        | '60'
        40       | 1        | '60'
    }

    def 'a section past the first screen of BPM changes scrolls into view'() {
        given:
        def table = song((0..19).collect { "B ${it * 8} ${100 + it}" }.join('\n') + '\n: 160 4 0 test')
        when:
        SwingUtilities.invokeAndWait {
            def editor = new TempoEditor(table, 114)
            def grid = editor.grid
            def viewport = grid.parent as JViewport
            viewport.setSize(grid.preferredScrollableViewportSize)
            viewport.doLayout()
            assert grid.selectedRow == 14
            def cell = grid.getCellRect(14, 1, true)
            assert !viewport.viewRect.intersects(cell)
            editor.scrollToSelection()
            assert viewport.viewRect.contains(cell)
        }
        then:
        noExceptionThrown()
    }

    def 'editor can create the first point and remove the last without mutating the song'() {
        given:
        def table = song(': 0 4 0 test')
        when:
        SwingUtilities.invokeAndWait {
            def editor = new TempoEditor(table, 12)
            assert editor.grid.selectedRow == -1
            def buttons = editor.components.findAll { it instanceof JPanel }
                    .collectMany { it.components.toList() }
                    .findAll { it instanceof JPanel }
                    .collectMany { it.components.toList() }
            buttons.find { it.text == I18.get('convert_add') }.doClick()
            assert editor.grid.getValueAt(0, 0) == '12'
            assert editor.grid.getValueAt(0, 2) == '0:01.750'
            editor.grid.editorComponent.text = '160.5'
            editor.grid.cellEditor.stopCellEditing()
            assert editor.draft.changes() == [12:160.5d]
            buttons.find { it.text == I18.get('mpop_update_remove') }.doClick()
            assert editor.draft.changes().isEmpty()
        }
        then:
        table.tempoMap.changes().isEmpty()
    }

    def 'changes at zero, rebaselining and doubling preserve elapsed time'() {
        given:
        def table = song('B 0 100\nB 8 240\nB 16 60\n: 12 4 0 test')
        def before = table.beatToMs(20)

        when:
        table.setGapByBeat(12)

        then:
        table.tempoMap.changes() == [0:240d, 4:60d]
        table.firstNote.beatInt == 0
        table.beatToMs(8) == before

        when:
        table.multiply()

        then:
        table.tempoMap.changes() == [0:480d, 8:120d]
        table.beatToMs(16) == before
    }

    def 'the editor recalculates read-only timestamps and blocks duplicate or invalid entries'() {
        given:
        def table = song('B 8 240\nB 16 60\n: 16 4 0 test')
        when:
        SwingUtilities.invokeAndWait {
            def editor = new TempoEditor(table, 12)
            editor.keepLater.selected = false
            assert editor.grid.getValueAt(1, 2) == '0:01.750'
            assert !editor.grid.isCellEditable(1, 2)
            editor.grid.setValueAt('120', 0, 1)
            assert editor.grid.getValueAt(1, 2) == '0:02.250'
            editor.grid.setValueAt('16', 0, 0)
            assert !editor.apply.enabled
            editor.grid.setValueAt('10', 0, 0)
            assert editor.apply.enabled
            editor.grid.setValueAt('0', 0, 1)
            assert !editor.apply.enabled
        }
        then:
        table.tempoMap.changes() == [8:240d, 16:60d]
    }

    def 'fitting a middle section previews the applied grid and keeps later audio times through undo and save'() {
        given:
        def table = song('B 8 120\nB 24 60\nB 32 180\n: 2 3 0 before\n: 11 4 0 middle\n: 22 4 0 across\n- 27 29\n: 30 4 0 later')
        table.resetUndo()
        table.addUndo()
        def before = table.plainText
        def notes = { table.modelData.findAll { it.note }.collect { [it.beatInt, it.lengthInt] } }
        def file = new File(folder, 'fitted.txt')

        when:
        SwingUtilities.invokeAndWait {
            def editor = new TempoEditor(table, 11)
            assert editor.keepLater.selected
            assert editor.snapNotes.selected
            assert editor.grid.columnCount == 5
            assert editor.grid.editCellAt(0, 1)
            editor.grid.editorComponent.text = '151'
            assert editor.grid.getValueAt(0, 4) == '150'
            assert editor.grid.getValueAt(1, 3) == '28'
            assert editor.grid.getValueAt(1, 2) == '0:03.250'
            assert !editor.grid.isCellEditable(0, 4)
            assert table.plainText == before
            editor.grid.cellEditor.stopCellEditing()
            editor.keepLater.doClick()
            assert editor.grid.columnCount == 3
            assert editor.grid.getValueAt(0, 1) == '151'
            editor.keepLater.doClick()
            assert editor.applyChanges()
        }

        then:
        table.tempoMap.changes() == [8:150d, 28:60d, 36:180d]
        notes() == [[2, 3], [12, 5], [26, 4], [34, 4]]
        table.modelData.find { it.pageBreak }.with { beatInt == 31 && secondBeatInt == 33 }
        table.beatToMs(28) == 3250
        table.beatToMs(34) == 4750
        table.beatToMs(36) == 5250

        when:
        def after = table.plainText
        table.undoRows()
        then:
        table.plainText == before
        when:
        table.redoRows()
        then:
        table.plainText == after
        when:
        def saved = table.writeSongFile(file.path)
        def reopened = new YassTable()
        reopened.init(table.properties)
        then:
        saved.written() && saved.verificationIssue() == null
        reopened.loadFile(file.path)
        reopened.tempoMap.changes() == table.tempoMap.changes()
        reopened.modelData.findAll { it.note }.last().beatInt == 34
        reopened.beatToMs(34) == 4750
    }

    def 'inserting a change can keep later sections fixed while notes in the new section follow beats'() {
        given:
        def table = song('B 24 60\n: 12 4 0 middle\n: 24 4 0 later')
        when:
        SwingUtilities.invokeAndWait {
            def editor = new TempoEditor(table, 8)
            editor.snapNotes.selected = false
            editor.rows.insertRow(0, ['8', '180', ''] as Object[])
            assert editor.applyChanges()
        }
        then:
        table.tempoMap.changes() == [8:180d, 32:60d]
        table.firstNote.beatInt == 12
        table.firstNote.lengthInt == 4
        table.modelData.findAll { it.note }.last().beatInt == 32
        table.beatToMs(32) == 3250
    }

    def 'snapping alone affects edited sections only and keeps short notes playable'() {
        given:
        def table = song('B 8 120\nB 24 60\n: 12 1 0 short\n: 15 5 0 middle\n: 21 3 0 edge\n: 24 4 0 later')
        when:
        SwingUtilities.invokeAndWait {
            def editor = new TempoEditor(table, 8)
            editor.keepLater.selected = false
            editor.grid.setValueAt('48', 0, 1)
            assert editor.applyChanges()
        }
        then:
        table.tempoMap.changes() == [8:48d, 24:60d]
        table.modelData.findAll { it.note }.collect { [it.beatInt, it.lengthInt] } ==
                [[10, 1], [11, 2], [13, 1], [24, 4]]
    }

    def 'multiple fitted edits use the original grid and the final section accepts its requested BPM'() {
        given:
        def table = song('B 0 120\nB 8 120\nB 16 120\n: 6 6 0 across\n: 18 2 0 end')
        when:
        SwingUtilities.invokeAndWait {
            def editor = new TempoEditor(table, 8)
            editor.grid.setValueAt('9000000', 0, 1)
            assert !editor.applyChanges()
            editor.grid.setValueAt('60', 0, 1)
            editor.grid.setValueAt('181', 1, 1)
            editor.grid.setValueAt('150.5', 2, 1)
            assert editor.applyChanges()
        }
        then:
        table.tempoMap.changes() == [0:60d, 4:180d, 16:150.5d]
        table.firstNote.beatInt == 3
        table.firstNote.lengthInt == 7
        table.modelData.findAll { it.note }.last().with { beatInt == 19 && lengthInt == 2 }
    }

    def 'fitting a tempo removes tiny rounding errors from the applied and saved BPM'() {
        given:
        def table = song('B 8 101.99999999\nB 24 90.00000001\nB 32 60\n: 24 4 0 later')
        def oldTime = table.beatToMs(24)

        when:
        SwingUtilities.invokeAndWait {
            def editor = new TempoEditor(table, 8)
            editor.grid.setValueAt('204', 0, 1)
            assert editor.grid.getValueAt(0, 4) == '204'
            assert editor.applyChanges()
        }

        then:
        table.tempoMap.changes() == [8:204d, 40:90.00000001d, 48:60d]
        table.plainText.readLines().contains('B 8 204')
        Math.abs(table.beatToMs(40) - oldTime) < 0.001
    }

    def 'fitting a slower tempo preserves fractional timing and affects only the edited singer'() {
        given:
        def tracks = song('P1\nB 8 127.5\nB 19 90.5\n: 12 6 0 middle\n: 19 2 0 later\nP2\n: 19 2 0 other').splitTable()
        def oldTime = tracks[0].beatToMs(19)
        def other = tracks[1].plainText
        when:
        SwingUtilities.invokeAndWait {
            def editor = new TempoEditor(tracks[0], 8)
            editor.grid.setValueAt('90', 0, 1)
            assert editor.grid.getValueAt(0, 4) == '92.727273'
            assert editor.applyChanges()
        }
        then:
        tracks[0].tempoMap.changes() == [8:(127.5d * 8 / 11), 16:90.5d]
        Math.abs(tracks[0].beatToMs(16) - oldTime) < 1e-8
        tracks[0].modelData.findAll { it.note }.collect { [it.beatInt, it.lengthInt] } == [[11, 4], [16, 2]]
        tracks[1].plainText == other
    }

    def 'duet player sections can use identical tempo maps'() {
        given:
        def table = song('P1\nB 8 240\n: 12 4 0 one\nP2\nB 8 240\n: 16 4 0 two')
        def tracks = table.splitTable()

        expect:
        tracks.size() == 2
        tracks.every { it.beatToMs(16) == 1750 }
        table.plainText.readLines().findAll { !it.startsWith('#') } ==
                ['P1', 'B 8 240', ': 12 4 0 one', 'P2', 'B 8 240', ': 16 4 0 two', 'E']
    }

    def 'duet changes survive merging, saving and reopening #extension with independent singer timing'() {
        given:
        def table = song('#P1:Alice\n#P2:Bob\nP 1\nB 8 240\n: 16 4 0 one\n- 21\nB 22 180\n: 23 2 1 next\nP 2\nB 8 60\n: 10 1 0 two')
        def tracks = table.splitTable()
        def file = new File(folder, 'duet.txt' + extension)

        expect:
        tracks*.duetTrackName == ['Alice', 'Bob']
        tracks*.tempoMap*.changes() == [[8:240d, 22:180d], [8:60d]]
        tracks.collect { it.beatToMs(it.firstNote.beatInt) } == [1750d, 1750d]
        tracks.collect {
            int index = it.modelData.findIndexOf { row -> row.note }
            long[] times = new long[2]
            it.getSelection(index, index, times, null, false)
            times.toList()
        } == [[1750000L, 2000000L], [1750000L, 2000000L]]

        when:
        tracks[1].setBpmChanges([0:120d, 8:90.5d])
        def merged = YassTable.mergeTables(tracks, table.properties)
        def result = merged.writeSongFile(file.path)
        def reopened = new YassTable()
        reopened.init(table.properties)

        then:
        result.written()
        result.verificationIssue() == null
        reopened.loadFile(file.path)
        reopened.plainText.readLines().findAll { !it.startsWith('#') } ==
                ['P1', 'B 8 240', 'B 22 180', ': 16 4 0 one', '- 21', ': 23 2 1 next',
                 'P2', 'B 0 120', 'B 8 90.5', ': 10 1 0 two', 'E']
        reopened.splitTable()*.duetTrackName == ['Alice', 'Bob']
        reopened.splitTable()*.tempoMap*.changes() == tracks*.tempoMap*.changes()
        merged.splitTable()*.tempoMap*.changes() == tracks*.tempoMap*.changes()

        where:
        extension << ['', '.bak']
    }

    def 'a singer without changes stays on the header tempo after editing the other singer and undoing'() {
        given:
        def table = song('#P2:Bob\nP1\n: 12 4 0 one\nP2\nB 8 240\n: 12 4 0 two')
        def tracks = table.splitTable()
        def active = tracks[1]
        active.resetUndo()
        active.addUndo()

        when:
        SwingUtilities.invokeAndWait {
            def editor = new TempoEditor(active, 12)
            editor.keepLater.selected = false
            editor.snapNotes.selected = false
            assert editor.dialogTitle().contains('P2') && editor.dialogTitle().contains('Bob')
            assert editor.grid.getValueAt(0, 1) == '240'
            editor.grid.setValueAt('60', 0, 1)
            assert editor.applyChanges()
        }

        then:
        tracks*.beatToMs(12) == [1750d, 2250d]
        YassTable.mergeTables(tracks, table.properties).plainText.readLines().findAll { !it.startsWith('#') } ==
                ['P1', ': 12 4 0 one', 'P2', 'B 8 60', ': 12 4 0 two', 'E']

        when:
        active.undoRows()
        then:
        tracks*.beatToMs(12) == [1750d, 1500d]

        when:
        active.redoRows()
        then:
        tracks*.beatToMs(12) == [1750d, 2250d]
    }

    def 'switching singers changes grid and snapping while note edges and the playhead stay on the audio axis'() {
        given:
        def tracks = song('P1\nB 8 240\n: 16 4 0 one\nP2\nB 8 60\n: 10 1 0 two').splitTable()
        when:
        SwingUtilities.invokeAndWait {
            def sheet = new YassSheet()
            def viewport = new JViewport()
            viewport.setSize(800, 420)
            viewport.setExtentSize(new Dimension(800, 420))
            viewport.setView(sheet)
            sheet.setDuration(30000)
            tracks.each { sheet.addTable(it); it.setSheet(sheet) }
            sheet.setActiveTable(0)
            sheet.setZoom(30d)
            int start = sheet.toTimeline(1750)
            int cursor = sheet.toTimeline(1875)
            sheet.setPlayerPosition(cursor)
            assert sheet.timelineToBeat(start) == 16
            assert sheet.timelineToBeat(cursor) == 18
            def first = sheet.rects[0][tracks[0].modelData.findIndexOf { it.note }]
            def second = sheet.rects[1][tracks[1].modelData.findIndexOf { it.note }]
            assert first.x == second.x && first.width == second.width && first.width == 58
            sheet.setActiveTable(1)
            assert sheet.playerPosition == cursor
            assert sheet.fromTimeline(sheet.playerPosition) == 1875
            assert sheet.timelineToBeat(start) == 10
            assert sheet.timelineToBeat(cursor) == 11
            assert sheet.editTimeAt(cursor) == 2000
            assert sheet.beatToTimeline(11) == start + 60
            assert first.x == second.x && first.width == second.width
            sheet.setActiveTable(0)
            assert sheet.editTimeAt(cursor) == 1875
        }
        then:
        noExceptionThrown()
    }

    def 'shared and repeated sections contribute changes only to their singers and keep the original preamble'() {
        given:
        def table = song('B 0 90\nP0\nB 4 120\n: 4 1 0 both\nP1\nB 8 240\n: 8 2 0 one\nP2\nB 8 60\n: 8 4 0 two\nP1\nB 16 180\n: 16 2 0 more')
        def tracks = table.splitTable()
        def merged = YassTable.mergeTables(tracks, table.properties)

        expect:
        tracks*.tempoMap*.changes() == [[4:120d, 8:240d, 16:180d], [4:120d, 8:60d]]
        tracks*.beatToMs(4) == [750d, 750d]
        tracks*.firstNote*.text == ['both', 'both']
        merged.plainText.readLines().findAll { !it.startsWith('#') }.take(3) == ['B 0 90', 'P1', 'B 4 120']
        merged.splitTable()*.tempoMap*.changes() == tracks*.tempoMap*.changes()
        YassPlayer.fallbackDurationMicros(tracks) == 2250000L
    }

    def 'duet relative offsets restart at each singer while B beats and header precision survive #filename'() {
        given:
        def props = Stub(YassProperties) {
            getUsFormatVersion() >> UltrastarHeaderTagVersion.OLDY
            isLegacyDuet() >> true
            getProperty('duetsinger-tag', 'P') >> 'P'
        }
        def table = new YassTable()
        table.init(props)
        assert table.setText(header.replace('120', '120.125').replace('250', '250.5') +
                '#RELATIVE:YES\nP 1\nB 8 240\n: 0 4 0 one\n- 12\n: 4 2 0 next\nP 2\nB 8 60\n: 10 1 0 two\nE')
        def tracks = table.splitTable()
        def file = new File(folder, filename)

        when:
        def result = YassTable.mergeTables(tracks, props).writeSongFile(file.path)
        def reopened = new YassTable()
        reopened.init(props)

        then:
        result.written()
        result.verificationIssue() == null
        reopened.loadFile(file.path)
        reopened.BPM == 120.125d
        reopened.gap == 250.5d
        reopened.splitTable()*.tempoMap*.changes() == [[8:240d], [8:60d]]
        reopened.splitTable().collect { it.modelData.findAll { row -> row.note }*.beatInt } == [[0, 16], [10]]
        file.text.readLines().containsAll(['P 1', 'P 2'])

        where:
        filename << ['legacy.txt', 'legacy.txt.bak']
    }

    def 'switching back to the unchanged singer keeps Save enabled and saves the edited duet'() {
        given:
        def file = new File(folder, 'save.txt')
        def table = song('#LANGUAGE:English\nP1\n: 12 4 0 one\nP2\nB 8 240\n: 16 4 0 two')
        table.dir = folder.path
        table.filename = file.name
        def props = table.properties
        def player = Stub(YassPlayer, constructorArgs: [null, props])
        def lyrics = Stub(YassLyrics, constructorArgs: [props])
        YassActions actions
        def sheet = new YassSheet()
        int cursor

        when:
        SwingUtilities.invokeAndWait {
            def viewport = new JViewport()
            viewport.setSize(800, 420)
            viewport.setView(sheet)
            sheet.setDuration(30000)
            actions = new YassActions(sheet, player, lyrics)
            actions.@prop = props
            actions.@main = new JPanel()
            actions.tab = actions.@main
            table.splitTable().each { source ->
                def track = new YassTable()
                track.init(props)
                assert track.loadTable(source, true)
                track.setSaved(true)
                sheet.addTable(track)
                track.setSheet(sheet)
                actions.@openTables.add(track)
            }
            sheet.setActiveTable(1)
            sheet.setZoom(30d)
            actions.setActiveTable(sheet.activeTable)
            sheet.activeTable.setBpmChanges([8:60d])
            cursor = sheet.toTimeline(1812.5d)
            sheet.setPlayerPosition(cursor)
            actions.activateTrack(0)
        }
        SwingUtilities.invokeAndWait {
            assert sheet.activeTable.isSaved()
            assert sheet.playerPosition == cursor
            assert sheet.snapTimelineX(cursor) == sheet.beatToTimeline(13)
            assert actions.@saveTrack.enabled
            actions.save(actions.currentSongTracks())
            assert !actions.@saveTrack.enabled
        }

        then:
        file.readLines('UTF-8').findAll { !it.startsWith('#') } ==
                ['P1', ': 12 4 0 one', 'P2', 'B 8 60', ': 16 4 0 two', 'E']

        cleanup:
        if (actions != null) {
            KeyboardFocusManager.currentKeyboardFocusManager.removeKeyEventDispatcher(actions.@editorKeyDispatcher)
        }
    }

    def 'tap recording snaps both edges using the local tempo'() {
        given:
        def table = song('B 8 240\n: 0 1 0 one\n: 1 1 0 two')
        def taps = new Vector<Long>([250000L, 1000000L, 1250000L, 1500000L])

        when:
        YassTapNotes.evaluateTaps(table, taps, [], Timebase.NORMAL)

        then:
        table.modelData.findAll { it.note }.collect { [it.beatInt, it.lengthInt] } == [[0, 6], [8, 4]]
    }

    def 'sheet coordinates and group drag preview follow time on both sides of a change'() {
        given:
        def table = song('B 8 240\n: 0 4 0 one\n: 6 6 0 two\n: 12 4 0 three')
        int first = table.modelData.findIndexOf { it.note }
        when:
        SwingUtilities.invokeAndWait {
            def sheet = new YassSheet()
            def viewport = new JViewport()
            viewport.setSize(800, 420)
            viewport.setExtentSize(new Dimension(800, 420))
            viewport.setView(sheet)
            sheet.setDuration(30000)
            sheet.addTable(table)
            table.setSheet(sheet)
            sheet.setActiveTable(table)
            sheet.setZoom(30d)
            assert sheet.beatToTimeline(8) - sheet.beatToTimeline(0) == 240
            assert sheet.beatToTimeline(16) - sheet.beatToTimeline(8) == 120
            assert (0..24).every { sheet.timelineToBeat(sheet.beatToTimeline(it)) == it }
            assert sheet.rect[first + 1].width == 118
            table.setRowSelectionInterval(first, first + 1)
            def rect = sheet.rect[first]
            sheet.beginCenterDragPreview(first, rect, table.getRowAt(first))
            sheet.updateCenterDragPreview(rect, sheet.beatToTimeline(8) + 1, (int) rect.y, rect.pageMin)
            assert rect.width == 58
            assert sheet.rect[first + 1].x == sheet.beatToTimeline(14) + 1
            sheet.clearCenterDragPreview(true)
            assert rect.width == 118
        }
        then:
        noExceptionThrown()
    }
}
