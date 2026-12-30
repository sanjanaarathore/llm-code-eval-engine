package com.evalengine.service.benchmark;

import com.evalengine.dto.TestCaseDto;

import java.util.List;

/**
 * Versioned catalog of 50 original Java 21 coding benchmark problems covering
 * core DS&A topics with explicit I/O contracts, problem families (for leakage-safe
 * dataset splits), and separated visible vs hidden verification cases.
 *
 * <p>No proprietary/copied contest problems. Suite id: {@code codebench-java-core}, version {@code 1.0.0}.
 */
public final class BenchmarkSuiteCatalog {

    public static final String SUITE_ID = "codebench-java-core";
    public static final String SUITE_VERSION = "1.0.0";

    public record BenchmarkProblem(
            String id,
            String family,
            String title,
            String topic,
            String difficulty,
            String className,
            String prompt,
            String provenance,
            List<TestCaseDto.TestCaseInput> visibleTests,
            List<TestCaseDto.TestCaseInput> hiddenTests
    ) {
        public List<TestCaseDto.TestCaseInput> allTests() {
            var all = new java.util.ArrayList<TestCaseDto.TestCaseInput>(visibleTests.size() + hiddenTests.size());
            all.addAll(visibleTests);
            all.addAll(hiddenTests);
            return all;
        }
    }

    public record BenchmarkProblemSummary(
            String id, String family, String title, String topic, String difficulty,
            String className, String prompt, int visibleTestCount, int hiddenTestCount, String provenance
    ) {
        static BenchmarkProblemSummary from(BenchmarkProblem p) {
            return new BenchmarkProblemSummary(p.id(), p.family(), p.title(), p.topic(), p.difficulty(),
                    p.className(), p.prompt(), p.visibleTests().size(), p.hiddenTests().size(), p.provenance());
        }
    }

    private static TestCaseDto.TestCaseInput vis(String name, String stdin, String exp, String cat) {
        return new TestCaseDto.TestCaseInput(name, stdin, exp, cat, "VISIBLE", "CATALOG", true, "NORMALIZED", null);
    }

    private static TestCaseDto.TestCaseInput hid(String name, String stdin, String exp, String cat) {
        return new TestCaseDto.TestCaseInput(name, stdin, exp, cat, "HIDDEN", "CATALOG", true, "NORMALIZED", null);
    }

