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
import java.util.ArrayList;
import java.util.List;

final class AudioEngine {
    record Track(int index, String mime, long durationMs, String language, int channels) {
        String label() {
            return "Track " + (index+1) + " • " + mime.replace("audio/","") +
                    (language.trim().isEmpty() || "und".equals(language) ? "" : " • " + language) +
                    (channels>0 ? " • "+channels+" ch" : "") + " • "+
                    String.format(java.util.Locale.US,"%d:%02d",durationMs/60000,(durationMs/1000)%60);
        }
    }

    static List<Track> inspect(File source, JobControl job) throws Exception {
        ArrayList<Track> tracks = new ArrayList<>();
        MediaExtractor ex = new MediaExtractor();
        long fallback = -1;
        try {
            job.check();ex.setDataSource(source.getAbsolutePath());
            for(int i=0;i<ex.getTrackCount();i++) {
                job.check();
                MediaFormat f=ex.getTrackFormat(i);
                String mime=f.getString(MediaFormat.KEY_MIME);
                if(mime==null || !mime.startsWith("audio/")) continue;
                int channels=f.containsKey(MediaFormat.KEY_CHANNEL_COUNT)?f.getInteger(MediaFormat.KEY_CHANNEL_COUNT):0;
                int rate=f.containsKey(MediaFormat.KEY_SAMPLE_RATE)?f.getInteger(MediaFormat.KEY_SAMPLE_RATE):0;
                if(channels<1||channels>8||rate<8000||rate>192000)continue;
                if("audio/raw".equals(mime)){
                    int encoding=f.containsKey(MediaFormat.KEY_PCM_ENCODING)?f.getInteger(MediaFormat.KEY_PCM_ENCODING):AudioFormat.ENCODING_PCM_16BIT;
                    if(encoding!=PcmProcessor.PCM_16&&encoding!=PcmProcessor.PCM_8&&encoding!=PcmProcessor.PCM_FLOAT)continue;
                }else if(new android.media.MediaCodecList(android.media.MediaCodecList.REGULAR_CODECS).findDecoderForFormat(f)==null)continue;
                long ms=f.containsKey(MediaFormat.KEY_DURATION)?f.getLong(MediaFormat.KEY_DURATION)/1000L:0;
                if(ms<=0) {
                    if(fallback<0) fallback=containerDuration(source);
                    ms=fallback;
                }
                if(ms<=0 || ms>8*60*60*1000L) continue;
                String lang=f.getString(MediaFormat.KEY_LANGUAGE);
                tracks.add(new Track(i,mime,ms,lang==null?"":lang,
                        channels));
            }
        } finally { ex.release(); }
        job.check();if(tracks.isEmpty()) throw new IOException("No supported audio track with a duration under 8 hours.");
        return tracks;
    }

    private static long containerDuration(File source) {
        MediaMetadataRetriever r=new MediaMetadataRetriever();
        try {
            r.setDataSource(source.getAbsolutePath());
            String value=r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            return value==null?0:Long.parseLong(value);
        } catch(Exception e) { return 0; } finally { try {r.release();}catch(Exception ignored){} }
    }

