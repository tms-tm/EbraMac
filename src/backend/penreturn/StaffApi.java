package penreturn;

import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDate;

/**
 * The staff routes under /api/staff/ (reference: docs/STAFF_API.md). Thin wrappers: every rule and every
 * role check is in PenReturnApp; this class reads JSON, calls it and writes JSON.
 *
 * There is one staff session on the server. Login gives a random token that the page sends back as
 * "Authorization: Bearer &lt;token&gt;" (a header, so another website cannot make the browser send it). A new
 * login replaces the session; 5 minutes without a request ends it; logout ends it. Time is PenReturnApp.clock.
 */
class StaffApi {
    static final long IDLE_MILLIS = 5 * 60_000L;
    private static final String PREFIX = "/api/staff/";

    private final PenReturnApp app;
    private final PatientServer server;
    private final SecureRandom random = new SecureRandom();
    // the session: read and written only while holding the app's lock
    private String token;
    private Staff staff;
    private long lastUsed;
    private String aiVisit; // the visit last shown AI questions (see visitKey), or null
    // The page names each walk-in with its own random walkInRef, so all its requests share one visit number
    // that only the server gives out. A small ring: there is one session and one walk-in screen.
    private final String[] walkInRefs = new String[16];
    private final PendingReturn.WalkIn[] walkIns = new PendingReturn.WalkIn[16];
    private int walkInNext;

    StaffApi(PenReturnApp app, PatientServer server) {
        this.app = app;
        this.server = server;
    }

    private static final class Reply {
        final int status;
        final String json;
        Reply(int status, String json) { this.status = status; this.json = json; }
    }

    private static Reply ok(String members) {
        return new Reply(200, "{\"ok\":true" + (members.isEmpty() ? "" : "," + members) + "}");
    }

    private static Reply error(String code, String message) {
        return new Reply(PatientServer.statusFor(code), PatientServer.errorJson(code, message));
    }

    /** An error reply with extra members. */
    private static Reply error(String code, String message, String members) {
        Reply r = error(code, message);
        return new Reply(r.status, r.json.substring(0, r.json.length() - 1) + "," + members + "}");
    }

    void handle(HttpExchange ex) throws IOException {
        Reply reply;
        try {
            if (!server.localOnly(ex)) return;
            String method = ex.getRequestMethod();
            Json body = null;
            if ("POST".equals(method)) {
                String type = ex.getRequestHeaders().getFirst("Content-Type");
                if (type == null || !type.toLowerCase().startsWith("application/json")) {
                    PatientServer.sendJson(ex, 415, PatientServer.errorJson("validation", "Send JSON."));
                    return;
                }
                String text = PatientServer.readBody(ex.getRequestBody());
                if (text == null) {
                    PatientServer.sendJson(ex, 413, PatientServer.errorJson("validation", "Request too large."));
                    return;
                }
                body = Json.parse(text);
                if (!body.isObject()) throw new ValidationException("Bad request.");
            } else if (!"GET".equals(method)) {
                PatientServer.sendJson(ex, 405, PatientServer.errorJson("method", "Use GET or POST."));
                return;
            }
            String path = ex.getRequestURI().getPath().substring(PREFIX.length());
            reply = dispatch(ex, method + " " + path, path.split("/", -1), body);
        } catch (ValidationException e) {
            reply = e.getGroup() >= 0 ? error(e.getCode(), e.getMessage(), "\"group\":" + e.getGroup()) : error(e.getCode(), e.getMessage());
        } catch (SafetyGateException e) {
            reply = new Reply(400, PatientServer.errorJson("safety", e.getMessage()));
        } catch (ContainerFullException e) {
            reply = error("full", e.getMessage());
        } catch (IOException e) {
            // the message matters: completeVisit uses it to say whether anything was recorded
            reply = error("server", "Could not save or read the files. " + e.getMessage());
        } catch (IllegalStateException e) {
            reply = error("server", e.getMessage()); // says what to do, e.g. restart the program
        } catch (RuntimeException e) {
            reply = error("server", "Something went wrong. Check the returns list before trying again.");
        }
        PatientServer.sendJson(ex, reply.status, reply.json);
    }

