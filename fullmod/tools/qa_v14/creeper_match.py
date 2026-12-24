"""Exercise a live Rift match using the ordinary gameplay inputs and a disposable local Fabric pair.

From the repository root after a Loom build:
py -3.11 -B fullmod/tools/qa_v14/creeper_match.py creeper01 --eula fullmod/run/server/eula.txt

The single human seat is the isolated ArenaPreview account. The probes place the
participant and one opposing bot in range in the middle of the battlefield, without
altering skill, movement, combat, or vision rules. Every other bot plays normally.
A real Gromp pack spawns early at center, and the participant receives enough XP
to learn the third ability as well. No fake events or injected skill effects.
"""
import json
import re
import math

import motion
import prepare as qa
import run
import season


def instrument():
    room = qa.after(qa.source("MatchRoom.java"), "    String act(ServerPlayer player, String action, String value) {", """
        if ("qa_creeper".equals(action) && "ArenaPreview".equals(player.getScoreboardName())
                && active() && contains(player.getUUID()) && HeroKit.op(player)) {
            var foe = bots.values().stream().filter(b -> side(b) != side(player)).findFirst().orElseThrow();
            var p = map.at(0,0);
            if (value.equals("center")) {
                teleport(player,p);
            } else if(value.equals("gromp")) {
                foe.setPos(map.fountain(side(foe)).x,p.y,map.fountain(side(foe)).z);
                teleport(player,p);
                reward(player, 0, 310);
                ArenaServer.qaGromp = units.qaGromp(p.add(0,0,-4));
                ArenaServer.qaReapTag = value;
            } else if (value.equals("empty")) {
                teleport(player,map.fountain(side(player)));
                ArenaServer.qaReapTag = value;
            } else if (value.equals("ultimate")) {
                teleport(player,map.fountain(side(player)));
                reward(player,0,3000);
            } else if(value.equals("kill")) {
                boolean accepted=ArenaServer.damage(foe,player,5000,"true",false);
                System.out.println("QA_LETHAL accepted="+accepted+" down="+MatchParticipant.waiting(player)
                    +" hero="+HeroProfile.get(player).hero());
            } else if(value.equals("enemy")) {
                foe.setPos(p.x,p.y,p.z - 4.0);
                foe.qaHold = true;
                teleport(player,p);
            }
            System.out.println("QA_CREEPER " + value + " bots=" + bots.size() + " foe="+foe.getId()+" hp="+foe.getHealth()+" pos="+foe.position()+" player="+player.position());
            return "";
        }
    """)
    bot = qa.before(qa.source("MatchBot.java"), "    void play(int now, boolean recalling) {", "    boolean qaHold;")
    bot = qa.after(bot, "    void play(int now, boolean recalling) {", "        if (qaHold) return;")
    arena = qa.after(qa.source("ArenaServer.java"),
        "        if (actor == source) ArenaHitFeedback.cue(source, skill, phase, serial, origin, direction, flags);",
        """        if("ArenaPreview".equals(source.getScoreboardName()))
            System.out.println("QA_CUE hero="+hero+" skill="+skill+" phase="+phase+" t="+now()+" duration="+duration+" serial="+serial+" flags="+flags);""")
    arena = qa.before(arena, "    public static long now()", """
    static String qaReapTag = "-";
    static long qaNextSample = -1;
    static long qaRelease = -1;
    static net.minecraft.world.entity.Mob qaGromp;
    static void qaReap(net.minecraft.server.level.ServerPlayer owner, ArenaSkills skills, long now) {
        if (qaRelease < 0 || !"ArenaPreview".equals(owner.getScoreboardName()) || now < qaNextSample) return;
        var bodies = skills.summons().liveEntities("effigy_decoy",true,now);
        System.out.println("QA_REAP tag="+qaReapTag+" ticks="+(now-qaRelease)+" invisible="+owner.isInvisible()
            +" monsterhp="+(qaGromp==null?0:qaGromp.getHealth())+" count="+bodies.size()
            +" entity="+(bodies.isEmpty()?0:bodies.getLast().getId())+" pos="+(bodies.isEmpty()?"-":bodies.getLast().position()));
        qaNextSample = now + 6;
        if (now - qaRelease >= 160) {
            if (!"empty".equals(qaReapTag) || now - qaRelease > 2410) qaRelease=-1;
            else if (now - qaRelease < 2320) qaNextSample=now+60;
        }
    }""")
    arena = qa.before(arena,'        if("ArenaPreview".equals(source.getScoreboardName()))','''
        if (phase==3 && "phosphor_reap".equals(skill) && "ArenaPreview".equals(source.getScoreboardName())) {
            qaRelease = now(source); qaNextSample = qaRelease;
        }
    ''')
    terror=qa.after(qa.source("TerrorStormRework.java"),
        "    static void tickPlayer(ServerPlayer owner, ArenaSkills skills, long now) {",
        "        ArenaServer.qaReap(owner,skills,now);")
    units=qa.before(qa.source("MatchUnits.java"),"    private void spawnPack(Camp camp) {","""
    Mob qaGromp(Vec3 pos) {
        Camp camp = new Camp(room.map(), new MatchMap.Camp("qa_gromp","gromp",0,pos));
        camps.add(camp);
        spawnPack(camp);
        return camp.pack.getFirst().mob;
    }
""")
    qa.compile("Server", [qa.put(qa.out / f"{key}.java", text)
        for key, text in (("MatchRoom", room), ("MatchBot", bot), ("ArenaServer", arena), ("TerrorStormRework",terror), ("MatchUnits",units))])
    mc = qa.after(qa.source("MatchClient.java"), "    private MatchClient() {}", qa.read(qa.script / "client.java.inc"))
    mc = qa.after(mc, "    private MatchClient() {}", "    private static boolean qaDown;")
    mc = qa.after(mc, "        MatchFog.init();", "        ClientTickEvents.END_CLIENT_TICK.register(MatchClient::aimTick);")
    mc = qa.after(mc, "        snapshot = next;", """
        if (phase.equals("playing")) {
            if (ClientRoster.number(next,"respawn",0)>0) {
                if (!qaDown) System.out.println("QA_DEATH deathHUD="+next.get("respawnHud"));
                qaDown = true;
            } else if (qaDown) {
                qaDown = false;
                System.out.println("QA_RESPAWN_READY hudCleared="+!next.has("respawnHud"));
            }
        }
        System.out.println("QA_SEASON_PHASE " + phase + " progress=" + next.get("progress")
              + " bots=" + next.get("bots") + " message=" + next.get("message") + " error=" + next.get("mapError"));
    """)
    mc = qa.before(mc, '                case "esc" ->', '''
                case "motion" -> MotionTrace.label = parts[1];
                case "qa_hover" -> {
                    var field=StatusStrip.class.getDeclaredField("hudBounds");
                    field.setAccessible(true);
                    var box = (StatusStrip.HudBounds)field.get(null);
                    if (box==null) throw new IllegalStateException("No buff strip at hover");
                    var w=mc.getWindow();
                    double x=(box.left()+.5*box.cell())*w.getScreenWidth()/w.getGuiScaledWidth();
                    double y=(box.bottom()-.5*box.row())*w.getScreenHeight()/w.getGuiScaledHeight();
                    var mouse=mc.mouseHandler;
                    var xx=mouse.getClass().getDeclaredField("xpos");
                    var yy=mouse.getClass().getDeclaredField("ypos");
                    xx.setAccessible(true);yy.setAccessible(true);
                    xx.setDouble(mouse,x);yy.setDouble(mouse,y);
                    SkeletonClient.pointerMoved();
                    System.out.println("QA_HOVER_TARGET x="+x+" y="+y+" count="+box.count());
                }
                case "walk" -> mc.options.keyUp.setDown(parts[1].equals("on"));
                case "qa_learn" -> {
                    int key=(CombatPreferences.leagueControls()?48:49)+Integer.parseInt(parts[1]);
                    var e=new net.minecraft.client.input.KeyEvent(key,0,2);
                    boolean ok=SkeletonClient.key(mc.getWindow().handle(),1,e);
                    SkeletonClient.key(mc.getWindow().handle(),0,e);
                    System.out.println("QA_LEARN key="+(char)key+" handled="+ok);
                }
                case "qa_info" -> System.out.println("QA_INFO "+parts[1]+" rank="+SkeletonGuide.rank(SkeletonClient.state(),2)+" rank3="+SkeletonGuide.rank(SkeletonClient.state(),4)
                     +" rank4="+SkeletonGuide.rank(SkeletonClient.state(),5)+" walking="+mc.player.walkAnimation.speed()+" x="+mc.player.getX()+" z="+mc.player.getZ()+" screen="+mc.screen);
                case "qa_view" -> {
                    System.out.println("QA_VITALS "+parts[1]+" active="+SkeletonClient.active()
                        +" hero="+SkeletonClient.hero()+" spectator="+mc.player.isSpectator()
                        +" detail="+CombatPreferences.details()+" panel="+CombatPanels.visible()
                        +" respawn="+state().get("respawn")+" observing="+state().get("spectating")
                        +" hud="+state().get("respawnHud"));
                    snap(mc, parts[1]);
                }
                case "qa_follow" -> {
                    var e=new net.minecraft.client.input.KeyEvent(49,0,0);
                    boolean ok=SkeletonClient.key(mc.getWindow().handle(),1,e);
                    SkeletonClient.key(mc.getWindow().handle(),0,e);
                    System.out.println("QA_FOLLOW handled="+ok);
                }
                case "qa_basic" -> {
                    var button=new net.minecraft.client.input.MouseButtonInfo(0,0);
                    boolean start=SkeletonClient.mouse(mc.getWindow().handle(),button,1);
                    boolean stop=SkeletonClient.mouse(mc.getWindow().handle(),button,0);
                    System.out.println("QA_BASIC press="+start+" release="+stop+" target="+MobaCamera.hostileSkillTarget());
                }
    ''')
    mc=qa.after(mc,"            if (!qaSounds.isEmpty()) qaCheckPlayback(mc);", """
            if (MotionTrace.label.startsWith("reap")) {
                var ghost=ClientDecoys.latestDecoyPosition(mc.player.getUUID(),1);
                System.out.println("QA_PHANTOM tag="+MotionTrace.label+" self="+FriendlyConcealment.visible(mc.player)
                    +" pos="+ghost+" player="+mc.player.position());
            }
    """)
    renderer = qa.before(qa.source("MotionRenderer.java"), "            if (primary) MotionSockets.update(",
                         "            if (primary) MotionTrace.observe(pose.actor, pose.style, pose.action, lookup);")
    renderer = qa.after(renderer, "        if (pose==null) return false;", """
        var user = net.minecraft.client.Minecraft.getInstance().player;
        if (user != null && pose.style.equals("creeper") && MotionTrace.label.startsWith("reap")) {
            System.out.println("QA_MODEL tag="+MotionTrace.label+" actor="+pose.actor+" self="+(pose.actor==user.getId())
                +" style="+pose.style+" ghost="+ghost+" tint="+tint+" action="+pose.action);
        }
    """)
    probe = qa.before(qa.read(qa.script / "motion.java.inc"), "        int visible = 0;", """
        if (label.equals("walk") && style.equals("creeper")) {
            var left = parts.apply("leg_front_left");
            var right = parts.apply("leg_front_right");
            System.out.println("QA_LEGS left="+left.xRot+" right="+right.xRot+" clip="+action);
        }
    """)
    # Record geometry emitted by the veil, the actual delayed tooltip, and the
    # final bar drawn by the HUD. Reading the network snapshot alone is insufficient.
    veil = qa.before(qa.source("CreeperVeil.java"),"            mist(g, pulse.center, t, hidden);",
                     "            int qaQuads=g.quads.size();")
    veil = qa.after(veil,"            mist(g, pulse.center, t, hidden);", """
            if (client.player != null && client.player.getId()==id)
                System.out.println("QA_MIST entering="+hidden+" progress="+t+" count="+(g.quads.size()-qaQuads));
    """)
    hover = qa.after(qa.source("BuffHover.java"), "        if (lines.isEmpty()) return;", """
        System.out.println("QA_HOVER elapsed="+((System.nanoTime()-hud.since)/1000000)
                +" panel="+hud.current.panel()+" text="+lines.getFirst().getString());""")
    bar = qa.before(qa.source("CastProgressBar.java"), "        graphics.pose().popMatrix();", """
        System.out.println("QA_PROGRESS kind="+value.kind()+" skill="+value.skill()+" spans="+(value.endTick()-value.startedTick())
                +" fraction="+fraction+" label="+label+" y="+top);""")
    mc = re.sub(r"long\[\] captureMs=\{[\d,]+};", "long[] captureMs={150,500,800,1100,1450,1850,2250};", mc)
    death = qa.before(qa.source("RespawnHud.java"),"        CombatPanels.hidden();", '        System.out.println("QA_DOWN_HUD live="+SkeletonClient.active()+" hero="+current.stats.hero()+" hp="+current.stats.hp());')
    qa.compile("Client", [qa.put(qa.out / "RespawnHud.java", death), qa.put(qa.out / "CreeperVeil.java",veil), qa.put(qa.out / "BuffHover.java",hover),
        qa.put(qa.out / "CastProgressBar.java",bar), qa.put(qa.out / "MatchClient.java",mc),
        qa.put(qa.out / "MotionRenderer.java",renderer),
        qa.put(qa.out / "MotionTrace.java",probe),qa.script / "QuietWindow.java"])


