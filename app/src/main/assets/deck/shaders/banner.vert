// The ship's banner. It hangs from the name board, in front of the mast, and stirs more toward its tails.
layout(location = 0) in vec2 a_at;      // across 0..1, down 0..1
uniform mat4 u_model;
uniform vec4 u_hang;                    // from the board's hinge: middle x, top y, z
uniform vec2 u_span;                    // width and height in metres
uniform float u_stir;
out vec2 v_at;
out vec3 v_nor;
out vec3 v_pos;

float wave(vec2 at) { return u_stir * at.y * (0.016 * sin(at.y * 5.0 + at.x * 2.4 - u_time * 1.9) + 0.007 * sin(at.x * 7.0 - u_time * 2.7)); }

void main() {
  v_at = a_at;
  float z = wave(a_at);
  float across = (wave(a_at + vec2(0.05, 0.0)) - z) / (0.05 * u_span.x);
  float down = (wave(a_at + vec2(0.0, 0.05)) - z) / (0.05 * u_span.y);
  v_nor = normalize(mat3(u_model) * vec3(-across, down, 1.0));
  vec4 p = u_model * vec4(u_hang.x + (a_at.x - 0.5) * u_span.x, u_hang.y - a_at.y * u_span.y, u_hang.z + z, 1.0);
  v_pos = p.xyz;
  gl_Position = u_viewProj * p;
}
