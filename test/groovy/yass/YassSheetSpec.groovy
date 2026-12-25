package yass

import spock.lang.Specification

import javax.swing.JViewport
import javax.swing.SwingUtilities
import java.awt.image.BufferedImage
import java.awt.Color
import java.awt.Dimension
import java.awt.Graphics
import java.awt.Point
import java.awt.event.MouseEvent

class YassSheetSpec extends Specification {

    def 'a fitted page stays visible when moving or resizing notes and fits again on return'() {
        given:
        I18.setDefaultLanguage()
        def previousZoomMode = YassTable.zoomMode

        when:
        SwingUtilities.invokeAndWait {
            def sheet = scrollingSheet(absolutePitch)
            def table = sheet.activeTable
            table.setRowSelectionInterval(first, last)
            if (absolutePitch) {
                sheet.viewPosition = new Point((int) sheet.viewPosition.x, (int) sheet.viewPosition.y + 10)
            }
            def original = sheet.viewPosition
            def zoom = sheet.beatSize
            assert (5..7).every { sheet.isVisible(it) }
            table."$edit"(delta)
            assert sheet.beatSize < zoom
            assert sheet.viewPosition.y == original.y
            assert (5..7).every { sheet.isVisible(it) }

            table."$edit"(-delta)
            assert sheet.beatSize == zoom
            assert sheet.viewPosition == original
            assert (5..7).every { sheet.isVisible(it) }
        }

        then:
        noExceptionThrown()

        cleanup:
        YassTable.zoomMode = previousZoomMode

        where:
        absolutePitch | first | last | edit               | delta
        true          | 5     | 5    | 'shiftBeat'        | -5
        true          | 7     | 7    | 'shiftBeat'        | 5
        true          | 5     | 5    | 'shiftLeftEndian'  | -5
        true          | 7     | 7    | 'shiftRightEndian' | 5
        true          | 5     | 6    | 'shiftLeftEndian'  | -2
        true          | 6     | 7    | 'shiftRightEndian' | 2
        true          | 6     | 7    | 'shiftBeat'        | 5
        false         | 5     | 5    | 'shiftBeat'        | -5
        false         | 7     | 7    | 'shiftRightEndian' | 5
    }

    def 'dragging beyond the page and back keeps the whole page visible during the drag'() {
        given:
        I18.setDefaultLanguage()
        def previousZoomMode = YassTable.zoomMode

        when:
        SwingUtilities.invokeAndWait {
            def sheet = scrollingSheet(absolutePitch)
            def table = sheet.activeTable
            sheet.addPropertyChangeListener('relLeft', { table.shiftLeftEndian(it.newValue as int) })
            sheet.addPropertyChangeListener('relRight', { table.shiftRightEndian(it.newValue as int) })
            def original = sheet.viewPosition
            def zoom = sheet.beatSize
            int row = left ? 5 : 7
            def note = sheet.rect[row]
            def handle = left ? note.minX + 3 : note.maxX - 3
            int x = (int) (resize ? handle : note.centerX) - (int) original.x
            int y = (int) note.centerY
            def mouse = { int id, int offset ->
                sheet.lastDragTime = -1L
                sheet.dispatchEvent(new MouseEvent(sheet, id, 0,
                        id == MouseEvent.MOUSE_RELEASED ? 0 : MouseEvent.BUTTON1_DOWN_MASK,
                        (int) sheet.viewPosition.x + x + offset, y, 1, false, MouseEvent.BUTTON1))
            }
            mouse(MouseEvent.MOUSE_PRESSED, 0)
            2.times {
                mouse(MouseEvent.MOUSE_DRAGGED, (int) zoom * (left ? -6 : 6))
                assert sheet.beatSize < zoom
                assert (5..7).every { sheet.isVisible(it) }
                assert table.getRowAt(row).lengthInt == (resize ? 12 : 6)
                assert left ? note.minX == sheet.beatToTimeline(26) + 1 : note.maxX == sheet.beatToTimeline(60) - 1
            }
            mouse(MouseEvent.MOUSE_DRAGGED, 0)
            assert sheet.beatSize == zoom
            assert sheet.viewPosition == original
            // No timing change remains to enter in the undo history.
            table.setPreventUndo(false)
            mouse(MouseEvent.MOUSE_RELEASED, 0)
            assert table.getRowAt(row).beatInt == (left ? 32 : 48)
            assert table.getRowAt(row).lengthInt == 6
        }

        then:
        noExceptionThrown()

        cleanup:
        YassTable.zoomMode = previousZoomMode

        where:
        absolutePitch | resize | left
        true          | false  | false
        true          | true   | false
        true          | false  | true
        true          | true   | true
        false         | false  | false
        false         | true   | false
        false         | false  | true
        false         | true   | true
    }

