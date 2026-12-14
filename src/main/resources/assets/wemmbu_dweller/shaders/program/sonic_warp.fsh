#version 150

// Wemmbu Dweller: the sonic scream of the Berserker. One cheap full-screen pass:
//   waves      the whole picture undulates horizontally and vertically
//   rings      pressure rings pushed out of his head with the loudness of the scream
//   glitch     horizontal bands jump sideways for a few frames
//   chroma     red / green / blue are pulled apart
//   haze       a rising heat shimmer around his head and body
// Everything is driven by four uniforms that the client fills every frame from the synced Berserker state.

uniform sampler2D DiffuseSampler;

// x: strength 0..~1.6 (already scaled by distance and the player's settings)   y: scream loudness 0..1   z: glitch 0..1   w: time in seconds
uniform vec4 Params;
// xy: his head on the screen (uv)   z: radius of the heat haze (fraction of the screen height)   w: haze strength 0..1
uniform vec4 Head;
// x: aspect ratio (width / height)   y: unused   z: chromatic split scale   w: unused
uniform vec4 Extra;

in vec2 texCoord;

out vec4 fragColor;

float hash21(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

void main() {
    float s = clamp(Params.x, 0.0, 1.8);
    float loud = clamp(Params.y, 0.0, 1.0);
    float gl = clamp(Params.z, 0.0, 1.0);
    float t = Params.w;
    float aspect = max(Extra.x, 0.1);

    vec2 uv = texCoord;
    vec2 off = vec2(0.0);

    // ---- waves
    float amp = 0.0045 * s * (0.55 + 0.45 * loud);
    off.x += amp * sin(uv.y * 34.0 + t * 11.0) + amp * 0.45 * sin(uv.y * 87.0 - t * 17.0);
    off.y += amp * 0.8 * sin(uv.x * 27.0 - t * 9.0 + uv.y * 6.0) + amp * 0.3 * sin(uv.x * 71.0 + t * 15.0);

    // ---- pressure rings out of his head (aspect corrected so they are round on the screen)
    vec2 hd = (uv - Head.xy) * vec2(aspect, 1.0);
    float r = length(hd);
    float ring = sin(r * 46.0 - t * 26.0) * exp(-r * 2.4);
    vec2 dir = r > 0.0001 ? hd / r : vec2(0.0);
    off += vec2(dir.x / aspect, dir.y) * ring * 0.010 * s * (0.25 + 0.75 * loud);

    // ---- glitch bands
    float band = floor(uv.y * 26.0);
    float slot = floor(t * 14.0);
    float hit = step(1.0 - 0.28 * gl, hash21(vec2(band, slot)));
    off.x += hit * (hash21(vec2(band + 7.0, slot)) - 0.5) * 0.09 * gl;

    // ---- heat haze: an upright ellipse around his head and body, shimmering upward
    vec2 hz = (uv - (Head.xy - vec2(0.0, Head.z * 0.9))) * vec2(aspect, 1.0);
    float hr = length(hz / vec2(max(Head.z * 0.9, 0.001), max(Head.z * 1.9, 0.001)));
    float hm = smoothstep(1.0, 0.0, hr) * Head.w;
    off.x += hm * 0.0065 * sin(uv.y * 130.0 - t * 9.0 + uv.x * 40.0);
    off.y += hm * 0.0035 * sin(uv.x * 96.0 + t * 12.0 - uv.y * 28.0);

    // ---- chromatic split: stronger toward the edges, a little vertical wobble
    float ca = (0.0018 + 0.0042 * s) * s * Extra.z;
    vec2 shift = vec2(ca, ca * 0.35 * sin(t * 2.3 + uv.y * 9.0)) + (uv - 0.5) * ca * 1.4;

    vec2 base = uv + off;
    float rc = texture(DiffuseSampler, clamp(base + shift, 0.0, 1.0)).r;
    float gc = texture(DiffuseSampler, clamp(base, 0.0, 1.0)).g;
    float bc = texture(DiffuseSampler, clamp(base - shift, 0.0, 1.0)).b;
    fragColor = vec4(rc, gc, bc, 1.0);
}
