/*
 * ==========================================================================
 *  AQUACARE LAUNDRY MANAGEMENT SYSTEM   (Java Swing, one file)
 * ==========================================================================
 *  - Login screen (2 accounts, see USERS below)
 *  - Dashboard, New Order, Orders, Machines, Customers, Reports
 *  - 3 washers + 3 dryers + 2 ironing stations run IN PARALLEL, with a
 *    first-come-first-served queue for each stage
 *  - CLEAN START: with START_FRESH = true (see SHOP SETUP) every launch begins
 *    with no orders and fresh reports. Set it to false to keep data between
 *    runs (saved to aquacare_data.dat in your home folder). Admins can also
 *    press "Reset all data" on the Reports page at any time
 *  - Logo is drawn by the program. (Optional: put AquaCare.png next to the
 *    program and it will use that picture instead.)
 *
 *  DEFAULT LOGINS
 *      admin / admin123   (can void orders and see Reports)
 *      staff / staff123   (counter staff)
 *
 *  HOW TO RUN  (no libraries needed, Java 8 or newer)
 *      Command line : javac AquaCare.java      then      java AquaCare
 *      NetBeans     : New Java Application project, add a class named
 *                     AquaCare in the default package, paste this file, F6
 *      VS Code      : "Extension Pack for Java", open the file, click Run
 *
 *  CHOSEN DATA STRUCTURE: QUEUE (First-In, First-Out)   [CC104 Midterm]
 *  ---------------------------------------------------------------------
 *  - Class OrderQueue below is our OWN queue (singly linked list with a
 *    head and a tail pointer). java.util queues are NOT used.
 *  - One OrderQueue per stage (Washing, Drying, Ironing).
 *  - MULTI-SERVER model: each stage has several machines (WASHERS, DRYERS,
 *    IRONING_STATIONS). Every free machine dequeues the order at the front
 *    of its stage queue, so several orders run at the same time.
 *  - STRICT FIFO, NO PRIORITY: arrival order is absolute. This is a fairness
 *    rule; a rush/priority lane would need a priority queue (future work).
 *  - Time complexity: enqueue O(1), dequeue O(1), peek O(1), isEmpty O(1),
 *    remove (void order) O(n), queue position / search O(n).
 *
 *  Notepad tip: Save As -> file name AquaCare.java, Save as type "All Files".
 * ==========================================================================
 */

import javax.imageio.ImageIO;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JRadioButton;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.JTableHeader;
import javax.swing.table.TableCellRenderer;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dialog;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.LayoutManager;
import java.awt.RenderingHints;
import java.awt.Window;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FileWriter;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.PrintWriter;
import java.io.Serializable;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

public class Aqua {

    // ======================================================================
    //  SHOP SETUP
    // ======================================================================
    static final String BUSINESS = "AquaCare";
    static final String TAGLINE = "Laundry Management System";
    static final int WASHERS = 3;
    static final int DRYERS = 3;
    static final int IRONING_STATIONS = 2;

    /**
     * true  = every time the program opens it starts CLEAN (no old orders, reports
     *         or numbering; nothing is saved to disk).
     * false = orders are saved to aquacare_data.dat and loaded next time.
     */
    static final boolean START_FRESH = true;

    /** Login accounts. Change names/passwords here. Role "Admin" or "Staff". */
    static final User[] USERS = {
            new User("admin", "admin123", "Store Admin", "Admin"),
            new User("staff", "staff123", "Counter Staff", "Staff")
    };

    // ======================================================================
    //  LOOK AND FEEL  (AquaCare blue and aqua)
    // ======================================================================
    static final Color PRIMARY = new Color(0x0284C7);
    static final Color PRIMARY_DARK = new Color(0x0369A1);
    static final Color PRIMARY_LIGHT = new Color(0xE0F2FE);
    static final Color ACCENT = new Color(0x22D3EE);
    static final Color BG = new Color(0xF4F7FB);
    static final Color BORDER = new Color(0xE3E8EF);
    static final Color BORDER_STRONG = new Color(0xCBD5E1);
    static final Color TEXT = new Color(0x1F2937);
    static final Color MUTED = new Color(0x6B7280);
    static final Color GREEN = new Color(0x15803D);
    static final Color RED = new Color(0xDC2626);
    static final Color ORANGE = new Color(0xF97316);
    static final Color TEAL = new Color(0x0D9488);

    static final String FONT_NAME =
            System.getProperty("os.name", "").toLowerCase().contains("win") ? "Segoe UI" : "SansSerif";

    static Font font(int style, int size) {
        return new Font(FONT_NAME, style, size);
    }

    static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", Locale.ENGLISH);

    static String peso(double amount) {
        return String.format("\u20B1%,.2f", amount);
    }

    // ======================================================================
    //  LOGO
    // ======================================================================
    static BufferedImage LOGO;

    static void loadLogo() {
        try {
            File f = new File("AquaCare.png");
            if (f.exists()) {
                LOGO = ImageIO.read(f);
            }
        } catch (Exception ignored) {
            LOGO = null;
        }
        if (LOGO == null) {
            LOGO = drawDefaultLogo();
        }
    }

    /** AquaCare logo drawn with Java2D: a water drop with waves and bubbles on a blue disc. */
    static BufferedImage drawDefaultLogo() {
        int s = 256;
        BufferedImage img = new BufferedImage(s, s, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        antialias(g);
        g.setColor(PRIMARY_DARK);
        g.fillOval(2, 2, s - 4, s - 4);
        g.setColor(PRIMARY);
        g.fillOval(10, 10, s - 20, s - 20);
        // the drop
        java.awt.geom.Path2D drop = new java.awt.geom.Path2D.Double();
        drop.moveTo(128, 44);
        drop.curveTo(128, 44, 196, 120, 196, 156);
        drop.curveTo(196, 194, 166, 220, 128, 220);
        drop.curveTo(90, 220, 60, 194, 60, 156);
        drop.curveTo(60, 120, 128, 44, 128, 44);
        g.setColor(Color.WHITE);
        g.fill(drop);
        // water inside the drop
        java.awt.Shape oldClip = g.getClip();
        g.setClip(drop);
        java.awt.geom.Path2D water = new java.awt.geom.Path2D.Double();
        water.moveTo(50, 230);
        water.lineTo(50, 150);
        for (int x = 50; x <= 206; x += 4) {
            water.lineTo(x, 150 + 7 * Math.sin((x - 50) / 14.0));
        }
        water.lineTo(206, 230);
        water.closePath();
        g.setColor(ACCENT);
        g.fill(water);
        g.setColor(new Color(255, 255, 255, 190));
        g.fillOval(104, 178, 16, 16);
        g.fillOval(132, 164, 11, 11);
        g.fillOval(138, 192, 9, 9);
        g.setClip(oldClip);
        g.setColor(PRIMARY_DARK);
        g.setStroke(new BasicStroke(5f));
        g.draw(drop);
        g.dispose();
        return img;
    }

    static JLabel logoLabel(int size) {
        JLabel l = new JLabel();
        if (LOGO != null) {
            BufferedImage out = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = out.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.drawImage(LOGO, 0, 0, size, size, null);
            g.dispose();
            l.setIcon(new javax.swing.ImageIcon(out));
        } else {
            l.setText(BUSINESS);
        }
        return l;
    }

    // ======================================================================
    //  SMALL UI TOOLKIT
    // ======================================================================
    static void antialias(Graphics2D g2) {
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    }

    static JPanel clear(LayoutManager lm) {
        JPanel p = new JPanel(lm);
        p.setOpaque(false);
        return p;
    }

    /** Lets a label use the full width of its BoxLayout parent even if its text changes later. */
    static <T extends JComponent> T stretch(T c) {
        c.setMaximumSize(new Dimension(Integer.MAX_VALUE, c.getPreferredSize().height));
        return c;
    }

    static JLabel label(String text, int style, int size, Color color) {
        JLabel l = new JLabel(text);
        l.setFont(font(style, size));
        l.setForeground(color);
        return l;
    }

    /** Rounded button: PRIMARY (blue), GHOST (outline), DANGER (red), YELLOW (accent). */
    static class Btn extends JButton {
        static final int PRIMARY_K = 0;
        static final int GHOST = 1;
        static final int DANGER = 2;
        static final int YELLOW = 3;
        private final int kind;

        Btn(String text, int kind) {
            super(text);
            this.kind = kind;
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setOpaque(false);
            setRolloverEnabled(true);
            setFont(font(Font.BOLD, 13));
            setBorder(BorderFactory.createEmptyBorder(9, 18, 9, 18));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setForeground(kind == GHOST ? TEXT : kind == YELLOW ? new Color(0x083344) : Color.WHITE);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            antialias(g2);
            boolean hot = getModel().isRollover();
            Color bg;
            if (kind == GHOST) {
                bg = hot ? new Color(0xF1F5F9) : Color.WHITE;
            } else if (kind == DANGER) {
                bg = hot ? new Color(0xB91C1C) : RED;
            } else if (kind == YELLOW) {
                bg = hot ? new Color(0x06B6D4) : ACCENT;
            } else {
                bg = hot ? PRIMARY_DARK : PRIMARY;
            }
            if (!isEnabled()) {
                bg = kind == GHOST ? new Color(0xF8FAFC) : new Color(0xC7D2DE);
            }
            g2.setColor(bg);
            g2.fillRoundRect(0, 0, getWidth(), getHeight(), 12, 12);
            if (kind == GHOST) {
                g2.setColor(BORDER_STRONG);
                g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 12, 12);
            }
            g2.dispose();
            super.paintComponent(g);
        }
    }

