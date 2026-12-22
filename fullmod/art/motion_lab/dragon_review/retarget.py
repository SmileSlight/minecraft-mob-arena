"""Pose the review clips in the bind space of the installed client costume."""
from math import cos, sin, tau
from motions.flight import _SIDES, _pivot, _hold, _rise
from dragon_review import legs


def _point(bones, p, name, point):
    """Transform a local attachment into root space (Y down)."""
    while name != 'root':
        b = bones[name]
        v = list(p.get(name, (0, 0, 0))) + [0]*3
        rot = legs._rotation(*v[:3])
        point = [b['offset'][i] + v[i+3] + sum(a*q for a,q in zip(row, point)) for i,row in enumerate(rot)]
        name = b['parent']
    return point


def _anchors(bones,p,cid,u,ground,sample):
    muzzle = (0., .52, -7.50)
    mouth = _point(bones,p,'head',muzzle)
    def live(k):
        return p[k][6] > .0012
    if live('fx_flash_void'):
        p['fx_flash_void'][3:6] = mouth
    if live('fx_beam'):
        # Keep the root of the beam in the mouth even during the head sweep.
        v = p['fx_beam']
        v[3:6] = muzzle
        v[0] = 23.
        end = _point(bones,p,'fx_beam',(0,0,-1))
        ray = [x-y for x,y in zip(end,mouth)]
        length = min(86., max(20., (-.7-mouth[1])/max(.1,ray[1])))
        v[8] = length/42 * min(1.,v[6]/.82)
        if live('fx_acid_pool'):
            p['fx_acid_pool'][3:6] = [mouth[0]+length*ray[0],-.55,mouth[2]+length*ray[2]]
    if not ground and cid in ('attack','attack2','crit_plasma','q'):
        is_q = cid=='q'
        if live('fx_fireball'):
            # After launch the shot no longer inherits the recoil or banking.
            ft = max(0., (u-.4)/(.32 if is_q else .4))
            start = _point(bones,sample(.4),'head',muzzle) if ft else mouth
            dest = (0.,-1.6,-60.) if is_q else (0.,-16.,-70.)
            p['fx_fireball'][3:6] = [x+(y-x)*ft for x,y in zip(start,dest)]
        if live('fx_acid_pool'):
            p['fx_acid_pool'][5] = -60.
            p['fx_acid_pool'][6:9] = [v*_rise(u,.63,.72) + .001 for v in p['fx_acid_pool'][6:9]]
    if live('fx_wing_arc'):
        arc = p['fx_wing_arc']
        if ground and cid=='attack2':
            arc[3:6] = _point(bones,p,'tail_5',(0,0,7))
        elif ground:
            arc[3:6] = mouth
            if live('fx_burst'):
                p['fx_burst'][3:6] = mouth
        else:
            arc[3:6] = _point(bones,p,'wing_right',(-15,0,-4))
    for k in ('fx_crystal_l','fx_crystal_r'):
        if live(k) and ground:
            p[k][4] = min(-.15, p[k][4]-2.2)
            p[k][5] = -14.


