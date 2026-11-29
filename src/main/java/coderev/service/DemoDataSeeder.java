package coderev.service;

import coderev.dao.Database;
import coderev.dao.JdbcProblemDao;
import coderev.dao.JdbcRevisionDao;
import coderev.dao.ProblemDao;
import coderev.exception.CodeRevException;
import coderev.model.ConfidenceLevel;
import coderev.model.Difficulty;
import coderev.model.Problem;
import coderev.model.RevisionRecord;
import coderev.util.AppLogger;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.logging.Logger;

/** Loads realistic demo data (solved problems plus revision history) for a presentation.
 *  Everything goes through the normal services and DAOs; dates are relative to today. */
public class DemoDataSeeder {
    private static final Logger LOG = AppLogger.getLogger(DemoDataSeeder.class);

    private final Database db;
    private final ProblemDao problemDao;
    private final JdbcRevisionDao revisionDao;
    private final ProblemService problemService;
    private final RevisionScheduler scheduler;

    public DemoDataSeeder(Database db, ProblemDao problemDao, JdbcRevisionDao revisionDao,
                          ProblemService problemService, RevisionScheduler scheduler) {
        this.db = db;
        this.problemDao = problemDao;
        this.revisionDao = revisionDao;
        this.problemService = problemService;
        this.scheduler = scheduler;
    }

    /** Each revision: days ago, new confidence, performance percent. */
    private static int[] rev(int daysAgo, int confidence, int performance) {
        return new int[] {daysAgo, confidence, performance};
    }

    /** @return number of problems inserted, or 0 when the database already had data. */
    public int seedIfEmpty() throws CodeRevException {
        if (problemDao.count() > 0) {
            return 0;
        }
        Object[][] demo = {
            {"Two Sum", "Arrays", Difficulty.EASY, 3, 34, "Hash map from value to index gives O(n).",
                "https://leetcode.com/problems/two-sum/", new int[][] {rev(27, 4, 90), rev(14, 5, 100)}},
            {"Best Time to Buy and Sell Stock", "Arrays", Difficulty.EASY, 4, 30, "Track the minimum price so far and the best profit.",
                "https://leetcode.com/problems/best-time-to-buy-and-sell-stock/", new int[][] {rev(20, 5, 95)}},
            {"Valid Parentheses", "Stack", Difficulty.EASY, 3, 26, "Push openers, pop and match on closers.",
                "https://leetcode.com/problems/valid-parentheses/", new int[][] {rev(12, 4, 85)}},
            {"Longest Substring Without Repeating Characters", "Sliding Window", Difficulty.MEDIUM, 2, 24,
                "Window with a last-seen index map; move the left edge past duplicates.",
                "https://leetcode.com/problems/longest-substring-without-repeating-characters/",
                new int[][] {rev(15, 3, 70), rev(6, 3, 75)}},
            {"Merge Intervals", "Arrays", Difficulty.MEDIUM, 3, 21, "Sort by start, then merge overlapping neighbours.",
                "https://leetcode.com/problems/merge-intervals/", new int[][] {rev(9, 4, 80)}},
            {"Number of Islands", "Graphs", Difficulty.MEDIUM, 3, 18, "DFS flood fill on the grid, count the starts.",
                "https://leetcode.com/problems/number-of-islands/", new int[][] {}},
            {"Course Schedule", "Graphs", Difficulty.MEDIUM, 2, 16, "Topological sort with in-degrees (Kahn's algorithm).",
                "https://leetcode.com/problems/course-schedule/", new int[][] {rev(8, 2, 55)}},
            {"Coin Change", "Dynamic Programming", Difficulty.MEDIUM, 1, 14, "Bottom-up DP over amounts; dp[a] = min(dp[a - c] + 1).",
                "https://leetcode.com/problems/coin-change/", new int[][] {rev(7, 2, 50)}},
            {"Edit Distance", "Dynamic Programming", Difficulty.HARD, 2, 11, "2D DP table over prefixes of both strings.",
                "https://leetcode.com/problems/edit-distance/", new int[][] {}},
            {"Trapping Rain Water", "Two Pointers", Difficulty.HARD, 1, 6, "Two pointers tracking the left and right maximum.",
                "https://leetcode.com/problems/trapping-rain-water/", new int[][] {}},
            {"Binary Tree Level Order Traversal", "Trees", Difficulty.MEDIUM, 4, 4, "BFS with a queue, one list per level.",
                "https://leetcode.com/problems/binary-tree-level-order-traversal/", new int[][] {}},
        };
        LocalDate today = LocalDate.now();
        int count = 0;
        for (Object[] d : demo) {
            Problem p = problemService.addProblem((String) d[0], "LeetCode", (String) d[1], (Difficulty) d[2],
                    (Integer) d[3], today.minusDays((Integer) d[4]), (String) d[5], (String) d[6]);
            applyRevisions(p, (int[][]) d[7], today);
            count++;
        }
        LOG.info("Seeded " + count + " demo problems");
        return count;
    }

    private void applyRevisions(Problem p, int[][] revisions, LocalDate today) throws CodeRevException {
        if (revisions.length == 0) {
            return;
        }
        db.inTransaction(conn -> {
            for (int[] r : revisions) {
                LocalDate day = today.minusDays(r[0]);
                ConfidenceLevel next = ConfidenceLevel.fromLevel(r[1]);
                revisionDao.insert(conn, new RevisionRecord(p.getId(), day.atTime(LocalTime.of(18, 30)),
                        p.getConfidence(), next, p.getRevisionCount() + 1, r[2]));
                p.setLastRevised(day);
                p.setConfidence(next);
                p.setRevisionCount(p.getRevisionCount() + 1);
                p.setNextRevision(scheduler.computeNextRevision(p, next, day));
            }
            ((JdbcProblemDao) problemDao).update(conn, p);
            return null;
        });
    }
}
