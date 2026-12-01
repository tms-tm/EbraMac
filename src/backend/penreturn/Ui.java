package penreturn;

import javax.swing.*;
import javax.swing.border.Border;
import javax.swing.border.EmptyBorder;
import javax.swing.plaf.basic.BasicButtonUI;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.JTableHeader;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;

/**
 * Minimal Swing style kit for the staff window: one palette, one type scale,
 * and a handful of components (buttons, choice rows, pills, fill bars).
 * Pure javax.swing, no look-and-feel libraries.
 */
public final class Ui {
    private Ui() { }

    // Palette (shared with the patient web app, see .superdesign/design-system.md)
    public static final Color BG = new Color(0xF2F7F7);
    public static final Color SURFACE = Color.WHITE;
    public static final Color INK = new Color(0x10282E);
    public static final Color MUTED = new Color(0x3F565C);
    public static final Color LINE = new Color(0xCFDDE0);
    /** Control borders and hover thumbs that must reach 3:1 against white. */
    public static final Color EDGE = new Color(0x587A82);
    public static final Color ACCENT = new Color(0x0E6B7E);
    public static final Color ACCENT_DARK = new Color(0x0A5262);
    public static final Color ACCENT_SOFT = new Color(0xDFF1F4);
    public static final Color DANGER = new Color(0xA12A1B);
    public static final Color DANGER_SOFT = new Color(0xFDE9E5);
    public static final Color WARN = new Color(0x6E4300);
    public static final Color WARN_SOFT = new Color(0xFFF1CF);
    public static final Color OK = new Color(0x1B6B3A);
    public static final Color OK_SOFT = new Color(0xE3F4E8);
    /** Dark teal sidebar band and its yellow highlight. */
    public static final Color BAND = new Color(0x0B4F5C);
    public static final Color BAND_ACCENT = new Color(0xFFD34D);
    /** Sidebar hover and active fills: lighter teals that keep white text above 4.5:1. */
    public static final Color BAND_HOVER = new Color(0x135C69);
    public static final Color BAND_ACTIVE = new Color(0x1C6A78);
    /** White text on the band at ~75% opacity, for secondary lines. */
    public static final Color ON_BAND_MUTED = new Color(255, 255, 255, 191);

    private static final String FAMILY = pickFamily();

    private static String pickFamily() {
        // Logical font: falls back to a system font per character, so Chinese and Tamil patient text is not drawn as boxes
        // (Segoe UI itself has no CJK or Tamil glyphs).
        return Font.SANS_SERIF;
    }

    public static Font font(int size) { return new Font(FAMILY, Font.PLAIN, size); }
    public static Font bold(int size) { return new Font(FAMILY, Font.BOLD, size); }

