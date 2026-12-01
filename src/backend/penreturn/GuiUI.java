package penreturn;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Staff window for PenReturn (Swing). Minimal layout: sign-in card, then a
 * sidebar with only the pages your role needs and one page at a time.
 *
 * Every business rule still lives in PenReturnApp (logic/UI separation): this
 * class only collects input and shows results. It also starts the patient
 * check-in web app (PatientServer) so check-ins appear on the dashboard.
 */
public class GuiUI {
    private final PenReturnApp app = new PenReturnApp();
    private final JFrame frame = new JFrame("PenReturn");
    private final JPanel root = new JPanel(new CardLayout());
    private final JPanel content = new JPanel(new BorderLayout());
    private final JPanel nav = Ui.stack(4);
    private Staff staff;
    private String currentPage;
    private PatientServer server;
    private String serverStatus = "Patient app is off";
    private Timer refreshTimer;
    private int lastWaitingCount = -1;

    private static final String[] REASONS = {"SIDE_EFFECTS", "DOSE_CHANGE", "EXPIRED", "NO_LONGER_NEEDED", "OTHER"};
    private static final String[] REASON_LABELS = {"Side effects", "Dose changed", "Expired", "No longer needed", "Other"};
    private static final String[] CONDITIONS = {"EMPTY", "PARTIAL", "UNOPENED"};
    private static final String[] CONDITION_LABELS = {"Empty", "Partly used", "Unopened"};
    private static final String[] EXPIRIES = {"UNEXPIRED", "EXPIRED", "UNKNOWN"};
    private static final String[] EXPIRY_LABELS = {"Not expired", "Expired", "Not sure"};

    public GuiUI() {
        Ui.install();
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        Rectangle screen = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        frame.setSize(Math.min(1280, screen.width), Math.min(800, screen.height)); // room for all check-in columns
        frame.setMinimumSize(new Dimension(960, 620));
        frame.setLocationRelativeTo(null);
        root.setBackground(Ui.BG);
        frame.setContentPane(root);
    }

    public void start() {
        startPatientServer();
        SwingUtilities.invokeLater(() -> {
            root.add(buildLogin(), "login");
            frame.setVisible(true);
        });
    }

    private void startPatientServer() {
        if ("false".equalsIgnoreCase(app.getFileManager().getConfig("PWA_ENABLED", "true"))) return;
        int port = 8080;
        try { port = Integer.parseInt(app.getFileManager().getConfig("PWA_PORT", "8080")); } catch (NumberFormatException ignored) { }
        try {
            server = new PatientServer(app.getFileManager(), port);
            server.start();
            serverStatus = server.getLanAddress();
        } catch (Exception e) {
            server = null;
            serverStatus = "Patient app is off: port " + port + " is in use";
        }
    }

    // =====================================================================
    // SIGN IN
    // =====================================================================

    private JPanel buildLogin() {
        JPanel outer = new JPanel(new GridBagLayout());
        outer.setBackground(Ui.BG);

        JPanel card = Ui.card(new BorderLayout());
        card.setBorder(new EmptyBorder(32, 36, 32, 36));
        JPanel s = Ui.stack(14);
        Ui.add(s, Ui.title("PenReturn"));
        Ui.add(s, Ui.muted("Staff sign in"));
        final JTextField id = Ui.field(18);
        final JPasswordField pin = Ui.password(18);
        Ui.add(s, Ui.labelled("Staff ID", id));
        Ui.add(s, Ui.labelled("PIN", pin));
        final JLabel error = new JLabel(" ");
        error.setForeground(Ui.DANGER);
        error.setFont(Ui.font(13));
        Ui.add(s, error);
        JButton go = Ui.primary("Sign in");
        go.setMaximumSize(new Dimension(Integer.MAX_VALUE, 42));
        Ui.add(s, go);
        card.add(s);

        Runnable submit = () -> {
            Staff st = app.authenticate(id.getText().trim(), new String(pin.getPassword()));
            if (st == null) {
                error.setText("Staff ID or PIN is wrong. Try again.");
                pin.setText("");
                pin.requestFocusInWindow();
                return;
            }
            staff = st;
            id.setText("");
            pin.setText("");
            error.setText(" ");
            openWorkspace();
        };
        go.addActionListener(e -> submit.run());
        id.addActionListener(e -> pin.requestFocusInWindow());
        pin.addActionListener(e -> submit.run());

        JPanel col = Ui.stack(18);
        card.setPreferredSize(new Dimension(380, card.getPreferredSize().height));
        Ui.add(col, card);
        JLabel foot = Ui.muted(server != null ? "Patient check-in app: " + serverStatus : serverStatus);
        Ui.add(col, foot);
        outer.add(col);
        SwingUtilities.invokeLater(id::requestFocusInWindow);
        return outer;
    }

    // =====================================================================
    // WORKSPACE (sidebar + page)
    // =====================================================================

    private boolean isPharmacist() { return staff instanceof Pharmacist; }
    private boolean isManager() { return staff instanceof PharmacyManager; }
    private boolean isAdmin() { return staff instanceof Administrator; }

    private void openWorkspace() {
        JPanel ws = new JPanel(new BorderLayout());
        ws.setBackground(Ui.BG);

        JPanel side = new JPanel(new BorderLayout());
        side.setBackground(Ui.BAND);
        side.setBorder(new EmptyBorder(22, 14, 18, 14));
        side.setPreferredSize(new Dimension(212, 0));

        JPanel top = Ui.stack(4);
        JLabel brand = Ui.title("PenReturn");
        brand.setFont(Ui.bold(18));
        brand.setForeground(Color.WHITE);
        Ui.add(top, brand);
        JLabel who = Ui.muted(staff.getName() + " · " + Ui.cap(staff.getRole()));
        who.setForeground(Ui.ON_BAND_MUTED);
        Ui.add(top, who);
        top.setBorder(new EmptyBorder(0, 10, 22, 0));
        side.add(top, BorderLayout.NORTH);
        side.add(nav, BorderLayout.CENTER);

        JPanel bottom = Ui.stack(12);
        JLabel srv = Ui.muted("<html><div style='width:180px'>" + (server != null
                ? "Patients check in at<br><b style='color:#FFFFFF'>" + serverStatus + "</b>" : Ui.esc(serverStatus)) + "</div></html>");
        srv.setForeground(Ui.ON_BAND_MUTED);
        Ui.add(bottom, srv);
        JButton out = Ui.onBand("Sign out");
        out.addActionListener(e -> signOut());
        Ui.add(bottom, out);
        bottom.setBorder(new EmptyBorder(0, 10, 0, 0));
        side.add(bottom, BorderLayout.SOUTH);

        content.setBackground(Ui.BG);
        ws.add(side, BorderLayout.WEST);
        ws.add(content, BorderLayout.CENTER);
        root.add(ws, "app");
        ((CardLayout) root.getLayout()).show(root, "app");

        if (isAdmin()) show("overview");
        else if (isManager()) show("containers");
        else show("checkins");

        refreshTimer = new Timer(5000, e -> pollCheckIns());
        refreshTimer.start();
    }

    private void signOut() {
        if (refreshTimer != null) refreshTimer.stop();
        staff = null;
        currentPage = null;
        lastWaitingCount = -1;
        root.removeAll();
        root.add(buildLogin(), "login");
        root.revalidate();
        root.repaint();
    }

    private String[][] navItems() {
        if (isPharmacist()) return new String[][]{
                {"checkins", "Patient check-ins"}, {"newreturn", "New return"}, {"containers", "Containers"},
                {"returns", "Returns"}, {"counsel", "Counselling"}, {"guide", "Patient guide"}, {"followups", "Follow-up questions"}};
        if (isManager()) return new String[][]{
                {"containers", "Containers"}, {"reports", "Reports"}, {"returns", "Returns"}, {"checkins", "Patient check-ins"}};
        return new String[][]{
                {"overview", "Overview"}, {"checkins", "Patient check-ins"}, {"followups", "Follow-up questions"},
                {"ailog", "AI log"}, {"system", "Data & settings"}};
    }

    private void buildNav() {
        nav.removeAll();
        String[][] items = navItems();
        int waiting = countWaiting();
        for (int i = 0; i < items.length; i++) {
            final String key = items[i][0];
            String label = items[i][1];
            boolean active = key.equals(currentPage);
            JButton b = Ui.navButton(label, active, "checkins".equals(key) && waiting > 0 ? String.valueOf(waiting) : null);
            b.addActionListener(e -> show(key));
            Ui.add(nav, b);
        }
        nav.revalidate();
        nav.repaint();
    }

    private void show(String page) { show(page, null); }

