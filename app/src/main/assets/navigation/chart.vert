#version 300 es
precision highp float;
layout(location=0) in vec3 pos;
layout(location=1) in vec3 color;
layout(location=2) in float kind;
uniform vec4 view;
uniform vec4 sailing;
uniform vec2 clockTurn;
out vec3 world;
out vec3 tint;
flat out int material;
void main(){
    vec3 p=pos;
    float t=clockTurn.x;
    material=int(kind);
    tint=color;
    if(material==1){
        float a=sailing.z;
        p.xz=mat2(cos(a),sin(a),-sin(a),cos(a))*p.xz+sailing.xy;
        p.y+=.006*sin(t*3.2)+.008;
        p.x+=p.y*.068*sin(t*2.8);
    }
    world=p;
    float b=clockTurn.y;
    vec2 q=mat2(cos(b),sin(b),-sin(b),cos(b))*p.xz;
    vec2 xy=view.xy+view.zw*vec2(q.x,q.y*.76-p.y*.65);
    gl_Position=vec4(xy.x*2.-1.,1.-xy.y*2.,-(.65*q.y+.76*p.y)*.35,1.);
}
