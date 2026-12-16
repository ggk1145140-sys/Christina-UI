package studio.guoug.christina.home;

import android.content.Context;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.PlaybackState;
import android.os.SystemClock;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.TreeMap;
import java.util.regex.*;

final class LocalLyrics {
 private LocalLyrics(){}
 static final Pattern TIME=Pattern.compile("\\[(\\d{1,3}):(\\d{2})(?:[.:](\\d{1,3}))?\\]");
 static final Pattern OFFSET=Pattern.compile("\\[offset:([+-]?\\d{1,5})\\]",Pattern.CASE_INSENSITIVE);
 static final int LIMIT=256*1024;
 private static String read(File f)throws IOException{
  if(!f.isFile()||f.length()>LIMIT)throw new IOException("invalid lyrics");
  return new String(Files.readAllBytes(f.toPath()),StandardCharsets.UTF_8);
 }
 static TreeMap<Long,String> parse(File f) throws IOException{
  String all=read(f);Matcher off=OFFSET.matcher(all);long shift=off.find()?Long.parseLong(off.group(1)):0;
  TreeMap<Long,String> result=new TreeMap<>();
  for(String line:all.split("\\R",4000)){
   Matcher m=TIME.matcher(line);
   java.util.List<Long> times=new java.util.ArrayList<>();int end=0;
   while(m.find()&&times.size()<20){int secs=Integer.parseInt(m.group(2));if(secs>59)continue;
    String q=m.group(3);long frac=q==null?0:Long.parseLong(q)*(q.length()==1?100:q.length()==2?10:1);
    times.add((Long.parseLong(m.group(1))*60+secs)*1000+frac+shift);end=m.end();
   }
   if(end>0){
    String text=HomeUi.tidy(line.substring(end),170);
    if(!text.isEmpty())for(Long t:times){if(result.size()>=5000)return result;result.put(Math.max(0,t),text);}
   }
  }
  return result;
 }
 static long position(MediaController c){try{
  if(c==null)return -1;PlaybackState s=c.getPlaybackState();if(s==null||s.getPosition()<0)return -1;
  long p=s.getPosition();long last=s.getLastPositionUpdateTime();
  if(s.getState()==PlaybackState.STATE_PLAYING&&last>0)p+=(long)(Math.max(0,SystemClock.elapsedRealtime()-last)*s.getPlaybackSpeed());
  return Math.max(0,p);
 }catch(Exception e){return -1;}}
 static String title(MediaController c){try{MediaMetadata m=c==null?null:c.getMetadata();if(m==null)return "";String n=m.getString(MediaMetadata.METADATA_KEY_TITLE);return n==null?"":HomeUi.tidy(n,140);}catch(Exception e){return "";}}
 static String line(Context c,int id,MediaController ctrl){
  File f=HomeMedia.file(c,"widget_lrc_"+id);
  if(!f.isFile())return "在设置里导入本地 LRC 文件";
  long progress=position(ctrl);
  if(progress<0)return "没有可读取的媒体播放进度";
  String bound=ChristinaWidget.config(c).getString(ChristinaWidget.key(id,"lrcTrack"),"");
  if(!bound.isEmpty()&&!bound.equals(title(ctrl)))return "当前歌曲与已绑定的歌词不一致";
  try{
   java.util.Map.Entry<Long,String> found=parse(f).floorEntry(progress);
   return found==null?"还未到第一行歌词":found.getValue();
  }catch(IOException e){return "无法读取本地歌词";}
 }
}
