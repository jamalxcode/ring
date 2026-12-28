package company.sala.ring;

import java.io.File;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.util.Arrays;

public final class AudioToolsTest {
    private static void check(boolean value,String detail){if(!value)throw new AssertionError(detail);}
    public static void main(String[] args)throws Exception{
        File file=File.createTempFile("ring-effects-test-",".wav");
        try{
            int rate=8000,frames=rate*2;ByteBuffer pcm=ByteBuffer.allocate(frames*4).order(ByteOrder.LITTLE_ENDIAN);
            for(int i=0;i<frames;i++){pcm.putShort((short)1000);pcm.putShort((short)-1000);}pcm.flip();
            try(WavWriter writer=new WavWriter(file,rate,2)){writer.write(pcm,0,pcm.remaining());}
            JobControl job=new JobControl(20000);
            WavEffects.Stats before=WavEffects.inspect(file,job);check(before.frames()==frames&&before.channels()==2,"WAV metadata");
            WavEffects.apply(file,WavEffects.Settings.defaults(),job);WavEffects.Stats after=WavEffects.inspect(file,job);
            check(after.peak()>before.peak()&&after.peak()<=0.901,"Balanced but bounded volume");
            check(after.frames()==frames,"Effects preserve length");
            ByteBuffer data=ByteBuffer.wrap(Files.readAllBytes(file.toPath())).order(ByteOrder.LITTLE_ENDIAN);
            check(data.getShort(44)==0&&data.getShort(46)==0&&data.getShort(data.limit()-2)==0,"Fade starts and ends at zero");
            double[] peaks=new double[4],squares=new double[4];long[] counts=new long[4];
            WavEffects.accumulate(file,0,2000,peaks,squares,counts,job);
            for(int i=0;i<4;i++)check(counts[i]==8000&&peaks[i]>0,"Measured waveform bucket "+i);
            check(WavEffects.gain(new WavEffects.Stats(0,0,100,rate,1),WavEffects.Settings.defaults())==1,"Do not amplify silence");
            check(WavEffects.gain(new WavEffects.Stats(1,.7,100,rate,1),new WavEffects.Settings(false,false,12))<=.901,"Manual boost headroom");
            WavEffects.apply(file,new WavEffects.Settings(false,false,-12),job);
            check(WavEffects.inspect(file,job).peak()<after.peak(),"Manual attenuation");
            double[] rms=new double[120];Arrays.fill(rms,0.0);
            for(int i=20;i<52;i++)rms[i]=0.22;for(int i=70;i<105;i++)rms[i]=0.32;
            long[] suggestions=ClipSuggestions.choose(rms,120000,30000);
            check(suggestions.length>=2&&suggestions[0]>=65000&&suggestions[0]<=78000,"Find loud non-silent clip");
            check(ClipSuggestions.choose(new double[100],100000,30000).length==0,"No fake recommendation for silence");
            double[] unknown=new double[100];Arrays.fill(unknown,-1);unknown[20]=.4;
            check(ClipSuggestions.choose(unknown,100000,30000).length==0,"Do not recommend unmeasured audio");
            double[] shortAudio={.2,.25,.3,.2};
            check(ClipSuggestions.choose(shortAudio,2000,30000)[0]==0,"Short audio selected as whole");
            byte[] valid=Files.readAllBytes(file.toPath());
            for(int offset:new int[]{4,28,32,40}){
                byte[] malformed=valid.clone();malformed[offset]^=1;Files.write(file.toPath(),malformed);
                try{WavEffects.inspect(file,job);throw new AssertionError("Malformed header accepted at "+offset);}
                catch(java.io.IOException expected){}
            }
            Files.write(file.toPath(),valid);check(WavEffects.inspect(file,job).frames()==frames,"Valid WAV restored");
            System.out.println("PASS: real waveform bins, clip suggestions, manual gain, automatic balancing and fades.");
        }finally{file.delete();}
    }
}
