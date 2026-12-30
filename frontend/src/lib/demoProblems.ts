import type { DemoProblemSummary } from './types';

export interface StaticDemoProblem extends DemoProblemSummary {
  templateA: string;
  templateB: string;
  sampleStdout: string;
}

export const STATIC_DEMO_PROBLEMS: StaticDemoProblem[] = [
  {
    id: 'sum-integers',
    title: 'Sum of Integers (1 to N)',
    category: 'Math',
    difficulty: 'Easy',
    prompt: 'Read a single non-negative integer N from stdin and print the sum of all integers from 1 through N.',
    className: 'SumIntegers',
    summaryA: 'O(1) closed-form Gauss formula',
    summaryB: 'O(N) iterative accumulator loop',
    sampleStdout: '55',
    defaultTestCases: [
      { name: 'Small N', stdin: '10\n', expectedOutput: '55' },
      { name: 'Classic 1000', stdin: '1000\n', expectedOutput: '500500' },
      { name: 'Zero edge case', stdin: '0\n', expectedOutput: '0' },
    ],
    templateA: `import java.util.Scanner;

public class {{CLASS}} {
    public static void main(String[] args) {
        try (Scanner scanner = new Scanner(System.in)) {
            long n = scanner.hasNextLong() ? scanner.nextLong() : 1000L;
            long sum = n * (n + 1) / 2;
            System.out.println(sum);
        }
    }
}`,
    templateB: `import java.util.Scanner;

public class {{CLASS}} {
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
}`,
  },
  {
    id: 'fibonacci',
    title: 'Fibonacci Number',
    category: 'Dynamic Programming',
    difficulty: 'Easy',
    prompt: 'Read an integer N (0 <= N <= 90) from stdin and print the N-th Fibonacci number where F(0)=0 and F(1)=1.',
    className: 'FibonacciSolver',
    summaryA: 'O(N) iterative constant-space loop',
    summaryB: 'O(N) top-down memoized recursion',
    sampleStdout: '55',
    defaultTestCases: [
      { name: 'Base zero', stdin: '0\n', expectedOutput: '0' },
      { name: 'F(10)', stdin: '10\n', expectedOutput: '55' },
      { name: 'F(30)', stdin: '30\n', expectedOutput: '832040' },
    ],
    templateA: `import java.util.Scanner;

public class {{CLASS}} {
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
}`,
    templateB: `import java.util.HashMap;
import java.util.Map;
import java.util.Scanner;

public class {{CLASS}} {
    private static final Map<Integer, Long> MEMO = new HashMap<>();

    public static void main(String[] args) {
        try (Scanner scanner = new Scanner(System.in)) {
            int n = scanner.nextInt();
            System.out.println(fib(n));
        }
    }

    private static long fib(int n) {
        if (n <= 1) return n;
        Long cached = MEMO.get(n);
        if (cached != null) return cached;
        long value = fib(n - 1) + fib(n - 2);
        MEMO.put(n, value);
        return value;
    }
}`,
  },
  {
    id: 'prime-check',
    title: 'Prime Number Check',
    category: 'Number Theory',
    difficulty: 'Easy',
    prompt: 'Read an integer N from stdin and print true if N is prime, otherwise print false.',
    className: 'PrimeChecker',
    summaryA: 'O(sqrt(N)) 6k +/- 1 trial division',
    summaryB: 'O(sqrt(N)) simple odd-divisor loop',
    sampleStdout: 'true',
    defaultTestCases: [
      { name: 'Prime 29', stdin: '29\n', expectedOutput: 'true' },
      { name: 'Composite 100', stdin: '100\n', expectedOutput: 'false' },
      { name: 'Edge case 1', stdin: '1\n', expectedOutput: 'false' },
      { name: 'Smallest prime 2', stdin: '2\n', expectedOutput: 'true' },
    ],
    templateA: `import java.util.Scanner;

public class {{CLASS}} {
    public static void main(String[] args) {
        try (Scanner scanner = new Scanner(System.in)) {
            System.out.println(isPrime(scanner.nextLong()));
        }
    }

    private static boolean isPrime(long n) {
        if (n <= 1) return false;
        if (n <= 3) return true;
        if (n % 2 == 0 || n % 3 == 0) return false;
        for (long d = 5; d * d <= n; d += 6) {
            if (n % d == 0 || n % (d + 2) == 0) return false;
        }
        return true;
    }
}`,
    templateB: `import java.util.Scanner;

public class {{CLASS}} {
    public static void main(String[] args) {
        try (Scanner scanner = new Scanner(System.in)) {
            long n = scanner.nextLong();
            if (n < 2) {
                System.out.println(false);
                return;
            }
            boolean prime = true;
            for (long d = 2; d * d <= n; d++) {
                if (n % d == 0) {
                    prime = false;
                    break;
                }
            }
            System.out.println(prime);
        }
    }
}`,
  },
  {
    id: 'string-reverse',
    title: 'Reverse a String',
    category: 'Strings',
    difficulty: 'Easy',
    prompt: 'Read a single line of text from stdin and print the characters reversed.',
    className: 'StringReverser',
    summaryA: 'StringBuilder.reverse()',
    summaryB: 'Explicit char-array two-pointer swap',
    sampleStdout: 'enignelave',
    defaultTestCases: [
      { name: 'Word', stdin: 'evalengine\n', expectedOutput: 'enignelave' },
      { name: 'Phrase', stdin: 'hello world\n', expectedOutput: 'dlrow olleh' },
      { name: 'Single char', stdin: 'x\n', expectedOutput: 'x' },
    ],
    templateA: `import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;

public class {{CLASS}} {
    public static void main(String[] args) throws IOException {
        BufferedReader reader = new BufferedReader(new InputStreamReader(System.in));
        String line = reader.readLine();
        System.out.println(line == null ? "" : new StringBuilder(line).reverse());
    }
}`,
    templateB: `import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;

public class {{CLASS}} {
    public static void main(String[] args) throws IOException {
        BufferedReader reader = new BufferedReader(new InputStreamReader(System.in));
        String line = reader.readLine();
        if (line == null) { System.out.println(""); return; }
        char[] chars = line.toCharArray();
        for (int l = 0, r = chars.length - 1; l < r; l++, r--) {
            char tmp = chars[l]; chars[l] = chars[r]; chars[r] = tmp;
        }
        System.out.println(new String(chars));
    }
}`,
  },
  {
    id: 'palindrome',
    title: 'Palindrome Check',
    category: 'Strings',
    difficulty: 'Easy',
    prompt: 'Read a line from stdin. Ignoring case and non-alphanumeric characters, print true if it is a palindrome, else false.',
    className: 'PalindromeChecker',
    summaryA: 'O(1) extra space two-pointer scan',
    summaryB: 'Regex normalization + reversed comparison',
    sampleStdout: 'true',
    defaultTestCases: [
      { name: 'Classic phrase', stdin: 'A man, a plan, a canal: Panama\n', expectedOutput: 'true' },
      { name: 'Non-palindrome', stdin: 'race a car\n', expectedOutput: 'false' },
      { name: 'Single word', stdin: 'Level\n', expectedOutput: 'true' },
    ],
    templateA: `import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;

public class {{CLASS}} {
    public static void main(String[] args) throws IOException {
        String input = new BufferedReader(new InputStreamReader(System.in)).readLine();
        if (input == null) { System.out.println(true); return; }
        int left = 0, right = input.length() - 1;
        boolean ok = true;
        while (left < right) {
            while (left < right && !Character.isLetterOrDigit(input.charAt(left))) left++;
            while (left < right && !Character.isLetterOrDigit(input.charAt(right))) right--;
            if (Character.toLowerCase(input.charAt(left)) != Character.toLowerCase(input.charAt(right))) {
                ok = false; break;
            }
            left++; right--;
        }
        System.out.println(ok);
    }
}`,
    templateB: `import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;

public class {{CLASS}} {
    public static void main(String[] args) throws IOException {
        String input = new BufferedReader(new InputStreamReader(System.in)).readLine();
        String cleaned = (input == null ? "" : input)
                .replaceAll("[^A-Za-z0-9]", "")
                .toLowerCase();
        System.out.println(cleaned.equals(new StringBuilder(cleaned).reverse().toString()));
    }
}`,
  },
  {
    id: 'array-minmax',
    title: 'Array Minimum and Maximum',
    category: 'Arrays',
    difficulty: 'Easy',
    prompt: 'Read N followed by N integers from stdin and print the minimum and maximum separated by a single space.',
    className: 'ArrayMinMax',
    summaryA: 'Single-pass O(N) scan with O(1) memory',
    summaryB: 'Arrays.sort O(N log N) approach',
    sampleStdout: '-2 9',
    defaultTestCases: [
      { name: 'Mixed signs', stdin: '5\n4 -2 9 0 7\n', expectedOutput: '-2 9' },
      { name: 'Single element', stdin: '1\n42\n', expectedOutput: '42 42' },
    ],
    templateA: `import java.util.Scanner;

public class {{CLASS}} {
    public static void main(String[] args) {
        try (Scanner scanner = new Scanner(System.in)) {
            int n = scanner.nextInt();
            long min = Long.MAX_VALUE, max = Long.MIN_VALUE;
            for (int i = 0; i < n; i++) {
                long v = scanner.nextLong();
                if (v < min) min = v;
                if (v > max) max = v;
            }
            System.out.println(min + " " + max);
        }
    }
}`,
    templateB: `import java.util.Arrays;
import java.util.Scanner;

public class {{CLASS}} {
    public static void main(String[] args) {
        try (Scanner scanner = new Scanner(System.in)) {
            int n = scanner.nextInt();
            long[] values = new long[n];
            for (int i = 0; i < n; i++) values[i] = scanner.nextLong();
            Arrays.sort(values);
            System.out.println(values[0] + " " + values[n - 1]);
        }
    }
}`,
  },
  {
    id: 'binary-search',
    title: 'Binary Search',
    category: 'Searching',
    difficulty: 'Medium',
    prompt: 'Read N, then N sorted integers, then a target integer. Print the 0-based index of target or -1 if not found.',
    className: 'BinarySearchDemo',
    summaryA: 'Iterative overflow-safe binary search O(log N)',
    summaryB: 'Recursive binary search helper',
    sampleStdout: '2',
    defaultTestCases: [
      { name: 'Found middle', stdin: '5\n1 3 5 7 9\n5\n', expectedOutput: '2' },
      { name: 'Not found', stdin: '5\n1 3 5 7 9\n4\n', expectedOutput: '-1' },
      { name: 'First element', stdin: '4\n2 4 6 8\n2\n', expectedOutput: '0' },
    ],
    templateA: `import java.util.Scanner;

public class {{CLASS}} {
    public static void main(String[] args) {
        try (Scanner scanner = new Scanner(System.in)) {
            int n = scanner.nextInt();
            int[] nums = new int[n];
            for (int i = 0; i < n; i++) nums[i] = scanner.nextInt();
            int target = scanner.nextInt();
            int left = 0, right = n - 1, found = -1;
            while (left <= right) {
                int mid = left + (right - left) / 2;
                if (nums[mid] == target) { found = mid; break; }
                else if (nums[mid] < target) left = mid + 1;
                else right = mid - 1;
            }
            System.out.println(found);
        }
    }
}`,
    templateB: `import java.util.Scanner;

public class {{CLASS}} {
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
}`,
  },
  {
    id: 'sorting',
    title: 'Sort Integers Ascending',
    category: 'Sorting',
    difficulty: 'Easy',
    prompt: 'Read N followed by N integers from stdin and print them sorted in ascending order separated by spaces.',
    className: 'IntegerSorter',
    summaryA: 'Manual merge sort O(N log N) stable',
    summaryB: 'Java Streams sorted() pipeline',
    sampleStdout: '1 3 5 7 9',
    defaultTestCases: [
      { name: 'Unsorted', stdin: '5\n9 1 5 3 7\n', expectedOutput: '1 3 5 7 9' },
      { name: 'With duplicates', stdin: '4\n3 1 3 2\n', expectedOutput: '1 2 3 3' },
    ],
    templateA: `import java.util.Scanner;

public class {{CLASS}} {
    public static void main(String[] args) {
        try (Scanner scanner = new Scanner(System.in)) {
            int n = scanner.nextInt();
            int[] arr = new int[n];
            for (int i = 0; i < n; i++) arr[i] = scanner.nextInt();
            mergeSort(arr, new int[n], 0, n - 1);
            StringBuilder out = new StringBuilder();
            for (int i = 0; i < n; i++) {
                if (i > 0) out.append(' ');
                out.append(arr[i]);
            }
            System.out.println(out);
        }
    }

    private static void mergeSort(int[] a, int[] b, int lo, int hi) {
        if (lo >= hi) return;
        int mid = lo + (hi - lo) / 2;
        mergeSort(a, b, lo, mid);
        mergeSort(a, b, mid + 1, hi);
        int i = lo, j = mid + 1, k = lo;
        while (i <= mid && j <= hi) b[k++] = a[i] <= a[j] ? a[i++] : a[j++];
        while (i <= mid) b[k++] = a[i++];
        while (j <= hi) b[k++] = a[j++];
        System.arraycopy(b, lo, a, lo, hi - lo + 1);
    }
}`,
    templateB: `import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;
import java.util.stream.Collectors;

public class {{CLASS}} {
    public static void main(String[] args) {
        try (Scanner scanner = new Scanner(System.in)) {
            int n = scanner.nextInt();
            List<Integer> values = new ArrayList<>(n);
            for (int i = 0; i < n; i++) values.add(scanner.nextInt());
            System.out.println(values.stream().sorted().map(String::valueOf).collect(Collectors.joining(" ")));
        }
    }
}`,
  },
  {
    id: 'factorial',
    title: 'Factorial (BigInteger Safe)',
    category: 'Math',
    difficulty: 'Easy',
    prompt: 'Read a non-negative integer N from stdin and print N! (exact value using BigInteger).',
    className: 'FactorialCalc',
    summaryA: 'Iterative BigInteger multiplication',
    summaryB: 'Recursive BigInteger multiplication',
    sampleStdout: '120',
    defaultTestCases: [
      { name: 'Zero', stdin: '0\n', expectedOutput: '1' },
      { name: 'Five', stdin: '5\n', expectedOutput: '120' },
      { name: 'Twenty', stdin: '20\n', expectedOutput: '2432902008176640000' },
    ],
    templateA: `import java.math.BigInteger;
import java.util.Scanner;

public class {{CLASS}} {
    public static void main(String[] args) {
        try (Scanner scanner = new Scanner(System.in)) {
            int n = scanner.nextInt();
            BigInteger result = BigInteger.ONE;
            for (int i = 2; i <= n; i++) result = result.multiply(BigInteger.valueOf(i));
            System.out.println(result);
        }
    }
}`,
    templateB: `import java.math.BigInteger;
import java.util.Scanner;

public class {{CLASS}} {
    public static void main(String[] args) {
        try (Scanner scanner = new Scanner(System.in)) {
            System.out.println(factorial(scanner.nextInt()));
        }
    }

    private static BigInteger factorial(int n) {
        if (n <= 1) return BigInteger.ONE;
        return BigInteger.valueOf(n).multiply(factorial(n - 1));
    }
}`,
  },
  {
    id: 'frequency-count',
    title: 'Word Frequency Counter',
    category: 'Hash Maps',
    difficulty: 'Medium',
    prompt: 'Read a line of lowercase space-separated words from stdin and print each word with its count in alphabetical order as word:count.',
    className: 'FrequencyCounter',
    summaryA: 'TreeMap with Map.merge()',
    summaryB: 'HashMap + manual count check + sorted keys',
    sampleStdout: 'code:2\neval:1\njava:3',
    defaultTestCases: [
      { name: 'Sample words', stdin: 'java code java eval code java\n', expectedOutput: 'code:2\neval:1\njava:3' },
      { name: 'Single word', stdin: 'hello\n', expectedOutput: 'hello:1' },
    ],
    templateA: `import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.Map;
import java.util.TreeMap;

public class {{CLASS}} {
    public static void main(String[] args) throws IOException {
        String line = new BufferedReader(new InputStreamReader(System.in)).readLine();
        if (line == null || line.isBlank()) return;
        Map<String, Integer> counts = new TreeMap<>();
        for (String word : line.trim().split("\\\\s+")) {
            counts.merge(word, 1, Integer::sum);
        }
        counts.forEach((word, count) -> System.out.println(word + ":" + count));
    }
}`,
    templateB: `import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class {{CLASS}} {
    public static void main(String[] args) throws IOException {
        String line = new BufferedReader(new InputStreamReader(System.in)).readLine();
        if (line == null || line.isBlank()) return;
        Map<String, Integer> counts = new HashMap<>();
        for (String word : line.trim().split("\\\\s+")) {
            if (counts.containsKey(word)) counts.put(word, counts.get(word) + 1);
            else counts.put(word, 1);
        }
        List<String> keys = new ArrayList<>(counts.keySet());
        Collections.sort(keys);
        for (String word : keys) System.out.println(word + ":" + counts.get(word));
    }
}`,
  },
];

function normalizePrompt(value: string): string {
  return value.trim().replace(/\s+/g, ' ').toLowerCase();
}

export function matchStaticDemoProblem(prompt: string, problemId?: string): StaticDemoProblem | undefined {
  if (problemId) {
    const exact = STATIC_DEMO_PROBLEMS.find((p) => p.id === problemId);
    if (exact) return exact;
    return undefined;
  }
  const normalized = normalizePrompt(prompt);
  if (!normalized) return undefined;
  return STATIC_DEMO_PROBLEMS.find((p) => normalizePrompt(p.prompt) === normalized);
}
