#version 330

// Sfocatura del mondo dietro al riquadro: Sampler0 è una copia dello schermo
// (PanelBlur), SIGMA in pixel veri.
uniform sampler2D Sampler0;

in vec4 vertexColor;

out vec4 fragColor;

const int N = 8;

void main() {
    vec2 size = vec2(textureSize(Sampler0, 0));
    float stepPx = max(SIGMA * 2.2 / float(N), 0.5);
    vec3 sum = vec3(0.0);
    float total = 0.0;
    for (int x = -N; x <= N; x++) {
        for (int y = -N; y <= N; y++) {
            vec2 d = vec2(x, y) * stepPx;
            float w = exp(-dot(d, d) / (2.0 * SIGMA * SIGMA));
            sum += texture(Sampler0, clamp((gl_FragCoord.xy + d) / size, 0.0, 1.0)).rgb * w;
            total += w;
        }
    }
    fragColor = vec4(sum / total, 1.0);
}