    private void show(String page, PatientCheckIn fromCheckIn) {
        currentPage = page;
        JComponent body;
        switch (page) {
            case "checkins": body = checkInsPage(); break;
            case "newreturn": body = newReturnPage(fromCheckIn); break;
            case "containers": body = containersPage(); break;
            case "returns": body = returnsPage(); break;
            case "counsel": body = counsellingPage(); break;
            case "guide": body = guidePage(); break;
            case "followups": body = followUpsPage(); break;
            case "reports": body = reportsPage(); break;
            case "overview": body = overviewPage(); break;
            case "ailog": body = aiLogPage(); break;
            default: body = systemPage();
        }
        content.removeAll();
        Ui.tamil(body);
        content.add(body, BorderLayout.CENTER);
        content.revalidate();
        content.repaint();
        buildNav();
    }

    /** Page frame: title, optional subtitle and actions, then the body. */
    private JPanel page(String title, String subtitle, JComponent body, JComponent... actions) {
        JPanel titles = Ui.stack(4);
        Ui.add(titles, Ui.title(title));
        if (subtitle != null) Ui.add(titles, Ui.muted(subtitle));
        return page(titles, body, actions);
    }

    /** Page frame with a custom left header (title plus controls). */
    private JPanel page(JComponent titles, JComponent body, JComponent... actions) {
        JPanel p = new JPanel(new BorderLayout(0, 18));
        p.setBackground(Ui.BG);
        p.setBorder(new EmptyBorder(26, 32, 26, 32));
        JPanel head = new JPanel(new BorderLayout());
        head.setOpaque(false);
        head.add(titles, BorderLayout.WEST);
        if (actions.length > 0) {
            JPanel a = Ui.row(8);
            for (int i = 0; i < actions.length; i++) a.add(actions[i]);
            head.add(a, BorderLayout.EAST);
        }
        p.add(head, BorderLayout.NORTH);
        p.add(body, BorderLayout.CENTER);
        return p;
    }

    private void toast(String msg) {
        JOptionPane.showMessageDialog(frame, msg, "PenReturn", JOptionPane.INFORMATION_MESSAGE);
    }

    private void fail(String msg) {
        JOptionPane.showMessageDialog(frame, msg, "PenReturn", JOptionPane.WARNING_MESSAGE);
    }

    // =====================================================================
    // PATIENT CHECK-INS (from the patient web app)
    // =====================================================================

    private PatientCheckIn[] loadCheckIns(int[] n) { return app.getFileManager().loadCheckIns(n); }

    private int countWaiting() {
        int[] n = new int[1];
        PatientCheckIn[] all = loadCheckIns(n);
        int w = 0;
        for (int i = 0; i < n[0]; i++) if (all[i].isWaiting()) w++;
        return w;
    }

    private void pollCheckIns() {
        if (staff == null) return;
        int w = countWaiting();
        if (w != lastWaitingCount) {
            boolean grew = lastWaitingCount >= 0 && w > lastWaitingCount;
            lastWaitingCount = w;
            if ("checkins".equals(currentPage)) show("checkins");
            else buildNav();
            if (grew) Toolkit.getDefaultToolkit().beep();
        }
    }

    private boolean showAllCheckIns = false;
    /** Search text and focus survive the page rebuild that the 5-second poll triggers. */
    private String checkInQuery = "";
    private JTextField checkInSearch;
    /** The patient being looked at: the poll rebuild must not switch the detail card to a newer arrival. */
    private String selectedCheckInId;

    private static final String[] CHECKIN_COLS = {"No.", "Time", "Name", "Reason", "Pens", "Needles off", "Status"};
    /** Wrap width for HTML text in the 330px detail card, in Swing HTML "px" (drawn about 1.3x wider on screen). */
    private static final int DETAIL_TEXT = 200;