def pose(p,bones,cid,u,ground,f,beat,breath,reach,open_jaw,rake,jump,bank,yaw,
         surge,side,stroke,fold,spring,flare,fall_d,walk_amp,walk_u,pitch,heave,sample):
    landing = 0.
    if ground:
        pitch *= .70
        heave *= .65
        p['root'] = [0,0,0,0,-10.*jump,-2.*jump]
    else:
        landing = max(fall_d, jump)
        pitch = (pitch - 4.2 - 24.*fall_d)*(1.-landing)+landing*(3.+2.6*fall_d)
        heave = (heave-11.-18.*fall_d)*(1.-landing)+landing*(1.65+3.5955*fall_d)
        bank *= 1.-landing
        yaw *= 1.-landing
        side *= 1.-landing
        surge *= 1.-landing
        reach += 26.*fall_d
        if cid in ('attack','attack2','crit_plasma','q','r','recall','passive_crystal','inspect','hurt','taunt'):
            # Keep flying through the one-shot action. Raise the wings during
            # anticipation and put the downstroke through the contact beat.
            beat = tau*u*(2 if cid in ('recall','r','inspect','taunt') else 1)
            stroke -= 12.*sin(beat+.72)
            heave += 1.3*sin(beat-.42)
            fold += 4.*sin(beat)
            spring = 7.*(sin(beat-.91)-sin(beat))
        # End the recall pirouette before blending to rest. A full-turn Euler
        # angle in the closing blend would replay the entire turn backwards.
        if cid == 'recall' and u > .78:
            yaw -= 360.
    # Fold at the elbows, flatten the chest, then let the neck and wings
    # settle a little later. Both variants reach an identical resting pose.
    settle = fall_d**2
    heave += 2.4*fall_d
    pitch += 9.*fall_d
    reach += 39.*settle
    rake += 18.*settle
    open_jaw = open_jaw*(1.-fall_d)+6.*fall_d
    p['body'] = _pivot(0,-16,-8,pitch,yaw,bank,side,heave,surge)
    inflate = .008*sin(f)+.022*breath
    p['ribcage'] = [0,0,0,0,0,0,1.+inflate,1.+inflate,1.]
    # The neck points up in neutral. Rotate from the shoulders first to
    # increase bite reach, then let the muzzle recover independently.
    sky = 0. if ground else 1.-landing
    p['neck_base'] = [.62*reach+1.8*sin(beat-.4)-5.*sky,.32*rake+2.6*sin(f),-.15*bank]
    p['neck_upper'] = [.31*reach-1.5*sin(beat-.9)+5.*sky,.31*rake+2.3*sin(f-.55),-.21*bank]
    p['head'] = [1.6+.11*reach-.42*pitch+1.45*sin(beat-1.3),.37*rake-1.8*sin(f-.85),-.32*bank]
    p['jaw'] = [min(31.,max(0.,1.65+1.38*sin(2.*f-.6)+.85*open_jaw)),0,0]
    for name,s in _SIDES:
        spread = min(1.,flare) if ground else .76*landing
        # Fold from the humerus on landing. Wrist and membrane share the
        # elbow pivot in this mesh, so the distal rotations stay small.
        sweep = 26.-21.*spread-1.8*sin(f)
        roll = 21.8-19.*spread+1.1*sin(f)+.29*(stroke if ground else 0.)
        elbow = 7.-6.*spread+1.0*sin(f-.45)
        wrist = 1.15*sin(f-.7)
        tip = .9*sin(f-.95)
        tilt = -3.4+1.*sin(f-.25)
        if not ground:
            phase = beat*2 if cid in ('ready','sprint_dive') else beat
            root = 5.+.86*stroke
            ext = 3.9*sin(phase-.48)+.16*spring
            sweep += sky*(.82*fold-sweep)
            roll += sky*(root-roll)
            elbow += sky*(ext-elbow)
            wrist += sky*(2.2*sin(phase-.84)-wrist)
            tip += sky*(1.25*sin(phase-1.12)-tip)
            tilt += sky*(2.*cos(phase)-tilt)
        sweep += (23.-sweep)*settle
        roll += (17.-roll)*settle
        elbow += (3.-elbow)*settle
        p['wing_'+name] = [tilt,-s*sweep,s*roll-.64*bank]
        # Let the elbow open against the shoulder as the wing folds.
        # The long inner barb must stay on its own side of the spine.
        counter = -.343+.653*_rise(sweep,8.,21.)
        p['wing_elbow_'+name] = [0,s*.63*counter*sweep,s*elbow]
        p['wing_wrist_'+name] = [0,s*.37*counter*sweep,s*wrist]
        p['wingtip_'+name] = [0,0,s*tip]
    legs.apply(p,bones,cid,u,ground,walk_amp,walk_u,jump,fall_d,beat,landing=landing)
    for i in range(6):
        lash = 0.
        if ground and cid=='attack2':
            lash = 16.*_hold(u,.22+i*.014,.38+i*.014,.42+i*.014,.72+i*.014)
        lateral = (3.0+.65*i+sky*1.5)*sin(f-.56*i)-.15*rake+lash
        p['tail_'+str(i)] = [(.95+sky*1.25)*sin(beat-.59*i)+.6,lateral,-.07*bank]
    _anchors(bones,p,cid,u,ground,sample)
    return p
