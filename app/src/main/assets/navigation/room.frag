#version 300 es
precision highp float;
uniform sampler2D room;
uniform vec4 env;
in vec2 uv;
out vec4 outColor;
void main(){
    vec2 p=uv-.5;
    vec2 frame=vec2(p.x*min(1.,env.x*1.1),p.y*min(1.,1.2/env.x));
    frame*=1.-.12*env.z;
    frame.x+=.003*sin(env.y*.6);
    float lantern=(1.-smoothstep(.10,.36,uv.y))*smoothstep(.19,.30,abs(p.x));
    frame.x+=lantern*uv.y*.043*sin(env.y*1.36+sign(p.x));
    vec3 col=texture(room,frame+vec2(.5,.60)).rgb;
    col*=.92-.40*smoothstep(.28,.64,length(p));
    col=mix(col,vec3(.045,.068,.107),smoothstep(.32,.88,uv.y)*.92);
    outColor=vec4(col,1.);
}
