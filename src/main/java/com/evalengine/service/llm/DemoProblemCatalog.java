package com.evalengine.service.llm;

import com.evalengine.dto.TestCaseDto;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Curated catalog of 10 deterministic Java 21 demonstration problems with meaningful
 * Variant A vs Variant B algorithmic differences and correctness test cases.
 *
 * <p>All outputs are explicitly labeled as offline demonstration fixtures — never as live AI output.
 */
public final class DemoProblemCatalog {

    private DemoProblemCatalog() {
    }

    public record DemoProblem(
            String id,
            String title,
            String category,
            String difficulty,
            String prompt,
            String className,
            String summaryA,
            String summaryB,
            List<String> keywords,
            List<TestCaseDto.TestCaseInput> defaultTestCases,
            String templateA,
            String templateB
    ) {
        public String renderA(String targetClassName) {
            return templateA.formatted(targetClassName);
        }

        public String renderB(String targetClassName) {
            return templateB.formatted(targetClassName);
        }
    }

    public record DemoProblemSummary(
            String id,
            String title,
            String category,
            String difficulty,
            String prompt,
            String className,
            String summaryA,
            String summaryB,
            List<TestCaseDto.TestCaseInput> defaultTestCases
    ) {
        static DemoProblemSummary from(DemoProblem p) {
            return new DemoProblemSummary(p.id(), p.title(), p.category(), p.difficulty(),
                    p.prompt(), p.className(), p.summaryA(), p.summaryB(), p.defaultTestCases());
        }
    }

