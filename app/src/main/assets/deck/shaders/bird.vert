// Gulls: one mesh drawn several times. The wing bends at the shoulder and again at the wrist.
layout(location = 0) in vec3 a_pos;
layout(location = 1) in vec3 a_nor;
layout(location = 4) in vec4 a_tint;
layout(location = 5) in vec4 a_par;     // w: place along the wing, 0 for the body
uniform float u_unit;
uniform vec4 u_place[8];   // where, and which way it flies
uniform vec4 u_beat[8];    // beat phase, strength, bank, size
out vec3 v_color;

void main() {
  vec4 at = u_place[gl_InstanceID], beat = u_beat[gl_InstanceID];
  vec3 p = a_pos * u_unit, n = a_nor;
  float s = a_par.w, side = p.x < 0.0 ? -1.0 : 1.0;
  float inner = min(s, 0.45), outer = max(s - 0.45, 0.0);
  float a1 = 0.14 + beat.y * 0.62 * sin(beat.x), a2 = a1 - 0.20 + beat.y * 0.60 * sin(beat.x - 0.95);
  if (s > 0.0) {
    float a = s < 0.45 ? a1 : a2;
    p.x = side * (inner * cos(a1) + outer * cos(a2));
    p.y += inner * sin(a1) + outer * sin(a2);
    n = vec3(n.x * cos(a) - side * n.y * sin(a), side * n.x * sin(a) + n.y * cos(a), n.z);
  }
  p.y -= beat.y * 0.07 * sin(beat.x);
  float cb = cos(beat.z), sb = sin(beat.z), ch = cos(at.w), sh = sin(at.w);
  p.xy = vec2(p.x * cb - p.y * sb, p.x * sb + p.y * cb); n.xy = vec2(n.x * cb - n.y * sb, n.x * sb + n.y * cb);
  p.xz = vec2(p.x * ch - p.z * sh, p.x * sh + p.z * ch); n.xz = vec2(n.x * ch - n.z * sh, n.x * sh + n.z * ch);
  vec3 w = at.xyz + p * beat.w;
  float sun = max(dot(n, u_sunDir), 0.0), thru = max(-dot(n, u_sunDir), 0.0) * step(0.001, s) * 0.45;
  vec3 light = u_sun * (sun + thru) * 0.62 + mix(u_ground, u_skyLight, n.y * 0.5 + 0.5) * 0.85;
  v_color = mix(a_tint.rgb * 2.0 * 0.86 * light, u_haze, 1.0 - exp(-length(w - u_eye) * 0.004));
  gl_Position = u_viewProj * vec4(w, 1.0);
}
