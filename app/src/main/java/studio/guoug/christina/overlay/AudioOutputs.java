package studio.guoug.christina.overlay;

import android.content.Context;
import android.media.AudioDeviceCallback;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.os.Handler;

/** Public audio-output types only; no Bluetooth scans, addresses, labels, or privileged calls. */
final class AudioOutputs implements AutoCloseable {
    interface Listener { void routeChanged(boolean connected); }
    private final AudioManager audio;
    private final Handler handler;
    private final Listener listener;
    private Boolean previous;
    private boolean registered;
    private final AudioDeviceCallback callback=new AudioDeviceCallback(){
        @Override public void onAudioDevicesAdded(AudioDeviceInfo[] devices){read();}
        @Override public void onAudioDevicesRemoved(AudioDeviceInfo[] devices){read();}
    };
    AudioOutputs(Context ctx,Handler h,Listener l){audio=ctx.getSystemService(AudioManager.class);handler=h;listener=l;}
    void start(){
        if(audio==null||registered)return;
        try{audio.registerAudioDeviceCallback(callback,handler);registered=true;read();}
        catch(RuntimeException ignored){}
    }
    private void read(){
        if(!registered)return;
        try{
            boolean connected=false;
            for(AudioDeviceInfo info:audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS))if(info.isSink()&&isBluetoothType(info.getType())){connected=true;break;}
            if(previous==null?connected:previous!=connected)listener.routeChanged(connected);
            previous=connected;
        }catch(RuntimeException ignored){}
    }
    static boolean isBluetoothType(int i){
        return i==AudioDeviceInfo.TYPE_BLUETOOTH_A2DP||i==AudioDeviceInfo.TYPE_BLUETOOTH_SCO
            ||i==AudioDeviceInfo.TYPE_BLE_HEADSET||i==AudioDeviceInfo.TYPE_BLE_SPEAKER||i==AudioDeviceInfo.TYPE_HEARING_AID;
    }
    @Override public void close(){
        if(registered){registered=false;try{audio.unregisterAudioDeviceCallback(callback);}catch(RuntimeException ignored){}}
        previous=null;
    }
}
