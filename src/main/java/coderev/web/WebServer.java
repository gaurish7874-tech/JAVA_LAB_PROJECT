package coderev.web;

import coderev.dao.Database;
import coderev.dao.JdbcProblemDao;
import coderev.dao.JdbcRevisionDao;
import coderev.dao.ProblemDao;
import coderev.dao.RevisionDao;
import coderev.exception.CodeRevException;
import coderev.exception.DuplicateProblemException;
import coderev.exception.PersistenceException;
import coderev.exception.ProblemNotFoundException;
import coderev.exception.ValidationException;
import coderev.io.AppConfig;
import coderev.io.BackupService;
import coderev.io.CsvIO;
import coderev.model.Difficulty;
import coderev.model.Problem;
import coderev.model.RevisionRecord;
import coderev.service.AnalyticsService;
import coderev.service.CsvImportService;
import coderev.service.DemoDataSeeder;
import coderev.service.PriorityScorer;
import coderev.service.ProblemService;
import coderev.service.RevisionScheduler;
import coderev.service.RevisionService;
import coderev.service.SpacedRepetitionScheduler;
import coderev.util.AppLogger;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * REST layer over the unchanged CodeRev services. Built on the JDK's own
 * com.sun.net.httpserver, so the backend needs no extra dependency.
 * Run with: mvn compile exec:java [-Dexec.args="--seed --port 8080"]
 * Also serves the built React app from frontend/dist when it exists.
 */
public class WebServer {
    private static final Logger LOG = AppLogger.getLogger(WebServer.class);
    private static final Pattern ID_PATH = Pattern.compile("^/api/problems/(\\d+)(/revisions)?$");

    private final ProblemService problemService;
    private final RevisionService revisionService;
    private final AnalyticsService analyticsService;
    private final PriorityScorer scorer;
    private final CsvImportService importService;
    private final DemoDataSeeder seeder;
    private final CsvIO csvIO = new CsvIO();
    private final BackupService backupService = new BackupService();
    private final Path staticDir = Paths.get("frontend", "dist");

    public static void main(String[] args) throws Exception {
        int port = 8080;
        boolean seed = false;
        for (int i = 0; i < args.length; i++) {
            if ("--port".equals(args[i]) && i + 1 < args.length) port = Integer.parseInt(args[i + 1]);
            if ("--seed".equals(args[i])) seed = true;
        }
        AppConfig config = AppConfig.load();
        AppLogger.init(config);
        WebServer app = new WebServer(config);
        if (seed) {
            int n = app.seeder.seedIfEmpty();
            System.out.println(n > 0 ? "Seeded " + n + " demo problems."
                    : "Database already has data; demo seed skipped.");
        }
        app.start(port);
    }

    WebServer(AppConfig config) throws CodeRevException {
        Database db = new Database(config.dbPath());
        ProblemDao problemDao = new JdbcProblemDao(db);
        RevisionDao revisionDao = new JdbcRevisionDao(db);
        RevisionScheduler scheduler = new SpacedRepetitionScheduler();
        this.scorer = new PriorityScorer(
                config.getDouble("weight.confidence"), config.getDouble("weight.difficulty"),
                config.getDouble("weight.recency"), config.getDouble("weight.frequency"));
        this.problemService = new ProblemService(problemDao, scheduler);
        this.revisionService = new RevisionService(db, problemDao, revisionDao, scheduler, scorer);
        this.analyticsService = new AnalyticsService(problemDao, revisionDao);
        this.importService = new CsvImportService(problemService);
        this.seeder = new DemoDataSeeder(db, problemDao, (JdbcRevisionDao) revisionDao, problemService, scheduler);
    }

