// Sails and flags: the wind fills them and runs ripples across.
layout(location = 0) in vec3 a_pos;
layout(location = 1) in vec3 a_nor;
layout(location = 2) in vec2 a_uv;
layout(location = 4) in vec4 a_tint;
layout(location = 5) in vec4 a_par;     // w: how freely this corner moves
layout(location = 6) in vec4 a_light;
layout(location = 3) in vec2 a_uv1;
uniform mat4 u_model;
uniform vec3 u_push;       // direction and strength of the belly
uniform vec4 u_ripple;     // x wave number across, y along, z speed, w height
out vec3 v_pos;
out vec3 v_nor;
out vec3 v_uv;
out vec2 v_uv1;
out vec3 v_tint;
out vec3 v_light;

float swell(vec3 p, float w) {
  float gust = 0.72 + 0.20 * sin(u_time * 0.63) + 0.10 * sin(u_time * 1.71 + 1.3);
  float run = sin(p.x * u_ripple.x + p.y * u_ripple.y - u_time * u_ripple.z) + 0.5 * sin(p.x * u_ripple.x * 1.9 - p.y * u_ripple.y * 0.7 - u_time * u_ripple.z * 1.37 + 0.8);
  return w * (gust - 0.72 + run * u_ripple.w);
}

void main() {
  vec4 p = u_model * vec4(a_pos, 1.0);
  float w = a_par.w;
  float e = 0.12;
  float f0 = swell(p.xyz, w), fx = swell(p.xyz + vec3(e, 0.0, 0.0), w), fy = swell(p.xyz + vec3(0.0, e, 0.0), w);
  float k = length(u_push);
  v_nor = normalize(a_nor + sign(a_nor.z + 0.0001) * vec3((fx - f0) / e, (fy - f0) / e, 0.0) * k);
  p.xyz += u_push * f0;
  v_pos = p.xyz;
  v_uv = vec3(a_uv.x * 4.0, a_uv.y, a_tint.a);
  v_uv1 = a_uv1;
  v_tint = a_tint.rgb * 2.0;
  v_light = a_light.rgb;
  gl_Position = u_viewProj * p;
}
