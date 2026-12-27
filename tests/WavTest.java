package company.sala.ring;

import java.io.File;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.charset.StandardCharsets;

public class WavTest {
    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }

    public static void main(String[] args) throws Exception {
        File temp = File.createTempFile("ring-test-", ".wav");
        try {
            ByteBuffer input = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN);
            for (short value : new short[]{111, 222, 333, 444, 555, 666}) input.putShort(value);
            input.flip();
            try (WavWriter writer = new WavWriter(temp, 44100, 2)) {
                writer.write(input, 4, 8);
                check(writer.frames() == 2, "Frame count");
                try { writer.write(input, 0, 3); throw new AssertionError("Unaligned PCM accepted"); }
                catch (java.io.IOException expected) {}
            }
            byte[] data = Files.readAllBytes(temp.toPath());
            ByteBuffer out = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
            check(data.length == 52, "file length");
            check(new String(data,0,4,StandardCharsets.US_ASCII).equals("RIFF"),"RIFF");
            check(new String(data,8,4,StandardCharsets.US_ASCII).equals("WAVE"),"WAVE");
            check(out.getInt(4)==44, "RIFF size");
            check(out.getShort(20)==1 && out.getShort(22)==2, "PCM stereo");
            check(out.getInt(24)==44100 && out.getInt(28)==176400, "rate");
            check(out.getShort(32)==4 && out.getShort(34)==16, "block alignment");
            check(out.getInt(40)==8 && out.getShort(44)==333 && out.getShort(50)==666, "sample bytes");
            check(ClipMath.frameAt(-1000,48000,100)==0,"negative offset");
            check(ClipMath.frameAt(0,48000,100)==0,"zero offset");
            check(ClipMath.frameAt(1,48000,100)==1,"round up");
            check(ClipMath.frameAt(1000,48000,100)==48,"one millisecond");
            check(ClipMath.frameAt(100000,48000,100)==100,"clamp");
            System.out.println("PASS: WAV header, PCM data, frame alignment and clipping math.");
        } finally { temp.delete(); }
    }
}
