package dev.mobarena.shop;

import java.nio.file.Path;
import java.sql.*;
import java.util.*;

final class ShopStore implements AutoCloseable {
    static final long MAX_COINS = 9_000_000_000_000_000L;
    enum Kind { ITEM, PROFESSION, SKIN }
    enum Result { BOUGHT, OWNED, NO_PROFESSION, POOR, UNAVAILABLE }
    record Shop(String id, String title, boolean published) {}
    record Offer(String shop, String id, Kind kind, String profession, String model,
                 String name, long price, byte[] icon) {}
    record Parcel(long id, byte[] item) {}

    private final Connection db;
    private final String identity;

    ShopStore(Path file) throws SQLException {
        db = DriverManager.getConnection("jdbc:sqlite:" + file.toAbsolutePath());
        try (Statement sql = db.createStatement()) {
            sql.execute("PRAGMA busy_timeout=3000");
            sql.execute("PRAGMA journal_mode=WAL");
            sql.execute("PRAGMA foreign_keys=ON");
            sql.execute("CREATE TABLE IF NOT EXISTS settings (id TEXT PRIMARY KEY)");
            sql.execute("CREATE TABLE IF NOT EXISTS shops (id TEXT PRIMARY KEY, title TEXT NOT NULL, published INTEGER NOT NULL DEFAULT 0)");
            sql.execute("""
                CREATE TABLE IF NOT EXISTS offers (
                  shop TEXT NOT NULL REFERENCES shops(id), id TEXT NOT NULL, kind TEXT NOT NULL, profession TEXT NOT NULL,
                  model TEXT NOT NULL, name TEXT NOT NULL, price INTEGER NOT NULL CHECK(price >= 0),
                  icon BLOB NOT NULL, PRIMARY KEY(shop,id))
                """);
            sql.execute("CREATE TABLE IF NOT EXISTS locations (location TEXT PRIMARY KEY, shop TEXT NOT NULL REFERENCES shops(id))");
            sql.execute("CREATE TABLE IF NOT EXISTS wallets (owner TEXT PRIMARY KEY, coins INTEGER NOT NULL CHECK(coins >= 0))");
            sql.execute("CREATE TABLE IF NOT EXISTS unlocks (owner TEXT NOT NULL, profession TEXT NOT NULL, model TEXT NOT NULL, PRIMARY KEY(owner,profession,model))");
            sql.execute("CREATE TABLE IF NOT EXISTS equips (owner TEXT PRIMARY KEY, profession TEXT NOT NULL)");
            sql.execute("CREATE TABLE IF NOT EXISTS skins (owner TEXT NOT NULL, profession TEXT NOT NULL, model TEXT NOT NULL, PRIMARY KEY(owner,profession))");
            sql.execute("CREATE TABLE IF NOT EXISTS parcels (id INTEGER PRIMARY KEY AUTOINCREMENT, owner TEXT NOT NULL, item BLOB NOT NULL)");
            sql.execute("CREATE INDEX IF NOT EXISTS parcels_owner ON parcels(owner,id)");
            update("INSERT INTO settings(id) SELECT ? WHERE NOT EXISTS (SELECT 1 FROM settings WHERE id LIKE 'instance-%')",
                    "instance-" + UUID.randomUUID());
            identity = string("SELECT id FROM settings WHERE id LIKE 'instance-%' LIMIT 1");
        } catch (SQLException ex) {
            db.close();
            throw ex;
        }
    }

    String identity() { return identity; }

    private PreparedStatement query(String sql, Object... args) throws SQLException {
        PreparedStatement statement = db.prepareStatement(sql);
        try {
            for (int i = 0; i < args.length; i++) statement.setObject(i + 1, args[i]);
            return statement;
        } catch (SQLException ex) {
            statement.close();
            throw ex;
        }
    }

    private int update(String sql, Object... args) throws SQLException {
        try (PreparedStatement statement = query(sql, args)) {
            return statement.executeUpdate();
        }
    }

    private String string(String sql, Object... args) throws SQLException {
        try (PreparedStatement statement = query(sql, args); ResultSet r = statement.executeQuery()) {
            return r.next() ? r.getString(1) : "";
        }
    }

    List<Shop> shops(boolean admin) throws SQLException {
        List<Shop> shops = new ArrayList<>();
        try (PreparedStatement s = query("SELECT id,title,published FROM shops WHERE (?=1 OR published=1) ORDER BY id", admin ? 1 : 0);
             ResultSet r = s.executeQuery()) {
            while (r.next()) shops.add(new Shop(r.getString(1), r.getString(2), r.getBoolean(3)));
        }
        return shops;
    }

