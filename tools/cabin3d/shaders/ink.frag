// The app's own writing on the name board, the journal and the chart, lit like the surface it is written on.
uniform sampler2D u_ink;      // letters, premultiplied
uniform vec4 u_rect;          // the written picture's place on the sheet: x, y, width, height
uniform float u_bright;       // how much of the letters' colour shines by itself
in vec3 v_pos;
in vec3 v_nor;
in vec3 v_uv;
in vec2 v_uv1;
in vec3 v_tint;
in vec3 v_par;
in vec3 v_light;
out vec4 o_color;

void main() {
  vec2 at = (v_uv.xy - u_rect.xy) / u_rect.zw;
  if (v_uv.z < 0.5 || at.x < 0.0 || at.y < 0.0 || at.x > 1.0 || at.y > 1.0) discard;
  vec4 ink = texture(u_ink, at);
  if (ink.a < 0.004) discard;
  vec3 c = ink.rgb / ink.a;
  c *= c * (0.30 + 0.70 * c);          // close to the sRGB curve
  vec3 baked = BAKED(v_uv1) * v_light;
  baked.gb *= baked.gb;
  vec3 n = normalize(v_nor);
  float ndl = max(dot(n, u_sunDir), 0.0);
  vec3 light = u_sun * (smoothstep(0.10, 0.86, clamp(baked.r / max(ndl, 0.08), 0.0, 1.0)) * ndl)
             + mix(u_ground, u_skyLight, n.y * 0.5 + 0.5) * baked.g + u_lamp * (baked.b * LAMP_MAX);
  o_color = vec4(grade(c * mix(light, vec3(1.35 / u_exposure), u_bright)) * ink.a, ink.a);
}