    private JComponent checkInsPage() {
        int[] n = new int[1];
        PatientCheckIn[] all = loadCheckIns(n);
        int shown = 0;
        for (int i = 0; i < n[0]; i++) if (showAllCheckIns || all[i].isWaiting()) shown++;
        final PatientCheckIn[] rows = new PatientCheckIn[shown];
        int k = 0;
        for (int i = n[0] - 1; i >= 0; i--) if (showAllCheckIns || all[i].isWaiting()) rows[k++] = all[i];
        lastWaitingCount = countWaiting();

        Object[][] data = new Object[rows.length][];
        for (int i = 0; i < rows.length; i++) {
            PatientCheckIn c = rows[i];
            String t = c.getTimestamp();
            data[i] = new Object[]{c.getCheckInId().substring(c.getCheckInId().length() - 3),
                    checkInTime(t), c.getName(), reasonLabel(c.getReason()), c.getPenCount(),
                    Ui.cap(c.getNeedlesRemoved()), c.getStatus()};
        }
        final JTable table = new JTable(new DefaultTableModel(data, CHECKIN_COLS) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        }) {
            // Too narrow for every column's minimum: scroll sideways instead of clipping Needles off and Status.
            private int need() {
                int need = 0;
                for (int i = 0; i < getColumnCount(); i++) need += getColumnModel().getColumn(i).getMinWidth();
                return need;
            }
            @Override public boolean getScrollableTracksViewportWidth() {
                return getParent() == null || getParent().getWidth() >= need();
            }
            // When scrolling, scroll only by the shortfall (columns at their minimum), not back to the full preferred width.
            @Override public Dimension getPreferredSize() {
                Dimension d = super.getPreferredSize();
                if (getParent() != null && getParent().getWidth() < need()) d.width = need();
                return d;
            }
        };
        Ui.styleTable(table);
        table.setRowHeight(56); // two lines of a wrapped name (the CJK/Tamil fallback font has tall lines)
        // Fixed columns keep their width; Name and Reason absorb the squeeze (full text in the tooltip and detail card).
        int[] widths = {50, 98, 200, 110, 60, 104, 112};
        int[] mins = {44, 70, 90, 70, 58, 100, 96};
        for (int i = 0; i < CHECKIN_COLS.length; i++) {
            table.getColumnModel().getColumn(i).setPreferredWidth(widths[i]);
            table.getColumnModel().getColumn(i).setMinWidth(mins[i]);
            // only Name (2) and Reason (3) stretch or shrink; the short columns stay put so names are not cut first
            if (i != 2 && i != 3) { // fixed width: never stretched or squeezed
                table.getColumnModel().getColumn(i).setMinWidth(widths[i]);
                table.getColumnModel().getColumn(i).setMaxWidth(widths[i]);
            }
        }
        // Done and cancelled rows step back to muted text; waiting rows stay in ink.
        table.setDefaultRenderer(Object.class, new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable t, Object v, boolean s, boolean f, int r, int c) {
                super.getTableCellRendererComponent(t, v, s, false, r, c);
                setBorder(new EmptyBorder(0, 12, 0, 12));
                setForeground(rows[t.convertRowIndexToModel(r)].isWaiting() ? Ui.INK : Ui.MUTED);
                setFont(Ui.font(14));
                setToolTipText(v == null ? null : "<html>" + Ui.esc(v.toString()) + "</html>"); // patient text: never raw HTML
                // Name wraps onto a second line (the 48px row fits two) instead of being cut: staff call patients by it.
                if (v != null && t.convertColumnIndexToModel(c) == 2) setText("<html>" + Ui.esc(v.toString()) + "</html>");
                Ui.tamil(this);
                return this;
            }
        });
        table.getColumnModel().getColumn(5).setCellRenderer(new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable t, Object v, boolean s, boolean f, int r, int c) {
                super.getTableCellRendererComponent(t, v, s, false, r, c);
                setBorder(new EmptyBorder(0, 12, 0, 12));
                boolean risky = !"Yes".equals(String.valueOf(v));
                setForeground(risky ? Ui.DANGER : (rows[t.convertRowIndexToModel(r)].isWaiting() ? Ui.INK : Ui.MUTED));
                setFont(risky ? Ui.bold(14) : Ui.font(14));
                setIcon(risky ? Ui.warnIcon(Ui.DANGER, 15) : null);
                setIconTextGap(6);
                return this;
            }
        });
        table.getColumnModel().getColumn(6).setCellRenderer(Ui.statusCell());
        // View order No., Name, Needles off, Reason, Pens, Time, Status: the safety flag sits by the name, in view even when the table scrolls.
        table.moveColumn(5, 3);
        table.moveColumn(1, 5);
        table.getTableHeader().setReorderingAllowed(false);

        final javax.swing.table.TableRowSorter<javax.swing.table.TableModel> sorter =
                new javax.swing.table.TableRowSorter<>(table.getModel());
        table.setRowSorter(sorter);

        final JPanel detail = Ui.card(new BorderLayout());
        detail.add(Ui.muted("Select a patient to see details."), BorderLayout.NORTH);

        table.getSelectionModel().addListSelectionListener(e -> {
            if (e.getValueIsAdjusting()) return;
            int vr = table.getSelectedRow();
            if (vr < 0) return;
            PatientCheckIn c = rows[table.convertRowIndexToModel(vr)];
            selectedCheckInId = c.getCheckInId();
            fillCheckInDetail(detail, c);
        });

        boolean searchHadFocus = checkInSearch != null && checkInSearch.isFocusOwner();
        final JTextField search = Ui.searchField("Search name or number", 18);
        search.setPreferredSize(new Dimension(260, search.getPreferredSize().height));
        search.setText(checkInQuery);
        checkInSearch = search;
        final Runnable applyFilter = () -> {
            checkInQuery = search.getText();
            String q = checkInQuery.trim().replace("#", "");
            // Matches the check-in number (column 0) or the name (column 2), ignoring case.
            sorter.setRowFilter(q.isEmpty() ? null
                    : RowFilter.regexFilter("(?i)" + java.util.regex.Pattern.quote(q), 0, 2));
            if (table.getRowCount() == 0) {
                detail.removeAll();
                detail.add(Ui.muted("No patient matches \"" + q + "\"."), BorderLayout.NORTH);
                detail.revalidate();
                detail.repaint();
            } else if (table.getSelectedRow() < 0) {
                table.setRowSelectionInterval(0, 0);
            }
        };
        search.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
            public void insertUpdate(javax.swing.event.DocumentEvent e) { applyFilter.run(); }
            public void removeUpdate(javax.swing.event.DocumentEvent e) { applyFilter.run(); }
            public void changedUpdate(javax.swing.event.DocumentEvent e) { }
        });
        if (searchHadFocus) SwingUtilities.invokeLater(() -> {
            search.requestFocusInWindow();
            search.setCaretPosition(search.getText().length());
        });

        JPanel body = new JPanel(new BorderLayout(20, 0));
        body.setOpaque(false);
        JPanel right = new JPanel(new BorderLayout(0, 16));
        right.setOpaque(false);
        right.setPreferredSize(new Dimension(304, 0));
        if (rows.length == 0) {
            JPanel empty = Ui.card(new GridBagLayout());
            JPanel s = Ui.stack(8);
            JLabel h = Ui.heading(showAllCheckIns ? "No check-ins yet" : "No patients waiting");
            h.setFont(Ui.bold(18));
            Ui.add(s, h);
            Ui.add(s, Ui.muted(server != null ? "Patients scan or open " + serverStatus + " to check in." : serverStatus));
            empty.add(s);
            body.add(empty, BorderLayout.CENTER);
            right.add(containersCard(), BorderLayout.NORTH);
        } else {
            JComponent card = Ui.tableCard(table);
            body.add(card, BorderLayout.CENTER);
            int keep = 0;
            for (int i = 0; i < rows.length; i++) if (rows[i].getCheckInId().equals(selectedCheckInId)) keep = i;
            table.setRowSelectionInterval(keep, keep);
            applyFilter.run();
            int vk = table.convertRowIndexToView(keep);
            if (vk >= 0) { table.setRowSelectionInterval(vk, vk); table.scrollRectToVisible(table.getCellRect(vk, 0, true)); }
            right.add(detail, BorderLayout.CENTER);
            right.add(containersCard(), BorderLayout.SOUTH);
        }
        body.add(right, BorderLayout.EAST);

        final Ui.Choice filter = new Ui.Choice(new String[]{"waiting", "all"},
                new String[]{"Waiting (" + lastWaitingCount + ")", "All"});
        filter.setValue(showAllCheckIns ? "all" : "waiting");
        filter.onChange(() -> {
            boolean wantAll = "all".equals(filter.getValue());
            if (wantAll != showAllCheckIns) { showAllCheckIns = wantAll; show("checkins"); }
        });
        JPanel titleRow = Ui.row(20);
        titleRow.add(Ui.title("Patient check-ins"));
        titleRow.add(filter);
        // Without rows there is nothing to search; a spacer keeps the header the same height.
        return page(titleRow, body, rows.length > 0 ? search : (JComponent) Box.createRigidArea(new Dimension(0, search.getPreferredSize().height)));
    }

    /** "09:30" for today, "Yesterday", or "26 Nov" for older check-ins (timestamp is ISO, yyyy-MM-ddTHH:mm...). */
    private static String checkInTime(String t) {
        if (t.length() < 16) return t;
        LocalDate d;
        try { d = LocalDate.parse(t.substring(0, 10)); } catch (java.time.format.DateTimeParseException e) { return t; }
        if (d.equals(LocalDate.now())) return t.substring(11, 16);
        if (d.equals(LocalDate.now().minusDays(1))) return "Yesterday";
        return d.format(DateTimeFormatter.ofPattern("d MMM", java.util.Locale.ENGLISH));
    }

    /** Fill level of the active sharps and pen-body containers, shown beside the check-in queue. */
    private JComponent containersCard() {
        JPanel card = Ui.card(new BorderLayout());
        JPanel s = Ui.stack(10);
        Ui.add(s, group("Containers", null));
        int active = 0;
        for (int i = 0; i < app.getContainerCount(); i++) {
            CollectionContainer c = app.getContainers()[i];
            if (!"ACTIVE".equalsIgnoreCase(c.getStatus())) continue;
            active++;
            double pct = c.getFillPercentage();
            JLabel v = new JLabel(Math.round(pct) + "% full");
            v.setFont(Ui.bold(13));
            v.setForeground(pct >= 60 ? Ui.fillColor(pct) : Ui.INK);
            JPanel item = Ui.stack(6);
            Ui.add(item, Ui.spread(Ui.muted((c instanceof SharpsContainer ? "Sharps" : "Pen bodies") + " · " + c.getContainerId()), v));
            Ui.add(item, Ui.fillBar(pct));
            Ui.add(s, item);
        }
        if (active == 0) Ui.add(s, Ui.muted("No active container."));
        card.add(s);
        return card;
    }

    private void fillCheckInDetail(JPanel detail, final PatientCheckIn c) {
        detail.removeAll();
        String no = c.getCheckInId().substring(c.getCheckInId().length() - 3);

        // Header: name and number, IC and language, status chip on the right.
        JPanel head = new JPanel(new BorderLayout(12, 0));
        head.setOpaque(false);
        JPanel who = Ui.stack(4);
        JLabel name = new JLabel("<html><div style='width:" + (DETAIL_TEXT - 40) + "px'><b>" + Ui.esc(c.getName())
                + "</b>&nbsp; <span style='color:" + Ui.hex(Ui.MUTED) + ";font-size:13px'>#" + no + "</span></div></html>");
        name.setFont(Ui.font(18));
        name.setForeground(Ui.INK);
        Ui.add(who, name);
        Ui.add(who, Ui.muted(c.getNric() + " · " + langLabel(c.getLanguage())));
        head.add(who, BorderLayout.CENTER);
        JPanel chip = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 3));
        chip.setOpaque(false);
        chip.add(Ui.statusPill(c.getStatus()));
        head.add(chip, BorderLayout.EAST);
        head.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, Ui.LINE), new EmptyBorder(0, 0, 14, 0)));
        detail.add(head, BorderLayout.NORTH);

        JPanel s = Ui.stack(16);
        s.setBorder(new EmptyBorder(14, 0, 4, 2));
        JPanel pens = Ui.stack(6);
        Ui.add(pens, Ui.kvRow("Number", String.valueOf(c.getPenCount())));
        Ui.add(pens, Ui.kvRow("Reason", reasonLabel(c.getReason())));
        Ui.add(pens, Ui.kvRow("Condition", conditionLabel(c.getCondition())));
        Ui.add(pens, Ui.kvRow("Expiry", expiryLabel(c.getExpiry())));
        Ui.add(s, group("Pens", Ui.inset(pens)));
        if (!"YES".equals(c.getNeedlesRemoved())) {
            Ui.add(s, Ui.notice("Needles may still be attached",
                    "Patient answered \"" + Ui.cap(c.getNeedlesRemoved()) + "\". Handle with care; whole pen goes to sharps.",
                    Ui.DANGER, Ui.DANGER_SOFT, DETAIL_TEXT - 14));
        }
        if ("SIDE_EFFECTS".equals(c.getReason())) {
            Ui.add(s, Ui.notice("Refer to prescriber", "Side effects reported. Refer the patient to their prescribing clinician.",
                    Ui.WARN, Ui.WARN_SOFT, DETAIL_TEXT - 14));
        }
        if (!"-".equals(c.getNote())) Ui.add(s, group("Patient's note", Ui.inset(Ui.para(c.getNote(), DETAIL_TEXT - 10))));
        if (c.getFollowUps().length > 0) addFollowUpDetail(detail, s, c);
        if (!"-".equals(c.getSlipId())) Ui.add(s, Ui.kvRow("Return slip", c.getSlipId()));
        JScrollPane sp = Ui.vscroll(s);
        sp.getViewport().setBackground(Ui.SURFACE);
        detail.add(sp, BorderLayout.CENTER);

        if (c.isWaiting()) {
            JPanel actions = Ui.stack(8);
            if (isPharmacist()) {
                JButton start = Ui.primary("Start return");
                start.setMaximumSize(new Dimension(Integer.MAX_VALUE, 42));
                start.addActionListener(e -> show("newreturn", c));
                Ui.add(actions, start);
            }
            JPanel two = new JPanel(new GridLayout(1, 2, 8, 0));
            two.setOpaque(false);
            JButton done = Ui.secondary("Mark done");
            done.addActionListener(e -> {
                c.markDone("-");
                if (!app.getFileManager().updateCheckIn(c)) { saveFailed(); return; }
                show("checkins");
            });
            JButton cancel = Ui.danger("Remove");
            cancel.addActionListener(e -> {
                if (JOptionPane.showConfirmDialog(frame, "Remove check-in for " + c.getName() + "?", "Remove check-in",
                        JOptionPane.OK_CANCEL_OPTION) == JOptionPane.OK_OPTION) {
                    c.markCancelled();
                    if (!app.getFileManager().updateCheckIn(c)) { saveFailed(); return; }
                    show("checkins");
                }
            });
            two.add(done);
            two.add(cancel);
            two.setAlignmentX(Component.LEFT_ALIGNMENT);
            Ui.add(actions, two);
            actions.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createMatteBorder(1, 0, 0, 0, Ui.LINE), new EmptyBorder(14, 0, 0, 0)));
            detail.add(actions, BorderLayout.SOUTH);
        }
        Ui.tamil(detail);
        detail.revalidate();
        detail.repaint();
    }

    /** A sentence-case heading over its content (detail panel groups); content may be null. */
    private static JPanel group(String heading, JComponent content) {
        JPanel g = Ui.stack(8);
        JLabel h = Ui.heading(heading);
        h.setFont(Ui.bold(14));
        Ui.add(g, h);
        if (content != null) Ui.add(g, content);
        return g;
    }

    private static String conditionLabel(String code) {
        for (int i = 0; i < CONDITIONS.length; i++) if (CONDITIONS[i].equals(code)) return CONDITION_LABELS[i];
        return Ui.cap(code);
    }

    private static String expiryLabel(String code) {
        for (int i = 0; i < EXPIRIES.length; i++) if (EXPIRIES[i].equals(code)) return EXPIRY_LABELS[i];
        return Ui.cap(code);
    }

    /** Follow-up questions with the patient's answer, any staff correction, and an Edit button (pharmacist, admin). */
    private void addFollowUpDetail(final JPanel detail, JPanel s, final PatientCheckIn c) {
        Ui.add(s, group("Follow-up questions", null));
        final PatientCheckIn.FollowUp[] qa = c.getFollowUps();
        for (int i = 0; i < qa.length; i++) {
            final int idx = i;
            final PatientCheckIn.FollowUp f = qa[i];
            JPanel q = Ui.stack(2);
            // Only the first 3 questions of an AI check-in were written by the AI; the rest are built-in or staff-added.
            Ui.add(q, Ui.muted(("ai".equals(c.getQaSrc()) && i < 3 ? "AI question: " : "Standard question: ") + f.question));
            boolean edited = !f.staffAnswer.isEmpty();
            Ui.add(q, Ui.para(f.answer.isEmpty() ? "(no answer)" : (edited ? "Patient said: " : "") + f.answer, DETAIL_TEXT));
            if (edited) {
                Ui.add(q, Ui.para("Staff corrected: " + f.staffAnswer, DETAIL_TEXT));
                String when = f.editedAt.length() >= 16 ? f.editedAt.substring(0, 10) + " " + f.editedAt.substring(11, 16) : f.editedAt;
                Ui.add(q, Ui.muted("Edited by " + (f.editedBy.isEmpty() ? "staff" : f.editedBy) + (when.isEmpty() ? "" : ", " + when)));
            }
            if (isPharmacist() || isAdmin()) {
                JButton edit = Ui.secondary("Edit answer");
                edit.addActionListener(e -> editFollowUp(detail, c, idx));
                JPanel r = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 4));
                r.setOpaque(false);
                r.add(edit);
                Ui.add(q, r);
            }
            Ui.add(s, q);
        }
    }

    private void editFollowUp(JPanel detail, PatientCheckIn c, int idx) {
        PatientCheckIn.FollowUp f = c.getFollowUps()[idx];
        JTextArea a = Ui.area(3);
        // Pre-filled text the pharmacist fixes word by word: no select-all on focus here.
        for (java.awt.event.FocusListener l : a.getFocusListeners()) a.removeFocusListener(l);
        a.setText(f.staffAnswer.isEmpty() ? f.answer : f.staffAnswer);
        JPanel p = Ui.stack(8);
        Ui.add(p, Ui.para(f.question, 380));
        Ui.add(p, Ui.muted("Patient's original answer: " + (f.answer.isEmpty() ? "(none)" : f.answer)));
        Ui.add(p, a);
        Ui.tamil(p);
        if (JOptionPane.showConfirmDialog(frame, p, "Edit answer", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE)
                != JOptionPane.OK_OPTION) return;
        // Saving the original text again counts as "no correction".
        String text = a.getText().trim();
        if (text.length() > 200) { fail("Keep the answer under 200 characters (" + text.length() + " now)."); return; }
        if (!app.getFileManager().updateFollowUpAnswer(c.getCheckInId(), idx, text.equals(f.answer) ? "" : text, staff.getName())) {
            JOptionPane.showMessageDialog(frame, "The answer could not be saved. Close any program using patient_checkins.txt and try again.",
                    "Save failed", JOptionPane.ERROR_MESSAGE);
        }
        PatientCheckIn fresh = app.getFileManager().findCheckIn(c.getCheckInId());
        if (fresh != null) fillCheckInDetail(detail, fresh);
    }

    // =====================================================================
    // FOLLOW-UP QUESTION BANK
    // =====================================================================

    private JComponent followUpsPage() {
        final FollowUpBank[] bank = app.getFileManager().loadFollowUps();
        Object[][] data = new Object[bank.length][3];
        for (int i = 0; i < bank.length; i++) {
            data[i] = new Object[]{Ui.cap(bank[i].origin), bank[i].active ? "Yes" : "No", bank[i].text[0]};
        }
        final JTable table = new JTable(new DefaultTableModel(data, new String[]{"Origin", "Active", "English text"}) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        });
        Ui.styleTable(table);
        table.getColumnModel().getColumn(0).setPreferredWidth(90);
        table.getColumnModel().getColumn(0).setMaxWidth(110);
        table.getColumnModel().getColumn(1).setPreferredWidth(70);
        table.getColumnModel().getColumn(1).setMaxWidth(90);
        table.getColumnModel().getColumn(2).setPreferredWidth(600);

        JButton add = Ui.primary("Add question");
        add.addActionListener(e -> {
            addQuestionAuto(bank);
        });
        JButton edit = Ui.secondary("Edit text");
        edit.addActionListener(e -> {
            FollowUpBank b = selectedBank(table, bank);
            if (b != null && followUpDialog(b) != null) {
                if (!app.getFileManager().saveFollowUps(bank)) { saveFailed(); return; }
                show("followups");
            }
        });
        JButton toggle = Ui.secondary("Activate / Deactivate");
        toggle.addActionListener(e -> {
            FollowUpBank b = selectedBank(table, bank);
            if (b == null) return;
            b.active = !b.active;
            if (!app.getFileManager().saveFollowUps(bank)) { saveFailed(); return; }
            show("followups");
        });
        JButton del = Ui.danger("Delete");
        del.addActionListener(e -> {
            FollowUpBank b = selectedBank(table, bank);
            if (b == null) return;
            if (b.isDefault()) { fail("Built-in questions cannot be deleted. Use Deactivate instead."); return; }
            if (JOptionPane.showConfirmDialog(frame, "Delete this question?\n" + b.text[0], "Delete question",
                    JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
            FollowUpBank[] less = new FollowUpBank[bank.length - 1];
            int k = 0;
            for (int i = 0; i < bank.length; i++) if (bank[i] != b) less[k++] = bank[i];
            if (!app.getFileManager().saveFollowUps(less)) { saveFailed(); return; }
            show("followups");
        });

        JPanel body = new JPanel(new BorderLayout(0, 12));
        body.setOpaque(false);
        body.add(Ui.tableBox(table), BorderLayout.CENTER);
        body.add(Ui.muted("Built-in questions are asked when the AI is off or fails. Added questions are always asked after them (6 in total at most)."),
                BorderLayout.SOUTH);
        return page("Follow-up questions", "Questions patients answer after check-in", body, add, edit, toggle, del);
    }

    private void saveFailed() {
        fail("Could not save. Another program may be using the data file, or the file has a damaged line (see the system warnings). Nothing was changed.");
    }

    /** Staff types the question once, in any language; the AI detects it and fills English, Malay, Chinese and Tamil. */
    private void addQuestionAuto(FollowUpBank[] bank) {
        JTextArea area = Ui.area(3);
        JPanel p = Ui.stack(8);
        Ui.add(p, Ui.labelled("Question (any language: it is detected and translated for patients)", area));
        if (JOptionPane.showConfirmDialog(frame, p, "Add question", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE)
                != JOptionPane.OK_OPTION) return;
        final String text = area.getText().trim();
        if (text.isEmpty()) { fail("Type the question first."); return; }
        if (text.length() > 200) { fail("Keep the question under 200 characters (" + text.length() + " now)."); return; }
        if (!text.matches(".*[?\\uFF1F]\\s*$")) { fail("End the question with a question mark."); return; }
        toast("Translating…");
        final FileManager fm = app.getFileManager();
        new SwingWorker<String[], Void>() {
            @Override protected String[] doInBackground() throws Exception {
                AIHelper ai = new AIHelper(fm.getConfig("API_KEY", ""),
                        fm.getConfig("API_URL", "https://api.ilmu.ai/v1/chat/completions"), fm.getConfig("MODEL", "ilmu-glm-5.3"));
                return FollowUpBank.translateAll(ai, text);
            }
            @Override protected void done() {
                String[] t;
                try {
                    t = get();
                } catch (Exception ex) {
                    if (JOptionPane.showConfirmDialog(frame, "Could not translate it automatically.\nSave it as typed? Patients will see it in every language exactly as you wrote it.",
                            "Translation failed", JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
                    t = new String[]{text, "", "", ""};
                }
                FollowUpBank[] cur = fm.loadFollowUps();
                FollowUpBank n = new FollowUpBank(FollowUpBank.nextAddonId(cur), true, "ADDON", t[0], t[1], t[2], t[3]);
                FollowUpBank[] more = java.util.Arrays.copyOf(cur, cur.length + 1);
                more[cur.length] = n;
                if (!fm.saveFollowUps(more)) { saveFailed(); return; }
                // The AI call takes seconds: do not replace a page the staff member has moved on to.
                if ("followups".equals(currentPage)) show("followups"); else toast("Question added.");
            }
        }.execute();
    }

    private FollowUpBank selectedBank(JTable table, FollowUpBank[] bank) {
        int vr = table.getSelectedRow();
        if (vr < 0) { toast("Select a question first."); return null; }
        return bank[table.convertRowIndexToModel(vr)];
    }

    /** Add (existing == null: returns the new entry) or edit (updates the entry, returns it). Null if cancelled or invalid. */
    private FollowUpBank followUpDialog(FollowUpBank existing) {
        String[] names = {"English (required)", "Bahasa Melayu", "中文", "தமிழ்"};
        JTextArea[] areas = new JTextArea[4];
        JPanel p = Ui.stack(8);
        for (int i = 0; i < 4; i++) {
            areas[i] = Ui.area(2);
            if (existing != null) areas[i].setText(existing.text[i]);
            Ui.add(p, Ui.labelled(names[i], areas[i]));
        }
        Ui.tamil(p);
        if (JOptionPane.showConfirmDialog(frame, p, existing == null ? "Add question" : "Edit question",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) return null;
        if (areas[0].getText().trim().isEmpty()) { fail("The English text is required."); return null; }
        FollowUpBank b = existing;
        if (b == null) {
            b = new FollowUpBank(FollowUpBank.nextAddonId(app.getFileManager().loadFollowUps()), true, "ADDON", "", "", "", "");
        }
        for (int i = 0; i < 4; i++) b.setText(i, areas[i].getText());
        return b;
    }

    private JPanel kv(String k, String v) {
        JPanel p = Ui.stack(2);
        Ui.add(p, Ui.muted(k));
        JLabel val = Ui.para(v, 240);
        Ui.add(p, val);
        return p;
    }

    private static String reasonLabel(String code) {
        for (int i = 0; i < REASONS.length; i++) if (REASONS[i].equals(code)) return REASON_LABELS[i];
        return Ui.cap(code);
    }

    private static String langLabel(String code) {
        if ("bm".equals(code)) return "Bahasa Melayu";
        if ("zh".equals(code)) return "中文";
        if ("ta".equals(code)) return "தமிழ்";
        return "English";
    }

    // =====================================================================
    // NEW RETURN (one page instead of a 4-step wizard)
    // =====================================================================

    private JComponent newReturnPage(final PatientCheckIn from) {
        JPanel form = Ui.stack(16);

        if (from != null) {
            Ui.add(form, Ui.notice("From check-in No. " + from.getCheckInId().substring(from.getCheckInId().length() - 3),
                    from.getName() + " · " + from.getMaskedNric() + ". Answers are filled in from the patient's phone; check them with the patient.",
                    Ui.ACCENT_DARK, Ui.ACCENT_SOFT));
        }

        // 1. The pens
        JPanel pens = Ui.card(new BorderLayout());
        JPanel ps = Ui.stack(14);
        Ui.add(ps, Ui.heading("1  Pens"));
        final JSpinner penCount = Ui.number(from != null ? from.getPenCount() : 1, 1, 50);
        Ui.add(ps, Ui.labelled("How many pens?", penCount));
        final Ui.Choice reason = new Ui.Choice(REASONS, REASON_LABELS);
        Ui.add(ps, Ui.labelled("Why are they returned?", reason));
        final Ui.Choice cond = new Ui.Choice(CONDITIONS, CONDITION_LABELS);
        Ui.add(ps, Ui.labelled("Condition", cond));
        final Ui.Choice exp = new Ui.Choice(EXPIRIES, EXPIRY_LABELS);
        Ui.add(ps, Ui.labelled("Expiry", exp));
        final JLabel wastage = Ui.muted(" ");
        Ui.add(ps, wastage);
        pens.add(ps);
        Ui.add(form, pens);

        // 2. Needle safety
        JPanel needle = Ui.card(new BorderLayout());
        final JPanel ns = Ui.stack(14);
        Ui.add(ns, Ui.heading("2  Needle safety"));
        final Ui.Choice removed = new Ui.Choice(new String[]{"YES", "NO"}, new String[]{"Yes, all removed", "No, still attached"});
        Ui.add(ns, Ui.labelled("Have you checked that every needle is removed?", removed));
        final JSpinner needleCount = Ui.number(0, 0, 100);
        final JPanel needleCountRow = Ui.labelled("Loose needles put into the sharps bin", needleCount);
        final JPanel attachedBox = Ui.stack(10);
        Ui.add(attachedBox, Ui.notice("Never refuse: whole pen goes to sharps",
                "Accept the return. The whole pen with its needle goes into the sharps container and an incident is recorded.",
                Ui.DANGER, Ui.DANGER_SOFT));
        final JTextArea incident = Ui.area(2);
        Ui.add(attachedBox, Ui.labelled("Incident note (required, NRIC numbers are masked)", new JScrollPane(incident)));
        Ui.add(ns, needleCountRow);
        Ui.add(ns, attachedBox);
        needleCountRow.setVisible(false);
        attachedBox.setVisible(false);
        needle.add(ns);
        Ui.add(form, needle);

        // 3. Counselling
        JPanel counsel = Ui.card(new BorderLayout());
        JPanel cs = Ui.stack(14);
        Ui.add(cs, Ui.heading("3  Counselling"));
        final JCheckBox counselled = new JCheckBox("I counselled the patient");
        counselled.setOpaque(false);
        Ui.add(cs, counselled);
        final JPanel referral = Ui.notice("Refer to prescriber",
                "Side effects: refer the patient to their prescribing clinician. Do not advise changing, skipping or stopping doses.",
                Ui.WARN, Ui.WARN_SOFT);
        referral.setVisible(false);
        Ui.add(cs, referral);
        final JTextArea note = Ui.area(2);
        if (from != null && !"-".equals(from.getNote())) note.setText(from.getNote());
        Ui.add(cs, Ui.labelled("Observation note (optional)", new JScrollPane(note)));
        final JButton ask = Ui.secondary("Suggest 3 questions");
        final JLabel aiOut = Ui.para("", 560);
        final boolean[] aiUsed = {false};
        Ui.add(cs, ask);
        Ui.add(cs, aiOut);
        counsel.add(cs);
        Ui.add(form, counsel);

        // Live behaviour
        Runnable update = () -> {
            String c = cond.getValue(), x = exp.getValue();
            wastage.setText(c != null && x != null ? "Wastage class: " + Ui.cap(ReturnRecord.computeWastageCategory(c, x)) : " ");
            boolean attached = "NO".equals(removed.getValue());
            needleCountRow.setVisible("YES".equals(removed.getValue()));
            attachedBox.setVisible(attached);
            referral.setVisible("SIDE_EFFECTS".equals(reason.getValue()));
            form.revalidate();
        };
        reason.onChange(update);
        cond.onChange(update);
        exp.onChange(update);
        removed.onChange(update);
        if (from != null) {
            reason.setValue(from.getReason());
            if (!"UNKNOWN".equals(from.getCondition())) cond.setValue(from.getCondition());
            exp.setValue(from.getExpiry());
            if ("YES".equals(from.getNeedlesRemoved())) removed.setValue("YES");
        }
        update.run();

        ask.addActionListener(e -> {
            final String r = reason.getValue(), c = cond.getValue(), x = exp.getValue();
            if (r == null || c == null || x == null) { fail("Choose the reason, condition and expiry first."); return; }
            final String masked = ClinicalValidator.maskSensitiveNumbers(note.getText().trim());
            ask.setEnabled(false);
            aiOut.setText("Asking the AI assistant…");
            new SwingWorker<String[], Void>() {
                boolean fromAi = true;
                String problem = "";
                @Override protected String[] doInBackground() {
                    try {
                        String[] q = app.getAiHelper().generateCounsellingQuestions(r, c, x, masked);
                        app.getFileManager().appendAiLog(LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME),
                                app.generateSlipId(), "Reason=" + r + ", Cond=" + c + ", Exp=" + x + ", Note=" + masked,
                                q[0] + "\n" + q[1] + "\n" + q[2]);
                        return q;
                    } catch (AIServiceException ex) {
                        fromAi = false;
                        problem = ex.getMessage();
                        return AIHelper.getHardcodedChecklist();
                    }
                }
                @Override protected void done() {
                    try {
                        String[] lines = get();
                        StringBuilder sb = new StringBuilder();
                        sb.append(fromAi ? "<b>Suggested questions</b><br>" : "<b>AI unavailable, use the standard checklist</b><br>");
                        for (int i = 0; i < lines.length; i++) sb.append(Ui.esc(lines[i])).append("<br>");
                        aiOut.setText("<html><div style='width:560px'>" + sb + "</div></html>");
                        if (fromAi) { aiUsed[0] = true; counselled.setSelected(true); }
                    } catch (Exception ex) {
                        aiOut.setText("Could not get questions: " + ex.getMessage());
                    }
                    ask.setEnabled(true);
                }
            }.execute();
        });

        JButton save = Ui.primary("Save return");
        save.addActionListener(e -> saveReturn(from, (Integer) penCount.getValue(), reason.getValue(), cond.getValue(),
                exp.getValue(), removed.getValue(), (Integer) needleCount.getValue(), incident.getText().trim(),
                counselled.isSelected(), aiUsed[0]));
        JButton clear = Ui.secondary("Clear");
        clear.addActionListener(e -> show("newreturn"));

        JPanel wrap = new JPanel(new BorderLayout());
        wrap.setOpaque(false);
        JPanel limit = new JPanel(new BorderLayout());
        limit.setOpaque(false);
        limit.add(form, BorderLayout.NORTH);
        limit.setMaximumSize(new Dimension(760, Integer.MAX_VALUE));
        wrap.add(limit, BorderLayout.WEST);
        JScrollPane sp = Ui.scroll(wrap);
        return page("New return", "Fill in the three sections, then save.", sp, clear, save);
    }

    private void saveReturn(PatientCheckIn from, int pens, String reason, String cond, String exp, String removed,
                            int needles, String incidentNote, boolean counselled, boolean aiUsed) {
        if (reason == null) { fail("Choose why the pens are returned."); return; }
        if (cond == null) { fail("Choose the pen condition."); return; }
        if (exp == null) { fail("Choose the expiry status."); return; }
        if (removed == null) { fail("Answer the needle check in section 2."); return; }
        boolean attached = "NO".equals(removed);
        if (attached && incidentNote.isEmpty()) { fail("Write a short incident note for the attached needle."); return; }

        SharpsContainer sharps = null;
        PenBodyContainer body = null;
        int sharpsUnits = attached ? pens : needles;
        if (sharpsUnits > 0) {
            sharps = pickSharps(sharpsUnits);
            if (sharps == null) return;
        }
        if (!attached) {
            body = pickPenBody(pens);
            if (body == null) return;
        }

        String wast = ReturnRecord.computeWastageCategory(cond, exp);
        String summary = pens + " pen(s), " + reasonLabel(reason).toLowerCase() + ", " + Ui.cap(cond).toLowerCase()
                + "\nWastage class: " + Ui.cap(wast)
                + "\nSharps: " + (sharps != null ? sharps.getContainerId() + " (" + sharpsUnits + ")" : "none")
                + "\nPen bodies: " + (body != null ? body.getContainerId() : (attached ? "whole pen to sharps" : "none"))
                + (attached ? "\nIncident will be recorded (needle attached)." : "");
        if (JOptionPane.showConfirmDialog(frame, summary, "Save this return?", JOptionPane.OK_CANCEL_OPTION)
                != JOptionPane.OK_OPTION) return;

        try {
            String slip = app.generateSlipId();
            ReturnRecord rec = app.processReturnIntake(slip, LocalDate.now().toString(), staff, reason, cond, exp,
                    pens, attached ? pens : needles, attached, ClinicalValidator.maskSensitiveNumbers(incidentNote),
                    counselled, aiUsed, sharps, body);
            if (from != null) {
                from.markDone(rec.getSlipId());
                app.getFileManager().updateCheckIn(from);
            }
            toast("Saved. Slip " + rec.getSlipId());
            show(from != null ? "checkins" : "newreturn");
        } catch (Exception ex) {
            fail("Could not save: " + ex.getMessage());
        }
    }

    private SharpsContainer pickSharps(int units) {
        try {
            SharpsContainer s = app.getActiveSharpsContainer(units);
            if (s != null) return s;
        } catch (ContainerFullException ignored) { }
        for (int i = 0; i < app.getContainerCount(); i++) {
            CollectionContainer c = app.getContainers()[i];
            if (c instanceof SharpsContainer && "ACTIVE".equalsIgnoreCase(c.getStatus()) && c.canAccept(units)) return (SharpsContainer) c;
        }
        if (JOptionPane.showConfirmDialog(frame, "No sharps container has room for " + units + " item(s).\nOpen a new sharps container (capacity 100)?",
                "Sharps container full", JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return null;
        SharpsContainer s = app.createNewSharpsContainer(Math.max(100, units));
        app.saveContainers();
        return s;
    }

    private PenBodyContainer pickPenBody(int units) {
        try {
            PenBodyContainer p = app.getActivePenBodyContainer(units);
            if (p != null) return p;
        } catch (ContainerFullException ignored) { }
        for (int i = 0; i < app.getContainerCount(); i++) {
            CollectionContainer c = app.getContainers()[i];
            if (c instanceof PenBodyContainer && "ACTIVE".equalsIgnoreCase(c.getStatus()) && c.canAccept(units)) return (PenBodyContainer) c;
        }
        if (JOptionPane.showConfirmDialog(frame, "No pen-body container has room for " + units + " pen(s).\nOpen a new pen-body container (capacity 200)?",
                "Pen-body container full", JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return null;
        PenBodyContainer p = app.createNewPenBodyContainer(Math.max(200, units));
        app.saveContainers();
        return p;
    }

    // =====================================================================
    // CONTAINERS
    // =====================================================================

    private JComponent containersPage() {
        JPanel grid = new JPanel(new GridLayout(0, 2, 16, 16));
        grid.setOpaque(false);
        int shown = 0;
        for (int i = 0; i < app.getContainerCount(); i++) {
            final CollectionContainer c = app.getContainers()[i];
            if ("COLLECTED".equalsIgnoreCase(c.getStatus()) && !isManager()) continue;
            shown++;
            JPanel card = Ui.card(new BorderLayout());
            JPanel s = Ui.stack(10);
            Ui.add(s, Ui.spread(Ui.heading(c.getContainerId()), Ui.statusPill(c.getStatus())));
            Ui.add(s, Ui.muted(c instanceof SharpsContainer ? "Sharps (needles, whole pens)" : "Pen bodies (recycling)"));
            Ui.add(s, Ui.fillBar(c.getFillPercentage()));
            Ui.add(s, Ui.muted(c.getCurrentCount() + " of " + c.getCapacity() + " · " + Math.round(c.getFillPercentage()) + "% full"
                    + ("-".equals(c.getSealedDate()) ? "" : " · sealed " + c.getSealedDate())));
            JPanel acts = Ui.row(8);
            if ("ACTIVE".equalsIgnoreCase(c.getStatus())) {
                JButton seal = Ui.secondary("Seal");
                seal.addActionListener(e -> {
                    if (JOptionPane.showConfirmDialog(frame, "Seal " + c.getContainerId() + " (" + c.getCurrentCount() + "/" + c.getCapacity()
                            + ")? It will stop taking new items.", "Seal container", JOptionPane.OK_CANCEL_OPTION) == JOptionPane.OK_OPTION) {
                        c.seal(LocalDate.now().toString());
                        app.saveContainers();
                        show("containers");
                    }
                });
                acts.add(seal);
            }
            if (isManager() && "SEALED".equalsIgnoreCase(c.getStatus())) {
                JButton pick = Ui.primary("Record pickup");
                pick.addActionListener(e -> recordPickup(c));
                acts.add(pick);
            }
            if (acts.getComponentCount() > 0) Ui.add(s, acts);
            card.add(s);
            grid.add(card);
        }
        if (shown == 0) grid.add(Ui.muted("No containers."));

        JPanel holder = new JPanel(new BorderLayout());
        holder.setOpaque(false);
        holder.add(grid, BorderLayout.NORTH);
        if (isManager()) {
            JButton add = Ui.primary("New container");
            add.addActionListener(e -> newContainer());
            return page("Containers", "Fill level of each bin. Seal a bin when it is full.", Ui.scroll(holder), add);
        }
        return page("Containers", "Fill level of each bin. Seal a bin when it is full.", Ui.scroll(holder));
    }

    private void newContainer() {
        Ui.Choice type = new Ui.Choice(new String[]{"S", "P"}, new String[]{"Sharps", "Pen bodies"});
        type.setValue("S");
        JSpinner cap = Ui.number(100, 20, 1000);
        JPanel p = Ui.stack(12);
        Ui.add(p, Ui.labelled("Type", type));
        Ui.add(p, Ui.labelled("Capacity", cap));
        if (JOptionPane.showConfirmDialog(frame, p, "New container", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE)
                != JOptionPane.OK_OPTION) return;
        int c = (Integer) cap.getValue();
        String id = "S".equals(type.getValue()) ? app.createNewSharpsContainer(c).getContainerId() : app.createNewPenBodyContainer(c).getContainerId();
        app.saveContainers();
        show("containers");
        toast("Opened " + id);
    }

    private void recordPickup(CollectionContainer c) {
        JTextField contractor = Ui.field(24);
        contractor.setText("EcoMediCare Logistics");
        if (JOptionPane.showConfirmDialog(frame, Ui.labelled("Licensed waste contractor", contractor),
                "Pickup of " + c.getContainerId(), JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) return;
        if (contractor.getText().trim().isEmpty()) { fail("Enter the contractor name."); return; }
        try {
            ManifestReport m = app.dispatchContainerPickup(c.getContainerId(), contractor.getText().trim(), staff, LocalDate.now().toString());
            showText("Pickup manifest", m.generate());
            show("containers");
        } catch (Exception ex) {
            fail("Pickup failed: " + ex.getMessage());
        }
    }

    // =====================================================================
    // RETURNS
    // =====================================================================

    private boolean returnsTodayOnly = true;

    private JComponent returnsPage() {
        String today = LocalDate.now().toString();
        ReturnRecord[] all = app.getReturns();
        int n = 0;
        for (int i = 0; i < app.getReturnCount(); i++) if (!returnsTodayOnly || today.equals(all[i].getDate())) n++;
        String[] cols = {"Slip", "Date", "Reason", "Wastage", "Pens", "Needles", "Needle attached", "Counselled"};
        Object[][] data = new Object[n][];
        int k = 0;
        for (int i = app.getReturnCount() - 1; i >= 0; i--) {
            ReturnRecord r = all[i];
            if (returnsTodayOnly && !today.equals(r.getDate())) continue;
            data[k++] = new Object[]{r.getSlipId(), r.getDate(), reasonLabel(r.getReason()), Ui.cap(r.getWastageCategory()),
                    r.getPenBodyCount(), r.getNeedleCount(), r.isNeedleAttached() ? "Yes" : "No", r.isCounselled() ? "Yes" : "No"};
        }
        JTable t = new JTable(new DefaultTableModel(data, cols) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        });
        Ui.styleTable(t);
        JButton toggle = Ui.secondary(returnsTodayOnly ? "Show all" : "Show today only");
        toggle.addActionListener(e -> { returnsTodayOnly = !returnsTodayOnly; show("returns"); });
        String sub = (returnsTodayOnly ? "Today: " : "All time: ") + n + (n == 1 ? " return" : " returns");
        JComponent body = n == 0 ? emptyCard("No returns " + (returnsTodayOnly ? "today yet" : "recorded")) : Ui.tableBox(t);
        return page("Returns", sub, body, toggle);
    }

    private JComponent emptyCard(String text) {
        JPanel c = Ui.card(new GridBagLayout());
        c.add(Ui.muted(text));
        JPanel holder = new JPanel(new BorderLayout());
        holder.setOpaque(false);
        c.setPreferredSize(new Dimension(0, 160));
        holder.add(c, BorderLayout.NORTH);
        return holder;
    }

    // =====================================================================
    // COUNSELLING (without a return)
    // =====================================================================

    private JComponent counsellingPage() {
        JPanel card = Ui.card(new BorderLayout());
        JPanel s = Ui.stack(14);
        final Ui.Choice reason = new Ui.Choice(REASONS, REASON_LABELS);
        final Ui.Choice cond = new Ui.Choice(CONDITIONS, CONDITION_LABELS);
        final Ui.Choice exp = new Ui.Choice(EXPIRIES, EXPIRY_LABELS);
        final JTextArea note = Ui.area(2);
        Ui.add(s, Ui.labelled("Reason", reason));
        Ui.add(s, Ui.labelled("Condition", cond));
        Ui.add(s, Ui.labelled("Expiry", exp));
        Ui.add(s, Ui.labelled("Note (optional)", new JScrollPane(note)));
        final JPanel referral = Ui.notice("Refer to prescriber",
                "Side effects: refer the patient to their prescribing clinician. Do not advise dose changes.", Ui.WARN, Ui.WARN_SOFT);
        referral.setVisible(false);
        Ui.add(s, referral);
        reason.onChange(() -> { referral.setVisible("SIDE_EFFECTS".equals(reason.getValue())); s.revalidate(); });
        final JButton ask = Ui.primary("Suggest 3 questions");
        final JLabel out = Ui.para("", 600);
        Ui.add(s, ask);
        Ui.add(s, out);
        card.add(s);
        ask.addActionListener(e -> {
            final String r = reason.getValue(), c = cond.getValue(), x = exp.getValue();
            if (r == null || c == null || x == null) { fail("Choose the reason, condition and expiry first."); return; }
            ask.setEnabled(false);
            out.setText("Asking the AI assistant…");
            new SwingWorker<String, Void>() {
                @Override protected String doInBackground() {
                    try {
                        String[] q = app.getAiHelper().generateCounsellingQuestions(r, c, x,
                                ClinicalValidator.maskSensitiveNumbers(note.getText().trim()));
                        return "<b>Suggested questions</b><br>" + Ui.esc(q[0]) + "<br>" + Ui.esc(q[1]) + "<br>" + Ui.esc(q[2]);
                    } catch (AIServiceException ex) {
                        String[] f = AIHelper.getHardcodedChecklist();
                        StringBuilder sb = new StringBuilder("<b>AI unavailable, use the standard checklist</b><br>");
                        for (int i = 0; i < f.length; i++) sb.append(Ui.esc(f[i])).append("<br>");
                        return sb.toString();
                    }
                }
                @Override protected void done() {
                    try { out.setText("<html><div style='width:600px'>" + get() + "</div></html>"); } catch (Exception ignored) { }
                    ask.setEnabled(true);
                }
            }.execute();
        });
        JPanel holder = new JPanel(new BorderLayout());
        holder.setOpaque(false);
        holder.add(card, BorderLayout.NORTH);
        return page("Counselling", "Get adherence questions without recording a return.", Ui.scroll(holder));
    }

    // =====================================================================
    // PATIENT GUIDE
    // =====================================================================

    private JComponent guidePage() {
        final JTextArea text = new JTextArea();
        text.setEditable(false);
        text.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 14));
        text.setBorder(new EmptyBorder(16, 18, 16, 18));
        final Ui.Choice lang = new Ui.Choice(new String[]{"en", "bm", "zh", "ta"},
                new String[]{"English", "Bahasa Melayu", "中文", "தமிழ்"});
        lang.onChange(() -> { text.setText(app.getFileManager().readInstructionFile(lang.getValue())); text.setCaretPosition(0); });
        lang.setValue("en");
        JPanel body = new JPanel(new BorderLayout(0, 14));
        body.setOpaque(false);
        body.add(lang, BorderLayout.NORTH);
        body.add(wrapText(text), BorderLayout.CENTER);
        String sub = server != null ? "Patients can also check in on their phone: " + serverStatus : "Show this to the patient.";
        return page("Patient guide", sub, body);
    }

    private JComponent wrapText(JTextArea text) {
        JScrollPane sp = new JScrollPane(text);
        sp.setBorder(BorderFactory.createLineBorder(Ui.LINE, 1, true));
        return sp;
    }

    // =====================================================================
    // REPORTS (manager)
    // =====================================================================

    private JComponent reportsPage() {
        JPanel grid = new JPanel(new GridLayout(0, 3, 16, 16));
        grid.setOpaque(false);

        grid.add(actionCard("Monthly report", "Waste totals and cost for one month. Saved to the reports folder.", "Create report", () -> {
            JTextField month = Ui.field(10);
            month.setText(LocalDate.now().toString().substring(0, 7));
            if (JOptionPane.showConfirmDialog(frame, Ui.labelled("Month (YYYY-MM), or ALL", month), "Monthly report",
                    JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) return;
            String m = month.getText().trim().toUpperCase();
            if (!"ALL".equals(m) && !m.matches("\\d{4}-\\d{2}")) { fail("Use the form 2026-11, or ALL."); return; }
            try { showText("Monthly report " + m, app.generateMonthlyReport(m).generate()); }
            catch (Exception ex) { fail("Could not create the report: " + ex.getMessage()); }
        }));

        grid.add(actionCard("Export for head office", "Writes this branch's returns to a file other branches can import.", "Export", () -> {
            JTextField month = Ui.field(10);
            month.setText("ALL");
            if (JOptionPane.showConfirmDialog(frame, Ui.labelled("Month (YYYY-MM), or ALL", month), "Export branch data",
                    JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) return;
            try {
                String path = app.getFileManager().exportConsolidation(month.getText().trim().toUpperCase(), app.getReturns(),
                        app.getReturnCount(), app.getBranchId());
                toast("Exported to " + path);
            } catch (Exception ex) { fail("Export failed: " + ex.getMessage()); }
        }));

        grid.add(actionCard("Import another branch", "Read an export file, check it, and merge it into this branch.", "Choose file", () -> {
            JFileChooser fc = new JFileChooser(new java.io.File(app.getFileManager().getDataDir()));
            if (fc.showOpenDialog(frame) != JFileChooser.APPROVE_OPTION) return;
            String path = fc.getSelectedFile().getPath();
            try {
                FileManager.ConsolidationImportResult res = app.getFileManager().importConsolidation(path, app.getReturns(), app.getReturnCount());
                ConsolidatedReport rep = new ConsolidatedReport("CONSOL-" + System.currentTimeMillis() % 100000,
                        LocalDate.now().toString(), app.getBranchId(), res.importedRecords, res.importedCount,
                        app.getCostPerPen(), path, 1, res.skippedDuplicateCount);
                StringBuilder sb = new StringBuilder();
                sb.append("Branch ").append(res.originBranch).append(", month ").append(res.targetMonth).append("\n")
                  .append(res.importedCount).append(" valid, ").append(res.skippedMalformedCount).append(" malformed, ")
                  .append(res.skippedDuplicateCount).append(" duplicate\n\n");
                for (int i = 0; i < res.errorCount; i++) sb.append("! ").append(res.errorLog[i]).append("\n");
                sb.append("\n").append(rep.generate());
                showText("Import check", sb.toString());
                if (res.importedCount > 0 && JOptionPane.showConfirmDialog(frame, "Merge " + res.importedCount
                        + " records into this branch?", "Merge", JOptionPane.OK_CANCEL_OPTION) == JOptionPane.OK_OPTION) {
                    for (int i = 0; i < res.importedCount; i++) app.addReturn(res.importedRecords[i]);
                    app.saveAll();
                    toast("Merged. This branch now has " + app.getReturnCount() + " returns.");
                }
            } catch (Exception ex) { fail("Import failed: " + ex.getMessage()); }
        }));

        JPanel holder = new JPanel(new BorderLayout());
        holder.setOpaque(false);
        holder.add(grid, BorderLayout.NORTH);
        return page("Reports", null, holder);
    }

    private JPanel actionCard(String title, String text, String button, final Runnable action) {
        JPanel card = Ui.card(new BorderLayout(0, 16));
        JPanel s = Ui.stack(6);
        Ui.add(s, Ui.heading(title));
        Ui.add(s, Ui.para(text, 170));
        card.add(s, BorderLayout.CENTER);
        JButton b = Ui.secondary(button);
        b.addActionListener(e -> action.run());
        JPanel r = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        r.setOpaque(false);
        r.add(b);
        card.add(r, BorderLayout.SOUTH);
        return card;
    }

    private void showText(String title, String text) {
        JTextArea a = new JTextArea(text);
        a.setEditable(false);
        a.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        a.setBorder(new EmptyBorder(12, 14, 12, 14));
        a.setCaretPosition(0);
        JScrollPane sp = new JScrollPane(a);
        sp.setPreferredSize(new Dimension(720, 480));
        JOptionPane.showMessageDialog(frame, sp, title, JOptionPane.PLAIN_MESSAGE);
    }

    // =====================================================================
    // ADMIN
    // =====================================================================

    private JComponent overviewPage() {
        int pens = 0, needles = 0, breaches = 0, counselled = 0;
        ReturnRecord[] arr = app.getReturns();
        for (int i = 0; i < app.getReturnCount(); i++) {
            pens += arr[i].getPenBodyCount();
            needles += arr[i].getNeedleCount();
            if (arr[i].isNeedleAttached()) breaches++;
            if (arr[i].isCounselled()) counselled++;
        }
        JPanel grid = new JPanel(new GridLayout(0, 4, 16, 16));
        grid.setOpaque(false);
        grid.add(stat("Returns", String.valueOf(app.getReturnCount())));
        grid.add(stat("Pens collected", String.valueOf(pens)));
        grid.add(stat("Needles secured", String.valueOf(needles)));
        grid.add(stat("Patients waiting", String.valueOf(countWaiting())));
        grid.add(stat("Needle-attached returns", String.valueOf(breaches)));
        grid.add(stat("Counselled", String.valueOf(counselled)));
        grid.add(stat("Pickups", String.valueOf(app.getPickupCount())));
        grid.add(stat("Incidents", String.valueOf(app.getIncidentCount())));
        JPanel holder = new JPanel(new BorderLayout());
        holder.setOpaque(false);
        holder.add(grid, BorderLayout.NORTH);
        return page("Overview", "Branch " + app.getBranchId(), holder);
    }

    private JPanel stat(String label, String value) {
        JPanel c = Ui.card(new BorderLayout(0, 4));
        JLabel v = new JLabel(value);
        v.setFont(Ui.bold(28));
        v.setForeground(Ui.INK);
        c.add(Ui.muted(label), BorderLayout.NORTH);
        c.add(v, BorderLayout.CENTER);
        return c;
    }

    private JComponent aiLogPage() {
        int[] n = new int[1];
        FileManager.AiLogEntry[] logs = app.getFileManager().loadAiLogs(n);
        String[] cols = {"Time", "Slip", "Asked about", "Reply"};
        Object[][] data = new Object[n[0]][];
        for (int i = 0; i < n[0]; i++) {
            FileManager.AiLogEntry e = logs[n[0] - 1 - i];
            data[i] = new Object[]{trimTime(e.timestamp), e.slipId, e.summary, e.reply.replace("\n", "  ")};
        }
        final JTable t = new JTable(new DefaultTableModel(data, cols) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        });
        Ui.styleTable(t);
        t.getColumnModel().getColumn(0).setPreferredWidth(150);
        t.getColumnModel().getColumn(1).setPreferredWidth(130);
        t.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override public void mouseClicked(java.awt.event.MouseEvent e) {
                if (e.getClickCount() == 2 && t.getSelectedRow() >= 0) {
                    int r = t.convertRowIndexToModel(t.getSelectedRow());
                    showText("AI log entry", "Time:  " + t.getModel().getValueAt(r, 0) + "\nSlip:  " + t.getModel().getValueAt(r, 1)
                            + "\n\nAsked about:\n" + t.getModel().getValueAt(r, 2) + "\n\nReply:\n"
                            + String.valueOf(t.getModel().getValueAt(r, 3)).replace("  ", "\n"));
                }
            }
        });
        JComponent body = n[0] == 0 ? emptyCard("No AI questions asked yet") : Ui.tableBox(t);
        return page("AI log", n[0] + " entries · double-click a row to read it", body);
    }

    private static String trimTime(String ts) {
        String t = ts.replace('T', ' ');
        return t.length() > 19 ? t.substring(0, 19) : t;
    }

    private JComponent systemPage() {
        JPanel s = Ui.stack(16);
        JPanel files = Ui.card(new BorderLayout(0, 10));
        files.add(Ui.heading("Data files"), BorderLayout.NORTH);
        StringBuilder sb = new StringBuilder();
        String[] integ = app.getFileManager().getDataFileIntegritySummary();
        for (int i = 0; i < integ.length; i++) sb.append(integ[i]).append("\n");
        int[] n = new int[1];
        app.getFileManager().loadCheckIns(n);
        sb.append("patient_checkins.txt: ").append(n[0]).append(" records");
        files.add(mono(sb.toString()), BorderLayout.CENTER);
        Ui.add(s, files);

        JPanel cfg = Ui.card(new BorderLayout(0, 10));
        cfg.add(Ui.heading("Settings (config.txt)"), BorderLayout.NORTH);
        StringBuilder c = new StringBuilder();
        String[] k = app.getFileManager().getConfigKeys();
        String[] v = app.getFileManager().getConfigValues();
        for (int i = 0; i < k.length; i++) {
            String val = v[i];
            if (k[i].toUpperCase().contains("KEY") && val.length() > 4) val = val.substring(0, 4) + "********";
            c.append(String.format("%-18s %s%n", k[i], val));
        }
        cfg.add(mono(c.toString()), BorderLayout.CENTER);
        Ui.add(s, cfg);
        return page("Data & settings", "Read-only. Edit config.txt to change settings.", Ui.scroll(s));
    }

    private JTextArea mono(String text) {
        JTextArea a = new JTextArea(text);
        a.setEditable(false);
        a.setOpaque(false);
        a.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        a.setForeground(Ui.INK);
        return a;
    }
}
