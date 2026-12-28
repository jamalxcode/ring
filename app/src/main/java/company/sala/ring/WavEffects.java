package company.sala.ring;

import java.io.*;
import java.util.Arrays;

/** Bounded, local processing of canonical WAVs produced by Ring. Never modifies original media. */
final class WavEffects {
    record Settings(boolean balance,boolean fade,int gainDb) {
        Settings { if(gainDb < -12 || gainDb > 12) throw new IllegalArgumentException("Invalid gain"); }
        static Settings defaults(){return new Settings(true,true,0);}
    }
    record Stats(double peak,double rms,long frames,int rate,int channels){}
    private record Header(int rate,int channels,long frames){}
    private static Header header(RandomAccessFile f)throws IOException{
        if(f.length()<44)throw new IOException("Incomplete WAV.");
        byte[] h=new byte[44];f.seek(0);f.readFully(h);
        java.nio.ByteBuffer b=java.nio.ByteBuffer.wrap(h).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        int channels=b.getShort(22),rate=b.getInt(24);long bytes=Integer.toUnsignedLong(b.getInt(40));
        if(b.getInt(0)!=0x46464952||b.getInt(8)!=0x45564157||b.getInt(12)!=0x20746d66||
                b.getInt(16)!=16||b.getShort(20)!=1||b.getShort(34)!=16||b.getInt(36)!=0x61746164||
                channels<1||channels>2||rate<8000||rate>192000||bytes<=0||bytes%(channels*2)!=0||bytes!=f.length()-44||
                Integer.toUnsignedLong(b.getInt(4))!=f.length()-8||b.getInt(28)!=rate*channels*2||b.getShort(32)!=channels*2)
            throw new IOException("Invalid Ring WAV.");
        return new Header(rate,channels,bytes/(channels*2));
    }
    private static short get(byte[] b,int at){return (short)((b[at]&255)|(b[at+1]<<8));}
    private static void put(byte[] b,int at,short n){b[at]=(byte)n;b[at+1]=(byte)(n>>8);}
    static Stats inspect(File file,JobControl job)throws IOException{
        try(RandomAccessFile f=new RandomAccessFile(file,"r")){
            Header h=header(f);byte[] block=new byte[16384];long remaining=h.frames*h.channels*2;
            double sum=0,peak=0;f.seek(44);
            while(remaining>0){
                job.check();int n=(int)Math.min(remaining,block.length);f.readFully(block,0,n);remaining-=n;
                for(int i=0;i<n;i+=2){double x=get(block,i)/32768.0;peak=Math.max(peak,Math.abs(x));sum+=x*x;}
            }
            return new Stats(peak,Math.sqrt(sum/(h.frames*h.channels)),h.frames,h.rate,h.channels);
        }
    }
    static double gain(Stats s,Settings options){
        // Do not turn silence or very faint noise into a full-volume ringtone.
        double automatic=options.balance&&s.rms>=0.003?Math.max(0.25,Math.min(4,0.18/s.rms)):1;
        double requested=automatic*Math.pow(10,options.gainDb/20.0);
        // Keep headroom for positive adjustments; do not reduce unprocessed audio.
        return s.peak>0&&(options.balance||options.gainDb>0)?Math.min(requested,0.90/s.peak):requested;
    }
    static void apply(File file,Settings options,JobControl job)throws IOException{
        if(!options.balance&&!options.fade&&options.gainDb==0)return;
        Stats s=inspect(file,job);double gain=gain(s,options);long fade=options.fade?Math.min(s.frames/5,s.rate*150L/1000):0;
        try(RandomAccessFile f=new RandomAccessFile(file,"rw")){
            Header h=header(f);byte[] block=new byte[16384];long frame=0;f.seek(44);
            while(frame<h.frames){
                job.check();long pos=f.getFilePointer();int count=(int)Math.min(h.frames-frame,block.length/(h.channels*2));
                int n=count*h.channels*2;f.readFully(block,0,n);
                for(int i=0;i<count;i++){
                    long index=frame+i;double envelope=fade>0?Math.min(1,Math.min((double)index/fade,(double)(h.frames-1-index)/fade)):1;
                    for(int c=0;c<h.channels;c++){
                        int offset=(i*h.channels+c)*2;long value=Math.round(get(block,offset)*gain*envelope);
                        put(block,offset,(short)Math.max(-32768,Math.min(32767,value)));
                    }
                }
                f.seek(pos);f.write(block,0,n);frame+=count;
            }
        }
        job.check();
    }
    /** Accumulate actual RMS/peak per timeline bucket. Unobserved bins remain unknown. */
    static void accumulate(File file,long startMs,long durationMs,double[] peaks,double[] squares,long[] counts,JobControl job)throws IOException{
        try(RandomAccessFile f=new RandomAccessFile(file,"r")){
            Header h=header(f);byte[] block=new byte[16384];long frame=0;f.seek(44);
            while(frame<h.frames){
                job.check();int count=(int)Math.min(h.frames-frame,block.length/(h.channels*2));f.readFully(block,0,count*h.channels*2);
                for(int i=0;i<count;i++){
                    int bin=(int)Math.min(peaks.length-1,((startMs+(frame+i)*1000.0/h.rate)*peaks.length)/durationMs);
                    for(int c=0;c<h.channels;c++){
                        double x=get(block,(i*h.channels+c)*2)/32768.0;
                        peaks[bin]=Math.max(peaks[bin],Math.abs(x));squares[bin]+=x*x;counts[bin]++;
                    }
                }
                frame+=count;
            }
        }
    }
}