    private static final List<DemoProblem> PROBLEMS = List.of(
            new DemoProblem(
                    "sum-integers",
                    "Sum of Integers (1 to N)",
                    "Math",
                    "Easy",
                    "Read a single non-negative integer N from stdin and print the sum of all integers from 1 through N.",
                    "SumIntegers",
                    "O(1) closed-form Gauss formula",
                    "O(N) iterative accumulator loop",
                    List.of("sum", "1 through", "1 to n", "summation", "gauss"),
                    List.of(
                            new TestCaseDto.TestCaseInput("Small N", "10\n", "55"),
                            new TestCaseDto.TestCaseInput("Classic 1000", "1000\n", "500500"),
                            new TestCaseDto.TestCaseInput("Zero edge case", "0\n", "0")
                    ),
                    """
                    import java.util.Scanner;

                    public class %s {
                        public static void main(String[] args) {
                            try (Scanner scanner = new Scanner(System.in)) {
                                long n = scanner.hasNextLong() ? scanner.nextLong() : 1000L;
                                long sum = n * (n + 1) / 2;
                                System.out.println(sum);
                            }
                        }
                    }
                    """,
                    """
                    import java.util.Scanner;

                    public class %s {
                        public static void main(String[] args) {
                            try (Scanner scanner = new Scanner(System.in)) {
                                long n = scanner.hasNextLong() ? scanner.nextLong() : 1000L;
                                long total = 0L;
                                for (long value = 1; value <= n; value++) {
                                    total += value;
                                }
                                System.out.println(total);
                            }
                        }
                    }
                    """
            ),
            new DemoProblem(
                    "fibonacci",
                    "Fibonacci Number",
                    "Dynamic Programming",
                    "Easy",
                    "Read an integer N (0 <= N <= 90) from stdin and print the N-th Fibonacci number where F(0)=0 and F(1)=1.",
                    "FibonacciSolver",
                    "O(N) iterative constant-space loop",
                    "O(N) top-down memoized recursion",
                    List.of("fibonacci", "fib"),
                    List.of(
                            new TestCaseDto.TestCaseInput("Base zero", "0\n", "0"),
                            new TestCaseDto.TestCaseInput("F(10)", "10\n", "55"),
                            new TestCaseDto.TestCaseInput("F(30)", "30\n", "832040")
                    ),
                    """
                    import java.util.Scanner;

                    public class %s {
                        public static void main(String[] args) {
                            try (Scanner scanner = new Scanner(System.in)) {
                                int n = scanner.nextInt();
                                if (n <= 1) {
                                    System.out.println(n);
                                    return;
                                }
                                long prev = 0;
                                long curr = 1;
                                for (int i = 2; i <= n; i++) {
                                    long next = prev + curr;
                                    prev = curr;
                                    curr = next;
                                }
                                System.out.println(curr);
                            }
                        }
                    }
                    """,
                    """
                    import java.util.HashMap;
                    import java.util.Map;
                    import java.util.Scanner;

                    public class %s {
                        private static final Map<Integer, Long> MEMO = new HashMap<>();

                        public static void main(String[] args) {
                            try (Scanner scanner = new Scanner(System.in)) {
                                int n = scanner.nextInt();
                                System.out.println(fib(n));
                            }
                        }

                        private static long fib(int n) {
                            if (n <= 1) {
                                return n;
                            }
                            Long cached = MEMO.get(n);
                            if (cached != null) {
                                return cached;
                            }
                            long value = fib(n - 1) + fib(n - 2);
                            MEMO.put(n, value);
                            return value;
                        }
                    }
                    """
            ),
            new DemoProblem(
                    "prime-check",
                    "Prime Number Check",
                    "Number Theory",
                    "Easy",
                    "Read an integer N from stdin and print true if N is prime, otherwise print false.",
                    "PrimeChecker",
                    "O(sqrt(N)) 6k +/- 1 trial division",
                    "O(sqrt(N)) simple odd-divisor loop",
                    List.of("prime", "primality"),
                    List.of(
                            new TestCaseDto.TestCaseInput("Prime 29", "29\n", "true"),
                            new TestCaseDto.TestCaseInput("Composite 100", "100\n", "false"),
                            new TestCaseDto.TestCaseInput("Edge case 1", "1\n", "false"),
                            new TestCaseDto.TestCaseInput("Smallest prime 2", "2\n", "true")
                    ),
                    """
                    import java.util.Scanner;

                    public class %s {
                        public static void main(String[] args) {
                            try (Scanner scanner = new Scanner(System.in)) {
                                long n = scanner.nextLong();
                                System.out.println(isPrime(n));
                            }
                        }

                        private static boolean isPrime(long n) {
                            if (n <= 1) return false;
                            if (n <= 3) return true;
                            if (n %% 2 == 0 || n %% 3 == 0) return false;
                            for (long d = 5; d * d <= n; d += 6) {
                                if (n %% d == 0 || n %% (d + 2) == 0) {
                                    return false;
                                }
                            }
                            return true;
                        }
                    }
                    """,
                    """
                    import java.util.Scanner;

                    public class %s {
                        public static void main(String[] args) {
                            try (Scanner scanner = new Scanner(System.in)) {
                                long n = scanner.nextLong();
                                if (n < 2) {
                                    System.out.println(false);
                                    return;
                                }
                                boolean prime = true;
                                for (long d = 2; d * d <= n; d++) {
                                    if (n %% d == 0) {
                                        prime = false;
                                        break;
                                    }
                                }
                                System.out.println(prime);
                            }
                        }
                    }
                    """
            ),
            new DemoProblem(
                    "string-reverse",
                    "Reverse a String",
                    "Strings",
                    "Easy",
                    "Read a single line of text from stdin and print the characters reversed.",
                    "StringReverser",
                    "StringBuilder.reverse()",
                    "Explicit char-array two-pointer swap",
                    List.of("reverse", "reversed string", "string reversal"),
                    List.of(
                            new TestCaseDto.TestCaseInput("Word", "evalengine\n", "enignelave"),
                            new TestCaseDto.TestCaseInput("Phrase", "hello world\n", "dlrow olleh"),
                            new TestCaseDto.TestCaseInput("Single char", "x\n", "x")
                    ),
                    """
                    import java.io.BufferedReader;
                    import java.io.IOException;
                    import java.io.InputStreamReader;

                    public class %s {
                        public static void main(String[] args) throws IOException {
                            BufferedReader reader = new BufferedReader(new InputStreamReader(System.in));
                            String line = reader.readLine();
                            System.out.println(line == null ? "" : new StringBuilder(line).reverse());
                        }
                    }
                    """,
                    """
                    import java.io.BufferedReader;
                    import java.io.IOException;
                    import java.io.InputStreamReader;

                    public class %s {
                        public static void main(String[] args) throws IOException {
                            BufferedReader reader = new BufferedReader(new InputStreamReader(System.in));
                            String line = reader.readLine();
                            if (line == null) {
                                System.out.println("");
                                return;
                            }
                            char[] chars = line.toCharArray();
                            int left = 0;
                            int right = chars.length - 1;
                            while (left < right) {
                                char tmp = chars[left];
                                chars[left] = chars[right];
                                chars[right] = tmp;
                                left++;
                                right--;
                            }
                            System.out.println(new String(chars));
                        }
                    }
                    """
            ),
            new DemoProblem(
                    "palindrome",
                    "Palindrome Check",
                    "Strings",
                    "Easy",
                    "Read a line from stdin. Ignoring case and non-alphanumeric characters, print true if it is a palindrome, else false.",
                    "PalindromeChecker",
                    "O(1) extra space two-pointer scan",
                    "Regex normalization + reversed comparison",
                    List.of("palindrome"),
                    List.of(
                            new TestCaseDto.TestCaseInput("Classic phrase", "A man, a plan, a canal: Panama\n", "true"),
                            new TestCaseDto.TestCaseInput("Non-palindrome", "race a car\n", "false"),
                            new TestCaseDto.TestCaseInput("Single word", "Level\n", "true")
                    ),
                    """
                    import java.io.BufferedReader;
                    import java.io.IOException;
                    import java.io.InputStreamReader;

                    public class %s {
                        public static void main(String[] args) throws IOException {
                            BufferedReader reader = new BufferedReader(new InputStreamReader(System.in));
                            String input = reader.readLine();
                            if (input == null) {
                                System.out.println(true);
                                return;
                            }
                            int left = 0;
                            int right = input.length() - 1;
                            boolean ok = true;
                            while (left < right) {
                                while (left < right && !Character.isLetterOrDigit(input.charAt(left))) left++;
                                while (left < right && !Character.isLetterOrDigit(input.charAt(right))) right--;
                                if (Character.toLowerCase(input.charAt(left)) != Character.toLowerCase(input.charAt(right))) {
                                    ok = false;
                                    break;
                                }
                                left++;
                                right--;
                            }
                            System.out.println(ok);
                        }
                    }
                    """,
                    """
                    import java.io.BufferedReader;
                    import java.io.IOException;
                    import java.io.InputStreamReader;

                    public class %s {
                        public static void main(String[] args) throws IOException {
                            BufferedReader reader = new BufferedReader(new InputStreamReader(System.in));
                            String input = reader.readLine();
                            String cleaned = (input == null ? "" : input)
                                    .replaceAll("[^A-Za-z0-9]", "")
                                    .toLowerCase();
                            String reversed = new StringBuilder(cleaned).reverse().toString();
                            System.out.println(cleaned.equals(reversed));
                        }
                    }
                    """
            ),
            new DemoProblem(
                    "array-minmax",
                    "Array Minimum and Maximum",
                    "Arrays",
                    "Easy",
                    "Read N followed by N integers from stdin and print the minimum and maximum separated by a single space.",
                    "ArrayMinMax",
                    "Single-pass O(N) scan with O(1) memory",
                    "Arrays.sort O(N log N) approach",
                    List.of("min and max", "maximum and minimum", "array max", "minmax"),
                    List.of(
                            new TestCaseDto.TestCaseInput("Mixed signs", "5\n4 -2 9 0 7\n", "-2 9"),
                            new TestCaseDto.TestCaseInput("Single element", "1\n42\n", "42 42")
                    ),
                    """
                    import java.util.Scanner;

                    public class %s {
                        public static void main(String[] args) {
                            try (Scanner scanner = new Scanner(System.in)) {
                                int n = scanner.nextInt();
                                long min = Long.MAX_VALUE;
                                long max = Long.MIN_VALUE;
                                for (int i = 0; i < n; i++) {
                                    long val = scanner.nextLong();
                                    if (val < min) min = val;
                                    if (val > max) max = val;
                                }
                                System.out.println(min + " " + max);
                            }
                        }
                    }
                    """,
                    """
                    import java.util.Arrays;
                    import java.util.Scanner;

                    public class %s {
                        public static void main(String[] args) {
                            try (Scanner scanner = new Scanner(System.in)) {
                                int n = scanner.nextInt();
                                long[] values = new long[n];
                                for (int i = 0; i < n; i++) {
                                    values[i] = scanner.nextLong();
                                }
                                Arrays.sort(values);
                                System.out.println(values[0] + " " + values[n - 1]);
                            }
                        }
                    }
                    """
            ),
            new DemoProblem(
                    "binary-search",
                    "Binary Search",
                    "Searching",
                    "Medium",
                    "Read N, then N sorted integers, then a target integer. Print the 0-based index of target or -1 if not found.",
                    "BinarySearchDemo",
                    "Iterative overflow-safe binary search O(log N)",
                    "Recursive binary search helper",
                    List.of("binary search", "sorted array"),
                    List.of(
                            new TestCaseDto.TestCaseInput("Found middle", "5\n1 3 5 7 9\n5\n", "2"),
                            new TestCaseDto.TestCaseInput("Not found", "5\n1 3 5 7 9\n4\n", "-1"),
                            new TestCaseDto.TestCaseInput("First element", "4\n2 4 6 8\n2\n", "0")
                    ),
                    """
                    import java.util.Scanner;

                    public class %s {
                        public static void main(String[] args) {
                            try (Scanner scanner = new Scanner(System.in)) {
                                int n = scanner.nextInt();
                                int[] nums = new int[n];
                                for (int i = 0; i < n; i++) nums[i] = scanner.nextInt();
                                int target = scanner.nextInt();
                                int left = 0;
                                int right = n - 1;
                                int found = -1;
                                while (left <= right) {
                                    int mid = left + (right - left) / 2;
                                    if (nums[mid] == target) {
                                        found = mid;
                                        break;
                                    } else if (nums[mid] < target) {
                                        left = mid + 1;
                                    } else {
                                        right = mid - 1;
                                    }
                                }
                                System.out.println(found);
                            }
                        }
                    }
                    """,
                    """
                    import java.util.Scanner;

                    public class %s {
                        public static void main(String[] args) {
                            try (Scanner scanner = new Scanner(System.in)) {
                                int n = scanner.nextInt();
                                int[] nums = new int[n];
                                for (int i = 0; i < n; i++) nums[i] = scanner.nextInt();
                                int target = scanner.nextInt();
                                System.out.println(search(nums, target, 0, n - 1));
                            }
                        }

                        private static int search(int[] nums, int target, int left, int right) {
                            if (left > right) return -1;
                            int mid = left + (right - left) / 2;
                            if (nums[mid] == target) return mid;
                            return nums[mid] < target
                                    ? search(nums, target, mid + 1, right)
                                    : search(nums, target, left, mid - 1);
                        }
                    }
                    """
            ),
            new DemoProblem(
                    "sorting",
                    "Sort Integers Ascending",
                    "Sorting",
                    "Easy",
                    "Read N followed by N integers from stdin and print them sorted in ascending order separated by spaces.",
                    "IntegerSorter",
                    "Manual merge sort O(N log N) stable",
                    "Java Streams sorted() pipeline",
                    List.of("sort", "sorting", "ascending"),
                    List.of(
                            new TestCaseDto.TestCaseInput("Unsorted", "5\n9 1 5 3 7\n", "1 3 5 7 9"),
                            new TestCaseDto.TestCaseInput("With duplicates", "4\n3 1 3 2\n", "1 2 3 3")
                    ),
                    """
                    import java.util.Scanner;

                    public class %s {
                        public static void main(String[] args) {
                            try (Scanner scanner = new Scanner(System.in)) {
                                int n = scanner.nextInt();
                                int[] arr = new int[n];
                                for (int i = 0; i < n; i++) arr[i] = scanner.nextInt();
                                int[] scratch = new int[n];
                                mergeSort(arr, scratch, 0, n - 1);
                                StringBuilder out = new StringBuilder();
                                for (int i = 0; i < n; i++) {
                                    if (i > 0) out.append(' ');
                                    out.append(arr[i]);
                                }
                                System.out.println(out);
                            }
                        }

                        private static void mergeSort(int[] arr, int[] buf, int lo, int hi) {
                            if (lo >= hi) return;
                            int mid = lo + (hi - lo) / 2;
                            mergeSort(arr, buf, lo, mid);
                            mergeSort(arr, buf, mid + 1, hi);
                            int i = lo, j = mid + 1, k = lo;
                            while (i <= mid && j <= hi) buf[k++] = arr[i] <= arr[j] ? arr[i++] : arr[j++];
                            while (i <= mid) buf[k++] = arr[i++];
                            while (j <= hi) buf[k++] = arr[j++];
                            System.arraycopy(buf, lo, arr, lo, hi - lo + 1);
                        }
                    }
                    """,
                    """
                    import java.util.ArrayList;
                    import java.util.List;
                    import java.util.Scanner;
                    import java.util.stream.Collectors;

                    public class %s {
                        public static void main(String[] args) {
                            try (Scanner scanner = new Scanner(System.in)) {
                                int n = scanner.nextInt();
                                List<Integer> values = new ArrayList<>(n);
                                for (int i = 0; i < n; i++) values.add(scanner.nextInt());
                                String result = values.stream()
                                        .sorted()
                                        .map(String::valueOf)
                                        .collect(Collectors.joining(" "));
                                System.out.println(result);
                            }
                        }
                    }
                    """
            ),
            new DemoProblem(
                    "factorial",
                    "Factorial (BigInteger Safe)",
                    "Math",
                    "Easy",
                    "Read a non-negative integer N from stdin and print N! (exact value using BigInteger).",
                    "FactorialCalc",
                    "Iterative BigInteger multiplication",
                    "Recursive BigInteger multiplication",
                    List.of("factorial", "n!"),
                    List.of(
                            new TestCaseDto.TestCaseInput("Zero", "0\n", "1"),
                            new TestCaseDto.TestCaseInput("Five", "5\n", "120"),
                            new TestCaseDto.TestCaseInput("Twenty", "20\n", "2432902008176640000")
                    ),
                    """
                    import java.math.BigInteger;
                    import java.util.Scanner;

                    public class %s {
                        public static void main(String[] args) {
                            try (Scanner scanner = new Scanner(System.in)) {
                                int n = scanner.nextInt();
                                BigInteger result = BigInteger.ONE;
                                for (int i = 2; i <= n; i++) {
                                    result = result.multiply(BigInteger.valueOf(i));
                                }
                                System.out.println(result);
                            }
                        }
                    }
                    """,
                    """
                    import java.math.BigInteger;
                    import java.util.Scanner;

                    public class %s {
                        public static void main(String[] args) {
                            try (Scanner scanner = new Scanner(System.in)) {
                                int n = scanner.nextInt();
                                System.out.println(factorial(n));
                            }
                        }

                        private static BigInteger factorial(int n) {
                            if (n <= 1) return BigInteger.ONE;
                            return BigInteger.valueOf(n).multiply(factorial(n - 1));
                        }
                    }
                    """
            ),
            new DemoProblem(
                    "frequency-count",
                    "Word Frequency Counter",
                    "Hash Maps",
                    "Medium",
                    "Read a line of lowercase space-separated words from stdin and print each word with its count in alphabetical order as word:count.",
                    "FrequencyCounter",
                    "TreeMap with Map.merge()",
                    "HashMap + manual count check + sorted keys",
                    List.of("frequency", "word count", "histogram", "count occurrences"),
                    List.of(
                            new TestCaseDto.TestCaseInput("Sample words", "java code java eval code java\n", "code:2\neval:1\njava:3"),
                            new TestCaseDto.TestCaseInput("Single word", "hello\n", "hello:1")
                    ),
                    """
                    import java.io.BufferedReader;
                    import java.io.IOException;
                    import java.io.InputStreamReader;
                    import java.util.Map;
                    import java.util.TreeMap;

                    public class %s {
                        public static void main(String[] args) throws IOException {
                            BufferedReader reader = new BufferedReader(new InputStreamReader(System.in));
                            String line = reader.readLine();
                            if (line == null || line.isBlank()) return;
                            Map<String, Integer> counts = new TreeMap<>();
                            for (String word : line.trim().split("\\\\s+")) {
                                counts.merge(word, 1, Integer::sum);
                            }
                            counts.forEach((word, count) -> System.out.println(word + ":" + count));
                        }
                    }
                    """,
                    """
                    import java.io.BufferedReader;
                    import java.io.IOException;
                    import java.io.InputStreamReader;
                    import java.util.ArrayList;
                    import java.util.Collections;
                    import java.util.HashMap;
                    import java.util.List;
                    import java.util.Map;

                    public class %s {
                        public static void main(String[] args) throws IOException {
                            BufferedReader reader = new BufferedReader(new InputStreamReader(System.in));
                            String line = reader.readLine();
                            if (line == null || line.isBlank()) return;
                            Map<String, Integer> counts = new HashMap<>();
                            for (String word : line.trim().split("\\\\s+")) {
                                if (counts.containsKey(word)) {
                                    counts.put(word, counts.get(word) + 1);
                                } else {
                                    counts.put(word, 1);
                                }
                            }
                            List<String> keys = new ArrayList<>(counts.keySet());
                            Collections.sort(keys);
                            for (String word : keys) {
                                System.out.println(word + ":" + counts.get(word));
                            }
                        }
                    }
                    """
            )
    );

