// Flat pictures that face the viewer: clouds, far islands, glows.
layout(location = 0) in vec2 a_corner;    // -1..1
uniform vec3 u_center;
uniform vec4 u_size;       // half width, half height, y shift, spin
uniform vec4 u_rect;       // atlas x, y, w, h
uniform vec3 u_side;       // the sprite's own right and up
uniform vec3 u_rise;
out vec2 v_uv;
out vec2 v_at;
out vec3 v_dir;

void main() {
  float c = cos(u_size.w), s = sin(u_size.w);
  vec2 k = vec2(a_corner.x * c - a_corner.y * s, a_corner.x * s + a_corner.y * c);
  vec3 p = u_center + u_side * (k.x * u_size.x) + u_rise * (k.y * u_size.y + u_size.z);
  v_uv = u_rect.xy + vec2(a_corner.x * 0.5 + 0.5, 0.5 - a_corner.y * 0.5) * u_rect.zw;
  v_at = a_corner;
  v_dir = p - u_eye;
  gl_Position = u_viewProj * vec4(p, 1.0);
}
