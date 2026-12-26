// One triangle over the whole screen, at the far plane.
uniform mat4 u_unproject;   // clip space to world direction
out vec3 v_dir;

void main() {
  vec2 p = vec2(gl_VertexID == 1 ? 3.0 : -1.0, gl_VertexID == 2 ? 3.0 : -1.0);
  vec4 w = u_unproject * vec4(p, 1.0, 1.0);
  v_dir = w.xyz / w.w - u_eye;
  gl_Position = vec4(p, 1.0, 1.0);
}
