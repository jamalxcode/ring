package company.sala.ring;

import java.util.*;

/** Heuristic ranking of measured audio energy, not music or chorus recognition. */
final class ClipSuggestions {
    static long[] choose(double[] rms,long duration,long clipMs) {
        if(duration<=0||clipMs<=0||rms.length==0)return new long[0];
        clipMs=Math.min(clipMs,duration);
        int bins=Math.max(1,(int)Math.ceil(clipMs*rms.length/(double)duration));
        double max=0;for(double n:rms)if(n>=0)max=Math.max(max,n);
        if(max<0.003)return new long[0];
        double silence=Math.max(0.003,max*0.10);
        record Candidate(long start,double score){}
        ArrayList<Candidate> candidates=new ArrayList<>();
        for(int i=0;i+bins<=rms.length;i++){
            int measured=0,audible=0;double sum=0,variation=0,last=-1;
            for(int j=i;j<i+bins;j++)if(rms[j]>=0){
                measured++;if(rms[j]>=silence)audible++;
                sum+=Math.min(rms[j],0.5);if(last>=0)variation+=Math.abs(rms[j]-last);last=rms[j];
            }
            if(measured<Math.max(1,(int)Math.ceil(bins*0.8))||audible<Math.max(1,(int)Math.ceil(measured*0.65)))continue;
            double score=(sum/measured)*((double)audible/bins)+variation/Math.max(1,measured)*0.15;
            candidates.add(new Candidate(Math.min(duration-clipMs,Math.round(i*duration/(double)rms.length)),score));
        }
        candidates.sort(Comparator.comparingDouble(Candidate::score).reversed().thenComparingLong(Candidate::start));
        ArrayList<Long> chosen=new ArrayList<>();
        for(Candidate c:candidates){
            boolean distinct=true;for(long start:chosen)if(Math.abs(start-c.start)<clipMs*0.75){distinct=false;break;}
            if(distinct)chosen.add(c.start);if(chosen.size()==3)break;
        }
        return chosen.stream().mapToLong(Long::longValue).toArray();
    }
}
