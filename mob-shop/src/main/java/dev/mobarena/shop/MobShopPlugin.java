package dev.mobarena.shop;

import java.io.IOException;
import java.nio.file.*;
import java.sql.SQLException;
import java.util.*;
import java.util.logging.Level;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.command.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import static dev.mobarena.shop.ShopMenu.*;
import static dev.mobarena.shop.ShopStore.*;

public final class MobShopPlugin extends JavaPlugin implements Listener {
    private static final String ADMIN = "mobshop.admin";
    private ShopStore store;
    private WardrobeBridge wardrobe;
    private NamespacedKey parcelWatermark;
    private final Map<String,String> entrances = new HashMap<>();

    private Map<String, Map<String, String>> combatProfessions = Map.of();
    private Set<String> managedIds = Set.of();

    /** Temporary catalog from MobCore. All existing purchases and locally managed classes are retained. */
    public void setCombatCatalog(Map<String, Map<String, String>> definitions, Set<String> managed) {
        combatProfessions = Map.copyOf(definitions);
        managedIds = Set.copyOf(managed);
        for (Player player : Bukkit.getOnlinePlayers()) initialize(player);
    }

    private boolean publiclyListed(Offer offer) {
        if (offer.kind() == Kind.ITEM) return true;
        String id = offer.profession();
        return exists(id) && !Boolean.parseBoolean(property(id, "hidden", "false"))
                && (offer.kind() != Kind.SKIN || sellableSkin(id, offer.model()));
    }

    private String property(String id, String field, String fallback) {
        Map<String, String> row = combatProfessions.get(id);
        if (row != null) return row.getOrDefault(field, fallback);
        return getConfig().getString("professions." + id + "." + field, fallback);
    }

