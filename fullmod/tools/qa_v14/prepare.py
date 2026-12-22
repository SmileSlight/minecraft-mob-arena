"""Build a disposable, instrumented copy. The isolated client uses 30% master volume."""

import argparse
import json
import os
import re
import shutil
import socket
import subprocess
from pathlib import Path
from subprocess import CREATE_NO_WINDOW

if not __debug__:
    raise RuntimeError("Run without Python -O: this test relies on assertions")
script = Path(__file__).resolve().parent
mod = script.parent.parent
repo = mod.parent
base = repo / "target/v14/qa"
base.mkdir(parents=True, exist_ok=True)
assert base.resolve() == base
parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("name", help="fresh run folder name, e.g. smoke")
parser.add_argument(
    "--build",
    type=Path,
    default=mod / "build",
    help="compiled Loom project build directory",
)
parser.add_argument(
    "--eula", type=Path, help="existing accepted eula.txt, required for a new run"
)
parser.add_argument(
    "--argfiles",
    type=Path,
    default=mod / "build/loom-cache/argFiles",
    help="Loom Java argument files, runServer and runClient",
)
parser.add_argument(
    "--launch", type=Path, default=mod / ".gradle/loom-cache/launch.cfg"
)
parser.add_argument(
    "--jdk",
    type=Path,
    default=Path(
        os.getenv("JAVA_HOME")
        or Path(os.environ["APPDATA"]) / ".minecraft/runtime/java-runtime-delta"
    ),
)
parser.add_argument("--only", help="comma separated hero_action cases")
parser.add_argument("--heroes", help="comma separated hero IDs")
parser.add_argument("--keys", default="basic,q,w,e,r")
parser.add_argument("--zoom", type=float)
parser.add_argument("--duration", type=float, default=1.43)
parser.add_argument(
    "--from",
    dest="origin",
    help="name of a completed run whose instrumented code should be used for passive tests",
)
args = parser.parse_args()
bin = args.jdk.resolve() / "bin"
heroes = [
    "shulker",
    "endermite",
    "breeze",
    "creaking",
    "evoker",
    "vex",
    "illusioner",
    "witch",
    "bogged",
    "parched",
    "vindicator",
    "husk",
    "hoglin",
    "zoglin",
    "giant",
    "zombie_villager",
    "camel_husk",
    "zombie_horse",
    "zombie_nautilus",
]
assert len(heroes) == 19
tag = args.name
assert re.fullmatch("[a-z0-9_-]+", tag)
out = base / tag
demo = out / "demo"
cwd = out / "runtime"
ccwd = cwd / "client"
port = 25994
QA_MASTER = 0.30


def read(p):
    return p.read_text(encoding="utf8")


def volume_configured():
    options = dict(line.split(":", 1) for line in read(ccwd / "options.txt").splitlines() if ":" in line)
    return abs(float(options.get("soundCategory_master", -1)) - QA_MASTER) < 1e-5


def put(p, text):
    assert p.resolve().is_relative_to(base)
    p.write_text(text, encoding="utf8", newline="\n")
    return p


def source(name):
    files = list((repo / "fullmod/src").glob("*/java/dev/mobarena/fullmod/**/" + name))
    assert len(files) == 1, files
    return read(files[0])


def before(s, key, text):
    assert key in s, key
    return s.replace(key, text + "\n" + key, 1)


def after(s, key, text):
    assert key in s, key
    return s.replace(key, key + "\n" + text, 1)


def compile(role, files):
    args = [
        bin / "javac.exe",
        "-J-Duser.language=en",
        "-proc:none",
        "-encoding",
        "UTF-8",
        "@" + str(out / ("run" + role)),
        "-d",
        str(demo / "classes/java" / ("client" if role == "Client" else "main")),
        *files,
    ]
    subprocess.run(args, check=True, cwd=out, creationflags=CREATE_NO_WINDOW)


