package studio.guoug.christina.overlay;
public final class SpringSmoke {
  static void check(boolean v,String m){if(!v)throw new AssertionError(m);}
  static void verify(int hz,float speed){
    SpringAxis a=new SpringAxis(180);
    a.retarget(332);
    for(int i=0;i<Math.round(hz*.043f);i++)a.step(1f/hz,speed);
    float x=a.value,v=a.velocity;
    check(x>180&&x<332&&v>0,"partial expand "+hz+"/"+speed);
    a.retarget(180);
    check(x==a.value&&v==a.velocity,"interrupt preserved position and velocity");
    float ceiling=x;
    for(int i=0;i<hz*6;i++){if(!a.step(1f/hz,speed))break;ceiling=Math.max(ceiling,a.value);}
    check(a.value==180&&a.velocity==0&&a.atRest(),"settlement "+hz+"/"+speed);
    check(ceiling>=x&&ceiling<=335,"bounded interrupted overshoot");
    a.retarget(322);a.step(1f/hz,speed);a.snap(322);check(a.value==322&&a.velocity==0,"reduced motion snap");
  }
  public static void main(String[] args){
    for(int hz:new int[]{30,60,90,120,144})
      for(float rate:new float[]{.25f,.5f,1f,1.5f,2f})verify(hz,rate);
    System.out.println("PASS physical spring at 25 step/rate combinations, reverse mid-flight, bounded overshoot and reduced-motion snap");
  }
}
