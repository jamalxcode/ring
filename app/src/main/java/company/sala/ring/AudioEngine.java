package company.sala.ring;

import android.media.AudioFormat;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMetadataRetriever;
import android.os.SystemClock;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;

final class AudioEngine {
    private record Track(int index, MediaFormat format) {}

    private static Track firstAudio(MediaExtractor ex) throws IOException {
        for (int i = 0; i < ex.getTrackCount(); i++) {
            MediaFormat format = ex.getTrackFormat(i);
            String mime = format.getString(MediaFormat.KEY_MIME);
            if (mime != null && mime.startsWith("audio/"))
                return new Track(i, format);
        }
        throw new IOException("This file contains no supported audio track.");
    }

    static long durationMs(File source) throws Exception {
        MediaExtractor ex = new MediaExtractor();
        try {
            ex.setDataSource(source.getAbsolutePath());
            MediaFormat f = firstAudio(ex).format();
            if (f.containsKey(MediaFormat.KEY_DURATION)) {
                long duration = f.getLong(MediaFormat.KEY_DURATION) / 1000L;
                if (duration > 0) return duration;
            }
        } finally { ex.release(); }
        MediaMetadataRetriever retriever = new MediaMetadataRetriever();
        try {
            retriever.setDataSource(source.getAbsolutePath());
            String duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            if (duration == null || Long.parseLong(duration) <= 0)
                throw new IOException("Could not determine audio duration.");
            return Long.parseLong(duration);
        } finally { retriever.release(); }
    }