    public static List<DemoProblem> all() {
        return PROBLEMS;
    }

    public static List<DemoProblemSummary> summaries() {
        return PROBLEMS.stream().map(DemoProblemSummary::from).toList();
    }

    public static Optional<DemoProblem> findById(String id) {
        if (id == null || id.isBlank()) {
            return Optional.empty();
        }
        return PROBLEMS.stream().filter(p -> p.id().equalsIgnoreCase(id.trim())).findFirst();
    }

    public static Optional<DemoProblem> matchPrompt(String prompt, String problemId) {
        Optional<DemoProblem> byId = findById(problemId);
        if (byId.isPresent()) {
            return byId;
        }
        if (prompt == null || prompt.isBlank()) {
            return Optional.empty();
        }
        // Require an exact normalized prompt match when no catalog ID is provided —
        // never fall back to loose keyword matching (e.g., "sum" inside an unrelated prompt).
        String normalized = normalizePrompt(prompt);
        for (DemoProblem problem : PROBLEMS) {
            if (normalizePrompt(problem.prompt()).equals(normalized)) {
                return Optional.of(problem);
            }
        }
        return Optional.empty();
    }

    private static String normalizePrompt(String value) {
        return value.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    public static String availableTitlesSummary() {
        return String.join(", ", PROBLEMS.stream().map(DemoProblem::title).toList());
    }

    public static boolean isTrustedDemoSource(String sourceCode, String className) {
        if (sourceCode == null || className == null) {
            return false;
        }
        String candidateHash = sha256(sourceCode.strip());
        for (DemoProblem problem : PROBLEMS) {
            if (sha256(problem.renderA(className).strip()).equals(candidateHash)
                    || sha256(problem.renderB(className).strip()).equals(candidateHash)) {
                return true;
            }
        }
        return false;
    }

    private static String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 unavailable", exception);
        }
    }
}
