package studio.guoug.christina.overlay;

import android.app.*;
import android.content.*;
import android.os.*;

/** User-started local countdown only. No mirroring or promotion for other events. */
final class TimerNotice {
    private static final String CHANNEL="christina_local_countdown";
    private static final int ID=4103;
    private TimerNotice(){}
    static boolean enabled(Context c){
        NotificationManager n=c.getSystemService(NotificationManager.class);
        if(!OverlayCommon.prefs(c).getBoolean("ov_timer_notification",false)||n==null||!n.areNotificationsEnabled())return false;
        NotificationChannel channel=n.getNotificationChannel(CHANNEL);
        return channel==null||channel.getImportance()!=NotificationManager.IMPORTANCE_NONE;
    }
    static void update(Context c,long elapsedTarget,boolean finished){
        NotificationManager nm=c.getSystemService(NotificationManager.class);
        if(nm==null)return;
        if(!enabled(c)||(!finished&&elapsedTarget<=SystemClock.elapsedRealtime())){
            cancel(c);return;
        }
        long remaining=Math.max(0,elapsedTarget-SystemClock.elapsedRealtime());
        NotificationChannel channel=new NotificationChannel(CHANNEL,OverlayCommon.tr(c,"本地倒计时","Local countdown"),NotificationManager.IMPORTANCE_LOW);
        channel.setShowBadge(false);nm.createNotificationChannel(channel);
        Intent open=new Intent(c,OverlayPanel.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent panel=PendingIntent.getActivity(c,ID,open,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b=new Notification.Builder(c,CHANNEL).setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(finished?OverlayCommon.tr(c,"倒计时结束","Countdown finished"):OverlayCommon.tr(c,"Christina 倒计时","Christina countdown"))
            .setContentIntent(panel).setOnlyAlertOnce(true).setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOngoing(!finished).setCategory(Notification.CATEGORY_STOPWATCH);
        if(finished){
            b.setContentText(OverlayCommon.tr(c,"你设置的计时已结束","Your local countdown has ended")).setTimeoutAfter(12000);
        }else{
            long endWall=System.currentTimeMillis()+remaining;
            b.setWhen(endWall).setShowWhen(true).setUsesChronometer(true).setChronometerCountDown(true).setTimeoutAfter(remaining+1200);
            PendingIntent stop=PendingIntent.getService(c,ID,new Intent(c,IslandService.class).setAction(IslandService.STOP_TIMER),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
            b.addAction(new Notification.Action.Builder(android.R.drawable.ic_menu_close_clear_cancel,OverlayCommon.tr(c,"结束","End"),stop).build());
            if(Build.VERSION.SDK_INT>=36&&OverlayCommon.prefs(c).getBoolean("ov_timer_live",false))requestPlatformPromotion(nm,b);
        }
        try{nm.notify(ID,b.build());}catch(RuntimeException ignored){}
    }
    private static void requestPlatformPromotion(NotificationManager nm,Notification.Builder b){
        try{
            // API 36 eligibility check. The base 36 public stubs do not expose the Builder setter.
            // Use the documented Notification extras key supported by AndroidX and Android instead.
            // https://developer.android.com/reference/android/app/Notification#EXTRA_REQUEST_PROMOTED_ONGOING
            Boolean allowed=(Boolean)NotificationManager.class.getMethod("canPostPromotedNotifications").invoke(nm);
            if(Boolean.TRUE.equals(allowed)){
                Bundle extras=new Bundle();extras.putBoolean("android.requestPromotedOngoing",true);
                b.addExtras(extras);
            }
        }catch(ReflectiveOperationException|RuntimeException ignored){/* OEM or API lacks promotion: normal notice remains. */}
    }
    static int activeMode(Context c){
        NotificationManager n=c.getSystemService(NotificationManager.class);
        if(n==null)return 0;
        try{
            int flag=0;
            if(Build.VERSION.SDK_INT>=36)try{flag=Notification.class.getField("FLAG_PROMOTED_ONGOING").getInt(null);}catch(ReflectiveOperationException ignored){}
            for(android.service.notification.StatusBarNotification item:n.getActiveNotifications())
                if(item.getId()==ID&&item.getNotification()!=null)
                    return flag!=0&&(item.getNotification().flags&flag)!=0?2:1;
        }catch(RuntimeException ignored){}
        return 0;
    }
    static void cancel(Context c){
        NotificationManager nm=c.getSystemService(NotificationManager.class);
        if(nm!=null)try{nm.cancel(ID);}catch(RuntimeException ignored){}
    }
}