    static void convert(File source, File target, long startMs, long endMs) throws Exception {
        if (startMs < 0 || endMs <= startMs || endMs - startMs > 60_000)
            throw new IOException("Select a segment of no more than 60 seconds.");
        long startUs = startMs * 1000L, endUs = endMs * 1000L;
        MediaExtractor ex = new MediaExtractor();
        MediaCodec decoder = null;
        WavWriter wav = null;
        boolean successful = false;
        try {
            ex.setDataSource(source.getAbsolutePath());
            Track track = firstAudio(ex);
            MediaFormat input = track.format();
            ex.selectTrack(track.index());
            ex.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC);
            if ("audio/raw".equals(input.getString(MediaFormat.KEY_MIME))) {
                writeRaw(ex, input, target, startUs, endUs);
                successful = true;
                return;
            }
            input.setInteger(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_16BIT);
            decoder = MediaCodec.createDecoderByType(input.getString(MediaFormat.KEY_MIME));
            decoder.configure(input, null, null, 0);
            decoder.start();

            boolean inputDone = false, outputDone = false;
            int rate = 0, channels = 0;
            long lastProgress = SystemClock.elapsedRealtime();
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();

            while (!outputDone) {
                if (Thread.currentThread().isInterrupted())
                    throw new InterruptedException("Conversion canceled.");
                if (SystemClock.elapsedRealtime() - lastProgress > 20_000L)
                    throw new IOException("The audio decoder stopped responding.");

                if (!inputDone) {
                    int index = decoder.dequeueInputBuffer(5000);
                    if (index >= 0) {
                        ByteBuffer buffer = decoder.getInputBuffer(index);
                        if (buffer == null) throw new IOException("Missing decoder input buffer.");
                        buffer.clear();
                        long pts = ex.getSampleTime();
                        int length = pts < 0 ? -1 : ex.readSampleData(buffer, 0);
                        if (length < 0 || pts >= endUs + 500_000L) {
                            decoder.queueInputBuffer(index, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            inputDone = true;
                        } else {
                            if ((ex.getSampleFlags() & MediaExtractor.SAMPLE_FLAG_ENCRYPTED) != 0)
                                throw new IOException("Encrypted audio cannot be converted.");
                            decoder.queueInputBuffer(index, 0, length, pts, 0);
                            ex.advance();
                        }
                        lastProgress = SystemClock.elapsedRealtime();
                    }
                }

                int index = decoder.dequeueOutputBuffer(info, 5000);
                if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    MediaFormat format = decoder.getOutputFormat();
                    int newRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE);
                    int newChannels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                    int encoding = format.containsKey(MediaFormat.KEY_PCM_ENCODING)
                            ? format.getInteger(MediaFormat.KEY_PCM_ENCODING)
                            : AudioFormat.ENCODING_PCM_16BIT;
                    if (encoding != AudioFormat.ENCODING_PCM_16BIT)
                        throw new IOException("The decoder did not provide 16-bit PCM.");
                    if (wav != null && (newRate != rate || newChannels != channels))
                        throw new IOException("Audio format changes mid-track.");
                    rate = newRate;
                    channels = newChannels;
                    if (wav == null) wav = new WavWriter(target, rate, channels);
                    lastProgress = SystemClock.elapsedRealtime();
                } else if (index >= 0) {
                    try {
                        if (info.size > 0 && (info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                            if (wav == null) throw new IOException("Decoder did not announce an audio format.");
                            ByteBuffer pcm = decoder.getOutputBuffer(index);
                            if (pcm == null) throw new IOException("Missing decoder output buffer.");
                            int frameSize = channels * 2;
                            int frameCount = info.size / frameSize;
                            int first = ClipMath.frameAt(startUs - info.presentationTimeUs, rate, frameCount);
                            int last = ClipMath.frameAt(endUs - info.presentationTimeUs, rate, frameCount);
                            // Limit total output in case a malformed file supplies overlapping timestamps.
                            int count = (int)Math.min(Math.max(0, last - first),
                                    Math.max(0, ((endMs - startMs) * rate / 1000L) - wav.frames()));
                            if (count > 0) {
                                pcm.clear();
                                wav.write(pcm, info.offset + first * frameSize, count * frameSize);
                            }
                            if (last < frameCount || wav.frames() >= (endMs - startMs) * rate / 1000L)
                                outputDone = true;
                        }
                        if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) outputDone = true;
                        lastProgress = SystemClock.elapsedRealtime();
                    } finally { decoder.releaseOutputBuffer(index, false); }
                }
            }
            if (wav == null || wav.frames() == 0) throw new IOException("No audio in the selected segment.");
            wav.close();
            wav = null;
            successful = true;
        } finally {
            if (decoder != null) {
                try { decoder.stop(); } catch (Exception ignored) {}
                try { decoder.release(); } catch (Exception ignored) {}
            }
            ex.release();
            if (wav != null) try { wav.close(); } catch (Exception ignored) {}
            if (!successful) target.delete();
        }
    }
    private static void writeRaw(MediaExtractor ex, MediaFormat format, File target,
                                 long startUs, long endUs) throws Exception {
        int rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE);
        int channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
        int encoding = format.containsKey(MediaFormat.KEY_PCM_ENCODING)
                ? format.getInteger(MediaFormat.KEY_PCM_ENCODING) : AudioFormat.ENCODING_PCM_16BIT;
        if (encoding != AudioFormat.ENCODING_PCM_16BIT)
            throw new IOException("Only 16-bit PCM raw input is supported.");
        int bufferSize = format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)
                ? format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE) : 65536;
        if (bufferSize < 1 || bufferSize > 8 * 1024 * 1024)
            throw new IOException("Unsupported raw audio buffer size.");
        ByteBuffer buffer = ByteBuffer.allocate(Math.max(bufferSize, 65536));
        int frameSize = channels * 2;
        try (WavWriter wav = new WavWriter(target, rate, channels)) {
            while (true) {
                if (Thread.currentThread().isInterrupted()) throw new InterruptedException("Canceled.");
                long pts = ex.getSampleTime();
                if (pts < 0 || pts >= endUs) break;
                if ((ex.getSampleFlags() & MediaExtractor.SAMPLE_FLAG_ENCRYPTED) != 0)
                    throw new IOException("Encrypted audio cannot be converted.");
                buffer.clear();
                int size = ex.readSampleData(buffer, 0);
                if (size < 0) break;
                if (size > buffer.capacity() || size % frameSize != 0)
                    throw new IOException("Invalid raw sample.");
                int frames = size / frameSize;
                int first = ClipMath.frameAt(startUs - pts, rate, frames);
                int last = ClipMath.frameAt(endUs - pts, rate, frames);
                int count = (int)Math.min(Math.max(0, last - first),
                        Math.max(0, ((endUs - startUs) * rate / 1_000_000L) - wav.frames()));
                buffer.clear();
                if (count > 0) wav.write(buffer, first * frameSize, count * frameSize);
                if (last < frames || !ex.advance()) break;
            }
            if (wav.frames() == 0) throw new IOException("No audio in the selected segment.");
        }
    }
}
