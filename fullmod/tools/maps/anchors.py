"""Gameplay sockets in the 225-column projection. Points are relative integer block centres."""


def reflect(point):
    return [-point[0],-point[1]]


def layout(key):
    bridge=key=='abyss'
    # The GLBs contain static props. Dynamic structures replace them at these sockets.
    if bridge:
        lanes=[1]
        tower=[[],[[-21,21],[-43,43]],[]]
        inhibitor=[[-53,53]]*3
        nexus=[-73,73]
        guards=[[-67,61],[-61,67]]
        fountain=[-86,86]
        shop=[-81,89]
    else:
        lanes=[0,1,2]
        tower=[[[-94,-44],[-94,14],[-91,48]],[[-23,18],[-39,44],[-62,62]],[[44,94],[-14,94],[-48,91]]]
        inhibitor=[[-91,58],[-68,68],[-58,91]]
        nexus=[-81,81]
        guards=[[-77,71],[-71,77]]
        fountain=[-101,101]
        shop=[-96,104]
    blue=dict(nexus=nexus,guards=guards,fountain=fountain,shop=shop,inhibitor=inhibitor,tower=tower)
    red=dict(nexus=reflect(nexus),guards=list(map(reflect,guards)),fountain=reflect(fountain),shop=reflect(shop),
             inhibitor=[reflect(p) if p else [] for p in inhibitor[::-1]],
             tower=[list(map(reflect,ts)) for ts in tower[::-1]])
    bend=[[-94,-63],[-90,-76],[-84,-84],[-76,-90],[-63,-94]]
    routes=[[],[],[]]
    for lane in lanes:
        def half(side):
            return [side['nexus'],side['inhibitor'][lane],*reversed(side['tower'][lane])]
        mid=([[0,0]] if lane==1 else bend if lane==0 else list(map(reflect,reversed(bend))))
        routes[lane]=half(blue)+mid+half(red)[::-1]
    camps=[]
    if not bridge:
        for side in (0,1):
            for k,point in [('blue',[-49,-1]),('gromp',[-75,-7]),('wolves',[-56,19]),
                            ('red',[-1,59]),('krugs',[-25,78]),('raptors',[-7,38])]:
                camps.append([k+'_'+str(side),k,side,*(reflect(point) if side else point)])
        camps.extend([['scuttle_north','scuttle',-1,-36,-27],['scuttle_south','scuttle',-1,36,27],
                      ['baron','baron',-1,-33,-42],['dragon','dragon',-1,33,42]])
    river=[] if bridge else [[-65,-64],[-51,-48],[-42,-33],[-36,-27],[-21,-18],[0,0],[21,18],[36,27],[42,33],[51,48],[65,64]]
    return dict(key=key,lanes=lanes,bases=[blue,red],routes=routes,camps=camps,river=river)