    /** Timeline sink detects missing output, repairs tiny timestamp gaps and caps exact clip length. */
    private static final class Sink implements AutoCloseable {
        final WavWriter wav;
        final PcmProcessor pcm;
        final JobControl job;
        final long startUs,endUs,targetFrames;
        final int rate, channels, encoding;
        long sourceFrames, realFrames;
        boolean closed;
        Sink(File target,MediaFormat f,long startUs,long endUs,boolean compact,JobControl job) throws IOException {
            rate=f.getInteger(MediaFormat.KEY_SAMPLE_RATE);
            channels=f.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
            encoding=f.containsKey(MediaFormat.KEY_PCM_ENCODING)?f.getInteger(MediaFormat.KEY_PCM_ENCODING):AudioFormat.ENCODING_PCM_16BIT;
            this.startUs=startUs; this.endUs=endUs; this.job=job;
            if(channels<1||channels>8||rate<8000||rate>192000) throw new IOException("Unsupported audio format.");
            if(encoding!=PcmProcessor.PCM_16 && encoding!=PcmProcessor.PCM_8 && encoding!=PcmProcessor.PCM_FLOAT)
                throw new IOException("Unsupported PCM encoding: "+encoding);
            targetFrames=(endUs-startUs)*rate/1_000_000L;
            wav=new WavWriter(target,compact?Math.min(rate,24000):rate,Math.min(2,channels));
            try { pcm=new PcmProcessor(wav,rate,channels,encoding,compact); }
            catch(IOException e) { wav.close(); throw e; }
        }
        boolean accept(ByteBuffer buffer,int offset,int size,long pts) throws IOException {
            int frameSize=pcm.frameBytes();
            if(size<0 || size%frameSize!=0 || offset<0 || (long)offset+size>buffer.limit())
                throw new IOException("Decoder returned an invalid PCM block.");
            int frames=size/frameSize;
            int first=ClipMath.frameAt(startUs-pts,rate,frames);
            int last=ClipMath.frameAt(endUs-pts,rate,frames);
            if(last<=first) return pts>=endUs;
            long position=Math.max(0,Math.round((pts-startUs)*(double)rate/1_000_000.0)+first);
            long gap=position-sourceFrames;
            // Small packet timestamp jitter is common. Avoid padding/trimming for errors under 2 ms.
            long jitter=Math.max(1,rate/500);
            if(gap>jitter) {
                if(gap>rate/10L) throw new IOException("Audio has a missing or discontinuous segment.");
                long n=Math.min(gap,targetFrames-sourceFrames);
                pcm.silence(n,job); sourceFrames+=n;
            } else if(gap < -jitter) {
                first+=(int)Math.min((long)(last-first),-gap);
            }
            int count=(int)Math.min(Math.max(0,last-first),Math.max(0,targetFrames-sourceFrames));
            if(count>0) { pcm.write(buffer,offset+first*frameSize,count,job); realFrames+=count; sourceFrames+=count; }
            return sourceFrames>=targetFrames || last<frames;
        }
        void finish() throws IOException {
            long missing=targetFrames-sourceFrames;
            // Permit small codec rounding/priming differences, never a mostly empty clip.
            long tolerance=Math.min(rate/20L,Math.max(1,targetFrames/20L));
            if(realFrames==0||missing>tolerance) throw new IOException("Decoded audio is shorter than the selected clip.");
            if(missing>0) pcm.silence(missing,job);
            pcm.finish();
            if(wav.frames()==0) throw new IOException("No playable audio was produced.");
            close();
        }
        @Override public void close() throws IOException { if(!closed){closed=true;wav.close();} }
    }

