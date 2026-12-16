package studio.guoug.christina.overlay;

import android.app.Notification;
import android.app.PendingIntent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import java.util.regex.Pattern;

public final class IslandNotificationListener extends NotificationListenerService {
    private final Handler main=new Handler(Looper.getMainLooper());
    private static final Pattern SECRET=Pattern.compile("(?iu)\\b(?:OTP|one[- ]time|passcode|verification|payment|receipt|bank|paid|transfer|transaction|PIN)\\b|验证码|校验码|动态码|安全码|登录码|支付|转账|扣款|收款|银行卡|账单|交易|密码|[0-9０-９]{4,}");
    static final class Event{
        final String pkg,title,message,key;
        final PendingIntent open;
        final int progress,max;
        Event(String p,String t,String m,String k,PendingIntent o,int prog,int total){pkg=p;title=t;message=m;key=k;open=o;progress=prog;max=total;}
    }
    @Override public void onListenerConnected(){main.post(()->{IslandService s=IslandService.current;if(s!=null)s.connectMedia();PetService pet=PetService.current;if(pet!=null)pet.refreshNotificationAccess();});}
    @Override public void onListenerDisconnected(){main.post(()->{IslandService s=IslandService.current;if(s!=null)s.disconnectMedia();PetService pet=PetService.current;if(pet!=null)pet.refreshNotificationAccess();});}
    @Override public void onNotificationPosted(StatusBarNotification value){
        SharedPreferences p=OverlayCommon.prefs(this);
        if(value!=null && value.getNotification()!=null && (!value.getPackageName().equals(getPackageName()))) {
            Notification nn=value.getNotification();
            if(Notification.CATEGORY_TRANSPORT.equals(nn.category)||(nn.extras!=null&&nn.extras.containsKey(Notification.EXTRA_MEDIA_SESSION))){
                if(IslandService.current==null)main.post(()->OverlayCommon.refreshMusicWidget(this));
            }
        }
        IslandService island=IslandService.current;
        if(island==null||!island.acceptsNotificationCards()||!p.getBoolean("ov_notification_enabled",false)||value==null)return;
        String pkg=value.getPackageName();
        if(pkg.equals(getPackageName())||OverlayCommon.inList(p.getString("ov_notification_deny",""),pkg)
          ||!OverlayCommon.inList(p.getString("ov_notification_allow",""),pkg))return;
        Notification n=value.getNotification();
        if(n==null||n.visibility==Notification.VISIBILITY_SECRET||(n.flags&Notification.FLAG_GROUP_SUMMARY)!=0||Notification.CATEGORY_TRANSPORT.equals(n.category))return;
        Bundle b=n.extras;
        String rawTitle=clean(b==null?null:b.getCharSequence(Notification.EXTRA_TITLE));
        String rawMsg=clean(b==null?null:b.getCharSequence(Notification.EXTRA_TEXT));
        boolean canShow=p.getBoolean("ov_notification_content",false)
             &&OverlayCommon.inList(p.getString("ov_notification_details",""),pkg)
             &&!SECRET.matcher(rawTitle+" "+rawMsg).find();
        String app;
        try{app=getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(pkg,0)).toString();}
        catch(Exception e){app=pkg;}
        String heading=app;
        String message=OverlayCommon.tr(this,"新通知 · 内容已隐藏","New notification · content hidden");
        int max=0,progress=0;
        if(Notification.CATEGORY_CALL.equals(n.category))message=OverlayCommon.tr(this,"通话活动","Call activity");
        else if(Notification.CATEGORY_NAVIGATION.equals(n.category))message=OverlayCommon.tr(this,"导航活动","Navigation activity");
        else if(b!=null&&b.getInt(Notification.EXTRA_PROGRESS_MAX,0)>0){
            max=b.getInt(Notification.EXTRA_PROGRESS_MAX);progress=OverlayCommon.clamp(b.getInt(Notification.EXTRA_PROGRESS),0,max);
            message=OverlayCommon.tr(this,"进行中","In progress")+" · "+(int)(progress*100L/max)+"%";
        }else if(canShow){heading=rawTitle.isEmpty()?app:rawTitle; message=rawMsg.isEmpty()?app:rawMsg;}
        final Event e=new Event(pkg,heading,message,value.getKey(),n.contentIntent,progress,max);
        main.post(()->{IslandService s=IslandService.current;if(s!=null)s.showEvent(e);});
    }
    @Override public void onNotificationRemoved(StatusBarNotification value){if(value!=null)main.post(()->{IslandService s=IslandService.current;if(s!=null)s.removeEvent(value.getKey());});}
    private static String clean(CharSequence s){
        if(s==null)return "";
        String v=s.toString().replaceAll("[\\p{Cntrl}\\u202A-\\u202E\\u2066-\\u2069]"," ").trim();
        return v.length()>130?v.substring(0,130):v;
    }
}
