package company.sala.ring;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;
import android.os.SystemClock;

/**
 * Foreground lifetime for user-started imports and sound saves. The bounded JobControl
 * remains the source of truth; this service never starts media work on its own.
 * All methods are called on the main thread. A stopped process is not silently restarted.
 */
public final class TaskService extends Service {
    static final String WORK_CHANNEL="ring_work", RESULT_CHANNEL="ring_results";
    static final int WORK_ID=24001, RESULT_ID=24002;
    private static TaskService instance;
    private static Object token;
    private static String label;
    private static int percent;
    private static long lastUpdate;
    private static boolean starting;

    static boolean canNotify(Context c){
        NotificationManager m=c.getSystemService(NotificationManager.class);
        NotificationChannel channel=m==null?null:m.getNotificationChannel(RESULT_CHANNEL);
        return m!=null&&m.areNotificationsEnabled()&&(channel==null||channel.getImportance()!=NotificationManager.IMPORTANCE_NONE)&&(Build.VERSION.SDK_INT<33||
                c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED);
    }
    static void channels(Context c){
        NotificationManager m=c.getSystemService(NotificationManager.class);
        if(m==null)return;
        NotificationChannel work=new NotificationChannel(WORK_CHANNEL,c.getString(R.string.work_channel),NotificationManager.IMPORTANCE_LOW);
        work.setSound(null,null);work.enableVibration(false);work.setShowBadge(false);
        NotificationChannel result=new NotificationChannel(RESULT_CHANNEL,c.getString(R.string.result_channel),NotificationManager.IMPORTANCE_DEFAULT);
        result.setSound(null,null);result.enableVibration(false);
        m.createNotificationChannel(work);m.createNotificationChannel(result);
    }
    private static PendingIntent launch(Context c){
        Intent i=new Intent(c,MainActivity.class).setAction(Intent.ACTION_MAIN).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return PendingIntent.getActivity(c,0,i,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
    }
    private static Notification work(Context c){
        Notification.Builder b=new Notification.Builder(c,WORK_CHANNEL)
                .setSmallIcon(R.drawable.ic_work_notification).setContentTitle(c.getString(R.string.app_name))
                .setContentText(label==null?c.getString(R.string.working):label)
                .setOngoing(true).setOnlyAlertOnce(true).setContentIntent(launch(c))
                .setVisibility(Notification.VISIBILITY_PRIVATE).setProgress(100,Math.max(0,percent),percent<0);
        if(Build.VERSION.SDK_INT>=31)b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        return b.build();
    }
    static boolean begin(Context c,Object job,String step){
        channels(c);token=job;label=step;percent=-1;lastUpdate=0;
        try{c.getSystemService(NotificationManager.class).cancel(RESULT_ID);}catch(RuntimeException ignored){}
        try{
            if(!starting){starting=true;c.startForegroundService(new Intent(c,TaskService.class));}
            return true;
        }catch(RuntimeException denied){token=null;starting=false;return false;}
    }
    @android.annotation.SuppressLint("MissingPermission") // Foreground-service notice; denied notification access is safe.
    static void progress(Context c,Object job,String step,int value){
        if(token!=job)return;
        boolean stage=!java.util.Objects.equals(label,step);
        label=step;percent=value;
        long now=SystemClock.elapsedRealtime();
        if(instance!=null&&!starting&&(stage||now-lastUpdate>=750)){
            lastUpdate=now;
            try{c.getSystemService(NotificationManager.class).notify(WORK_ID,work(c));}catch(RuntimeException ignored){}
        }
    }
    @android.annotation.SuppressLint("MissingPermission") // canNotify checks Android runtime permission and channel.
    static void finish(Context c,Object job,String result,boolean notify){
        if(token!=job)return;
        token=null;label=null;
        if(instance!=null&&!starting){TaskService service=instance;instance=null;service.stopForeground(STOP_FOREGROUND_REMOVE);service.stopSelf();}
        if(notify&&canNotify(c)){
            try{
                Notification n=new Notification.Builder(c,RESULT_CHANNEL)
                        .setSmallIcon(R.drawable.ic_work_notification).setContentTitle(c.getString(R.string.app_name))
                        .setContentText(result).setStyle(new Notification.BigTextStyle().bigText(result))
                        .setContentIntent(launch(c)).setAutoCancel(true).setVisibility(Notification.VISIBILITY_PRIVATE).build();
                c.getSystemService(NotificationManager.class).notify(RESULT_ID,n);
            }catch(RuntimeException ignored){}
        }
    }
    @Override public void onCreate(){super.onCreate();instance=this;channels(this);}
    @Override public int onStartCommand(Intent intent,int flags,int id){
        instance=this;starting=false;
        try{
            // Even a task that finished before service startup must meet the foreground-start contract.
            startForeground(WORK_ID,work(this),ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
            if(token==null){stopForeground(STOP_FOREGROUND_REMOVE);stopSelf(id);}
        }catch(RuntimeException failure){stopSelf(id);}
        return START_NOT_STICKY;
    }
    @Override public void onDestroy(){if(instance==this){instance=null;starting=false;}super.onDestroy();}
    @Override public IBinder onBind(Intent intent){return null;}
}