    static void convert(File source,File target,int trackIndex,long startMs,long endMs,
                        boolean compact,JobControl job) throws Exception {
        if(startMs<0||endMs<=startMs||endMs-startMs>60_000) throw new IOException("Choose a clip up to 60 seconds.");
        MediaExtractor ex=new MediaExtractor();
        MediaCodec decoder=null;
        Sink sink=null;
        boolean successful=false;
        try {
            job.check(); ex.setDataSource(source.getAbsolutePath());
            if(trackIndex<0||trackIndex>=ex.getTrackCount()) throw new IOException("Audio track not found.");
            MediaFormat input=ex.getTrackFormat(trackIndex);
            String mime=input.getString(MediaFormat.KEY_MIME);
            if(mime==null||!mime.startsWith("audio/")) throw new IOException("Invalid audio track.");
            ex.selectTrack(trackIndex);
            long firstPts=ex.getSampleTime();
            if(firstPts<0) throw new IOException("Empty audio track.");
            long startUs=firstPts+startMs*1000L,endUs=firstPts+endMs*1000L;
            // Decode preroll instead of starting on a potentially dependent compressed packet.
            ex.seekTo(Math.max(firstPts,startUs-1_000_000L),MediaExtractor.SEEK_TO_PREVIOUS_SYNC);
            if("audio/raw".equals(mime)) {
                sink=new Sink(target,input,startUs,endUs,compact,job);
                readRaw(ex,sink,job);
            } else {
                input.setInteger(MediaFormat.KEY_PCM_ENCODING,AudioFormat.ENCODING_PCM_16BIT);
                decoder=MediaCodec.createDecoderByType(mime);
                decoder.configure(input,null,null,0); decoder.start();
                boolean inputDone=false,outputDone=false;
                long lastProgress=SystemClock.elapsedRealtime();
                MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
                while(!outputDone) {
                    job.check();
                    if(SystemClock.elapsedRealtime()-lastProgress>20_000L) throw new IOException("Audio decoder stopped responding.");
                    if(!inputDone) {
                        int index=decoder.dequeueInputBuffer(5000);
                        if(index>=0) {
                            ByteBuffer buffer=decoder.getInputBuffer(index);
                            if(buffer==null) throw new IOException("Missing decoder buffer.");
                            buffer.clear();
                            long pts=ex.getSampleTime(),size=ex.getSampleSize();
                            if(size<0||pts>=endUs+500_000L) {
                                decoder.queueInputBuffer(index,0,0,Math.max(0,pts),MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                                inputDone=true;
                            } else {
                                int flags=ex.getSampleFlags();
                                if((flags&MediaExtractor.SAMPLE_FLAG_ENCRYPTED)!=0) throw new IOException("Encrypted media is unsupported.");
                                if(size>buffer.remaining()) throw new IOException("Encoded audio sample exceeds decoder buffer.");
                                int read=ex.readSampleData(buffer,0);
                                if(read!=size) throw new IOException("Incomplete encoded sample.");
                                int codecFlags=(flags&MediaExtractor.SAMPLE_FLAG_PARTIAL_FRAME)!=0?MediaCodec.BUFFER_FLAG_PARTIAL_FRAME:0;
                                decoder.queueInputBuffer(index,0,read,pts,codecFlags);
                                ex.advance();
                            }
                            lastProgress=SystemClock.elapsedRealtime();
                        }
                    }
                    int index=decoder.dequeueOutputBuffer(info,5000);
                    if(index==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        MediaFormat f=decoder.getOutputFormat();
                        if(sink==null) sink=new Sink(target,f,startUs,endUs,compact,job);
                        else if(f.getInteger(MediaFormat.KEY_SAMPLE_RATE)!=sink.rate||
                                f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)!=sink.channels||
                                (f.containsKey(MediaFormat.KEY_PCM_ENCODING)?f.getInteger(MediaFormat.KEY_PCM_ENCODING):AudioFormat.ENCODING_PCM_16BIT)!=sink.encoding)
                            throw new IOException("Audio format changes inside the clip.");
                        lastProgress=SystemClock.elapsedRealtime();
                    } else if(index>=0) {
                        try {
                            if(info.size>0&&(info.flags&MediaCodec.BUFFER_FLAG_CODEC_CONFIG)==0) {
                                if(sink==null) sink=new Sink(target,decoder.getOutputFormat(index),startUs,endUs,compact,job);
                                ByteBuffer buffer=decoder.getOutputBuffer(index);
                                if(buffer==null) throw new IOException("Missing audio output buffer.");
                                outputDone=sink.accept(buffer,info.offset,info.size,info.presentationTimeUs);
                            }
                            if((info.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0) outputDone=true;
                            lastProgress=SystemClock.elapsedRealtime();
                        } finally {decoder.releaseOutputBuffer(index,false);}
                    }
                }
            }
            if(sink==null) throw new IOException("No decoded audio.");
            sink.finish(); job.check(); successful=true;
        } finally {
            if(decoder!=null) {
                try{decoder.stop();}catch(Exception ignored){}
                try{decoder.release();}catch(Exception ignored){}
            }
            ex.release();
            if(sink!=null) try{sink.close();}catch(Exception ignored){}
            if(!successful) target.delete();
        }
    }

    private static void readRaw(MediaExtractor ex,Sink sink,JobControl job) throws IOException {
        ByteBuffer buffer=ByteBuffer.allocate(65536);
        while(true) {
            job.check();
            long pts=ex.getSampleTime(),size=ex.getSampleSize();
            if(size<0||pts>=sink.endUs) break;
            if((ex.getSampleFlags()&MediaExtractor.SAMPLE_FLAG_ENCRYPTED)!=0) throw new IOException("Encrypted audio is unsupported.");
            if(size>8*1024*1024) throw new IOException("PCM packet exceeds size limit.");
            if(size>buffer.capacity()) buffer=ByteBuffer.allocate((int)size);
            buffer.clear();
            int read=ex.readSampleData(buffer,0);
            if(read!=size) throw new IOException("Incomplete PCM packet.");
            if(sink.accept(buffer,0,read,pts)||!ex.advance()) break;
        }
    }
}