    @Override public void onEnable() {
        saveDefaultConfig();
        try {
            upgradeStarterList();
            Files.createDirectories(getDataFolder().toPath());
            Class.forName("org.sqlite.JDBC");
            store = new ShopStore(getDataFolder().toPath().resolve("shop.db"));
            List<Offer> defaults = new ArrayList<>();
            if (exists("ender_dragon")) defaults.add(starterOffer("ender_dragon", 200));
            if (exists("wither")) defaults.add(starterOffer("wither", 160));
            var additions = new ArrayList<Offer>();
            ConfigurationSection prices = getConfig().getConfigurationSection("lobby-roster-060");
            if (prices != null) for (String id : prices.getKeys(false)) {
                if (exists(id) && prices.getLong(id) >= 0) additions.add(starterOffer(id, prices.getLong(id)));
            }
            store.seedLobby(defaults, List.of(starterOffer("elder_guardian", 180), starterOffer("warden", 180)), additions);
            entrances.putAll(store.locations());
        } catch (IOException | InvalidConfigurationException | ReflectiveOperationException | SQLException ex) {
            getLogger().log(Level.SEVERE, "无法加载商店配置或数据库", ex);
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        wardrobe = new WardrobeBridge(this);
        parcelWatermark = new NamespacedKey(this, "parcel-" + store.identity());
        getServer().getPluginManager().registerEvents(this, this);
        for (Player player : Bukkit.getOnlinePlayers()) initialize(player);
    }

    @Override public void onDisable() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.getOpenInventory().getTopInventory().getHolder() instanceof ShopMenu) player.closeInventory();
        }
        if (store != null) {
            try { store.close(); }
            catch (SQLException ex) { getLogger().log(Level.WARNING, "关闭数据库失败", ex); }
        }
    }

    /** Main thread API for combat plugins. Empty when the player hasn't selected a profession. */
    public String getEquippedProfession(UUID playerId) {
        try { String id = store.equipped(playerId); return exists(id) ? id : ""; }
        catch (SQLException ex) { throw new IllegalStateException("无法读取当前职业", ex); }
    }

    /** Recheck saved selections before restoring them, including trials saved while the player was OP. */
    public String getPermittedEquippedProfession(Player player) {
        try {
            String id = store.equipped(player.getUniqueId());
            if (!id.isEmpty() && !canSelectHero(player, id)) {
                selectHero(player, "");
                return "";
            }
            return id;
        } catch (SQLException ex) { throw new IllegalStateException("无法恢复当前职业", ex); }
    }

    /** Selection is independent of permanent ownership. An operator can test a locked hero. */
    public boolean canSelectHero(Player player, String id) {
        try { return exists(id) && (player.isOp() || store.hasClass(player.getUniqueId(), id)); }
        catch (SQLException ex) { throw new IllegalStateException("无法读取职业所有权", ex); }
    }

    public void selectHero(Player player, String id) {
        if (!id.isEmpty() && !canSelectHero(player, id)) throw bad("此英雄尚未解锁。");
        try {
            String previous = store.equipped(player.getUniqueId());
            store.equip(player.getUniqueId(), id);
            if (id.isEmpty()) wardrobe.clearForProfession(player, previous);
            else if (!id.equals(previous) || !wardrobe.restore(player, id)) applyLook(player, id);
            announceEquip(player, id);
        } catch (SQLException ex) { throw new IllegalStateException("无法保存英雄选择", ex); }
    }

    private void safe(CommandSender sender, ShopMenu.Action work) {
        try { work.run(); }
        catch (IllegalArgumentException ex) { sender.sendMessage("§c" + ex.getMessage()); }
        catch (SQLException | RuntimeException ex) {
            getLogger().log(Level.SEVERE, "商店操作失败", ex);
            sender.sendMessage("§c商店暂时不可用。可重新打开商店查看余额和待领物品。");
        }
    }

    @EventHandler public void join(PlayerJoinEvent event) { initialize(event.getPlayer()); }

    private void upgradeStarterList() throws IOException, InvalidConfigurationException {
        Path file = getDataFolder().toPath().resolve("config.yml");
        var yaml = new YamlConfiguration();
        yaml.load(file.toFile());
        int generation = yaml.getInt("roster-generation");
        if (generation >= 6) return;
        if (yaml.contains("professions") && !yaml.isConfigurationSection("professions"))
            throw new IOException("config.yml 的 professions 必须是职业 ID 到设置的映射。");
        if (generation < 3 && yaml.getStringList("starter-professions").equals(List.of("zombie"))) {
            yaml.set("starter-professions", List.of("skeleton", "zombie", "creeper"));
        }
        var defaults = Objects.requireNonNull(getConfig().getDefaults());
        var additions = new LinkedHashSet<String>();
        if (generation < 3) additions.addAll(List.of("skeleton", "creeper", "elder_guardian", "warden"));
        var prices = Objects.requireNonNull(defaults.getConfigurationSection("lobby-roster-060"));
        additions.addAll(prices.getKeys(false));
        if (!yaml.contains("lobby-roster-060")) yaml.createSection("lobby-roster-060", prices.getValues(false));
        for (String id : additions) {
            String field = "professions." + id;
            if (!yaml.contains(field))
                yaml.createSection(field, Objects.requireNonNull(defaults.getConfigurationSection(field)).getValues(false));
        }
        yaml.set("roster-generation", 6);
        Path staged = Files.createTempFile(file.getParent(), ".roster-", ".yml");
        try {
            yaml.save(staged.toFile());
            try {
                Files.move(staged, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException ex) {
                Files.move(staged, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(staged);
        }
        reloadConfig();
    }

    private void initialize(Player player) {
        safe(player, () -> {
            for (String id : getConfig().getStringList("starter-professions")) {
                if (exists(id)) store.grantStarter(player.getUniqueId(), id);
            }
        });
        Bukkit.getScheduler().runTask(this, () -> {
            if (player.isOnline()) safe(player, () -> {
                String active = store.selectedProfession(player.getUniqueId());
                if (active != null && !active.isEmpty()) {
                    if (!canSelectHero(player, active)) selectHero(player, "");
                    else if (!wardrobe.restore(player, active)) applyLook(player, active);
                }
                claim(player);
            });
        });
    }

    @EventHandler public void click(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof ShopMenu menu)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player) || event.getRawSlot() < 0 || event.getRawSlot() >= 54) return;
        if (event.getClick() != ClickType.LEFT && event.getClick() != ClickType.RIGHT) return;
        int slot = event.getRawSlot();
        // Inventory transitions are deferred until the server has completed this inventory transaction.
        Bukkit.getScheduler().runTask(this, () -> {
            if (!player.isOnline() || player.getOpenInventory().getTopInventory().getHolder() != menu) return;
            if (menu.admin && !player.hasPermission(ADMIN)) { player.closeInventory(); return; }
            safe(player, () -> menu.click(slot));
        });
    }

    @EventHandler public void drag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof ShopMenu) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH) public void interact(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getHand() != EquipmentSlot.HAND
                || event.useInteractedBlock() == Event.Result.DENY || event.getClickedBlock() == null) return;
        Player p = event.getPlayer();
        safe(p, () -> {
            String id = entrances.get(location(event.getClickedBlock()));
            if (id == null) return;
            Shop shop = store.shop(id);
            if (shop == null || !shop.published()) return;
            event.setCancelled(true);
            listings(p, id, false, 0);
        });
    }

    private void bind(Block block, String shop) throws SQLException {
        String pos = location(block);
        store.bind(pos,shop); entrances.put(pos,shop);
    }

    private static String location(Block block) {
        return block.getWorld().getUID() + ":" + block.getX() + ":" + block.getY() + ":" + block.getZ();
    }

    @Override public boolean onCommand(CommandSender sender, Command command, String alias, String[] args) {
        safe(sender, () -> execute(sender, args));
        return true;
    }

    private void execute(CommandSender sender, String[] args) throws SQLException {
        String op = args.length == 0 ? "open" : args[0].toLowerCase(Locale.ROOT);
        if (op.equals("help")) { help(sender); return; }
        if (op.equals("credit")) {
            admin(sender);
            need(args, 3, "/mobshop credit <在线玩家> <正整数>");
            Player target = Bukkit.getPlayerExact(args[1]);
            if (target == null) throw bad("玩家未在线。");
            long value = amount(args[2]);
            if (!store.credit(target.getUniqueId(), value)) throw bad("添加后会超过余额上限。");
            target.sendMessage("§a收到 " + value + " 金币。余额 " + store.balance(target.getUniqueId()));
            sender.sendMessage("已给 " + target.getName() + " 发放 " + value + " 金币。");
            return;
        }
        if (op.equals("reload")) {
            admin(sender); reloadConfig(); for (Player p : Bukkit.getOnlinePlayers()) initialize(p);
            sender.sendMessage("已重新载入职业配置。"); return;
        }
        if (!(sender instanceof Player p)) throw bad("此操作需由游戏内的玩家执行。控制台可使用 help、credit 或 reload。");
        UUID uuid = p.getUniqueId();
        switch (op) {
            case "open" -> { if (args.length > 1) listings(p, args[1], false, 0); else shops(p, false, 0); }
            case "balance" -> p.sendMessage("金币余额 " + store.balance(uuid));
            case "mine" -> professions(p, 0);
            case "equip" -> { need(args, 2, "/mobshop equip <职业ID>"); equip(p, args[1]); }
            case "unequip" -> { selectHero(p, ""); p.sendMessage("已卸下职业。"); }
            case "skins" -> {
                String profession = args.length > 1 ? args[1] : store.equipped(uuid);
                if (profession.isEmpty()) throw bad("请先装备职业，或提供职业 ID。");
                skins(p, profession, 0);
            }
            case "claim" -> { if (!claim(p)) p.sendMessage("没有待领取的物品。"); }
            default -> { admin(p); manage(p, op, args); }
        }
    }

    private void manage(Player p, String op, String[] args) throws SQLException {
        switch (op) {
            case "edit" -> { if (args.length > 1) listings(p, args[1], true, 0); else shops(p, true, 0); }
            case "create" -> {
                need(args, 2, "/mobshop create <商店ID> [名称]");
                String id = id(args[1]);
                if (!store.createShop(id, join(args, 2, id))) throw bad("该商店 ID 已存在。");
                p.sendMessage("已创建草稿 " + id); listings(p, id, true, 0);
            }
            case "rename" -> {
                need(args, 3, "/mobshop rename <商店ID> <名称>"); requireShop(args[1]);
                store.rename(args[1], join(args, 2, args[1])); p.sendMessage("已更新商店名称。");
            }
            case "publish", "hide" -> {
                need(args, 2, "/mobshop " + op + " <商店ID>"); requireShop(args[1]);
                store.publish(args[1], op.equals("publish")); p.sendMessage("已更新商店营业状态。");
            }
            case "bind", "unbind" -> {
                Block block = p.getTargetBlockExact(6);
                if (block == null) throw bad("请看向六格内的商店入口方块。");
                if (op.equals("bind")) { need(args, 2, "/mobshop bind <商店ID>"); requireShop(args[1]); bind(block, args[1]); }
                else { String pos = location(block); store.unbind(pos); entrances.remove(pos); }
                p.sendMessage("已更新方块商店入口。");
            }
            case "class" -> {
                need(args, 3, "/mobshop class <职业ID> <名称>"); String id = id(args[1]);
                if (managedIds.contains(id)) throw bad("该职业由 MobCore 配置管理，请在职业编辑器中修改。");
                String base = "professions." + id;
                getConfig().set(base + ".name", join(args, 2, id));
                if (!getConfig().contains(base + ".icon")) getConfig().set(base + ".icon", "NAME_TAG");
                saveConfig(); p.sendMessage("已保存职业 " + id);
            }
            case "stock" -> stock(p, args);
            default -> help(p);
        }
    }

    private void stock(Player p, String[] args) throws SQLException {
        need(args, 5, "/mobshop stock <店ID> <商品ID> <item|profession|skin> <价格> [职业ID] [模型ID] [名称]");
        requireShop(args[1]);
        String sku = id(args[2]);
        Kind kind;
        try { kind = Kind.valueOf(args[3].toUpperCase(Locale.ROOT)); }
        catch (IllegalArgumentException ex) { throw bad("商品类型可选 item、profession、skin。"); }
        long price = amount(args[4]);
        String profession = "", model = "";
        if (kind != Kind.ITEM) {
            need(args, 6, "请在价格后提供职业 ID。");
            profession = args[5]; requireClass(profession);
        }
        if (kind == Kind.SKIN) {
            need(args, 7, "皮肤商品需要职业 ID 和对应的模型 ID。");
            model = args[6];
            if (!sellableSkin(profession, model)) throw bad("请选择已绑定该职业的额外模型。默认模型随职业免费，自身不可出售。");
        }
        int labelAt = kind == Kind.ITEM ? 5 : kind == Kind.PROFESSION ? 6 : 7;
        String fallback = kind == Kind.SKIN ? name(profession) + " · " + model : kind == Kind.PROFESSION ? name(profession) : sku;
        ItemStack item = hand(p);
        store.save(new Offer(args[1], sku, kind, profession, model, join(args,labelAt,fallback), price, item.serializeAsBytes()));
        p.sendMessage("已保存商品 " + sku + "，价格 " + price + " 金币。");
    }

    private void help(CommandSender sender) {
        sender.sendMessage("§6职业商店\n§f/mobshop [open [店ID]]  浏览商店\n/mobshop mine  我的职业和外观\n/mobshop equip <职业ID>  装备职业\n/mobshop unequip  卸下职业\n/mobshop skins [职业ID]  切换已购外观\n/mobshop balance 或 claim  查余额或领物品");
        if (sender.hasPermission(ADMIN)) sender.sendMessage("§6管理员（商品图标取主手物品）\n§f/mobshop edit [店ID]  管理界面\n/mobshop create lobby 大厅商店\n/mobshop class skeleton 骷髅\n/mobshop stock lobby bone profession 100 skeleton 骷髅职业\n/mobshop stock lobby skin1 skin 80 skeleton frost 冰霜骷髅\n/mobshop stock lobby bow item 20 长弓\n/mobshop publish lobby 或 hide lobby\n/mobshop rename lobby 大厅商店\n/mobshop bind lobby 或 unbind  看向入口方块\n/mobshop credit <在线玩家> 100\n/mobshop reload  重新读取 config.yml");
    }

    private static IllegalArgumentException bad(String msg) { return new IllegalArgumentException(msg); }
    private static void admin(CommandSender sender) { if (!sender.hasPermission(ADMIN)) throw bad("需要 mobshop.admin 权限。"); }
    private static void need(String[] args, int count, String usage) { if (args.length < count) throw bad(usage); }
    private static String id(String id) {
        if (!id.matches("[a-z0-9_-]{1,64}")) throw bad("ID 仅支持 1 至 64 位小写字母、数字、下划线和连字符。");
        return id;
    }
    private static long amount(String input) {
        try {
            long value = Long.parseLong(input);
            if (value >= 0 && value <= ShopStore.MAX_COINS) return value;
        } catch (NumberFormatException ignored) {}
        throw bad("金额必须是范围内的非负整数。");
    }
    private static String join(String[] args, int from, String fallback) {
        return args.length > from ? String.join(" ", Arrays.copyOfRange(args, from, args.length)) : fallback;
    }
    private static String fresh(String prefix) { return prefix + UUID.randomUUID().toString().substring(0, 8); }
    private static ItemStack hand(Player p) {
        ItemStack item = p.getInventory().getItemInMainHand().clone();
        if (item.getType().isAir()) throw bad("请先把要使用的物品拿在主手。");
        return item;
    }
    private boolean exists(String id) { return combatProfessions.containsKey(id) || (!managedIds.contains(id) && id.matches("[a-z0-9_-]{1,64}") && getConfig().isConfigurationSection("professions." + id)); }
    private void requireClass(String id) { if (!exists(id)) throw bad("职业不存在：" + id); }
    private String name(String id) { return property(id, "name", id); }
    private Set<String> professionIds() {
        ConfigurationSection section = getConfig().getConfigurationSection("professions");
        Set<String> known = new LinkedHashSet<>();
        if (section != null) known.addAll(section.getKeys(false));
        known.removeAll(managedIds);
        known.addAll(combatProfessions.keySet());
        return known;
    }
    private Material classIcon(String id) {
        Material material = Material.matchMaterial(property(id, "icon", "NAME_TAG"));
        return material == null || material.isAir() || !material.isItem() ? Material.NAME_TAG : material;
    }
    private Offer starterOffer(String profession, long price) {
        return new Offer("lobby",profession,Kind.PROFESSION,profession,"",name(profession),price,
                new ItemStack(classIcon(profession)).serializeAsBytes());
    }

    private boolean sellableSkin(String profession, String model) {
        List<String> models = wardrobe.models(profession);
        return !models.isEmpty() && !models.getFirst().equals(model) && models.contains(model);
    }

    private Shop requireShop(String id) throws SQLException {
        Shop shop = store.shop(id); if (shop == null) throw bad("商店不存在：" + id); return shop;
    }

    private void shops(Player p, boolean edit, int page) throws SQLException {
        ShopMenu menu = new ShopMenu(edit ? "商店管理" : "职业商店", edit);
        menu.page(store.shops(edit), page, (m, slot, shop) ->
                m.put(slot, icon(Material.CHEST, shop.title(), shop.id(), shop.published() ? "营业中" : "草稿"),
                        () -> listings(p, shop.id(), edit, 0)), n -> shops(p, edit, n));
        if (edit) menu.put(49, icon(Material.WRITABLE_BOOK, "新建商店", "生成一个未发布的空商店"), () -> {
            String id = fresh("shop_");
            if (!store.createShop(id, "新商店 " + id)) throw bad("ID 冲突，请重新创建。");
            listings(p, id, true, 0);
            p.sendMessage("商店 ID 为 " + id + "。可用 /mobshop rename " + id + " <名称> 改名。");
        });
        else {
            menu.put(48, icon(Material.ARMOR_STAND, "我的职业"), () -> professions(p, 0));
            menu.put(50, icon(Material.GOLD_INGOT, "余额 " + store.balance(p.getUniqueId()) + " 金币", "点击领取待发物品"), () -> {
                if (!claim(p)) p.sendMessage("没有待领取的物品。"); shops(p,false,page);
            });
        }
        menu.open(p);
    }

    private static String kindName(Kind kind) {
        return switch (kind) { case ITEM -> "实物道具"; case PROFESSION -> "永久职业"; case SKIN -> "职业外观"; };
    }
    private ItemStack offerIcon(Offer o) {
        return label(ItemStack.deserializeBytes(o.icon()), o.name(), kindName(o.kind()) + " · " + o.price() + " 金币");
    }

    private void listings(Player p, String id, boolean edit, int page) throws SQLException {
        Shop shop = requireShop(id);
        if (!edit && !shop.published()) throw bad("商店尚未营业。");
        ShopMenu menu = new ShopMenu((edit ? "编辑 · " : "") + shop.title(), edit);
        var visibleOffers = store.offers(id).stream().filter(o -> edit || publiclyListed(o)).toList();
        menu.page(visibleOffers, page, (m, slot, offer) -> m.put(slot, offerIcon(offer),
                () -> { if (edit) editOffer(p,offer,page); else confirm(p,offer,page); }), n -> listings(p,id,edit,n));
        menu.put(46, icon(Material.OAK_DOOR, "返回商店列表"), () -> shops(p,edit,0));
        if (edit) {
            menu.put(47, icon(Material.ITEM_FRAME, "添加手中道具", "复制手中整组物品，初始售价 10"), () -> {
                ItemStack hand = hand(p); String sku = fresh("item_");
                String title = hand.hasItemMeta() && hand.getItemMeta().hasDisplayName()
                        ? hand.getItemMeta().getDisplayName() : hand.getType().getKey().getKey();
                Offer offer = new Offer(id,sku,Kind.ITEM,"","",title,10,hand.serializeAsBytes());
                store.save(offer); editOffer(p,offer,page);
            });
            menu.put(48, icon(Material.NAME_TAG, "添加职业商品"), () -> addClass(p,id,page,0));
            menu.put(49, icon(Material.LEVER, shop.published() ? "暂停营业" : "发布商店", "店铺 ID " + id), () -> {
                store.publish(id,!requireShop(id).published()); listings(p,id,true,page);
            });
            menu.put(50, icon(Material.COMPASS, "绑定所看方块", "看向六格以内的商店入口，再打开本界面"), () -> {
                Block b = p.getTargetBlockExact(6); if (b == null) throw bad("请看向六格内的入口方块。");
                bind(b, id); p.sendMessage("已绑定到 " + id); p.closeInventory();
            });
        } else {
            menu.put(49, icon(Material.GOLD_INGOT, "余额 " + store.balance(p.getUniqueId()) + " 金币"),
                    () -> listings(p,id,false,page));
        }
        menu.open(p);
    }

    private void addClass(Player p, String shop, int returnPage, int page) throws SQLException {
        ShopMenu menu = new ShopMenu("选择要出售的职业", true);
        menu.page(professionIds().stream().filter(this::exists).sorted().toList(),page,(m,slot,profession) ->
                m.put(slot, icon(classIcon(profession),name(profession)), () -> {
                    requireClass(profession);
                    String sku = fresh("class_");
                    Offer offer = new Offer(shop,sku,Kind.PROFESSION,profession,"",name(profession),100,
                            new ItemStack(classIcon(profession)).serializeAsBytes());
                    store.save(offer); editOffer(p,offer,returnPage);
                }), n -> addClass(p,shop,returnPage,n));
        menu.put(49, icon(Material.OAK_DOOR,"返回"), () -> listings(p,shop,true,returnPage)); menu.open(p);
    }

    private Offer current(Offer shown) throws SQLException {
        Offer live = store.offer(shown.shop(),shown.id());
        if (live == null) throw bad("商品已下架。");
        return live;
    }

    private void editOffer(Player p, Offer shown, int returnPage) throws SQLException {
        Offer offer = current(shown);
        ShopMenu menu = new ShopMenu("商品编辑 · " + offer.id(),true);
        menu.put(13,offerIcon(offer), () -> p.sendMessage("商品 ID " + offer.id() + "，职业 " + offer.profession() + "，模型 " + offer.model()));
        int[] slots = {19,20,21,23,24,25};
        long[] amounts = {-100,-10,-1,1,10,100};
        for (int i = 0; i < slots.length; i++) {
            long delta = amounts[i];
            menu.put(slots[i],icon(delta > 0 ? Material.EMERALD : Material.REDSTONE,(delta > 0 ? "+" : "") + delta + " 金币"),() -> {
                Offer live = current(offer);
                long value = Math.clamp(live.price() + delta,0L,MAX_COINS);
                store.save(new Offer(live.shop(),live.id(),live.kind(),live.profession(),live.model(),live.name(),value,live.icon()));
                editOffer(p,live,returnPage);
            });
        }
        menu.put(31,icon(Material.ITEM_FRAME,"采用主手物品",offer.kind() == Kind.ITEM ? "替换实际发放的整组物品及图标" : "仅替换展示图标"),() -> {
            Offer live = current(offer);
            store.save(new Offer(live.shop(),live.id(),live.kind(),live.profession(),live.model(),live.name(),live.price(),hand(p).serializeAsBytes()));
            editOffer(p,live,returnPage);
        });
        menu.put(49,icon(Material.OAK_DOOR,"返回"),() -> listings(p,offer.shop(),true,returnPage));
        menu.put(52,icon(Material.BARRIER,"下架商品"),() -> {
            ShopMenu check = new ShopMenu("确认下架 " + offer.id(),true);
            check.put(20,icon(Material.RED_CONCRETE,"确认下架"),() -> {
                store.remove(offer.shop(),offer.id()); listings(p,offer.shop(),true,returnPage);
            });
            check.put(24,icon(Material.OAK_DOOR,"取消"),() -> editOffer(p,offer,returnPage)); check.open(p);
        });
        menu.open(p);
    }

    private void confirm(Player p, Offer offer, int page) throws SQLException {
        ShopMenu menu = new ShopMenu("确认购买",false);
        List<String> details = new ArrayList<>();
        details.add(kindName(offer.kind()) + " · " + offer.price() + " 金币");
        details.add("余额 " + store.balance(p.getUniqueId()) + " 金币");
        if (offer.kind() != Kind.ITEM) {
            details.add("职业 " + name(offer.profession()));
            details.add(property(offer.profession(), "description", ""));
        }
        if (offer.kind() == Kind.SKIN) details.add("专属模型 " + offer.model() + "，需先拥有该职业");
        menu.put(13,label(ItemStack.deserializeBytes(offer.icon()),offer.name(),details.toArray(String[]::new)),() -> {});
        menu.put(20,icon(Material.LIME_CONCRETE,"支付 " + offer.price() + " 金币"), () -> {
            p.closeInventory(); // One confirmation can commit at most once, including rapidly repeated clicks.
            if (!publiclyListed(offer)) throw bad("此商品已暂停销售。");
            if (offer.kind() != Kind.ITEM) requireClass(offer.profession());
            if (offer.kind() == Kind.SKIN && !sellableSkin(offer.profession(), offer.model()))
                throw bad("该职业外观当前不可用。");
            ShopStore.Result result = store.buy(p.getUniqueId(),offer);
            p.sendMessage(switch (result) {
                case BOUGHT -> "§a购买成功：" + offer.name();
                case OWNED -> "已经拥有该职业或外观。";
                case NO_PROFESSION -> "请先解锁对应职业。";
                case POOR -> "金币余额不足。";
                case UNAVAILABLE -> "商品已变更或商店已关闭，请重新确认。";
            });
            if (result == ShopStore.Result.BOUGHT && offer.kind() == Kind.ITEM) claim(p);
            Shop shop = store.shop(offer.shop());
            if (shop != null && shop.published()) listings(p,offer.shop(),false,page); else shops(p,false,0);
        });
        if (offer.kind() != Kind.ITEM) menu.put(31,icon(Material.SPYGLASS,"预览外观","在面前短暂展示，可在购买前查看"),() -> {
            p.closeInventory();
            if (!wardrobe.preview(p,offer.profession(),offer.model())) p.sendMessage("当前没有可以预览的职业外观。");
        });
        menu.put(24,icon(Material.OAK_DOOR,"取消"),() -> listings(p,offer.shop(),false,page)); menu.open(p);
    }

    private void professions(Player p, int page) throws SQLException {
        UUID uuid = p.getUniqueId(); String equipped = store.equipped(uuid);
        List<String> owned = new ArrayList<>();
        for (String id : professionIds()) if (exists(id) && store.hasClass(uuid,id)) owned.add(id);
        Collections.sort(owned);
        ShopMenu menu = new ShopMenu("我的职业",false);
        menu.page(owned,page,(m,slot,id) -> m.put(slot,icon(classIcon(id),name(id),
                property(id, "description", ""),id.equals(equipped) ? "当前职业 · 点击选外观" : "点击装备"),
                () -> {
                    if (id.equals(store.equipped(uuid))) skins(p,id,0);
                    else { equip(p,id); professions(p,page); }
                }), n -> professions(p,n));
        menu.put(49, icon(Material.CHEST,"返回商店"), () -> shops(p,false,0)); menu.open(p);
    }

    private void skins(Player p, String profession, int page) throws SQLException {
        requireClass(profession);
        UUID uuid = p.getUniqueId();
        if (!store.hasClass(uuid,profession)) throw bad("请先解锁该职业。");
        String selected = store.skin(uuid,profession);
        List<String> models = new ArrayList<>(); models.add("");
        List<String> bound = wardrobe.models(profession);
        for (int i = 1; i < bound.size(); i++)
            if (store.hasSkin(uuid,profession,bound.get(i))) models.add(bound.get(i));
        ShopMenu menu = new ShopMenu("选择外观 · " + name(profession),false);
        menu.page(models,page,(m,slot,model) -> m.put(slot,icon(model.isEmpty() ? classIcon(profession) : Material.LEATHER_CHESTPLATE,
                model.isEmpty() ? "职业默认外观" : model,model.equals(selected) ? "已选择" : "点击选择"),() -> {
            if (!model.isEmpty() && (!store.hasSkin(uuid,profession,model) || !wardrobe.models(profession).contains(model)))
                throw bad("该外观不可用。");
            store.selectSkin(uuid,profession,model);
            if (profession.equals(store.equipped(uuid))) applyLook(p,profession);
            p.sendMessage("已保存外观选择。"); skins(p,profession,page);
        }), n -> skins(p,profession,n));
        if (!bound.isEmpty()) {
            menu.put(47, icon(Material.SPYGLASS, "预览已选外观", "仅自己可见，持续 10 秒"), () -> {
                p.closeInventory();
                String choice = store.skin(uuid, profession);
                if (!wardrobe.preview(p, profession, choice) && !wardrobe.preview(p, profession, ""))
                    p.sendMessage("当前没有可以预览的职业外观。");
            });
        }
        menu.put(49,icon(Material.OAK_DOOR,"返回职业列表"),() -> professions(p,0)); menu.open(p);
    }

    private void equip(Player p, String id) throws SQLException {
        requireClass(id);
        if (!store.hasClass(p.getUniqueId(),id)) throw bad("尚未解锁该职业。");
        selectHero(p, id);
        p.sendMessage("§a已装备职业 " + name(id));
    }

    private void announceEquip(Player player, String id) {
        Bukkit.getPluginManager().callEvent(new ProfessionEquipEvent(player,id));
    }

    private void applyLook(Player p, String id) throws SQLException {
        String skin = store.skin(p.getUniqueId(),id);
        if (!skin.isEmpty() && wardrobe.equip(p,id,skin)) return;
        if (!wardrobe.equip(p,id,"")) wardrobe.clear(p);
    }

    // Persist the item and its receipt in the same player save before acknowledging the SQLite parcel.
    // A restart between those two writes retries the acknowledgement without issuing the stack twice.
    private boolean claim(Player p) throws SQLException {
        UUID uuid = p.getUniqueId();
        List<Parcel> pending = store.parcels(uuid);
        if (pending.isEmpty()) return false;
        int given = 0;
        long watermark = p.getPersistentDataContainer().getOrDefault(parcelWatermark,PersistentDataType.LONG,0L);
        long acknowledged = 0;
        for (Parcel parcel : pending) {
            if (parcel.id() > watermark) {
                int free = -1;
                ItemStack[] contents = p.getInventory().getStorageContents();
                for (int j = 0; j < contents.length; j++) if (contents[j] == null || contents[j].getType().isAir()) { free = j; break; }
                if (free < 0) { p.sendMessage("背包已满，腾出一个空格后输入 /mobshop claim 领取。"); break; }
                ItemStack stack = ItemStack.deserializeBytes(parcel.item());
                p.getInventory().setItem(free,stack);
                watermark = parcel.id();
                p.getPersistentDataContainer().set(parcelWatermark,PersistentDataType.LONG,watermark);
                given++;
            }
            acknowledged = parcel.id();
        }
        if (acknowledged > 0) {
            p.saveData();
            store.delivered(uuid,acknowledged);
        }
        if (given > 0) p.sendMessage("已领取 " + given + " 组物品。");
        return true;
    }
}
