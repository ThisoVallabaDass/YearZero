uniform vec4 u_color;
in vec3 v_shaft;
out vec4 o_color;

void main() {
  float side = smoothstep(1.0, 0.45, abs(v_shaft.x)) * smoothstep(0.0, 0.12, v_shaft.y) * smoothstep(1.0, 0.85, v_shaft.y);
  float deep = smoothstep(0.0, 0.10, v_shaft.z) * (1.0 - v_shaft.z) * (1.0 - v_shaft.z);
  float dust = 0.80 + 0.20 * sin(v_shaft.x * 9.0 + v_shaft.z * 4.0 + u_time * 0.23) * sin(v_shaft.x * 5.0 - u_time * 0.17);
  o_color = vec4(u_color.rgb * (u_color.a * side * deep * dust), 0.0);
}