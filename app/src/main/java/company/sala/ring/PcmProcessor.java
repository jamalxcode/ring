package company.sala.ring;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/** Streaming PCM downmix plus optional box-filter downsampling. Input is interleaved little-endian PCM. */
final class PcmProcessor {
    static final int PCM_16 = 2, PCM_8 = 3, PCM_FLOAT = 4;
    private final int inputRate, outputRate, inputChannels, outputChannels, encoding, sampleBytes;
    private final WavWriter writer;
    private final ByteBuffer output = ByteBuffer.allocate(16384).order(ByteOrder.LITTLE_ENDIAN);
    private long phase;
    private double sumLeft, sumRight;
    private int sumCount;

    PcmProcessor(WavWriter writer, int rate, int channels, int encoding, boolean compact) throws IOException {
        if (rate < 8000 || rate > 192000 || channels < 1 || channels > 8)
            throw new IOException("Unsupported sample rate or channel count.");
        this.writer = writer;
        this.inputRate = rate;
        this.outputRate = compact ? Math.min(rate, 24000) : rate;
        inputChannels = channels;
        outputChannels = Math.min(channels, 2);
        this.encoding = encoding;
        sampleBytes = switch (encoding) {
            case PCM_8 -> 1;
            case PCM_16 -> 2;
            case PCM_FLOAT -> 4;
            default -> throw new IOException("Unsupported PCM encoding.");
        };
    }

    int frameBytes() { return inputChannels * sampleBytes; }
    int outputRate() { return outputRate; }

    void write(ByteBuffer data, int offset, int frames, JobControl control) throws IOException {
        long end = (long)offset + (long)frames * frameBytes();
        if (offset < 0 || frames < 0 || end > data.limit()) throw new IOException("Invalid PCM range.");
        ByteBuffer in = data.duplicate().order(ByteOrder.LITTLE_ENDIAN);
        in.position(offset);
        for (int i=0; i<frames; i++) {
            if ((i & 4095) == 0) control.check();
            double left = sample(in);
            double right = inputChannels == 1 ? left : sample(in);
            // Equal-weight fold of additional channels into both sides. Avoids overflow,
            // retains the dialogue/center channels, and does not assume an OEM channel mask.
            if (inputChannels > 2) {
                double extra = 0;
                for (int c=2;c<inputChannels;c++) extra += sample(in);
                double denominator = 1.0 + 0.5 * (inputChannels - 2);
                left = (left + 0.5 * extra) / denominator;
                right = (right + 0.5 * extra) / denominator;
            }
            accept(left, right);
        }
    }

    void silence(long frames, JobControl control) throws IOException {
        for (long i=0;i<frames;i++) {
            if ((i & 4095) == 0) control.check();
            accept(0,0);
        }
    }

    private double sample(ByteBuffer in) {
        return switch (encoding) {
            case PCM_8 -> ((in.get() & 255) - 128) * 256.0;
            case PCM_FLOAT -> {
                float value = in.getFloat();
                yield Float.isFinite(value) ? Math.max(-1, Math.min(1, value))*32767.0 : 0;
            }
            default -> in.getShort();
        };
    }

    private void accept(double l, double r) throws IOException {
        sumLeft += l; sumRight += r; sumCount++;
        phase += outputRate;
        if (phase >= inputRate) {
            phase -= inputRate;
            emit(sumLeft/sumCount, sumRight/sumCount);
            sumLeft = sumRight = 0; sumCount=0;
        }
    }

    private void emit(double left,double right) throws IOException {
        if (output.remaining() < outputChannels*2) flush();
        output.putShort(clamp(left));
        if (outputChannels==2) output.putShort(clamp(right));
    }

    private static short clamp(double n) { return (short)Math.max(-32768, Math.min(32767, Math.round(n))); }

    private void flush() throws IOException {
        output.flip();
        if (output.hasRemaining()) writer.write(output, 0, output.remaining());
        output.clear();
    }

    void finish() throws IOException { flush(); }
}
