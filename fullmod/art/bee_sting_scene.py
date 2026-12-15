"""Bee R's tail socket, venom contact and seamless ward texture."""
from io import BytesIO
import math
from PIL import Image
from vfx_scene_primitives import Mesh, STAGES, layer


REFERENCE = 'docs/design-bundles/bee-sting/art-concepts-v8-updates/08-bee-r-ingame-vfx-reference.jpg'


def apply(value, skill):
    socket = Mesh('#443124').shard(0, 0, -.08, .087, .083, .26)
    socket.shard(0, 0, .045, .052, .052, .19, '#FFF0A7', 'energy')
    charge = Mesh('#FFDA64','energy')
    for n in range(3):
        a = n*math.tau/3
        charge.tube([(.07*math.cos(a),.07*math.sin(a),-.16),(.045*math.cos(a),.045*math.sin(a),-.04),
                     (0,0,.06)],.011, '#FBE195')
    contact = Mesh('#39CF62','glass')
    for i in (-1,1):
        contact.shard(i*.057,.09,0,.042,.074,.039,rotation=(23,0,-i*26))
        contact.line([(i*.055,.12,0),(i*.12,.20,-.045)],.009,'#94FFAC','energy')
    stages = {s: [] for s in STAGES}
    stages['windup'] = [layer('venom-drawn-to-tail-socket',charge,space='unit',motion='pulse')]
    stages['cast'] = [layer('gilded-tail-release-collet',socket,space='unit')]
    stages['impact'] = [layer('two-venom-contact-splinters',contact,space='unit',motion='shatter')]
    # Preserve the authored relative taper when a balance pass changes the actual cone.
    angle, reach = skill['area']['angle'], skill['area']['length']
    value.update(reference=REFERENCE, stages=stages, features=[
        'Five open tapered tail needles with a narrow obsidian spine, travelling warm-gold and emerald light, and a platinum impulse front',
        'Twelve colliding ballistic venom droplets and fading ground splashes; the ally pulse instead uses pollen and small green crosses',
        'One continuous honeycomb ground decal and individual ward plates belonging to confirmed shield recipients'],
        sting={'angles':[round(a * angle / 70, 4) for a in (-33,-17,0,17,33)],
               'lengths':[round(d * reach / 3.8, 4) for d in (2.4,3.1,3.8,3.1,2.4)],
               'wardRadius':next(e['allyRadius'] for e in skill['effects'] if e.get('type')=='shield'),
               'coneAngle':angle, 'reach':reach},
        visual={'castTicks':13,'impactTicks':7,'fieldTailTicks':0,'layered':True,'particles':{}})


def honeycomb_tile():
    """Two edge-sharing regular cells per periodic rectangle, antialiased in linear coverage."""
    size = 128
    im = Image.new('L',(size,size))
    h = math.sqrt(3); data = []
    for y in range(size):
        for x in range(size):
            u,v = 3*(x+.5)/size, h*(y+.5)/size
            inside = -1.
            for cx,cy in ((0.,0.),(1.5,h/2)):
                dx,dz = (u-cx+1.5)%3-1.5,(v-cy+h/2)%h-h/2
                inside = max(inside, h/2-max(abs(dz),abs(h/2*dx+.5*dz),abs(h/2*dx-.5*dz)))
            data.append(round(255*max(0, min(1, (.066-inside)/.038))))
    im.putdata(data)
    encoded=BytesIO(); im.save(encoded,'PNG')
    return encoded.getvalue()
