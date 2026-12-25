package yass;

import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableColumn;
import java.awt.*;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;
import java.util.TreeMap;

/** Stages tempo edits until the user applies the entire map. */
final class TempoEditor extends JPanel {
    private final DefaultTableModel rows = new DefaultTableModel(new String[]{
            I18.get("tempo_beat"), "BPM", I18.get("tempo_time"),
            I18.get("tempo_new_beat"), I18.get("tempo_new_bpm")}, 0) {
        @Override public boolean isCellEditable(int row, int column) {
            return column < 2;
        }
    };
    private final JTable grid = new JTable(rows);
    private final JCheckBox keepLater = new JCheckBox(I18.get("tempo_keep_later"), true);
    private final JCheckBox snapNotes = new JCheckBox(I18.get("tempo_snap_notes"), true);
    private final JLabel status = new JLabel();
    private final JButton apply = new JButton(I18.get("create_lyrics_paste_apply"));
    private final JButton cancel = new JButton(I18.get("wizard_cancel"));
    private final YassTable song;
    private final double playhead;
    private final int cursor;
    private TempoMap draft;
    private TempoEdit edit;

    TempoEditor(YassTable song, double playhead) {
        super(new BorderLayout(0, 10));
        this.song = song;
        this.playhead = playhead;
        this.cursor = Math.clamp(Math.round(playhead), 0, TempoMap.MAX_BEAT);
        setBorder(BorderFactory.createEmptyBorder(14, 16, 12, 16));
        JPanel options = new JPanel(new GridLayout(0, 1));
        options.add(new JLabel(I18.get("tempo_hint")));
        options.add(keepLater);
        options.add(snapNotes);
        add(options, BorderLayout.NORTH);
        keepLater.setToolTipText(I18.get("tempo_keep_later_hint"));
        snapNotes.setToolTipText(I18.get("tempo_snap_notes_hint"));
        grid.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        grid.setRowHeight(Math.max(26, grid.getRowHeight()));
        grid.setPreferredScrollableViewportSize(new Dimension(570, grid.getRowHeight() * 7));
        grid.getTableHeader().setReorderingAllowed(false);
        grid.putClientProperty("terminateEditOnFocusLost", true);
        grid.setFillsViewportHeight(true);
        TableColumn newBeat = grid.getColumnModel().getColumn(3);
        TableColumn newBpm = grid.getColumnModel().getColumn(4);
        keepLater.addItemListener(e -> {
            if (keepLater.isSelected()) {
                grid.addColumn(newBeat);
                grid.addColumn(newBpm);
            } else {
                grid.removeColumn(newBeat);
                grid.removeColumn(newBpm);
            }
            refreshTimes();
        });
        installLivePreview();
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
            if (event.getColumn() < 2) refreshTimes();
        });
        refreshTimes();
        remove.setEnabled(false);
        grid.getSelectionModel().addListSelectionListener(e -> remove.setEnabled(grid.getSelectedRow() >= 0));
        int active = song.getTempoMap().changes().headMap((int) Math.floor(playhead), true).size() - 1;
        if (active >= 0) grid.setRowSelectionInterval(active, active);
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
            scrollToSelection();
            grid.editCellAt(index, 1);
            if (grid.getEditorComponent() instanceof JTextField field) {
                field.requestFocusInWindow();
                field.selectAll();
            }
        });
    }

    private void scrollToSelection() {
        int row = grid.getSelectedRow();
        if (row >= 0) grid.scrollRectToVisible(grid.getCellRect(row, 1, true));
    }

    private void installLivePreview() {
        JTextField field = new JTextField();
        grid.setDefaultEditor(Object.class, new DefaultCellEditor(field) {
            @Override public void cancelCellEditing() {
                super.cancelCellEditing();
                refreshTimes();
            }
        });
        field.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { update(); }
            @Override public void removeUpdate(DocumentEvent e) { update(); }
            @Override public void changedUpdate(DocumentEvent e) { update(); }
            private void update() {
                if (grid.isEditing()) refreshTimes();
            }
        });
    }

    private String input(int row, int column) {
        if (grid.getEditingRow() == row && grid.getEditingColumn() == column
                && grid.getEditorComponent() instanceof JTextField field) return field.getText().strip();
        return rows.getValueAt(row, column).toString().strip();
    }

    private void refreshTimes() {
        var changes = new TreeMap<Integer, Double>();
        draft = null;
        edit = null;
        try {
            for (int i = 0; i < rows.getRowCount(); i++) {
                int beat = beatAt(i);
                double bpm = Double.parseDouble(input(i, 1).replace(',', '.'));
                if (changes.put(beat, bpm) != null) throw new IllegalArgumentException();
            }
            draft = new TempoMap(song.getBPM(), changes);
            edit = new TempoEdit(song.getTempoMap(), song.getBPM(), draft, keepLater.isSelected());
            double position = keepLater.isSelected()
                    ? edit.result().beat(song.getTempoMap().millis(playhead)) : playhead;
            status.setText(I18.get("tempo_beat") + " " + (int) Math.floor(position) + "   ·   " +
                    displayBpm(edit.result().bpmAt(position)) + " BPM");
        } catch (IllegalArgumentException invalid) {
            status.setText(I18.get(draft == null ? "tempo_invalid" : "tempo_cannot_fit"));
        }
        apply.setEnabled(edit != null);
        for (int i = 0; i < rows.getRowCount(); i++) {
            int beat = edit == null ? 0 : edit.boundary(beatAt(i));
            rows.setValueAt(edit == null ? "—" : timestamp(song.getGap() + edit.result().millis(beat)), i, 2);
            if (keepLater.isSelected()) {
                rows.setValueAt(edit == null ? "—" : Integer.toString(beat), i, 3);
                rows.setValueAt(edit == null ? "—" : displayBpm(edit.result().bpmAt(beat)), i, 4);
            }
        }
    }

    private static String displayBpm(double bpm) {
        return BigDecimal.valueOf(bpm).setScale(6, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }

    private int beatAt(int row) {
        return Integer.parseInt(input(row, 0));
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
        if (edit == null) return false;
        song.applyTempoEdit(edit, snapNotes.isSelected());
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
            if (song.getDuetTrack() > 0 || keepLater.isSelected() || snapNotes.isSelected()) sheet.firePosChanged();
            else sheet.setPlayerPosition(sheet.beatToTimeline(cursor));
            sheet.repaint();
            dialog.dispose();
        });
        registerKeyboardAction(e -> dialog.dispose(), KeyStroke.getKeyStroke("ESCAPE"), WHEN_IN_FOCUSED_WINDOW);
        dialog.pack();
        scrollToSelection();
        dialog.setLocationRelativeTo(owner);
        dialog.setVisible(true);
    }
}