    private Reply dispatch(HttpExchange ex, String route, String[] p, Json body)
            throws ValidationException, SafetyGateException, ContainerFullException, IOException {
        if (route.equals("POST login")) return login(body);
        // no token needed: the login page shows the demo accounts only when the data is marked as made up
        if (route.equals("GET demo")) return ok("\"demo\":" + app.isDemoData());
        if (route.equals("POST logout")) {
            // no token needed: the patient start page must be able to end whatever session is left
            synchronized (app) { endSession(); }
            return ok("");
        }
        String auth = ex.getRequestHeaders().getFirst("Authorization");
        if (route.equals("POST counselling/questions")) {
            Staff who;
            String mine;
            PendingReturn visit;
            synchronized (app) {
                who = session(auth);
                mine = token;
                String no = body.str("visitNo", "");
                visit = visitFrom(who, body, no);
                bindWalkIn(visit, body);
            }
            // outside the lock: the AI can take seconds
            LocalDate today = LocalDate.now();
            PenReturnApp.Counselling c = app.counselVisit(who, visit, today);
            synchronized (app) {
                String key = visitKey(visit, today);
                if (mine.equals(token)) { // not if the session ended or was replaced meanwhile
                    if (c.fromAi) aiVisit = key;
                    else if (key.equals(aiVisit)) aiVisit = null;
                }
            }
            return ok("\"source\":\"" + (c.fromAi ? "ai" : "checklist") + "\",\"questions\":" + strings(c.lines) + ",\"warning\":" + q(c.warning));
        }
        if (route.equals("POST reports/summary")) {
            Staff who;
            synchronized (app) { who = session(auth); }
            // outside the lock, like counselling; a "files" member means the consolidated report
            String[] files = null;
            if (body.get("files") != null) {
                PenReturnApp.require(who, "export"); // the role comes before what is wrong with the body
                files = body.strings("files", "files must be a list of file names.");
            }
            PenReturnApp.Summary r = app.reportSummary(who, body.str("month", ""), files, LocalDate.now());
            return ok("\"summary\":" + q(r.text) + ",\"warning\":" + q(r.warning));
        }
        if (route.equals("POST kpis/summary")) {
            Staff who;
            synchronized (app) { who = session(auth); }
            PenReturnApp.Summary r = app.healthSummary(who, LocalDate.now()); // outside the lock too
            return ok("\"summary\":" + q(r.text) + ",\"figures\":" + q(r.figures) + ",\"warning\":" + q(r.warning));
        }
        synchronized (app) {
            return route(session(auth), ex.getRequestURI().getRawQuery(), route, p, body);
        }
    }

    // ---- session ----

    private Reply login(Json body) {
        synchronized (app) {
            Staff s;
            try {
                s = app.login(body.str("staffId", ""), body.str("pin", ""));
            } catch (ValidationException e) {
                return error("login_failed", e.getMessage());
            }
            byte[] b = new byte[32];
            random.nextBytes(b);
            endSession();
            token = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(b);
            staff = s;
            lastUsed = app.clock.getAsLong();
            return ok("\"token\":" + q(token) + ",\"staff\":{\"staffId\":" + q(s.getStaffId()) + ",\"name\":" + q(s.getName())
                    + ",\"role\":" + q(s.getRole()) + ",\"permissions\":" + strings(s.menuItems()) + "},\"demo\":" + app.isDemoData());
        }
    }

    /** The signed-in staff member for this Authorization header; restarts the idle time. Call while holding the app's lock. */
    private Staff session(String auth) throws ValidationException {
        if (token != null && auth != null && auth.startsWith("Bearer ")
                && MessageDigest.isEqual(token.getBytes(StandardCharsets.UTF_8), auth.substring(7).getBytes(StandardCharsets.UTF_8))) {
            long now = app.clock.getAsLong();
            if (now - lastUsed < IDLE_MILLIS && staff.isActive()) {
                lastUsed = now;
                return staff;
            }
            endSession();
        }
        throw new ValidationException("unauthorized", "Please log in.");
    }

