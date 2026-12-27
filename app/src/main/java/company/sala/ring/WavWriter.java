package company.sala.ring;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;

/** Writes a canonical little-endian PCM WAV file without third-party dependencies. */
final class WavWriter implements AutoCloseable {
    private final RandomAccessFile file;
    private final int rate;
    private final int channels;
    private long bytes;
    private boolean closed;

    WavWriter(File destination, int rate, int channels) throws IOException {
        if (rate < 8000 || rate > 192000 || channels < 1 || channels > 2)
            throw new IOException("Unsupported sample rate or channel count.");
        this.rate = rate;
        this.channels = channels;
        file = new RandomAccessFile(destination, "rw");
        try {
            file.setLength(0);
            file.write(new byte[44]);
        } catch (IOException e) {
            file.close();
            throw e;
        }
    }

    void write(ByteBuffer source, int offset, int length) throws IOException {
        if (closed || length < 0 || length % (channels * 2) != 0 ||
                offset < 0 || offset > source.limit() - length ||
                bytes + length > 0xffff_ffffL - 36)
            throw new IOException("Invalid PCM block.");
        ByteBuffer copy = source.duplicate();
        copy.position(offset).limit(offset + length);
        byte[] scratch = new byte[Math.min(16384, Math.max(1, length))];
        while (copy.hasRemaining()) {
            int count = Math.min(copy.remaining(), scratch.length);
            copy.get(scratch, 0, count);
            file.write(scratch, 0, count);
        }
        bytes += length;
    }

    long frames() { return bytes / (channels * 2); }

    private void le(long n, int count) throws IOException {
        for (int i = 0; i < count; i++) file.write((int)(n >>> (8 * i)) & 255);
    }

    @Override public void close() throws IOException {
        if (closed) return;
        closed = true;
        try {
            file.seek(0);
            file.writeBytes("RIFF"); le(bytes + 36, 4);
            file.writeBytes("WAVEfmt "); le(16, 4);
            le(1, 2); le(channels, 2); le(rate, 4);
            le(rate * channels * 2L, 4); le(channels * 2, 2); le(16, 2);
            file.writeBytes("data"); le(bytes, 4);
        } finally { file.close(); }
    }
}