    def 'editing inside a manually zoomed timeline preserves the chosen window'() {
        given:
        I18.setDefaultLanguage()
        def previousZoomMode = YassTable.zoomMode

        when:
        SwingUtilities.invokeAndWait {
            def sheet = scrollingSheet(true)
            sheet.setVisibleWindowMs(2500, 9000)
            def original = sheet.viewPosition
            def zoom = sheet.beatSize
            sheet.activeTable.shiftBeat(1)
            assert sheet.viewPosition == original
            assert sheet.beatSize == zoom
        }

        then:
        noExceptionThrown()

        cleanup:
        YassTable.zoomMode = previousZoomMode
    }

    def 'clicking or holding a scroll arrow preserves the view after release'() {
        given:
        I18.setDefaultLanguage()
        def previousZoomMode = YassTable.zoomMode
        YassSheet sheet
        Point scrolledView
        double zoom

        when:
        SwingUtilities.invokeAndWait {
            sheet = scrollingSheet(absolutePitch)
            zoom = sheet.beatSize
            def originalView = new Point(sheet.viewPosition)
            mouseAtScrollArrow(sheet, MouseEvent.MOUSE_PRESSED, right)
            def timer = sheet.slideTimer
            // Advance repeats on the EDT without depending on wall-clock timing.
            repeats.times {
                timer.actionListeners.each { it.actionPerformed(null) }
            }
            scrolledView = new Point(sheet.viewPosition)
            assert scrolledView.x == originalView.x + (right ? 10 : -10) * (repeats + 1)
            assert scrolledView.y == originalView.y
            mouseAtScrollArrow(sheet, MouseEvent.MOUSE_RELEASED, right)
            assert !timer.running
            // A callback already queued before release must not move the view.
            timer.actionListeners.each { it.actionPerformed(null) }
        }
        SwingUtilities.invokeAndWait {}

        then:
        sheet.viewPosition == scrolledView
        sheet.beatSize == zoom

        cleanup:
        SwingUtilities.invokeAndWait {
            if (sheet != null) {
                mouseAtScrollArrow(sheet, MouseEvent.MOUSE_RELEASED, right)
            }
            YassTable.zoomMode = previousZoomMode
        }

        where:
        right | absolutePitch | repeats
        false | false         | 0
        true  | false         | 0
        false | true          | 0
        true  | true          | 0
        false | false         | 3
        true  | false         | 3
        false | true          | 3
        true  | true          | 3
    }

    def 'scroll repeats pause outside the arrow and stop when released outside'() {
        given:
        I18.setDefaultLanguage()
        def previousZoomMode = YassTable.zoomMode
        YassSheet sheet

        when:
        SwingUtilities.invokeAndWait {
            sheet = scrollingSheet(false)
            mouseAtScrollArrow(sheet, MouseEvent.MOUSE_PRESSED, right)
            def timer = sheet.slideTimer
            def beforeLeaving = new Point(sheet.viewPosition)
            int outsideX = sheet.viewPosition.x + 400
            sheet.dispatchEvent(new MouseEvent(sheet, MouseEvent.MOUSE_DRAGGED, 0,
                    MouseEvent.BUTTON1_DOWN_MASK, outsideX, 200,
                    0, false, MouseEvent.NOBUTTON))
            timer.actionListeners.each { it.actionPerformed(null) }
            assert sheet.viewPosition == beforeLeaving

            mouseAtScrollArrow(sheet, MouseEvent.MOUSE_DRAGGED, right)
            timer.actionListeners.each { it.actionPerformed(null) }
            assert sheet.viewPosition.x == beforeLeaving.x + (right ? 10 : -10)

            sheet.dispatchEvent(new MouseEvent(sheet, MouseEvent.MOUSE_DRAGGED, 0,
                    MouseEvent.BUTTON1_DOWN_MASK, outsideX, 200,
                    0, false, MouseEvent.NOBUTTON))
            def beforeRelease = new Point(sheet.viewPosition)
            sheet.dispatchEvent(new MouseEvent(sheet, MouseEvent.MOUSE_RELEASED, 0,
                    0, outsideX, 200, 1, false, MouseEvent.BUTTON1))
            assert !timer.running
            timer.actionListeners.each { it.actionPerformed(null) }
            assert sheet.viewPosition == beforeRelease
        }

        then:
        noExceptionThrown()

        cleanup:
        SwingUtilities.invokeAndWait {
            if (sheet != null) {
                mouseAtScrollArrow(sheet, MouseEvent.MOUSE_RELEASED, right)
            }
            YassTable.zoomMode = previousZoomMode
        }

        where:
        right << [false, true]
    }

