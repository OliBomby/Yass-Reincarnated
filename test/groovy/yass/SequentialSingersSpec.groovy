package yass

import spock.lang.Specification
import spock.lang.TempDir

import javax.swing.*
import java.awt.KeyboardFocusManager
import yass.autocorrect.YassAutoCorrect

class SequentialSingersSpec extends Specification {
    @TempDir File folder
    private final String header = '#TITLE:Voices\n#ARTIST:Test\n#LANGUAGE:English\n#BPM:120\n#GAP:250\n#VERSION:1.1.0\n'
    private YassProperties props

    def setup() {
        I18.setDefaultLanguage()
        props = Stub(YassProperties) {
            getUsFormatVersion() >> UltrastarHeaderTagVersion.SHINY
            isUnityOrNewer() >> true
            isShinyOrNewer() >> true
        }
    }

    private YassTable song(String text) {
        def table = new YassTable()
        table.init(props)
        assert table.setText(header + text + '\nE')
        table
    }

    def 'a positive marker selects just that singer, including repeated and out-of-order sections'() {
        given:
        def table = song('''#P3:Kasane Teto
#P1:One
#DUETSINGERP2:Two
#P4:Four
P3
B 4 200
: 4 2 7 third
- 8
P 2
: 1 4 1 second
P4
: 0 2 3 fourth
P1
: 1 1 2 first
P 3
B 9 80
* 10 2 8 more''')
        def tracks = table.splitTable()

        expect:
        table.playerCount == 4
        table.duetSingerNamesAsString == 'One/Two/Kasane Teto/Four'
        tracks*.duetTrack == [1, 2, 3, 4]
        tracks*.duetTrackName == ['One', 'Two', 'Kasane Teto', 'Four']
        tracks*.tempoMap*.changes() == [[:], [:], [4:200d, 9:80d], [:]]
        tracks.collect { it.modelData.findAll { r -> r.noteOrPageBreak }*.toString() } ==
                [[': 1 1 2 first'], [': 1 4 1 second'], [': 4 2 7 third', '- 8', '* 10 2 8 more'], [': 0 2 3 fourth']]
        tracks.every { !it.plainText.contains('#P') && !it.plainText.contains('DUETSINGER') }

        when:
        tracks[2].setDuetTrack(3, 'T')
        def merged = YassTable.mergeTables(tracks, props)

        then:
        merged.plainText.readLines().findAll { it.startsWith('#P') } == ['#P1:One', '#P2:Two', '#P3:T', '#P4:Four']
        merged.plainText.readLines().findAll { it.startsWith('P') } == ['P1', 'P2', 'P3', 'P4']
        merged.splitTable()*.plainText == tracks*.plainText
    }

    def 'names, notes, breaks and tempos survive text, editor and disk round trips for 35 singers in #filename'() {
        given:
        def ids = 1..35
        def names = ids.collect { it == 10 ? '十番: Tén · Ten' : "Singer $it".toString() }
        def headers = ids.collect { "#P$it:${names[it - 1]}" }
        def body = ids.collect { "P$it\nB 4 ${100 + it}\n: 0 2 0 a$it\n- 6\n: 8 1 2 b$it" }
        def original = song((headers + body).join('\n'))
        def file = new File(folder, filename)
        def reopened = new YassTable()
        reopened.init(props)

        when:
        def tracks = original.splitTable()
        def merged = YassTable.mergeTables(tracks, props)
        def result = merged.writeSongFile(file.path)

        then:
        result.written()
        result.verificationIssue() == null
        reopened.loadFile(file.path)
        reopened.playerCount == 35
        reopened.getDuetSingerName(9) == '十番: Tén · Ten'
        reopened.splitTable()*.duetTrackName == names
        reopened.splitTable()*.plainText == tracks*.plainText
        reopened.plainText.readLines().findAll { it.startsWith('#P') } == headers*.toString()
        reopened.plainText.readLines().findAll { !it.startsWith('#') } == (body.join('\n') + '\nE').readLines()

        where:
        filename << ['voices.txt', 'voices.txt.bak']
    }

    def 'creating a multitrack keeps P1 and gives every singer a header with copy notes set to #copyNotes'() {
        given:
        def solo = song('B 0 90\n: 0 4 5 line\n- 6\n: 8 2 3 next')
        def names = ['Alex', 'Alex', '', 'D']
        def multi = YassTable.createSingers(solo, names, copyNotes, props)
        def reopened = new YassTable()
        reopened.init(props)

        when:
        def file = new File(folder, 'created.txt')
        def result = multi.writeSongFile(file.path)
        assert reopened.loadFile(file.path)
        def tracks = reopened.splitTable()

        then:
        result.written()
        result.verificationIssue() == null
        tracks*.duetTrackName == names
        tracks[0].plainText == solo.plainText
        tracks.tail().every { track ->
            track.BPM == 120 && track.gap == 250 &&
                    (copyNotes ? track.plainText == solo.plainText :
                            track.plainText.readLines().findAll { !it.startsWith('#') } == ['E'])
        }
        reopened.setDuetSingerName(2, 'Kasane Teto')
        reopened.plainText.readLines().findAll { it.startsWith('#P3:') } == ['#P3:Kasane Teto']
        solo.playerCount == 1
        solo.splitTable() == null

        where:
        copyNotes << [false, true]
    }