    private void endSession() {
        token = null;
        staff = null;
        aiVisit = null;
        java.util.Arrays.fill(walkInRefs, null);
        java.util.Arrays.fill(walkIns, null);
    }

    /** Gives a walk-in the number holder of its walkInRef. Without a ref each request is a new walk-in. */
    private void bindWalkIn(PendingReturn visit, Json body) {
        String ref = body.str("walkInRef", "");
        if (!visit.getVisitNo().isEmpty() || ref.isEmpty() || ref.length() > 64) return;
        for (int i = 0; i < walkInRefs.length; i++) {
            if (ref.equals(walkInRefs[i])) { visit.walkIn = walkIns[i]; return; }
        }
        walkInRefs[walkInNext] = ref;
        walkIns[walkInNext] = visit.walkIn;
        walkInNext = (walkInNext + 1) % walkInRefs.length;
    }

    private void forgetWalkIn(PendingReturn.WalkIn w) {
        for (int i = 0; i < walkIns.length; i++) if (walkIns[i] == w) { walkIns[i] = null; walkInRefs[i] = null; }
    }

    private static String visitKey(PendingReturn visit, LocalDate today) {
        String no = visit.getVisitNo();
        return today + "/" + (no.isEmpty() ? "walkin-" + visit.walkIn.no : no); // an unnumbered walk-in never matches
    }

    // ---- routes (all run while holding the app's lock) ----

