package company.sala.ring;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.util.Random;

public final class PcmTest {
    private static void check(boolean b,String message){if(!b)throw new AssertionError(message);}
    public static void main(String[] args)throws Exception{
        WavTest.main(args);
        Random random=new Random(123);
        for(int i=0;i<100_000;i++){
            int rate=8000+random.nextInt(184001),limit=random.nextInt(100000);
            long delta=random.nextLong(1_000_000_000L)-500_000_000L;
            int expected=(int)Math.max(0,Math.min(limit,Math.ceil(delta*rate/1000000.0)));
            check(ClipMath.frameAt(delta,rate,limit)==expected,"Random clip boundary "+i);
        }
        for(int rate:new int[]{8000,16000,22050,44100,48000,96000,192000}){
            for(int channels:new int[]{1,2,6,8}){
                for(boolean compact:new boolean[]{false,true}){
                    int outRate=compact?Math.min(rate,24000):rate;
                    int outChannels=Math.min(2,channels);
                    File f=File.createTempFile("ring-pcm-", ".wav");
                    try{
                        JobControl job=new JobControl(30_000);
                        int frames=rate/2;
                        ByteBuffer input=ByteBuffer.allocate(frames*channels*2).order(ByteOrder.LITTLE_ENDIAN);
                        for(int i=0;i<frames*channels;i++)input.putShort((short)1200);
                        input.flip();
                        try(WavWriter writer=new WavWriter(f,outRate,outChannels)){
                            PcmProcessor p=new PcmProcessor(writer,rate,channels,PcmProcessor.PCM_16,compact);
                            int split=frames/3;p.write(input,0,split,job);
                            p.write(input,split*channels*2,frames-split,job);p.finish();
                            check(writer.frames()==(long)frames*outRate/rate,"Resampled frame count");
                        }
                        byte[] bytes=Files.readAllBytes(f.toPath());ByteBuffer b=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
                        check(b.getShort(22)==outChannels&&b.getInt(24)==outRate,"PCM output format");
                        check(b.getInt(40)==bytes.length-44,"WAV data size");
                        for(int i=44;i<bytes.length;i+=2)check(b.getShort(i)==1200,"Downmix preserves constant samples");
                    }finally{f.delete();}
                }
            }
        }
        JobControl canceled=new JobControl(30000);check(canceled.cancel("Canceled"),"Cancel");try{canceled.check();throw new AssertionError("Cancellation ignored");}catch(IOException expected){}
        JobControl committing=new JobControl(30000);committing.beginCommit();check(!committing.cancel("Canceled"),"Atomic commit canceled");committing.check();
        JobControl expired=new JobControl(0);try{expired.check();throw new AssertionError("Deadline ignored");}catch(IOException expected){}
        System.out.println("PASS: 100,000 clip boundaries, 56 PCM format/compact combinations, cancellation and commit deadline.");
    }
}