    /** White rounded panel with a thin border. */
    static class Card extends JPanel {
        Card() {
            setOpaque(false);
            setBorder(BorderFactory.createEmptyBorder(16, 18, 16, 18));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            antialias(g2);
            g2.setColor(Color.WHITE);
            g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 16, 16);
            g2.setColor(BORDER);
            g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 16, 16);
            g2.dispose();
            super.paintComponent(g);
        }
    }

    static class Bar extends JComponent {
        private double frac;
        private final Color color;

        Bar(Color color) {
            this.color = color;
            setPreferredSize(new Dimension(100, 8));
            setMinimumSize(new Dimension(20, 8));
            setMaximumSize(new Dimension(Integer.MAX_VALUE, 8));
            setAlignmentX(Component.LEFT_ALIGNMENT);
        }

        void set(double f) {
            frac = Math.max(0, Math.min(1, f));
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            antialias(g2);
            int h = getHeight();
            g2.setColor(new Color(0xE5E9F0));
            g2.fillRoundRect(0, 0, getWidth(), h, h, h);
            if (frac > 0) {
                g2.setColor(color);
                g2.fillRoundRect(0, 0, Math.max(h, (int) (getWidth() * frac)), h, h, h);
            }
            g2.dispose();
        }
    }

    /** Colors for the status chips: {background, text}. */
    static Color[] pillColors(String s) {
        if ("Open".equals(s)) {
            return new Color[]{new Color(0xDBEAFE), new Color(0x1D4ED8)};
        } else if ("Ready".equals(s)) {
            return new Color[]{new Color(0xFEF3C7), new Color(0x92400E)};
        } else if ("Delivered".equals(s)) {
            return new Color[]{new Color(0xDCFCE7), GREEN};
        }
        return new Color[]{new Color(0xE5E7EB), new Color(0x4B5563)};
    }

    static class SearchField extends JTextField {
        private final String hint;

        SearchField(String hint, int cols) {
            super(cols);
            this.hint = hint;
            styleField(this);
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            if (getText().isEmpty()) {
                Graphics2D g2 = (Graphics2D) g.create();
                antialias(g2);
                g2.setColor(new Color(0x9CA3AF));
                g2.setFont(getFont());
                g2.drawString(hint, getInsets().left, (getHeight() + g2.getFontMetrics().getAscent()
                        - g2.getFontMetrics().getDescent()) / 2);
                g2.dispose();
            }
        }
    }

    static void styleField(JComponent f) {
        f.setFont(font(Font.PLAIN, 14));
        f.setForeground(TEXT);
        f.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER_STRONG, 1),
                BorderFactory.createEmptyBorder(7, 10, 7, 10)));
    }

    static JTextField field(int cols) {
        JTextField f = new JTextField(cols);
        styleField(f);
        return f;
    }

    static <T> JComboBox<T> combo(T[] items) {
        JComboBox<T> c = new JComboBox<>(items);
        c.setFont(font(Font.PLAIN, 14));
        c.setBackground(Color.WHITE);
        return c;
    }

    static void styleSpinner(JSpinner s) {
        s.setFont(font(Font.PLAIN, 14));
        s.setBorder(BorderFactory.createLineBorder(BORDER_STRONG, 1));
    }

    /** Row of selectable chips, e.g.  All | Open | Ready | Delivered | Void. */
    static class PillBar extends JPanel {
        private final List<JButton> chips = new ArrayList<>();

        PillBar(String[] labels, int selected, IntConsumer onSelect) {
            super(new FlowLayout(FlowLayout.LEFT, 4, 0));
            setOpaque(false);
            for (int i = 0; i < labels.length; i++) {
                final int idx = i;
                JButton b = new JButton(labels[i]) {
                    @Override
                    protected void paintComponent(Graphics g) {
                        Graphics2D g2 = (Graphics2D) g.create();
                        antialias(g2);
                        boolean on = Boolean.TRUE.equals(getClientProperty("on"));
                        if (on) {
                            g2.setColor(PRIMARY);
                            g2.fillRoundRect(0, 0, getWidth(), getHeight(), getHeight(), getHeight());
                        } else if (getModel().isRollover()) {
                            g2.setColor(new Color(0xE9EEF5));
                            g2.fillRoundRect(0, 0, getWidth(), getHeight(), getHeight(), getHeight());
                        }
                        g2.dispose();
                        super.paintComponent(g);
                    }
                };
                b.setContentAreaFilled(false);
                b.setBorderPainted(false);
                b.setFocusPainted(false);
                b.setOpaque(false);
                b.setRolloverEnabled(true);
                b.setFont(font(Font.BOLD, 13));
                b.setBorder(BorderFactory.createEmptyBorder(6, 14, 6, 14));
                b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
                b.addActionListener(e -> {
                    select(idx);
                    onSelect.accept(idx);
                });
                chips.add(b);
                add(b);
            }
            select(selected);
        }

        void select(int idx) {
            for (int i = 0; i < chips.size(); i++) {
                JButton b = chips.get(i);
                b.putClientProperty("on", i == idx);
                b.setForeground(i == idx ? Color.WHITE : MUTED);
                b.repaint();
            }
        }
    }

    // ---- tables --------------------------------------------------------
    static class CellR extends DefaultTableCellRenderer {
        private final int align;

        CellR(int align) {
            this.align = align;
        }

        @Override
        public Component getTableCellRendererComponent(JTable t, Object v, boolean sel, boolean foc, int r, int c) {
            super.getTableCellRendererComponent(t, v, sel, false, r, c);
            setBorder(BorderFactory.createEmptyBorder(0, 12, 0, 12));
            setHorizontalAlignment(align);
            setForeground(TEXT);
            setBackground(sel ? PRIMARY_LIGHT : Color.WHITE);
            return this;
        }
    }

    static class BalanceR extends CellR {
        BalanceR() {
            super(SwingConstants.RIGHT);
        }

        @Override
        public Component getTableCellRendererComponent(JTable t, Object v, boolean sel, boolean foc, int r, int c) {
            super.getTableCellRendererComponent(t, v, sel, foc, r, c);
            String s = String.valueOf(v);
            setForeground(s.startsWith("Paid") ? GREEN : s.startsWith("-") ? MUTED : RED);
            return this;
        }
    }

    static class HeaderR extends DefaultTableCellRenderer {
        private final int align;

        HeaderR(int align) {
            this.align = align;
        }

        @Override
        public Component getTableCellRendererComponent(JTable t, Object v, boolean sel, boolean foc, int r, int c) {
            super.getTableCellRendererComponent(t, v == null ? "" : v.toString().toUpperCase(), false, false, r, c);
            setFont(font(Font.BOLD, 11));
            setForeground(MUTED);
            setBackground(Color.WHITE);
            setHorizontalAlignment(align);
            setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createMatteBorder(0, 0, 1, 0, BORDER),
                    BorderFactory.createEmptyBorder(0, 12, 0, 12)));
            return this;
        }
    }

    /** Table cell that draws a colored status chip. */
    static class PillR extends JPanel implements TableCellRenderer {
        private String text = "";

        PillR() {
            setOpaque(true);
        }

        @Override
        public Component getTableCellRendererComponent(JTable t, Object v, boolean sel, boolean foc, int r, int c) {
            text = String.valueOf(v);
            setBackground(sel ? PRIMARY_LIGHT : Color.WHITE);
            return this;
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g.create();
            antialias(g2);
            g2.setFont(font(Font.BOLD, 12));
            java.awt.FontMetrics fm = g2.getFontMetrics();
            int w = fm.stringWidth(text) + 22;
            int h = fm.getHeight() + 4;
            int y = (getHeight() - h) / 2;
            Color[] c = pillColors(text);
            g2.setColor(c[0]);
            g2.fillRoundRect(12, y, w, h, h, h);
            g2.setColor(c[1]);
            g2.drawString(text, 12 + 11, y + (h + fm.getAscent() - fm.getDescent()) / 2);
            g2.dispose();
        }
    }

    static DefaultTableModel readOnlyModel(String... cols) {
        return new DefaultTableModel(cols, 0) {
            @Override
            public boolean isCellEditable(int row, int col) {
                return false;
            }
        };
    }

    static void styleTable(JTable t, int... rightCols) {
        t.setRowHeight(40);
        t.setShowGrid(false);
        t.setShowHorizontalLines(true);
        t.setGridColor(new Color(0xEEF1F5));
        t.setIntercellSpacing(new Dimension(0, 1));
        t.setFont(font(Font.PLAIN, 13));
        t.setForeground(TEXT);
        t.setBackground(Color.WHITE);
        t.setSelectionBackground(PRIMARY_LIGHT);
        t.setSelectionForeground(TEXT);
        t.setFillsViewportHeight(true);
        JTableHeader h = t.getTableHeader();
        h.setReorderingAllowed(false);
        h.setPreferredSize(new Dimension(10, 38));
        t.setDefaultRenderer(Object.class, new CellR(SwingConstants.LEFT));
        for (int i = 0; i < t.getColumnCount(); i++) {
            boolean right = false;
            for (int rc : rightCols) {
                if (rc == i) {
                    right = true;
                }
            }
            t.getColumnModel().getColumn(i).setHeaderRenderer(new HeaderR(right ? SwingConstants.RIGHT : SwingConstants.LEFT));
            if (right) {
                t.getColumnModel().getColumn(i).setCellRenderer(new CellR(SwingConstants.RIGHT));
            }
        }
    }

    static JScrollPane tableScroll(JTable t) {
        JScrollPane sp = new JScrollPane(t);
        sp.setBorder(BorderFactory.createEmptyBorder());
        sp.getViewport().setBackground(Color.WHITE);
        return sp;
    }

    static void warn(Component parent, String msg) {
        JOptionPane.showMessageDialog(parent, msg, BUSINESS, JOptionPane.WARNING_MESSAGE);
    }

    static void info(Component parent, String msg) {
        JOptionPane.showMessageDialog(parent, msg, BUSINESS, JOptionPane.INFORMATION_MESSAGE);
    }

    // ======================================================================
    //  MODEL
    // ======================================================================
    static class User {
        final String username;
        final String password;
        final String display;
        final String role;

        User(String username, String password, String display, String role) {
            this.username = username;
            this.password = password;
            this.display = display;
            this.role = role;
        }

        boolean isAdmin() {
            return "Admin".equals(role);
        }
    }

    enum Stage {
        WASH("Washing", "Washer", 40),
        DRY("Drying", "Dryer", 45),
        IRON("Ironing", "Ironing Station", 20);

        final String label;
        final String machineName;
        final int baseMinutes;

        Stage(String label, String machineName, int baseMinutes) {
            this.label = label;
            this.machineName = machineName;
            this.baseMinutes = baseMinutes;
        }
    }

    enum ServiceType {
        WASH_ONLY("Wash Only", 40.0, "", Stage.WASH),
        DRY_ONLY("Dry Only", 30.0, "", Stage.DRY),
        IRON_ONLY("Iron Only", 25.0, "", Stage.IRON),
        WASH_DRY("Wash & Dry", 60.0, "", Stage.WASH, Stage.DRY),
        WASH_DRY_IRON("Wash, Dry & Iron", 85.0, "", Stage.WASH, Stage.DRY, Stage.IRON),
        FULL("Full Service (Premium)", 110.0, "Premium detergent + softener, folded & packed",
                Stage.WASH, Stage.DRY, Stage.IRON);

        final String label;
        final double ratePerKg;
        final String perks;
        final Stage[] stages;

        ServiceType(String label, double ratePerKg, String perks, Stage... stages) {
            this.label = label;
            this.ratePerKg = ratePerKg;
            this.perks = perks;
            this.stages = stages;
        }

        String stageSummary() {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < stages.length; i++) {
                if (i > 0) {
                    sb.append(" > ");
                }
                sb.append(stages[i].label);
            }
            return sb.toString();
        }

        @Override
        public String toString() {
            return String.format("%s  (\u20B1%.0f/kg)", label, ratePerKg);
        }
    }

    enum Temperature {
        COLD("Cold"), WARM("Warm"), HOT("Hot");

        final String label;

        Temperature(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    enum PayMethod {
        CASH("Cash"), CARD("Card"), EWALLET("E-Wallet");

        final String label;

        PayMethod(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    enum State {
        QUEUED("Open"), RUNNING("Open"), READY("Ready"), PICKED_UP("Delivered"), VOID("Void");

        final String display;

        State(String display) {
            this.display = display;
        }
    }

    static class Order implements Serializable {
        private static final long serialVersionUID = 2L;

        int id;
        final String customerName;
        final String contact;
        final ServiceType service;
        final Temperature temperature;
        final double weightKg;
        final int itemCount;
        final String notes;
        final LocalDateTime createdAt = LocalDateTime.now();
        LocalDateTime pickupTime;
        LocalDateTime paidAt;
        final double total;

        State state = State.QUEUED;
        int stageIndex = 0;
        String machineName = null;
        boolean paid = false;
        PayMethod payMethod = null;

        Order(String customerName, String contact, ServiceType service, Temperature temperature,
              double weightKg, int itemCount, String notes) {
            this.customerName = customerName;
            this.contact = contact;
            this.service = service;
            this.temperature = temperature;
            this.weightKg = weightKg;
            this.itemCount = itemCount;
            this.notes = notes;
            this.total = calculateTotal();
        }

        String orderNo() {
            return String.format("AC-%d-%05d", createdAt.getYear(), id);
        }

        double calculateTotal() {
            double raw = weightKg > 0 ? weightKg * service.ratePerKg : itemCount * service.ratePerKg * 0.3;
            return Math.round(raw * 100.0) / 100.0;
        }

        int minutesFor(Stage stage) {
            double load = weightKg > 0 ? weightKg * 2.0 : itemCount * 0.5;
            return (int) Math.round(stage.baseMinutes + load);
        }

        Stage currentStage() {
            return service.stages[Math.min(stageIndex, service.stages.length - 1)];
        }

        String balanceText() {
            if (state == State.VOID) {
                return "-";
            }
            return paid ? "Paid" : peso(total) + " due";
        }
    }

    static class Machine {
        final String name;
        final Stage stage;
        Order order = null;
        double remaining = 0;
        double totalMinutes = 0;
        String lastDone = null;   // e.g. "#1 test1" - shown on the card when the machine is idle

        Machine(String name, Stage stage) {
            this.name = name;
            this.stage = stage;
        }

        boolean isFree() {
            return order == null;
        }
    }

    // ======================================================================
    //  OUR OWN QUEUE  (the core data structure of the system)
    // ======================================================================
    /**
     * FIFO queue of orders built from linked nodes.
     * enqueue = add at the tail, dequeue = take from the head. Both O(1).
     */
    static class OrderQueue implements Iterable<Order> {

        private static class Node {
            final Order data;
            Node next;

            Node(Order data) {
                this.data = data;
            }
        }

        private Node head;   // front of the line (served first)
        private Node tail;   // back of the line (newest arrival)
        private int size;

        /** Add an order at the back of the line.  O(1) */
        void enqueue(Order o) {
            Node n = new Node(o);
            if (tail == null) {
                head = n;
                tail = n;
            } else {
                tail.next = n;
                tail = n;
            }
            size++;
        }

        /** Remove and return the order at the front, or null if empty.  O(1) */
        Order dequeue() {
            if (head == null) {
                return null;
            }
            Node n = head;
            head = n.next;
            if (head == null) {
                tail = null;
            }
            size--;
            return n.data;
        }

        /** Look at the front order without removing it.  O(1) */
        Order peek() {
            return head == null ? null : head.data;
        }

        boolean isEmpty() {
            return size == 0;
        }

        int size() {
            return size;
        }

        /** Remove a specific order from anywhere in the line (used by Void).  O(n) */
        boolean remove(Order o) {
            Node prev = null;
            Node cur = head;
            while (cur != null) {
                if (cur.data == o) {
                    if (prev == null) {
                        head = cur.next;
                    } else {
                        prev.next = cur.next;
                    }
                    if (cur == tail) {
                        tail = prev;
                    }
                    size--;
                    return true;
                }
                prev = cur;
                cur = cur.next;
            }
            return false;
        }

        /** Position in line (1 = front), or -1 if not in this queue.  O(n) */
        int positionOf(Order o) {
            int pos = 1;
            for (Node cur = head; cur != null; cur = cur.next) {
                if (cur.data == o) {
                    return pos;
                }
                pos++;
            }
            return -1;
        }

        @Override
        public Iterator<Order> iterator() {
            return new Iterator<Order>() {
                private Node cur = head;

                @Override
                public boolean hasNext() {
                    return cur != null;
                }

                @Override
                public Order next() {
                    Order o = cur.data;
                    cur = cur.next;
                    return o;
                }
            };
        }
    }

    // ======================================================================
    //  SHOP ENGINE: parallel machines, first-come-first-served queue per stage
    // ======================================================================
    static class Shop {
        // Multi-server queue: every stage has several machines (servers) but
        // only ONE waiting line (OrderQueue). Strict FIFO, no priority.
        static final File DATA_FILE = new File(System.getProperty("user.home"), "aquacare_data.dat");
        static final int[] SPEEDS = {1, 5, 15, 60};

        final List<Machine> machines = new ArrayList<>();
        final List<Order> orders = new ArrayList<>();
        final Map<Stage, OrderQueue> queues = new EnumMap<>(Stage.class);
        final List<String> logLines = new ArrayList<>();
        double clockMinutes = 8 * 60;
        int nextId = 1;
        boolean paused = false;
        int speedIdx = 1;
        boolean persist = true;

        Shop() {
            for (int i = 1; i <= WASHERS; i++) {
                machines.add(new Machine("Washer " + i, Stage.WASH));
            }
            for (int i = 1; i <= DRYERS; i++) {
                machines.add(new Machine("Dryer " + i, Stage.DRY));
            }
            for (int i = 1; i <= IRONING_STATIONS; i++) {
                machines.add(new Machine("Ironing " + i, Stage.IRON));
            }
            for (Stage s : Stage.values()) {
                queues.put(s, new OrderQueue());
            }
        }

        String clockText() {
            int m = (int) clockMinutes;
            return String.format("Day %d  %02d:%02d", m / 1440 + 1, (m / 60) % 24, m % 60);
        }

        int logCount = 0;   // grows with every log line (lets pages notice new lines)

        /** Wipes everything: orders, queues, machines, log, numbering and the saved file. */
        void reset(String message) {
            orders.clear();
            for (Stage s : Stage.values()) {
                queues.put(s, new OrderQueue());
            }
            for (Machine m : machines) {
                m.order = null;
                m.remaining = 0;
                m.totalMinutes = 0;
                m.lastDone = null;
            }
            logLines.clear();
            nextId = 1;
            clockMinutes = 8 * 60;
            if (DATA_FILE.exists()) {
                DATA_FILE.delete();
            }
            log(message);
        }

        void log(String msg) {
            logCount++;
            logLines.add("[" + clockText() + "] " + msg);
            if (logLines.size() > 300) {
                logLines.remove(0);
            }
        }

        // ---- saving / loading ----
        void save() {
            if (!persist) {
                return;
            }
            try (ObjectOutputStream out = new ObjectOutputStream(new FileOutputStream(DATA_FILE))) {
                out.writeInt(nextId);
                out.writeDouble(clockMinutes);
                out.writeObject(new ArrayList<Order>(orders));
            } catch (IOException e) {
                System.err.println("Could not save data: " + e.getMessage());
            }
        }

        @SuppressWarnings("unchecked")
        void load() {
            if (!DATA_FILE.exists()) {
                return;
            }
            try (ObjectInputStream in = new ObjectInputStream(new FileInputStream(DATA_FILE))) {
                nextId = in.readInt();
                clockMinutes = in.readDouble();
                orders.addAll((List<Order>) in.readObject());
            } catch (Exception e) {
                System.err.println("Could not load saved data, starting fresh: " + e.getMessage());
                orders.clear();
                return;
            }
            for (Order o : orders) {
                if (o.state == State.QUEUED || o.state == State.RUNNING) {
                    o.state = State.QUEUED;
                    o.machineName = null;
                    queues.get(o.currentStage()).enqueue(o);
                }
            }
            assignWaiting();
            log("Saved data loaded: " + orders.size() + " orders");
        }

        // ---- operations ----
        Order addOrder(String name, String contact, ServiceType type, Temperature temp,
                       double kg, int items, String notes) {
            Order o = new Order(name, contact, type, temp, kg, items, notes);
            o.id = nextId++;
            orders.add(o);
            queues.get(o.currentStage()).enqueue(o);
            log(o.orderNo() + " received (" + name + ") - " + type.stageSummary());
            assignWaiting();
            save();
            return o;
        }

        void recordPayment(Order o, PayMethod method) {
            o.paid = true;
            o.payMethod = method;
            o.paidAt = LocalDateTime.now();
            log(o.orderNo() + " paid via " + method.label);
            save();
        }

        void deliver(Order o) {
            o.state = State.PICKED_UP;
            o.pickupTime = LocalDateTime.now();
            log(o.orderNo() + " delivered to " + o.customerName);
            save();
        }

        void voidOrder(Order o) {
            if (o.state == State.PICKED_UP || o.state == State.VOID) {
                return;
            }
            queues.get(o.currentStage()).remove(o);
            for (Machine m : machines) {
                if (m.order == o) {
                    m.order = null;
                    m.remaining = 0;
                    m.totalMinutes = 0;
                }
            }
            o.state = State.VOID;
            o.machineName = null;
            log(o.orderNo() + " VOIDED");
            assignWaiting();
            save();
        }

        /**
         * Advance the simulation. The time is processed ONE MINUTE AT A TIME, so a
         * machine that finishes in the middle of a big jump hands over to the next
         * waiting order right away (no machine time is wasted at high speed).
         */
        void tick(double minutes) {
            int steps = (int) Math.max(1, Math.round(minutes));
            boolean changed = false;
            for (int i = 0; i < steps; i++) {
                if (step()) {
                    changed = true;
                }
            }
            if (changed) {
                save();
            }
        }

        private boolean step() {
            clockMinutes += 1;
            boolean changed = false;
            for (Machine m : machines) {
                if (m.order != null) {
                    m.remaining -= 1;
                    if (m.remaining <= 0) {
                        finish(m);
                        changed = true;
                    }
                }
            }
            if (assignWaiting()) {
                changed = true;
            }
            return changed;
        }

        private void finish(Machine m) {
            Order o = m.order;
            m.order = null;
            m.remaining = 0;
            m.totalMinutes = 0;
            m.lastDone = "#" + o.id + " " + o.customerName;
            o.machineName = null;
            o.stageIndex++;
            if (o.stageIndex >= o.service.stages.length) {
                o.state = State.READY;
                log(o.orderNo() + " is READY - customer notified (simulated): " + o.customerName + " (" + o.contact + ")");
            } else {
                o.state = State.QUEUED;
                queues.get(o.currentStage()).enqueue(o);
                log(o.orderNo() + " finished " + m.stage.label + ", waiting for " + o.currentStage().label);
            }
        }

        /** Every free machine takes the front order of its stage queue. Returns true if any job started. */
        boolean assignWaiting() {
            boolean started = false;
            for (Machine m : machines) {
                if (m.isFree()) {
                    Order next = queues.get(m.stage).dequeue();
                    if (next != null) {
                        m.order = next;
                        m.totalMinutes = next.minutesFor(m.stage);
                        m.remaining = m.totalMinutes;
                        next.state = State.RUNNING;
                        next.machineName = m.name;
                        started = true;
                        log(next.orderNo() + " started " + m.stage.label + " on " + m.name
                                + " (" + (int) m.totalMinutes + " min)");
                    }
                }
            }
            return started;
        }

        int queuePosition(Order o) {
            return queues.get(o.currentStage()).positionOf(o);
        }

        double minutesLeft(Order o) {
            for (Machine m : machines) {
                if (m.order == o) {
                    return m.remaining;
                }
            }
            return 0;
        }

        int busyCount(Stage s) {
            int n = 0;
            for (Machine m : machines) {
                if (m.stage == s && !m.isFree()) {
                    n++;
                }
            }
            return n;
        }

        int machineCount(Stage s) {
            int n = 0;
            for (Machine m : machines) {
                if (m.stage == s) {
                    n++;
                }
            }
            return n;
        }

        List<Order> newestFirst() {
            List<Order> copy = new ArrayList<>(orders);
            Collections.reverse(copy);
            return copy;
        }
    }

    static String receiptText(Order o) {
        StringBuilder sb = new StringBuilder();
        sb.append("============== AQUACARE ==============\n");
        sb.append("      Laundry Management System\n");
        sb.append("RECEIPT / CLAIM TICKET\n");
        sb.append("Order No : ").append(o.orderNo()).append("\n");
        sb.append("-----------------------------------------\n");
        sb.append("Customer : ").append(o.customerName).append("\n");
        sb.append("Contact  : ").append(o.contact).append("\n");
        sb.append("Service  : ").append(o.service.label).append("\n");
        sb.append("Steps    : ").append(o.service.stageSummary()).append("\n");
        if (!o.service.perks.isEmpty()) {
            sb.append("Includes : ").append(o.service.perks).append("\n");
        }
        sb.append("Wash temp: ").append(o.temperature.label).append("\n");
        sb.append("Weight   : ").append(o.weightKg).append(" kg\n");
        sb.append("Items    : ").append(o.itemCount).append("\n");
        if (!o.notes.isEmpty()) {
            sb.append("Notes    : ").append(o.notes).append("\n");
        }
        sb.append("Received : ").append(o.createdAt.format(DATE_FMT)).append("\n");
        sb.append("-----------------------------------------\n");
        sb.append("TOTAL    : ").append(peso(o.total)).append("\n");
        sb.append("Status   : ").append(o.state.display).append("\n");
        sb.append("Payment  : ").append(o.paid ? "PAID (" + o.payMethod.label + ")" : "UNPAID - pay at pick-up").append("\n");
        sb.append("=========================================\n");
        sb.append("Please show this order number when\nclaiming your laundry. Thank you!");
        return sb.toString();
    }

    // ======================================================================
    //  DIALOGS
    // ======================================================================
    static class PaymentDialog extends JDialog {
        private PayMethod method = PayMethod.CASH;
        private final Order order;
        private final Shop shop;
        private final JTextField tendered = field(10);

        PaymentDialog(Window owner, Shop shop, Order order, String title, boolean allowLater) {
            super(owner, title, Dialog.ModalityType.APPLICATION_MODAL);
            this.order = order;
            this.shop = shop;
            JPanel root = new JPanel(new BorderLayout(0, 14));
            root.setBackground(Color.WHITE);
            root.setBorder(BorderFactory.createEmptyBorder(22, 26, 22, 26));

            JPanel top = clear(new GridLayout(3, 1, 0, 2));
            top.add(label(order.orderNo() + "  -  " + order.customerName, Font.PLAIN, 13, MUTED));
            top.add(label("Amount due", Font.PLAIN, 13, MUTED));
            top.add(label(peso(order.total), Font.BOLD, 30, PRIMARY));

            JPanel methods = clear(new GridLayout(0, 1, 0, 4));
            ButtonGroup group = new ButtonGroup();
            JRadioButton cash = radio("Cash", true);
            JRadioButton card = radio("Card", false);
            JRadioButton ewallet = radio("E-Wallet", false);
            group.add(cash);
            group.add(card);
            group.add(ewallet);
            methods.add(label("Payment method", Font.BOLD, 13, TEXT));
            methods.add(cash);
            methods.add(card);
            methods.add(ewallet);
            JPanel tenderRow = clear(new BorderLayout(8, 0));
            tenderRow.add(label("Cash received (\u20B1)", Font.PLAIN, 13, MUTED), BorderLayout.WEST);
            tenderRow.add(tendered, BorderLayout.CENTER);
            methods.add(tenderRow);
            cash.addActionListener(e -> {
                method = PayMethod.CASH;
                tendered.setEnabled(true);
            });
            card.addActionListener(e -> {
                method = PayMethod.CARD;
                tendered.setEnabled(false);
            });
            ewallet.addActionListener(e -> {
                method = PayMethod.EWALLET;
                tendered.setEnabled(false);
            });

            Btn confirm = new Btn("Confirm payment", Btn.PRIMARY_K);
            confirm.addActionListener(e -> confirmPayment());
            Btn other = new Btn(allowLater ? "Pay at pick-up" : "Cancel", Btn.GHOST);
            other.addActionListener(e -> dispose());
            JPanel buttons = clear(new FlowLayout(FlowLayout.RIGHT, 8, 0));
            buttons.add(other);
            buttons.add(confirm);

            root.add(top, BorderLayout.NORTH);
            root.add(methods, BorderLayout.CENTER);
            root.add(buttons, BorderLayout.SOUTH);
            setContentPane(root);
            pack();
            setMinimumSize(new Dimension(380, 0));
            setLocationRelativeTo(owner);
        }

        private JRadioButton radio(String text, boolean sel) {
            JRadioButton r = new JRadioButton(text, sel);
            r.setOpaque(false);
            r.setFont(font(Font.PLAIN, 14));
            return r;
        }

        private void confirmPayment() {
            String msg = "Payment received via " + method.label + ".";
            if (method == PayMethod.CASH) {
                double cashIn;
                try {
                    cashIn = Double.parseDouble(tendered.getText().trim().replace(",", ""));
                } catch (NumberFormatException ex) {
                    warn(this, "Enter the cash amount received.");
                    return;
                }
                if (cashIn + 0.001 < order.total) {
                    warn(this, "Cash received is less than the amount due (" + peso(order.total) + ").");
                    return;
                }
                msg += "\nChange: " + peso(cashIn - order.total);
            }
            shop.recordPayment(order, method);
            info(this, msg);
            dispose();
        }
    }

    static class ReceiptDialog extends JDialog {
        ReceiptDialog(Window owner, Order order) {
            super(owner, "Receipt", Dialog.ModalityType.APPLICATION_MODAL);
            JPanel root = new JPanel(new BorderLayout(0, 12));
            root.setBackground(Color.WHITE);
            root.setBorder(BorderFactory.createEmptyBorder(18, 22, 18, 22));
            JLabel logo = logoLabel(72);
            logo.setHorizontalAlignment(SwingConstants.CENTER);
            JTextArea area = new JTextArea(receiptText(order));
            area.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
            area.setEditable(false);
            area.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
            Btn print = new Btn("Print", Btn.PRIMARY_K);
            print.addActionListener(e -> {
                try {
                    area.print();
                } catch (Exception ex) {
                    warn(this, "Could not print: " + ex.getMessage());
                }
            });
            Btn close = new Btn("Close", Btn.GHOST);
            close.addActionListener(e -> dispose());
            JPanel buttons = clear(new FlowLayout(FlowLayout.RIGHT, 8, 0));
            buttons.add(close);
            buttons.add(print);
            root.add(logo, BorderLayout.NORTH);
            root.add(area, BorderLayout.CENTER);
            root.add(buttons, BorderLayout.SOUTH);
            setContentPane(root);
            pack();
            setLocationRelativeTo(owner);
        }
    }

    // ======================================================================
    //  PAGE BASE
    // ======================================================================
    interface Page {
        void refresh();
    }

    static JPanel pagePanel() {
        JPanel p = new JPanel(new BorderLayout(0, 16));
        p.setBackground(BG);
        p.setBorder(BorderFactory.createEmptyBorder(22, 28, 22, 28));
        return p;
    }

    static JPanel statCard(String caption, JLabel value, Color color) {
        Card c = new Card();
        c.setLayout(new BoxLayout(c, BoxLayout.Y_AXIS));
        JLabel cap = label(caption, Font.PLAIN, 12, MUTED);
        cap.setAlignmentX(Component.LEFT_ALIGNMENT);
        value.setFont(font(Font.BOLD, 28));
        value.setForeground(color);
        value.setAlignmentX(Component.LEFT_ALIGNMENT);
        stretch(cap);
        stretch(value);
        c.add(cap);
        c.add(Box.createVerticalStrut(6));
        c.add(value);
        return c;
    }

    // ======================================================================
    //  DASHBOARD
    // ======================================================================
    static class DashboardPage extends JPanel implements Page {
        private final Shop shop;
        private final JLabel vToday = new JLabel("0");
        private final JLabel vProcess = new JLabel("0");
        private final JLabel vReady = new JLabel("0");
        private final JLabel vCash = new JLabel("0");
        private final DefaultTableModel model = readOnlyModel("Order", "Customer", "Total", "Status");
        private final JTable table = new JTable(model);
        private final Bar[] bars = new Bar[3];
        private final JLabel[] barText = new JLabel[3];
        private final Stage[] stages = Stage.values();

        DashboardPage(Shop shop) {
            this.shop = shop;
            setLayout(new BorderLayout(0, 16));
            setBackground(BG);
            setBorder(BorderFactory.createEmptyBorder(22, 28, 22, 28));

            JPanel stats = clear(new GridLayout(1, 4, 16, 0));
            stats.add(statCard("Orders today", vToday, TEXT));
            stats.add(statCard("In process", vProcess, PRIMARY));
            stats.add(statCard("Ready for pick-up", vReady, new Color(0xB45309)));
            stats.add(statCard("Collected today", vCash, GREEN));
            add(stats, BorderLayout.NORTH);

            Card recent = new Card();
            recent.setLayout(new BorderLayout(0, 10));
            recent.add(label("Recent orders", Font.BOLD, 15, TEXT), BorderLayout.NORTH);
            styleTable(table, 2);
            table.getColumnModel().getColumn(3).setCellRenderer(new PillR());
            recent.add(tableScroll(table), BorderLayout.CENTER);

            Card machines = new Card();
            machines.setLayout(new BoxLayout(machines, BoxLayout.Y_AXIS));
            JLabel mt = label("Machines right now", Font.BOLD, 15, TEXT);
            mt.setAlignmentX(Component.LEFT_ALIGNMENT);
            machines.add(mt);
            Color[] cols = {PRIMARY, ORANGE, TEAL};
            for (int i = 0; i < 3; i++) {
                machines.add(Box.createVerticalStrut(18));
                barText[i] = label(" ", Font.PLAIN, 13, TEXT);
                barText[i].setAlignmentX(Component.LEFT_ALIGNMENT);
                stretch(barText[i]);
                bars[i] = new Bar(cols[i]);
                machines.add(barText[i]);
                machines.add(Box.createVerticalStrut(6));
                machines.add(bars[i]);
            }
            machines.add(Box.createVerticalStrut(22));
            JLabel note = label("<html>" + WASHERS + " washers, " + DRYERS + " dryers, " + IRONING_STATIONS
                    + " ironing stations.<br>First-come-first-served queue for each stage.</html>", Font.PLAIN, 12, MUTED);
            note.setAlignmentX(Component.LEFT_ALIGNMENT);
            machines.add(note);
            machines.add(Box.createVerticalGlue());
            machines.setPreferredSize(new Dimension(300, 100));

            JPanel center = clear(new BorderLayout(16, 0));
            center.add(recent, BorderLayout.CENTER);
            center.add(machines, BorderLayout.EAST);
            add(center, BorderLayout.CENTER);
        }

        @Override
        public void refresh() {
            LocalDate today = LocalDate.now();
            int todayCount = 0;
            int proc = 0;
            int ready = 0;
            double cash = 0;
            for (Order o : shop.orders) {
                if (o.state == State.VOID) {
                    continue;
                }
                if (o.createdAt.toLocalDate().equals(today)) {
                    todayCount++;
                }
                if (o.state == State.QUEUED || o.state == State.RUNNING) {
                    proc++;
                }
                if (o.state == State.READY) {
                    ready++;
                }
                if (o.paid && o.paidAt != null && o.paidAt.toLocalDate().equals(today)) {
                    cash += o.total;
                }
            }
            vToday.setText(String.valueOf(todayCount));
            vProcess.setText(String.valueOf(proc));
            vReady.setText(String.valueOf(ready));
            vCash.setText(peso(cash));
            for (int i = 0; i < 3; i++) {
                int busy = shop.busyCount(stages[i]);
                int total = shop.machineCount(stages[i]);
                barText[i].setText(stages[i].machineName + "s:  " + busy + " of " + total + " busy");
                bars[i].set(total == 0 ? 0 : (double) busy / total);
            }
            model.setRowCount(0);
            int n = 0;
            for (Order o : shop.newestFirst()) {
                model.addRow(new Object[]{o.orderNo(), o.customerName, peso(o.total), o.state.display});
                if (++n >= 8) {
                    break;
                }
            }
        }
    }

    // ======================================================================
    //  NEW ORDER
    // ======================================================================
    static class NewOrderPage extends JPanel implements Page {
        private final Shop shop;
        private final Shell shell;
        private final JTextField nameField = field(20);
        private final JTextField contactField = field(20);
        private final JComboBox<ServiceType> serviceBox = combo(ServiceType.values());
        private final JComboBox<Temperature> tempBox = combo(Temperature.values());
        private final JSpinner weightSpin = new JSpinner(new SpinnerNumberModel(0.0, 0.0, 100.0, 0.5));
        private final JSpinner itemSpin = new JSpinner(new SpinnerNumberModel(0, 0, 200, 1));
        private final JTextArea notes = new JTextArea(3, 20);
        private final JLabel steps = label(" ", Font.PLAIN, 13, MUTED);
        private final JLabel totalLabel = label(" ", Font.BOLD, 26, PRIMARY);

        NewOrderPage(Shop shop, Shell shell) {
            this.shop = shop;
            this.shell = shell;
            setLayout(new GridBagLayout());
            setBackground(BG);

            styleSpinner(weightSpin);
            styleSpinner(itemSpin);
            Dimension fieldSize = new Dimension(270, 38);
            for (JComponent c : new JComponent[]{nameField, contactField, serviceBox, tempBox, weightSpin, itemSpin}) {
                c.setPreferredSize(fieldSize);
            }
            notes.setFont(font(Font.PLAIN, 14));
            notes.setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));
            notes.setLineWrap(true);
            notes.setWrapStyleWord(true);
            JScrollPane notesScroll = new JScrollPane(notes);
            notesScroll.setBorder(BorderFactory.createLineBorder(BORDER_STRONG, 1));
            notesScroll.setPreferredSize(new Dimension(100, 84));

            Card card = new Card();
            card.setLayout(new GridBagLayout());
            card.setBorder(BorderFactory.createEmptyBorder(24, 28, 24, 28));
            GridBagConstraints g = new GridBagConstraints();
            g.fill = GridBagConstraints.HORIZONTAL;
            g.weightx = 1;
            g.insets = new Insets(4, 8, 4, 8);

            g.gridx = 0;
            g.gridy = 0;
            g.gridwidth = 2;
            card.add(label("New order", Font.BOLD, 20, TEXT), g);
            g.gridy = 1;
            card.add(label("Fill in the customer and laundry details", Font.PLAIN, 13, MUTED), g);
            g.gridwidth = 1;
            int r = 2;
            addPair(card, g, r, "Customer name", nameField, "Contact number", contactField);
            r += 2;
            addPair(card, g, r, "Service", serviceBox, "Wash temperature", tempBox);
            r += 2;
            addPair(card, g, r, "Weight (kg)", weightSpin, "Item count", itemSpin);
            r += 2;

            g.gridx = 0;
            g.gridy = r++;
            g.gridwidth = 2;
            card.add(label("Notes (optional)", Font.BOLD, 12, MUTED), g);
            g.gridy = r++;
            card.add(notesScroll, g);

            JPanel sum = clear(new BorderLayout());
            JPanel left = clear(new GridLayout(2, 1));
            left.add(steps);
            left.add(label("Estimated total", Font.PLAIN, 12, MUTED));
            sum.add(left, BorderLayout.WEST);
            sum.add(totalLabel, BorderLayout.EAST);
            sum.setBorder(BorderFactory.createEmptyBorder(10, 0, 4, 0));
            g.gridy = r++;
            card.add(sum, g);

            Btn clearBtn = new Btn("Clear", Btn.GHOST);
            Btn create = new Btn("Create order and take payment", Btn.PRIMARY_K);
            clearBtn.addActionListener(e -> resetForm());
            create.addActionListener(e -> submit());
            JPanel buttons = clear(new FlowLayout(FlowLayout.RIGHT, 8, 0));
            buttons.add(clearBtn);
            buttons.add(create);
            g.gridy = r;
            card.add(buttons, g);

            add(card);

            serviceBox.addActionListener(e -> preview());
            weightSpin.addChangeListener(e -> preview());
            itemSpin.addChangeListener(e -> preview());
            preview();
        }

        private void addPair(JPanel card, GridBagConstraints g, int row, String l1, JComponent c1,
                             String l2, JComponent c2) {
            g.gridy = row;
            g.gridx = 0;
            card.add(label(l1, Font.BOLD, 12, MUTED), g);
            g.gridx = 1;
            card.add(label(l2, Font.BOLD, 12, MUTED), g);
            g.gridy++;
            g.gridx = 0;
            card.add(c1, g);
            g.gridx = 1;
            card.add(c2, g);
        }

        private void preview() {
            ServiceType t = (ServiceType) serviceBox.getSelectedItem();
            steps.setText(t.stageSummary());
            Order tmp = new Order("", "", t, Temperature.COLD, (double) weightSpin.getValue(),
                    (int) itemSpin.getValue(), "");
            totalLabel.setText(peso(tmp.total));
        }

        private void submit() {
            String name = nameField.getText().trim();
            String contact = contactField.getText().trim();
            double kg = (double) weightSpin.getValue();
            int items = (int) itemSpin.getValue();
            if (name.isEmpty() || contact.isEmpty()) {
                warn(this, "Please enter the customer name and contact number.");
                return;
            }
            if (contact.replaceAll("[^0-9]", "").length() < 7) {
                warn(this, "The contact number needs at least 7 digits.");
                return;
            }
            if (kg <= 0 && items <= 0) {
                warn(this, "Please enter a weight or an item count.");
                return;
            }
            Order o = shop.addOrder(name, contact, (ServiceType) serviceBox.getSelectedItem(),
                    (Temperature) tempBox.getSelectedItem(), kg, items, notes.getText().trim());
            Window w = SwingUtilities.getWindowAncestor(this);
            new PaymentDialog(w, shop, o, "Collect payment", true).setVisible(true);
            new ReceiptDialog(w, o).setVisible(true);
            resetForm();
            shell.show("Machines");
        }

        void resetForm() {
            nameField.setText("");
            contactField.setText("");
            serviceBox.setSelectedIndex(0);
            tempBox.setSelectedIndex(0);
            weightSpin.setValue(0.0);
            itemSpin.setValue(0);
            notes.setText("");
            preview();
        }

        @Override
        public void refresh() {
            // form keeps its own state
        }
    }

    // ======================================================================
    //  ORDERS
    // ======================================================================
    static class OrdersPage extends JPanel implements Page {
        private final Shop shop;
        private final Shell shell;
        private final User user;
        private final SearchField search = new SearchField("Search order no. / customer / contact", 26);
        private final DefaultTableModel model = readOnlyModel("Order", "Customer", "Date", "Total", "Balance", "Status");
        private final JTable table = new JTable(model);
        private final JLabel count = label(" ", Font.PLAIN, 13, MUTED);
        private final List<Order> shown = new ArrayList<>();
        private int statusIdx = 0;
        private int periodIdx = 2;
        private String lastSig = "";

        OrdersPage(Shop shop, Shell shell, User user) {
            this.shop = shop;
            this.shell = shell;
            this.user = user;
            setLayout(new BorderLayout(0, 14));
            setBackground(BG);
            setBorder(BorderFactory.createEmptyBorder(22, 28, 22, 28));

            JPanel top = clear(new BorderLayout(0, 10));
            JPanel row1 = clear(new BorderLayout());
            row1.add(search, BorderLayout.WEST);
            JPanel exports = clear(new FlowLayout(FlowLayout.RIGHT, 8, 0));
            Btn csv = new Btn("Export CSV", Btn.GHOST);
            Btn print = new Btn("Print", Btn.GHOST);
            csv.addActionListener(e -> exportCsv());
            print.addActionListener(e -> printTable());
            exports.add(csv);
            exports.add(print);
            row1.add(exports, BorderLayout.EAST);
            JPanel row2 = clear(new FlowLayout(FlowLayout.LEFT, 0, 0));
            row2.add(new PillBar(new String[]{"All", "Open", "Ready", "Delivered", "Void"}, 0, i -> {
                statusIdx = i;
                refreshNow();
            }));
            row2.add(Box.createHorizontalStrut(24));
            row2.add(new PillBar(new String[]{"Today", "This month", "All time"}, 2, i -> {
                periodIdx = i;
                refreshNow();
            }));
            top.add(row1, BorderLayout.NORTH);
            top.add(row2, BorderLayout.CENTER);
            add(top, BorderLayout.NORTH);

            styleTable(table, 3, 4);
            table.getColumnModel().getColumn(4).setCellRenderer(new BalanceR());
            table.getColumnModel().getColumn(5).setCellRenderer(new PillR());
            int[] widths = {150, 200, 170, 100, 120, 110};
            for (int i = 0; i < widths.length; i++) {
                table.getColumnModel().getColumn(i).setPreferredWidth(widths[i]);
            }
            table.addMouseListener(new java.awt.event.MouseAdapter() {
                @Override
                public void mouseClicked(java.awt.event.MouseEvent e) {
                    if (e.getClickCount() == 2) {
                        showReceipt();
                    }
                }
            });
            Card card = new Card();
            card.setLayout(new BorderLayout());
            card.setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));
            card.add(tableScroll(table), BorderLayout.CENTER);
            add(card, BorderLayout.CENTER);

            JPanel actions = clear(new FlowLayout(FlowLayout.LEFT, 8, 0));
            Btn pay = new Btn("Collect payment", Btn.PRIMARY_K);
            Btn deliver = new Btn("Mark delivered", Btn.YELLOW);
            Btn receipt = new Btn("View receipt", Btn.GHOST);
            Btn voidBtn = new Btn("Void order", Btn.DANGER);
            pay.addActionListener(e -> collectPayment());
            deliver.addActionListener(e -> markDelivered());
            receipt.addActionListener(e -> showReceipt());
            voidBtn.addActionListener(e -> voidSelected());
            actions.add(pay);
            actions.add(deliver);
            actions.add(receipt);
            if (user.isAdmin()) {
                actions.add(voidBtn);
            }
            JPanel bottom = clear(new BorderLayout());
            bottom.add(actions, BorderLayout.WEST);
            bottom.add(count, BorderLayout.EAST);
            add(bottom, BorderLayout.SOUTH);

            search.getDocument().addDocumentListener(new DocumentListener() {
                public void insertUpdate(DocumentEvent e) {
                    refreshNow();
                }

                public void removeUpdate(DocumentEvent e) {
                    refreshNow();
                }

                public void changedUpdate(DocumentEvent e) {
                    refreshNow();
                }
            });
        }

        private void refreshNow() {
            lastSig = null;
            refresh();
        }

        private boolean matches(Order o) {
            if (statusIdx == 1 && !(o.state == State.QUEUED || o.state == State.RUNNING)) {
                return false;
            }
            if (statusIdx == 2 && o.state != State.READY) {
                return false;
            }
            if (statusIdx == 3 && o.state != State.PICKED_UP) {
                return false;
            }
            if (statusIdx == 4 && o.state != State.VOID) {
                return false;
            }
            LocalDate d = o.createdAt.toLocalDate();
            LocalDate today = LocalDate.now();
            if (periodIdx == 0 && !d.equals(today)) {
                return false;
            }
            if (periodIdx == 1 && !(d.getYear() == today.getYear() && d.getMonth() == today.getMonth())) {
                return false;
            }
            String q = search.getText().trim().toLowerCase();
            if (!q.isEmpty()) {
                String hay = (o.orderNo() + " " + o.customerName + " " + o.contact).toLowerCase();
                return hay.contains(q);
            }
            return true;
        }

        @Override
        public void refresh() {
            List<Order> list = new ArrayList<>();
            StringBuilder sig = new StringBuilder();
            for (Order o : shop.newestFirst()) {
                if (matches(o)) {
                    list.add(o);
                    sig.append(o.id).append(o.state).append(o.paid).append(';');
                }
            }
            if (sig.toString().equals(lastSig)) {
                return;
            }
            lastSig = sig.toString();
            Order sel = selected();
            model.setRowCount(0);
            shown.clear();
            shown.addAll(list);
            for (Order o : list) {
                model.addRow(new Object[]{o.orderNo(), o.customerName, o.createdAt.format(DATE_FMT),
                        peso(o.total), o.balanceText(), o.state.display});
            }
            if (sel != null) {
                int idx = shown.indexOf(sel);
                if (idx >= 0) {
                    table.setRowSelectionInterval(idx, idx);
                }
            }
            count.setText(list.size() + (list.size() == 1 ? " order" : " orders"));
        }

        private Order selected() {
            int r = table.getSelectedRow();
            return r >= 0 && r < shown.size() ? shown.get(r) : null;
        }

        private Order needSelection() {
            Order o = selected();
            if (o == null) {
                warn(this, "Select an order from the list first.");
            }
            return o;
        }

        private void collectPayment() {
            Order o = needSelection();
            if (o == null) {
                return;
            }
            if (o.state == State.VOID) {
                warn(this, "This order was voided.");
                return;
            }
            if (o.paid) {
                info(this, o.orderNo() + " is already paid.");
                return;
            }
            new PaymentDialog(SwingUtilities.getWindowAncestor(this), shop, o, "Collect payment", false).setVisible(true);
            refreshNow();
        }

        private void markDelivered() {
            Order o = needSelection();
            if (o == null) {
                return;
            }
            if (o.state != State.READY) {
                warn(this, "Only orders marked Ready can be delivered.\nThis order is: " + o.state.display + ".");
                return;
            }
            if (!o.paid) {
                new PaymentDialog(SwingUtilities.getWindowAncestor(this), shop, o, "Final payment", false).setVisible(true);
                if (!o.paid) {
                    warn(this, "Delivery cancelled: payment was not completed.");
                    refreshNow();
                    return;
                }
            }
            shop.deliver(o);
            info(this, o.orderNo() + " delivered to " + o.customerName + ". Thank you!");
            refreshNow();
        }

        private void showReceipt() {
            Order o = selected();
            if (o != null) {
                new ReceiptDialog(SwingUtilities.getWindowAncestor(this), o).setVisible(true);
            }
        }

        private void voidSelected() {
            Order o = needSelection();
            if (o == null) {
                return;
            }
            if (o.state == State.PICKED_UP || o.state == State.VOID) {
                warn(this, "A delivered or already-voided order cannot be voided.");
                return;
            }
            int ok = JOptionPane.showConfirmDialog(this, "Void " + o.orderNo() + " for " + o.customerName + "?"
                            + (o.paid ? "\nIt was already paid, so remember to refund the customer." : ""),
                    "Void order", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
            if (ok == JOptionPane.YES_OPTION) {
                shop.voidOrder(o);
                refreshNow();
            }
        }

        private void exportCsv() {
            JFileChooser fc = new JFileChooser();
            fc.setSelectedFile(new File("aquacare_orders.csv"));
            if (fc.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) {
                return;
            }
            try (PrintWriter out = new PrintWriter(new FileWriter(fc.getSelectedFile()))) {
                out.println("order_no,customer,contact,service,date,total,payment,status");
                for (Order o : shown) {
                    out.println(csv(o.orderNo()) + "," + csv(o.customerName) + "," + csv(o.contact) + ","
                            + csv(o.service.label) + "," + csv(o.createdAt.format(DATE_FMT)) + "," + o.total + ","
                            + csv(o.paid ? o.payMethod.label : "Unpaid") + "," + csv(o.state.display));
                }
                info(this, "Saved " + shown.size() + " orders to\n" + fc.getSelectedFile().getPath());
            } catch (IOException e) {
                warn(this, "Could not save the file: " + e.getMessage());
            }
        }

        private String csv(String s) {
            return "\"" + s.replace("\"", "\"\"") + "\"";
        }

        private void printTable() {
            try {
                table.print(JTable.PrintMode.FIT_WIDTH, new java.text.MessageFormat(BUSINESS + " - Orders"),
                        new java.text.MessageFormat("Page {0}"));
            } catch (Exception e) {
                warn(this, "Could not print: " + e.getMessage());
            }
        }
    }

    // ======================================================================
    //  MACHINES
    // ======================================================================
    static class MachineCard extends Card {
        private final Machine machine;
        private final JLabel info = label(" ", Font.PLAIN, 13, TEXT);
        private final JLabel time = label(" ", Font.PLAIN, 12, MUTED);
        private final Bar bar;

        MachineCard(Machine m) {
            this.machine = m;
            Color c = m.stage == Stage.WASH ? PRIMARY : m.stage == Stage.DRY ? ORANGE : TEAL;
            bar = new Bar(c);
            setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
            setBorder(BorderFactory.createEmptyBorder(12, 14, 12, 14));
            JLabel name = label(m.name, Font.BOLD, 14, c);
            name.setAlignmentX(Component.LEFT_ALIGNMENT);
            info.setAlignmentX(Component.LEFT_ALIGNMENT);
            time.setAlignmentX(Component.LEFT_ALIGNMENT);
            stretch(name);
            stretch(info);
            stretch(time);
            add(name);
            add(Box.createVerticalStrut(4));
            add(info);
            add(Box.createVerticalStrut(8));
            add(bar);
            add(Box.createVerticalStrut(4));
            add(time);
        }

        void refresh() {
            if (machine.isFree()) {
                info.setText(machine.lastDone == null ? "Idle - available" : "Idle - last: " + machine.lastDone);
                info.setForeground(MUTED);
                bar.set(0);
                time.setText("free");
            } else {
                Order o = machine.order;
                info.setText("#" + o.id + "  " + o.customerName);
                info.setForeground(TEXT);
                bar.set(1.0 - machine.remaining / machine.totalMinutes);
                time.setText((int) Math.ceil(machine.remaining) + " min left");
            }
        }
    }

    static class MachinesPage extends JPanel implements Page {
        private final Shop shop;
        private final List<MachineCard> cards = new ArrayList<>();
        private final DefaultTableModel model = readOnlyModel("Order", "Customer", "Current step", "Status", "Time / position");
        private final JTable table = new JTable(model);
        private final JTextArea logArea = new JTextArea();
        private int lastLog = -1;
        private final JLabel queueInfo = label(" ", Font.BOLD, 13, PRIMARY_DARK);

        MachinesPage(Shop shop) {
            this.shop = shop;
            setLayout(new BorderLayout(0, 14));
            setBackground(BG);
            setBorder(BorderFactory.createEmptyBorder(22, 28, 22, 28));

            JPanel controls = clear(new FlowLayout(FlowLayout.LEFT, 10, 0));
            controls.add(label("Simulation speed", Font.PLAIN, 13, MUTED));
            String[] speeds = {"1 min / sec", "5 min / sec", "15 min / sec", "60 min / sec"};
            JComboBox<String> speed = combo(speeds);
            speed.setPreferredSize(new Dimension(150, 34));
            speed.setSelectedIndex(shop.speedIdx);
            speed.addActionListener(e -> shop.speedIdx = speed.getSelectedIndex());
            Btn pause = new Btn(shop.paused ? "Resume" : "Pause", Btn.GHOST);
            pause.addActionListener(e -> {
                shop.paused = !shop.paused;
                pause.setText(shop.paused ? "Resume" : "Pause");
            });
            controls.add(speed);
            controls.add(pause);
            controls.add(Box.createHorizontalStrut(18));
            queueInfo.setPreferredSize(new Dimension(440, 22));
            controls.add(queueInfo);

            JPanel grid = clear(new GridLayout(2, 4, 12, 12));
            for (Machine m : shop.machines) {
                MachineCard c = new MachineCard(m);
                cards.add(c);
                grid.add(c);
            }
            JPanel top = clear(new BorderLayout(0, 12));
            top.add(controls, BorderLayout.NORTH);
            top.add(grid, BorderLayout.CENTER);
            add(top, BorderLayout.NORTH);

            styleTable(table);
            table.setRowHeight(34);
            Card tableCard = new Card();
            tableCard.setLayout(new BorderLayout(0, 6));
            tableCard.setBorder(BorderFactory.createEmptyBorder(12, 8, 6, 8));
            JLabel tableTitle = label("Orders in the shop (waiting, in machines, or ready)  -  first-come-first-served, no priority",
                    Font.BOLD, 13, TEXT);
            tableTitle.setBorder(BorderFactory.createEmptyBorder(0, 10, 0, 0));
            tableCard.add(tableTitle, BorderLayout.NORTH);
            tableCard.add(tableScroll(table), BorderLayout.CENTER);
            add(tableCard, BorderLayout.CENTER);

            logArea.setEditable(false);
            logArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
            logArea.setForeground(TEXT);
            JScrollPane ls = new JScrollPane(logArea);
            ls.setBorder(BorderFactory.createEmptyBorder());
            Card logCard = new Card();
            logCard.setLayout(new BorderLayout(0, 6));
            logCard.setBorder(BorderFactory.createEmptyBorder(10, 14, 10, 14));
            logCard.add(label("Activity log and notifications", Font.BOLD, 13, TEXT), BorderLayout.NORTH);
            logCard.add(ls, BorderLayout.CENTER);
            logCard.setPreferredSize(new Dimension(100, 150));
            add(logCard, BorderLayout.SOUTH);
        }

        @Override
        public void refresh() {
            for (MachineCard c : cards) {
                c.refresh();
            }
            int readyCount = 0;
            for (Order o : shop.orders) {
                if (o.state == State.READY) {
                    readyCount++;
                }
            }
            queueInfo.setText("Waiting:  Washing " + shop.queues.get(Stage.WASH).size()
                    + "  |  Drying " + shop.queues.get(Stage.DRY).size()
                    + "  |  Ironing " + shop.queues.get(Stage.IRON).size()
                    + "  |  Ready " + readyCount);
            model.setRowCount(0);
            for (Order o : shop.orders) {
                if (o.state != State.QUEUED && o.state != State.RUNNING) {
                    continue;
                }
                String step = o.currentStage().label + " (" + (o.stageIndex + 1) + " of " + o.service.stages.length + ")";
                String status;
                String detail;
                if (o.state == State.RUNNING) {
                    status = "Running on " + o.machineName;
                    detail = (int) Math.ceil(shop.minutesLeft(o)) + " min left";
                } else {
                    status = "Waiting for " + o.currentStage().machineName;
                    detail = "Queue #" + shop.queuePosition(o);
                }
                model.addRow(new Object[]{o.orderNo(), o.customerName, step, status, detail});
            }
            for (Order o : shop.orders) {
                if (o.state == State.READY) {
                    model.addRow(new Object[]{o.orderNo(), o.customerName,
                            "All steps done", "Ready for pick-up",
                            o.paid ? "Paid - deliver in Orders" : "Unpaid - pay in Orders"});
                }
            }
            if (shop.logCount != lastLog) {
                lastLog = shop.logCount;
                StringBuilder sb = new StringBuilder();
                for (String s : shop.logLines) {
                    sb.append(s).append('\n');
                }
                logArea.setText(sb.toString());
                logArea.setCaretPosition(logArea.getDocument().getLength());
            }
        }
    }

    // ======================================================================
    //  CUSTOMERS
    // ======================================================================
    static class CustomersPage extends JPanel implements Page {
        private final Shop shop;
        private final SearchField search = new SearchField("Search customer / contact", 26);
        private final DefaultTableModel model = readOnlyModel("Customer", "Contact", "Orders", "Total spent", "Last order");
        private final JTable table = new JTable(model);

        CustomersPage(Shop shop) {
            this.shop = shop;
            setLayout(new BorderLayout(0, 14));
            setBackground(BG);
            setBorder(BorderFactory.createEmptyBorder(22, 28, 22, 28));
            JPanel top = clear(new FlowLayout(FlowLayout.LEFT, 0, 0));
            top.add(search);
            add(top, BorderLayout.NORTH);
            styleTable(table, 2, 3);
            Card card = new Card();
            card.setLayout(new BorderLayout());
            card.setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));
            card.add(tableScroll(table), BorderLayout.CENTER);
            add(card, BorderLayout.CENTER);
            search.getDocument().addDocumentListener(new DocumentListener() {
                public void insertUpdate(DocumentEvent e) {
                    refresh();
                }

                public void removeUpdate(DocumentEvent e) {
                    refresh();
                }

                public void changedUpdate(DocumentEvent e) {
                    refresh();
                }
            });
        }

        @Override
        public void refresh() {
            Map<String, Object[]> map = new LinkedHashMap<>();
            for (Order o : shop.newestFirst()) {
                if (o.state == State.VOID) {
                    continue;
                }
                String key = o.customerName.toLowerCase() + "|" + o.contact;
                Object[] row = map.get(key);
                if (row == null) {
                    row = new Object[]{o.customerName, o.contact, 0, 0.0, o.createdAt.format(DATE_FMT)};
                    map.put(key, row);
                }
                row[2] = (Integer) row[2] + 1;
                row[3] = (Double) row[3] + o.total;
            }
            String q = search.getText().trim().toLowerCase();
            model.setRowCount(0);
            for (Object[] r : map.values()) {
                if (!q.isEmpty() && !(r[0] + " " + r[1]).toLowerCase().contains(q)) {
                    continue;
                }
                model.addRow(new Object[]{r[0], r[1], r[2], peso((Double) r[3]), r[4]});
            }
        }
    }

    // ======================================================================
    //  REPORTS (admin only)
    // ======================================================================
    static class ReportsPage extends JPanel implements Page {
        private final Shop shop;
        private final JLabel vOrders = new JLabel("0");
        private final JLabel vDelivered = new JLabel("0");
        private final JLabel vCollected = new JLabel("0");
        private final JLabel vOwed = new JLabel("0");
        private final DefaultTableModel model = readOnlyModel("Service", "Orders", "Sales");
        private final DefaultTableModel payModel = readOnlyModel("Payment method", "Amount collected");

        ReportsPage(Shop shop) {
            this.shop = shop;
            setLayout(new BorderLayout(0, 16));
            setBackground(BG);
            setBorder(BorderFactory.createEmptyBorder(22, 28, 22, 28));
            JPanel stats = clear(new GridLayout(1, 4, 16, 0));
            stats.add(statCard("Total orders", vOrders, TEXT));
            stats.add(statCard("Delivered", vDelivered, PRIMARY));
            stats.add(statCard("Collected", vCollected, GREEN));
            stats.add(statCard("Still to collect", vOwed, RED));
            add(stats, BorderLayout.NORTH);

            JTable t1 = new JTable(model);
            styleTable(t1, 1, 2);
            JTable t2 = new JTable(payModel);
            styleTable(t2, 1);
            Card c1 = new Card();
            c1.setLayout(new BorderLayout(0, 8));
            c1.add(label("Sales by service", Font.BOLD, 15, TEXT), BorderLayout.NORTH);
            c1.add(tableScroll(t1), BorderLayout.CENTER);
            Card c2 = new Card();
            c2.setLayout(new BorderLayout(0, 8));
            c2.add(label("Collected by payment method", Font.BOLD, 15, TEXT), BorderLayout.NORTH);
            c2.add(tableScroll(t2), BorderLayout.CENTER);
            JPanel center = clear(new GridLayout(1, 2, 16, 0));
            center.add(c1);
            center.add(c2);
            add(center, BorderLayout.CENTER);

            Btn reset = new Btn("Reset all data", Btn.DANGER);
            reset.addActionListener(e -> resetAll());
            JPanel foot = clear(new FlowLayout(FlowLayout.LEFT, 12, 0));
            foot.add(reset);
            foot.add(label(START_FRESH ? "The program also starts clean every time it opens."
                    : "Data is kept between runs (START_FRESH is off).", Font.PLAIN, 12, MUTED));
            add(foot, BorderLayout.SOUTH);
        }

        private void resetAll() {
            int ok = JOptionPane.showConfirmDialog(this,
                    "Delete ALL orders and reports and start again from order 1?\n"
                            + "This cannot be undone. (Tip: use Export CSV on the Orders page first.)",
                    "Reset all data", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
            if (ok == JOptionPane.YES_OPTION) {
                shop.reset("All data reset by admin");
                refresh();
                info(this, "All data cleared. The next order will be number 1.");
            }
        }

        @Override
        public void refresh() {
            int total = 0;
            int delivered = 0;
            double collected = 0;
            double owed = 0;
            Map<ServiceType, double[]> bySvc = new EnumMap<>(ServiceType.class);
            Map<PayMethod, Double> byPay = new EnumMap<>(PayMethod.class);
            for (Order o : shop.orders) {
                if (o.state == State.VOID) {
                    continue;
                }
                total++;
                if (o.state == State.PICKED_UP) {
                    delivered++;
                }
                double[] s = bySvc.get(o.service);
                if (s == null) {
                    s = new double[2];
                    bySvc.put(o.service, s);
                }
                s[0]++;
                s[1] += o.total;
                if (o.paid) {
                    collected += o.total;
                    Double cur = byPay.get(o.payMethod);
                    byPay.put(o.payMethod, (cur == null ? 0 : cur) + o.total);
                } else {
                    owed += o.total;
                }
            }
            vOrders.setText(String.valueOf(total));
            vDelivered.setText(String.valueOf(delivered));
            vCollected.setText(peso(collected));
            vOwed.setText(peso(owed));
            model.setRowCount(0);
            for (ServiceType t : ServiceType.values()) {
                double[] s = bySvc.get(t);
                model.addRow(new Object[]{t.label, s == null ? 0 : (int) s[0], peso(s == null ? 0 : s[1])});
            }
            payModel.setRowCount(0);
            for (PayMethod m : PayMethod.values()) {
                Double v = byPay.get(m);
                payModel.addRow(new Object[]{m.label, peso(v == null ? 0 : v)});
            }
        }
    }

    // ======================================================================
    //  SHELL: sidebar + top bar + pages
    // ======================================================================
    static class NavItem extends JButton {
        private boolean active;

        NavItem(String text) {
            super(text);
            setHorizontalAlignment(SwingConstants.LEFT);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setOpaque(false);
            setRolloverEnabled(true);
            setFont(font(Font.PLAIN, 14));
            setForeground(TEXT);
            setBorder(BorderFactory.createEmptyBorder(11, 20, 11, 12));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setAlignmentX(Component.LEFT_ALIGNMENT);
            setMaximumSize(new Dimension(Integer.MAX_VALUE, 44));
        }

        void setActive(boolean a) {
            active = a;
            setForeground(a ? PRIMARY : TEXT);
            setFont(font(a ? Font.BOLD : Font.PLAIN, 14));
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            antialias(g2);
            if (active) {
                g2.setColor(PRIMARY_LIGHT);
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), 12, 12);
                g2.setColor(ACCENT);
                g2.fillRoundRect(0, 8, 4, getHeight() - 16, 4, 4);
            } else if (getModel().isRollover()) {
                g2.setColor(new Color(0xF3F4F6));
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), 12, 12);
            }
            g2.dispose();
            super.paintComponent(g);
        }
    }

    static class Avatar extends JComponent {
        private final String letter;

        Avatar(String name) {
            letter = name.isEmpty() ? "?" : name.substring(0, 1).toUpperCase();
            setPreferredSize(new Dimension(38, 38));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            antialias(g2);
            g2.setColor(PRIMARY);
            g2.fillOval(0, 0, getWidth() - 1, getHeight() - 1);
            g2.setColor(Color.WHITE);
            g2.setFont(font(Font.BOLD, 16));
            int w = g2.getFontMetrics().stringWidth(letter);
            g2.drawString(letter, (getWidth() - w) / 2,
                    (getHeight() + g2.getFontMetrics().getAscent() - g2.getFontMetrics().getDescent()) / 2);
            g2.dispose();
        }
    }

    static class Shell extends JPanel {
        final Shop shop;
        final User user;
        private final CardLayout cl = new CardLayout();
        private final JPanel pages = new JPanel(cl);
        private final Map<String, JPanel> pageMap = new LinkedHashMap<>();
        private final Map<String, NavItem> navs = new LinkedHashMap<>();
        private final JLabel title = label(" ", Font.BOLD, 21, TEXT);
        private final JLabel clock = label(" ", Font.PLAIN, 13, MUTED);
        private final Btn newOrderBtn = new Btn("+  New Order", Btn.PRIMARY_K);
        private String current = "";

        Shell(Shop shop, User user, Runnable onLogout) {
            this.shop = shop;
            this.user = user;
            setLayout(new BorderLayout());
            setBackground(BG);

            pageMap.put("Dashboard", new DashboardPage(shop));
            pageMap.put("New Order", new NewOrderPage(shop, this));
            pageMap.put("Orders", new OrdersPage(shop, this, user));
            pageMap.put("Machines", new MachinesPage(shop));
            pageMap.put("Customers", new CustomersPage(shop));
            if (user.isAdmin()) {
                pageMap.put("Reports", new ReportsPage(shop));
            }
            for (Map.Entry<String, JPanel> e : pageMap.entrySet()) {
                pages.add(e.getValue(), e.getKey());
            }
            pages.setOpaque(false);

            add(buildSidebar(onLogout), BorderLayout.WEST);
            JPanel right = new JPanel(new BorderLayout());
            right.setOpaque(false);
            right.add(buildTopBar(), BorderLayout.NORTH);
            right.add(pages, BorderLayout.CENTER);
            add(right, BorderLayout.CENTER);
            show("Dashboard");
        }

        private JPanel buildSidebar(Runnable onLogout) {
            JPanel side = new JPanel(new BorderLayout());
            side.setBackground(Color.WHITE);
            side.setPreferredSize(new Dimension(272, 100));
            side.setBorder(BorderFactory.createMatteBorder(0, 0, 0, 1, BORDER));

            JPanel brand = clear(new BorderLayout(10, 0));
            brand.setBorder(BorderFactory.createEmptyBorder(18, 16, 14, 12));
            brand.add(logoLabel(52), BorderLayout.WEST);
            JPanel names = clear(new GridLayout(2, 1));
            names.add(label(BUSINESS, Font.BOLD, 17, PRIMARY_DARK));
            names.add(label(TAGLINE, Font.PLAIN, 11, MUTED));
            brand.add(names, BorderLayout.CENTER);

            JPanel nav = clear(null);
            nav.setLayout(new BoxLayout(nav, BoxLayout.Y_AXIS));
            nav.setBorder(BorderFactory.createEmptyBorder(8, 12, 8, 12));
            for (String key : pageMap.keySet()) {
                NavItem item = new NavItem(key);
                item.addActionListener(e -> show(key));
                navs.put(key, item);
                nav.add(item);
                nav.add(Box.createVerticalStrut(4));
            }

            JPanel foot = clear(new BorderLayout(0, 10));
            foot.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createMatteBorder(1, 0, 0, 0, BORDER),
                    BorderFactory.createEmptyBorder(14, 16, 14, 16)));
            JPanel whoRow = clear(new BorderLayout(10, 0));
            whoRow.add(new Avatar(user.display), BorderLayout.WEST);
            JPanel who = clear(new GridLayout(2, 1));
            who.add(label(user.display, Font.BOLD, 13, TEXT));
            who.add(label(user.role, Font.PLAIN, 12, MUTED));
            whoRow.add(who, BorderLayout.CENTER);
            Btn out = new Btn("Log out", Btn.GHOST);
            out.setBorder(BorderFactory.createEmptyBorder(7, 10, 7, 10));
            out.addActionListener(e -> onLogout.run());
            foot.add(whoRow, BorderLayout.NORTH);
            foot.add(out, BorderLayout.SOUTH);

            side.add(brand, BorderLayout.NORTH);
            side.add(nav, BorderLayout.CENTER);
            side.add(foot, BorderLayout.SOUTH);
            return side;
        }

        private JPanel buildTopBar() {
            JPanel bar = new JPanel(new BorderLayout());
            bar.setBackground(Color.WHITE);
            bar.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createMatteBorder(0, 0, 1, 0, BORDER),
                    BorderFactory.createEmptyBorder(14, 28, 14, 28)));
            bar.add(title, BorderLayout.WEST);
            JPanel r = clear(new FlowLayout(FlowLayout.RIGHT, 16, 0));
            r.add(clock);
            newOrderBtn.addActionListener(e -> show("New Order"));
            r.add(newOrderBtn);
            bar.add(r, BorderLayout.EAST);
            return bar;
        }

        void show(String name) {
            if (!pageMap.containsKey(name)) {
                return;
            }
            current = name;
            title.setText(name);
            for (Map.Entry<String, NavItem> e : navs.entrySet()) {
                e.getValue().setActive(e.getKey().equals(name));
            }
            newOrderBtn.setVisible(!"New Order".equals(name));
            ((Page) pageMap.get(name)).refresh();
            clock.setText("Simulation clock:  " + shop.clockText());
            cl.show(pages, name);
        }

        /** Called every second. */
        void refreshLive() {
            clock.setText("Simulation clock:  " + shop.clockText());
            JPanel p = pageMap.get(current);
            if (p != null) {
                ((Page) p).refresh();
            }
        }
    }

    // ======================================================================
    //  LOGIN
    // ======================================================================
    static class LoginPanel extends JPanel {
        private final JTextField userField = field(20);
        private final JPasswordField passField = new JPasswordField(20);
        private final JLabel error = label(" ", Font.PLAIN, 13, RED);
        private final Btn signIn = new Btn("Sign in", Btn.PRIMARY_K);
        private final Consumer<User> onLogin;
        private int failures = 0;

        LoginPanel(Consumer<User> onLogin) {
            this.onLogin = onLogin;
            setLayout(new GridBagLayout());
            setBackground(BG);
            styleField(passField);

            Card card = new Card();
            card.setLayout(new BorderLayout(0, 14));
            card.setBorder(BorderFactory.createEmptyBorder(26, 34, 26, 34));

            JPanel head = clear(null);
            head.setLayout(new BoxLayout(head, BoxLayout.Y_AXIS));
            JLabel logo = logoLabel(150);
            logo.setAlignmentX(Component.CENTER_ALIGNMENT);
            JLabel t = label(BUSINESS, Font.BOLD, 28, PRIMARY_DARK);
            t.setAlignmentX(Component.CENTER_ALIGNMENT);
            JLabel t2 = label(TAGLINE, Font.BOLD, 15, PRIMARY);
            t2.setAlignmentX(Component.CENTER_ALIGNMENT);
            JLabel s = label("Sign in to continue", Font.PLAIN, 13, MUTED);
            s.setAlignmentX(Component.CENTER_ALIGNMENT);
            head.add(logo);
            head.add(Box.createVerticalStrut(6));
            head.add(t);
            head.add(t2);
            head.add(Box.createVerticalStrut(4));
            head.add(s);

            JPanel form = clear(new GridBagLayout());
            GridBagConstraints g = new GridBagConstraints();
            g.fill = GridBagConstraints.HORIZONTAL;
            g.weightx = 1;
            g.gridx = 0;
            g.insets = new Insets(3, 0, 3, 0);
            g.gridy = 0;
            form.add(label("Username", Font.BOLD, 12, MUTED), g);
            g.gridy = 1;
            form.add(userField, g);
            g.gridy = 2;
            g.insets = new Insets(10, 0, 3, 0);
            form.add(label("Password", Font.BOLD, 12, MUTED), g);
            g.gridy = 3;
            g.insets = new Insets(3, 0, 3, 0);
            form.add(passField, g);
            g.gridy = 4;
            form.add(error, g);
            g.gridy = 5;
            form.add(signIn, g);
            g.gridy = 6;
            g.insets = new Insets(10, 0, 0, 0);
            JLabel hint = label("Demo logins:  admin / admin123   or   staff / staff123", Font.PLAIN, 11, MUTED);
            hint.setHorizontalAlignment(SwingConstants.CENTER);
            form.add(hint, g);

            card.add(head, BorderLayout.NORTH);
            card.add(form, BorderLayout.CENTER);
            card.setPreferredSize(new Dimension(420, 560));
            add(card);

            signIn.addActionListener(e -> attempt());
            userField.addActionListener(e -> passField.requestFocusInWindow());
            passField.addActionListener(e -> attempt());
        }

        void reset() {
            userField.setText("");
            passField.setText("");
            error.setText(" ");
            userField.requestFocusInWindow();
        }

        private void attempt() {
            if (!signIn.isEnabled()) {
                return;   // locked out: ignore the Enter key too
            }
            String u = userField.getText().trim();
            String p = new String(passField.getPassword());
            for (User user : USERS) {
                if (user.username.equalsIgnoreCase(u) && user.password.equals(p)) {
                    failures = 0;
                    onLogin.accept(user);
                    return;
                }
            }
            failures++;
            passField.setText("");
            if (failures >= 3) {
                error.setText("Too many attempts. Please wait 5 seconds.");
                signIn.setEnabled(false);
                javax.swing.Timer t = new javax.swing.Timer(5000, e -> {
                    signIn.setEnabled(true);
                    failures = 0;
                    error.setText(" ");
                });
                t.setRepeats(false);
                t.start();
            } else {
                error.setText("Wrong username or password.");
            }
        }
    }

    // ======================================================================
    //  MAIN WINDOW
    // ======================================================================
    static class AppFrame extends JFrame {
        final Shop shop = new Shop();
        private final CardLayout cards = new CardLayout();
        private final JPanel root = new JPanel(cards);
        private final LoginPanel login;
        private Shell shell;

        AppFrame() {
            setTitle(BUSINESS + " " + TAGLINE);
            setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            if (LOGO != null) {
                setIconImage(LOGO);
            }
            setSize(1240, 780);
            setMinimumSize(new Dimension(1020, 660));
            setLocationRelativeTo(null);
            if (START_FRESH) {
                shop.persist = false;
                shop.reset("Clean start - no old data");
            } else {
                shop.load();
            }

            addWindowListener(new java.awt.event.WindowAdapter() {
                @Override
                public void windowClosing(java.awt.event.WindowEvent e) {
                    shop.save();
                }
            });

            login = new LoginPanel(this::loginOk);
            root.add(login, "login");
            add(root);
            cards.show(root, "login");

            javax.swing.Timer timer = new javax.swing.Timer(1000, e -> {
                boolean dialogOpen = false;
                for (Window w : getOwnedWindows()) {
                    if (w.isVisible()) {
                        dialogOpen = true;
                    }
                }
                if (!shop.paused && !dialogOpen) {
                    shop.tick(Shop.SPEEDS[shop.speedIdx]);
                }
                if (shell != null) {
                    shell.refreshLive();
                }
            });
            timer.start();
        }

        void loginOk(User u) {
            shell = new Shell(shop, u, this::logout);
            root.add(shell, "shell");
            cards.show(root, "shell");
        }

        void logout() {
            if (shell != null) {
                root.remove(shell);
                shell = null;
            }
            login.reset();
            cards.show(root, "login");
        }
    }

    // ======================================================================
    //  ENTRY POINT
    // ======================================================================
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            loadLogo();
            new AppFrame().setVisible(true);
        });
    }
}
