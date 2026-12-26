uniform mediump sampler2D u_crest;
uniform vec2 u_span;
in vec2 v_at;
in vec3 v_nor;
in vec3 v_pos;
out vec4 o_color;

void main() {
  vec2 p = v_at * u_span;
  float tails = u_span.y - 0.075 * (1.0 - abs(v_at.x - 0.5) * 2.0);      // the lower edge is cut to two points
  if (p.y > tails) discard;
  float seam = min(min(p.x, u_span.x - p.x), min(p.y, (tails - p.y) * 0.8));
  vec3 cloth = vec3(0.016, 0.026, 0.046) * (0.88 + 0.16 * cos(v_at.x * 40.0));
  float size = u_span.x * 0.86;
  vec4 crest = texture(u_crest, clamp((p - vec2(u_span.x * 0.5, u_span.x * 0.54)) / size + 0.5, 0.0, 1.0));
  vec3 albedo = mix(cloth, crest.rgb, crest.a);
  albedo = mix(albedo, vec3(0.72, 0.41, 0.11), 1.0 - smoothstep(0.0015, 0.004, abs(seam - 0.011)));
  vec3 n = normalize(v_nor);
  float front = max(dot(n, u_sunDir), 0.0);
  vec3 light = u_sun * (0.22 + 0.55 * front) + mix(u_ground, u_skyLight, n.y * 0.5 + 0.5) * 0.75 + u_lamp * 0.55;
  o_color = vec4(grade(albedo * light), 1.0);
}
