// Shared by every shader of the deck. Colours are linear until grade().
uniform mat4 u_viewProj;
uniform vec3 u_eye;
uniform vec3 u_right;      // camera axes, for sprites and painted reflections
uniform vec3 u_up;
uniform vec3 u_sunDir;     // where the baked daylight came from
uniform vec3 u_sun;        // direct light
uniform vec3 u_skyLight;   // ambient from above
uniform vec3 u_ground;     // ambient bounced from below
uniform vec3 u_lamp;       // lantern light, already flickering
uniform vec3 u_haze;       // sky at the horizon
uniform vec3 u_mid;
uniform vec3 u_zenith;
uniform vec3 u_discDir;    // the sun or moon you can see
uniform vec3 u_disc;
uniform float u_time;
uniform float u_exposure;
uniform vec2 u_screen;     // one over the picture's size

const float LAMP_MAX = 3.0;

vec3 skyColor(vec3 d) {
  float h = max(d.y, 0.0);
  vec3 c = mix(u_haze, u_mid, smoothstep(0.0, 0.20, h));
  c = mix(c, u_zenith, smoothstep(0.12, 0.72, h));
  float s = max(dot(d, u_discDir), 0.0);
  float s2 = s * s; float s8 = s2 * s2 * s2 * s2;
  return c + u_disc * (0.10 * s8 + 0.22 * pow(s8, 8.0));
}

// Soft shoulder that keeps colour in the highlights, then display gamma.
vec3 grade(vec3 c) {
  c *= u_exposure;
  float l = dot(c, vec3(0.2126, 0.7152, 0.0722));
  c = max(mix(vec3(l), c, 1.10), 0.0);
  c = c * (1.0 + c / 5.3) / (1.0 + c * 0.82);
  c = pow(clamp(c, 0.0, 1.0), vec3(0.4545));
#ifdef FRAGMENT                // the corners fall a little darker
  vec2 p = gl_FragCoord.xy * u_screen * 2.0 - 1.0;
  c *= 1.0 - 0.26 * smoothstep(0.55, 1.95, dot(p, p));
#endif
  return c;
}
