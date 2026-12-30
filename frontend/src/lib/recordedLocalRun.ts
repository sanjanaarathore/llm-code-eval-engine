/**
 * Sanitized replay of an actual verified local Ollama qwen2.5-coder:3b run
 * executed on 2026-12-30 on Windows (Intel Core i5-1340P, 15.65 GB RAM, CPU-only)
 * against the real Docker Compose stack (PostgreSQL 16 + isolated sandbox-worker).
 *
 * Strictly labeled "Recorded local run" — separate from interactive demo fixtures.
 * Contains zero credentials, zero private data, and no synthetic human review claims.
 */
export interface RecordedLocalRun {
  recordedAt: string;
  modelTag: string;
  modelDigest: string;
  hardware: string;
  comparisonMode: string;
  problemTitle: string;
  prompt: string;
  variants: Array<{
    label: 'A' | 'B';
    strategy: string;
    templateVersion: string;
    requestId: string;
    genMs: number;
    compileMs: number;
    execMs: number;
    tokens: number;
    compiled: boolean;
    status: string;
    passedCount: number;
    totalCount: number;
    errorSummary: string;
    code: string;
  }>;
}

export const RECORDED_LOCAL_RUNS: RecordedLocalRun[] = [
  {
    recordedAt: '2026-12-30T14:04Z',
    modelTag: 'qwen2.5-coder:3b',
    modelDigest: 'f72c60cabf62',
    hardware: '13th Gen Intel Core i5-1340P, 15.65 GB RAM (CPU inference)',
    comparisonMode: 'strategy (temp=0.2, sequential)',
    problemTitle: 'GCD of Two Non-Negative Integers (Real Failure Detected)',
    prompt:
      'Read two non-negative 64-bit integers a and b separated by whitespace. Print their greatest common divisor (GCD(0, 0) = 0). Print only the integer answer. Use Java 21 and public class Solution.',
    variants: [
      {
        label: 'A',
        strategy: 'readable',
        templateVersion: 'strategy-readable-v1',
        requestId: 'chatcmpl-PHVQODWZ5FEJFXRZTJD2BNUPWK',
        genMs: 6247,
        compileMs: 333,
        execMs: 89,
        tokens: 269,
        compiled: true,
        status: 'RUNTIME_ERROR',
        passedCount: 0,
        totalCount: 4,
        errorSummary:
          'ArrayIndexOutOfBoundsException: Index 0 out of bounds for length 0 at Solution.main(Solution.java:3) — read args[] instead of System.in.',
        code: `public class Solution {
    public static void main(String[] args) {
        long a = Long.parseLong(args[0]);
        long b = Long.parseLong(args[1]);
        System.out.println(gcd(a, b));
    }

    public static long gcd(long a, long b) {
        while (b != 0) {
            long temp = b;
            b = a % b;
            a = temp;
        }
        return a;
    }
}`,
      },
      {
        label: 'B',
        strategy: 'efficient',
        templateVersion: 'strategy-efficient-v1',
        requestId: 'chatcmpl-BXVMYTQF6QGF3PM2Y5FE2ARHAQ',
        genMs: 9589,
        compileMs: 390,
        execMs: 92,
        tokens: 322,
        compiled: true,
        status: 'PASSED',
        passedCount: 4,
        totalCount: 4,
        errorSummary: '',
        code: `import java.io.BufferedReader;
import java.io.InputStreamReader;

public class Solution {
    public static void main(String[] args) {
        try (BufferedReader br = new BufferedReader(new InputStreamReader(System.in))) {
            String[] input = br.readLine().split(" ");
            long a = Long.parseLong(input[0]);
            long b = Long.parseLong(input[1]);
            System.out.println(gcd(a, b));
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public static long gcd(long a, long b) {
        while (b != 0) {
            long temp = b;
            b = a % b;
            a = temp;
        }
        return a;
    }
}`,
      },
    ],
  },
];
