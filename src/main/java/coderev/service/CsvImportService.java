package coderev.service;

import coderev.exception.CodeRevException;
import coderev.exception.ValidationException;
import coderev.model.Difficulty;
import coderev.util.AppLogger;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Logger;

/**
 * Imports a CSV of solved problems through {@link ProblemService}, so every row
 * gets the same validation, duplicate check and first-revision scheduling as a
 * problem added by hand. Bad rows are rejected with a row number and a reason;
 * good rows are still imported.
 *
 * Template columns (header row required, order free, names case-insensitive):
 *   title, topic, difficulty, confidence      required
 *   date_solved, platform, link, notes        optional
 */
public class CsvImportService {
    private static final Logger LOG = AppLogger.getLogger(CsvImportService.class);

    public static final String TEMPLATE =
            "title,topic,difficulty,confidence,date_solved,platform,link,notes\n"
            + "Two Sum,Arrays,EASY,4,2026-11-10,LeetCode,https://leetcode.com/problems/two-sum/,Hash map of value to index\n"
            + "Coin Change,Dynamic Programming,MEDIUM,2,2026-11-12,LeetCode,,\"Bottom-up DP, one pass per coin\"\n"
            + "Trapping Rain Water,Two Pointers,HARD,1,2026-11-15,LeetCode,,Track left and right max\n";

    private final ProblemService problemService;

    public CsvImportService(ProblemService problemService) {
        this.problemService = problemService;
    }

    public ImportReport importCsv(String csvText) throws ValidationException {
        List<List<String>> rows = parse(csvText);
        if (rows.isEmpty()) {
            throw new ValidationException("The CSV file is empty.");
        }
        Map<String, Integer> col = headerIndex(rows.get(0));
        for (String required : new String[] {"title", "topic", "difficulty", "confidence"}) {
            if (!col.containsKey(required)) {
                throw new ValidationException("Missing required column '" + required
                        + "'. Expected header: title,topic,difficulty,confidence,date_solved,platform,link,notes");
            }
        }
        ImportReport report = new ImportReport();
        for (int i = 1; i < rows.size(); i++) {
            List<String> r = rows.get(i);
            if (r.stream().allMatch(String::isBlank)) {
                continue;
            }
            int rowNo = i + 1; // 1 = header
            String title = cell(r, col, "title");
            report.total++;
            try {
                String dateText = cell(r, col, "date_solved");
                LocalDate solved = dateText.isEmpty() ? LocalDate.now() : LocalDate.parse(dateText);
                String platform = cell(r, col, "platform");
                int confidence = parseInt(cell(r, col, "confidence"));
                problemService.addProblem(title, platform.isEmpty() ? "LeetCode" : platform,
                        cell(r, col, "topic"), parseDifficulty(cell(r, col, "difficulty")), confidence,
                        solved, cell(r, col, "notes"), cell(r, col, "link"));
                report.imported.add(title);
            } catch (DateTimeParseException e) {
                report.reject(rowNo, title, "date_solved must look like 2026-11-30");
            } catch (CodeRevException | IllegalArgumentException e) {
                report.reject(rowNo, title, e.getMessage());
            }
        }
        LOG.info("CSV import: " + report.imported.size() + " imported, " + report.rejected.size() + " rejected");
        return report;
    }

    private static Difficulty parseDifficulty(String v) throws ValidationException {
        try {
            return Difficulty.fromString(v);
        } catch (IllegalArgumentException e) {
            throw new ValidationException("Difficulty must be EASY, MEDIUM or HARD, got '" + v + "'.");
        }
    }

    private static int parseInt(String v) throws ValidationException {
        try {
            return Integer.parseInt(v.trim());
        } catch (NumberFormatException e) {
            throw new ValidationException("Confidence must be a number from 1 to 5, got '" + v + "'.");
        }
    }

    private static String cell(List<String> row, Map<String, Integer> col, String name) {
        Integer i = col.get(name);
        return i == null || i >= row.size() ? "" : row.get(i).trim();
    }

    private static Map<String, Integer> headerIndex(List<String> header) {
        Map<String, Integer> idx = new HashMap<>();
        for (int i = 0; i < header.size(); i++) {
            String key = header.get(i).toLowerCase(Locale.ROOT).replaceAll("[^a-z]", "");
            switch (key) {
                case "title": case "name": case "problem": idx.putIfAbsent("title", i); break;
                case "topic": case "category": idx.putIfAbsent("topic", i); break;
                case "difficulty": case "level": idx.putIfAbsent("difficulty", i); break;
                case "confidence": idx.putIfAbsent("confidence", i); break;
                case "datesolved": case "date": case "solved": idx.putIfAbsent("date_solved", i); break;
                case "platform": case "site": idx.putIfAbsent("platform", i); break;
                case "link": case "url": idx.putIfAbsent("link", i); break;
                case "notes": case "approachnotes": case "approach": idx.putIfAbsent("notes", i); break;
                default: break; // unknown columns are ignored
            }
        }
        return idx;
    }

    /** RFC 4180 style parser: quoted fields, escaped quotes, commas and newlines inside quotes. */
    static List<List<String>> parse(String text) {
        List<List<String>> rows = new ArrayList<>();
        if (text == null) {
            return rows;
        }
        if (text.startsWith("\uFEFF")) {
            text = text.substring(1);
        }
        List<String> row = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < text.length() && text.charAt(i + 1) == '"') {
                        cur.append('"');
                        i++;
                    } else {
                        inQuotes = false;
                    }
                } else {
                    cur.append(c);
                }
            } else if (c == '"') {
                inQuotes = true;
            } else if (c == ',') {
                row.add(cur.toString());
                cur.setLength(0);
            } else if (c == '\n' || c == '\r') {
                if (c == '\r' && i + 1 < text.length() && text.charAt(i + 1) == '\n') {
                    i++;
                }
                row.add(cur.toString());
                cur.setLength(0);
                rows.add(row);
                row = new ArrayList<>();
            } else {
                cur.append(c);
            }
        }
        if (cur.length() > 0 || !row.isEmpty()) {
            row.add(cur.toString());
            rows.add(row);
        }
        return rows;
    }

    /** Outcome of one import. */
    public static final class ImportReport {
        int total;
        final List<String> imported = new ArrayList<>();
        final List<Rejection> rejected = new ArrayList<>();

        void reject(int row, String title, String message) {
            rejected.add(new Rejection(row, title, message));
        }

        public int getTotal() { return total; }
        public List<String> getImported() { return imported; }
        public List<Rejection> getRejected() { return rejected; }
    }

    /** One rejected row: its line in the file (header is row 1), title and reason. */
    public static final class Rejection {
        private final int row;
        private final String title;
        private final String message;

        Rejection(int row, String title, String message) {
            this.row = row;
            this.title = title;
            this.message = message;
        }

        public int getRow() { return row; }
        public String getTitle() { return title; }
        public String getMessage() { return message; }
    }
}