    def 'playback clears the previous cursor after #change'() {
        given:
        I18.setDefaultLanguage()
        def previousZoomMode = YassTable.zoomMode

        when:
        SwingUtilities.invokeAndWait {
            def screen = new BufferedImage(800, 420, BufferedImage.TYPE_INT_RGB)
            def sheet = new YassSheet() {
                @Override
                Graphics getGraphics() {
                    def g = screen.createGraphics()
                    Point view = getViewPosition()
                    g.translate(-view.@x, -view.@y)
                    return g
                }
            }
            scrollingSheet(false, sheet)
            sheet.setColors(([Color.GRAY] * YassSheet.COLORSET_COUNT) as Color[])
            def paintSheet = {
                def g = sheet.graphics
                try {
                    sheet.paintComponent(g)
                } finally {
                    g.dispose()
                }
            }
            paintSheet()
            int left = sheet.viewPosition.x
            long first = sheet.fromTimeline(left + 200)
            long second = sheet.fromTimeline(left + advance)
            int oldX = sheet.toTimeline(first) - left
            assert sheet.preparePlayback(first, second + 1000)
            sheet.updatePlayback(first)
            assert screen.getRGB(oldX, 100) != sheet.image.getRGB(oldX, 100)

            if (resize) {
                sheet.parent.extentSize = new Dimension(720, 420)
                paintSheet()
            } else {
                sheet.image.flush()
                sheet.backBuffer.flush()
            }
            sheet.updatePlayback(second)
            int newX = sheet.toTimeline(second) - (int) sheet.viewPosition.x
            assert sheet.message == ''
            assert screen.getRGB(oldX, 100) == sheet.image.getRGB(oldX, 100)
            assert screen.getRGB(newX, 100) != sheet.image.getRGB(newX, 100)
            def cursor = new Color(screen.getRGB(newX, 100))
            assert cursor.red > cursor.green
        }

        then:
        noExceptionThrown()

        cleanup:
        YassTable.zoomMode = previousZoomMode

        where:
        change                               | resize | advance
        'flushing the display buffers'       | false  | 400
        'resizing the editor'                | true   | 400
        'a buffer flush and a page change'   | false  | 1200
    }

    private static YassSheet scrollingSheet(boolean absolutePitch, YassSheet sheet = new YassSheet()) {
        def table = new YassTable()
        table.addRow(new YassRow('#TITLE:Manual scrolling'))
        4.times { page ->
            3.times { note ->
                table.addRow(new YassRow(':', (page * 32 + note * 8) as String,
                        '6', '10', 'La '))
            }
            table.addRow(new YassRow('-', (page * 32 + 24) as String, '', '', ''))
        }
        table.addRow(new YassRow('E', '', '', '', ''))
        def viewport = new JViewport()
        viewport.setSize(800, 420)
        viewport.setExtentSize(new Dimension(800, 420))
        viewport.setView(sheet)
        sheet.setDuration(120000)
        sheet.addTable(table)
        table.setSheet(sheet)
        sheet.setActiveTable(table)
        sheet.enablePan(true)
        sheet.setAbsolutePitchViewEnabled(absolutePitch)
        sheet.update()
        YassTable.zoomMode = YassTable.ZOOM_ONE
        table.setRowSelectionInterval(5, 5)
        table.zoomPage()
        sheet.setPlayerPosition(sheet.beatToTimeline(table.getRowAt(6).beatInt))
        assert sheet.viewPosition.x > 100
        sheet
    }

