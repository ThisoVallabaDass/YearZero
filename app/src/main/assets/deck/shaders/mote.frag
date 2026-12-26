in vec3 v_color;
out vec4 o_color;
void main() {
  float r = length(gl_PointCoord - 0.5) * 2.0;
  o_color = vec4(v_color * smoothstep(1.0, 0.1, r), 0.0);     // added to the picture
}