    private YassActions editor(YassTable song, YassSheet sheet, int active) {
        song.dir = folder.path
        song.filename = 'parts.txt'
        def player = Stub(YassPlayer, constructorArgs: [null, props])
        def lyrics = Stub(YassLyrics, constructorArgs: [props])
        def auto = Stub(YassAutoCorrect)
        YassActions actions
        SwingUtilities.invokeAndWait {
            def viewport = new JViewport()
            viewport.setSize(800, 420)
            viewport.setView(sheet)
            sheet.setDuration(30000)
            actions = new YassActions(sheet, player, lyrics)
            actions.@prop = props
            actions.@auto = auto
            actions.@main = new JPanel()
            actions.@trackComponent = new JPanel()
            actions.tab = actions.@main
            song.splitTable().each { source ->
                def track = actions.createNextTable()
                track.loadTable(source, true)
                track.setSaved(true)
            }
            sheet.setActiveTable(active)
            actions.setActiveTable(sheet.activeTable)
            actions.updateActions()
        }
        actions
    }

    def 'adding singers from P2 backs up and saves all parts with copy notes set to #copyNotes'() {
        given:
        def song = song('#P1:One\n#P2:Two\nP1\n: 0 2 1 one\nP2\nB 4 200\n: 4 2 2 two')
        def sheet = new YassSheet()
        def actions = editor(song, sheet, 1)
        def backup = new File(folder, 'parts.txt.bak')
        def file = new File(folder, 'parts.txt')

        when:
        SwingUtilities.invokeAndWait {
            actions.addSingers(['Kasane Teto', 'Four'], 3, copyNotes)
        }
        SwingUtilities.invokeAndWait {
            assert sheet.activeTable.duetTrack == 3
            assert actions.@openTables*.duetTrackCount == [4, 4, 4, 4]
            assert sheet.activeTable.tempoMap.changes() == (copyNotes ? [4:200d] : [:])
            assert sheet.activeTable.firstNote?.text == (copyNotes ? 'two' : null)
            if (copyNotes) {
                sheet.activeTable.firstNote.setText('third')
            } else {
                def rows = sheet.activeTable.modelData
                assert rows.last().end
                rows.add(rows.size() - 1, new YassRow(':', '4', '2', '2', 'third'))
                sheet.init()
            }
            actions.activateTrack(0)
        }
        new YassAutoSave(actions.firstTable()).run()

        then:
        backup.readLines('UTF-8').containsAll(['#P3:Kasane Teto','P3',': 4 2 2 third','P4'])
        actions.@openTables.every { it.autosaved }
        actions.@saveTrack.enabled

        when:
        SwingUtilities.invokeAndWait {
            actions.exchangeTracks([0, 2, 1, 3] as int[])
            actions.save(actions.currentSongTracks())
        }
        def reopened = new YassTable()
        reopened.init(props)

        then:
        reopened.loadFile(file.path)
        reopened.splitTable()*.duetTrackName == ['One', 'Kasane Teto', 'Two', 'Four']
        reopened.splitTable()*.firstNote*.text == ['one', 'third', 'two', copyNotes ? 'two' : null]
        reopened.splitTable().last().tempoMap.changes() == (copyNotes ? [4:200d] : [:])
        !actions.@saveTrack.enabled

        cleanup:
        if (actions != null) {
            KeyboardFocusManager.currentKeyboardFocusManager.removeKeyEventDispatcher(actions.@editorKeyDispatcher)
        }

        where:
        copyNotes << [false, true]
    }

