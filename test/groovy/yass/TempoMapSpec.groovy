package yass

import spock.lang.Specification
import spock.lang.TempDir

import javax.swing.*
import java.awt.Dimension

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

    def 'editor can create the first point and remove the last without mutating the song'() {
        given:
        def table = song(': 0 4 0 test')
        when:
        SwingUtilities.invokeAndWait {
            def editor = new TempoEditor(table, 12)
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

    def 'duet player sections each start with the shared tempo map'() {
        given:
        def table = song('P1\nB 8 240\n: 12 4 0 one\nP2\nB 8 240\n: 16 4 0 two')
        def tracks = table.splitTable()

        expect:
        tracks.size() == 2
        tracks.every { it.beatToMs(16) == 1750 }
        table.plainText.readLines().findAll { !it.startsWith('#') } ==
                ['P1', 'B 8 240', ': 12 4 0 one', 'P2', 'B 8 240', ': 16 4 0 two', 'E']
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
