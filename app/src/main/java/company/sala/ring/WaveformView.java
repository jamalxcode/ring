package company.sala.ring;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;

/** Actual measured peaks with a draggable selection. Unknown sampled regions remain visibly empty. */
final class WaveformView extends View {
    interface Listener {void change(long start,long length,boolean finished);}
    private static final int ACCENT=Color.rgb(175,162,255);
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private double[] peaks=new double[0];
    private long duration=1,start,selected=1,playhead=-1,viewStart,viewLength=1;
    private Listener listener;
    private int mode;private long initialStart,initialLength;private float initialX;
    private boolean moved,loading;
    WaveformView(Context c){super(c);setFocusable(true);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);setLayoutDirection(LAYOUT_DIRECTION_LTR);}
    void setListener(Listener l){listener=l;}
    void setLoading(boolean value){loading=value;invalidate();}
    void setData(long duration,double[] data){
        this.duration=Math.max(1,duration);peaks=data==null?new double[0]:data.clone();viewStart=0;viewLength=this.duration;invalidate();
    }
    void setSelection(long start,long length){
        this.start=Math.max(0,Math.min(duration-1,start));selected=Math.max(1,Math.min(duration-this.start,length));
        if(viewLength<duration&&(this.start<viewStart||this.start+selected>viewStart+viewLength)){
            viewStart=Math.max(0,Math.min(duration-viewLength,this.start+(selected-viewLength)/2));
        }
        invalidate();
    }
    void setPlayhead(long time){playhead=time;invalidate();}
    void zoom(boolean in){
        if(in)viewLength=Math.min(duration,Math.max(selected+2000,Math.max(5000,viewLength/2)));
        else viewLength=Math.min(duration,Math.max(1,viewLength*2));
        viewStart=Math.max(0,Math.min(duration-viewLength,start+(selected-viewLength)/2));invalidate();
    }
    private float dp(float n){return n*getResources().getDisplayMetrics().density;}
    private float x(long time){return dp(10)+(getWidth()-dp(20))*(time-viewStart)/(float)viewLength;}
    private long time(float x){return Math.max(0,Math.min(duration,viewStart+Math.round((x-dp(10))*viewLength/Math.max(1,getWidth()-dp(20)))));}
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);
        float left=dp(10),right=getWidth()-dp(10),top=dp(12),bottom=getHeight()-dp(12),mid=(top+bottom)/2;
        if(right<=left||bottom<=top)return;
        p.setColor(Color.rgb(19,18,31));c.drawRoundRect(left,top,right,bottom,dp(10),dp(10),p);
        c.save();c.clipRect(left,top,right,bottom);
        float a=x(start),b=x(start+selected);
        p.setColor(0x55AFA2FF);c.drawRect(a,top,b,bottom,p);
        p.setStrokeWidth(dp(1));p.setColor(0x66D9D4F5);c.drawLine(left,mid,right,mid,p);
        if(loading){
            p.setColor(Color.rgb(80,80,96));
            for(float xx=left+dp(8);xx<right-dp(8);xx+=dp(13))c.drawRoundRect(xx,top+dp(14),xx+dp(7),bottom-dp(14),dp(3),dp(3),p);
        }else if(peaks.length>0){
            float binWidth=(right-left)*duration/(float)(viewLength*peaks.length);
            for(int i=0;i<peaks.length;i++){
                float xx=x(Math.round((i+0.5)*duration/peaks.length));if(xx<left||xx>right)continue;
                double peak=peaks[i];if(peak<0)continue;
                float height=(float)(Math.sqrt(Math.min(1,peak))*(bottom-top)*0.43);
                p.setColor(xx>=a&&xx<=b?ACCENT:Color.rgb(138,135,158));
                p.setStrokeWidth(Math.max(dp(1),Math.min(dp(4),binWidth*0.68f)));
                c.drawLine(xx,mid-height,xx,mid+height,p);
            }
        }
        p.setColor(ACCENT);p.setStrokeWidth(dp(2));c.drawLine(a,top,a,bottom,p);c.drawLine(b,top,b,bottom,p);
        c.drawRoundRect(a-dp(5),mid-dp(16),a+dp(5),mid+dp(16),dp(4),dp(4),p);
        c.drawRoundRect(b-dp(5),mid-dp(16),b+dp(5),mid+dp(16),dp(4),dp(4),p);
        if(playhead>=0){p.setColor(Color.WHITE);p.setStrokeWidth(dp(2));c.drawLine(x(playhead),top,x(playhead),bottom,p);}
        c.restore();
    }
    @Override public boolean onTouchEvent(MotionEvent e){
        if(!isEnabled()||listener==null)return false;
        float xx=e.getX();
        switch(e.getActionMasked()){
            case MotionEvent.ACTION_DOWN:
                initialX=xx;initialStart=start;initialLength=selected;moved=false;
                float a=x(start),b=x(start+selected);float threshold=dp(20);
                mode=Math.abs(xx-a)<threshold&&Math.abs(xx-a)<=Math.abs(xx-b)?1:
                        Math.abs(xx-b)<threshold?2:xx>=a&&xx<=b?3:4;
                getParent().requestDisallowInterceptTouchEvent(true);return true;
            case MotionEvent.ACTION_MOVE:
                if(Math.abs(xx-initialX)>dp(3))moved=true;
                if(moved)applyDrag(xx,false);
                return true;
            case MotionEvent.ACTION_UP:
                if(moved||mode==4)applyDrag(xx,true);
                else performClick();
                getParent().requestDisallowInterceptTouchEvent(false);return true;
            case MotionEvent.ACTION_CANCEL:
                listener.change(initialStart,initialLength,true);getParent().requestDisallowInterceptTouchEvent(false);return true;
            default:return true;
        }
    }
    private void applyDrag(float xx,boolean finished){
        long delta=Math.round((xx-initialX)*viewLength/Math.max(1,getWidth()-dp(20)));
        long min=Math.min(1000,duration),end=initialStart+initialLength,a=initialStart,len=initialLength;
        if(mode==1){a=Math.max(Math.max(0,end-60000),Math.min(end-min,initialStart+delta));len=end-a;}
        else if(mode==2){len=Math.max(min,Math.min(Math.min(60000,duration-a),initialLength+delta));}
        else {a=mode==4?time(xx):initialStart+delta;a=Math.max(0,Math.min(duration-len,a));}
        listener.change(a,len,finished);
    }
    @Override public boolean performClick(){super.performClick();return true;}
    @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo node){
        super.onInitializeAccessibilityNodeInfo(node);node.setClassName("android.widget.SeekBar");
        node.setRangeInfo(AccessibilityNodeInfo.RangeInfo.obtain(AccessibilityNodeInfo.RangeInfo.RANGE_TYPE_FLOAT,0,Math.max(1,duration-selected)/1000f,start/1000f));
        if(isEnabled()){node.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS);node.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD);node.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD);}
    }
    @Override public boolean performAccessibilityAction(int action,Bundle args){
        if(!isEnabled()||listener==null)return super.performAccessibilityAction(action,args);
        if(action==AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS.getId()&&args!=null){
            listener.change(Math.max(0,Math.min(duration-selected,Math.round(args.getFloat(AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE)*1000))),selected,true);return true;
        }
        if(action==AccessibilityNodeInfo.ACTION_SCROLL_FORWARD||action==AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD){
            listener.change(Math.max(0,Math.min(duration-selected,start+(action==AccessibilityNodeInfo.ACTION_SCROLL_FORWARD?1000:-1000))),selected,true);return true;
        }
        return super.performAccessibilityAction(action,args);
    }
    @Override public boolean onKeyDown(int key,KeyEvent e){
        if(isEnabled()&&listener!=null&&(key==KeyEvent.KEYCODE_DPAD_LEFT||key==KeyEvent.KEYCODE_DPAD_RIGHT)){
            listener.change(Math.max(0,Math.min(duration-selected,start+(key==KeyEvent.KEYCODE_DPAD_RIGHT?1000:-1000))),selected,true);return true;
        }
        return super.onKeyDown(key,e);
    }
}
