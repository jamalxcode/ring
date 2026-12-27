package company.sala.ring;

import java.io.File;
import java.util.Arrays;

/** Background waveform and clip suggestions. Whole files up to 180 seconds, bounded samples thereafter. */
final class AudioAnalysis {
    record Result(double[] peaks,double[] rms,boolean sampled,long durationMs,long[] suggestions){}
    static Result scan(File source,AudioEngine.Track track,File cache,JobControl job)throws Exception {
        // This method runs on one dedicated serial executor. Remove abandoned analysis files.
        File[] leftovers=cache.listFiles();
        if(leftovers!=null)for(File f:leftovers)if(f.isFile()&&f.getName().startsWith("analysis-"))f.delete();
        long duration=track.durationMs();
        int n=(int)Math.max(1,Math.min(360,(duration+499)/500));
        double[] peaks=new double[n],squares=new double[n];long[] counts=new long[n];
        boolean sampled=duration>180_000;
        int chunks=sampled?6:(int)((duration+59_999)/60_000);
        java.util.ArrayList<long[]> ranked=new java.util.ArrayList<>();
        for(int i=0;i<chunks;i++){
            job.check();long start=sampled?(duration-30_000)*i/(chunks-1):i*60_000L;
            long end=Math.min(duration,start+(sampled?30_000:60_000));
            File tmp=File.createTempFile("analysis-",".wav",cache);
            try{
                AudioEngine.convert(source,tmp,track.index(),start,end,true,job);
                WavEffects.accumulate(tmp,start,duration,peaks,squares,counts,job);
                if(sampled){
                    WavEffects.Stats stats=WavEffects.inspect(tmp,job);
                    if(stats.rms()>=0.003)ranked.add(new long[]{start,Math.round(stats.rms()*1_000_000)});
                }
            }finally{tmp.delete();}
        }
        double[] rms=new double[n];
        for(int i=0;i<n;i++){
            if(counts[i]==0){peaks[i]=-1;rms[i]=-1;}
            else rms[i]=Math.sqrt(squares[i]/counts[i]);
        }
        ranked.sort((a,b)->Long.compare(b[1],a[1]));
        long[] suggestions=sampled?ranked.stream().limit(3).mapToLong(a->a[0]).toArray():ClipSuggestions.choose(rms,duration,Math.min(30_000,duration));
        return new Result(peaks,rms,sampled,duration,suggestions);
    }
}
