package studio.guoug.christina.home;

import android.app.Activity;
import android.content.ComponentName;
import android.os.Bundle;

public final class ShortcutTarget extends Activity {
 @Override public void onCreate(Bundle b){
  super.onCreate(b);
  ComponentName c=ComponentName.unflattenFromString(getIntent().getStringExtra("app")==null?"":getIntent().getStringExtra("app"));
  if(LocalApps.available(this,c))HomeUi.launch(this,LocalApps.target(c));else HomeUi.toast(this,"对应应用已移除或不可启动");
  finish();
 }
}
