#version 330

uniform sampler2D InSampler;
uniform sampler2D DepthSampler;

layout(std140) uniform MotionBlurConfig {
    mat4 prevModelView;
    mat4 prevProjection;
    mat4 projInverse;
    mat4 mvInverse;
    vec4 cameraDelta;
    vec2 viewSize;
    float BlendFactor;
    int motionBlurSamples;
    int blurAlgorithm;
    int useDepth;
    int zZeroToOne;
    int flipTextureY;
};

in vec2 texCoord;
out vec4 fragColor;

vec3 reproject(vec3 screenPos) {
    // Backends with a top left texture origin report texCoord.y = 0 at the top of the screen
    float ndcY = (flipTextureY == 1) ? 1.0 - screenPos.y * 2.0 : screenPos.y * 2.0 - 1.0;
    vec2 ndcXY = vec2(screenPos.x * 2.0 - 1.0, ndcY);
    // OpenGL backends store clip space depth in -1..1, VulkanMod uses 0..1
    float ndcZ = (zZeroToOne == 1) ? screenPos.z : screenPos.z * 2.0 - 1.0;
    vec4 viewPos4 = projInverse * vec4(ndcXY, ndcZ, 1.0);
    vec3 viewPos = viewPos4.xyz / viewPos4.w;

    vec3 worldPos = (mvInverse * vec4(viewPos, 1.0)).xyz + cameraDelta.xyz;
    vec4 prevProj = prevProjection * (prevModelView * vec4(worldPos, 1.0));
    vec2 prevNdc = prevProj.xy / prevProj.w;
    float prevY = (flipTextureY == 1) ? 0.5 - prevNdc.y * 0.5 : prevNdc.y * 0.5 + 0.5;
    return vec3(prevNdc.x * 0.5 + 0.5, prevY, prevProj.z / prevProj.w * 0.5 + 0.5);
}

vec2 clampLength(vec2 velocity) {
    float lenSq = dot(velocity, velocity);
    return (lenSq > 0.16) ? velocity * (0.4 * inversesqrt(lenSq)) : velocity;
}

float noise(vec2 pos) {
    return fract(52.9829189 * fract(0.06711056 * pos.x + 0.00583715 * pos.y));
}

void main() {
    ivec2 viewSizeI = ivec2(viewSize);
    ivec2 maxTexel = viewSizeI - ivec2(1);
    ivec2 texel = clamp(ivec2(texCoord * viewSize), ivec2(0), maxTexel);

    float depth = texelFetch(DepthSampler, texel, 0).x;
    // Very close geometry is left untouched, this also keeps the first person hand unblurred
    if (depth < 0.56) {
        fragColor = texture(InSampler, texCoord);
        return;
    }

    // Dilate the depth lookup so antialiased silhouettes do not smear their background
    float dilatedDepth = depth;
    for (int x = -1; x <= 1; x++) {
        for (int y = -1; y <= 1; y++) {
            ivec2 sampleTexel = clamp(texel + ivec2(x, y), ivec2(0), maxTexel);
            float sampleDepth = texelFetch(DepthSampler, sampleTexel, 0).x;
            dilatedDepth = min(dilatedDepth, sampleDepth);
        }
    }

    vec2 velocity = texCoord - reproject(vec3(texCoord, useDepth == 1 ? dilatedDepth : 1.0)).xy;
    velocity = clampLength(velocity);

    float speed = length(velocity);
    int dynamicSamples = clamp(int(ceil(speed * float(motionBlurSamples))), 4, motionBlurSamples);

    vec2 baseStep = (BlendFactor * velocity) / float(dynamicSamples);
    vec3 colorSum = vec3(0.0);
    vec2 seed = texCoord * viewSize;
    // Centred blur spreads samples on both sides of the current frame
    float centerOffset = blurAlgorithm == 0 ? 0.0 : -(float(dynamicSamples) * 0.5);

    for (int i = 0; i < dynamicSamples; ++i) {
        float fi = float(i);
        float jitter = noise(seed + vec2(fi, fi * 1.4));
        vec2 pos = texCoord + (fi + centerOffset + jitter) * baseStep;
        vec3 sampleColor = texture(InSampler, pos).rgb;
        colorSum += sampleColor * sampleColor;
    }

    fragColor = vec4(sqrt(colorSum / float(dynamicSamples)), 1.0);
}