    private static void mouseAtScrollArrow(YassSheet sheet, int eventId, boolean right) {
        int x = sheetCoordinate(sheet, right ? 'getNextSlideButtonX' : 'getPrevSlideButtonX') + 10
        int y = sheetCoordinate(sheet, 'getStickySideButtonTop') + 10
        sheet.dispatchEvent(new MouseEvent(sheet, eventId, 0,
                eventId != MouseEvent.MOUSE_RELEASED ? MouseEvent.BUTTON1_DOWN_MASK : 0,
                x, y, 1, false, MouseEvent.BUTTON1))
    }

    private static int sheetCoordinate(YassSheet sheet, String methodName) {
        def method = YassSheet.getDeclaredMethod(methodName)
        method.accessible = true
        method.invoke(sheet) as int
    }

    def 'returns no visible note when rectangles are not initialized yet'() {
        given:
        def sheet = new YassSheet()

        expect:
        sheet.firstVisibleNote() == -1
        sheet.nextNote(0) == -1
        sheet.firstVisibleNote(0) == -1
        sheet.nextNote(0, 0) == -1
    }

    def 'resize refresh skips rendering while no active table is attached'() {
        given:
        def sheet = new YassSheet()
        def viewport = new JViewport()
        viewport.setExtentSize(new Dimension(400, 240))
        viewport.setSize(400, 240)
        viewport.setView(sheet)
        sheet.setSize(400, 240)
        setPrivateField(sheet, 'image', new BufferedImage(400, 240, BufferedImage.TYPE_INT_ARGB))

        when:
        sheet.refreshImage()

        then:
        noExceptionThrown()
    }

    def 'undo restores absolute pitch window while keeping the current viewport'() {
        given:
        I18.setDefaultLanguage()

        and:
        def table = new YassTable()
        table.addRow(new YassRow(':', '0', '8', '-5', 'One '))
        table.addRow(new YassRow(':', '8', '8', '7', 'Two '))
        table.addRow(new YassRow('E', '', '', '', ''))
        def sheet = new YassSheet()
        def viewport = new JViewport()
        viewport.setExtentSize(new Dimension(1200, 420))
        viewport.setSize(1200, 420)
        viewport.setView(sheet)
        sheet.setSize(3000, 420)
        sheet.addTable(table)
        table.setSheet(sheet)
        sheet.setActiveTable(table)

        and:
        table.setRowSelectionInterval(0, 1)
        sheet.setAbsolutePitchViewEnabled(true)
        sheet.setAbsolutePitchWindow(12, 12)
        int originalWindowStart = sheet.getAbsolutePitchWindowStart()
        int originalWindowSpan = sheet.getAbsolutePitchWindowSpan()
        sheet.setViewPosition(new Point(321, (int) sheet.getViewPosition().y))
        table.addUndo()

        when:
        sheet.setAbsolutePitchWindow(0, 36)
        sheet.setViewPosition(new Point(654, (int) sheet.getViewPosition().y))
        int currentViewX = sheet.getViewPosition().x
        table.addUndo()
        table.undoRows()

        then:
        sheet.getAbsolutePitchWindowStart() == originalWindowStart
        sheet.getAbsolutePitchWindowSpan() == originalWindowSpan
        sheet.getViewPosition().x == currentViewX
    }

    def 'recording rolling mode temporarily forces absolute pitch view and restores relative view afterwards'() {
        given:
        def sheet = new YassSheet()
        sheet.enablePan(true)
        sheet.setAbsolutePitchViewEnabled(false)

        expect:
        !sheet.isAbsolutePitchViewEnabled()
        sheet.isPanEnabled()

        when:
        sheet.setRecordingRollingMode(true)

        then:
        sheet.isAbsolutePitchViewEnabled()
        sheet.isPanEnabled()

        when:
        sheet.setRecordingRollingMode(false)

        then:
        !sheet.isAbsolutePitchViewEnabled()
        sheet.isPanEnabled()
    }

    private static void setPrivateField(Object target, String fieldName, Object value) {
        def field = target.class.getDeclaredField(fieldName)
        field.accessible = true
        field.set(target, value)
    }
}
