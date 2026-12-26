// Light falling through the windows: thin sheets that follow the sun into the room.
layout(location = 0) in vec4 a_pos;      // a point of the window opening, w: 0 at the glass .. 1 deep in the room
layout(location = 1) in vec2 a_edge;     // across the window -1..1, up it 0..1
uniform float u_reach;
out vec3 v_shaft;

void main() {
  vec3 p = a_pos.xyz - u_sunDir * (a_pos.w * u_reach);
  v_shaft = vec3(a_edge, a_pos.w);
  gl_Position = u_viewProj * vec4(p, 1.0);
}