    private Reply route(Staff s, String query, String route, String[] p, Json body)
            throws ValidationException, SafetyGateException, ContainerFullException, IOException {
        LocalDate today = LocalDate.now();
        switch (route) {
            case "GET dashboard": {
                CollectionContainer[] all = app.containerList(s);
                CollectionContainer[] act = new CollectionContainer[all.length];
                int n = 0;
                for (int i = 0; i < all.length; i++) if ("ACTIVE".equalsIgnoreCase(all[i].getStatus())) act[n++] = all[i];
                String pending = s.can("complete") ? ",\"pending\":" + visits(app.pendingVisits(s, today)) : "";
                return ok("\"containers\":" + containers(java.util.Arrays.copyOf(act, n)) + ",\"warning\":" + q(app.fillWarning()) + pending);
            }
            case "GET visits":
                return ok("\"visits\":" + visits(app.pendingVisits(s, today)));
            case "GET containers":
                return ok("\"containers\":" + containers(app.containerList(s)));
            case "GET returns":
                return search(s, query);
            case "GET pickups": {
                PickupRecord[][] history = app.pickupHistory(s);
                String[] out = new String[history.length];
                for (int i = 0; i < history.length; i++) out[i] = manifest(history[i]);
                return ok("\"manifests\":" + array(out));
            }
            case "POST pickups": {
                ManifestReport m = app.recordPickup(body.strings("containerIds", "containerIds must be a list of container IDs."),
                        body.str("date", ""), body.str("contractor", ""), s, today);
                return ok("\"manifestId\":" + q(m.getManifestId()) + ",\"total\":" + m.getTotal() + ",\"text\":" + q(m.generate()));
            }
            case "GET contractors":
                return ok("\"contractors\":" + strings(app.contractorNames(s)));
            case "GET reports/imports":
                return ok("\"files\":" + strings(app.importNames(s)));
            case "POST reports/monthly": {
                MonthlyReport r = app.monthlyReport(s, body.str("month", ""), today);
                return save(r.getFileName(), r.generate(), body.bool("overwrite", false));
            }
            case "POST reports/impact": { // figures only; nothing is saved
                MonthlyReport r = app.monthlyReport(s, body.str("month", ""), today);
                int[] pens = r.impact();
                StringBuilder lines = new StringBuilder("[");
                for (int i = 0; i < MonthlyReport.IMPACT_LINES.length; i++)
                    lines.append(i == 0 ? "" : ",").append("{\"id\":").append(q(MonthlyReport.IMPACT_LINES[i])).append(",\"pens\":").append(pens[i]).append('}');
                lines.append(']');
                double cost = r.getCostPerPen();
                return ok("\"month\":" + q(r.getMonth()) + ",\"generated\":" + q(r.getGeneratedDate()) + ",\"branch\":" + q(app.getBranchId())
                        + ",\"costPerPen\":" + q(String.format(java.util.Locale.ROOT, "%.2f", cost)) + ",\"costIsDefault\":" + r.isCostDefault()
                        + ",\"preventableRm\":" + q(String.format(java.util.Locale.ROOT, "%.2f", pens[0] * cost))
                        + ",\"reviewRm\":" + q(String.format(java.util.Locale.ROOT, "%.2f", pens[1] * cost))
                        + ",\"totalPens\":" + pens[pens.length - 1] + ",\"lines\":" + lines + ",\"demo\":" + app.isDemoData());
            }
            case "POST reports/export": {
                String month = body.str("month", "");
                String text = app.exportText(s, month, today);
                try {
                    return ok("\"file\":" + q(app.exportMonth(s, month, today, body.bool("overwrite", false))) + ",\"text\":" + q(text));
                } catch (ValidationException e) {
                    if (!"exists".equals(e.getCode())) throw e;
                    return error("exists", e.getMessage(), "\"text\":" + q(text));
                }
            }
            case "POST reports/consolidate": {
                ConsolidatedReport r = app.consolidationReport(s, body.str("month", ""),
                        body.strings("files", "files must be a list of file names."), today);
                return save(r.getFileName(), r.generate(), body.bool("overwrite", false));
            }
            case "GET kpis": {
                PenReturnApp.Kpis k = app.kpis(s, today);
                return ok("\"month\":" + q(k.month) + ",\"records\":" + k.records + ",\"pens\":" + k.pens + ",\"looseNeedles\":" + k.looseNeedles
                        + ",\"incidents\":" + k.incidents + ",\"voided\":" + k.voided + ",\"aiReplies\":" + k.aiReplies
                        + ",\"aiFailures\":" + k.aiFailures + ",\"pendingVisits\":" + k.pendingVisits + ",\"containers\":" + containers(k.activeContainers));
            }
            case "GET users": {
                String[][] rows = app.staffRows(s);
                String[] out = new String[rows.length];
                for (int i = 0; i < rows.length; i++)
                    out[i] = "{\"staffId\":" + q(rows[i][0]) + ",\"name\":" + q(rows[i][1]) + ",\"role\":" + q(rows[i][2]) + ",\"status\":" + q(rows[i][3]) + "}";
                return ok("\"users\":" + array(out));
            }
            case "POST users":
                return ok("\"staffId\":" + q(app.addStaff(s, body.str("name", ""), body.str("role", ""), body.str("pin", ""),
                        body.str("pinAgain", "")).getStaffId()));
            case "GET ai-log": {
                FileManager.AiLogEntry[] log = app.aiLog(s);
                int pages = (log.length + 9) / 10;
                int page = Math.max(1, Math.min(pageNumber(query), pages));
                int start = (page - 1) * 10;
                String[] out = new String[Math.max(0, Math.min(10, log.length - start))];
                for (int i = 0; i < out.length; i++) {
                    FileManager.AiLogEntry e = log[start + i];
                    out[i] = "{\"timestamp\":" + q(e.timestamp) + ",\"slipId\":" + q(e.slipId) + ",\"inputSummary\":" + q(e.summary) + ",\"reply\":" + q(e.reply) + "}";
                }
                return ok("\"total\":" + log.length + ",\"page\":" + page + ",\"pageCount\":" + pages + ",\"entries\":" + array(out));
            }
            case "GET integrity": {
                String[][] rows = app.integrityRows(s);
                String[] out = new String[rows.length];
                for (int i = 0; i < rows.length; i++) out[i] = "{\"file\":" + q(rows[i][0]) + ",\"valid\":" + rows[i][1] + ",\"skipped\":" + rows[i][2] + "}";
                return ok("\"files\":" + array(out));
            }
            case "GET config": {
                String[][] rows = app.configRows(s);
                String[] out = new String[rows.length];
                for (int i = 0; i < rows.length; i++) out[i] = "{\"key\":" + q(rows[i][0]) + ",\"value\":" + q(rows[i][1]) + "}";
                return ok("\"settings\":" + array(out));
            }
            default:
                return routeWithId(s, route, p, body, today);
        }
    }

