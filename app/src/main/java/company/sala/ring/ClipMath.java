package company.sala.ring;

final class ClipMath {
    private ClipMath() {}
    // Find the first frame at or after the requested time, clamped to this PCM block.
    static int frameAt(long deltaUs, int rate, int limit) {
        if (deltaUs <= 0) return 0;
        if (deltaUs >= (long) limit * 1_000_000L / rate + 1) return limit;
        return (int)Math.min(limit, (deltaUs * rate + 999_999L) / 1_000_000L);
    }
}