    def 'removing P#removed from #count singers renumbers parts and headers in backups and saves'() {
        given:
        def ids = 1..count
        def headers = ids.collect { "#P$it:Name$it" }
        def parts = ids.collect { "P$it\nB 4 ${100 + it}\n: 4 2 2 line$it\n- 8\n: 10 2 3 end$it" }
        def original = song((headers + parts).join('\n'))
        def file = new File(folder, 'parts.txt')
        file.setText(original.plainText, 'UTF-8')
        def backup = new File(folder, 'parts.txt.bak')
        def sheet = new YassSheet()
        def actions = editor(original, sheet, removed - 1)
        def remaining = ids - removed
        def expectedNames = remaining.collect { "Name$it".toString() }
        def expectedNumbers = (1..<count).toList()

        when:
        SwingUtilities.invokeAndWait {
            assert actions.@removeSinger.enabled
            assert actions.@createDuet.getValue(Action.NAME) == 'Add Tracks...'
            assert actions.@removeSinger.getValue(Action.NAME) == 'Remove Track...'
            assert actions.@renameTrack.getValue(Action.NAME) == 'Rename Track...'
            assert actions.@exchangeTracks.getValue(Action.NAME) == (count == 2 ? 'Swap Tracks' : 'Reorder Tracks...')
            assert actions.@saveTrackAs.getValue(Action.NAME) == 'Save Track as Solo...'
            actions.removeActiveSinger()
            assert actions.@activateTrack1.getValue(Action.NAME) == 'Go to P1'
            assert actions.@activateNextTrack.getValue(Action.NAME) == 'Next Track'
            assert actions.@activatePrevTrack.getValue(Action.NAME) == 'Previous Track'
            assert actions.@exchangeTracks.enabled == (count > 2)
            assert actions.@openTables*.duetTrack == expectedNumbers
            assert actions.@openTables*.duetTrackCount == [count - 1] * (count - 1)
            assert actions.@openTables*.duetTrackName == expectedNames
            assert sheet.tableCount == count - 1
            assert sheet.activeTable.duetTrack == Math.min(removed, count - 1)
            assert actions.@removeSinger.enabled == (count > 2)
            assert actions.@saveTrack.enabled
            if (count == 2) actions.removeActiveSinger()
        }
        new YassAutoSave(actions.firstTable()).run()

        then:
        file.getText('UTF-8') == original.plainText
        backup.exists()
        actions.@saveTrack.enabled

        when:
        SwingUtilities.invokeAndWait { actions.save(actions.currentSongTracks()) }

        then:
        !actions.@saveTrack.enabled
        [file, backup].each { saved ->
            def reopened = new YassTable()
            reopened.init(props)
            assert reopened.loadFile(saved.path)
            def lines = reopened.plainText.readLines()
            assert lines.findAll { it.startsWith('#P') } ==
                    expectedNumbers.collect { "#P$it:${expectedNames[it - 1]}".toString() }
            assert lines.findAll { it.startsWith('P') } == expectedNumbers.collect { "P$it".toString() }
            def tracks = reopened.splitTable()
            assert tracks*.duetTrackName == expectedNames
            assert tracks*.tempoMap*.changes() == remaining.collect { [4:100d + it] }
            assert tracks.collect { it.modelData.findAll { row -> row.noteOrPageBreak }*.toString() } ==
                    remaining.collect { [": 4 2 2 line$it".toString(), '- 8', ": 10 2 3 end$it".toString()] }
        }

        cleanup:
        if (actions != null) {
            KeyboardFocusManager.currentKeyboardFocusManager.removeKeyEventDispatcher(actions.@editorKeyDispatcher)
        }

        where:
        count | removed
        4     | 2
        4     | 4
        10    | 1
        2     | 1
        2     | 2
    }

    def 'undoing a singer edit cannot restore an old number or hide an unsaved removal'() {
        given:
        def original = song('#P1:One\n#P2:Two\nP1\n: 0 2 1 one\nP2\n: 4 2 2 two')
        def sheet = new YassSheet()
        def actions = editor(original, sheet, 0)

        when:
        SwingUtilities.invokeAndWait {
            def survivor = sheet.getTable(1)
            survivor.setPreventAutoCheck(true)
            survivor.addUndo()
            survivor.setDuetTrack(2, 'Edited')
            survivor.setSaved(false)
            survivor.addUndo()
            actions.removeActiveSinger()
            survivor.undoRows()
            assert survivor.singerLabel() == 'P1 · Two'
            assert actions.@saveTrack.enabled
            survivor.redoRows()
            assert survivor.singerLabel() == 'P1 · Edited'
        }

        then:
        noExceptionThrown()

        cleanup:
        if (actions != null) {
            KeyboardFocusManager.currentKeyboardFocusManager.removeKeyEventDispatcher(actions.@editorKeyDispatcher)
        }
    }

    def 'dynamic singer controls handle double digits and reorder by source position'() {
        when:
        SwingUtilities.invokeAndWait {
            def panel = new SingerPanel(9, 'P3')
            assert !panel.copyNotes()
            panel.@copyNotes.doClick()
            assert panel.copyNotes()
            assert !new SingerPanel(1, 'P1').copyNotes()
            assert !new SingerPanel(9, 'P3').copyNotes()
            panel.addField().text = 'Ten'
            assert panel.names() == ['', 'Ten']
            panel.@remove.doClick()
            assert panel.names() == ['']
            assert !panel.@remove.enabled
            def tracks = YassTable.createSingers(song(': 0 2 1 line'), ['Alex'] * 12, false, props).splitTable()
            def order = new SingerPanel.Order(tracks)
            order.@list.selectedIndex = 9
            order.@up.doClick()
            assert order.indices().toList() == [0,1,2,3,4,5,6,7,9,8,10,11]
            order.@down.doClick()
            assert order.indices().toList() == (0..11)
        }

        then:
        noExceptionThrown()
    }
}