def prepare(instrument=None):
    assert (
        args.eula
        and args.eula.name == "eula.txt"
        and "eula=true" in read(args.eula).splitlines()
    ), "Supply --eula with a previously accepted eula.txt"
    assert (bin / "javac.exe").is_file(), "Supply a Java 21 JDK with --jdk"
    with socket.socket() as s:
        s.bind(("127.0.0.1", port))
    assert not out.exists(), f"Use a fresh run name, {tag} exists"
    out.mkdir()
    assert out.resolve().parent == base and not out.is_symlink()
    build = args.build.resolve()
    for name in ("launch.cfg", "runClient", "runServer"):
        cfg = read(args.launch if name == "launch.cfg" else args.argfiles / name)
        for path in (build, mod / "build"):
            cfg = cfg.replace(str(path), str(demo)).replace(
                path.as_posix(), demo.as_posix()
            )
        assert (
            str(demo) in cfg
            and "ArenaTester" not in cfg
            and "fullmod\\run" not in cfg
            and "25566" not in cfg
        )
        put(out / name, cfg)
    for path in (
        "classes/java/main",
        "classes/java/client",
        "resources/main",
        "resources/client",
    ):
        shutil.copytree(build / path, demo / path)
    catalog = json.loads(
        read(demo / "resources/main/data/mobarena/mobarena/catalog/default.json")
    )["professions"]
    assert all(
        h in catalog
        and not catalog[h]["hidden"]
        and sorted(row.get("slot", -1) for row in catalog[h]["skills"].values()
                   if row.get("trigger") == "cast") == [1, 2, 3, 4]
        and catalog[h].get("passiveId") in catalog[h]["skills"]
        and catalog[h]["skills"][catalog[h]["passiveId"]].get("trigger") not in ("cast", "variant")
        for h in set(heroes) | {"stray", "bogged", "parched", "illusioner", "creeper", "charged_creeper"}
    )
    print("Preparing", tag, "with", len(catalog), "heroes in", demo, flush=True)
    mix = demo / "resources/client/mobarena.client.mixins.json"
    m = json.loads(read(mix))
    m["client"].append("QuietWindow")
    put(mix, json.dumps(m))
    (instrument or training_instrumentation)()
    configure_runtime()


def training_instrumentation():
    hub = after(
        source("HubServer.java"),
        "    private HubServer() {}",
        read(script / "hub.java.inc"),
    )
    hub = before(
        hub,
        '        if (action.equals("train"))',
        """        if(action.equals("stage") && "ArenaPreview".equals(p.getScoreboardName()) && HubTraining.enrolled(p)){
            qaStage(p,value); return true;
        }""",
    )
    hub = after(
        hub,
        "                training.enter(p);",
        '        if ("ArenaPreview".equals(p.getScoreboardName()) && training.playing(p))System.out.println("QA_TRAINING_READY");',
    )
    # Training normally suppresses incoming attacks. In this disposable copy only,
    # let the scripted dummy hit the test avatar to exercise the real damage pipeline.
    training = after(
        source("HubTraining.java"),
        "    boolean allowDamage(LivingEntity target, DamageSource source) {",
        """        if (target instanceof HubServer.ProbePlayer foe && "EnemyQA".equals(foe.getScoreboardName())
                && source.getEntity() instanceof ServerPlayer caster
                && "ArenaPreview".equals(caster.getScoreboardName()) && playing(caster)) return true;
        if (target instanceof ServerPlayer p && playing(p)
                && "ArenaPreview".equals(p.getScoreboardName()) && source.getEntity() instanceof TrainingDummy)
            return true;""",
    )
    # ServerMotion stops actors that have disconnected. Register the standalone
    # probe for the same UUID lookup as live players and room bots in this copy.
    rooms = after(
        source("MatchRooms.java"),
        "    static ServerPlayer actor(MinecraftServer server, UUID id) {",
        """        var probe = HubServer.partner;
        if (probe != null && !probe.isRemoved() && probe.getUUID().equals(id)
                && probe.level().getServer() == server) return probe;""",
    )
    server = after(
        source("ArenaServer.java"),
        "        if (actor == source) ArenaHitFeedback.cue(source, skill, phase, serial, origin, direction, flags);",
        """        if("ArenaPreview".equals(source.getScoreboardName()))
            System.out.println("QA_CUE case="+HubServer.qaCase+" hero="+hero+" skill="+skill+" phase="+phase+" t="+now()+" duration="+duration+" serial="+serial+" flags="+flags);""",
    )
    server = after(
        server,
        "    static void resourceShortage(ServerPlayer player) {",
        '        if("ArenaPreview".equals(player.getScoreboardName()))System.out.println("QA_SHORTAGE case="+HubServer.qaCase+" t="+now());',
    )
    server = after(
        server,
        "        ArenaHitFeedback.heal(source, target, before);",
        """        if("ArenaPreview".equals(source.getScoreboardName()))
            System.out.println("QA_HEAL case="+HubServer.qaCase+" target="+target.getId()+" gain="+(target.getHealth()-before)+" raw="+raw+" t="+now());""",
    )
    skills = before(
        source("ArenaSkills.java"),
        "        if (!free) ArenaServer.resource(owner, -cost);",
        "        double qaBalance=ArenaServer.resource(owner);",
    )
    skills = after(
        skills,
        "        if (!free) ArenaServer.resource(owner, -cost);",
        """        if("ArenaPreview".equals(owner.getScoreboardName()))
            System.out.println("QA_PAID case="+HubServer.qaCase+" skill="+id+" manual="+manual+" t="+now+" cost="+cost+" healthCost="+healthCost+" balance="+qaBalance+" minus="+(qaBalance-ArenaServer.resource(owner)));""",
    )
    summon = after(
        source("ArenaSummons.java"),
        "            ACTIVE.put(mob.getUUID(), unit); units.add(unit);",
        """            if("ArenaPreview".equals(owner.getScoreboardName()))
                System.out.println("QA_SUMMON case="+HubServer.qaCase+" skill="+skill+" label="+key+" t="+now+" mode="+unit.behavior);""",
    )
    compile(
        "Server",
        [
            put(out / "ArenaServer.java", server),
            put(out / "HubServer.java", hub),
            put(out / "HubTraining.java", training),
            put(out / "MatchRooms.java", rooms),
            put(out / "ArenaSkills.java", skills),
            put(out / "ArenaSummons.java", summon),
        ],
    )
    test = read(script / "client.java.inc")
    mc = after(source("MatchClient.java"), "    private MatchClient() {}", test)
    mc = after(
        mc,
        "        MatchFog.init();",
        "        ClientTickEvents.END_CLIENT_TICK.register(MatchClient::aimTick);",
    )
    layers = after(
        source("LayeredAnimator.java"),
        "        slot.clip = clip;",
        """        System.out.println("QA_CLIP hero="+heroId+" serial="+serial+" clip="+clip.id()+" duration="+targetDurationMs);""",
    )
    outfits = after(
        source("DefaultCostumes.java"),
        "            boolean preview = HeroAppearance.inventoryState(avatar);",
        """            if(!preview)System.out.println("QA_OUTFIT hero="+hero+" actor="+avatar.id+" species="+spec.species+" scale="+spec.scale);""",
    )
    scene = after(
        source("NativeSkillScenes.java"),
        "        if (!has(hero, skill, definition)) return false;",
        "        int observedBefore=out.quads.size();",
    )
    # These heroes return immediately after emitting their own action or field geometry.
    scene = after(
        scene,
        "                SixHeroVisuals.action(out, hero, skill, phase, at, direction, ageTicks, progress, alpha);",
        """            if(out.quads.size()>observedBefore){
                String qaStage=switch(phase){
                    case Wire.CUE_WINDUP -> "windup";
                    case Wire.CUE_PROJECTILE -> "projectile";
                    case Wire.CUE_FIELD_START -> "field";
                    case Wire.CUE_IMPACT -> "impact";
                    default -> "cast";
                };
                System.out.println("QA_FX hero="+hero+" skill="+skill+" phase="+phase+" age="+ageTicks+" stage="+qaStage+" faces="+(out.quads.size()-observedBefore)+" serial="+serial);
            }""",
    )
    attached = "                SignatureVisuals.draw(out, kind, at, data, age, progress);"
    scene = before(scene, attached, "                int eventBefore=out.quads.size();")
    scene = after(scene, attached, """                if(out.quads.size()>eventBefore)
                    System.out.println("QA_ATTACHED kind="+kind+" owner="+value.fx.owner()
                        +" stage=attached age="+age+" faces="+(out.quads.size()-eventBefore));""")
    tail = "    static boolean object(GpuSkillFx.Geometry out, ClientObjects.Sample sample, Entity actor, float partial) {"
    i = scene.index(tail)
    k = scene.rindex("        return true;", 0, i)
    scene = (
        scene[:k]
        + """        if(out.quads.size()>observedBefore)System.out.println("QA_FX hero="+hero+" skill="+skill+" phase="+phase+" age="+ageTicks+" stage="+stage+" faces="+(out.quads.size()-observedBefore)+" serial="+serial);
"""
        + scene[k:]
    )
    compile(
        "Client",
        [
            put(out / "MatchClient.java", mc),
            script / "QuietWindow.java",
            put(out / "NativeSkillScenes.java", scene),
            put(out / "LayeredAnimator.java", layers),
            put(out / "DefaultCostumes.java", outfits),
        ],
    )


