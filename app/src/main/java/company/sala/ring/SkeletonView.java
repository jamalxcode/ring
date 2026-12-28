package company.sala.ring;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.view.View;

/** Static, content-shaped placeholders: no flashing, fake progress or inaccessible animation. */
final class SkeletonView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final boolean search;
    SkeletonView(Context context, boolean search) {
        super(context);
        this.search = search;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }
    private float dp(float value) { return value * getResources().getDisplayMetrics().density; }
    private void block(Canvas canvas,float left,float top,float right,float bottom,int color) {
        if (right <= left || bottom <= top) return;
        paint.setColor(color);
        canvas.drawRoundRect(left,top,right,bottom,dp(8),dp(8),paint);
    }
    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w=getWidth(), h=getHeight(), p=dp(12);
        int row=Color.rgb(53,53,68), line=Color.rgb(80,80,96);
        if(search){
            float item=Math.min(dp(112),Math.max(dp(64),w*.25f));
            for(float y=p;y+dp(68)<h;y+=item+p){
                float end=Math.min(w*.37f,p+dp(120));
                block(canvas,p,y,end,Math.min(y+item,h-p),row);
                float left=end+p;
                block(canvas,left,y+dp(8),w-p,y+dp(24),line);
                block(canvas,left,y+dp(36),left+(w-p-left)*.68f,y+dp(48),row);
                block(canvas,left,y+dp(57),left+(w-p-left)*.44f,y+dp(69),row);
            }
        }else{
            for(float y=p;y+dp(70)<h;y+=dp(101)){
                block(canvas,p,y,w-p,y+dp(88),row);
                block(canvas,p*2,y+dp(12),w*.67f,y+dp(28),line);
                block(canvas,p*2,y+dp(43),w*.42f,y+dp(64),line);
                block(canvas,w*.47f,y+dp(43),w-p*2,y+dp(64),line);
            }
        }
    }
}
