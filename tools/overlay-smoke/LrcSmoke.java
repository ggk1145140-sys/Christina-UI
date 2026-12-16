package studio.guoug.christina.overlay;
import java.nio.charset.StandardCharsets;
public class LrcSmoke {
 public static void main(String[] a) {
   byte[] input="[ti:Test]\n[00:01.50]第一句\n[00:02.005][00:04.7]Repeated\n[00:65.00]Invalid\n".getBytes(StandardCharsets.UTF_8);
   if(!LrcLyrics.validate(input)||LrcLyrics.validate("invalid".getBytes(StandardCharsets.UTF_8)))throw new AssertionError("format validation");
   LrcLyrics lyrics=new LrcLyrics(input);
   long[] t={1000,1499,1500,2004,2005,4699,4700,99999};
   String[] want={"","","第一句","第一句","Repeated","Repeated","Repeated","Repeated"};
   for(int i=0;i<t.length;i++)if(!want[i].equals(lyrics.at(t[i])))throw new AssertionError("at "+t[i]+" actual "+lyrics.at(t[i]));
   System.out.println("PASS timed LRC decoding, multiple time stamps, rejected invalid input");
 }
}
