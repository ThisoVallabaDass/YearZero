#version 300 es
precision highp float;
in vec3 world;
in vec3 tint;
flat in int material;
out vec4 outColor;
uniform vec2 clockTurn;
uniform vec4 sailing;
uniform vec4 ports[5];
uniform int chosen;
float hash(vec2 p){
    vec3 a=fract(vec3(p.xyx)*vec3(.1031,.103,.0973));
    a+=dot(a,a.yzx+33.33);
    return fract((a.x+a.y)*a.z);
}
float noise(vec2 p){
    vec2 i=floor(p);
    vec2 f=fract(p); f=f*f*(3.-2.*f);
    return mix(mix(hash(i),hash(i+vec2(1,0)),f.x),mix(hash(i+vec2(0,1)),hash(i+vec2(1,1)),f.x),f.y);
}
float edge(float p,float w){return 1.-smoothstep(w,w+.003,abs(p));}
void main(){
    vec2 p=world.xz;
    float t=clockTurn.x;
    float r=length(p);
    vec3 col=tint;
    float cloud=smoothstep(.35,.83,noise(p*3.+vec2(-t*.09,t*.02)));
    if(material==2 && r<1.){
        float d=2.;
        float halo=0.;
        for(int i=0;i<5;i++){
            vec2 v=p-ports[i].xy;
            float dist=length(v*vec2(1.,1.2));
            if(chosen==i) halo=edge(dist-.252-.009*sin(3.*t),.006);
            d=min(d,dist);
        }
        float wave=noise(p*vec2(17.,65.)+vec2(t*.47,t*.92));
        float shimmer=noise(p*vec2(10.,47.)-vec2(t*.67,t*.6));
        float coast=d+wave*.021+.014*sin(39.*p.x)*sin(23.*p.y);
        float shoal=1.-smoothstep(.21,.35,coast);
        col=mix(vec3(.025,.16,.35),vec3(.025,.5,.67),.76-.38*p.y-.29*r+wave*.29);
        col=mix(col,vec3(.13,.88,.79),shoal);
        col+=.34*shoal*pow(.5+.5*sin(220.*coast-t*3.),4.);
        col+=.59*smoothstep(1.46,1.87,shimmer+wave);
        vec2 grid=abs(fract(p*5.+.5)-.5);
        col+=vec3(.14,.22,.24)*(1.-smoothstep(0.,.014,min(grid.x,grid.y)))*.53;
        col+=.16*edge(r-.944,.001);
        // Brass compass rose inlaid in the central harbor.
        float a=atan(p.y,p.x);
        float needle=pow(max(cos(8.*a),0.),6.)*(.19+.075*cos(4.*a));
        float inlay=max(edge(r-.21,.003),edge(r-.245,.001));
        inlay=max(inlay,step(r,needle)*(.42+.38*step(0.,sin(8.*a))));
        col=mix(col,vec3(.97,.86,.55),inlay*.71);
        col*=1.-.35*smoothstep(.92,1.,r);
        col+=halo*vec3(.95,.70,.18);
        col*=.94+.1*shimmer;
        float keel=length((p-sailing.xy)*vec2(1.,1.5));
        col*=.58+.42*smoothstep(.04,.095,keel);
        col+=edge(keel-.089-.012*sin(t*4.),.002)*.48;
    }else if(material==2){
        float a=atan(p.y,p.x);
        float wood=noise(vec2(r*295.,a*7.));
        col=vec3(.40,.185,.085)*(.7+.48*wood);
        float tick=step(.968,cos(a*80.))*step(r,1.028+step(.999,cos(a*16.))*.026);
        float gold=max(max(edge(r-1.008,.008),edge(r-1.097,.006)),max(tick,edge(r-1.055,.002)));
        gold=max(gold,step(.998,cos(a*16.))*edge(r-1.074,.005));
        col=mix(col,vec3(1.,.76,.38)*(.86+.19*sin(a*4.+.8)),gold);
    }else if(material==3){
        col*=.8+.2*noise(vec2(world.y*335.,p.x*9.));
    }
    col*=1.-cloud*.16;
    outColor=vec4(col*(.32+.68*sailing.w),1.);
}