def probe(hero, _):
    wait = season.wait
    run.op("create rift")
    wait("QA_SEASON_PHASE lobby progress=100", 220, client=True)
    run.op("bots on")
    wait("QA_SEASON_PHASE lobby progress=100 bots=true", client=True)
    run.act(">lane mid\n>start")
    wait("QA_SEASON_PHASE ban ",client=True)
    run.op("ban")
    wait("QA_SEASON_PHASE pick ",client=True)
    run.op("pick "+hero)
    wait("QA_SEASON_PHASE runes ",client=True)
    run.act("wait .8\n>qa_runes")
    wait("QA_SEASON_PHASE playing ", 50, client=True)
    run.act("wait 1.1\n>esc\n>camera 24\n>qa_hero_listen\n>inventory\n>qa_info before\n>qa_learn 1\nwait .4\n>qa_info learned")
    run.act(">qa_creeper center\nwait .5\n>motion rest\nwait 4.5\n>shot rest\n>qa_info still")
    run.act(">qa_hover\nwait .15\n>shot hover_before\nwait .56\n>shot hover_after\n>move 4")
    run.act(">motion walk\n>walk on\nwait .45\n>shot walk1\nwait .2\n>shot walk2\nwait .2\n>shot walk3\nwait .2\n>shot walk4\n>qa_info walk\n>walk off\n>motion -")
    run.act(">qa_creeper enemy\nwait 1.5\n>shot target\n>motion skill\n>aim creeperq,2,4\nwait .21\n>up\nwait 1.3\n>qa_creeper check")
    run.act(">qa_creeper enemy\nwait .7\n>motion basic\n>move 4\n>qa_basic\nwait .44\n>shot basic\nwait 1.6\n>qa_info done\n>qa_creeper finish\n>motion -\n>qa_creeper gromp\nwait .6\n>qa_learn 3\nwait .6\n>qa_info learnedE")
    for tag in ("gromp","empty"):
        if tag=="empty":
            run.act("wait 7.8\n>qa_creeper empty\nwait 1.1")
        run.act(f">motion reap{tag}\n>aim {tag},4,4\nwait .21\n>up\nwait 3.1\n>motion -")
    run.act(">qa_hero_unlisten")
    # Wait for normal match time, including the full untriggered lifetime.
    if "QA_REAP tag=empty" in run.log(run.slog):
        for _ in range(100):
            if re.search(r"QA_REAP tag=empty ticks=24[01]\d .*count=0",run.log(run.slog)):
                break
            run.act("wait .5")
    run.act(">qa_creeper ultimate\nwait .75\n>qa_learn 4\nwait .55\n>qa_info learnR\n>motion ultimate")
    run.act(">aim ultimate,5,4\nwait .25\n>up\nwait 2.8\n>motion -")
    # The original target is held until the ultimate has resolved. Bring both to
    # midfield and apply one lethal strike through the match's damage pipeline.
    run.act("wait 3.3\n>qa_view live\n>qa_creeper enemy\nwait .55\n>qa_creeper kill")
    wait("QA_DEATH ", 5, client=True)
    run.act("wait 1.2\n>qa_view dead\n>qa_follow\nwait .7\n>qa_view follow")
    run.act(">qa_shop\nwait .5\n>shot deathshop\n>esc")
    wait("QA_RESPAWN_READY ", 35, client=True)
    run.act("wait .8\n>qa_view revived\n>leave\nwait .9")
    # A cold map can have thousands of dirty chunks. Flush while the isolated
    # pair is still active so the launcher shutdown timer only measures exit.
    run.send("save-all flush")
    run.wait_for(run.p, run.slog, "Saved the game", 120)


