// A fan of rings round the ship; four rolling waves move it. x: angle, y: 0 near .. 1 horizon.
layout(location = 0) in vec2 a_ring;
uniform float u_seaY;
uniform float u_run;       // metres sailed
out vec3 v_pos;
out vec3 v_nor;
out float v_lift;
out float v_dist;

vec3 g_slope;
vec3 wave(vec2 p, vec2 dir, float len, float amp, float speed, float sharp) {
  float k = 6.28318 / len;
  float f = k * dot(dir, p) - speed * k * u_time;
  float s = sin(f), c = cos(f);
  g_slope += vec3(dir.x * k * amp * c, sharp * k * amp * s, dir.y * k * amp * c);
  return vec3(-dir.x * sharp * amp * c, amp * s, -dir.y * sharp * amp * c);
}

void main() {
  float a = a_ring.x;
  float r = 3.0 * pow(1000.0, a_ring.y) * step(0.001, a_ring.y);      // every ring a little wider than the last
  vec2 p = vec2(sin(a), -cos(a)) * r;
  p.y -= 3.0;
  vec2 q = p + vec2(0.0, -u_run);
  float calm = 1.0 / (1.0 + (r / 150.0) * (r / 150.0));
  g_slope = vec3(0.0);
  vec3 d = wave(q, vec2(0.32, 0.947), 27.0, 0.50, 5.0, 0.95);
  d += wave(q, vec2(-0.58, 0.814), 15.5, 0.30, 4.0, 1.0);
  d += wave(q, vec2(0.85, 0.526), 8.7, 0.17, 3.2, 1.05);
  d += wave(q, vec2(-0.22, 0.975), 5.1, 0.085, 2.6, 1.0);
  d *= calm; g_slope *= calm;
  v_pos = vec3(p.x + d.x, u_seaY + d.y, p.y + d.z);
  v_nor = normalize(vec3(-g_slope.x, 1.0 - g_slope.y * 0.7, -g_slope.z));
  v_lift = d.y;
  v_dist = r;
  gl_Position = u_viewProj * vec4(v_pos, 1.0);
}