    void start(int port) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);
        server.createContext("/", this::handle);
        server.setExecutor(Executors.newFixedThreadPool(4));
        server.start();
        System.out.println("CodeRev web server running on http://localhost:" + port
                + (Files.isDirectory(staticDir) ? " (serving React app from " + staticDir + ")"
                : " (API only; run the React dev server in frontend/ or build it with npm run build)"));
        LOG.info("Web server started on port " + port);
    }

    // ---------------- routing ----------------
    private void handle(HttpExchange ex) throws IOException {
        ex.getResponseHeaders().add("Access-Control-Allow-Origin", "*");
        ex.getResponseHeaders().add("Access-Control-Allow-Methods", "GET,POST,DELETE,OPTIONS");
        ex.getResponseHeaders().add("Access-Control-Allow-Headers", "Content-Type");
        String method = ex.getRequestMethod();
        String path = ex.getRequestURI().getPath();
        try {
            if ("OPTIONS".equals(method)) {
                send(ex, 204, "text/plain", new byte[0]);
            } else if (path.startsWith("/api/")) {
                route(ex, method, path);
            } else {
                serveStatic(ex, path);
            }
        } catch (ValidationException | IllegalArgumentException e) {
            sendJson(ex, 400, error(e.getMessage()));
        } catch (ProblemNotFoundException e) {
            sendJson(ex, 404, error(e.getMessage()));
        } catch (DuplicateProblemException e) {
            sendJson(ex, 409, error(e.getMessage()));
        } catch (CodeRevException e) {
            LOG.severe("Request failed: " + e.getMessage());
            sendJson(ex, 500, error(e.getMessage()));
        } catch (RuntimeException e) {
            LOG.severe("Unexpected error: " + e);
            sendJson(ex, 500, error("Unexpected server error"));
        } finally {
            ex.close();
        }
    }

    private void route(HttpExchange ex, String method, String path) throws IOException, CodeRevException {
        Matcher m = ID_PATH.matcher(path);
        if ("/api/problems".equals(path) && "GET".equals(method)) {
            Map<String, String> q = query(ex);
            Difficulty d = blank(q.get("difficulty")) ? null : Difficulty.fromString(q.get("difficulty"));
            Integer conf = blank(q.get("confidence")) ? null : Integer.valueOf(q.get("confidence"));
            List<Object> out = new ArrayList<>();
            for (Problem p : problemService.search(blank(q.get("topic")) ? null : q.get("topic"), d, conf,
                    blank(q.get("q")) ? null : q.get("q"))) {
                out.add(problemJson(p));
            }
            sendJson(ex, 200, out);
        } else if ("/api/problems".equals(path) && "POST".equals(method)) {
            Map<String, Object> b = Json.parseObject(body(ex));
            LocalDate solved = blank(str(b, "dateSolved")) ? LocalDate.now() : LocalDate.parse(str(b, "dateSolved"));
            Problem p = problemService.addProblem(str(b, "title"), str(b, "platform"), str(b, "topic"),
                    Difficulty.fromString(requireStr(b, "difficulty")), intVal(b, "confidence"), solved,
                    str(b, "approachNotes"), str(b, "url"));
            sendJson(ex, 201, problemJson(p));
        } else if (m.matches() && m.group(2) == null && "GET".equals(method)) {
            sendJson(ex, 200, problemJson(problemService.getProblem(Long.parseLong(m.group(1)))));
        } else if (m.matches() && m.group(2) == null && "DELETE".equals(method)) {
            problemService.deleteProblem(Long.parseLong(m.group(1)));
            Map<String, Object> ok = Json.obj();
            ok.put("deleted", Long.parseLong(m.group(1)));
            sendJson(ex, 200, ok);
        } else if (m.matches() && m.group(2) != null && "GET".equals(method)) {
            List<Object> out = new ArrayList<>();
            for (RevisionRecord r : revisionService.historyFor(Long.parseLong(m.group(1)))) out.add(revisionJson(r));
            sendJson(ex, 200, out);
        } else if (m.matches() && m.group(2) != null && "POST".equals(method)) {
            Map<String, Object> b = Json.parseObject(body(ex));
            long id = Long.parseLong(m.group(1));
            RevisionRecord r = revisionService.recordRevision(id, intVal(b, "confidence"), intVal(b, "performance"));
            Map<String, Object> out = Json.obj();
            out.put("revision", revisionJson(r));
            out.put("problem", problemJson(problemService.getProblem(id)));
            sendJson(ex, 201, out);
        } else if ("/api/dashboard".equals(path) && "GET".equals(method)) {
            sendJson(ex, 200, dashboard());
        } else if ("/api/analytics".equals(path) && "GET".equals(method)) {
            sendJson(ex, 200, analytics());
        } else if ("/api/topics".equals(path) && "GET".equals(method)) {
            sendJson(ex, 200, problemService.listTopics());
        } else if ("/api/export/csv".equals(path) && "GET".equals(method)) {
            Path tmp = Files.createTempFile("coderev-export", ".csv");
            try {
                csvIO.exportProblems(problemService.listAll(), tmp);
                ex.getResponseHeaders().add("Content-Disposition",
                        "attachment; filename=\"problems-" + LocalDate.now() + ".csv\"");
                send(ex, 200, "text/csv; charset=utf-8", Files.readAllBytes(tmp));
            } finally {
                Files.deleteIfExists(tmp);
            }
        } else if ("/api/import/template".equals(path) && "GET".equals(method)) {
            ex.getResponseHeaders().add("Content-Disposition", "attachment; filename=\"coderev-template.csv\"");
            send(ex, 200, "text/csv; charset=utf-8", CsvImportService.TEMPLATE.getBytes(StandardCharsets.UTF_8));
        } else if ("/api/import/csv".equals(path) && "POST".equals(method)) {
            CsvImportService.ImportReport rep = importService.importCsv(body(ex));
            List<Object> errors = new ArrayList<>();
            for (CsvImportService.Rejection r : rep.getRejected()) {
                Map<String, Object> e = Json.obj();
                e.put("row", r.getRow());
                e.put("title", r.getTitle());
                e.put("message", r.getMessage());
                errors.add(e);
            }
            Map<String, Object> out = Json.obj();
            out.put("total", rep.getTotal());
            out.put("imported", rep.getImported().size());
            out.put("rejected", rep.getRejected().size());
            out.put("importedTitles", new ArrayList<Object>(rep.getImported()));
            out.put("errors", errors);
            sendJson(ex, 200, out);
        } else if ("/api/backup".equals(path) && "POST".equals(method)) {
            String target = "backups/coderev-" + LocalDate.now() + ".ser";
            List<Problem> all = problemService.listAll();
            List<RevisionRecord> hist = revisionService.allHistory();
            backupService.backup(all, hist, Paths.get(target));
            Map<String, Object> out = Json.obj();
            out.put("path", target);
            out.put("problems", all.size());
            out.put("revisions", hist.size());
            sendJson(ex, 200, out);
        } else {
            sendJson(ex, 404, error("No such endpoint: " + method + " " + path));
        }
    }

    // ---------------- payloads ----------------
    private Map<String, Object> dashboard() throws PersistenceException {
        LocalDate today = LocalDate.now();
        AnalyticsService.Summary s = analyticsService.summary();
        List<Object> due = new ArrayList<>();
        for (Problem p : revisionService.dueToday()) {
            Map<String, Object> j = problemJson(p);
            double[] c = scorer.components(p, today);
            Map<String, Object> b = Json.obj();
            b.put("confidenceNeed", c[0]);
            b.put("difficulty", c[1]);
            b.put("recency", c[2]);
            b.put("frequency", c[3]);
            b.put("recencyDays", (long) c[4]);
            j.put("score", scorer.score(p, today));
            j.put("breakdown", b);
            j.put("explanation", scorer.explain(p, today));
            due.add(j);
        }
        Map<String, Object> out = Json.obj();
        out.put("today", today.toString());
        out.put("totalProblems", s.getTotalProblems());
        out.put("dueCount", s.getDueToday());
        out.put("totalRevisions", s.getTotalRevisions());
        out.put("weakestTopic", s.weakestTopic() == null ? null : s.weakestTopic().getTopic());
        out.put("recommendation", due.isEmpty() ? null : due.get(0));
        out.put("due", due);
        return out;
    }

    private Map<String, Object> analytics() throws PersistenceException {
        AnalyticsService.Summary s = analyticsService.summary();
        List<Object> topics = new ArrayList<>();
        for (AnalyticsService.TopicStats t : s.getTopicStats()) {
            Map<String, Object> j = Json.obj();
            j.put("topic", t.getTopic());
            j.put("count", t.getCount());
            j.put("due", t.getDue());
            j.put("averageConfidence", t.getAverageConfidence());
            topics.add(j);
        }
        Map<String, Object> byDiff = Json.obj();
        s.getByDifficulty().forEach((k, v) -> byDiff.put(k.name(), v));
        Map<String, Object> byConf = Json.obj();
        s.getByConfidence().forEach((k, v) -> byConf.put(String.valueOf(k.getLevel()), v));
        Map<String, Object> out = Json.obj();
        out.put("totalProblems", s.getTotalProblems());
        out.put("dueToday", s.getDueToday());
        out.put("totalRevisions", s.getTotalRevisions());
        out.put("weakestTopic", s.weakestTopic() == null ? null : s.weakestTopic().getTopic());
        out.put("topics", topics);
        out.put("byDifficulty", byDiff);
        out.put("byConfidence", byConf);
        return out;
    }

    private static Map<String, Object> problemJson(Problem p) {
        Map<String, Object> j = Json.obj();
        j.put("id", p.getId());
        j.put("title", p.getTitle());
        j.put("platform", p.getPlatform());
        j.put("topic", p.getTopic());
        j.put("difficulty", p.getDifficulty().name());
        j.put("confidence", p.getConfidence().getLevel());
        j.put("dateSolved", str(p.getDateSolved()));
        j.put("lastRevised", str(p.getLastRevised()));
        j.put("nextRevision", str(p.getNextRevision()));
        j.put("revisionCount", p.getRevisionCount());
        j.put("approachNotes", p.getApproachNotes());
        j.put("url", p.getUrl());
        return j;
    }

    private static Map<String, Object> revisionJson(RevisionRecord r) {
        Map<String, Object> j = Json.obj();
        j.put("id", r.getId());
        j.put("problemId", r.getProblemId());
        j.put("revisedAt", r.getRevisedAt().toString());
        j.put("previousConfidence", r.getPreviousConfidence() == null ? null : r.getPreviousConfidence().getLevel());
        j.put("newConfidence", r.getNewConfidence().getLevel());
        j.put("revisionNumber", r.getRevisionNumber());
        j.put("performancePercent", r.getPerformancePercent());
        return j;
    }

    // ---------------- helpers ----------------
    private static String str(Object o) {
        return o == null ? null : o.toString();
    }

    private static String str(Map<String, Object> m, String k) {
        Object v = m.get(k);
        return v == null ? null : v.toString();
    }

    private static String requireStr(Map<String, Object> m, String k) {
        String v = str(m, k);
        if (blank(v)) throw new IllegalArgumentException("Field '" + k + "' is required.");
        return v;
    }

    private static int intVal(Map<String, Object> m, String k) {
        Object v = m.get(k);
        if (!(v instanceof Number)) {
            try {
                return Integer.parseInt(String.valueOf(v).trim());
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("Field '" + k + "' must be a number.");
            }
        }
        return ((Number) v).intValue();
    }

    private static boolean blank(String s) {
        return s == null || s.trim().isEmpty();
    }

    private static Map<String, Object> error(String msg) {
        Map<String, Object> m = Json.obj();
        m.put("error", msg);
        return m;
    }

    private static String body(HttpExchange ex) throws IOException {
        try (InputStream in = ex.getRequestBody()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static Map<String, String> query(HttpExchange ex) {
        Map<String, String> q = new LinkedHashMap<>();
        String raw = ex.getRequestURI().getRawQuery();
        if (raw == null) return q;
        for (String part : raw.split("&")) {
            int i = part.indexOf('=');
            String k = i < 0 ? part : part.substring(0, i);
            String v = i < 0 ? "" : part.substring(i + 1);
            q.put(URLDecoder.decode(k, StandardCharsets.UTF_8), URLDecoder.decode(v, StandardCharsets.UTF_8));
        }
        return q;
    }

    private void sendJson(HttpExchange ex, int status, Object payload) throws IOException {
        send(ex, status, "application/json; charset=utf-8", Json.write(payload).getBytes(StandardCharsets.UTF_8));
    }

    private void send(HttpExchange ex, int status, String type, byte[] data) throws IOException {
        ex.getResponseHeaders().set("Content-Type", type);
        ex.sendResponseHeaders(status, status == 204 ? -1 : data.length);
        if (status != 204) {
            try (OutputStream os = ex.getResponseBody()) {
                os.write(data);
            }
        }
    }

    private void serveStatic(HttpExchange ex, String path) throws IOException {
        if (!Files.isDirectory(staticDir)) {
            send(ex, 404, "text/plain", "React app not built. Run: cd frontend && npm install && npm run build".getBytes(StandardCharsets.UTF_8));
            return;
        }
        Path file = staticDir.resolve(path.substring(1)).normalize();
        if (!file.startsWith(staticDir) || !Files.isRegularFile(file)) {
            file = staticDir.resolve("index.html"); // single-page app fallback
        }
        String name = file.getFileName().toString();
        String type = name.endsWith(".html") ? "text/html; charset=utf-8"
                : name.endsWith(".js") ? "text/javascript"
                : name.endsWith(".css") ? "text/css"
                : name.endsWith(".svg") ? "image/svg+xml"
                : "application/octet-stream";
        send(ex, 200, type, Files.readAllBytes(file));
    }
}
