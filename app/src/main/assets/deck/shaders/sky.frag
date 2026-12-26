uniform float u_stars;      // 0 by day, 1 at night
uniform float u_discSize;   // cosine of the visible disc's radius
in vec3 v_dir;
out vec4 o_color;

float hash(vec2 p) { return fract(sin(dot(p, vec2(41.3, 289.1))) * 43758.5453); }

void main() {
  vec3 d = normalize(v_dir);
  vec3 c = skyColor(d);
  float s = dot(d, u_discDir);
  c += u_disc * smoothstep(u_discSize, u_discSize + (1.0 - u_discSize) * 0.22, s) * 6.0;
#ifdef CABIN                    // the windows show only the sky low over the sea
  float rise = smoothstep(0.0, 0.03, d.y);
#else
  float rise = smoothstep(0.02, 0.25, d.y);
#endif
  if (u_stars > 0.01 && d.y > 0.0) {
    vec2 g = vec2(atan(d.x, -d.z) * 46.0, d.y * 58.0);
    vec2 cell = floor(g), f = fract(g) - 0.5;
    float h = hash(cell);
    vec2 o = vec2(hash(cell + 7.1), hash(cell + 3.7)) - 0.5;
    float r = length(f - o * 0.7);
    float twinkle = 0.65 + 0.35 * sin(u_time * (1.0 + 3.0 * h) + h * 40.0);
    c += vec3(0.80, 0.90, 1.0) * (step(0.74, h) * smoothstep(0.13 * h, 0.0, r) * twinkle * u_stars * rise * 1.6);
  }
  o_color = vec4(grade(c), 1.0);
}
