#version 330

#moj_import <minecraft:projection.glsl>
#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:light.glsl>
#moj_import <minecraft:fog.glsl>

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV1;
in ivec2 UV2;
in vec3 Normal;
uniform sampler2D Sampler1;
uniform sampler2D Sampler2;

out vec4 vertexPerFaceColorFront;
out vec4 vertexPerFaceColorBack;
out vec4 lightMapColor;
out vec4 overlayColor;
out vec2 texCoord0;
out float sphericalVertexDistance;
out float cylindricalVertexDistance;

// Painted costumes already include creases and ambient occlusion. A soft directional key
// preserves their planes when turning, without a second heavy shadow on the unlit side.
vec4 costumeFace(vec2 incidence) {
    float key = dot(max(incidence, vec2(0.0)), vec2(0.36, 0.30));
    return vec4(Color.rgb * min(1.0, 0.70 + key), Color.a);
}

void main() {
    vec2 lights = minecraft_compute_light(Light0_Direction, Light1_Direction, Normal);
    vertexPerFaceColorFront = costumeFace(lights);
    vertexPerFaceColorBack = costumeFace(-lights);
    // Keep local light colour and contrast, but soften changes at the edge of a tree or parapet.
    vec4 ambient = texelFetch(Sampler2, UV2 / 16, 0);
    lightMapColor = vec4(mix(vec3(1.0), ambient.rgb, 0.22), ambient.a);
    overlayColor = texelFetch(Sampler1, UV1, 0);
    texCoord0 = UV0;
    sphericalVertexDistance = fog_spherical_distance(Position);
    cylindricalVertexDistance = fog_cylindrical_distance(Position);
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
}
