// Painted surfaces under baked light, with a soft toon step and warm shadow edges.
uniform mediump sampler2DArray u_sheet;   // 0 trim sheet, 1 pictures
uniform sampler2D u_matcap;               // left brass, right dark metal and glass
uniform float u_glow;                     // strength of flames and lit windows
uniform vec3 u_flame;                     // colour of the flames: a lantern turns red to warn
uniform vec3 u_mark;                      // glow added to whatever stands inside this box: the object pointed at
uniform vec3 u_markLo;
uniform vec3 u_markHi;
uniform float u_alpha;
in vec3 v_pos;
in vec3 v_nor;
in vec3 v_uv;
in vec2 v_uv1;
in vec3 v_tint;
in vec3 v_par;
in vec3 v_light;
out vec4 o_color;

void main() {
  vec3 albedo = texture(u_sheet, v_uv).rgb * v_tint;
  vec3 baked = BAKED(v_uv1) * v_light;
  baked.gb *= baked.gb;              // sky and lantern light are stored as square roots
  vec3 n = normalize(v_nor);
  vec3 toEye = u_eye - v_pos;
  float dist = length(toEye);
  vec3 v = toEye / dist;

  // split the baked sun into "is it lit" and "how square on", then sharpen both a little
  float ndl = max(dot(n, u_sunDir), 0.0);
  float seen = clamp(baked.r / max(ndl, 0.08), 0.0, 1.0);
  float lit = smoothstep(0.10, 0.86, seen);
  float slope = mix(ndl, smoothstep(0.02, 0.55, ndl), 0.62);
  float direct = lit * slope;
  vec3 edge = vec3(1.0, 0.42, 0.16) * (lit * (1.0 - lit) * 1.5 * ndl);

  vec3 ambient = mix(u_ground, u_skyLight, n.y * 0.5 + 0.5) * (baked.g * (0.55 + 0.45 * baked.g));
  vec3 lamp = u_lamp * (baked.b * LAMP_MAX);
  vec3 light = u_sun * (direct + edge) + ambient + lamp;

  float nv = clamp(dot(n, v), 0.0, 1.0);
  float rim = pow(1.0 - nv, 4.0);
  vec3 diffuse = albedo * light;

  // varnish and paint: a tight highlight plus a sheen of sky at grazing angles
  vec3 h = normalize(v + u_sunDir);
  float gloss = v_par.y;
  float spec = pow(max(dot(n, h), 0.0), 8.0 + 180.0 * gloss * gloss) * gloss;
  vec3 color = diffuse + u_sun * (spec * lit * 0.9) + u_skyLight * (rim * baked.g * (0.10 + 0.55 * gloss));

  // brass: a painted reflection, brightened by whatever light reaches it
  vec2 mc = vec2(dot(n, u_right), -dot(n, u_up)) * 0.485 + 0.5;
  vec3 brass = texture(u_matcap, vec2(mc.x * 0.5, mc.y)).rgb;
  float reach = dot(u_sun * (0.22 + 0.78 * lit * (0.35 + 0.65 * slope)) * 0.55 + u_skyLight * baked.g * 0.75 + lamp * 0.8, vec3(0.30, 0.45, 0.25));
  vec3 metal = brass * v_tint * (reach * 1.5) + u_sun * (spec * lit * 0.8) + brass * lamp * 0.35;
  color = mix(color, metal, v_par.x);

  color += albedo * u_flame * (v_par.z * u_glow);
  vec3 inside = step(u_markLo, v_pos) * step(v_pos, u_markHi);
  color += u_mark * (inside.x * inside.y * inside.z) * (0.10 + 0.90 * pow(1.0 - nv, 2.0)) * (0.35 + albedo);
  color = mix(color, u_haze, 1.0 - exp(-dist * 0.0015));
  o_color = vec4(grade(color), u_alpha);
}
