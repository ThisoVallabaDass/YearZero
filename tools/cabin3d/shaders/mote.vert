// Dust in the sunlight, sparks of warm light at night. The cloud of specks wraps round the viewer but stays put in the world.
layout(location = 0) in vec4 a_seed;
uniform vec3 u_box;
uniform vec3 u_middle;     // centre of the box
uniform vec3 u_drift;
uniform float u_pixels;    // pixels that one metre covers one metre away
uniform vec4 u_color;
out vec3 v_color;

void main() {
  vec3 wander = vec3(sin(u_time * 0.31 + a_seed.w * 40.0), sin(u_time * 0.23 + a_seed.w * 71.0), cos(u_time * 0.27 + a_seed.w * 53.0)) * 0.03;
  vec3 p = (fract(a_seed.xyz + (u_drift * u_time - u_middle) / u_box + wander) - 0.5) * u_box + u_middle;
  gl_Position = u_viewProj * vec4(p, 1.0);
  float d = max(gl_Position.w, 0.05);
  gl_PointSize = clamp(u_pixels * (0.0035 + 0.0045 * a_seed.w) / d, 1.5, 26.0);
  vec3 edge = abs(p - u_middle) / u_box * 2.0;
  float a = (1.0 - smoothstep(0.7, 1.0, max(edge.x, max(edge.y, edge.z)))) * smoothstep(0.35, 0.9, d) * (0.45 + 0.55 * sin(u_time * (0.5 + a_seed.w) + a_seed.w * 90.0));
  v_color = u_color.rgb * (u_color.a * max(a, 0.0));
}