    /** Routes with an id in the path: visits/{no}, walkin, returns/{slip}, containers/{id}, pickups/{id}, users/{id}. */
    private Reply routeWithId(Staff s, String route, String[] p, Json body, LocalDate today)
            throws ValidationException, SafetyGateException, ContainerFullException, IOException {
        boolean get = route.startsWith("GET "), post = !get;
        String kind = p[0];
        String id = p.length > 1 ? p[1] : "";
        String action = p.length == 3 ? p[2] : "";
        if (post && p.length == 2 && kind.equals("walkin")) { // walkin/preview, walkin/complete: a visit with no number yet
            if (body.get("visit") == null) throw new ValidationException("Enter the visit.");
            if (id.equals("preview")) return preview(s, visitFrom(s, body, ""), today);
            if (id.equals("complete")) return complete(s, visitFrom(s, body, ""), body, today);
        }
        if (!id.isEmpty()) {
            if (kind.equals("visits")) {
                if (get && p.length == 2) return ok("\"visit\":" + visit(app.pendingVisit(s, id, today)));
                if (post && action.equals("preview")) return preview(s, visitFrom(s, body, id), today);
                if (post && action.equals("complete")) return complete(s, visitFrom(s, body, id), body, today);
                if (post && action.equals("cancel")) {
                    app.cancelVisit(s, id, today);
                    return ok("");
                }
            } else if (kind.equals("returns")) {
                if (get && p.length == 2) {
                    ReturnDetail d = app.returnDetail(s, id);
                    String[] inc = new String[d.incidents.length];
                    for (int i = 0; i < inc.length; i++) inc[i] = incident(d.incidents[i]);
                    return ok("\"record\":" + record(d.record) + ",\"incidents\":" + array(inc));
                }
                if (post && action.equals("void")) return ok("\"record\":" + record(app.voidReturn(id, s, body.str("cause", ""), today)));
            } else if (kind.equals("containers")) {
                if (post && action.equals("seal")) return ok("\"replacement\":" + container(app.sealContainer(s, id, today.toString())));
            } else if (kind.equals("pickups")) {
                if (get && p.length == 2) return ok("\"manifestId\":" + q(id) + ",\"text\":" + q(app.manifestText(s, id)));
            } else if (kind.equals("users")) {
                if (post && (action.equals("deactivate") || action.equals("reactivate"))) {
                    app.setStaffActive(s, id, action.equals("reactivate"));
                    return ok("");
                }
                if (post && action.equals("reset-pin")) {
                    app.resetPin(s, id, body.str("pin", ""), body.str("pinAgain", ""));
                    return ok("");
                }
            }
        }
        return error("not_found", "No such staff route.");
    }

    /**
     * The visit to work on: the "visit" member of the body (the pharmacist's corrections, or a walk-in) under
     * the given number, else the saved pending visit with that number.
     */
    private PendingReturn visitFrom(Staff s, Json body, String visitNo) throws ValidationException {
        Json v = body.get("visit");
        if (v == null) return app.pendingVisit(s, visitNo, LocalDate.now());
        if (!v.isObject()) throw new ValidationException("Bad request.");
        PendingReturn p = PatientServer.parseVisit(v, "en");
        if (!visitNo.isEmpty()) p.setVisit(visitNo.toUpperCase(), LocalDate.now().toString());
        return p;
    }

