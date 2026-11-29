#!/usr/bin/env bash
# Loads demo problems through the REST API (backend must be running).
# Usage: scripts/seed-demo.sh [http://localhost:8080]
BASE=${1:-http://localhost:8080}
d() { date -d "-$1 days" +%F 2>/dev/null || date -v-"$1"d +%F; }
add() {
  curl -s -X POST "$BASE/api/problems" -H 'Content-Type: application/json' \
    -d "{\"title\":\"$1\",\"platform\":\"LeetCode\",\"topic\":\"$2\",\"difficulty\":\"$3\",\"confidence\":$4,\"dateSolved\":\"$(d $5)\",\"approachNotes\":\"$6\",\"url\":\"\"}" > /dev/null
}
add "Two Sum" "Arrays" EASY 4 12 "Hash map of value to index."
add "Longest Substring Without Repeating Characters" "Sliding Window" MEDIUM 2 9 "Window with last-seen index map."
add "Coin Change" "Dynamic Programming" MEDIUM 1 8 "Bottom-up DP over amounts."
add "Edit Distance" "Dynamic Programming" HARD 2 15 "2D DP table of prefixes."
add "Merge Intervals" "Arrays" MEDIUM 3 6 "Sort by start, merge overlaps."
add "Number of Islands" "Graphs" MEDIUM 3 5 "DFS flood fill on the grid."
add "Course Schedule" "Graphs" MEDIUM 2 10 "Topological sort with indegrees."
add "Valid Parentheses" "Stack" EASY 5 3 "Stack of open brackets."
add "Trapping Rain Water" "Two Pointers" HARD 1 14 "Two pointers tracking left and right max."
echo "Seeded demo problems into $BASE"