    Shop shop(String id) throws SQLException {
        try (PreparedStatement s = query("SELECT id,title,published FROM shops WHERE id=?", id); ResultSet r = s.executeQuery()) {
            return r.next() ? new Shop(r.getString(1), r.getString(2), r.getBoolean(3)) : null;
        }
    }

    void seedLobby(List<Offer> defaults, List<Offer> oldHeroes, List<Offer> newHeroes) throws SQLException {
        db.setAutoCommit(false);
        try {
            if (update("INSERT OR IGNORE INTO settings VALUES ('lobby-v1')") == 1
                    && createShop("lobby", "大厅职业商店")) {
                for (Offer offer : defaults) save(offer);
                publish("lobby", true);
            }
            seedOffers("lobby-roster-030", oldHeroes);
            seedOffers("lobby-roster-060", newHeroes);
            db.commit();
        } catch (SQLException | RuntimeException ex) {
            db.rollback();
            throw ex;
        } finally {
            db.setAutoCommit(true);
        }
    }

    private void seedOffers(String marker, List<Offer> additions) throws SQLException {
        if (update("INSERT OR IGNORE INTO settings VALUES (?)", marker) == 0 || shop("lobby") == null) return;
        for (Offer hero : additions) {
            if (offer("lobby", hero.id()) == null) save(hero);
        }
    }

    boolean createShop(String id, String title) throws SQLException {
        return update("INSERT INTO shops(id,title) VALUES (?,?) ON CONFLICT(id) DO NOTHING", id, title) > 0;
    }

    void publish(String id, boolean published) throws SQLException {
        update("UPDATE shops SET published=? WHERE id=?", published ? 1 : 0, id);
    }

    void rename(String id, String title) throws SQLException {
        update("UPDATE shops SET title=? WHERE id=?", title, id);
    }

    void bind(String pos, String shop) throws SQLException {
        update("INSERT INTO locations VALUES (?,?) ON CONFLICT(location) DO UPDATE SET shop=excluded.shop", pos, shop);
    }

    Map<String,String> locations() throws SQLException {
        Map<String,String> result = new HashMap<>();
        try (PreparedStatement s = query("SELECT location,shop FROM locations"); ResultSet r = s.executeQuery()) {
            while (r.next()) result.put(r.getString(1),r.getString(2));
        }
        return result;
    }

    void unbind(String pos) throws SQLException { update("DELETE FROM locations WHERE location=?", pos); }

    private static Offer offer(ResultSet r) throws SQLException {
        return new Offer(r.getString("shop"), r.getString("id"), Kind.valueOf(r.getString("kind")),
                r.getString("profession"), r.getString("model"), r.getString("name"), r.getLong("price"), r.getBytes("icon"));
    }

    List<Offer> offers(String shop) throws SQLException {
        List<Offer> offers = new ArrayList<>();
        try (PreparedStatement s = query("SELECT * FROM offers WHERE shop=? ORDER BY rowid", shop); ResultSet r = s.executeQuery()) {
            while (r.next()) offers.add(offer(r));
        }
        return offers;
    }

    Offer offer(String shop, String id) throws SQLException {
        try (PreparedStatement s = query("SELECT * FROM offers WHERE shop=? AND id=?", shop, id); ResultSet r = s.executeQuery()) {
            return r.next() ? offer(r) : null;
        }
    }

    void save(Offer offer) throws SQLException {
        update("""
            INSERT INTO offers(shop,id,kind,profession,model,name,price,icon) VALUES (?,?,?,?,?,?,?,?)
            ON CONFLICT(shop,id) DO UPDATE SET kind=excluded.kind,profession=excluded.profession,model=excluded.model,
              name=excluded.name,price=excluded.price,icon=excluded.icon
            """, offer.shop, offer.id, offer.kind.name(), offer.profession, offer.model, offer.name, offer.price, offer.icon);
    }

    void remove(String shop, String id) throws SQLException { update("DELETE FROM offers WHERE shop=? AND id=?", shop, id); }

    long balance(UUID player) throws SQLException {
        String value = string("SELECT coins FROM wallets WHERE owner=?", player.toString());
        return value.isEmpty() ? 0 : Long.parseLong(value);
    }

