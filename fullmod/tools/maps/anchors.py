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
        tower=[[[-93,-44],[-85,6],[-90,44]],[[-20,12],[-33,37],[-53,53]],[[46,94],[-2,85],[-43,90]]]
        inhibitor=[[-90,57],[-60,60],[-57,90]]
        nexus=[-85,85]
        guards=[[-83,75],[-75,83]]
        fountain=[-101,100]
        shop=[-96,104]
    blue=dict(nexus=nexus,guards=guards,fountain=fountain,shop=shop,inhibitor=inhibitor,tower=tower)
    red=dict(nexus=reflect(nexus),guards=list(map(reflect,guards)),fountain=reflect(fountain),shop=reflect(shop),
             inhibitor=[reflect(p) if p else [] for p in inhibitor[::-1]],
             tower=[list(map(reflect,ts)) for ts in tower[::-1]])
    if not bridge:
        red['tower']=[[[-42,-94],[2,-85],[44,-90]],[[20,-13],[33,-38],[53,-53]],[[93,45],[85,-7],[90,-44]]]
    bend=[[-91,-64],[-88,-77],[-82,-84],[-71,-88],[-58,-91]]
    routes=[[],[],[]]
    for lane in lanes:
        def half(side):
            return [side['nexus'],side['inhibitor'][lane],*reversed(side['tower'][lane])]
        mid=([[0,0]] if lane==1 else bend if lane==0 else list(map(reflect,reversed(bend))))
        routes[lane]=half(blue)+mid+half(red)[::-1]
    camps=[]
    if not bridge:
        # Measured separately on the Anvil build. Off-centre red and blue clearings
        # are intentional: mirroring one side moves some spawns into the banks.
        for side,sites in enumerate([[(99,2),(110,-23),(72,5),(27,77),(2,89),(51,63)],
                                     [(74,135),(63,162),(102,132),(147,63),(172,50),(124,74)]]):
            for k,cell in zip(('blue','gromp','wolves','red','krugs','raptors'),sites):
                camps.append([k+'_'+str(side),k,side,*project(*cell)])
        camps.extend([['scuttle_north','scuttle',-1,*project(128,17)],['scuttle_south','scuttle',-1,*project(43,122)],
                      ['baron','baron',-1,*project(145,26)],['dragon','dragon',-1,*project(29,112)]])
    river=[] if bridge else [[-65,-63],[-50,-41],[-42,-33],[-34,-25],[-21,-17],[0,0],
                            [21,17],[34,27],[42,35],[50,43],[65,63]]
    return dict(key=key,lanes=lanes,bases=[blue,red],routes=routes,camps=camps,river=river)


def project(old_x,old_z):
    return [round((old_z-69)*.8),round((87-old_x)*.8)]
