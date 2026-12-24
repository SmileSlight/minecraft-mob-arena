    private static int testKey=-1;
    private static String testCase;
    private static long shotStart;
    private static int shotIndex;
    private static long[] captureMs={185,335,470,635,825,1075,1325};
    private record QaSound(net.minecraft.client.resources.sounds.SoundInstance sound, float range) {}
    private static final java.util.List<QaSound> qaSounds = new java.util.ArrayList<>();
    private static final net.minecraft.client.sounds.SoundEventListener qaHeroListener = (sound, event, range) -> {
        var id = sound.getIdentifier();
        if (id.getNamespace().equals("mobarena") && id.getPath().startsWith(SkeletonClient.hero() + "."))
            qaSounds.add(new QaSound(sound, range));
    };
    private static boolean qaHeroAudio;
    private static final net.minecraft.client.sounds.SoundEventListener qaListener = (sound, event, range) -> {
        switch (sound.getIdentifier().toString()) {
            case "mobarena:skeleton.basic.release", "mobarena:skeleton.q.release" -> qaSounds.add(new QaSound(sound, range));
        }
    };
    private static void qaCheckPlayback(Minecraft mc) {
        // onPlaySound precedes allocation of the OpenAL channel. Check it on the next client tick.
        var manager = mc.getSoundManager();
        var feet = mc.player.position();
        var listener = manager.getListenerTransform().position();
        double camera = mc.gameRenderer.getMainCamera().position().distanceTo(feet);
        double ear = listener.distanceTo(feet);
        float master = mc.options.getSoundSourceVolume(net.minecraft.sounds.SoundSource.MASTER);
        float players = mc.options.getSoundSourceVolume(net.minecraft.sounds.SoundSource.PLAYERS);
        for (var sample : qaSounds) {
            var s = sample.sound();
            var origin = new net.minecraft.world.phys.Vec3(s.getX(), s.getY(), s.getZ());
            boolean active = manager.isActive(s);
            if (qaHeroAudio) {
                boolean audible = MobaCamera.active() && ear < 3 && master > 0 && players > 0 && active
                        && listener.distanceTo(origin) < sample.range() && !s.isRelative()
                        && s.getSource() == net.minecraft.sounds.SoundSource.PLAYERS && s.getVolume() > 0;
                System.out.println("QA_HERO_AUDIO id=" + s.getIdentifier() + " playing=" + playing()
                        + " audible=" + audible + " clip=" + s.getSound().getLocation() + " active=" + active
                        + " category=" + s.getSource() + " master=" + master + " players=" + players
                        + " gain=" + s.getVolume() + " camera=" + camera + " listener=" + ear
                        + " emitter=" + origin.distanceTo(feet) + " range=" + sample.range());
                continue;
            }
            String label = s.getIdentifier().getPath().equals("skeleton.basic.release") ? "BASIC" : "SKILL";
            boolean audible = MobaCamera.active() && Math.abs(MobaCamera.distance() - 24) < .01
                    && Math.abs(camera - 24) < 3 && ear < 3 && origin.distanceTo(feet) < .5
                    && listener.distanceTo(origin) < sample.range() && !s.isRelative() && active
                    && s.getSource() == net.minecraft.sounds.SoundSource.PLAYERS && s.getVolume() > 0
                    && Math.abs(master - .30) < .001 && players > 0;
            System.out.println("QA_SEASON_" + (audible ? "" : "FAIL ") + "PLAY_" + label + " id=" + s.getIdentifier()
                    + " clip=" + s.getSound().getLocation() + " active=" + active + " category=" + s.getSource()
                    + " master=" + master + " players=" + players + " gain=" + s.getVolume()
                    + " camera=" + camera + " listener=" + ear + " emitter=" + origin.distanceTo(feet)
                    + " range=" + sample.range());
        }
        qaSounds.clear();
    }
    private static void snap(Minecraft mc,String name) {
        net.minecraft.client.Screenshot.grab(mc.gameDirectory,name+".png",mc.getMainRenderTarget(),1,m -> {});
    }
    private static void aimTick(Minecraft mc) {
        if(mc.player==null||mc.level==null)return;
        try {
            mc.setWindowActive(true);
            if (!qaSounds.isEmpty()) qaCheckPlayback(mc);

            if(shotStart!=0&&shotIndex<captureMs.length&&(System.nanoTime()-shotStart)/1_000_000>=captureMs[shotIndex]) {
                System.out.println("AIM_FRAME "+testCase+" index="+(shotIndex+1)+" stamp="+((System.nanoTime()-shotStart)/1_000_000)+" client="+mc.player.position());
                snap(mc,testCase+"_"+(++shotIndex));
            }
            var path=java.nio.file.Path.of("probe.txt");
            if(!java.nio.file.Files.exists(path))return;
            String cmd=java.nio.file.Files.readString(path).trim();
            java.nio.file.Files.deleteIfExists(path);
            String[] parts=cmd.split(" ",2);
            System.out.println("AIM_OP "+cmd+" here="+mc.player.position()+" hero="+SkeletonClient.hero()+" active="+MobaCamera.active()+" league="+CombatPreferences.leagueControls());
            switch(parts[0]){
                case "qa_listen" -> mc.getSoundManager().addListener(qaListener);
                case "qa_unlisten" -> mc.getSoundManager().removeListener(qaListener);
                case "qa_hero_listen" -> {
                    if (!qaHeroAudio) mc.getSoundManager().addListener(qaHeroListener);
                    qaHeroAudio = true;
                }
                case "qa_hero_unlisten" -> {
                    mc.getSoundManager().removeListener(qaHeroListener);
                    qaHeroAudio = false;
                }
                case "qa_runes" -> send("rune_lock", state().getAsJsonObject("runes").get("code").getAsString());
                case "qa_draft" -> {
                    if (!(mc.screen instanceof MatchScreen draft) || !phase().equals("runes")) {
                        System.out.println("QA_SEASON_FAIL rune screen not open");
                        break;
                    }
                    String[] pos = parts[1].split(" ");
                    var scale = MatchScreen.class.getDeclaredField("scale");
                    var left = MatchScreen.class.getDeclaredField("left");
                    var top = MatchScreen.class.getDeclaredField("top");
                    scale.setAccessible(true);
                    left.setAccessible(true);
                    top.setAccessible(true);
                    double x = left.getInt(draft) + scale.getFloat(draft) * Integer.parseInt(pos[0]);
                    double y = top.getInt(draft) + scale.getFloat(draft) * Integer.parseInt(pos[1]);
                    var button = new net.minecraft.client.input.MouseButtonInfo(0, 0);
                    var click = new net.minecraft.client.input.MouseButtonEvent(x, y, button);
                    if (!draft.mouseClicked(click, false)) System.out.println("QA_SEASON_FAIL missed " + cmd);
                }
                case "qa_gear_drag" -> {
                    if (!(mc.screen instanceof MatchShopScreen shop)) {
                        System.out.println("QA_SEASON_FAIL shop not open during drag");
                        break;
                    }
                    String[] slots = parts[1].split(" ");
                    float scale = MatchShopScreen.Layout.scale(shop.width, shop.height, mc.getWindow().getGuiScale());
                    int left = Math.round((shop.width - 570 * scale) / 2);
                    int top = Math.round((shop.height - 330 * scale) / 2);
                    double y = top + 303 * scale;
                    double x = left + (28 + Integer.parseInt(slots[0]) * 38) * scale;
                    double end = left + (28 + Integer.parseInt(slots[1]) * 38) * scale;
                    var button = new net.minecraft.client.input.MouseButtonInfo(0, 0);
                    var press = new net.minecraft.client.input.MouseButtonEvent(x, y, button);
                    var drop = new net.minecraft.client.input.MouseButtonEvent(end, y, button);
                    if (!shop.mouseClicked(press, false) || !shop.mouseDragged(drop, end - x, 0)
                            || !shop.mouseReleased(drop)) System.out.println("QA_SEASON_FAIL rejected " + cmd);
                }
                case "qa_shop" -> {
                    MatchHud.openShop();
                    if (mc.screen instanceof MatchShopScreen) System.out.println("QA_SEASON_CLIENT_SHOP open");
                    else System.out.println("QA_SEASON_FAIL shop screen unavailable");
                }
                case "qa_audio" -> {
                    var master = mc.options.getSoundSourceVolume(net.minecraft.sounds.SoundSource.MASTER);
                    var players = mc.options.getSoundSourceVolume(net.minecraft.sounds.SoundSource.PLAYERS);
                    if (!(master > 0 && players > 0))
                        throw new IllegalStateException("QA master and player sound must be enabled");
                    var manager=mc.getSoundManager();
                    var assets=mc.getResourceManager();
                    int clips=0,aliases=0;
                    try(var reader=assets.openAsReader(net.minecraft.resources.Identifier.fromNamespaceAndPath("mobarena","sounds.json"))){
                        var events=com.google.gson.JsonParser.parseReader(reader).getAsJsonObject();
                        for(var entry:events.entrySet()){
                            var id=net.minecraft.resources.Identifier.fromNamespaceAndPath("mobarena",entry.getKey());
                            var sound=manager.getSoundEvent(id);
                            var variants=entry.getValue().getAsJsonObject().getAsJsonArray("sounds");
                            if(sound==null||sound.getWeight()<variants.size())
                                throw new IllegalStateException("Missing runtime event "+id);
                            for(var variant:variants){
                                if(variant.isJsonObject() && "event".equals(variant.getAsJsonObject().get("type").getAsString())){
                                    aliases++;
                                    continue;
                                }
                                var clip=net.minecraft.resources.Identifier.parse(variant.getAsString());
                                if(assets.getResource(clip.withPath("sounds/"+clip.getPath()+".ogg")).isEmpty())
                                    throw new IllegalStateException("Missing clip "+clip);
                                clips++;
                            }
                        }
                        System.out.println("QA_SEASON_CLIENT_AUDIO events="+(events.size()-aliases)+" clips="+clips+" aliases="+aliases+" audioEnabled=true master="+master+" players="+players);
                    }
                }
                case "drag" -> SkeletonClient.beginSkillDrag(Integer.parseInt(parts[1]));
                case "enddrag" -> SkeletonClient.releaseSkillDrag();
                case "size" -> CombatPanelSize.save(Integer.parseInt(parts[1]));
                case "probe" -> System.out.println("QA_HUD tag="+parts[1]+" visible="+CombatPanels.visible()
                    +" details="+CombatPreferences.details()+" zoom="+CombatPanelSize.percent()
                    +" preview="+SkeletonClient.previewSlot());
                case "shot" -> snap(mc,parts[1]);
                case "esc" -> mc.setScreen(null);
                case "inventory" -> {
                    String hero=SkeletonClient.hero();
                    StringBuilder line=new StringBuilder("QA_INV hero="+hero+" count="+ClientRoster.visibleHeroes().size()+" visible="+ClientRoster.visibleHeroes().contains(hero)+" yaw="+MobaCamera.yaw()+" slots=");
                    for(int i=0;i<6;i++){
                        var stack=mc.player.getInventory().getItem(i);
                        var model=stack.get(net.minecraft.core.component.DataComponents.ITEM_MODEL);
                        line.append(i).append(":").append(model).append(",");
                    }
                    System.out.println(line);
                }
                case "finish" -> mc.stop();
                case "camera" -> {
                    if(!MobaCamera.active())MobaCamera.toggle(mc);
                    for(String f : new String[]{"zoomDistance","zoomTarget"}){
                        var field=MobaCamera.class.getDeclaredField(f);field.setAccessible(true);
                        field.setFloat(null,Float.parseFloat(parts[1]));
                    }
                    CameraSettings.pitch=56;
                }
                case "aim", "move" -> {
                    String[] args=parts[1].split(",");
                    boolean move=parts[0].equals("move");
                    if(!move)testCase=args[0];
                    double distance=Double.parseDouble(args[move?0:2]);
                    var w=mc.getWindow();
                    var mouse=mc.mouseHandler;
                    var cam=mc.gameRenderer.getMainCamera();
                    var ww=w.getClass().getDeclaredField("width");var hh=w.getClass().getDeclaredField("height");
                    ww.setAccessible(true);hh.setAccessible(true);
                    ww.setInt(w,1280);hh.setInt(w,720);
                    var point=mc.player.position().add(0,0,-distance);
                    var rel=point.subtract(cam.position());
                    float fov=((dev.mobarena.fullmod.client.mixin.CameraFovAccess)mc.gameRenderer).mobarena$fov(cam,cam.getPartialTickTime(),true);
                    var q=new org.joml.Vector3f((float)rel.x,(float)rel.y,(float)rel.z);
                    q.rotate(new org.joml.Quaternionf(cam.rotation()).conjugate());mc.gameRenderer.getProjectionMatrix(fov).transformProject(q);
                    double x=(1+q.x)*640, y=(1-q.y)*360;
                    if(x<2||y<8||x>=1275||y>=710)throw new IllegalStateException("Offscreen "+point+" "+x+" "+y);
                    var xx=mouse.getClass().getDeclaredField("xpos");var yy=mouse.getClass().getDeclaredField("ypos");
                    xx.setAccessible(true);yy.setAccessible(true);xx.setDouble(mouse,x);yy.setDouble(mouse,y);
                    SkeletonClient.pointerMoved();
                    var cursor=MobaCamera.cursorTarget();
                    if(move) {
                        System.out.println("AIM_DRAG "+testCase+" cursor="+cursor+" origin="+SkeletonClient.previewOrigin());
                        return;
                    }
                    int slot=Integer.parseInt(args[1]);
                    testKey=48+slot-(CombatPreferences.leagueControls()?1:0);
                    boolean ok=SkeletonClient.key(w.handle(),1,new net.minecraft.client.input.KeyEvent(testKey,0,0));
                    System.out.println("AIM_PRESS "+testCase+" key="+(char)testKey+" slot="+slot+" desired="+point+" camera="+cam.position()+" mouse="+x+","+y+" cursor="+cursor+" panel="+CombatPanels.pointerOverPanel()+" handled="+ok+" preview="+SkeletonClient.previewSlot());
                }
                case "repeat" -> {
                    var evt=new net.minecraft.client.input.KeyEvent(testKey,0,0);
                    boolean down=SkeletonClient.key(mc.getWindow().handle(),1,evt);
                    boolean up=SkeletonClient.key(mc.getWindow().handle(),0,evt);
                    System.out.println("QA_REPEAT case="+testCase+" down="+down+" up="+up);
                }
                case "up" -> {
                    var cursor=MobaCamera.cursorTarget();
                    System.out.println("AIM_UP "+testCase+" cursor="+cursor+" body="+mc.player.position()+" key="+(char)testKey+" preview="+SkeletonClient.previewSlot());
                    boolean ok=SkeletonClient.key(mc.getWindow().handle(),0,new net.minecraft.client.input.KeyEvent(testKey,0,0));
                    System.out.println("AIM_RELEASE "+testCase+" handled="+ok);
                    shotStart=System.nanoTime();shotIndex=0;
                }
                case "fire" -> {
                    testCase=parts[1];
                    shotIndex=0;
                    shotStart=System.nanoTime();send("stage","basic");
                }
                default -> send(parts[0],parts.length>1?parts[1]:"");
            }
        }catch(Exception ex){ex.printStackTrace();}
    }