    private Reply preview(Staff s, PendingReturn visit, LocalDate today) throws ValidationException, ContainerFullException {
        VisitPlan plan = app.previewVisit(s, visit, today);
        SafetyChecks need = SafetyChecks.required(plan.records);
        String[] records = new String[plan.records.length];
        String[] bins = new String[2 * plan.records.length];
        int binCount = 0;
        boolean notice = false;
        for (int i = 0; i < records.length; i++) {
            BuiltRecord b = plan.records[i];
            records[i] = "{\"reason\":" + q(b.reason) + ",\"condition\":" + q(b.condition) + ",\"expiry\":" + q(b.expiry)
                    + ",\"wastageCategory\":" + q(b.wastage) + ",\"needleCount\":" + b.needleCount + ",\"penBodyCount\":" + b.penBodyCount
                    + ",\"needleAttached\":" + b.needleAttached + ",\"sharpsContainerId\":" + q(plan.sharpsIds[i])
                    + ",\"penBodyContainerId\":" + q(plan.penBodyIds[i]) + "}";
            if ("SIDE_EFFECTS".equals(b.reason)) notice = true;
            binCount = addCard(bins, binCount, plan.sharpsIds[i], VisitPlan.SHARPS_CARD);
            binCount = addCard(bins, binCount, plan.penBodyIds[i], VisitPlan.PENBODY_CARD);
        }
        return ok("\"visit\":" + visit(visit) + ",\"records\":" + array(records) + ",\"binCards\":" + array(java.util.Arrays.copyOf(bins, binCount))
                + ",\"requiredChecks\":" + checks(need) + ",\"noticeRequired\":" + notice
                + ",\"replacements\":" + replacements(plan) + ",\"confirmReplace\":" + strings(newIds(plan)));
    }

    private static int addCard(String[] cards, int n, String containerId, String text) {
        if (containerId == null) return n;
        String card = "{\"containerId\":" + q(containerId) + ",\"text\":" + q(text) + "}";
        for (int i = 0; i < n; i++) if (cards[i].equals(card)) return n;
        cards[n] = card;
        return n + 1;
    }

    private Reply complete(Staff s, PendingReturn visit, Json body, LocalDate today)
            throws ValidationException, SafetyGateException, ContainerFullException, IOException {
        Json c = body.get("checks");
        SafetyChecks checks = new SafetyChecks();
        if (c != null) { // anything that is not exactly true is not ticked
            checks.needlesRemoved = c.bool("needlesRemoved", false);
            checks.needlesInSharps = c.bool("needlesInSharps", false);
            checks.penBodiesBagged = c.bool("penBodiesBagged", false);
            checks.wholePenInSharps = c.bool("wholePenInSharps", false);
            checks.visualInspection = c.bool("visualInspection", false);
        }
        Json counselled = body.get("counselled");
        if (counselled == null || !counselled.isBool()) throw new ValidationException("Choose counselling Yes or No.");
        if (body.get("incidentNote") != null && !body.get("incidentNote").isString()) throw new ValidationException("The incident note must be text.");
        final String[] confirmed = body.strings("confirmReplace", "confirmReplace must be a list of container IDs.");
        final VisitPlan[] asked = new VisitPlan[1];
        // "AI used" only if this server really returned AI questions for this visit
        bindWalkIn(visit, body);
        String key = visitKey(visit, today);
        boolean aiShown = body.bool("aiQuestionsShown", false) && key.equals(aiVisit);
        VisitResult r;
        try {
            r = app.completeVisit(visit, s, today, checks, body.bool("sideEffectsNoticeAcknowledged", false), counselled.asBool(),
                    aiShown, body.str("incidentNote", ""),
                    plan -> { asked[0] = plan; return sameIds(newIds(plan), confirmed); });
        } catch (ValidationException e) {
            if (!"replacement_declined".equals(e.getCode())) throw e;
            String message = "";
            for (int i = 0; i < asked[0].replacements.length; i++) {
                String old = asked[0].replacements[i].oldId;
                message += (old != null ? "Container " + old + " can't fit these items. " : "There is no active container. ")
                        + "Replace it with " + asked[0].replacements[i].newId + ", then confirm. ";
            }
            return new Reply(409, error("needs_replacement", message.trim(),
                    "\"replacements\":" + replacements(asked[0]) + ",\"confirmReplace\":" + strings(newIds(asked[0]))).json);
        }
        if (key.equals(aiVisit)) aiVisit = null;
        if (visit.getVisitNo().isEmpty()) forgetWalkIn(visit.walkIn);
        String[] records = new String[r.records.length];
        for (int i = 0; i < records.length; i++) records[i] = record(r.records[i]);
        String[] incidents = new String[r.incidents.length];
        for (int i = 0; i < incidents.length; i++) incidents[i] = incident(r.incidents[i]);
        return ok("\"visitNo\":" + q(r.visitNo) + ",\"records\":" + array(records) + ",\"incidents\":" + array(incidents)
                + ",\"replacements\":" + replacements(r.plan));
    }