def configure_runtime():
    ccwd.mkdir(parents=True)
    shutil.copy2(args.eula, cwd / "eula.txt")
    props = f"""server-ip=127.0.0.1
server-port={port}
level-name=isolated-v14
enable-rcon=false
enable-query=false
online-mode=false
enforce-secure-profile=false
pause-when-empty-seconds=-1
level-type=minecraft:flat
generator-settings={{"biome":"minecraft:plains","layers":[{{"block":"minecraft:bedrock","height":1}},{{"block":"minecraft:grass_block","height":2}}]}}
generate-structures=false
view-distance=5
simulation-distance=3
max-players=1
spawn-protection=0
"""
    put(cwd / "server.properties", props)
    put(
        cwd / "ops.json",
        '[{"uuid":"f7409884-fc7a-3a82-988d-96a01c809799","name":"ArenaPreview","level":4,"bypassesPlayerLimit":false}]',
    )
    put(
        ccwd / "options.txt",
        f"version:4671\nfullscreen:false\nguiScale:1\nrenderDistance:6\nsimulationDistance:5\nmaxFps:40\nautoJump:false\nlang:zh_cn\npauseOnLostFocus:false\ntutorialStep:none\nskipMultiplayerWarning:true\nonboardAccessibility:false\nsoundCategory_master:{QA_MASTER}\nnarrator:0\n",
    )
    print("QA READY", out, flush=True)


if __name__ == "__main__":
    prepare()