    boolean credit(UUID player, long amount) throws SQLException {
        if (amount <= 0 || amount > MAX_COINS) throw new IllegalArgumentException("金额超出范围");
        return update("""
            INSERT INTO wallets VALUES (?,?) ON CONFLICT(owner) DO UPDATE SET coins=coins+excluded.coins
            WHERE coins<=?-excluded.coins
            """, player.toString(), amount, MAX_COINS) > 0;
    }

    private boolean owned(UUID player, String profession, String model) throws SQLException {
        return !string("SELECT 'yes' FROM unlocks WHERE owner=? AND profession=? AND model=?",
                player.toString(), profession, model).isEmpty();
    }

    boolean hasClass(UUID player, String profession) throws SQLException { return owned(player, profession, ""); }
    boolean hasSkin(UUID player, String profession, String model) throws SQLException { return owned(player, profession, model); }

    void grantStarter(UUID player, String id) throws SQLException {
        update("INSERT OR IGNORE INTO unlocks VALUES (?,?, '')", player.toString(), id);
    }

    // A missing row leaves standalone wardrobe selections alone. An explicit empty selection clears them.
    String selectedProfession(UUID player) throws SQLException {
        try (PreparedStatement s = query("SELECT profession FROM equips WHERE owner=?", player.toString());
             ResultSet rows = s.executeQuery()) {
            return rows.next() ? rows.getString(1) : null;
        }
    }

    String equipped(UUID player) throws SQLException { return Objects.toString(selectedProfession(player), ""); }
    String skin(UUID player, String profession) throws SQLException {
        return string("SELECT model FROM skins WHERE owner=? AND profession=?", player.toString(), profession);
    }
    void equip(UUID player, String profession) throws SQLException {
        update("INSERT INTO equips VALUES (?,?) ON CONFLICT(owner) DO UPDATE SET profession=excluded.profession", player.toString(), profession);
    }
    void selectSkin(UUID player, String profession, String model) throws SQLException {
        update("INSERT INTO skins VALUES (?,?,?) ON CONFLICT(owner,profession) DO UPDATE SET model=excluded.model", player.toString(), profession, model);
    }

    Result buy(UUID player, Offer viewed) throws SQLException {
        db.setAutoCommit(false);
        try {
            // Re-read on confirmation. A listing changed since preview needs a fresh confirmation.
            Shop shop = shop(viewed.shop);
            Offer live = offer(viewed.shop, viewed.id);
            Result result;
            if (shop == null || !shop.published || !sameOffer(viewed, live)) result = Result.UNAVAILABLE;
            else if (live.kind != Kind.ITEM && owned(player, live.profession, live.model)) result = Result.OWNED;
            else if (live.kind == Kind.SKIN && !hasClass(player, live.profession)) result = Result.NO_PROFESSION;
            else {
                if (live.price > 0 && update("UPDATE wallets SET coins=coins-? WHERE owner=? AND coins>=?",
                        live.price, player.toString(), live.price) != 1) result = Result.POOR;
                else {
                    if (live.kind == Kind.ITEM) {
                        update("INSERT INTO parcels(owner,item) VALUES (?,?)", player.toString(), live.icon);
                    } else {
                        update("INSERT INTO unlocks VALUES (?,?,?)", player.toString(), live.profession, live.model);
                    }
                    result = Result.BOUGHT;
                }
            }
            db.commit();
            return result;
        } catch (SQLException | RuntimeException ex) {
            db.rollback();
            throw ex;
        } finally {
            db.setAutoCommit(true);
        }
    }

    private static boolean sameOffer(Offer a, Offer b) {
        return b != null && a.kind == b.kind && a.profession.equals(b.profession) && a.model.equals(b.model)
                && a.name.equals(b.name) && a.price == b.price && Arrays.equals(a.icon, b.icon);
    }

    List<Parcel> parcels(UUID player) throws SQLException {
        List<Parcel> result = new ArrayList<>();
        try (PreparedStatement s = query("SELECT id,item FROM parcels WHERE owner=? ORDER BY id LIMIT 36", player.toString()); ResultSet r = s.executeQuery()) {
            while (r.next()) result.add(new Parcel(r.getLong(1), r.getBytes(2)));
        }
        return result;
    }

    void delivered(UUID player, long id) throws SQLException {
        update("DELETE FROM parcels WHERE owner=? AND id<=?", player.toString(), id);
    }

    @Override public void close() throws SQLException { db.close(); }
}