def report():
    client = run.log(run.clog)
    server = run.log(run.slog)
    samples = {}
    for frame in motion.rows(client, "QA_MOTION case="):
        seq = samples.setdefault(frame["case"], {})
        seq[frame["clip"]] = seq.get(frame["clip"], 0) + 1
    legs = motion.rows(client, "QA_LEGS ")
    leg_arcs = {}
    for part in ["left", "right"]:
        values = [float(e[part]) for e in legs]
        leg_arcs[part] = round(math.degrees(max(values)-min(values)), 2) if values else 0
    sounds = motion.rows(client, "QA_HERO_AUDIO ")
    checks = {
        "clean_exit": run.p.returncode == run.c.returncode == 0 and "All dimensions are saved" in server,
        "rift": "QA_CREEPER center bots=9" in server,
        "learn": "QA_INFO learned rank=1" in client and "QA_INFO learnedE rank=1 rank3=1" in client,
        "idle_lurk": "lurk" in samples.get("rest", {}),
        "locomotion": bool(set(samples.get("walk", {})) & {"move", "walk", "sprint"}),
        "leg_swing": all(arc > 5 for arc in leg_arcs.values()),
        "hiss": "QA_CUE hero=creeper skill=terrify_hiss phase=3" in server,
        "attack": "QA_CUE hero=creeper skill=null phase=7" in server,
        "reap_both": server.count("QA_CUE hero=creeper skill=phosphor_reap phase=3") == 2,
    }
    for spell in ("q", "basic", "e"):
        checks[spell+"_sound"] = any(
            s["id"] == f"mobarena:creeper.{spell}.release" and s["audible"] == "true" for s in sounds)
    mist = motion.rows(client,"QA_MIST ")
    checks["enter_veil"] = any(m["entering"]=="true" and int(m["count"])>0 for m in mist)
    checks["exit_veil"] = any(m["entering"]=="false" and int(m["count"])>0 for m in mist)
    hover = [int(m["elapsed"]) for m in motion.rows(client,"QA_HOVER ") if m["panel"]=="STRIP"]
    checks["hover"] = bool(hover) and 450 <= min(hover) < 710
    bar = [m for m in motion.rows(client,"QA_PROGRESS ") if m["skill"]=="creeper_crowstorm"]
    checks["crowstorm"] = "QA_CUE hero=creeper skill=creeper_crowstorm phase=3" in server
    checks["progress"] = bool(bar) and all(m["kind"]=="channel" and float(m["spans"])==81 for m in bar)
    checks["counts_down"] = bool(bar) and float(bar[0]["fraction"])>.55 and float(bar[-1]["fraction"])<.3
    models = motion.rows(client, "QA_MODEL ")
    traces = motion.rows(server, "QA_REAP ")
    captured = {f.stem for f in (qa.ccwd/"screenshots").glob("*.png") if f.stat().st_size > 2000}
    checks["captures"] = {"hover_after","hover_before","ultimate_2","ultimate_3"} <= captured
    for tag in ("gromp", "empty"):
        seq = [f for f in traces if f["tag"] == tag]
        active = [f for f in seq if 30 <= int(f["ticks"]) <= 60]
        ids = {f["entity"] for f in active}
        drawn = [f for f in models if f["tag"] == "reap" + tag]
        checks[tag+"_server"] = bool(active) and all(t["invisible"] == "false" and t["count"] == "1" for t in active)
        checks[tag+"_player"] = any(f["self"] == "true" and f["ghost"] == "false" for f in drawn)
        checks[tag+"_decoy"] = any(f["self"] == "false" and f["actor"] in ids and f["ghost"] == "false" for f in drawn)
        checks[tag+"_screen"] = {tag+"_3", tag+"_4", tag+"_5"} <= captured
        checks[tag+"_body"] = f"QA_PHANTOM tag=reap{tag} self=false pos=(" in client
        if tag == "gromp":
            checks["damage"] = any(float(f["monsterhp"]) < 870 for f in active)
            checks["triggered"] = any(108 <= int(f["ticks"]) <= 120 and f["count"] == "1" for f in seq)
            checks["despawn"] = any(132 <= int(f["ticks"]) <= 160 and f["count"] == "0" for f in seq)
        else:
            checks["untriggered"] = any(2380 <= int(f["ticks"]) < 2400 and f["count"] == "1" for f in seq)
            checks["expired"] = any(int(f["ticks"]) >= 2400 and f["count"] == "0" for f in seq)
    checks["down"] = "QA_LETHAL accepted=true down=true" in server
    checks["dead_panel"] = "QA_DOWN_HUD live=false hero=creeper hp=0.0" in client
    checks["follow"] = "QA_FOLLOW handled=true" in client and bool(re.search(r'QA_VITALS follow .*observing="[0-9a-f-]+"',client))
    checks["shop"] = "QA_SEASON_CLIENT_SHOP open" in client
    checks["revive"] = ("QA_RESPAWN_READY hudCleared=true" in client
                        and "QA_VITALS revived active=true hero=creeper spectator=false" in client)
    checks["death_frames"] = {"live","dead","follow","deathshop","revived"} <= captured
    summary = dict(samples=samples, hover_ms=min(hover,default=None), drawn_frames=len(bar), leg_arcs=leg_arcs, checks=checks,
                   failed=[k for k,v in checks.items() if not v])
    print(json.dumps(summary,ensure_ascii=False,indent=2),flush=True)
    info = dict(**summary, sounds=sounds, entities=traces)
    qa.put(qa.out/"creeper_checks.json",json.dumps(info,ensure_ascii=False,indent=2))
    return summary["failed"]


if __name__ == "__main__":
    qa.args.only = "creeper_match"
    motion.instrument = instrument
    motion.setup()
    failed = ["missing logs"]
    try:
        run.execute(probe, training=False)
    finally:
        if getattr(run,"c",None):
            failed = report()
    assert not failed, failed