    /** Applies the base font and colours to standard Swing components. */
    public static void install() {
        try { UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName()); } catch (Exception ignored) { }
        Font f = font(14);
        String[] keys = {"Label.font", "Button.font", "TextField.font", "PasswordField.font", "TextArea.font",
                "ComboBox.font", "Table.font", "TableHeader.font", "CheckBox.font", "RadioButton.font",
                "ToggleButton.font", "Spinner.font", "OptionPane.messageFont", "OptionPane.buttonFont",
                "List.font", "TabbedPane.font", "ToolTip.font"};
        for (int i = 0; i < keys.length; i++) UIManager.put(keys[i], f);
        UIManager.put("Panel.background", BG);
        UIManager.put("OptionPane.background", SURFACE);
        UIManager.put("OptionPane.messageForeground", INK);
        UIManager.put("Label.foreground", INK);
        UIManager.put("CheckBox.background", SURFACE);
        UIManager.put("ScrollBar.width", 10);
    }

    // ------------------------------------------------------------------
    // Text
    // ------------------------------------------------------------------

    public static JLabel title(String text) {
        JLabel l = new JLabel(text);
        l.setFont(bold(22));
        l.setForeground(INK);
        return l;
    }

    public static JLabel heading(String text) {
        JLabel l = new JLabel(text);
        l.setFont(bold(15));
        l.setForeground(INK);
        return l;
    }

    public static JLabel muted(String text) {
        JLabel l = new JLabel(text);
        l.setFont(font(13));
        l.setForeground(MUTED);
        return l;
    }

    /** Wrapping body text (HTML label limited to a width). */
    public static JLabel para(String text, int width) {
        JLabel l = new JLabel("<html><div style='width:" + width + "px'>" + esc(text) + "</div></html>");
        l.setFont(font(14));
        l.setForeground(INK);
        return l;
    }

    /** CSS hex for a palette colour, for HTML labels. */
    public static String hex(Color c) { return String.format("#%06X", c.getRGB() & 0xFFFFFF); }

    public static String esc(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\n", "<br>");
    }

    // ------------------------------------------------------------------
    // Containers
    // ------------------------------------------------------------------

    /** White card with a hairline border and inner padding. */
    public static JPanel card(LayoutManager layout) {
        JPanel p = new JPanel(layout) {
            @Override
            public Dimension getMaximumSize() {
                // In a vertical stack a card is as tall as its content, even when that content changes.
                return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
            }

            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(getBackground());
                g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 14, 14);
                g2.setColor(LINE);
                g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 14, 14);
                g2.dispose();
            }
        };
        p.setOpaque(false);
        p.setBackground(SURFACE);
        p.setBorder(new EmptyBorder(18, 20, 18, 20));
        return p;
    }

    /** Vertical stack with a fixed gap between children. */
    public static JPanel stack(int gap) {
        JPanel p = new JPanel();
        p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
        p.setOpaque(false);
        p.putClientProperty("gap", gap);
        return p;
    }

    /** Adds a child to a stack, left-aligned, with the stack's gap above it. */
    public static void add(JPanel stack, JComponent c) {
        Object gap = stack.getClientProperty("gap");
        if (stack.getComponentCount() > 0 && gap instanceof Integer) {
            stack.add(Box.createVerticalStrut((Integer) gap));
        }
        c.setAlignmentX(Component.LEFT_ALIGNMENT);
        // Rows, buttons and boxed fields keep their natural height instead of stretching.
        LayoutManager lm = c instanceof JPanel ? ((JPanel) c).getLayout() : null;
        boolean rowLike = lm instanceof FlowLayout || lm instanceof GridLayout
                || c instanceof JScrollPane || c instanceof AbstractButton;
        if (rowLike) c.setMaximumSize(new Dimension(Integer.MAX_VALUE, c.getPreferredSize().height));
        stack.add(c);
    }

    /** One line with something on the left and something on the right. */
    public static JPanel spread(JComponent left, JComponent right) {
        JPanel p = new JPanel(new BorderLayout()) {
            @Override public Dimension getMaximumSize() { return new Dimension(Integer.MAX_VALUE, getPreferredSize().height); }
        };
        p.setOpaque(false);
        p.add(left, BorderLayout.WEST);
        JPanel r = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        r.setOpaque(false);
        r.add(right);
        p.add(r, BorderLayout.EAST);
        return p;
    }

    public static JPanel row(int gap) {
        JPanel p = new JPanel(new FlowLayout(FlowLayout.LEFT, gap, 0));
        p.setOpaque(false);
        return p;
    }

    public static JScrollPane scroll(JComponent c) {
        JScrollPane sp = new JScrollPane(c);
        sp.setBorder(BorderFactory.createEmptyBorder());
        sp.getViewport().setBackground(BG);
        sp.getVerticalScrollBar().setUnitIncrement(16);
        slim(sp);
        return sp;
    }

    /** Vertical-only scroll whose content always fits the visible width, so rows reflow when the scrollbar appears. */
    public static JScrollPane vscroll(JComponent c) {
        class Fit extends JPanel implements Scrollable {
            Fit() { super(new BorderLayout()); setOpaque(false); add(c); }
            public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
            public int getScrollableUnitIncrement(Rectangle r, int o, int d) { return 16; }
            public int getScrollableBlockIncrement(Rectangle r, int o, int d) { return r.height; }
            public boolean getScrollableTracksViewportWidth() { return true; }
            public boolean getScrollableTracksViewportHeight() { return false; }
        }
        JScrollPane sp = scroll(new Fit());
        sp.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        return sp;
    }

    /** Thin rounded scrollbars without arrow buttons, in the palette instead of Metal's blue. */
    public static void slim(JScrollPane sp) {
        sp.getVerticalScrollBar().setUI(new SlimBar());
        sp.getHorizontalScrollBar().setUI(new SlimBar());
        sp.getVerticalScrollBar().setPreferredSize(new Dimension(10, 0));
        sp.getHorizontalScrollBar().setPreferredSize(new Dimension(0, 10));
    }

    private static class SlimBar extends javax.swing.plaf.basic.BasicScrollBarUI {
        @Override protected JButton createDecreaseButton(int o) { return none(); }
        @Override protected JButton createIncreaseButton(int o) { return none(); }
        private static JButton none() {
            JButton b = new JButton();
            b.setPreferredSize(new Dimension(0, 0));
            return b;
        }
        @Override protected void paintTrack(Graphics g, JComponent c, Rectangle r) {
            g.setColor(c.getParent() instanceof JScrollPane ? ((JScrollPane) c.getParent()).getViewport().getBackground() : BG); // live: callers recolour the viewport later
            g.fillRect(r.x, r.y, r.width, r.height);
        }
        @Override protected void paintThumb(Graphics g, JComponent c, Rectangle r) {
            if (r.isEmpty()) return;
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(isThumbRollover() ? MUTED : EDGE); // EDGE: 3:1 against the page, so the thumb is findable
            g2.fillRoundRect(r.x + 2, r.y + 2, r.width - 4, r.height - 4, 6, 6);
            g2.dispose();
        }
    }

    // ------------------------------------------------------------------
    // Inputs
    // ------------------------------------------------------------------

    private static Border fieldBorder() {
        return BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(LINE, 1, true), new EmptyBorder(8, 10, 8, 10));
    }

    /** Clicking or tabbing into a field selects its whole text, so typing replaces it without deleting first. */
    public static <T extends javax.swing.text.JTextComponent> T selectAllOnFocus(T c) {
        c.addFocusListener(new java.awt.event.FocusAdapter() {
            @Override public void focusGained(java.awt.event.FocusEvent e) {
                // Later, so the mouse press that gave focus cannot move the caret and undo the selection.
                SwingUtilities.invokeLater(c::selectAll);
            }
        });
        return c;
    }

    public static JTextField field(int columns) {
        JTextField f = selectAllOnFocus(new JTextField(columns));
        f.setBorder(fieldBorder());
        f.setMaximumSize(new Dimension(Integer.MAX_VALUE, f.getPreferredSize().height));
        return f;
    }

    public static JPasswordField password(int columns) {
        JPasswordField f = selectAllOnFocus(new JPasswordField(columns));
        f.setBorder(fieldBorder());
        return f;
    }

    public static JTextArea area(int rows) {
        JTextArea a = selectAllOnFocus(new JTextArea(rows, 30));
        a.setLineWrap(true);
        a.setWrapStyleWord(true);
        a.setBorder(fieldBorder());
        a.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
            Font base = a.getFont();
            void upd() { SwingUtilities.invokeLater(() -> a.setFont(tamilSafe(base, a.getText()))); }
            public void insertUpdate(javax.swing.event.DocumentEvent e) { upd(); }
            public void removeUpdate(javax.swing.event.DocumentEvent e) { upd(); }
            public void changedUpdate(javax.swing.event.DocumentEvent e) { }
        });
        return a;
    }

    public static JSpinner number(int value, int min, int max) {
        JSpinner s = new JSpinner(new SpinnerNumberModel(value, min, max, 1));
        s.setBorder(BorderFactory.createLineBorder(LINE, 1, true));
        JComponent ed = s.getEditor();
        if (ed instanceof JSpinner.DefaultEditor) {
            JTextField tf = ((JSpinner.DefaultEditor) ed).getTextField();
            tf.setColumns(4);
            tf.setBorder(new EmptyBorder(6, 8, 6, 8));
            selectAllOnFocus(tf);
            // A typed number counts at once, without pressing Enter first.
            if (tf instanceof JFormattedTextField
                    && ((JFormattedTextField) tf).getFormatter() instanceof javax.swing.text.DefaultFormatter) {
                ((javax.swing.text.DefaultFormatter) ((JFormattedTextField) tf).getFormatter()).setCommitsOnValidEdit(true);
            }
        }
        s.setMaximumSize(s.getPreferredSize());
        return s;
    }

    /** A labelled field: small muted label above the component. */
    public static JPanel labelled(String label, JComponent c) {
        JPanel p = stack(6);
        add(p, muted(label));
        add(p, c);
        return p;
    }

    // ------------------------------------------------------------------
    // Buttons
    // ------------------------------------------------------------------

    public static JButton primary(String text) { return button(text, ACCENT, Color.WHITE, ACCENT_DARK, null); }
    public static JButton secondary(String text) { return button(text, SURFACE, INK, ACCENT_SOFT, LINE); }
    public static JButton danger(String text) { return button(text, SURFACE, DANGER, DANGER_SOFT, DANGER); }

    /** Outline button for the dark sidebar band (Sign out). */
    public static JButton onBand(String text) {
        return button(text, BAND, Color.WHITE, BAND_HOVER, new Color(255, 255, 255, 150));
    }

    private static boolean isDark(Color c) {
        return c.getRed() * 0.299 + c.getGreen() * 0.587 + c.getBlue() * 0.114 < 110;
    }

    /**
     * Sidebar item on the band: white text, lighter teal when hovered or active; the active item also gets a
     * yellow bar on its left edge and bold text. A non-null badge is drawn as a yellow count pill on the right.
     */
    public static JButton navButton(String text, final boolean active, final String badge) {
        final JButton nb = new JButton(text) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(getBackground());
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), 10, 10);
                if (active) {
                    g2.setColor(BAND_ACCENT);
                    g2.fillRoundRect(0, 8, 4, getHeight() - 16, 4, 4);
                }
                if (isFocusOwner()) {
                    g2.setColor(BAND_ACCENT);
                    g2.setStroke(new BasicStroke(2f));
                    g2.drawRoundRect(1, 1, getWidth() - 3, getHeight() - 3, 10, 10);
                }
                g2.dispose();
                super.paintComponent(g);
                if (badge != null) {
                    Graphics2D g3 = (Graphics2D) g.create();
                    g3.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                    g3.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                    g3.setFont(bold(12));
                    FontMetrics fm = g3.getFontMetrics();
                    int w = Math.max(22, fm.stringWidth(badge) + 14), h = 20;
                    int x = getWidth() - w - 10, y = (getHeight() - h) / 2;
                    g3.setColor(BAND_ACCENT);
                    g3.fillRoundRect(x, y, w, h, h, h);
                    g3.setColor(BAND);
                    g3.drawString(badge, x + (w - fm.stringWidth(badge)) / 2, y + (h + fm.getAscent() - fm.getDescent()) / 2);
                    g3.dispose();
                }
            }
        };
        nb.setUI(new BasicButtonUI());
        nb.setOpaque(false);
        nb.setContentAreaFilled(false);
        nb.setFocusPainted(false);
        nb.setBackground(active ? BAND_ACTIVE : BAND);
        nb.setForeground(Color.WHITE);
        nb.setFont(active ? bold(14) : font(14));
        nb.setHorizontalAlignment(SwingConstants.LEFT);
        nb.setBorder(new EmptyBorder(0, 16, 0, badge != null ? 44 : 12));
        nb.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        nb.setPreferredSize(new Dimension(200, 44));
        final Color rest = nb.getBackground();
        nb.addMouseListener(new MouseAdapter() {
            @Override public void mouseEntered(MouseEvent e) { nb.setBackground(active ? BAND_ACTIVE : BAND_HOVER); }
            @Override public void mouseExited(MouseEvent e) { nb.setBackground(rest); }
        });
        nb.addFocusListener(new java.awt.event.FocusAdapter() {
            @Override public void focusGained(java.awt.event.FocusEvent e) { nb.repaint(); }
            @Override public void focusLost(java.awt.event.FocusEvent e) { nb.repaint(); }
        });
        if (badge != null) nb.getAccessibleContext().setAccessibleName(text + ", " + badge + " waiting");
        return nb;
    }

    public static JButton button(String text, final Color bg, Color fg, final Color hover, final Color border) {
        final JButton b = new JButton(text) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(isEnabled() ? getBackground() : LINE);
                g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 10, 10);
                if (border != null) {
                    g2.setColor(border);
                    g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 10, 10);
                }
                if (isFocusOwner()) {
                    // On the dark band a teal ring would vanish, so it turns yellow there.
                    g2.setColor(isDark(bg) ? BAND_ACCENT : ACCENT);
                    g2.setStroke(new BasicStroke(2f));
                    g2.drawRoundRect(1, 1, getWidth() - 3, getHeight() - 3, 10, 10);
                }
                g2.dispose();
                super.paintComponent(g);
            }
        };
        b.setUI(new BasicButtonUI());
        b.setOpaque(false);
        b.setContentAreaFilled(false);
        b.setBackground(bg);
        b.setForeground(fg);
        b.setFont(bold(14));
        b.setBorder(new EmptyBorder(9, 16, 9, 16));
        b.setFocusPainted(false);
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        b.addMouseListener(new MouseAdapter() {
            @Override public void mouseEntered(MouseEvent e) { if (b.isEnabled()) b.setBackground(hover); }
            @Override public void mouseExited(MouseEvent e) { b.setBackground(bg); }
        });
        b.addFocusListener(new java.awt.event.FocusAdapter() {
            @Override public void focusGained(java.awt.event.FocusEvent e) { b.repaint(); }
            @Override public void focusLost(java.awt.event.FocusEvent e) { b.repaint(); }
        });
        return b;
    }

    // ------------------------------------------------------------------
    // Choice row: big segmented buttons instead of numbered menus
    // ------------------------------------------------------------------

    public static class Choice extends JPanel {
        private final String[] values;
        private final JToggleButton[] buttons;
        private final ButtonGroup group = new ButtonGroup();
        private Runnable onChange;

        public Choice(String[] values, String[] labels) {
            setLayout(new BoxLayout(this, BoxLayout.X_AXIS));
            setOpaque(false);
            this.values = values;
            this.buttons = new JToggleButton[values.length];
            for (int i = 0; i < values.length; i++) {
                final JToggleButton t = new JToggleButton(labels[i]) {
                    @Override
                    protected void paintComponent(Graphics g) {
                        Graphics2D g2 = (Graphics2D) g.create();
                        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                        g2.setColor(isSelected() ? ACCENT_SOFT : SURFACE);
                        g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 10, 10);
                        g2.setColor(isSelected() ? ACCENT : LINE);
                        g2.setStroke(new BasicStroke(isSelected() ? 2f : 1f));
                        g2.drawRoundRect(1, 1, getWidth() - 3, getHeight() - 3, 10, 10);
                        if (isFocusOwner() && !isSelected()) {
                            g2.setColor(ACCENT);
                            g2.drawRoundRect(1, 1, getWidth() - 3, getHeight() - 3, 10, 10);
                        }
                        g2.dispose();
                        super.paintComponent(g);
                    }
                };
                t.setUI(new javax.swing.plaf.basic.BasicToggleButtonUI());
                t.setOpaque(false);
                t.setContentAreaFilled(false);
                t.setFocusPainted(false);
                t.setForeground(INK);
                t.setFont(font(14));
                t.setBorder(new EmptyBorder(9, 14, 9, 14));
                t.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
                t.addActionListener(e -> { if (onChange != null) onChange.run(); });
                group.add(t);
                buttons[i] = t;
                if (i > 0) add(Box.createHorizontalStrut(8));
                add(t);
            }
        }

        public String getValue() {
            for (int i = 0; i < buttons.length; i++) if (buttons[i].isSelected()) return values[i];
            return null;
        }

        public void setValue(String v) {
            group.clearSelection();
            for (int i = 0; i < values.length; i++) if (values[i].equalsIgnoreCase(v)) buttons[i].setSelected(true);
            if (onChange != null) onChange.run();
        }

        public void onChange(Runnable r) { this.onChange = r; }

        @Override public Dimension getMaximumSize() { return getPreferredSize(); }
    }

    // ------------------------------------------------------------------
    // Status pill and fill bar
    // ------------------------------------------------------------------

    public static JLabel pill(String text, Color fg, Color bg) { return pill(text, fg, bg, null); }

    /** Rounded status chip; a non-null border draws a hairline outline (used for neutral chips on white). */
    public static JLabel pill(String text, Color fg, Color bg, final Color border) {
        JLabel l = new JLabel(text) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(getBackground());
                g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, getHeight(), getHeight());
                if (border != null) {
                    g2.setColor(border);
                    g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, getHeight(), getHeight());
                }
                g2.dispose();
                super.paintComponent(g);
            }
        };
        l.setOpaque(false);
        l.setBackground(bg);
        l.setForeground(fg);
        l.setFont(bold(12));
        l.setBorder(new EmptyBorder(3, 10, 3, 10));
        return l;
    }

    public static JLabel statusPill(String status) {
        if ("ACTIVE".equalsIgnoreCase(status)) return pill("Active", ACCENT_DARK, ACCENT_SOFT);
        if ("WAITING".equalsIgnoreCase(status)) return pill("Waiting", INK, BG, LINE);
        if ("DONE".equalsIgnoreCase(status)) return pill("Done", OK, OK_SOFT);
        if ("SEALED".equalsIgnoreCase(status)) return pill("Sealed", WARN, WARN_SOFT);
        if ("CANCELLED".equalsIgnoreCase(status)) return pill("Cancelled", DANGER, DANGER_SOFT);
        return pill(cap(status), MUTED, BG, LINE);
    }

    /** Table cell that shows its value (a status such as "Waiting" or "DONE") as a status chip. */
    public static DefaultTableCellRenderer statusCell() {
        return new DefaultTableCellRenderer() {
            private final JPanel box = new JPanel(new GridBagLayout());
            @Override
            public Component getTableCellRendererComponent(JTable t, Object v, boolean sel, boolean focus, int r, int c) {
                box.removeAll();
                box.setBackground(sel ? t.getSelectionBackground() : t.getBackground());
                GridBagConstraints gc = new GridBagConstraints();
                gc.anchor = GridBagConstraints.WEST;
                gc.weightx = 1;
                gc.insets = new Insets(0, 12, 0, 8);
                box.add(statusPill(v == null ? "" : v.toString()), gc);
                return box;
            }
        };
    }

    /** Small warning triangle with an exclamation mark, drawn so it never depends on a font having the glyph. */
    public static Icon warnIcon(final Color color, final int size) {
        return new Icon() {
            public int getIconWidth() { return size; }
            public int getIconHeight() { return size; }
            public void paintIcon(Component c, Graphics g, int x, int y) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(color);
                g2.setStroke(new BasicStroke(Math.max(1.6f, size / 9f), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                float s = size, pad = s * 0.08f;
                java.awt.geom.Path2D.Float tri = new java.awt.geom.Path2D.Float();
                tri.moveTo(x + s / 2, y + pad);
                tri.lineTo(x + s - pad, y + s - pad * 1.5f);
                tri.lineTo(x + pad, y + s - pad * 1.5f);
                tri.closePath();
                g2.draw(tri);
                g2.draw(new java.awt.geom.Line2D.Float(x + s / 2, y + s * 0.38f, x + s / 2, y + s * 0.6f));
                g2.draw(new java.awt.geom.Line2D.Float(x + s / 2, y + s * 0.76f, x + s / 2, y + s * 0.76f));
                g2.dispose();
            }
        };
    }

    public static String cap(String s) {
        if (s == null || s.isEmpty()) return "";
        String t = s.replace('_', ' ').toLowerCase();
        return Character.toUpperCase(t.charAt(0)) + t.substring(1);
    }

    /** Colour for a container fill level: teal, amber from 60%, red from 85%. */
    public static Color fillColor(double pct) {
        return pct >= 85 ? DANGER : (pct >= 60 ? WARN : ACCENT);
    }

    /** Horizontal fill bar coloured by {@link #fillColor}. */
    public static JComponent fillBar(final double pct) {
        JComponent c = new JComponent() {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                int h = getHeight();
                g2.setColor(LINE);
                g2.fillRoundRect(0, 0, getWidth(), h, h, h);
                double p = Math.max(0, Math.min(100, pct));
                g2.setColor(fillColor(p));
                int w = (int) Math.round(getWidth() * p / 100.0);
                if (w > 0) g2.fillRoundRect(0, 0, Math.max(w, h), h, h, h);
                g2.dispose();
            }
        };
        c.setPreferredSize(new Dimension(220, 8));
        c.setMaximumSize(new Dimension(Integer.MAX_VALUE, 8));
        return c;
    }

    /** Coloured notice box (info, warning or danger). */
    public static JPanel notice(String title, String text, Color fg, Color bg) {
        return notice(title, text, fg, bg, 560);
    }

    public static JPanel notice(String title, String text, Color fg, Color bg, int width) {
        JPanel p = new JPanel(new BorderLayout(0, 4)) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(bg);
                g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 12, 12);
                g2.setColor(new Color(fg.getRed(), fg.getGreen(), fg.getBlue(), 80));
                g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 12, 12);
                g2.dispose();
            }
        };
        p.setOpaque(false);
        p.setBorder(new EmptyBorder(12, 16, 12, 16));
        JLabel t = new JLabel(title);
        t.setFont(bold(14));
        t.setForeground(fg);
        if (fg.equals(DANGER) || fg.equals(WARN)) {
            t.setIcon(warnIcon(fg, 16));
            t.setIconTextGap(8);
        }
        p.add(t, BorderLayout.NORTH);
        if (text != null) p.add(para(text, width), BorderLayout.CENTER);
        p.setMaximumSize(new Dimension(Integer.MAX_VALUE, p.getPreferredSize().height + 40));
        return p;
    }

    // ------------------------------------------------------------------
    // Tables
    // ------------------------------------------------------------------

    public static void styleTable(JTable t) {
        t.setRowHeight(36);
        t.setShowVerticalLines(false);
        t.setShowHorizontalLines(true);
        t.setGridColor(LINE);
        t.setIntercellSpacing(new Dimension(0, 1));
        t.setSelectionBackground(ACCENT_SOFT);
        t.setSelectionForeground(INK);
        t.setFillsViewportHeight(true);
        t.setBackground(SURFACE);
        t.setAutoCreateRowSorter(true);
        JTableHeader h = t.getTableHeader();
        h.setReorderingAllowed(false);
        final Border headBorder = BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, LINE), new EmptyBorder(10, 12, 10, 12));
        DefaultTableCellRenderer hr = new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable table, Object value, boolean sel, boolean focus, int r, int c) {
                super.getTableCellRendererComponent(table, value, false, false, r, c);
                setBorder(headBorder); // set after super, which resets the border to its no-focus default
                return this;
            }
        };
        hr.setFont(bold(13));
        hr.setForeground(MUTED);
        hr.setBackground(BG);
        h.setDefaultRenderer(hr);
        DefaultTableCellRenderer cell = new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable table, Object value, boolean sel, boolean focus, int r, int c) {
                super.getTableCellRendererComponent(table, value, sel, false, r, c);
                setBorder(new EmptyBorder(0, 12, 0, 12));
                setFont(tamilSafe(table.getFont(), value == null ? null : value.toString()));
                return this;
            }
        };
        t.setDefaultRenderer(Object.class, cell);
    }

    // ---- Tamil: the logical font draws it as boxes, so text that contains Tamil gets Nirmala UI (ships with Windows) ----
    private static boolean hasTamil(String s) {
        if (s == null) return false;
        for (int i = 0; i < s.length(); i++) if (s.charAt(i) >= 0x0B80 && s.charAt(i) <= 0x0BFF) return true;
        return false;
    }

    private static Font tamilSafe(Font f, String text) {
        if (!hasTamil(text)) return f;
        Font t = new Font("Nirmala UI", f.getStyle(), f.getSize());
        return t.canDisplayUpTo(text) == -1 ? t : f;
    }

    /** Re-fonts every label and text box under root whose text contains Tamil; call after building or filling a view. */
    public static void tamil(Component root) {
        if (root instanceof javax.swing.text.JTextComponent) {
            javax.swing.text.JTextComponent t = (javax.swing.text.JTextComponent) root;
            t.setFont(tamilSafe(t.getFont(), t.getText()));
        } else if (root instanceof JLabel) {
            JLabel l = (JLabel) root;
            l.setFont(tamilSafe(l.getFont(), l.getText()));
        }
        if (root instanceof Container) for (Component c : ((Container) root).getComponents()) tamil(c);
    }

    /** Table inside a white rounded card: the card's corners clip the header and rows. */
    public static JComponent tableCard(JTable t) {
        JScrollPane sp = new JScrollPane(t);
        sp.setBorder(BorderFactory.createEmptyBorder());
        sp.setViewportBorder(null);
        sp.getViewport().setBackground(SURFACE);
        JPanel p = new JPanel(new BorderLayout()) {
            @Override
            protected void paintChildren(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.clip(new java.awt.geom.RoundRectangle2D.Float(0, 0, getWidth(), getHeight(), 16, 16));
                super.paintChildren(g2);
                g2.dispose();
                Graphics2D o = (Graphics2D) g.create();
                o.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                o.setColor(LINE);
                o.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 16, 16);
                o.dispose();
            }
        };
        p.setOpaque(false);
        slim(sp);
        p.add(sp);
        return p;
    }

    /** Search box with a drawn magnifier and grey placeholder text shown while it is empty. */
    public static JTextField searchField(final String placeholder, int columns) {
        final JTextField f = new JTextField(columns) {
            @Override
            protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                int cy = getHeight() / 2;
                g2.setColor(MUTED);
                g2.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g2.drawOval(13, cy - 7, 11, 11);
                g2.drawLine(22, cy + 2, 26, cy + 6);
                if (getText().isEmpty()) {
                    FontMetrics fm = g2.getFontMetrics(getFont());
                    g2.setFont(getFont());
                    g2.drawString(placeholder, getInsets().left, cy + (fm.getAscent() - fm.getDescent()) / 2);
                }
                g2.dispose();
            }
        };
        f.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(EDGE, 1, true), new EmptyBorder(10, 34, 10, 12)));
        f.getAccessibleContext().setAccessibleName(placeholder);
        f.addFocusListener(new java.awt.event.FocusAdapter() { // visible focus: 2px accent border, same size as the resting one
            @Override public void focusGained(java.awt.event.FocusEvent e) {
                f.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(ACCENT, 2, true), new EmptyBorder(9, 33, 9, 11)));
            }
            @Override public void focusLost(java.awt.event.FocusEvent e) {
                f.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(EDGE, 1, true), new EmptyBorder(10, 34, 10, 12)));
            }
        });
        f.setMaximumSize(f.getPreferredSize());
        return f;
    }

    /** Label on the left, value on the right (detail panels). */
    public static JPanel kvRow(String label, String value) {
        JLabel v = new JLabel(value);
        v.setFont(bold(14));
        v.setForeground(INK);
        return spread(muted14(label), v);
    }

    private static JLabel muted14(String text) {
        JLabel l = muted(text);
        l.setFont(font(14));
        return l;
    }

    /** Light grey rounded box that groups related rows inside a white card. */
    public static JPanel inset(JComponent content) {
        JPanel p = card(new BorderLayout());
        p.setBackground(BG);
        p.setBorder(new EmptyBorder(10, 12, 10, 12));
        p.add(content);
        return p;
    }

    public static JScrollPane tableBox(JTable t) {
        JScrollPane sp = new JScrollPane(t);
        sp.setBorder(BorderFactory.createLineBorder(LINE, 1, true));
        sp.getViewport().setBackground(SURFACE);
        return sp;
    }
}
