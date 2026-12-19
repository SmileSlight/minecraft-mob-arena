"""Offscreen costume-lighting regression. Requires moderngl and the local 1.21.11 Loom client."""
import argparse
from pathlib import Path
import re
from struct import pack
import zipfile

import moderngl


SHADER = Path(__file__).resolve().parents[1] / 'src/client/resources/assets/mobarena/shaders/core/hero_light.vsh'
DEFAULT = Path.home() / '.gradle/caches/fabric-loom/1.21.11/minecraft-client.jar'
WHITE = (255, 255, 255, 255)
IDENTITY = pack('16f', *(int(i % 5 == 0) for i in range(16)))


def program(gl, jar, custom):
    def source(text):
        def include(match):
            name = 'assets/minecraft/shaders/include/' + match[1]
            return jar.read(name).decode().replace('#version 330', '')
        text = re.sub(r'#moj_import <minecraft:([^>]+)>', include, text)
        return text.replace('#version 330', '#version 330\n#define PER_FACE_LIGHTING\n#define ALPHA_CUTOUT 0.1')

    vanilla = 'assets/minecraft/shaders/core/entity.'
    vertex = SHADER.read_text('utf-8') if custom else jar.read(vanilla + 'vsh').decode()
    return gl.program(vertex_shader=source(vertex), fragment_shader=source(jar.read(vanilla + 'fsh').decode()))


def fixture(gl, shader):
    frame = gl.simple_framebuffer((8, 8), components=4)
    frame.use()
    gl.enable(moderngl.DEPTH_TEST)
    buffers = {}
    for i, key in enumerate(('Projection', 'DynamicTransforms', 'Fog', 'Lighting')):
        shader[key].binding = i
        buffers[key] = gl.buffer(bytes(shader[key].size))
        buffers[key].bind_to_uniform_block(i)
    buffers['Projection'].write(IDENTITY)
    buffers['DynamicTransforms'].write(IDENTITY + pack('4f', 1, 1, 1, 1))
    buffers['Lighting'].write(pack('8f', .16, .8, -.58, 0, -.16, .8, .58, 0))
    maps = [gl.texture((1, 1), 4) for _ in range(3)]
    for i, tex in enumerate(maps):
        tex.use(i)
        shader['Sampler' + str(i)] = i
    vertices = gl.buffer(reserve=4 * 64)
    mesh = gl.vertex_array(shader, [(vertices, '3f 4f 2f 2i 2i 3f', 'Position', 'Color', 'UV0', 'UV1', 'UV2', 'Normal')])

    def render(normal=(0, 1, 0), *, reverse=False, ambient=WHITE, base=WHITE, overlay=WHITE,
               alpha=1., fog=False, depth=1.):
        frame.clear(0, 0, 0, 0, depth=depth)
        limits = (0, .25) if fog else (10, 20)
        buffers['Fog'].write(pack('8f', 0, 0, 1, 1, *limits, *limits))
        for tex, color in zip(maps, (base, overlay, ambient)):
            tex.write(bytes(color))
        vertices.write(b''.join(pack('3f4f2f4i3f', -x if reverse else x, y, 0, 1, 1, 1, alpha,
                                     .5, .5, 0, 0, 0, 0, *normal)
                                for x, y in ((-1, -1), (1, -1), (-1, 1), (1, 1))))
        mesh.render(moderngl.TRIANGLE_STRIP)
        return tuple(frame.read(viewport=(3, 3, 1, 1), components=4))

    # Ambient fill must not bypass depth, discard, translucency, hurt overlay or distance fog.
    assert render(depth=.2) == (0, 0, 0, 0)
    assert render(base=(255, 255, 255, 20)) == (0, 0, 0, 0)
    assert render(alpha=.5)[3] in (127, 128)
    assert render(overlay=(255, 0, 0, 0)) == (255, 0, 0, 255)
    assert render(fog=True) == (0, 0, 255, 255)
    assert render(base=(25, 63, 88, 255)) == (25, 63, 88, 255)
    # Single-sided leaves, thin wings and capes still need distinct back normals.
    assert render((0, -1, 0)) == render(reverse=True)
    assert render((0, -1, 0), reverse=True) == WHITE
    levels = []
    for intensity in (0, 90, 180, 255):
        row = [render(normal, ambient=(intensity,) * 3 + (255,))[0]
               for normal in ((0, -1, 0), (1, 0, 0), (0, 0, 1), (0, 1, 0))]
        levels.append(row)
    return levels


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--minecraft-jar', type=Path, default=DEFAULT)
    gl = moderngl.create_standalone_context()
    with zipfile.ZipFile(parser.parse_args().minecraft_jar) as jar:
        old = fixture(gl, program(gl, jar, False))
        new = fixture(gl, program(gl, jar, True))
    for vanilla, hero in zip(old, new):
        assert hero[0] < hero[1] < hero[2] < hero[3], hero
        assert hero[0] >= 135 and hero[3] - hero[0] >= 55, hero
        assert all(b >= a for a, b in zip(vanilla, hero)), (vanilla, hero)
    assert all(a[3] < b[3] for a, b in zip(new, new[1:]))
    print(f'Hero light OK. Back / sides / top, vanilla {old}, costume {new}')


if __name__ == '__main__':
    main()
