// Cloth lets light through: the sun behind a sail makes it glow and shows the paint as a stain.
uniform mediump sampler2DArray u_sheet;
#ifndef CABIN
uniform mediump sampler2D u_crest;

// Local coordinates of the sail, mast flag and swallowtails on the original 2048px cloth atlas.
// The mast stands before the middle of the sail, so the sail stays plain and the crest hangs on the banner.
vec3 colours(vec3 uv) {
  bool pennant = uv.z < .5;
  bool sail = !pennant && uv.x > .5;
  vec2 q = pennant ? (uv.xy - vec2(.1, .75146)) / vec2(.4, .12207)
    : sail ? (uv.xy * 2048. - vec2(1026.,706.)) / vec2(1020.,700.)
           : (uv.xy * 2048. - vec2(514.,770.)) / 508.;
  float seam = min(min(q.x,1.-q.x),min(q.y,1.-q.y));
  vec3 cloth = vec3(.013,.018,.031) * (.85 + .2*cos(50.27*q.x));
  if (pennant) {                           // a compass star
    vec2 s = sqrt(abs((q - vec2(.338,.5)) * vec2(2.65,1.08)) / .40);
    cloth = mix(cloth,vec3(.80,.47,.13),1.-smoothstep(.94,1.02,s.x+s.y));
  } else if (!sail) {
    vec4 crest = texture(u_crest,clamp((q - .5) * vec2(1.45,1.08) + .5,0.,1.));
    cloth = mix(cloth,crest.rgb,crest.a);
  }
  float trim = 1.-smoothstep(.002,.006,abs(seam-.019));
  return mix(cloth,vec3(.75,.415,.105),trim);
}
#endif
in vec3 v_pos;
in vec3 v_nor;
in vec3 v_uv;
in vec2 v_uv1;
in vec3 v_tint;
in vec3 v_light;
out vec4 o_color;

void main() {
#ifdef CABIN
  vec3 albedo = texture(u_sheet, v_uv).rgb * v_tint;
#else
  vec3 albedo = colours(v_uv);
#endif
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
