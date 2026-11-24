package dev.mobarena.core;

import com.google.gson.*;
import dev.mobarena.combat.api.actor.CombatActor;
import dev.mobarena.combat.api.event.EventBus;
import dev.mobarena.combat.api.scope.LifecycleScope;
import dev.mobarena.combat.engine.damage.DamagePipeline;

import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.*;
import org.bukkit.event.player.*;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.logging.Level;

public final class MobCorePlugin extends JavaPlugin implements Listener {
    private static final Set<String> STARTER_HEROES = Set.of("skeleton", "zombie", "creeper");
    private static final Gson PRETTY =
            new GsonBuilder().disableHtmlEscaping().setPrettyPrinting().create();
    private Model.Catalog catalog;
    private JsonObject stock;

    boolean shippedOutfit(String id, com.google.gson.JsonElement definition) {
        return stock != null && definition.equals(stock.getAsJsonObject("models").get(id));
    }
    private PackRoster packRoster;
    private CombatState state;
    private StatCombat combat;
    private SkillEngine engine;
    private SkillItems skillItems;
    private HealthHud healthHud;
    private PaperCombatLoop loop;
    private PaperActors actors;
    private DamagePipeline damagePipeline;
    private CombatFeedback feedback;
    private Path file, historyFile;
    private Set<String> managed = Set.of();
    private NamespacedKey soloSelection, selectionSource, legacyPendingSelection;
    private boolean legacyAssignments;
    private PluginLinks.Shop shop;
    private PluginLinks.Wardrobe wardrobe;
    private PluginLinks.Fabled fabled;
    private boolean linked;

    public Model.Catalog catalog() {
        return catalog;
    }

    public CombatState state() {
        return state;
    }

    public StatCombat combat() {
        return combat;
    }

    public SkillEngine engine() {
        return engine;
    }

    PaperCombatLoop loop() { return loop; }
    PaperActors actors() { return actors; }
    public DamagePipeline damagePipeline() { return damagePipeline; }
    public CombatActor combatActor(LivingEntity entity) { return actors.get(entity); }
    public EventBus combatEvents() { return loop.platform().events(); }
    public LifecycleScope combatScope(String id) { return loop.scope().child(id); }

    void basicAnimation(Player player, int intervalTicks, boolean empowered, String mode) {
        if (skillItems != null) skillItems.basicAnimation(player, intervalTicks, empowered, mode);
    }

    void combatFeedback(Player source, LivingEntity target, Location position, dev.mobarena.combat.api.damage.DamageResult result) {
        if (feedback != null) feedback.hit(source, target, position, result);
    }

    void combatCue(Player source, String appearance, dev.mobarena.combat.api.vfx.VfxCue.Phase phase) {
        if (feedback != null) feedback.phase(source, appearance, phase);
    }

    void hint(Player player, String text) {
        healthHud.hint(player, text);
    }

    boolean supportsCombatVisibility() {
        return wardrobe != null && wardrobe.supportsVisibility() && enabled("MobWardrobe") != null;
    }

    boolean combatVisibility(Player player, boolean concealed, boolean revealed) {
        if (!supportsCombatVisibility()) return false;
        wardrobe.visibility(player, concealed, revealed);
        return true;
    }

    boolean toggleStatusHud(Player player) {
        return healthHud.toggleStatusHud(player);
    }

    boolean usesShop() {
        return shop != null;
    }

    boolean hasActiveHeroPermission(Player player) {
        return skillItems == null || skillItems.checkPermissionChanges(player);
    }

