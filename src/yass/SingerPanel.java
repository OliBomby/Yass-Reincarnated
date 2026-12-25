package yass;

import javax.swing.*;
import java.awt.*;
import java.util.ArrayList;
import java.util.List;

/** Name new parts and choose whether to copy the active singer's part. */
final class SingerPanel extends JPanel {
    private final List<JTextField> fields = new ArrayList<>();
    private final JPanel rows = new JPanel(new GridLayout(0, 1, 0, 6));
    private final JButton remove = new JButton(I18.get("edit_tracks_remove_last"));
    private final JCheckBox copyNotes;
    private final int firstNumber;
    private final int minimum;

    SingerPanel(int firstNumber, String source) {
        super(new BorderLayout(0, 10));
        this.firstNumber = firstNumber;
        minimum = firstNumber == 1 ? 2 : 1;
        copyNotes = new JCheckBox(I18.get("edit_tracks_copy") + " " + source, false);
        add(copyNotes, BorderLayout.NORTH);
        JPanel content = new JPanel(new BorderLayout());
        content.add(rows, BorderLayout.NORTH);
        JScrollPane scroll = new JScrollPane(content, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
                JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setBorder(null);
        scroll.getVerticalScrollBar().setUnitIncrement(32);
        add(scroll, BorderLayout.CENTER);
        for (int i = 0; i < minimum; i++) addField();
        Dimension size = rows.getPreferredSize();
        scroll.setPreferredSize(new Dimension(size.width + 28, (size.height + 6) / minimum * 4));

        JButton add = new JButton(I18.get("edit_tracks_add"));
        add.addActionListener(e -> {
            JTextField field = addField();
            rows.revalidate();
            SwingUtilities.invokeLater(() -> {
                field.scrollRectToVisible(new Rectangle(field.getSize()));
                field.requestFocusInWindow();
            });
        });
        remove.addActionListener(e -> {
            rows.remove(fields.size() - 1);
            fields.removeLast();
            remove.setEnabled(fields.size() > minimum);
            rows.revalidate();
            rows.repaint();
        });
        JPanel controls = new JPanel(new FlowLayout(FlowLayout.LEADING, 0, 0));
        controls.add(add);
        controls.add(Box.createHorizontalStrut(8));
        controls.add(remove);
        add(controls, BorderLayout.SOUTH);
    }

    JTextField addField() {
        JTextField field = new JTextField(24);
        JLabel label = new JLabel("P" + (firstNumber + fields.size()));
        label.setLabelFor(field);
        JPanel row = new JPanel(new BorderLayout(12, 0));
        row.add(label, BorderLayout.WEST);
        row.add(field, BorderLayout.CENTER);
        rows.add(row);
        fields.add(field);
        remove.setEnabled(fields.size() > minimum);
        return field;
    }

    List<String> names() {
        return fields.stream().map(field -> field.getText().strip()).toList();
    }

    boolean copyNotes() {
        return copyNotes.isSelected();
    }

    /** Keep source indices independent of display names, including blank and duplicate names. */
    static final class Order extends JPanel {
        private final DefaultListModel<Integer> order = new DefaultListModel<>();
        private final JList<Integer> list = new JList<>(order);
        private final JButton up = new JButton(I18.get("edit_tracks_up"));
        private final JButton down = new JButton(I18.get("edit_tracks_down"));

        Order(List<YassTable> tracks) {
            super(new BorderLayout(0, 8));
            for (int i = 0; i < tracks.size(); i++) order.addElement(i);
            list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
            list.setVisibleRowCount(Math.min(8, tracks.size()));
            list.setFixedCellHeight(32);
            list.setCellRenderer(new DefaultListCellRenderer() {
                @Override
                public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                                                               boolean selected, boolean focus) {
                    YassTable track = tracks.get((int) value);
                    String name = track.getDuetTrackName();
                    String source = "P" + track.getDuetTrack() + (name == null || name.isBlank() ? "" : "   " + name);
                    return super.getListCellRendererComponent(list,
                            "   P" + tracks.get(index).getDuetTrack() + "   ←   " + source, index, selected, focus);
                }
            });
            list.addListSelectionListener(e -> {
                up.setEnabled(list.getSelectedIndex() > 0);
                down.setEnabled(list.getSelectedIndex() >= 0 && list.getSelectedIndex() < order.size() - 1);
            });
            list.setSelectedIndex(0);
            up.addActionListener(e -> moveBy(-1));
            down.addActionListener(e -> moveBy(1));
            JPanel controls = new JPanel(new GridLayout(1, 2, 8, 0));
            controls.add(up);
            controls.add(down);
            JScrollPane scroll = new JScrollPane(list);
            scroll.setPreferredSize(new Dimension(340, scroll.getPreferredSize().height));
            add(scroll, BorderLayout.CENTER);
            add(controls, BorderLayout.SOUTH);
        }

        private void moveBy(int delta) {
            int from = list.getSelectedIndex();
            int to = from + delta;
            order.add(to, order.remove(from));
            list.setSelectedIndex(to);
            list.ensureIndexIsVisible(to);
        }

        int[] indices() {
            return java.util.Collections.list(order.elements()).stream().mapToInt(Integer::intValue).toArray();
        }
    }
}
