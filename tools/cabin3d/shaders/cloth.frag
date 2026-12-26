// Cloth lets light through: the sun behind a sail makes it glow and shows the paint as a stain.
uniform mediump sampler2DArray u_sheet;
in vec3 v_pos;
in vec3 v_nor;
in vec3 v_uv;
in vec2 v_uv1;
in vec3 v_tint;
in vec3 v_light;
out vec4 o_color;

void main() {
  vec3 albedo = texture(u_sheet, v_uv).rgb * v_tint;
  vec3 baked = BAKED(v_uv1) * v_light; baked.gb *= baked.gb;
  vec3 v = normalize(u_eye - v_pos);
  vec3 n = normalize(v_nor);
  if (dot(n, v) < 0.0) n = -n;
  float front = max(dot(n, u_sunDir), 0.0), back = max(-dot(n, u_sunDir), 0.0);
  vec3 through = albedo * albedo * vec3(1.05, 0.90, 0.66) * smoothstep(0.0, 0.8, back) * 1.05;
  vec3 light = u_sun * (front * 0.95) + mix(u_ground, u_skyLight, n.y * 0.5 + 0.5) * (0.35 + 0.65 * baked.g) * 0.80 + u_lamp * baked.b * LAMP_MAX;
  vec3 color = albedo * light + through * u_sun;
#ifdef CABIN                    // velvet: heavier than sailcloth, and the room shades it
  color = albedo * (light * (0.25 + 0.75 * baked.g) + u_sun * 0.10) + through * u_sun * 0.10;
#endif
  float dist = length(u_eye - v_pos);
  color = mix(color, u_haze, 1.0 - exp(-dist * 0.0015));
  o_color = vec4(grade(color), 1.0);
}
