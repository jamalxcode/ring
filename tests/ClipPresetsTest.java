package company.sala.ring;
import java.util.Arrays;
public final class ClipPresetsTest {
    private static void same(int[] actual,int... expected){if(!Arrays.equals(actual,expected))throw new AssertionError(Arrays.toString(actual));}
    public static void main(String[] args){
        same(ClipPresets.choices(0,0));same(ClipPresets.choices(0,350),0);same(ClipPresets.choices(0,3000),0);
        same(ClipPresets.choices(0,20000),15,0);same(ClipPresets.choices(0,60000),15,30,60);same(ClipPresets.choices(0,90000),15,30,60);
        same(ClipPresets.choices(1,500),0);same(ClipPresets.choices(1,3000),1,3);same(ClipPresets.choices(1,4000),1,3,0);same(ClipPresets.choices(1,90000),1,3,5,10);
        same(ClipPresets.choices(2,45000),15,30,0);
        if(ClipPresets.defaultSeconds(1)!=3||ClipPresets.defaultSeconds(0)!=30)throw new AssertionError("Default durations");
        for(int cat=0;cat<3;cat++)for(long duration=1;duration<=120000;duration+=73){int[] options=ClipPresets.choices(cat,duration);if(options.length<1||options.length>4)throw new AssertionError("Preset count");for(int seconds:options)if(seconds<0||seconds>60||seconds>0&&seconds*1000L>duration||seconds==0&&duration>60000)throw new AssertionError("Invalid preset");}
        System.out.println("Adaptive duration presets passed");
    }
}
