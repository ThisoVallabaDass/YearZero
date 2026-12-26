#version 300 es
precision highp float;
in vec3 world;
in vec3 base;
in vec2 surface;
flat in int finish;
in float shine;
uniform vec4 stage;
uniform vec3 eye;
uniform vec2 screen;
out vec4 result;

float hash(vec2 p){
    vec3 a=fract(vec3(p.xyx)*vec3(.1031,.103,.0973));
    a+=dot(a,a.yzx+33.33);
    return fract((a.x+a.y)*a.z);
}
float noise(vec2 p){
    vec2 i=floor(p); vec2 f=fract(p); f=f*f*(3.-2.*f);
    return mix(mix(hash(i),hash(i+vec2(1,0)),f.x),mix(hash(i+vec2(0,1)),hash(i+vec2(1,1)),f.x),f.y);
}
float stripe(float x,float halfWidth){return 1.-smoothstep(halfWidth,halfWidth+.009,abs(x));}
vec3 horizon(vec2 p,float t,float day){
    float y=p.y-2.16+.018*sin(.77*t);
    vec3 gold=vec3(1.,.74,.41);
    vec3 sky=mix(vec3(.99,.87,.66),vec3(.15,.56,.85),smoothstep(.0,1.44,y));
    float cloud=noise(p*vec2(2.4,6.3)-t*.08)+.4*noise(p*vec2(9.,17.)-t*.12);
    sky=mix(sky,vec3(1.,.966,.88),smoothstep(.65,1.,cloud)*.84);
    sky=mix(vec3(.046,.109,.259)+.18*sky,sky,day);
    sky+=vec3(1.,.92,.68)*(1.-smoothstep(.141,.148,distance(p,vec2(.28,3.42))));
    float ridge=.36*noise(vec2(p.x*4.,.5))+.1*noise(vec2(p.x*10.,2.))-.15;
    if(y<ridge) sky=mix(vec3(.14,.35,.41),vec3(.38,.63,.62),day);
    if(y<0.){
        vec2 wave=vec2(p.x*8.,y*92.);
        float crest=noise(wave+vec2(t*.9,t*1.4));
        float reflection=exp(-8.*abs(p.x-.28))*(.55+.45*crest);
        sky=mix(vec3(.06,.27,.45),vec3(.19,.76,.85),crest)+gold*reflection;
        sky+=smoothstep(.72,.89,crest)*.37;
        sky*=.4+.6*day;
    }
    return sky;
}
void main(){
    vec2 uv=surface;
    vec3 p=world;
    float t=stage.x;
    float day=stage.w;
    vec3 n=normalize(cross(dFdx(p),dFdy(p)));
    vec3 v=normalize(eye-p);
    if(dot(n,v)<0.) n=-n;
    vec3 gold=vec3(.99,.713,.313);
    vec3 col=base;
    vec2 rim=min(uv,1.-uv);
    float spec=0.;
    if(finish==0){
        vec2 wood=mix(p.xy,p.zy,abs(n.x));
        if(abs(n.y)>.6) wood=p.xz;
        float fiber=noise(wood*vec2(3.,47.));
        float grain=sin(284.*wood.y+3.*sin(wood.x*3.)+fiber*3.);
        col*=.83+.24*fiber+.07*grain;
        col*=.66+.34*smoothstep(.0,.048,min(rim.x,rim.y));
        spec=.09;
    }else if(finish==1){
        spec=.59;
    }else if(finish==6){
        float arc=sin(uv.x*3.14159);
        col*=.60+.51*arc;
        col+=.074*stripe(uv.x-.22,.044);
        float band=max(stripe(rim.y-.075,.009),stripe(rim.y-.131,.007));
        float leaf=abs(uv.x-.5)*.22+abs(uv.y-.34);
        float gilt=max(band,stripe(leaf-.052,.007));
        if(rim.x>.13 && uv.y>.52 && uv.y<.745) gilt=max(gilt,.70*stripe(fract(uv.y*27.)-.5,.124));
        col=mix(col,gold,gilt);
        col*=.64+.36*smoothstep(.0,.15,rim.y);
        spec=.08+gilt*.22;
    }else if(finish==4){
        col=mix(col,gold,.90*max(stripe(uv.x-.956,.010),stripe(uv.y-.28,.026)));
    }else if(finish==5){
        if(uv.x>.12 && uv.x<.88 && rim.y>.13 && abs(n.y)>.74) col*=1.-.51*stripe(fract(uv.y*16.)-.5,.104);
    }else if(finish==8){
        float globe=noise(p.xy*14.)+.3*noise(p.xy*31.);
        col=mix(col,gold,smoothstep(.6,.64,globe));
        col+=.14*stripe(fract(uv.x*12.)-.5,.033);
    }
    vec3 bulb=vec3(.64,1.34,1.86);
    float lamp=1./(.14+3.8*dot(p-bulb,p-bulb));
    vec3 lantern=vec3(1.15,3.49,1.08);
    vec3 delta=vec3(abs(p.x),p.yz)-lantern;
    lamp+=1./(.26+1.83*dot(delta,delta));
    lamp*=.98+.02*sin(t*9.)+.01*sin(t*24.);
    vec3 sun=normalize(vec3(-p.x,3.45-p.y,-1.-p.z));
    float glint=pow(max(0.,dot(n,normalize(v+normalize(bulb-p)))),13.);
    float sky=(.54+day*.29)+day*.33*max(0.,dot(n,sun));
    vec3 light=vec3(.96,.94,1.)*sky+vec3(.97,.56,.21)*min(lamp,1.61);
    col=col*light+spec*gold*(glint+.35*max(0.,n.y));
    if (finish==2) col=mix(vec3(1.,.48,.06),vec3(1.,1.,.68),sin(uv.y*3.14));
    if (finish==3) col=horizon(uv,t,day);
    col+=gold*shine*.68;
    // Light pools below the lamp and between the window mullions.
    vec2 q=gl_FragCoord.xy/screen-.5;
    col*=1.-.61*dot(q,q);
    col*=.46+.54*smoothstep(.12,.91,stage.y);
    result=vec4(col,1.);
}
