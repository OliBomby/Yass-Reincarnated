package yass;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.util.Locale;
import java.util.TreeMap;

/** Stages tempo edits until the user applies the entire map. */
final class TempoEditor extends JPanel {
    private final DefaultTableModel rows = new DefaultTableModel(new String[]{
            I18.get("tempo_beat"), "BPM", I18.get("tempo_time")}, 0) {
        @Override public boolean isCellEditable(int row, int column) {
            return column != 2;
        }
    };
    private final JTable grid = new JTable(rows);
    private final JLabel status = new JLabel();
    private final JButton apply = new JButton(I18.get("create_lyrics_paste_apply"));
    private final JButton cancel = new JButton(I18.get("wizard_cancel"));
    private final YassTable song;
    private final int cursor;
    private TempoMap draft;

    TempoEditor(YassTable song, int cursor) {
        super(new BorderLayout(0, 10));
        this.song = song;
        this.cursor = Math.clamp(cursor, 0, TempoMap.MAX_BEAT);
        setBorder(BorderFactory.createEmptyBorder(14, 16, 12, 16));
        add(new JLabel(I18.get("tempo_hint")), BorderLayout.NORTH);
        grid.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        grid.setRowHeight(Math.max(26, grid.getRowHeight()));
        grid.setPreferredScrollableViewportSize(new Dimension(435, grid.getRowHeight() * 7));
        grid.getTableHeader().setReorderingAllowed(false);
        grid.putClientProperty("terminateEditOnFocusLost", true);
        grid.setFillsViewportHeight(true);
        add(new JScrollPane(grid), BorderLayout.CENTER);
        JPanel footer = new JPanel(new BorderLayout(0, 8));
        footer.add(status, BorderLayout.NORTH);
        JPanel buttons = new JPanel(new BorderLayout(4, 0));
        JButton add = new JButton(I18.get("convert_add"));
        JButton remove = new JButton(I18.get("mpop_update_remove"));
        buttons.add(add, BorderLayout.WEST);
        buttons.add(remove, BorderLayout.CENTER);
        footer.add(buttons, BorderLayout.WEST);
        JPanel confirm = new JPanel(new BorderLayout(4, 0));
        confirm.add(cancel, BorderLayout.CENTER);
        confirm.add(apply, BorderLayout.EAST);
        footer.add(confirm, BorderLayout.EAST);
        add(footer, BorderLayout.SOUTH);

        song.getTempoMap().changes().forEach((beat, value) ->
                rows.addRow(new Object[]{beat.toString(), TempoMap.format(value), ""}));
        rows.addTableModelListener(event -> {
            if (event.getColumn() != 2) refreshTimes();
        });
        refreshTimes();
        remove.setEnabled(false);
        grid.getSelectionModel().addListSelectionListener(e -> remove.setEnabled(grid.getSelectedRow() >= 0));
        remove.addActionListener(e -> {
            int row = grid.getSelectedRow();
            if (row >= 0) rows.removeRow(row);
        });
        add.addActionListener(e -> {
            if (draft == null) return;
            int beat = this.cursor;
            while (beat <= TempoMap.MAX_BEAT && draft.changes().containsKey(beat)) beat++;
            if (beat > TempoMap.MAX_BEAT) return;
            int index = draft.changes().headMap(beat).size();
            rows.insertRow(index, new Object[]{Integer.toString(beat), TempoMap.format(draft.bpmAt(beat)), ""});
            grid.setRowSelectionInterval(index, index);
            grid.scrollRectToVisible(grid.getCellRect(index, 1, true));
            grid.editCellAt(index, 1);
            if (grid.getEditorComponent() instanceof JTextField field) {
                field.requestFocusInWindow();
                field.selectAll();
            }
        });
    }

    private void refreshTimes() {
        var changes = new TreeMap<Integer, Double>();
        draft = null;
        try {
            for (int i = 0; i < rows.getRowCount(); i++) {
                int beat = beatAt(i);
                double bpm = Double.parseDouble(rows.getValueAt(i, 1).toString().strip().replace(',', '.'));
                if (changes.put(beat, bpm) != null) throw new IllegalArgumentException();
            }
            draft = new TempoMap(song.getBPM(), changes);
            status.setText(I18.get("tempo_beat") + " " + cursor + "   ·   " +
                    TempoMap.format(draft.bpmAt(cursor)) + " BPM");
        } catch (IllegalArgumentException invalid) {
            status.setText(I18.get("tempo_invalid"));
        }
        apply.setEnabled(draft != null);
        for (int i = 0; i < rows.getRowCount(); i++) {
            rows.setValueAt(draft == null ? "—" : timestamp(song.getGap() + draft.millis(beatAt(i))), i, 2);
        }
    }

    private int beatAt(int row) {
        return Integer.parseInt(rows.getValueAt(row, 0).toString().strip());
    }

    private static String timestamp(double ms) {
        long time = Math.abs(Math.round(ms));
        return String.format(Locale.ROOT, "%s%d:%02d.%03d", ms < 0 ? "-" : "",
                time / 60000, time / 1000 % 60, time % 1000);
    }

    String dialogTitle() {
        String title = I18.get("tempo_title");
        if (song.getDuetTrack() < 1) return title;
        String name = song.getDuetTrackName();
        return title + " — P" + song.getDuetTrack() + (name == null || name.isBlank() ? "" : " · " + name);
    }

    boolean applyChanges() {
        if (grid.isEditing() && !grid.getCellEditor().stopCellEditing()) return false;
        if (draft == null) return false;
        song.setBpmChanges(draft.changes());
        return true;
    }

    void showDialog(Component owner, YassActions actions) {
        JDialog dialog = new JDialog(SwingUtilities.getWindowAncestor(owner),
                dialogTitle(), Dialog.ModalityType.APPLICATION_MODAL);
        dialog.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        dialog.setContentPane(this);
        cancel.addActionListener(e -> dialog.dispose());
        apply.addActionListener(e -> {
            if (!applyChanges()) return;
            YassSheet sheet = actions.getSheet();
            sheet.update();
            if (song.getDuetTrack() > 0) sheet.firePosChanged();
            else sheet.setPlayerPosition(sheet.beatToTimeline(cursor));
            sheet.repaint();
            dialog.dispose();
        });
        registerKeyboardAction(e -> dialog.dispose(), KeyStroke.getKeyStroke("ESCAPE"), WHEN_IN_FOCUSED_WINDOW);
        dialog.pack();
        dialog.setLocationRelativeTo(owner);
        dialog.setVisible(true);
    }
}