    private static String[] newIds(VisitPlan plan) {
        String[] ids = new String[plan.replacements.length];
        for (int i = 0; i < ids.length; i++) ids[i] = plan.replacements[i].newId;
        return ids;
    }

    /** True when both hold the same ids (the planned ones are all different). */
    private static boolean sameIds(String[] planned, String[] confirmed) {
        if (planned.length != confirmed.length) return false;
        for (int i = 0; i < planned.length; i++) {
            boolean found = false;
            for (int j = 0; j < confirmed.length; j++) if (planned[i].equals(confirmed[j])) found = true;
            if (!found) return false;
        }
        return true;
    }

    private Reply search(Staff s, String query) throws ValidationException {
        SearchPage r = app.searchReturns(s, param(query, "slip"), param(query, "from"), param(query, "to"), param(query, "reason"),
                pageNumber(query) - 1);
        String[] rows = new String[r.rows.length];
        for (int i = 0; i < rows.length; i++) rows[i] = record(r.rows[i]);
        return ok("\"total\":" + r.total + ",\"page\":" + (r.page + 1) + ",\"pageCount\":" + r.pageCount + ",\"message\":" + q(r.message)
                + ",\"rows\":" + array(rows));
    }

    private Reply save(String fileName, String text, boolean overwrite) throws ValidationException, IOException {
        try {
            return ok("\"file\":" + q(app.getFileManager().saveReport(fileName, text, overwrite)) + ",\"text\":" + q(text));
        } catch (ValidationException e) {
            if (!"exists".equals(e.getCode())) throw e;
            return error("exists", e.getMessage(), "\"text\":" + q(text)); // still shown on screen
        }
    }

    private static String param(String query, String key) {
        return query == null ? "" : PatientServer.param(query, key);
    }

    /** The 1-based ?page= value; 1 when missing. */
    private static int pageNumber(String query) throws ValidationException {
        String v = param(query, "page");
        if (v.isEmpty()) return 1;
        if (!v.matches("[0-9]{1,6}")) throw new ValidationException("The page must be a number.");
        return Math.max(1, Integer.parseInt(v));
    }

    // ---- JSON writing ----

    private static String q(String s) {
        return s == null ? "null" : "\"" + AIHelper.escapeJson(s) + "\"";
    }

    private static String array(String[] json) {
        return "[" + String.join(",", json) + "]";
    }

    private static String strings(String[] items) {
        String[] out = new String[items.length];
        for (int i = 0; i < items.length; i++) out[i] = q(items[i]);
        return array(out);
    }

    private static String visit(PendingReturn v) {
        String[] groups = new String[v.getGroupCount()];
        for (int i = 0; i < groups.length; i++) {
            PendingReturn.Group g = v.getGroup(i);
            groups[i] = "{\"needle\":" + q(g.needle) + ",\"penCount\":" + g.penCount + ",\"condition\":" + q(g.condition)
                    + ",\"expiryMonth\":" + q(g.expiryMonth) + ",\"reason\":" + q(g.reason) + "}";
        }
        return "{\"visitNo\":" + q(v.getVisitNo()) + ",\"language\":" + q(v.getLanguage()) + ",\"looseNeedles\":" + v.getLooseNeedles()
                + ",\"needleOnly\":" + v.isNeedleOnly() + ",\"groups\":" + array(groups) + "}";
    }

