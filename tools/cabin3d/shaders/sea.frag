// Stylised sea: painted bands from trough to crest, light through the crests, a web of foam, sun sparkle.
uniform sampler2D u_water;    // rg slope, b foam web, a sparkle
uniform vec3 u_deep;
uniform vec3 u_shallow;
uniform vec3 u_crest;
uniform vec3 u_foam;
uniform float u_run;
uniform float u_shade;        // how dark the ship's own shadow is
in vec3 v_pos;
in vec3 v_nor;
in float v_lift;
in float v_dist;
out vec4 o_color;

float beam(float z) {     // the hull's half width at the waterline, z aft
  return 2.25 * smoothstep(18.6, 8.5, -z);
}

void main() {
  vec2 q = v_pos.xz + vec2(0.0, -u_run);
  float near = exp(-v_dist * 0.016), wide = exp(-v_dist * 0.0036);
  vec4 a = texture(u_water, q * 0.052 + vec2(0.010, 0.022) * u_time);
  vec4 b = texture(u_water, q.yx * 0.0137 - vec2(0.006, -0.009) * u_time);
  vec2 slope = (a.rg - 0.5) * (0.42 * near + 0.17 * wide + 0.03) + (b.gr - 0.5) * (0.26 * wide + 0.09);
  vec3 n = normalize(v_nor + vec3(slope.x, 0.0, slope.y));
  vec3 v = normalize(u_eye - v_pos);

  float face = max(dot(n, v), 0.0);
  float fres = 0.02 + 0.60 * pow(1.0 - face, 4.0);
  fres *= mix(1.0, 0.62, smoothstep(30.0, 500.0, v_dist));
  vec3 r = reflect(-v, n); r.y = abs(r.y);

  float up = clamp(v_lift * 0.46 + 0.40 + slope.y * 1.1 + (b.b - 0.2) * 0.22, 0.0, 1.0);
  float band = mix(up, floor(up * 5.0 + 0.5) / 5.0, 0.34);
  vec3 body = mix(u_deep, u_shallow, smoothstep(0.14, 0.92, band));
  float through = pow(max(dot(-v, normalize(vec3(u_discDir.x, 0.10, u_discDir.z))), 0.0), 3.0);
  body += u_crest * smoothstep(0.52, 1.0, up) * (0.34 + 0.66 * through);
  body += u_crest * smoothstep(0.30, 0.95, a.b) * near * 0.16 * (0.3 + up);      // light webbed over the near water

#ifdef CABIN                    // seen from the stern windows: the wake runs away behind the ship
  float shade = 0.0;
#else
  // the ship's shadow lies to port and aft
  float over = (-v_pos.x - beam(v_pos.z - 3.0)) / 3.7 + slope.x * 0.5;
  float shade = smoothstep(1.12, 0.92, over) * step(v_pos.x, 0.0) * smoothstep(-17.5, -13.0, v_pos.z) * smoothstep(9.5, 6.0, v_pos.z);
#endif
  body *= 1.0 - u_shade * shade;

  vec3 color = mix(body, skyColor(normalize(r + vec3(0.0, 0.10, 0.0))), clamp(fres, 0.0, 0.75));

  // a glittering road under the sun or moon
  float s = max(dot(r, u_discDir), 0.0);
  float road = pow(s, 22.0) * (1.0 - shade);
  float glint = smoothstep(0.60, 0.88, texture(u_water, q * 0.11 + u_time * vec2(0.031, -0.017)).a * (0.50 + 0.75 * road));
  color += u_disc * (road * (0.05 + 0.20 * (1.0 - wide)) + glint * road * 2.4);

  // foam: on crests, along the hull and in the wake
#ifdef CABIN
  float aft = max(-v_pos.z - 6.0, 0.0), x = abs(v_pos.x), arm = 1.6 + aft * 0.20;
  float side = exp(-abs(x - arm) * (1.1 / (1.0 + aft * 0.05))) * exp(-aft * 0.022);
  float bow = 0.0;
  float wake = exp(-max(x - 1.6 - aft * 0.06, 0.0) * 0.8) * exp(-aft * 0.030) * 0.85;
#else
  float x = abs(v_pos.x), hull = x - beam(v_pos.z);
  float side = smoothstep(-19.0, -17.0, v_pos.z) * exp(-max(hull, 0.0) * 0.95) * smoothstep(14.0, 4.0, v_pos.z);
  float spread = max(v_pos.z + 17.0, 0.0);
  float bow = exp(-abs(hull - spread * 0.16) * 1.3) * exp(-spread * 0.055) * smoothstep(-18.6, -16.5, v_pos.z);
  float wake = exp(-max(x - 2.4, 0.0) * 0.7) * smoothstep(1.0, 6.0, v_pos.z) * exp(-max(v_pos.z - 6.0, 0.0) * 0.045);
#endif
  float cap = smoothstep(0.34, 0.92, v_lift + slope.x * 0.9 + (b.b - 0.18) * 0.40) * (0.30 + 0.70 * wide);
  float amount = max(max(side * 0.80, bow * 0.95), max(wake * 0.95, cap * 0.74));
  float foam = smoothstep(1.0 - amount, 1.16 - amount * 0.50, a.b * 0.80 + b.b * 0.28 + amount * 0.20);
  color = mix(color, u_foam * (1.0 - 0.45 * u_shade * shade), clamp(foam, 0.0, 1.0) * 0.94);

  float far = 1.0 - exp(-pow(v_dist * 0.00115, 1.5));
  color = mix(color, u_haze, far * 0.42);
  o_color = vec4(grade(color), 1.0);
}
