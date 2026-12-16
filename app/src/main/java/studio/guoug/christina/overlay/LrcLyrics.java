package studio.guoug.christina.overlay;

import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;

final class LrcLyrics {
    private static final Pattern TIME=Pattern.compile("\\[(\\d{1,3}):(\\d{2})(?:[.:](\\d{1,3}))?\\]");
    private final TreeMap<Long,String> lines=new TreeMap<>();
    static boolean validate(byte[] bytes){return !new LrcLyrics(bytes).lines.isEmpty();}
    LrcLyrics(byte[] bytes){
        String s=new String(bytes,StandardCharsets.UTF_8);
        for(String line:s.split("\\R",2048)){
            if(line.indexOf('[')<0)continue;
            Matcher m=TIME.matcher(line);
            String body=TIME.matcher(line).replaceAll("").trim();
            if(body.isEmpty())continue;
            if(body.length()>150)body=body.substring(0,150);
            while(m.find()){
                int min=Integer.parseInt(m.group(1)),sec=Integer.parseInt(m.group(2));
                if(sec>59)continue;
                String f=m.group(3);long frac=f==null?0:Integer.parseInt((f+"00").substring(0,3));
                lines.put((min*60L+sec)*1000+frac,body);
                if(lines.size()>=1800)return;
            }
        }
    }
    String at(long ms){Map.Entry<Long,String> l=lines.floorEntry(ms);return l==null?"":l.getValue();}
}
