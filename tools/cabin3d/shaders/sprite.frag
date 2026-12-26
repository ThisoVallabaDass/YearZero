uniform sampler2D u_picture;
uniform int u_kind;        // 0 cloud, 1 island, 2 glow, 3 screen shade
uniform vec4 u_color;
uniform vec3 u_cloudLit;
uniform vec3 u_cloudShade;
in vec2 v_uv;
in vec2 v_at;
in vec3 v_dir;
out vec4 o_color;

void main() {
  if (u_kind == 2) {       // additive glow, already display-referred
    float r = length(v_at);
    float g = pow(max(1.0 - r, 0.0), 2.4) * 0.75 + pow(max(1.0 - r * 2.6, 0.0), 2.0) * 0.6;
    o_color = vec4(u_color.rgb * (g * u_color.a), 0.0);
    return;
  }
  vec4 t = texture(u_picture, v_uv);
  vec3 d = normalize(v_dir);
  if (u_kind == 0) {       // r sun, g sky, b edge
    float near = pow(max(dot(d, u_discDir), 0.0), 10.0);
    vec3 c = u_cloudShade * (0.25 + 0.95 * t.g) + u_cloudLit * (t.r * 1.05) + u_disc * (t.b * near * 0.9);
    c = mix(c, skyColor(vec3(d.x, max(d.y, 0.03), d.z)), clamp(u_color.r + 0.55 * smoothstep(0.16, 0.0, d.y), 0.0, 1.0));
    o_color = vec4(grade(c), t.a * u_color.a);
  } else {
    vec3 c = t.rgb * t.rgb * (u_sun * 0.42 + u_skyLight * 0.55);
    c = mix(c, u_haze, u_color.r);
    o_color = vec4(grade(c), t.a * u_color.a);
  }
}
