package studio.guoug.christina.overlay;

/** Analytic underdamped spring in pixels. Retargeting preserves current position and velocity. */
final class SpringAxis {
    float value,velocity,target;
    SpringAxis(float initial){snap(initial);}
    void snap(float x){target=value=x;velocity=0;}
    void retarget(float x){target=x;}
    boolean step(float seconds,float speed){
        if(atRest()){snap(target);return false;}
        double dt=Math.max(0,Math.min(.080,seconds))*Math.max(.25,Math.min(2,speed));
        double omega=23.0,damp=.81,decay=omega*damp,wd=omega*Math.sqrt(1-damp*damp);
        double y=value-target,v=velocity,b=(v+decay*y)/wd,cs=Math.cos(wd*dt),sn=Math.sin(wd*dt),e=Math.exp(-decay*dt);
        double next=y*cs+b*sn;
        value=(float)(target+e*next);
        velocity=(float)(e*(-decay*next+wd*(-y*sn+b*cs)));
        if(atRest()){snap(target);return false;}
        return true;
    }
    boolean atRest(){return Math.abs(value-target)<.28f&&Math.abs(velocity)<4f;}
}