    private static String visits(PendingReturn[] list) {
        String[] out = new String[list.length];
        for (int i = 0; i < list.length; i++) out[i] = visit(list[i]);
        return array(out);
    }

    private static String container(CollectionContainer c) {
        return "{\"id\":" + q(c.getContainerId()) + ",\"type\":" + q(c.getType()) + ",\"count\":" + c.getCurrentCount()
                + ",\"capacity\":" + c.getCapacity() + ",\"percent\":" + (int) c.getFillPercentage() + ",\"warning\":" + q(c.getWarning())
                + ",\"status\":" + q(c.getStatus()) + ",\"sealedDate\":" + q(c.getSealedDate()) + "}";
    }

    private static String containers(CollectionContainer[] list) {
        String[] out = new String[list.length];
        for (int i = 0; i < list.length; i++) out[i] = container(list[i]);
        return array(out);
    }

    /** All 15 fields. */
    private static String record(ReturnRecord r) {
        return "{\"slipId\":" + q(r.getSlipId()) + ",\"date\":" + q(r.getDate()) + ",\"staffId\":" + q(r.getStaffId())
                + ",\"reason\":" + q(r.getReason()) + ",\"condition\":" + q(r.getCondition()) + ",\"expiry\":" + q(r.getExpiry())
                + ",\"wastageCategory\":" + q(r.getWastageCategory()) + ",\"needleCount\":" + r.getNeedleCount()
                + ",\"penBodyCount\":" + r.getPenBodyCount() + ",\"needleAttached\":" + r.isNeedleAttached()
                + ",\"sharpsContainerId\":" + q(r.getSharpsContainerId()) + ",\"penBodyContainerId\":" + q(r.getPenBodyContainerId())
                + ",\"counselled\":" + r.isCounselled() + ",\"action\":" + q(r.getAction()) + ",\"aiUsed\":" + r.isAiUsed() + "}";
    }

    private static String incident(IncidentRecord i) {
        return "{\"incidentId\":" + q(i.getIncidentId()) + ",\"date\":" + q(i.getDate()) + ",\"slipId\":" + q(i.getSlipId())
                + ",\"type\":" + q(i.getType()) + ",\"staffId\":" + q(i.getStaffId()) + ",\"note\":" + q(i.getNote()) + "}";
    }

    private static String manifest(PickupRecord[] lines) {
        String[] bins = new String[lines.length];
        int total = 0;
        for (int i = 0; i < lines.length; i++) {
            bins[i] = "{\"containerId\":" + q(lines[i].getContainerId()) + ",\"itemCount\":" + lines[i].getItemCount() + "}";
            total += lines[i].getItemCount();
        }
        return "{\"manifestId\":" + q(lines[0].getManifestId()) + ",\"date\":" + q(lines[0].getDate()) + ",\"type\":" + q(lines[0].getType())
                + ",\"contractor\":" + q(lines[0].getContractor()) + ",\"staffId\":" + q(lines[0].getStaffId()) + ",\"total\":" + total
                + ",\"containers\":" + array(bins) + "}";
    }

    private static String checks(SafetyChecks c) {
        return "{\"needlesRemoved\":" + c.needlesRemoved + ",\"needlesInSharps\":" + c.needlesInSharps + ",\"penBodiesBagged\":" + c.penBodiesBagged
                + ",\"wholePenInSharps\":" + c.wholePenInSharps + ",\"visualInspection\":" + c.visualInspection + "}";
    }

    private static String replacements(VisitPlan plan) {
        String[] out = new String[plan.replacements.length];
        for (int i = 0; i < out.length; i++) {
            VisitPlan.Replacement r = plan.replacements[i];
            out[i] = "{\"type\":\"" + (r.sharps ? "SHARPS" : "PENBODY") + "\",\"oldId\":" + q(r.oldId) + ",\"newId\":" + q(r.newId)
                    + ",\"capacity\":" + r.capacity + "}";
        }
        return array(out);
    }
}
