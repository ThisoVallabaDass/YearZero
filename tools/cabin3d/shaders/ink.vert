layout(location = 0) in vec3 a_pos;
layout(location = 1) in vec3 a_nor;
layout(location = 2) in vec2 a_uv;
layout(location = 3) in vec2 a_uv1;
layout(location = 4) in vec4 a_tint;
layout(location = 5) in vec4 a_par;     // metal, gloss, glow, sway
layout(location = 6) in vec4 a_light;   // sun, sky, lantern (square roots)
uniform mat4 u_model;
uniform mat3 u_turn;
uniform vec3 u_wind;
out vec3 v_pos;
out vec3 v_nor;
out vec3 v_uv;
out vec2 v_uv1;
out vec3 v_tint;
out vec3 v_par;
out vec3 v_light;
invariant gl_Position;

void main() {
  vec4 p = u_model * vec4(a_pos, 1.0);
  p.xyz += u_wind * (a_par.w * (sin(u_time * 1.9 + p.y * 0.7 + p.x * 1.3) + 0.4 * sin(u_time * 4.3 + p.z)));
  v_pos = p.xyz;
  v_nor = u_turn * a_nor;
  v_uv = vec3(a_uv.x * 4.0, a_uv.y, a_tint.a);
  v_uv1 = a_uv1;
  v_tint = a_tint.rgb * 2.0;
  v_par = a_par.xyz;
  v_light = a_light.rgb;
  gl_Position = u_viewProj * p;
}
