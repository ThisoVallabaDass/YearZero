#version 300 es
precision highp float;
layout(location=0) in vec3 pos;
layout(location=1) in vec2 uv;
layout(location=2) in vec3 dye;
layout(location=3) in vec2 kind;
uniform vec3 eye;
uniform vec2 focal;
uniform vec4 stage;
uniform vec4 props;
uniform int books;
uniform int selected;
out vec3 world;
out vec3 base;
out vec2 surface;
flat out int finish;
out float shine;

float hash(float i) { return fract(sin(i*13.13+2.14)*355.34); }
mat2 spin(float a) {return mat2(cos(a),sin(a),-sin(a),cos(a));}
void main(){
    float t=stage.x;
    float opened=stage.y;
    float take=stage.z;
    vec3 p=pos;
    base=dye;
    finish=int(kind.x);
    surface=uv;
    int j=int(kind.y);
    shine=0.;
    if(books==1){
        int id=gl_InstanceID;
        int bank=id/112;
        int row=(id/14)%8;
        int col=id%14;
        float side=bank%2==0 ? -1. : 1.;
        float f=float(id);
        float variety=hash(f+5.);
        vec3 palette[7]=vec3[7](vec3(.54,.145,.09),vec3(.115,.29,.23),vec3(.22,.16,.255),
            vec3(.49,.235,.082),vec3(.09,.21,.28),vec3(.40,.096,.15),vec3(.65,.36,.15));
        base*=palette[int(variety*7.)]*(.78+.47*hash(f+7.));
        vec3 anchor=vec3(side*(1.288+float(col)*.0855+float(bank/2)*1.36),.807+.48*float(row),.086+hash(f)*.032);
        vec3 local=(pos-vec3(0,.5,0))*vec3(.082,.29+.105*hash(f+2.),.335);
        anchor.y+=.5*(.29+.105*hash(f+2.));
        p=anchor+local;
        if(bank<2 && row==3 && col==4 && selected==bank+1){
            float pull=smoothstep(.0,.72,take);
            float fly=smoothstep(.3,1.,take);
            float flatten=fly*1.5708;
            local.xy=spin(flatten)*local.xy;
            local.xz=spin(flatten)*local.xz;
            p=mix(anchor+vec3(0.,0.,pull*.62),vec3(0.,1.17,2.32),fly)+local*(1.+.72*fly);
            shine=sin(3.14159*take);
        }
    }
    if(j==1 || j==2) p.x+=(j==1 ? -1. : 1.)*5.8*smoothstep(.0,.65,opened);
    if(j==6) {p.x+=props.x*.66; p.z+=(3.22-p.y)*.14;}
    if(j==7) p.z+=props.y*.38;
    if(j==8) p.xy=spin(props.z*3.14159)*(p.xy-vec2(-.79,1.126))+vec2(-.79,1.126);
    if(j==9) p.xz=spin(props.w*6.283)*(p.xz-vec2(-.46,.23))+vec2(-.46,.23);
    if(j==10 || j==11){
        float pole=j==10?-1.15:1.15;
        p.xy=spin(.045*sin(t*1.32+pole))*(p.xy-vec2(pole,4.69))+vec2(pole,4.69);
    }
    if(j==12) {
        float page=smoothstep(.4,1.,take);
        vec2 hinge=vec2(0.,1.079);
        p.xy=spin(-3.14159*page)*(p.xy-hinge)+hinge;
        p.y+=.043*sin(page*3.14159)*sin(abs(pos.x)*7.5);
    }
    if(finish==4) p.x+=.025*uv.x*sin(uv.y*5.+t*1.14);
    if(selected==3 && finish==6 && books==0 && pos.y>1.15){
        p+=vec3(.59,.34,.52)*sin(take*3.14159);
        shine=sin(take*3.14159);
    }
    world=p;
    float d=eye.z-p.z;
    vec2 clip=(p.xy-eye.xy)*2.*focal;
    clip=spin(.0038*sin(t*.77))*clip;
    gl_Position=vec4(clip.x,clip.y+.12*d,d*.99-.28,d);
}
