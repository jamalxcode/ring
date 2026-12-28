package company.sala.ring;

import java.util.ArrayList;

/** Duration choices are bounded by source length. Zero represents the complete source. */
final class ClipPresets {
    private ClipPresets() {}
    static int defaultSeconds(int category){return category==1?3:30;}
    static int[] choices(int category,long durationMs){
        if(durationMs<=0)return new int[0];
        int[] base=category==1?new int[]{1,3,5,10}:category==2?new int[]{15,30,60}:new int[]{15,30,60};
        ArrayList<Integer> available=new ArrayList<>();
        for(int seconds:base)if(seconds*1000L<=durationMs)available.add(seconds);
        if(durationMs<=60_000 && (available.isEmpty()||available.get(available.size()-1)*1000L<durationMs) && available.size()<4)available.add(0);
        return available.stream().mapToInt(Integer::intValue).toArray();
    }
}
