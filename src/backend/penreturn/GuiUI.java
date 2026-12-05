package penreturn;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.time.LocalDate;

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
    private static final int IDLE_MS = 5 * 60 * 1000; // spec 4.3: auto logout after 5 minutes idle
    private Timer idleTimer;
    private final java.awt.event.AWTEventListener idleListener = ev -> { if (idleTimer != null) idleTimer.restart(); };
    private String loginNotice = " ";
    private int summaryView; // bumped when a summary's page or report window is left: a late AI reply is then dropped

    private static final String[] REASONS = {"SIDE_EFFECTS", "DOSE_CHANGE", "EXPIRED", "NO_LONGER_NEEDED", "OTHER"};
    private static final String[] REASON_LABELS = {"Side effects", "Dose changed", "Expired", "No longer needed", "Other"};
    private static final String[] CONDITIONS = {"EMPTY", "PARTIAL", "UNOPENED"};
    private static final String[] CONDITION_LABELS = {"Empty", "Partly used", "Unopened"};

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
            server = new PatientServer(app, port);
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
        final JLabel error = new JLabel(loginNotice);
        loginNotice = " ";
        error.setForeground(Ui.DANGER);
        error.setFont(Ui.font(13));
        Ui.add(s, error);
        JButton go = Ui.primary("Sign in");
        go.setMaximumSize(new Dimension(Integer.MAX_VALUE, 42));
        Ui.add(s, go);
        card.add(s);

        Runnable submit = () -> {
            Staff st;
            try {
                st = app.login(id.getText().trim(), new String(pin.getPassword()));
            } catch (ValidationException ex) {
                error.setText(ex.getMessage() + ".");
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
        else show("pending");

        refreshTimer = new Timer(5000, e -> pollPending());
        refreshTimer.start();

        idleTimer = new Timer(IDLE_MS, e -> {
            for (Window w : Window.getWindows()) if (w != frame && w.isDisplayable()) w.dispose(); // close open dialogs
            loginNotice = "Signed out after 5 minutes without use.";
            SwingUtilities.invokeLater(this::signOut); // after the closed dialogs have returned
        });
        idleTimer.setRepeats(false);
        idleTimer.start();
        Toolkit.getDefaultToolkit().addAWTEventListener(idleListener, AWTEvent.MOUSE_EVENT_MASK
                | AWTEvent.MOUSE_MOTION_EVENT_MASK | AWTEvent.MOUSE_WHEEL_EVENT_MASK | AWTEvent.KEY_EVENT_MASK);
    }

    private void signOut() {
        if (refreshTimer != null) refreshTimer.stop();
        if (idleTimer != null) idleTimer.stop();
        idleTimer = null;
        Toolkit.getDefaultToolkit().removeAWTEventListener(idleListener);
        summaryView++;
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
                {"pending", "Pending visits"}, {"newreturn", "Walk-in return"}, {"containers", "Containers"},
                {"returns", "Returns"}, {"search", "Search"}, {"guide", "Patient guide"}};
        if (isManager()) return new String[][]{
                {"containers", "Containers"}, {"pickups", "Pickups"}, {"reports", "Reports"}, {"returns", "Returns"}, {"search", "Search"}};
        return new String[][]{ // pending visits are a pharmacist task (spec 4.4), so neither role sees them
                {"overview", "Overview"}, {"staff", "Staff"},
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
            JButton b = Ui.navButton(label, active, "pending".equals(key) && waiting > 0 ? String.valueOf(waiting) : null);
            b.addActionListener(e -> show(key));
            Ui.add(nav, b);
        }
        nav.revalidate();
        nav.repaint();
    }

    private void show(String page) { show(page, null); }

    private void show(String page, PendingReturn fromPending) {
        currentPage = page;
        summaryView++;
        JComponent body;
        synchronized (app) { // the web server may be changing the same data; building a page opens no dialog
        switch (page) {
            case "pending": body = pendingPage(); break;
            case "newreturn": body = newReturnPage(fromPending); break;
            case "containers": body = containersPage(); break;
            case "pickups": body = pickupsPage(); break;
            case "returns": body = returnsPage(); break;
            case "search": body = searchPage(); break;
            case "guide": body = guidePage(); break;
            case "reports": body = reportsPage(); break;
            case "overview": body = overviewPage(); break;
            case "ailog": body = aiLogPage(); break;
            case "staff": body = staffPage(); break;
            default: body = systemPage();
        }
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
        if (staff == null) return;
        JOptionPane.showMessageDialog(frame, msg, "PenReturn", JOptionPane.INFORMATION_MESSAGE);
    }

    private void fail(String msg) {
        if (staff == null) return;
        JOptionPane.showMessageDialog(frame, msg, "PenReturn", JOptionPane.WARNING_MESSAGE);
    }

    // =====================================================================
    // PENDING VISITS (entered by the patient on the pharmacy screen)
    // =====================================================================

    private static String today() { return LocalDate.now().toString(); }

    private int countWaiting() {
        int[] n = new int[1];
        app.getFileManager().loadPending(n, today());
        return n[0];
    }

    private void pollPending() {
        if (staff == null) return;
        int w = countWaiting();
        if (w != lastWaitingCount) {
            boolean grew = lastWaitingCount >= 0 && w > lastWaitingCount;
            lastWaitingCount = w;
            if ("pending".equals(currentPage)) show("pending");
            else buildNav();
            if (grew) Toolkit.getDefaultToolkit().beep();
        }
    }

    private static final String[] PENDING_COLS = {"No.", "Language", "Groups", "Pens", "Loose needles"};

    private JComponent pendingPage() {
        int[] n = new int[1];
        final PendingReturn[] rows = app.getFileManager().loadPending(n, today());
        lastWaitingCount = rows.length;

        Object[][] data = new Object[rows.length][];
        for (int i = 0; i < rows.length; i++) {
            PendingReturn p = rows[i];
            int pens = 0;
            for (int g = 0; g < p.getGroupCount(); g++) pens += p.getGroup(g).penCount;
            data[i] = new Object[]{p.getVisitNo(), langLabel(p.getLanguage()),
                    p.isNeedleOnly() ? "Needles only" : String.valueOf(p.getGroupCount()), pens, p.getLooseNeedles()};
        }
        final JTable table = new JTable(new DefaultTableModel(data, PENDING_COLS) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        });
        Ui.styleTable(table);
        table.setRowHeight(44);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);

        final JPanel detail = Ui.card(new BorderLayout());
        detail.add(Ui.muted("Select a visit to see what the patient entered."), BorderLayout.NORTH);
        final JButton start = Ui.primary("Start return");
        final JButton cancel = Ui.danger("Cancel visit");
        start.setEnabled(false);
        cancel.setEnabled(false);

        table.getSelectionModel().addListSelectionListener(e -> {
            if (e.getValueIsAdjusting()) return;
            int r = selectedModelRow(table);
            if (r < 0) { start.setEnabled(false); cancel.setEnabled(false); return; }
            fillPendingDetail(detail, rows[r]);
            start.setEnabled(true);
            cancel.setEnabled(true);
        });
        start.addActionListener(e -> {
            int r = selectedModelRow(table);
            if (r >= 0) show("newreturn", rows[r]);
        });
        cancel.addActionListener(e -> {
            int r = selectedModelRow(table);
            if (r < 0) return;
            if (JOptionPane.showConfirmDialog(frame, "Cancel visit " + rows[r].getVisitNo() + "? It will be deleted.",
                    "Cancel visit", JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
            try { app.cancelVisit(staff, rows[r].getVisitNo(), LocalDate.now()); }
            catch (ValidationException ex) { fail(ex.getMessage()); }
            show("pending");
        });

        JPanel body = new JPanel(new BorderLayout(18, 0));
        body.setOpaque(false);
        body.add(new JScrollPane(table), BorderLayout.CENTER);
        detail.setPreferredSize(new Dimension(330, 100));
        body.add(detail, BorderLayout.EAST);
        return page("Pending visits", rows.length + " waiting today. Patients enter these on the pharmacy screen.", body, cancel, start);
    }

    /** Selected row as a model index (the table can be sorted), or -1. */
    private static int selectedModelRow(JTable t) {
        int v = t.getSelectedRow();
        return v < 0 ? -1 : t.convertRowIndexToModel(v);
    }

    private void fillPendingDetail(JPanel detail, PendingReturn p) {
        detail.removeAll();
        JPanel s = Ui.stack(8);
        Ui.add(s, Ui.heading("Visit " + p.getVisitNo()));
        Ui.add(s, Ui.muted(langLabel(p.getLanguage()) + " · " + p.getLooseNeedles() + " loose needle(s)"));
        if (p.isNeedleOnly()) {
            Ui.add(s, Ui.para("Needles only, no pens.", 290));
        }
        LocalDate day = LocalDate.now();
        for (int i = 0; i < p.getGroupCount(); i++) {
            PendingReturn.Group g = p.getGroup(i);
            String needle = "YES".equals(g.needle) ? "needle attached" : "NO".equals(g.needle) ? "no needle attached" : "not sure about the needle";
            String exp = "NONE".equals(g.expiryMonth) ? "" : " · expiry " + ("UNREADABLE".equals(g.expiryMonth) ? "unreadable" : g.expiryMonth);
            Ui.add(s, Ui.para("Group " + (i + 1) + ": " + g.penCount + " pen(s) · " + conditionLabel(g.condition) + exp
                    + " · " + reasonLabel(g.reason) + " · " + needle, 290));
        }
        detail.add(s, BorderLayout.NORTH);
        detail.revalidate();
        detail.repaint();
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
    // COMPLETE A VISIT (a pending visit, or a walk-in the pharmacist builds)
    // Nothing is sealed or saved until "Complete return" and the replacement confirmation.
    // =====================================================================

    private static PendingReturn copyVisit(PendingReturn from) {
        PendingReturn v = new PendingReturn(from == null ? "en" : from.getLanguage(), from == null ? 0 : from.getLooseNeedles());
        if (from == null) return v;
        v.setVisit(from.getVisitNo(), from.getDate());
        v.walkIn = from.walkIn;
        for (int i = 0; i < from.getGroupCount(); i++) {
            PendingReturn.Group g = from.getGroup(i);
            try { v.addGroup(new PendingReturn.Group(g.needle, g.penCount, g.condition, g.expiryMonth, g.reason)); }
            catch (ValidationException ignored) { /* a saved visit already has at most 5 groups */ }
        }
        return v;
    }

    private static String groupText(int i, PendingReturn.Group g) {
        String needle = "YES".equals(g.needle) ? "needle attached" : "NO".equals(g.needle) ? "no needle attached" : "not sure about the needle";
        String exp = "NONE".equals(g.expiryMonth) ? "" : " · expiry " + ("UNREADABLE".equals(g.expiryMonth) ? "unreadable" : g.expiryMonth);
        return "Group " + (i + 1) + ": " + g.penCount + " pen(s) · " + conditionLabel(g.condition) + exp + " · " + reasonLabel(g.reason) + " · " + needle;
    }

    /** Asks for one group of pens; null if cancelled or incomplete. */
    private PendingReturn.Group groupDialog(PendingReturn.Group g) {
        final Ui.Choice needle = new Ui.Choice(new String[]{"YES", "NO", "UNSURE"}, new String[]{"Needle attached", "No needle", "Not sure"});
        final JSpinner pens = Ui.number(g != null ? g.penCount : 1, 1, PendingReturn.MAX_PENS);
        final Ui.Choice cond = new Ui.Choice(CONDITIONS, CONDITION_LABELS);
        final Ui.Choice reason = new Ui.Choice(REASONS, REASON_LABELS);
        final JTextField month = Ui.field(8);
        final JCheckBox unreadable = new JCheckBox("Cannot read the expiry date");
        unreadable.setOpaque(false);
        if (g != null) {
            needle.setValue(g.needle);
            cond.setValue(g.condition);
            reason.setValue(g.reason);
            if ("UNREADABLE".equals(g.expiryMonth)) unreadable.setSelected(true);
            else if (!"NONE".equals(g.expiryMonth)) month.setText(g.expiryMonth);
        }
        JPanel p = Ui.stack(10);
        Ui.add(p, Ui.labelled("Needle still attached?", needle));
        Ui.add(p, Ui.labelled("Pens in this group", pens));
        Ui.add(p, Ui.labelled("Condition", cond));
        Ui.add(p, Ui.labelled("Expiry month (YYYY-MM, not needed for empty pens)", month));
        Ui.add(p, unreadable);
        Ui.add(p, Ui.labelled("Why are they returned?", reason));
        if (JOptionPane.showConfirmDialog(frame, p, g == null ? "Add group" : "Change group", JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) return null;
        if (needle.getValue() == null || cond.getValue() == null || reason.getValue() == null) {
            fail("Answer the needle question, the condition and the reason.");
            return null;
        }
        String exp = "EMPTY".equals(cond.getValue()) ? "NONE" : unreadable.isSelected() ? "UNREADABLE" : month.getText().trim();
        return new PendingReturn.Group(needle.getValue(), (Integer) pens.getValue(), cond.getValue(), exp, reason.getValue());
    }

    private JComponent newReturnPage(final PendingReturn from) {
        final boolean walkIn = from == null;
        final PendingReturn visit = copyVisit(from);
        final JPanel form = Ui.stack(16);

        if (walkIn) {
            Ui.add(form, Ui.notice("Walk-in return", "Add the pens and loose needles the patient brought. The visit number is given at counselling or completion.",
                    Ui.ACCENT_DARK, Ui.ACCENT_SOFT));
        } else {
            Ui.add(form, Ui.notice("Pending visit " + visit.getVisitNo(),
                    "Entered by the patient on the pharmacy screen. Check every answer with the patient and correct anything that is wrong.",
                    Ui.ACCENT_DARK, Ui.ACCENT_SOFT));
        }

        // 1. What is returned
        JPanel what = Ui.card(new BorderLayout());
        JPanel ws = Ui.stack(12);
        Ui.add(ws, Ui.heading("1  What is returned"));
        final JSpinner loose = Ui.number(visit.getLooseNeedles(), 0, PendingReturn.MAX_NEEDLES);
        Ui.add(ws, Ui.labelled("Loose needles", loose));
        final JPanel groupsBox = Ui.stack(8);
        Ui.add(ws, groupsBox);
        final JButton addGroup = Ui.secondary("Add group of pens");
        Ui.add(ws, addGroup);
        final JLabel preview = new JLabel(" ");
        Ui.add(ws, preview);
        what.add(ws);
        Ui.add(form, what);

        // 2. Safety checks (ticked by hand)
        JPanel safety = Ui.card(new BorderLayout());
        JPanel ss = Ui.stack(8);
        Ui.add(ss, Ui.heading("2  Safety checks"));
        final JCheckBox tRemoved = new JCheckBox("Needles removed from the pens");
        final JCheckBox tInSharps = new JCheckBox("Needles put in the rigid sharps container");
        final JCheckBox tBagged = new JCheckBox("Pen bodies bagged and dry");
        final JCheckBox tWhole = new JCheckBox("Whole pen with needle put in the rigid sharps container");
        final JCheckBox tLook = new JCheckBox("Pharmacist visual inspection done");
        final JCheckBox[] ticks = {tRemoved, tInSharps, tBagged, tWhole, tLook};
        for (int i = 0; i < ticks.length; i++) { ticks[i].setOpaque(false); Ui.add(ss, ticks[i]); }
        final JPanel attachedBox = Ui.stack(8);
        Ui.add(attachedBox, Ui.notice("Never refuse: whole pen goes to sharps",
                "Accept the return. The whole pen with its needle goes into the sharps container and an incident is recorded.",
                Ui.DANGER, Ui.DANGER_SOFT));
        final JTextArea incident = Ui.area(2);
        Ui.add(attachedBox, Ui.labelled("Incident note (optional, max 140 characters). Do not enter names or personal details.", new JScrollPane(incident)));
        Ui.add(ss, attachedBox);
        safety.add(ss);
        Ui.add(form, safety);

        // 3. Counselling
        JPanel counsel = Ui.card(new BorderLayout());
        JPanel cs = Ui.stack(12);
        Ui.add(cs, Ui.heading("3  Counselling"));
        final JPanel referral = Ui.stack(8);
        Ui.add(referral, Ui.notice("Refer to prescriber",
                "Side effects: refer the patient to their prescribing clinician. Do not advise changing, skipping or stopping doses.",
                Ui.WARN, Ui.WARN_SOFT));
        final JCheckBox notice = new JCheckBox("I have read the notice and will refer the patient");
        notice.setOpaque(false);
        Ui.add(referral, notice);
        Ui.add(cs, referral);
        final JCheckBox counselled = new JCheckBox("I counselled the patient");
        counselled.setOpaque(false);
        Ui.add(cs, counselled);
        final JButton ask = Ui.secondary("Suggest 3 questions");
        final JLabel aiOut = Ui.para("", 560);
        final boolean[] aiUsed = {false};
        Ui.add(cs, ask);
        Ui.add(cs, aiOut);
        counsel.add(cs);
        Ui.add(form, counsel);

        // 4. Complete: the last step, at the bottom of the page
        final JButton save = Ui.primary("Complete return");
        final JLabel next = Ui.muted(" ");
        JPanel finish = Ui.card(new BorderLayout());
        JPanel fs = Ui.stack(8);
        Ui.add(fs, Ui.heading("4  Complete"));
        Ui.add(fs, next);
        JPanel saveRow = Ui.row(8);
        saveRow.add(save);
        Ui.add(fs, saveRow);
        finish.add(fs);
        Ui.add(form, finish);

        // The steps open in order. Java still checks everything again on completion.
        final SafetyChecks[] needed = {null}; // null until step 1 can be saved
        final boolean[] asking = {false};
        final int[] drawn = {0}; // raised on every change to step 1: an AI answer belongs to one version
        final Runnable gate = () -> {
            SafetyChecks need = needed[0];
            boolean one = need != null;
            tRemoved.setEnabled(one && need.needlesRemoved);
            tInSharps.setEnabled(one && need.needlesInSharps);
            tBagged.setEnabled(one && need.penBodiesBagged);
            tWhole.setEnabled(one && need.wholePenInSharps);
            tLook.setEnabled(one);
            incident.setEnabled(one);
            String missing = one ? ticked(ticks).firstMissing(need) : null;
            boolean two = one && missing == null;
            counselled.setEnabled(two);
            notice.setEnabled(two);
            ask.setEnabled(two && !asking[0]);
            boolean three = two && (!referral.isVisible() || notice.isSelected());
            save.setEnabled(three);
            next.setText(!one ? "Finish step 1: what is returned." : !two ? "Finish step 2. " + missing
                    : !three ? "Finish step 3: read the referral notice and tick it." : "All steps done.");
        };
        for (int i = 0; i < ticks.length; i++) ticks[i].addItemListener(e -> gate.run());
        notice.addItemListener(e -> gate.run());

        // Redraws the group list, the bin preview and which ticks apply.
        final Runnable[] refresh = new Runnable[1];
        refresh[0] = () -> {
            visit.setLooseNeedles((Integer) loose.getValue());
            groupsBox.removeAll();
            boolean sideEffects = false;
            for (int i = 0; i < visit.getGroupCount(); i++) {
                final int idx = i;
                final PendingReturn.Group g = visit.getGroup(i);
                if ("SIDE_EFFECTS".equals(g.reason)) sideEffects = true;
                JButton edit = Ui.secondary("Change");
                edit.addActionListener(e -> {
                    PendingReturn.Group n = groupDialog(g);
                    if (n == null) return;
                    g.needle = n.needle; g.penCount = n.penCount; g.condition = n.condition; g.expiryMonth = n.expiryMonth; g.reason = n.reason;
                    refresh[0].run();
                });
                JButton del = Ui.danger("Remove");
                del.addActionListener(e -> { visit.removeGroup(idx); refresh[0].run(); });
                JPanel row = Ui.row(8);
                row.add(edit);
                row.add(del);
                Ui.add(groupsBox, Ui.spread(Ui.para(groupText(i, g), 480), row));
            }
            addGroup.setEnabled(visit.getGroupCount() < PendingReturn.MAX_GROUPS);
            referral.setVisible(sideEffects);

            SafetyChecks need = null;
            String text;
            boolean attached = false;
            try {
                VisitPlan plan = app.previewVisit(staff, visit, LocalDate.now());
                need = SafetyChecks.required(plan.records);
                StringBuilder sb = new StringBuilder("<b>Bin cards</b><br>");
                for (int i = 0; i < plan.records.length; i++) {
                    BuiltRecord b = plan.records[i];
                    if (b.needleAttached) attached = true;
                    sb.append("Record ").append(i + 1).append(": sharps ").append(b.sharpsItems()).append(" to ")
                      .append(plan.sharpsIds[i] != null ? plan.sharpsIds[i] : "none").append(", pen bodies ").append(b.penBodyItems())
                      .append(" to ").append(plan.penBodyIds[i] != null ? plan.penBodyIds[i] : "none")
                      .append(", wastage ").append(Ui.esc(Ui.cap(b.wastage))).append("<br>");
                }
                for (int i = 0; i < plan.replacements.length; i++) {
                    VisitPlan.Replacement r = plan.replacements[i];
                    sb.append("<b>").append(Ui.esc(r.oldId != null ? r.oldId : "No container")).append(" can't fit these items. Replace it with ")
                      .append(Ui.esc(r.newId)).append(", then confirm.</b><br>");
                }
                text = "<html><div style='width:560px'>" + sb + "</div></html>";
                preview.setForeground(Ui.INK);
            } catch (ValidationException e) {
                text = "<html><div style='width:560px'>" + Ui.esc(e.getMessage()) + (e.getGroup() >= 0 ? " (group " + (e.getGroup() + 1) + ")" : "") + "</div></html>";
                preview.setForeground(Ui.DANGER);
            } catch (ContainerFullException e) {
                text = "<html><div style='width:560px'>" + Ui.esc(e.getMessage()) + "</div></html>";
                preview.setForeground(Ui.DANGER);
            }
            preview.setText(text);
            attachedBox.setVisible(attached);
            needed[0] = need;
            // what was returned changed (or is being drawn): the later steps are ticked again
            for (int i = 0; i < ticks.length; i++) ticks[i].setSelected(false);
            notice.setSelected(false);
            drawn[0]++;
            counselled.setSelected(false);
            aiUsed[0] = false;
            aiOut.setText("");
            gate.run();
            form.revalidate();
            form.repaint();
        };
        loose.addChangeListener(e -> refresh[0].run());
        addGroup.addActionListener(e -> {
            PendingReturn.Group n = groupDialog(null);
            if (n == null) return;
            try { visit.addGroup(n); } catch (ValidationException ex) { fail(ex.getMessage()); }
            refresh[0].run();
        });
        refresh[0].run();

        ask.addActionListener(e -> {
            final PendingReturn asked = copyVisit(visit); // the form may change while the AI answers
            final int mine = drawn[0];
            asking[0] = true;
            ask.setEnabled(false);
            aiOut.setText("Asking the AI assistant\u2026");
            new SwingWorker<PenReturnApp.Counselling, Void>() {
                @Override protected PenReturnApp.Counselling doInBackground() throws ValidationException {
                    return app.counselVisit(staff, asked, LocalDate.now());
                }
                @Override protected void done() {
                    try {
                        PenReturnApp.Counselling c = get();
                        if (mine == drawn[0]) {
                            aiOut.setText(counsellingHtml(c, asked.isNeedleOnly(), 560));
                            aiUsed[0] = c.fromAi;
                            if (c.fromAi && counselled.isEnabled()) counselled.setSelected(true);
                        }
                    } catch (Exception ex) {
                        if (mine == drawn[0]) aiOut.setText(counsellingError(ex, 560));
                    }
                    asking[0] = false;
                    gate.run();
                }
            }.execute();
        });

        save.addActionListener(e -> {
            SafetyChecks sc = ticked(ticks);
            boolean hasAttached = false; // the note box is hidden otherwise: ignore anything left in it
            for (int i = 0; i < visit.getGroupCount(); i++) if ("YES".equals(visit.getGroup(i).needle)) hasAttached = true;
            completeFromPage(visit, sc, notice.isSelected(), counselled.isSelected(), aiUsed[0] && counselled.isSelected(),
                    hasAttached ? incident.getText() : "");
        });
        JButton back = Ui.secondary(walkIn ? "Clear" : "Back");
        back.addActionListener(e -> show(walkIn ? "newreturn" : "pending"));
        JButton cancel = Ui.danger("Cancel visit");
        cancel.setVisible(!walkIn);
        cancel.addActionListener(e -> {
            if (JOptionPane.showConfirmDialog(frame, "Cancel visit " + visit.getVisitNo() + "? It will be deleted.",
                    "Cancel visit", JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
            try {
                app.cancelVisit(staff, visit.getVisitNo(), LocalDate.now());
                show("pending");
            } catch (ValidationException ex) {
                fail(ex.getMessage());
            }
        });

        JPanel wrap = new JPanel(new BorderLayout());
        wrap.setOpaque(false);
        JPanel limit = new JPanel(new BorderLayout());
        limit.setOpaque(false);
        limit.add(form, BorderLayout.NORTH);
        limit.setMaximumSize(new Dimension(760, Integer.MAX_VALUE));
        wrap.add(limit, BorderLayout.WEST);
        JScrollPane sp = Ui.scroll(wrap);
        return page(walkIn ? "Walk-in return" : "Visit " + visit.getVisitNo(),
                "Work through steps 1 to 4 in order.", sp, back, cancel);
    }

    /** The ticks in page order: removed, in sharps, bagged, whole pen, visual inspection. */
    private static SafetyChecks ticked(JCheckBox[] t) {
        SafetyChecks sc = new SafetyChecks();
        sc.needlesRemoved = t[0].isSelected();
        sc.needlesInSharps = t[1].isSelected();
        sc.penBodiesBagged = t[2].isSelected();
        sc.wholePenInSharps = t[3].isSelected();
        sc.visualInspection = t[4].isSelected();
        return sc;
    }

    private void completeFromPage(PendingReturn visit, SafetyChecks checks, boolean notice, boolean counselled,
                                  boolean aiUsed, String incidentNote) {
        boolean walkIn = visit.getVisitNo().isEmpty();
        try {
            // The web server shares the app's lock, so the confirmer never opens a dialog: a first try is
            // declined, the question is asked here (no lock held), then the visit is completed with that answer.
            final VisitPlan[] asked = new VisitPlan[1];
            String confirmed = null;
            VisitResult res;
            while (true) {
                final String ok = confirmed;
                try {
                    res = app.completeVisit(visit, staff, LocalDate.now(), checks, notice, counselled, aiUsed, incidentNote,
                            plan -> { asked[0] = plan; return replacementText(plan).equals(ok); });
                    break;
                } catch (ValidationException ex) {
                    if (!"replacement_declined".equals(ex.getCode())) throw ex;
                    confirmed = replacementText(asked[0]);
                    if (JOptionPane.showConfirmDialog(frame, confirmed, "Replace container", JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION
                            || staff == null) throw ex;
                }
            }
            StringBuilder sb = new StringBuilder("Visit completed" + (res.visitNo != null ? " (" + res.visitNo + ")" : "") + ".\n");
            for (int i = 0; i < res.records.length; i++) {
                ReturnRecord r = res.records[i];
                sb.append(r.getSlipId()).append(" · sharps ").append(r.getSharpsContainerId()).append(" · pen bodies ")
                  .append(r.getPenBodyContainerId()).append(" · ").append(Ui.cap(r.getWastageCategory())).append("\n");
            }
            toast(sb.toString());
            show(walkIn ? "newreturn" : "pending");
        } catch (SafetyGateException ex) {
            fail("Safety check: " + ex.getMessage());
        } catch (ValidationException | ContainerFullException ex) {
            fail(ex.getMessage());
        } catch (java.io.IOException ex) {
            fail("Could not save. " + ex.getMessage());
        } catch (RuntimeException ex) {
            fail("Something went wrong: " + ex.getMessage() + "\nCheck the returns list before trying again.");
        }
    }

    private static String replacementText(VisitPlan plan) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < plan.replacements.length; i++) {
            VisitPlan.Replacement r = plan.replacements[i];
            sb.append("Container ").append(r.oldId != null ? r.oldId : "(none)").append(" can't fit these items. Replace it with ")
              .append(r.newId).append(".\n");
        }
        return sb.append("Replace, then complete the visit?").toString();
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
                        try {
                            app.sealContainer(staff, c.getContainerId(), LocalDate.now().toString());
                        } catch (ValidationException | ContainerFullException | java.io.IOException ex) {
                            fail("The container was not sealed: " + ex.getMessage());
                            return;
                        }
                        show("containers");
                    }
                });
                acts.add(seal);
            }
            if (isManager() && "SEALED".equalsIgnoreCase(c.getStatus())) {
                JButton pick = Ui.primary("Record pickup");
                pick.addActionListener(e -> recordPickup(c.getContainerId()));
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
        return page("Containers", "Fill level of each bin. Seal a bin when it is full.", Ui.scroll(holder));
    }

    // =====================================================================
    // PICKUPS (spec M3, M4)
    // =====================================================================

    /** Pickup form, then a "cannot be undone" confirm, then the manifest. A refused entry keeps the form. */
    private void recordPickup(String preselected) {
        CollectionContainer[] sealed = app.sealedContainers();
        if (sealed.length == 0) { fail("There are no sealed containers to pick up."); return; }
        JCheckBox[] boxes = new JCheckBox[sealed.length];
        JPanel list = Ui.stack(4);
        for (int i = 0; i < sealed.length; i++) {
            CollectionContainer c = sealed[i];
            boxes[i] = new JCheckBox(c.getContainerId() + " · " + (c instanceof SharpsContainer ? "Sharps" : "Pen bodies")
                    + " · " + c.getCurrentCount() + " items · sealed " + c.getSealedDate(), c.getContainerId().equals(preselected));
            boxes[i].setOpaque(false);
            Ui.add(list, boxes[i]);
        }
        JScrollPane listScroll = new JScrollPane(list);
        listScroll.setPreferredSize(new Dimension(460, 180));
        JTextField date = Ui.field(10);
        date.setText(today());
        JComboBox<String> contractor = new JComboBox<>(app.contractorNames());
        contractor.setEditable(true);
        contractor.setSelectedItem("");
        JPanel form = Ui.stack(10);
        Ui.add(form, Ui.labelled("Sealed containers (one type only)", listScroll));
        Ui.add(form, Ui.labelled("Pickup date (yyyy-MM-dd)", date));
        Ui.add(form, Ui.labelled("Contractor (pick an earlier name or type one)", contractor));
        while (JOptionPane.showConfirmDialog(frame, form, "Record pickup", JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.PLAIN_MESSAGE) == JOptionPane.OK_OPTION) {
            int n = 0;
            for (int i = 0; i < boxes.length; i++) if (boxes[i].isSelected()) n++;
            if (n == 0) { fail("Select at least one sealed container."); continue; }
            String[] ids = new String[n];
            n = 0;
            for (int i = 0; i < boxes.length; i++) if (boxes[i].isSelected()) ids[n++] = sealed[i].getContainerId();
            Object typed = contractor.getEditor().getItem();
            String who = typed == null ? "" : typed.toString();
            if (JOptionPane.showConfirmDialog(frame, "Record pickup of " + String.join(", ", ids) + " on " + date.getText().trim()
                    + " by " + who.trim() + "?\nThis cannot be undone.", "Confirm pickup", JOptionPane.YES_NO_OPTION,
                    JOptionPane.WARNING_MESSAGE) != JOptionPane.YES_OPTION) continue;
            try {
                ManifestReport m = app.recordPickup(ids, date.getText(), who, staff, LocalDate.now());
                showText("Pickup manifest " + m.getManifestId(), m.generate());
                show(currentPage);
                return;
            } catch (Exception ex) {
                fail("Pickup not recorded: " + (ex.getMessage() == null ? ex.toString() : ex.getMessage()));
            }
        }
    }

    private JComponent pickupsPage() {
        PickupRecord[][] history;
        try { history = app.pickupHistory(staff); }
        catch (ValidationException ex) { return page("Pickups", null, emptyCard(ex.getMessage())); }
        Object[][] data = new Object[history.length][];
        for (int i = 0; i < history.length; i++) {
            PickupRecord first = history[i][0];
            StringBuilder ids = new StringBuilder();
            int total = 0;
            for (int j = 0; j < history[i].length; j++) {
                if (j > 0) ids.append(", ");
                ids.append(history[i][j].getContainerId());
                total += history[i][j].getItemCount();
            }
            data[i] = new Object[]{first.getManifestId(), first.getDate(), Ui.cap(first.getType()), first.getContractor(), ids.toString(), total};
        }
        final JTable t = new JTable(new DefaultTableModel(data, new String[]{"Manifest", "Date", "Type", "Contractor", "Containers", "Items"}) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        });
        Ui.styleTable(t);
        JButton view = Ui.secondary("View manifest");
        view.addActionListener(e -> {
            int row = selectedModelRow(t);
            if (row < 0) { fail("Select a manifest in the table first."); return; }
            String id = (String) t.getModel().getValueAt(row, 0);
            try {
                showText("Manifest " + id, app.manifestText(staff, id));
            } catch (Exception ex) {
                fail("Could not open the manifest: " + ex.getMessage());
            }
        });
        JButton record = Ui.primary("Record pickup");
        record.addActionListener(e -> recordPickup((String) null));
        JComponent body = history.length == 0 ? emptyCard("No pickups recorded yet") : Ui.tableBox(t);
        return page("Pickups", "Contractor pickups, newest first.", body, view, record);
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

    // =====================================================================
    // SEARCH AND VOID (spec 5.5, 5.6)
    // =====================================================================

    private JComponent searchPage() {
        final JTextField slip = Ui.field(14), from = Ui.field(10), to = Ui.field(10);
        final JComboBox<String> reason = new JComboBox<>(new String[]{"", "SIDE_EFFECTS", "DOSE_CHANGE", "EXPIRED", "NO_LONGER_NEEDED", "OTHER"});
        final JLabel info = Ui.muted("Fill in any of the boxes, then press Search. Dates are yyyy-MM-dd; one date alone means that day.");
        final DefaultTableModel model = new DefaultTableModel(new Object[0][], new String[]{"Slip", "Date", "Reason", "Condition", "Expiry", "Pens", "Needles", "Voided"}) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        final JTable table = new JTable(model);
        Ui.styleTable(table);
        final int[] pageNo = {0};
        final JButton prev = Ui.secondary("Previous"), next = Ui.secondary("Next"), open = Ui.primary("Open selected");
        final String[] filter = new String[4]; // as they were when Search was pressed
        final Runnable run = () -> {
            try {
                SearchPage sp = app.searchReturns(staff, filter[0], filter[1], filter[2], filter[3], pageNo[0]);
                pageNo[0] = sp.page;
                model.setRowCount(0);
                for (int i = 0; i < sp.rows.length; i++) {
                    ReturnRecord r = sp.rows[i];
                    model.addRow(new Object[]{r.getSlipId(), r.getDate(), r.getReason(), r.getCondition(), r.getExpiry(),
                            r.getPenBodyCount(), r.getNeedleCount(), r.isVoided() ? "Voided" : ""});
                }
                info.setText(sp.total == 0 ? sp.message : sp.total + " found. Page " + (sp.page + 1) + " of " + sp.pageCount + ".");
                prev.setEnabled(sp.page > 0);
                next.setEnabled(sp.page + 1 < sp.pageCount);
            } catch (Exception ex) {
                model.setRowCount(0); // no stale rows or paging for a refused search
                info.setText(" ");
                prev.setEnabled(false);
                next.setEnabled(false);
                fail(ex.getMessage() == null ? ex.toString() : ex.getMessage());
            }
        };
        JButton go = Ui.primary("Search");
        go.addActionListener(e -> {
            filter[0] = slip.getText();
            filter[1] = from.getText();
            filter[2] = to.getText();
            filter[3] = (String) reason.getSelectedItem();
            pageNo[0] = 0;
            run.run();
        });
        prev.setEnabled(false);
        next.setEnabled(false);
        prev.addActionListener(e -> { pageNo[0]--; run.run(); });
        next.addActionListener(e -> { pageNo[0]++; run.run(); });
        open.addActionListener(e -> {
            int row = table.getSelectedRow();
            if (row < 0) { fail("Select a return in the table first."); return; }
            returnDetailDialog((String) model.getValueAt(table.convertRowIndexToModel(row), 0), run);
        });
        JPanel form = Ui.row(12);
        form.add(Ui.labelled("Slip ID or number", slip));
        form.add(Ui.labelled("From date", from));
        form.add(Ui.labelled("To date (optional)", to));
        form.add(Ui.labelled("Reason", reason));
        form.add(go);
        JPanel foot = Ui.row(8);
        foot.add(prev);
        foot.add(next);
        foot.add(open);
        JPanel top = Ui.stack(8);
        Ui.add(top, form);
        Ui.add(top, info);
        JPanel body = new JPanel(new BorderLayout(0, 12));
        body.setOpaque(false);
        body.add(top, BorderLayout.NORTH);
        body.add(Ui.tableBox(table), BorderLayout.CENTER);
        body.add(foot, BorderLayout.SOUTH);
        return page("Search returns", null, body);
    }

    /** Detail of one return; a pharmacist also gets a Void button (cause prompt, then confirm). */
    private void returnDetailDialog(String slipId, Runnable refresh) {
        try {
            ReturnDetail d = app.returnDetail(staff, slipId);
            StringBuilder sb = new StringBuilder();
            String[] lines = d.fieldLines();
            for (int i = 0; i < lines.length; i++) sb.append(lines[i]).append('\n');
            sb.append("\nIncidents (").append(d.incidents.length).append("):\n");
            for (int i = 0; i < d.incidents.length; i++) {
                IncidentRecord n = d.incidents[i];
                sb.append("  ").append(n.getIncidentId()).append(" | ").append(n.getDate()).append(" | ").append(n.getType())
                  .append(" | ").append(n.getStaffId()).append(" | ").append(n.getNote()).append('\n');
            }
            JTextArea a = new JTextArea(sb.toString());
            a.setEditable(false);
            a.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
            a.setBorder(new EmptyBorder(12, 14, 12, 14));
            a.setCaretPosition(0);
            JScrollPane sp = new JScrollPane(a);
            sp.setPreferredSize(new Dimension(640, 420));
            boolean canVoid = isPharmacist() && !d.record.isVoided();
            Object[] buttons = canVoid ? new Object[]{"Void this return", "Close"} : new Object[]{"Close"};
            int pick = JOptionPane.showOptionDialog(frame, sp, "Return " + slipId, JOptionPane.DEFAULT_OPTION,
                    JOptionPane.PLAIN_MESSAGE, null, buttons, buttons[buttons.length - 1]);
            if (canVoid && pick == 0) voidFromDialog(slipId, refresh);
        } catch (Exception ex) {
            fail(ex.getMessage() == null ? ex.toString() : ex.getMessage());
        }
    }

    private void voidFromDialog(String slipId, Runnable refresh) {
        JTextField cause = Ui.field(30);
        if (JOptionPane.showConfirmDialog(frame, Ui.labelled("Cause of the void (required, max 140 characters)", cause),
                "Void " + slipId, JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) return;
        if (JOptionPane.showConfirmDialog(frame, "Void " + slipId + "? Its items leave the bins and this cannot be undone.",
                "Confirm void", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE) != JOptionPane.YES_OPTION) return;
        try {
            app.voidReturn(slipId, staff, cause.getText(), LocalDate.now());
            toast(slipId + " is voided.");
            refresh.run();
        } catch (Exception ex) {
            fail("Not voided: " + (ex.getMessage() == null ? ex.toString() : ex.getMessage()));
        }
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
    // COUNSELLING OUTPUT
    // =====================================================================

    private static String counsellingHtml(PenReturnApp.Counselling c, boolean needleOnly, int width) {
        StringBuilder sb = new StringBuilder(c.fromAi ? "<b>Suggested questions</b><br>"
                : needleOnly ? "<b>Needles only, use the standard checklist</b><br>" : "<b>AI unavailable, use the standard checklist</b><br>");
        for (int i = 0; i < c.lines.length; i++) sb.append(Ui.esc(c.lines[i])).append("<br>");
        if (!c.warning.isEmpty()) sb.append(Ui.esc(c.warning));
        return "<html><div style='width:" + width + "px'>" + sb + "</div></html>";
    }

    private static String counsellingError(Exception ex, int width) {
        Throwable t = ex.getCause() != null ? ex.getCause() : ex;
        return "<html><div style='width:" + width + "px'>Could not get questions: " + Ui.esc(String.valueOf(t.getMessage())) + "</div></html>";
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

        grid.add(actionCard("Monthly report", "Waste totals and cost estimate for one month.", "Create report", () -> {
            String month = askMonth("Monthly report");
            if (month == null) return;
            try {
                MonthlyReport rep = app.monthlyReport(staff, month, LocalDate.now());
                String text = rep.generate();
                showReport("Monthly report", text, month, null);
                saveReportFile(rep.getFileName(), text);
            } catch (Exception ex) { fail("Could not create the report: " + ex.getMessage()); }
        }));

        grid.add(actionCard("Export a month", "Writes one month of returns to a file for consolidation.", "Export", () -> {
            String typed = askMonth("Export a month");
            if (typed == null) return;
            try {
                LocalDate today = LocalDate.now();
                String month = PenReturnApp.reportMonth(typed, today);
                showText("Export " + month, app.exportText(staff, month, today));
                try {
                    toast("Exported to " + app.exportMonth(staff, month, today, false));
                } catch (ValidationException ex) {
                    if (!"exists".equals(ex.getCode())) throw ex;
                    if (confirmOverwrite(ex.getMessage())) toast("Exported to " + app.exportMonth(staff, month, today, true));
                }
            } catch (Exception ex) { fail("Export failed: " + ex.getMessage()); }
        }));

        grid.add(actionCard("Consolidation", "Combines a month with up to 5 branch files. Local data is not changed.", "Create report", () -> {
            String typed = askMonth("Consolidation");
            if (typed == null) return;
            try {
                LocalDate today = LocalDate.now();
                String month = PenReturnApp.reportMonth(typed, today);
                String[] chosen = chooseImports();
                if (chosen == null) return;
                ConsolidatedReport rep = app.consolidationReport(staff, month, chosen, today);
                String text = rep.generate();
                showReport("Consolidation " + month, text, month, chosen);
                saveReportFile(rep.getFileName(), text);
            } catch (Exception ex) { fail("Could not create the report: " + ex.getMessage()); }
        }));

        JPanel holder = new JPanel(new BorderLayout());
        holder.setOpaque(false);
        holder.add(grid, BorderLayout.NORTH);
        return page("Reports", null, holder);
    }

    /** The month typed (current month prefilled), or null when cancelled. */
    private String askMonth(String title) {
        JTextField month = Ui.field(10);
        month.setText(today().substring(0, 7));
        return JOptionPane.showConfirmDialog(frame, Ui.labelled("Month (YYYY-MM)", month), title,
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) == JOptionPane.OK_OPTION ? month.getText() : null;
    }

    /** The ticked files of the imports folder (possibly none), or null when cancelled. */
    private String[] chooseImports() {
        String[] names = app.getFileManager().importFileNames();
        JCheckBox[] boxes = new JCheckBox[names.length];
        JPanel list = Ui.stack(4);
        for (int i = 0; i < names.length; i++) {
            boxes[i] = new JCheckBox(names[i]);
            boxes[i].setOpaque(false);
            Ui.add(list, boxes[i]);
        }
        if (names.length == 0) Ui.add(list, Ui.muted("No files; the report will cover this branch only."));
        JScrollPane sp = new JScrollPane(list);
        sp.setPreferredSize(new Dimension(460, 180));
        if (JOptionPane.showConfirmDialog(frame, Ui.labelled("Up to 5 files from " + app.getFileManager().getImportsDir(), sp),
                "Choose import files", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) return null;
        int n = 0;
        for (int i = 0; i < boxes.length; i++) if (boxes[i].isSelected()) n++;
        String[] chosen = new String[n];
        n = 0;
        for (int i = 0; i < boxes.length; i++) if (boxes[i].isSelected()) chosen[n++] = names[i];
        return chosen;
    }

    private boolean confirmOverwrite(String message) {
        return JOptionPane.showConfirmDialog(frame, message + " Overwrite it?", "Overwrite file", JOptionPane.YES_NO_OPTION,
                JOptionPane.WARNING_MESSAGE) == JOptionPane.YES_OPTION;
    }

    /** Saves into the reports folder, asking before an existing file is replaced. */
    private void saveReportFile(String fileName, String text) {
        if (staff == null) return; // signed out meanwhile
        FileManager fm = app.getFileManager();
        try {
            try {
                toast("Saved to " + fm.saveReport(fileName, text, false));
            } catch (ValidationException ex) {
                if (!"exists".equals(ex.getCode())) throw ex;
                if (confirmOverwrite(ex.getMessage())) toast("Saved to " + fm.saveReport(fileName, text, true));
            }
        } catch (Exception ex) { fail("The report was not saved: " + ex.getMessage()); }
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
        JOptionPane.showMessageDialog(frame, textBox(text, 480), title, JOptionPane.PLAIN_MESSAGE);
    }

    /** A report with the manager's AI summary under it (files null: the monthly report). */
    private void showReport(String title, String text, String month, String[] files) {
        JOptionPane.showMessageDialog(frame, reportPanel(text, month, files), title, JOptionPane.PLAIN_MESSAGE);
        summaryView++; // the window is closed
    }

    private JPanel reportPanel(String text, String month, String[] files) {
        final Staff who = staff;
        JScrollPane summary = Ui.scroll(summaryBox("AI summary - check against the figures above",
                () -> app.reportSummary(who, month, files, LocalDate.now())));
        summary.setPreferredSize(new Dimension(720, 150)); // fixed: the dialog does not grow when the reply arrives
        JPanel p = new JPanel(new BorderLayout(0, 10));
        p.setOpaque(false);
        p.add(textBox(text, 360), BorderLayout.CENTER);
        p.add(summary, BorderLayout.SOUTH);
        return p;
    }

    private JScrollPane textBox(String text, int height) {
        JTextArea a = new JTextArea(text);
        a.setEditable(false);
        a.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        a.setBorder(new EmptyBorder(12, 14, 12, 14));
        a.setCaretPosition(0);
        JScrollPane sp = new JScrollPane(a);
        sp.setPreferredSize(new Dimension(720, height));
        return sp;
    }

    // =====================================================================
    // AI SUMMARY (manager reports, administrator overview)
    // =====================================================================

    /** A button with the AI summary under it: asked for by a click only, and fetched off the UI thread. */
    private JPanel summaryBox(String heading, java.util.concurrent.Callable<PenReturnApp.Summary> call) {
        final JButton ask = Ui.secondary("Get AI summary");
        final JLabel out = new JLabel(" ");
        ask.addActionListener(e -> {
            final int mine = summaryView;
            ask.setEnabled(false);
            out.setText("Waiting for the summary. This can take about 15 seconds.");
            new SwingWorker<PenReturnApp.Summary, Void>() {
                @Override protected PenReturnApp.Summary doInBackground() throws Exception { return call.call(); }
                @Override protected void done() {
                    if (mine != summaryView) return;
                    PenReturnApp.Summary s = null;
                    try { s = get(); } catch (Exception ex) { /* shown as unavailable; the figures stay as they are */ }
                    out.setText(summaryHtml(heading, s, 520));
                    ask.setEnabled(true);
                }
            }.execute();
        });
        JPanel row = Ui.row(0);
        row.add(ask);
        JPanel box = Ui.stack(8);
        Ui.add(box, row);
        Ui.add(box, out);
        return box;
    }

    private static String summaryHtml(String heading, PenReturnApp.Summary s, int width) {
        String body = s == null || s.text == null ? "Summary unavailable" : "<b>" + Ui.esc(heading) + "</b><br>" + Ui.esc(s.text);
        if (s != null && s.figures != null) body += "<br><br><b>Figures the AI was given</b><pre>" + Ui.esc(s.figures) + "</pre>";
        if (s != null && !s.warning.isEmpty()) body += "<br>" + Ui.esc(s.warning);
        return "<html><div style='width:" + width + "px'>" + body + "</div></html>";
    }

    // =====================================================================
    // ADMIN
    // =====================================================================

    private JComponent overviewPage() {
        final Staff who = staff;
        int pens = 0, needles = 0, breaches = 0, counselled = 0;
        ReturnRecord[] arr = app.getReturns();
        for (int i = 0; i < app.getReturnCount(); i++) {
            if (arr[i].isVoided()) continue;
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
        grid.add(stat("Pickups", String.valueOf(app.manifestCount())));
        grid.add(stat("Incidents", String.valueOf(IncidentRecord.countCounted(app.getIncidents(), app.getIncidentCount(), app.getReturns(), app.getReturnCount()))));
        JPanel s = Ui.stack(16);
        Ui.add(s, grid);
        Ui.add(s, summaryBox("AI summary - check against the figures the AI was given, below", () -> app.healthSummary(who, LocalDate.now())));
        JPanel holder = new JPanel(new BorderLayout());
        holder.setOpaque(false);
        holder.add(s, BorderLayout.NORTH);
        return page("Overview", "Branch " + app.getBranchId(), Ui.scroll(holder));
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

    // =====================================================================
    // STAFF MANAGEMENT (spec A2): PINs are typed twice in password boxes and never shown
    // =====================================================================

    private JComponent staffPage() {
        String[][] rows;
        try { rows = app.staffRows(staff); }
        catch (ValidationException ex) { return page("Staff", null, emptyCard(ex.getMessage())); }
        final JTable table = new JTable(new DefaultTableModel(rows, new String[]{"ID", "Name", "Role", "Status"}) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        });
        Ui.styleTable(table);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);

        JButton add = Ui.primary("Add account");
        add.addActionListener(e -> {
            JTextField name = Ui.field(20);
            JComboBox<String> role = new JComboBox<>(new String[]{"PHARMACIST", "MANAGER", "ADMIN"});
            JPasswordField p1 = Ui.password(10), p2 = Ui.password(10);
            JPanel form = Ui.stack(8);
            Ui.add(form, Ui.labelled("Name (2-40 characters)", name));
            Ui.add(form, Ui.labelled("Role", role));
            Ui.add(form, Ui.labelled("PIN (4 digits)", p1));
            Ui.add(form, Ui.labelled("Enter the PIN again", p2));
            if (JOptionPane.showConfirmDialog(frame, form, "Add account", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) return;
            try {
                Staff s = app.addStaff(staff, name.getText(), (String) role.getSelectedItem(), new String(p1.getPassword()), new String(p2.getPassword()));
                toast("Added " + s.getStaffId() + " (" + s.getName() + ").");
            } catch (Exception ex) { fail(message(ex)); }
            show("staff");
        });
        JButton off = Ui.danger("Deactivate");
        off.addActionListener(e -> setActive(table, false));
        JButton on = Ui.secondary("Reactivate");
        on.addActionListener(e -> setActive(table, true));
        JButton reset = Ui.secondary("Reset PIN");
        reset.addActionListener(e -> {
            int r = selectedModelRow(table);
            if (r < 0) { fail("Select an account in the table first."); return; }
            String id = (String) table.getModel().getValueAt(r, 0);
            JPasswordField p1 = Ui.password(10), p2 = Ui.password(10);
            JPanel form = Ui.stack(8);
            Ui.add(form, Ui.labelled("New PIN for " + id + " (4 digits)", p1));
            Ui.add(form, Ui.labelled("Enter the PIN again", p2));
            if (JOptionPane.showConfirmDialog(frame, form, "Reset PIN", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) return;
            try {
                app.resetPin(staff, id, new String(p1.getPassword()), new String(p2.getPassword()));
                toast("PIN reset for " + id + ".");
            } catch (Exception ex) { fail(message(ex)); }
        });
        return page("Staff", rows.length + " accounts. PINs are never shown; accounts are never deleted.", Ui.tableBox(table), reset, on, off, add);
    }

    private void setActive(JTable table, boolean active) {
        int r = selectedModelRow(table);
        if (r < 0) { fail("Select an account in the table first."); return; }
        try { app.setStaffActive(staff, (String) table.getModel().getValueAt(r, 0), active); }
        catch (Exception ex) { fail(message(ex)); }
        show("staff");
    }

    private static String message(Exception ex) { return ex.getMessage() == null ? ex.toString() : ex.getMessage(); }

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
        String[][] settings;
        try { settings = app.configRows(staff); } // hides the same keys as web and console
        catch (ValidationException ex) { return page("Data & settings", null, emptyCard(ex.getMessage())); }
        JPanel s = Ui.stack(16);
        JPanel files = Ui.card(new BorderLayout(0, 10));
        files.add(Ui.heading("Data files"), BorderLayout.NORTH);
        StringBuilder sb = new StringBuilder();
        String[] integ = app.getFileManager().getDataFileIntegritySummary();
        for (int i = 0; i < integ.length; i++) sb.append(integ[i]).append("\n");
        int[] n = new int[1];
        app.getFileManager().loadPending(n, today());
        sb.append("pending.txt: ").append(n[0]).append(" visit(s) today");
        files.add(mono(sb.toString()), BorderLayout.CENTER);
        Ui.add(s, files);

        JPanel cfg = Ui.card(new BorderLayout(0, 10));
        cfg.add(Ui.heading("Settings (config.txt)"), BorderLayout.NORTH);
        StringBuilder c = new StringBuilder();
        for (int i = 0; i < settings.length; i++) c.append(String.format("%-18s %s%n", settings[i][0], settings[i][1]));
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
