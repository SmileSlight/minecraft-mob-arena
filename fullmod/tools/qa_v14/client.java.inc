    private static int testKey=-1;
    private static String testCase;
    private static long shotStart;
    private static int shotIndex;
    private static long[] captureMs={185,335,470,635,825,1075,1325};
    private static void snap(Minecraft mc,String name) {
        net.minecraft.client.Screenshot.grab(mc.gameDirectory,name+".png",mc.getMainRenderTarget(),1,m -> {});
    }
    private static void aimTick(Minecraft mc) {
        if(mc.player==null||mc.level==null)return;
        try {
            mc.setWindowActive(true);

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
                case "aim" -> {
                    String[] args=parts[1].split(",");
                    testCase=args[0];
                    int slot=Integer.parseInt(args[1]);
                    double distance=Double.parseDouble(args[2]);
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