    @Override
    public void onEnable() {
        Path dir = getDataFolder().toPath();
        file = dir.resolve("professions.json");
        historyFile = dir.resolve("managed-ids.json");
        soloSelection = new NamespacedKey(this, "assigned-profession");
        selectionSource = new NamespacedKey(this, "selection-source");
        legacyPendingSelection = new NamespacedKey(this, "legacy-pending-profession");
        try {
            loop = new PaperCombatLoop(this);
            damagePipeline = new DamagePipeline(loop.platform().guard(), loop.platform().events(),
                    failure -> getLogger().log(Level.SEVERE, "Combat hook failed", failure));
            actors = new PaperActors(this);
            Files.createDirectories(dir);
            saveDefaultConfig();
            feedback = new CombatFeedback(this);
            wardrobe = PluginLinks.wardrobe(this, enabled("MobWardrobe"));
            shop = PluginLinks.shop(this, enabled("MobShop"));
            boolean fresh = Files.notExists(file);
            Path assignmentMarker = dir.resolve("selection-before-0.9.applied");
            legacyAssignments = Files.exists(assignmentMarker);
            if (!fresh && Files.notExists(dir.resolve("roster-0.9.0.applied"))) {
                // Before the selector existed, only the administrator's assign command wrote this key.
                atomic(assignmentMarker, "Source-less selections predate the hero selector.\n");
                legacyAssignments = true;
            }
            if (fresh) {
                saveResource("professions.json", false);
                importExistingSkins();
            }
            // The bundled editor is a generated companion, the user's work lives in
            // professions.json.
            saveResource("editor.html", true);
            if (Files.exists(historyFile)) {
                JsonArray history =
                        JsonParser.parseString(Files.readString(historyFile)).getAsJsonArray();
                var ids = new HashSet<String>();
                history.forEach(id -> ids.add(id.getAsString()));
                managed = Set.copyOf(ids);
            }
            var optional = enabled("Fabled");
            if (optional != null) {
                try {
                    fabled = new PluginLinks.Fabled(optional);
                } catch (ReflectiveOperationException ex) {
                    getLogger().warning("Fabled 版本与施法接口不匹配：" + ex);
                }
            }
            stock = bundledJson("professions.json");
            packRoster = new PackRoster();
            loadRoster(fresh);
            state = new CombatState(this);
            combat = new StatCombat(this);
            engine = new SkillEngine(this);
            skillItems = new SkillItems(this);
            healthHud = new HealthHud(this, skillItems);
            var commands = new CoreCommands(this, skillItems);
            Objects.requireNonNull(getCommand("mobcore")).setExecutor(commands);
            getCommand("mobcore").setTabCompleter(commands);
            Bukkit.getPluginManager().registerEvents(this, this);
            Bukkit.getPluginManager().registerEvents(commands, this);
            if (shop instanceof Listener listener)
                Bukkit.getPluginManager().registerEvents(listener, this);
            for (var p : Bukkit.getOnlinePlayers()) restore(p);
        } catch (Exception | LinkageError ex) {
            getLogger().log(Level.SEVERE, "MobCore 启用失败。请检查配置，并使用本次配套版本的 MobShop、MobWardrobe。", ex);
            Bukkit.getPluginManager().disablePlugin(this);
        }
    }