    private static final List<BenchmarkProblem> PROBLEMS = List.of(
            // 1-5: Arrays
            new BenchmarkProblem("cb-01", "arrays-extrema", "Second Largest Distinct Integer", "Arrays", "Easy", "Solution",
                    "Read an integer N (0 <= N <= 100000) followed by N signed 32-bit integers. Print the second largest distinct integer, or NONE if fewer than two distinct values exist.",
                    "original-codebench-v1",
                    List.of(vis("Basic", "5 4 9 9 2 7", "7", "standard"), vis("Negatives", "4 -8 -2 -5 -2", "-5", "negative"), vis("All equal", "3 5 5 5", "NONE", "duplicate")),
                    List.of(hid("Single", "1 42", "NONE", "boundary"), hid("Empty", "0", "NONE", "empty"), hid("Int extrema", "4 -2147483648 2147483647 0 2147483647", "0", "overflow"))),
            new BenchmarkProblem("cb-02", "arrays-prefix", "Equilibrium Index", "Arrays", "Medium", "Solution",
                    "Read N followed by N integers. Print the smallest 0-based index i where the sum of elements strictly to the left equals the sum strictly to the right, or -1 if none exists.",
                    "original-codebench-v1",
                    List.of(vis("Center", "6 1 7 3 6 5 6", "3", "standard"), vis("None", "3 1 2 3", "-1", "boundary")),
                    List.of(hid("Start", "3 2 1 -1", "0", "boundary"), hid("Single", "1 99", "0", "boundary"))),
            new BenchmarkProblem("cb-03", "arrays-window", "Maximum Subarray Sum", "Arrays", "Medium", "Solution",
                    "Read N (1 <= N <= 100000) followed by N integers. Print the maximum sum of any contiguous non-empty subarray using 64-bit arithmetic.",
                    "original-codebench-v1",
                    List.of(vis("Mixed", "9 -2 1 -3 4 -1 2 1 -5 4", "6", "standard"), vis("All negative", "3 -5 -2 -9", "-2", "negative")),
                    List.of(hid("Single", "1 7", "7", "boundary"), hid("All positive", "4 1 2 3 4", "10", "standard"))),
            new BenchmarkProblem("cb-04", "arrays-rotate", "Left Rotate Array by K", "Arrays", "Easy", "Solution",
                    "Read N, K (K >= 0), then N integers. Print the array rotated left by K positions, space-separated.",
                    "original-codebench-v1",
                    List.of(vis("Rotate 2", "5 2 1 2 3 4 5", "3 4 5 1 2", "standard"), vis("Wrap", "4 6 10 20 30 40", "30 40 10 20", "boundary")),
                    List.of(hid("Zero rot", "3 0 7 8 9", "7 8 9", "boundary"), hid("Single", "1 5 42", "42", "boundary"))),
            new BenchmarkProblem("cb-05", "arrays-zeros", "Move Zeros Preserving Order", "Arrays", "Easy", "Solution",
                    "Read N followed by N integers. Move all zeros to the end while keeping the relative order of non-zero elements. Print space-separated.",
                    "original-codebench-v1",
                    List.of(vis("Mixed", "5 0 1 0 3 12", "1 3 12 0 0", "standard"), vis("No zeros", "3 4 5 6", "4 5 6", "boundary")),
                    List.of(hid("All zeros", "3 0 0 0", "0 0 0", "boundary"))),
            // 6-10: Strings
            new BenchmarkProblem("cb-06", "strings-anagram", "Check Anagram Pair", "Strings", "Easy", "Solution",
                    "Read two lines of ASCII text. Ignoring case and spaces, print true if they are anagrams, else false.",
                    "original-codebench-v1",
                    List.of(vis("Anagram", "Listen\nSilent\n", "true", "standard"), vis("Not anagram", "Hello\nWorld\n", "false", "standard")),
                    List.of(hid("Spaces", "Dormitory\nDirty room\n", "true", "boundary"))),
            new BenchmarkProblem("cb-07", "strings-rle", "Run-Length Encode String", "Strings", "Easy", "Solution",
                    "Read a single non-empty line without spaces and print run-length encoding as char followed by count (e.g. aaabb -> a3b2).",
                    "original-codebench-v1",
                    List.of(vis("Runs", "aaabbc\n", "a3b2c1", "standard"), vis("Single", "x\n", "x1", "boundary")),
                    List.of(hid("Alternating", "abab\n", "a1b1a1b1", "standard"))),
            new BenchmarkProblem("cb-08", "strings-palindrome", "Longest Palindromic Substring Length", "Strings", "Medium", "Solution",
                    "Read one non-empty string with no spaces and print the length of its longest palindromic substring.",
                    "original-codebench-v1",
                    List.of(vis("Odd", "babad\n", "3", "standard"), vis("Even", "cbbd\n", "2", "standard")),
                    List.of(hid("Full", "racecar\n", "7", "boundary"))),
            new BenchmarkProblem("cb-09", "strings-prefix", "Longest Common Prefix", "Strings", "Easy", "Solution",
                    "Read N followed by N lines of words. Print their longest common prefix, or NONE if empty.",
                    "original-codebench-v1",
                    List.of(vis("Common", "3\nflower\nflow\nflight\n", "fl", "standard"), vis("Disjoint", "3\ndog\nracecar\ncar\n", "NONE", "boundary")),
                    List.of(hid("Single", "1\nabc\n", "abc", "boundary"))),
            new BenchmarkProblem("cb-10", "strings-unique", "First Non-Repeating Character", "Strings", "Easy", "Solution",
                    "Read a single line of lowercase letters. Print the first character that appears exactly once, or NONE.",
                    "original-codebench-v1",
                    List.of(vis("First", "swiss\n", "w", "standard"), vis("None", "aabbcc\n", "NONE", "boundary")),
                    List.of(hid("Last", "aabbz\n", "z", "boundary"))),
            // 11-15: Math
            new BenchmarkProblem("cb-11", "math-gcd", "GCD of Two Non-Negative Integers", "Math", "Easy", "Solution",
                    "Read two non-negative 64-bit integers a and b. Print their greatest common divisor.",
                    "original-codebench-v1",
                    List.of(vis("Coprime", "17 13", "1", "standard"), vis("Common", "48 18", "6", "standard")),
                    List.of(hid("Zero arg", "0 25", "25", "boundary"), hid("Both zero", "0 0", "0", "empty"))),
            new BenchmarkProblem("cb-12", "math-lcm", "LCM of Two Positive Integers", "Math", "Easy", "Solution",
                    "Read two positive integers a and b. Print their least common multiple (avoid intermediate overflow).",
                    "original-codebench-v1",
                    List.of(vis("Basic", "12 18", "36", "standard"), vis("Prime", "7 11", "77", "standard")),
                    List.of(hid("Equal", "9 9", "9", "boundary"))),
            new BenchmarkProblem("cb-13", "math-sieve", "Count Primes Below N", "Math", "Medium", "Solution",
                    "Read an integer N (0 <= N <= 1000000). Print the count of prime numbers strictly less than N.",
                    "original-codebench-v1",
                    List.of(vis("Below 10", "10", "4", "standard"), vis("Below 2", "2", "0", "boundary")),
                    List.of(hid("Below 100", "100", "25", "standard"))),
            new BenchmarkProblem("cb-14", "math-powmod", "Modular Exponentiation", "Math", "Medium", "Solution",
                    "Read three non-negative 64-bit integers a, e, m (m >= 1). Print (a^e) mod m.",
                    "original-codebench-v1",
                    List.of(vis("Basic", "2 10 1000", "24", "standard"), vis("Zero exp", "5 0 7", "1", "boundary")),
                    List.of(hid("Mod 1", "123 456 1", "0", "boundary"))),
            new BenchmarkProblem("cb-15", "math-digits", "Sum of Digits (Signed Safe)", "Math", "Easy", "Solution",
                    "Read one signed 64-bit integer and print the sum of its decimal digits (ignoring sign).",
                    "original-codebench-v1",
                    List.of(vis("Pos", "12345", "15", "standard"), vis("Neg", "-908", "17", "negative")),
                    List.of(hid("Zero", "0", "0", "boundary"))),
            // 16-20: Hash Maps
            new BenchmarkProblem("cb-16", "hashmap-twosum", "Two Sum Indices", "Hash Maps", "Easy", "Solution",
                    "Read N, target, then N integers. Print two 0-based indices i < j such that a[i] + a[j] == target, or -1 if none.",
                    "original-codebench-v1",
                    List.of(vis("Found", "4 9 2 7 11 15", "0 1", "standard"), vis("Missing", "3 10 1 2 3", "-1", "boundary")),
                    List.of(hid("Duplicate", "2 6 3 3", "0 1", "duplicate"))),
            new BenchmarkProblem("cb-17", "hashmap-majority", "Majority Element", "Hash Maps", "Easy", "Solution",
                    "Read N followed by N integers. Print the value appearing strictly more than N/2 times, or NONE.",
                    "original-codebench-v1",
                    List.of(vis("Has majority", "7 2 2 1 1 1 2 2", "2", "standard"), vis("No majority", "4 1 2 3 4", "NONE", "boundary")),
                    List.of(hid("Single", "1 9", "9", "boundary"))),
            new BenchmarkProblem("cb-18", "hashmap-subarray", "Subarrays With Sum K", "Hash Maps", "Medium", "Solution",
                    "Read N, K, then N integers (may be negative). Print the number of contiguous subarrays summing to K.",
                    "original-codebench-v1",
                    List.of(vis("Basic", "3 2 1 1 1", "2", "standard"), vis("Negatives", "4 0 1 -1 1 -1", "4", "negative")),
                    List.of(hid("No match", "3 9 1 2 3", "0", "boundary"))),
            new BenchmarkProblem("cb-19", "hashmap-distinct", "Count Distinct Integers", "Hash Maps", "Easy", "Solution",
                    "Read N followed by N integers. Print the count of distinct values.",
                    "original-codebench-v1",
                    List.of(vis("Dups", "6 1 2 2 3 1 4", "4", "duplicate"), vis("Empty", "0", "0", "empty")),
                    List.of(hid("All same", "5 7 7 7 7 7", "1", "duplicate"))),
            new BenchmarkProblem("cb-20", "hashmap-longest", "Longest Consecutive Sequence", "Hash Maps", "Medium", "Solution",
                    "Read N followed by N integers. Print the length of the longest sequence of consecutive integers (ignoring duplicates).",
                    "original-codebench-v1",
                    List.of(vis("Basic", "6 100 4 200 1 3 2", "4", "standard"), vis("Empty", "0", "0", "empty")),
                    List.of(hid("Dups", "5 1 2 2 3 4", "4", "duplicate"))),
            // 21-24: Stacks
            new BenchmarkProblem("cb-21", "stack-parens", "Balanced Brackets", "Stacks", "Easy", "Solution",
                    "Read a single line containing characters from ()[]{}. Print true if brackets are balanced and properly nested, else false.",
                    "original-codebench-v1",
                    List.of(vis("Balanced", "{[()]}\n", "true", "standard"), vis("Mismatch", "([)]\n", "false", "standard")),
                    List.of(hid("Unclosed", "(((\n", "false", "boundary"))),
            new BenchmarkProblem("cb-22", "stack-rpn", "Evaluate Reverse Polish Notation", "Stacks", "Medium", "Solution",
                    "Read one line of space-separated RPN tokens (integers and + - * / with truncating integer division). Print the final value.",
                    "original-codebench-v1",
                    List.of(vis("Expr1", "2 1 + 3 *\n", "9", "standard"), vis("Expr2", "4 13 5 / +\n", "6", "standard")),
                    List.of(hid("Negative", "3 10 - 2 *\n", "-14", "negative"))),
            new BenchmarkProblem("cb-23", "stack-nge", "Next Greater Element", "Stacks", "Medium", "Solution",
                    "Read N followed by N integers. For each element print the first strictly greater element to its right, or -1.",
                    "original-codebench-v1",
                    List.of(vis("Basic", "4 4 5 2 25", "5 25 25 -1", "standard"), vis("Decreasing", "3 9 7 5", "-1 -1 -1", "boundary")),
                    List.of(hid("Single", "1 10", "-1", "boundary"))),
            new BenchmarkProblem("cb-24", "stack-histo", "Largest Rectangle in Histogram", "Stacks", "Hard", "Solution",
                    "Read N followed by N non-negative bar heights. Print the area of the largest rectangle.",
                    "original-codebench-v1",
                    List.of(vis("Classic", "6 2 1 5 6 2 3", "10", "standard"), vis("Two", "2 2 4", "4", "boundary")),
                    List.of(hid("Zero", "3 0 0 0", "0", "empty"))),
            // 25-27: Queues
            new BenchmarkProblem("cb-25", "queue-sliding", "Sliding Window Maximum", "Queues", "Hard", "Solution",
                    "Read N, K (1 <= K <= N), then N integers. Print the maximum of each contiguous window of size K.",
                    "original-codebench-v1",
                    List.of(vis("Classic", "8 3 1 3 -1 -3 5 3 6 7", "3 3 5 5 6 7", "standard"), vis("K=1", "3 1 4 2 9", "4 2 9", "boundary")),
                    List.of(hid("K=N", "3 3 5 1 2", "5", "boundary"))),
            new BenchmarkProblem("cb-26", "queue-josephus", "Josephus Survivor", "Queues", "Medium", "Solution",
                    "Read N (1 <= N <= 1000) and K (1 <= K <= 1000). N people numbered 1..N stand in a circle; every K-th person is removed. Print the survivor number.",
                    "original-codebench-v1",
                    List.of(vis("Classic", "7 3", "4", "standard"), vis("Small", "5 2", "3", "standard")),
                    List.of(hid("One", "1 10", "1", "boundary"))),
            new BenchmarkProblem("cb-27", "queue-bfs-dist", "Shortest Path in Binary Grid", "Queues", "Medium", "Solution",
                    "Read R, C, then R lines of 0 (open) and 1 (wall). Print the shortest 4-directional step count from (0,0) to (R-1,C-1), or -1.",
                    "original-codebench-v1",
                    List.of(vis("Open", "3 3\n0 0 0\n1 1 0\n0 0 0\n", "4", "standard"), vis("Blocked", "2 2\n0 1\n1 0\n", "-1", "boundary")),
                    List.of(hid("1x1", "1 1\n0\n", "0", "boundary"))),
            // 28-31: Searching
            new BenchmarkProblem("cb-28", "search-lower", "Lower Bound Index", "Searching", "Easy", "Solution",
                    "Read N, target, then N sorted integers. Print the first 0-based index with value >= target, or N if all are smaller.",
                    "original-codebench-v1",
                    List.of(vis("Middle", "5 4 1 3 5 7 9", "2", "standard"), vis("Past end", "3 10 1 2 3", "3", "boundary")),
                    List.of(hid("Dups", "5 2 1 2 2 2 3", "1", "duplicate"))),
            new BenchmarkProblem("cb-29", "search-rotated", "Search in Rotated Sorted Array", "Searching", "Medium", "Solution",
                    "Read N, target, then N distinct integers from a rotated sorted array. Print the 0-based index of target, or -1.",
                    "original-codebench-v1",
                    List.of(vis("Found", "7 0 4 5 6 7 0 1 2", "4", "standard"), vis("Missing", "7 3 4 5 6 7 0 1 2", "-1", "boundary")),
                    List.of(hid("Single", "1 5 5", "0", "boundary"))),
            new BenchmarkProblem("cb-30", "search-sqrt", "Integer Square Root", "Searching", "Easy", "Solution",
                    "Read a non-negative 64-bit integer N. Print floor(sqrt(N)) accurately without floating-point rounding error.",
                    "original-codebench-v1",
                    List.of(vis("Perfect", "16", "4", "standard"), vis("Non-perf", "26", "5", "standard")),
                    List.of(hid("Zero", "0", "0", "boundary"), hid("Large", "2147395600", "46340", "overflow"))),
            new BenchmarkProblem("cb-31", "search-peak", "Peak Element Value", "Searching", "Medium", "Solution",
                    "Read N (>= 1) followed by N integers. Print any index i whose value is strictly greater than its neighbors (treat out-of-bounds as -infinity) — if multiple exist print the smallest such index.",
                    "original-codebench-v1",
                    List.of(vis("Single peak", "4 1 2 3 1", "2", "standard"), vis("Flat end", "3 5 3 1", "0", "boundary")),
                    List.of(hid("One", "1 42", "0", "boundary"))),
            // 32-34: Sorting
            new BenchmarkProblem("cb-32", "sort-intervals", "Merge Overlapping Intervals", "Sorting", "Medium", "Solution",
                    "Read N followed by N pairs of integers [start end]. Merge overlapping or touching intervals and print sorted lines `start end`.",
                    "original-codebench-v1",
                    List.of(vis("Overlap", "4\n1 3\n2 6\n8 10\n15 18\n", "1 6\n8 10\n15 18", "standard"), vis("Touch", "2\n1 4\n4 5\n", "1 5", "boundary")),
                    List.of(hid("Single", "1\n5 9\n", "5 9", "boundary"))),
            new BenchmarkProblem("cb-33", "sort-inversions", "Count Array Inversions", "Sorting", "Hard", "Solution",
                    "Read N followed by N integers. Print the count of pairs (i, j) with i < j and a[i] > a[j].",
                    "original-codebench-v1",
                    List.of(vis("Basic", "5 2 4 1 3 5", "3", "standard"), vis("Sorted", "4 1 2 3 4", "0", "boundary")),
                    List.of(hid("Reversed", "4 4 3 2 1", "6", "boundary"))),
            new BenchmarkProblem("cb-34", "sort-kth", "K-th Smallest Element", "Sorting", "Easy", "Solution",
                    "Read N, K (1 <= K <= N), then N integers. Print the K-th smallest value (1-based).",
                    "original-codebench-v1",
                    List.of(vis("Basic", "6 3 7 10 4 3 20 15", "7", "standard"), vis("Min", "3 1 9 2 5", "2", "boundary")),
                    List.of(hid("Dups", "5 3 2 1 2 3 2", "2", "duplicate"))),
            // 35-37: Recursion
            new BenchmarkProblem("cb-35", "recursion-subsets", "Count Subsets Summing to Target", "Recursion", "Medium", "Solution",
                    "Read N (<= 20), target T, then N integers. Print the number of subsets whose elements sum to T.",
                    "original-codebench-v1",
                    List.of(vis("Basic", "4 5 1 2 3 4", "2", "standard"), vis("Zero target", "3 0 1 2 3", "1", "empty")),
                    List.of(hid("Negatives", "3 1 1 -1 1", "3", "negative"))),
            new BenchmarkProblem("cb-36", "recursion-hanoi", "Tower of Hanoi Move Count", "Recursion", "Easy", "Solution",
                    "Read N (0 <= N <= 60). Print the minimum number of moves required to solve Tower of Hanoi for N disks.",
                    "original-codebench-v1",
                    List.of(vis("3 disks", "3", "7", "standard"), vis("0 disks", "0", "0", "boundary")),
                    List.of(hid("10 disks", "10", "1023", "standard"))),
            new BenchmarkProblem("cb-37", "recursion-parens", "Catalan Balanced Parentheses Count", "Recursion", "Medium", "Solution",
                    "Read N (0 <= N <= 19). Print the count of valid balanced parentheses strings with N pairs.",
                    "original-codebench-v1",
                    List.of(vis("N=3", "3", "5", "standard"), vis("N=0", "0", "1", "boundary")),
                    List.of(hid("N=5", "5", "42", "standard"))),
            // 38-39: Linked Lists
            new BenchmarkProblem("cb-38", "list-reverse-k", "Reverse List in Groups of K", "Linked Lists", "Medium", "Solution",
                    "Read N, K (1 <= K <= N), then N integers representing a singly linked list. Reverse every group of K nodes (leave remaining < K nodes untouched) and print space-separated.",
                    "original-codebench-v1",
                    List.of(vis("K=2", "5 2 1 2 3 4 5", "2 1 4 3 5", "standard"), vis("K=3", "5 3 1 2 3 4 5", "3 2 1 4 5", "standard")),
                    List.of(hid("K=1", "3 1 7 8 9", "7 8 9", "boundary"))),
            new BenchmarkProblem("cb-39", "list-dedup", "Remove Duplicates from Sorted List", "Linked Lists", "Easy", "Solution",
                    "Read N followed by N sorted integers. Print unique elements in ascending order separated by spaces, or NONE if N=0.",
                    "original-codebench-v1",
                    List.of(vis("Dups", "5 1 1 2 3 3", "1 2 3", "duplicate"), vis("Empty", "0", "NONE", "empty")),
                    List.of(hid("All same", "3 5 5 5", "5", "duplicate"))),
            // 40-42: Trees
            new BenchmarkProblem("cb-40", "tree-bst-height", "BST Height from Insertions", "Trees", "Easy", "Solution",
                    "Read N followed by N distinct integers inserted sequentially into a BST. Print its height (number of nodes on longest root-to-leaf path; 0 for empty).",
                    "original-codebench-v1",
                    List.of(vis("Balanced", "3 2 1 3", "2", "standard"), vis("Skewed", "4 1 2 3 4", "4", "boundary")),
                    List.of(hid("Empty", "0", "0", "empty"))),
            new BenchmarkProblem("cb-41", "tree-bst-lca", "BST Lowest Common Ancestor", "Trees", "Medium", "Solution",
                    "Read N, u, v, then N distinct integers inserted into a BST (both u and v present). Print the value of their lowest common ancestor.",
                    "original-codebench-v1",
                    List.of(vis("Root", "7 2 8 6 2 8 0 4 7 9", "6", "standard"), vis("Child", "7 2 4 6 2 8 0 4 7 9", "2", "standard")),
                    List.of(hid("Same", "3 1 1 2 1 3", "1", "boundary"))),
            new BenchmarkProblem("cb-42", "tree-level", "Level-Order BST Traversal", "Trees", "Easy", "Solution",
                    "Read N followed by N distinct integers inserted into a BST. Print the level-order traversal space-separated (NONE if N=0).",
                    "original-codebench-v1",
                    List.of(vis("Basic", "5 4 2 6 1 3", "4 2 6 1 3", "standard"), vis("Empty", "0", "NONE", "empty")),
                    List.of(hid("Single", "1 9", "9", "boundary"))),
            // 43-45: Graphs
            new BenchmarkProblem("cb-43", "graph-components", "Count Connected Components", "Graphs", "Easy", "Solution",
                    "Read V (vertices 1..V), E, then E undirected edges (u v). Print the number of connected components.",
                    "original-codebench-v1",
                    List.of(vis("Two", "5 3\n1 2\n2 3\n4 5\n", "2", "standard"), vis("Isolated", "4 0\n", "4", "boundary")),
                    List.of(hid("One", "3 2\n1 2\n2 3\n", "1", "standard"))),
            new BenchmarkProblem("cb-44", "graph-bipartite", "Check Bipartite Graph", "Graphs", "Medium", "Solution",
                    "Read V (1..V), E, then E undirected edges (u v). Print true if the graph is bipartite, else false.",
                    "original-codebench-v1",
                    List.of(vis("Even cycle", "4 4\n1 2\n2 3\n3 4\n4 1\n", "true", "standard"), vis("Triangle", "3 3\n1 2\n2 3\n3 1\n", "false", "standard")),
                    List.of(hid("No edges", "3 0\n", "true", "boundary"))),
            new BenchmarkProblem("cb-45", "graph-dijkstra", "Shortest Weighted Path", "Graphs", "Hard", "Solution",
                    "Read V (1..V), E, source S, target T, then E directed edges (u v w with w >= 0). Print shortest distance S->T or -1.",
                    "original-codebench-v1",
                    List.of(vis("Basic", "4 4 1 4\n1 2 1\n2 3 2\n1 3 5\n3 4 1\n", "4", "standard"), vis("Unreachable", "3 1 1 3\n1 2 4\n", "-1", "boundary")),
                    List.of(hid("Same", "2 0 1 1\n", "0", "boundary"))),
            // 46-47: Greedy
            new BenchmarkProblem("cb-46", "greedy-activities", "Maximum Non-Overlapping Intervals", "Greedy", "Easy", "Solution",
                    "Read N followed by N intervals [start end]. Print the maximum number of non-overlapping intervals (touching endpoints allowed).",
                    "original-codebench-v1",
                    List.of(vis("Basic", "4\n1 3\n2 4\n3 5\n0 6\n", "2", "standard"), vis("Disjoint", "3\n1 2\n3 4\n5 6\n", "3", "standard")),
                    List.of(hid("Empty", "0\n", "0", "empty"))),
            new BenchmarkProblem("cb-47", "greedy-jumps", "Minimum Jumps to End", "Greedy", "Medium", "Solution",
                    "Read N (>= 1) followed by N non-negative max jump lengths. Print minimum jumps from index 0 to N-1, or -1 if unreachable.",
                    "original-codebench-v1",
                    List.of(vis("Reachable", "5 2 3 1 1 4", "2", "standard"), vis("Blocked", "5 3 2 1 0 4", "-1", "boundary")),
                    List.of(hid("Single", "1 0", "0", "boundary"))),
            // 48-50: Dynamic Programming
            new BenchmarkProblem("cb-48", "dp-coins", "Minimum Coin Change", "Dynamic Programming", "Medium", "Solution",
                    "Read amount A (>= 0), K denominations, then K positive coin values. Print minimum coins needed for A, or -1 if impossible.",
                    "original-codebench-v1",
                    List.of(vis("Classic", "11 3 1 2 5", "3", "standard"), vis("Impossible", "3 1 2", "-1", "boundary")),
                    List.of(hid("Zero", "0 2 1 5", "0", "empty"))),
            new BenchmarkProblem("cb-49", "dp-lis", "Longest Increasing Subsequence", "Dynamic Programming", "Medium", "Solution",
                    "Read N followed by N integers. Print the length of the longest strictly increasing subsequence.",
                    "original-codebench-v1",
                    List.of(vis("Classic", "8 10 9 2 5 3 7 101 18", "4", "standard"), vis("Flat", "4 5 5 5 5", "1", "duplicate")),
                    List.of(hid("Empty", "0", "0", "empty"))),
            new BenchmarkProblem("cb-50", "dp-edit-dist", "Levenshtein Edit Distance", "Dynamic Programming", "Hard", "Solution",
                    "Read two lines (strings may be empty). Print the minimum number of single-character insertions, deletions, or substitutions to transform the first into the second.",
                    "original-codebench-v1",
                    List.of(vis("Classic", "kitten\nsitting\n", "3", "standard"), vis("Equal", "code\ncode\n", "0", "boundary")),
                    List.of(hid("Empty", "\nabc\n", "3", "empty")))
    );

    private BenchmarkSuiteCatalog() {
    }

    public static List<BenchmarkProblem> all() {
        return PROBLEMS;
    }

    public static List<BenchmarkProblemSummary> summaries() {
        return PROBLEMS.stream().map(BenchmarkProblemSummary::from).toList();
    }

    public static List<BenchmarkProblem> subset(int count) {
        int clamped = Math.max(1, Math.min(PROBLEMS.size(), count));
        return PROBLEMS.subList(0, clamped);
    }
}