    private JsonObject bundledJson(String path) throws IOException {
        try (InputStream in = getResource(path)) {
            if (in == null) throw new IOException("缺少内置资源 " + path);
            return JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private void loadRoster(boolean fresh) throws IOException {
        Path dir = file.getParent();
        Path marker = dir.resolve("roster-0.7.0.applied");
        Path reachMarker = dir.resolve("roster-0.7.0-attack-range.applied");
        Path bladeMarker = dir.resolve("roster-0.8.0.applied");
        Path heightMarker = dir.resolve("roster-0.8.0-cast-height.applied");
        Path weaponsMarker = dir.resolve("roster-0.9.0.applied");
        Path statusMarker = dir.resolve("roster-0.9.0-status-v2.applied");
        Path basicMarker = dir.resolve("roster-0.9.0-basic-v3.applied");
        boolean needsStatus = Files.notExists(statusMarker);
        boolean needsBasic = Files.notExists(basicMarker);
        boolean needsWeapons = Files.notExists(weaponsMarker);
        boolean needsRoster = Files.notExists(marker);
        boolean needsReach = Files.notExists(reachMarker);
        boolean needsBlade = Files.notExists(bladeMarker);
        boolean needsHeight = Files.notExists(heightMarker);
        if (!needsRoster && !needsReach && !needsBlade && !needsHeight && !needsWeapons && !needsStatus && !needsBasic) {
            reloadCatalog();
            return;
        }
        JsonObject bundled = stock;
        // Earlier migrations must target the exact pre-status kit, not the new skill descriptions.
        JsonObject intermediate = needsStatus ? bundledJson("migrations/status-090.json") : bundled;
        Path example = dir.resolve("examples/professions-0.9.0-status-v2.json");
        Files.createDirectories(example.getParent());
        if (Files.notExists(example)) {
            atomic(example, PRETTY.toJson(bundled) + "\n");
        }
        if (needsBasic) {
            example = dir.resolve("examples/professions-0.9.0-basic-v3.json");
            if (Files.notExists(example)) atomic(example, PRETTY.toJson(bundled) + "\n");
        }
        if (fresh) {
            reloadCatalog();
        } else {
            JsonObject current = CatalogReader.object(file);
            JsonObject source = current;
            if (needsRoster && Files.notExists(dir.resolve("roster-0.6.0.applied"))) {
                JsonObject prior = bundledJson("migrations/roster-050.json");
                if (Files.notExists(dir.resolve("roster-0.5.0.applied"))) {
                    JsonObject previous = bundledJson("migrations/roster-040.json");
                    if (Files.notExists(dir.resolve("roster-0.4.0.applied"))) {
                        JsonObject older = bundledJson("migrations/roster-031.json");
                        if (Files.notExists(dir.resolve("roster-0.3.0.applied"))) {
                            source = RosterUpgrade.merge(current, bundledJson("migrations/roster-020.json"),
                                    older, bundledJson("migrations/tooltips-021.json"));
                        }
                        source = RosterUpgrade.merge(source, older, previous, new JsonObject());
                    }
                    source = RosterUpgrade.healthScale(source, previous, prior);
                }
                source = RosterUpgrade.merge(source, prior, intermediate, new JsonObject());
            }
            JsonObject merged = needsRoster ? RosterUpgrade.experienceCurve(source, intermediate) : source;
            if (needsReach) merged = RosterUpgrade.attackRanges(
                    merged, bundledJson("migrations/attack-ranges-060.json"), intermediate);
            if (needsBlade) merged = RosterUpgrade.returningBlade(merged, bundledJson("migrations/shaft-070.json"), intermediate);
            if (needsHeight) merged = RosterUpgrade.castHeights(merged, intermediate);
            if (needsWeapons) {
                var previous = bundledJson("migrations/weapons-080.json");
                merged = RosterUpgrade.weapons(merged, previous, intermediate);
                merged = RosterUpgrade.palisadeCore(merged, previous.getAsJsonObject("palisade"), intermediate);
            }
            if (needsStatus) merged = RosterUpgrade.statusRevision(
                    merged, intermediate, bundled);
            if (needsBasic) merged = RosterUpgrade.basicWeapons(
                    merged, bundledJson("migrations/basic-weapons-090.json"), bundled);
            if (merged.equals(current)) {
                reloadCatalog();
            } else {
                Path candidate = Files.createTempFile(dir, ".roster-", ".json");
                try {
                    Files.writeString(candidate, PRETTY.toJson(merged) + "\n");
                    var validated = effective(candidate);
                    Path backup = dir.resolve(needsBasic ? "professions.before-0.9.0-basic-v3.json"
                            : "professions.before-0.9.0-status-v2.json");
                    apply(validated, () -> {
                        if (Files.notExists(backup)) Files.copy(file, backup);
                        replace(candidate, file);
                    });
                    getLogger().info("已更新竞技场职业目录。旧配置保存在 " + backup.getFileName() + "。");
                } catch (IOException | RuntimeException ex) {
                    getLogger().log(Level.WARNING, "未能应用职业目录，将继续读取原配置。完整新目录在 examples/"
                            + example.getFileName() + "。", ex);
                    reloadCatalog();
                    return;
                } finally {
                    Files.deleteIfExists(candidate);
                }
            }
        }
        if (needsRoster) atomic(marker, "0.7.0\n");
        if (needsReach) atomic(reachMarker, "0.7.0\n");
        if (needsWeapons) atomic(weaponsMarker, "0.9.0\n");
        if (needsStatus) atomic(statusMarker, "0.9.0-status-v2\n");
        if (needsBasic) atomic(basicMarker, "0.9.0-basic-v3\n");
        if (needsBlade) atomic(bladeMarker, "0.8.0\n");
        if (needsHeight) atomic(heightMarker, "0.8.0\n");
    }

    private static Plugin enabled(String name) {
        var plugin = Bukkit.getPluginManager().getPlugin(name);
        return plugin != null && plugin.isEnabled() ? plugin : null;
    }

    private void importExistingSkins() throws IOException {
        if (wardrobe == null) return;
        JsonObject root = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
        for (var entry : root.getAsJsonObject("professions").entrySet()) {
            List<String> local = wardrobe.originalSkins(entry.getKey());
            if (local.isEmpty()) continue;
            var skins = new LinkedHashSet<>(local);
            var body = entry.getValue().getAsJsonObject();
            body.getAsJsonArray("skins").forEach(v -> skins.add(v.getAsString()));
            body.add("skins", PRETTY.toJsonTree(skins));
        }
        atomic(file, PRETTY.toJson(root) + "\n");
    }

    void bindSkin(String profession, String model, boolean makeDefault) throws IOException {
        // Build on the latest validated disk copy so edits made in the HTML tool are retained.
        JsonObject root = CatalogReader.object(file);
        var resolved = packRoster.merge(root, stock).getAsJsonObject("professions");
        if (!resolved.has(profession)) throw new IllegalArgumentException("当前配置中没有这个职业。");
        JsonObject p = resolved.getAsJsonObject(profession).deepCopy();
        root.getAsJsonObject("professions").add(profession, p);
        var ids = new LinkedHashSet<String>();
        if (makeDefault) ids.add(model);
        if (p.has("skins")) p.getAsJsonArray("skins").forEach(e -> ids.add(e.getAsString()));
        ids.add(model);
        p.add("skins", PRETTY.toJsonTree(ids));
        Path candidate = Files.createTempFile(file.getParent(), ".bindings-", ".json");
        try {
            Files.writeString(candidate, PRETTY.toJson(root) + "\n");
            var next = effective(candidate);
            apply(next, () -> replace(candidate, file));
        } finally {
            Files.deleteIfExists(candidate);
        }
    }

    private Model.Catalog effective(Path local) throws IOException {
        return CatalogReader.readRoot(packRoster.merge(CatalogReader.object(local), stock));
    }

    @EventHandler
    public void packsReloaded(io.papermc.paper.event.server.ServerResourcesReloadedEvent event) {
        try {
            reloadCatalog();
        } catch (IOException | RuntimeException failure) {
            getLogger().log(Level.WARNING, "数据包职业目录无效，继续使用上次生效的职业配置。", failure);
        }
    }

    void reloadCatalog() throws IOException {
        apply(effective(file), () -> {});
    }

    @FunctionalInterface
    private interface Commit {
        void run() throws IOException;
    }

    private void apply(Model.Catalog next, Commit commit) throws IOException {
        validatePaper(next);
        Set<String> ids = new TreeSet<>(managed);
        ids.addAll(List.of("skeleton", "zombie", "creeper", "ender_dragon", "wither", "elder_guardian", "warden"));
        ids.addAll(next.professions().keySet());
        Model.Catalog previous = catalog;
        var previousIds = managed;
        try {
            if (wardrobe != null) wardrobe.publish(next, ids);
            if (shop != null) shop.publish(next, ids);
            if (!ids.equals(managed)) atomic(historyFile, PRETTY.toJson(ids) + "\n");
            commit.run();
        } catch (Exception | LinkageError failure) {
            try {
                if (wardrobe != null) wardrobe.publish(previous, previousIds);
                if (shop != null) shop.publish(previous, previousIds);
                if (!ids.equals(previousIds))
                    atomic(historyFile, PRETTY.toJson(previousIds) + "\n");
            } catch (Exception | LinkageError rollback) {
                failure.addSuppressed(rollback);
            }
            throw failure;
        }
        catalog = next;
        managed = Set.copyOf(ids);
        linked = true;
        if (engine != null) {
            engine.reset();
            combat.reset();
            for (Player p : Bukkit.getOnlinePlayers()) restore(p);
        }
    }

    private static void validatePaper(Model.Catalog c) {
        for (var row : c.professions().entrySet()) {
            Material icon = Material.matchMaterial(row.getValue().icon());
            if (icon == null || !icon.isItem() || icon.isAir())
                throw new IllegalArgumentException(row.getKey() + ".icon — 无效物品");
            var weapon = row.getValue().weapon();
            if (weapon != null) {
                Material item = Material.matchMaterial(weapon.model());
                if (item == null || !item.isItem() || item.isAir())
                    throw new IllegalArgumentException(row.getKey() + ".weapon.model — 无效原版物品");
            }
        }
        for (var row : c.visuals().entrySet()) {
            Model.Visual v = row.getValue();
            Particle p;
            try {
                p = Particle.valueOf(v.particle().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ex) {
                throw new IllegalArgumentException(row.getKey() + " 粒子不存在：" + v.particle());
            }
            if (!(p.getDataType() == Void.class
                    || p.getDataType() == Color.class
                    || p == Particle.DUST
                    || p == Particle.DUST_COLOR_TRANSITION))
                throw new IllegalArgumentException(
                        row.getKey() + " 粒子需要额外数据，当前不支持 " + v.particle());
            if (!v.sound().isEmpty() && NamespacedKey.fromString(v.sound()) == null)
                throw new IllegalArgumentException(row.getKey() + " 声音 ID 格式错误");
        }
        for (var row : c.models().entrySet()) {
            for (var part : row.getValue().getAsJsonObject("parts").entrySet())
                for (var voxel : part.getValue().getAsJsonObject().getAsJsonArray("voxels")) {
                    var block = voxel.getAsJsonObject().get("block").getAsString();
                    if (Bukkit.createBlockData(block).getMaterial().isAir())
                        throw new IllegalArgumentException(row.getKey() + " 含空气方块");
                }
        }
    }

    private static void atomic(Path target, String content) throws IOException {
        Path tmp = Files.createTempFile(target.getParent(), ".mobcore-", ".tmp");
        try {
            Files.writeString(tmp, content, StandardCharsets.UTF_8);
            replace(tmp, target);
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    private static void replace(Path source, Path target) throws IOException {
        try {
            Files.move(
                    source,
                    target,
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException ex) {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    boolean canChooseHero(Player player, String id) {
        var hero = catalog.professions().get(id);
        if (hero == null) return false;
        return shop != null ? shop.canSelect(player, id) : player.isOp()
                || STARTER_HEROES.contains(id) || assignedHero(player, id);
    }

    private boolean assignedHero(Player player, String id) {
        var data = player.getPersistentDataContainer();
        if (!id.equals(data.getOrDefault(soloSelection, PersistentDataType.STRING, ""))) return false;
        String source = data.getOrDefault(selectionSource, PersistentDataType.STRING, "");
        return source.equals("assigned") || source.isEmpty() && legacyAssignments;
    }

    void chooseHero(Player player, String id) {
        if (!id.isEmpty() && !canChooseHero(player, id))
            throw new IllegalArgumentException("请先在职业商店解锁这个英雄。");
        if (shop != null) shop.select(player, id);
        else {
            String source = STARTER_HEROES.contains(id) ? "starter"
                    : assignedHero(player, id) ? "assigned" : "trial";
            setSoloSelection(player, id, source);
        }
        skillItems.refresh(player);
    }

    void assign(Player p, String id) {
        if (usesShop())
            throw new IllegalArgumentException(
                    "已接入 MobShop，请使用 /mobshop mine 或 /mobshop equip 装备已购职业。");
        if (!id.isEmpty() && !catalog.professions().containsKey(id))
            throw new IllegalArgumentException("职业不存在");
        setSoloSelection(p, id, "assigned");
        if (!id.isEmpty()) p.getPersistentDataContainer().remove(legacyPendingSelection);
    }

    private void setSoloSelection(Player p, String id, String source) {
        String previous = p.getPersistentDataContainer().getOrDefault(soloSelection, PersistentDataType.STRING, "");
        var data = p.getPersistentDataContainer();
        if (id.isEmpty()) {
            data.remove(soloSelection);
            data.remove(selectionSource);
        } else {
            data.set(soloSelection, PersistentDataType.STRING, id);
            data.set(selectionSource, PersistentDataType.STRING, source);
        }
        select(p, id);
        if (wardrobe != null) {
            if (id.isEmpty()) wardrobe.clear(p, previous);
            else if (id.equals(previous)) wardrobe.restore(p, id);
            else wardrobe.wear(p, id);
        }
    }

    boolean revalidateSelection(Player player) {
        String id = state.profession(player);
        if (id.isEmpty() || canChooseHero(player, id)) return true;
        if (shop != null) shop.select(player, "");
        else setSoloSelection(player, "", "");
        player.sendMessage("当前英雄的试用权限已结束，请选择已解锁英雄。");
        return false;
    }

    void select(Player p, String id) {
        state.select(p, catalog.professions().containsKey(id) ? id : "");
        if (engine != null) engine.registerPeriodic(p);
        if (skillItems != null) skillItems.equipped(p);
    }

    void updateSkillItems(Player player) {
        if (skillItems != null) skillItems.changed(player);
    }

    boolean hasSkillPack(Player player) {
        return skillItems != null && skillItems.packed(player);
    }

    private void restore(Player p) {
        if (!p.isOnline() || p.isDead()) return;
        String id =
                shop != null
                        ? shop.selected(p)
                        : p.getPersistentDataContainer()
                                .getOrDefault(soloSelection, PersistentDataType.STRING, "");
        if (shop == null && !id.isEmpty()) {
            var data = p.getPersistentDataContainer();
            String source = data.getOrDefault(selectionSource, PersistentDataType.STRING, "");
            if (!canChooseHero(p, id)) {
                if (source.isEmpty()) data.set(legacyPendingSelection, PersistentDataType.STRING, id);
                setSoloSelection(p, "", "");
                p.sendMessage("保存的英雄缺少当前使用权限，已卸下。管理员可通过 /mobcore assign 重新分配。");
                return;
            }
            if (source.isEmpty()) {
                String restoredSource = legacyAssignments ? "assigned"
                        : STARTER_HEROES.contains(id) ? "starter" : "trial";
                data.set(selectionSource, PersistentDataType.STRING, restoredSource);
            }
        }
        select(p, id);
        if (shop == null && wardrobe != null && !id.isEmpty())
            wardrobe.restore(p, state.profession(p));
    }

    @EventHandler
    public void join(PlayerJoinEvent e) {
        restore(e.getPlayer());
    }

    @EventHandler
    public void respawn(PlayerRespawnEvent e) {
        loop.nextTick(() -> restore(e.getPlayer()));
    }

    public boolean castFabled(Player p, String key) {
        if (fabled == null) return false;
        try {
            return fabled.cast(p, key);
        } catch (ReflectiveOperationException ex) {
            getLogger().warning("Fabled 施法失败 " + key + "：" + ex.getCause());
            return false;
        }
    }

    @Override
    public void onDisable() {
        if (healthHud != null) healthHud.close();
        if (skillItems != null) {
            skillItems.close();
            skillItems = null;
        }
        if (state != null) state.close();
        if (engine != null) engine.close();
        if (combat != null) combat.close();
        if (actors != null) actors.close();
        if (loop != null) loop.close();
        if (linked) {
            if (wardrobe != null && enabled("MobWardrobe") != null)
                wardrobe.publish(null, Set.of());
            if (shop != null && enabled("MobShop") != null) shop.publish(null, Set.of());
        }
    }
}
