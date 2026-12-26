package com.elfr8d.chichatuminecraft.db;

import com.elfr8d.chichatuminecraft.phone.WaypointIconPalette;

import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Embedded SQLite persistence manager (plugins/ChichaTuMinecraftCore/ctm.db).
 * Thread-safe synchronized wrapper suitable for a 5-10 player server.
 */
public final class DatabaseManager {

    private final File dbFile;
    private final Logger logger;
    private final Map<UUID, PlayerProfile> profileCache = new ConcurrentHashMap<>();
    private final Map<UUID, Map<String, JobData>> jobsCache = new ConcurrentHashMap<>();
    private Connection connection;

    public DatabaseManager(File dbFile, Logger logger) {
        this.dbFile = dbFile;
        this.logger = logger;
    }

    public synchronized void init() throws SQLException {
        File parent = dbFile.getParentFile();
        if (parent != null && !parent.exists()) {
            parent.mkdirs();
        }
        try {
            Class.forName("org.sqlite.JDBC");
        } catch (ClassNotFoundException e) {
            throw new SQLException("SQLite JDBC driver not found", e);
        }
        this.connection = DriverManager.getConnection("jdbc:sqlite:" + dbFile.getAbsolutePath());
        try (Statement st = connection.createStatement()) {
            st.execute("PRAGMA journal_mode=WAL;");
            st.execute("PRAGMA synchronous=NORMAL;");
            st.execute("PRAGMA foreign_keys=ON;");
            createSchema(st);
        }
    }

    private void createSchema(Statement st) throws SQLException {
        st.execute("""
            CREATE TABLE IF NOT EXISTS players (
                uuid TEXT PRIMARY KEY,
                name TEXT NOT NULL,
                rank_level INTEGER NOT NULL DEFAULT 0,
                rank_branch TEXT NOT NULL DEFAULT 'ANDINA',
                cucardas_extra_hp REAL NOT NULL DEFAULT 0.0,
                hud_card_enabled INTEGER NOT NULL DEFAULT 1,
                mining_pass_day TEXT DEFAULT '',
                guide_received INTEGER NOT NULL DEFAULT 0,
                cobalt_titanium_mined INTEGER NOT NULL DEFAULT 0,
                muki_kills INTEGER NOT NULL DEFAULT 0,
                tunche_kills INTEGER NOT NULL DEFAULT 0,
                amaru_kills INTEGER NOT NULL DEFAULT 0,
                mini_boss_kills INTEGER NOT NULL DEFAULT 0,
                daily_jobs_earned REAL NOT NULL DEFAULT 0.0,
                daily_sell_earned REAL NOT NULL DEFAULT 0.0,
                daily_reset_day TEXT DEFAULT ''
            );
            """);

        st.execute("""
            CREATE TABLE IF NOT EXISTS player_jobs (
                uuid TEXT NOT NULL,
                job_id TEXT NOT NULL,
                level INTEGER NOT NULL DEFAULT 0,
                xp REAL NOT NULL DEFAULT 0.0,
                actions_done INTEGER NOT NULL DEFAULT 0,
                PRIMARY KEY (uuid, job_id)
            );
            """);
        try {
            st.execute("ALTER TABLE player_jobs ADD COLUMN actions_done INTEGER NOT NULL DEFAULT 0;");
        } catch (SQLException ignored) {
            // Column already exists
        }
        ensureColumnExists(st, "player_jobs", "daily_earned", "REAL NOT NULL DEFAULT 0.0");
        ensureColumnExists(st, "player_jobs", "daily_reset_day", "TEXT NOT NULL DEFAULT ''");

        st.execute("""
            CREATE TABLE IF NOT EXISTS claims (
                region_id TEXT PRIMARY KEY,
                owner_uuid TEXT NOT NULL,
                world TEXT NOT NULL,
                block_id TEXT NOT NULL,
                x INTEGER NOT NULL,
                y INTEGER NOT NULL,
                z INTEGER NOT NULL,
                radius INTEGER NOT NULL,
                created_at INTEGER NOT NULL
            );
            """);

        st.execute("""
            CREATE TABLE IF NOT EXISTS graves (
                grave_id TEXT PRIMARY KEY,
                owner_uuid TEXT NOT NULL,
                owner_name TEXT NOT NULL,
                world TEXT NOT NULL,
                x INTEGER NOT NULL,
                y INTEGER NOT NULL,
                z INTEGER NOT NULL,
                created_at INTEGER NOT NULL,
                elapsed_ms INTEGER NOT NULL DEFAULT 0,
                items_base64 TEXT NOT NULL
            );
            """);
        ensureColumnExists(st, "graves", "elapsed_ms", "INTEGER NOT NULL DEFAULT 0");

        st.execute("""
            CREATE TABLE IF NOT EXISTS boss_cooldowns (
                boss_id TEXT PRIMARY KEY,
                last_spawn_ms INTEGER NOT NULL
            );
            """);

        st.execute("""
            CREATE TABLE IF NOT EXISTS pending_rewards (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                uuid TEXT NOT NULL,
                source TEXT NOT NULL,
                item_id TEXT NOT NULL,
                amount INTEGER NOT NULL,
                created_at INTEGER NOT NULL
            );
            """);

        st.execute("""
            CREATE TABLE IF NOT EXISTS daily_sell_volume (
                day_key TEXT NOT NULL,
                material TEXT NOT NULL,
                items_sold INTEGER NOT NULL DEFAULT 0,
                PRIMARY KEY (day_key, material)
            );
            """);

        st.execute("""
            CREATE TABLE IF NOT EXISTS shop_dynamic_prices (
                material TEXT PRIMARY KEY,
                multiplier REAL NOT NULL DEFAULT 1.0,
                pending_items INTEGER NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL DEFAULT 0
            );
            """);

        st.execute("""
            CREATE TABLE IF NOT EXISTS player_shop_dynamic_prices (
                uuid TEXT NOT NULL,
                material TEXT NOT NULL,
                multiplier REAL NOT NULL DEFAULT 1.0,
                pending_items INTEGER NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL DEFAULT 0,
                PRIMARY KEY (uuid, material)
            );
            """);
        st.execute("CREATE INDEX IF NOT EXISTS idx_player_shop_dyn_updated ON player_shop_dynamic_prices(updated_at);");

        st.execute("""
            CREATE TABLE IF NOT EXISTS server_kv (
                k TEXT PRIMARY KEY,
                v TEXT NOT NULL
            );
            """);

        // Phone system columns on players (safe idempotent ALTER TABLE)
        for (String alter : List.of(
            "ALTER TABLE players ADD COLUMN phone_wallpaper TEXT NOT NULL DEFAULT 'oscuro';",
            "ALTER TABLE players ADD COLUMN phone_layout TEXT NOT NULL DEFAULT 'narrow';",
            "ALTER TABLE players ADD COLUMN phone_notifications INTEGER NOT NULL DEFAULT 1;",
            "ALTER TABLE players ADD COLUMN cucardas_discovered INTEGER NOT NULL DEFAULT 0;",
            "ALTER TABLE players ADD COLUMN cached_soles REAL NOT NULL DEFAULT 0.0;",
            "ALTER TABLE players ADD COLUMN cosmetic_hat TEXT NOT NULL DEFAULT '';",
            "ALTER TABLE players ADD COLUMN cosmetic_aura TEXT NOT NULL DEFAULT '';"
        )) {
            try {
                st.execute(alter);
            } catch (SQLException ignored) {
                // Column already exists
            }
        }

        // Phone tables: Whasacarft, Crepy Bank (Yape), Habla Pe (X), Ubicatepe (Waypoints)
        st.execute("""
            CREATE TABLE IF NOT EXISTS phone_messages (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                sender_uuid TEXT NOT NULL,
                sender_name TEXT NOT NULL,
                recipient_uuid TEXT NOT NULL,
                recipient_name TEXT NOT NULL,
                body TEXT NOT NULL,
                created_at INTEGER NOT NULL,
                read_flag INTEGER NOT NULL DEFAULT 0
            );
            """);
        st.execute("CREATE INDEX IF NOT EXISTS idx_pm_pair ON phone_messages(sender_uuid, recipient_uuid, created_at);");
        st.execute("CREATE INDEX IF NOT EXISTS idx_pm_recip ON phone_messages(recipient_uuid, read_flag);");

        st.execute("""
            CREATE TABLE IF NOT EXISTS bank_transfers (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                sender_uuid TEXT NOT NULL,
                sender_name TEXT NOT NULL,
                recipient_uuid TEXT NOT NULL,
                recipient_name TEXT NOT NULL,
                amount REAL NOT NULL,
                note TEXT NOT NULL,
                created_at INTEGER NOT NULL
            );
            """);
        st.execute("CREATE INDEX IF NOT EXISTS idx_bt_users ON bank_transfers(sender_uuid, recipient_uuid, created_at);");

        st.execute("""
            CREATE TABLE IF NOT EXISTS phone_posts (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                author_uuid TEXT NOT NULL,
                author_name TEXT NOT NULL,
                hashtag TEXT NOT NULL,
                body TEXT NOT NULL,
                coords TEXT NOT NULL DEFAULT '',
                item_label TEXT NOT NULL DEFAULT '',
                created_at INTEGER NOT NULL
            );
            """);

        st.execute("""
            CREATE TABLE IF NOT EXISTS phone_waypoints (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                owner_uuid TEXT NOT NULL,
                name TEXT NOT NULL,
                category TEXT NOT NULL,
                world TEXT NOT NULL,
                x INTEGER NOT NULL,
                y INTEGER NOT NULL,
                z INTEGER NOT NULL,
                icon_material TEXT NOT NULL DEFAULT 'LODESTONE',
                created_at INTEGER NOT NULL
            );
            """);
        ensureColumnExists(st, "phone_waypoints", "icon_material", "TEXT NOT NULL DEFAULT 'LODESTONE'");
        st.execute("CREATE INDEX IF NOT EXISTS idx_pw_owner ON phone_waypoints(owner_uuid);");

        st.execute("""
            CREATE TABLE IF NOT EXISTS bounty_contracts (
                target_uuid TEXT PRIMARY KEY,
                target_name TEXT NOT NULL,
                issuer_uuid TEXT NOT NULL,
                accepted_by_uuid TEXT NOT NULL DEFAULT '',
                reward_soles REAL NOT NULL,
                elapsed_online_sec INTEGER NOT NULL DEFAULT 0,
                warned_2h INTEGER NOT NULL DEFAULT 0
            );
            """);

        st.execute("""
            CREATE TABLE IF NOT EXISTS offline_payouts (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                uuid TEXT NOT NULL,
                amount REAL NOT NULL,
                reason TEXT NOT NULL,
                created_at INTEGER NOT NULL
            );
            """);
        st.execute("CREATE INDEX IF NOT EXISTS idx_op_uuid ON offline_payouts(uuid);");

        // ---- Mercado P2P (/mercado) ----
        st.execute("""
            CREATE TABLE IF NOT EXISTS market_orders (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                order_type TEXT NOT NULL,
                status TEXT NOT NULL DEFAULT 'ACTIVE',
                seller_uuid TEXT NOT NULL,
                seller_name TEXT NOT NULL,
                buyer_uuid TEXT NOT NULL DEFAULT '',
                buyer_name TEXT NOT NULL DEFAULT '',
                item_id TEXT NOT NULL,
                category TEXT NOT NULL DEFAULT 'MISC',
                item_bytes_b64 TEXT NOT NULL DEFAULT '',
                qty_total INTEGER NOT NULL DEFAULT 1,
                qty_remaining INTEGER NOT NULL DEFAULT 1,
                unit_price REAL NOT NULL,
                tax_rate REAL NOT NULL DEFAULT 0.08,
                escrow_soles REAL NOT NULL DEFAULT 0.0,
                created_at INTEGER NOT NULL,
                expires_at INTEGER NOT NULL,
                target_uuid TEXT,
                target_name TEXT
            );
            """);
        ensureColumnExists(st, "market_orders", "target_uuid", "TEXT");
        ensureColumnExists(st, "market_orders", "target_name", "TEXT");
        st.execute("CREATE INDEX IF NOT EXISTS idx_market_active ON market_orders(status, order_type, expires_at);");
        st.execute("CREATE INDEX IF NOT EXISTS idx_market_seller ON market_orders(seller_uuid, status);");
        st.execute("CREATE INDEX IF NOT EXISTS idx_market_target ON market_orders(target_uuid, status);");

        // Fase 1: pending_rewards soporta item serializado (reclamo parcial seguro sin truncar a 64)
        try {
            st.execute("ALTER TABLE pending_rewards ADD COLUMN item_bytes_b64 TEXT NOT NULL DEFAULT '';");
        } catch (SQLException ignored) {
            // Column already exists
        }

        // La Tinka Chicha: aportes semanales y boletos extra por jugador
        st.execute("""
            CREATE TABLE IF NOT EXISTS tinka_entries (
                uuid TEXT PRIMARY KEY,
                name TEXT NOT NULL,
                weekly_contrib REAL NOT NULL DEFAULT 0.0,
                extra_tickets INTEGER NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL
            );
            """);

        // ---- Fase 4B: App Ruleta / Pozo Acumulado ----
        st.execute("""
            CREATE TABLE IF NOT EXISTS roulette_rounds (
                round_id TEXT PRIMARY KEY,
                status TEXT NOT NULL DEFAULT 'OPEN',
                base_prize_key TEXT NOT NULL DEFAULT '',
                base_prize_label TEXT NOT NULL DEFAULT '',
                winner_uuid TEXT NOT NULL DEFAULT '',
                winner_name TEXT NOT NULL DEFAULT '',
                total_pot REAL NOT NULL DEFAULT 0.0,
                payout_amount REAL NOT NULL DEFAULT 0.0,
                created_at INTEGER NOT NULL DEFAULT 0,
                resolved_at INTEGER NOT NULL DEFAULT 0
            );
            """);
        st.execute("""
            CREATE TABLE IF NOT EXISTS roulette_entries (
                round_id TEXT NOT NULL,
                player_uuid TEXT NOT NULL,
                player_name TEXT NOT NULL,
                amount REAL NOT NULL DEFAULT 0.0,
                updated_at INTEGER NOT NULL DEFAULT 0,
                PRIMARY KEY (round_id, player_uuid)
            );
            """);
        st.execute("CREATE INDEX IF NOT EXISTS idx_roulette_rounds_status ON roulette_rounds(status);");
        st.execute("CREATE INDEX IF NOT EXISTS idx_roulette_entries_round ON roulette_entries(round_id);");

        // ---- Genética Botánica (Bloque B1) ----
        st.execute("""
            CREATE TABLE IF NOT EXISTS botany_crops (
                world TEXT NOT NULL,
                x INTEGER NOT NULL,
                y INTEGER NOT NULL,
                z INTEGER NOT NULL,
                breeder_uuid TEXT NOT NULL DEFAULT '',
                planter_uuid TEXT NOT NULL DEFAULT '',
                corrupted INTEGER NOT NULL DEFAULT 0,
                genome_json TEXT NOT NULL,
                stage INTEGER NOT NULL DEFAULT 0,
                planted_at INTEGER NOT NULL DEFAULT 0,
                next_stage_at INTEGER NOT NULL DEFAULT 0,
                PRIMARY KEY (world, x, y, z)
            );
            """);
        st.execute("CREATE INDEX IF NOT EXISTS idx_botany_crops_planter ON botany_crops(planter_uuid);");
        st.execute("CREATE INDEX IF NOT EXISTS idx_botany_crops_next_stage ON botany_crops(stage, next_stage_at);");
        st.execute("""
            CREATE TABLE IF NOT EXISTS botany_player_state (
                uuid TEXT PRIMARY KEY,
                active_until INTEGER NOT NULL DEFAULT 0,
                crash_until INTEGER NOT NULL DEFAULT 0,
                tolerance_until INTEGER NOT NULL DEFAULT 0,
                active_payload TEXT NOT NULL DEFAULT '',
                crash_payload TEXT NOT NULL DEFAULT ''
            );
            """);

        // ---- Encargos Diarios de Herrero ----
        st.execute("""
            CREATE TABLE IF NOT EXISTS blacksmith_commission_claims (
                day_key TEXT NOT NULL,
                uuid TEXT NOT NULL,
                slot_index INTEGER NOT NULL,
                commission_id TEXT NOT NULL DEFAULT '',
                reward_soles REAL NOT NULL DEFAULT 0.0,
                durability_ratio REAL NOT NULL DEFAULT 1.0,
                completed_at INTEGER NOT NULL DEFAULT 0,
                PRIMARY KEY (day_key, uuid, slot_index)
            );
            """);
        st.execute("CREATE INDEX IF NOT EXISTS idx_bs_comm_claims_player ON blacksmith_commission_claims(uuid, day_key);");

        // Idempotent Block 5A migration: retire legacy 'explorer' job cleanly and refund 1,000 S/
        migrateLegacyExplorerJobs(st);
    }

    public static final double LEGACY_EXPLORER_REFUND_SOLES = 1000.0;
    public static final String LEGACY_EXPLORER_REFUND_REASON = "Reembolso por retiro de oficio Explorador (ahora Herrero)";

    /**
     * Idempotent migration for Block 5A: removes retired 'explorer' rows from player_jobs
     * without transferring XP or levels into 'blacksmith', and queues a 1,000 S/ refund in
     * {@code offline_payouts} for each affected player with Explorer level &gt; 0.
     *
     * @return number of legacy explorer rows removed (0 on subsequent runs)
     */
    public synchronized int migrateLegacyExplorerJobs() throws SQLException {
        try (Statement st = getConnection().createStatement()) {
            return migrateLegacyExplorerJobs(st);
        }
    }

    private int migrateLegacyExplorerJobs(Statement st) throws SQLException {
        List<String> refundUuids = new ArrayList<>();
        try (ResultSet rs = st.executeQuery(
            "SELECT DISTINCT uuid FROM player_jobs WHERE job_id = 'explorer' AND level > 0")) {
            while (rs.next()) {
                String uid = rs.getString(1);
                if (uid != null && !uid.isBlank()) {
                    refundUuids.add(uid);
                }
            }
        }
        int removed = st.executeUpdate("DELETE FROM player_jobs WHERE job_id = 'explorer'");
        if (!refundUuids.isEmpty()) {
            long now = System.currentTimeMillis();
            try (PreparedStatement ps = getConnection().prepareStatement(
                "INSERT INTO offline_payouts(uuid, amount, reason, created_at) VALUES(?,?,?,?)")) {
                for (String uid : refundUuids) {
                    ps.setString(1, uid);
                    ps.setDouble(2, LEGACY_EXPLORER_REFUND_SOLES);
                    ps.setString(3, LEGACY_EXPLORER_REFUND_REASON);
                    ps.setLong(4, now);
                    ps.addBatch();
                }
                ps.executeBatch();
            }
        }
        if (removed > 0) {
            jobsCache.clear();
            logger.info("Migrated " + removed + " legacy 'explorer' job row(s): reset cleanly for 'blacksmith' (refunded "
                + refundUuids.size() + " player(s) with 1,000 S/).");
        }
        return removed;
    }

    private void ensureColumnExists(Statement st, String table, String column, String columnDef) throws SQLException {
        boolean exists = false;
        try (ResultSet rs = st.executeQuery("PRAGMA table_info(" + table + ");")) {
            while (rs.next()) {
                if (column.equalsIgnoreCase(rs.getString("name"))) {
                    exists = true;
                    break;
                }
            }
        }
        if (!exists) {
            st.execute("ALTER TABLE " + table + " ADD COLUMN " + column + " " + columnDef + ";");
        }
    }

    public synchronized Connection getConnection() throws SQLException {
        if (connection == null || connection.isClosed()) {
            init();
        }
        return connection;
    }

    public synchronized void close() {
        if (connection != null) {
            try {
                connection.close();
            } catch (SQLException e) {
                logger.log(Level.WARNING, "Error closing SQLite connection", e);
            }
            connection = null;
        }
    }

    // ---- Server Key-Value Helpers ----

    public synchronized void setKv(String key, String value) {
        String sql = "INSERT INTO server_kv(k, v) VALUES(?, ?) ON CONFLICT(k) DO UPDATE SET v = excluded.v";
        try (PreparedStatement ps = getConnection().prepareStatement(sql)) {
            ps.setString(1, key);
            ps.setString(2, value);
            ps.executeUpdate();
        } catch (SQLException e) {
            logger.log(Level.WARNING, "Failed to write server_kv " + key, e);
        }
    }

    public synchronized Optional<String> getKv(String key) {
        String sql = "SELECT v FROM server_kv WHERE k = ?";
        try (PreparedStatement ps = getConnection().prepareStatement(sql)) {
            ps.setString(1, key);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.ofNullable(rs.getString(1));
                }
            }
        } catch (SQLException e) {
            logger.log(Level.WARNING, "Failed to read server_kv " + key, e);
        }
        return Optional.empty();
    }

    // ---- Player Record Helpers ----

    public void evictPlayerCache(UUID uuid) {
        if (uuid == null) return;
        profileCache.remove(uuid);
        jobsCache.remove(uuid);
    }

    public synchronized void ensurePlayer(UUID uuid, String name) {
        String sql = """
            INSERT INTO players(uuid, name) VALUES(?, ?)
            ON CONFLICT(uuid) DO UPDATE SET name = excluded.name
            """;
        try (PreparedStatement ps = getConnection().prepareStatement(sql)) {
            ps.setString(1, uuid.toString());
            ps.setString(2, name);
            ps.executeUpdate();
            profileCache.remove(uuid);
        } catch (SQLException e) {
            logger.log(Level.WARNING, "Failed to ensurePlayer " + uuid, e);
        }
    }

    public synchronized PlayerProfile getPlayerProfile(UUID uuid) {
        PlayerProfile cached = profileCache.get(uuid);
        if (cached != null) {
            return cached;
        }
        String sql = "SELECT * FROM players WHERE uuid = ?";
        try (PreparedStatement ps = getConnection().prepareStatement(sql)) {
            ps.setString(1, uuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    PlayerProfile prof = new PlayerProfile(
                        uuid,
                        rs.getString("name"),
                        rs.getInt("rank_level"),
                        rs.getString("rank_branch"),
                        rs.getDouble("cucardas_extra_hp"),
                        rs.getInt("hud_card_enabled") == 1,
                        rs.getString("mining_pass_day"),
                        rs.getInt("guide_received") == 1,
                        rs.getInt("cobalt_titanium_mined"),
                        rs.getInt("muki_kills"),
                        rs.getInt("tunche_kills"),
                        rs.getInt("amaru_kills"),
                        rs.getInt("mini_boss_kills"),
                        rs.getDouble("daily_jobs_earned"),
                        rs.getDouble("daily_sell_earned"),
                        rs.getString("daily_reset_day")
                    );
                    profileCache.put(uuid, prof);
                    return prof;
                }
            }
        } catch (SQLException e) {
            logger.log(Level.WARNING, "Failed to read player profile " + uuid, e);
        }
        return new PlayerProfile(uuid, "Unknown", 0, "ANDINA", 0.0, true, "", false, 0, 0, 0, 0, 0, 0.0, 0.0, "");
    }

    public record PlayerIdentity(UUID uuid, String name) {}

    public synchronized Optional<PlayerIdentity> findPlayerByName(String name) {
        if (name == null || name.isBlank()) return Optional.empty();
        String sql = "SELECT uuid, name FROM players WHERE LOWER(name) = LOWER(?) LIMIT 1";
        try (PreparedStatement ps = getConnection().prepareStatement(sql)) {
            ps.setString(1, name.trim());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(new PlayerIdentity(UUID.fromString(rs.getString("uuid")), rs.getString("name")));
                }
            }
        } catch (SQLException e) {
            logger.log(Level.WARNING, "Failed to find player by name " + name, e);
        }
        return Optional.empty();
    }

    public synchronized void updatePlayerColumn(UUID uuid, String column, Object value) {
        String sql = "UPDATE players SET " + column + " = ? WHERE uuid = ?";
        try (PreparedStatement ps = getConnection().prepareStatement(sql)) {
            ps.setObject(1, value);
            ps.setString(2, uuid.toString());
            ps.executeUpdate();
            profileCache.remove(uuid);
        } catch (SQLException e) {
            logger.log(Level.WARNING, "Failed to update players." + column + " for " + uuid, e);
        }
    }

    public synchronized void incrementPlayerInt(UUID uuid, String column, int delta) {
        String sql = "UPDATE players SET " + column + " = " + column + " + ? WHERE uuid = ?";
        try (PreparedStatement ps = getConnection().prepareStatement(sql)) {
            ps.setInt(1, delta);
            ps.setString(2, uuid.toString());
            ps.executeUpdate();
            profileCache.remove(uuid);
        } catch (SQLException e) {
            logger.log(Level.WARNING, "Failed to increment players." + column, e);
        }
    }

    public synchronized void resetAllDailyCaps(String newDayKey) {
        try (PreparedStatement ps = getConnection().prepareStatement(
                "UPDATE players SET daily_jobs_earned = 0.0, daily_sell_earned = 0.0, daily_reset_day = ?, mining_pass_day = ''")) {
            ps.setString(1, newDayKey);
            ps.executeUpdate();
            profileCache.clear();
        } catch (SQLException e) {
            logger.log(Level.WARNING, "Failed to reset daily caps", e);
        }
        try (PreparedStatement ps = getConnection().prepareStatement(
                "UPDATE player_jobs SET daily_earned = 0.0, daily_reset_day = ?")) {
            ps.setString(1, newDayKey);
            ps.executeUpdate();
            jobsCache.clear();
        } catch (SQLException e) {
            logger.log(Level.WARNING, "Failed to reset per-job daily caps", e);
        }
        try (PreparedStatement ps = getConnection().prepareStatement("DELETE FROM daily_sell_volume WHERE day_key != ?")) {
            ps.setString(1, newDayKey);
            ps.executeUpdate();
        } catch (SQLException e) {
            logger.log(Level.WARNING, "Failed to clear old daily_sell_volume", e);
        }
    }

    // ---- Jobs ----

    public synchronized Map<String, JobData> getPlayerJobs(UUID uuid) {
        Map<String, JobData> cached = jobsCache.get(uuid);
        if (cached != null) {
            return new HashMap<>(cached);
        }
        Map<String, JobData> map = new HashMap<>();
        String sql = "SELECT job_id, level, xp, actions_done, daily_earned, daily_reset_day FROM player_jobs WHERE uuid = ?";
        try (PreparedStatement ps = getConnection().prepareStatement(sql)) {
            ps.setString(1, uuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String id = rs.getString("job_id");
                    String resetDay = rs.getString("daily_reset_day");
                    map.put(id, new JobData(
                        id,
                        rs.getInt("level"),
                        rs.getDouble("xp"),
                        rs.getInt("actions_done"),
                        rs.getDouble("daily_earned"),
                        resetDay != null ? resetDay : ""
                    ));
                }
            }
            jobsCache.put(uuid, new HashMap<>(map));
        } catch (SQLException e) {
            logger.log(Level.WARNING, "Failed to read player_jobs for " + uuid, e);
        }
        return map;
    }

    public synchronized void savePlayerJob(UUID uuid, String jobId, int level, double xp) {
        int existingActions = getPlayerJobs(uuid).getOrDefault(jobId, new JobData(jobId, 0, 0.0, 0)).actionsDone();
        savePlayerJob(uuid, jobId, level, xp, existingActions);
    }

    public synchronized void savePlayerJob(UUID uuid, String jobId, int level, double xp, int actionsDone) {
        String sql = """
            INSERT INTO player_jobs(uuid, job_id, level, xp, actions_done) VALUES(?, ?, ?, ?, ?)
            ON CONFLICT(uuid, job_id) DO UPDATE SET
                level = excluded.level,
                xp = excluded.xp,
                actions_done = excluded.actions_done
            """;
        try (PreparedStatement ps = getConnection().prepareStatement(sql)) {
            ps.setString(1, uuid.toString());
            ps.setString(2, jobId);
            ps.setInt(3, level);
            ps.setDouble(4, xp);
            ps.setInt(5, actionsDone);
            ps.executeUpdate();
            jobsCache.remove(uuid);
        } catch (SQLException e) {
            logger.log(Level.WARNING, "Failed to save player_job " + jobId, e);
        }
    }

    public synchronized void savePlayerJobDailyEarned(UUID uuid, String jobId, String dayKey, double dailyEarned) {
        String safeDay = dayKey != null ? dayKey : "";
        double safeAmt = Math.max(0.0, dailyEarned);
        String sql = """
            INSERT INTO player_jobs(uuid, job_id, level, xp, actions_done, daily_earned, daily_reset_day)
            VALUES(?, ?, 0, 0.0, 0, ?, ?)
            ON CONFLICT(uuid, job_id) DO UPDATE SET
                daily_earned = excluded.daily_earned,
                daily_reset_day = excluded.daily_reset_day
            """;
        try (PreparedStatement ps = getConnection().prepareStatement(sql)) {
            ps.setString(1, uuid.toString());
            ps.setString(2, jobId);
            ps.setDouble(3, safeAmt);
            ps.setString(4, safeDay);
            ps.executeUpdate();
            jobsCache.remove(uuid);
        } catch (SQLException e) {
            logger.log(Level.WARNING, "Failed to save per-job daily_earned for " + jobId, e);
        }
    }

    public synchronized void resetPlayerJobDailyEarned(UUID uuid, String newDayKey) {
        String sql = "UPDATE player_jobs SET daily_earned = 0.0, daily_reset_day = ? WHERE uuid = ?";
        try (PreparedStatement ps = getConnection().prepareStatement(sql)) {
            ps.setString(1, newDayKey != null ? newDayKey : "");
            ps.setString(2, uuid.toString());
            ps.executeUpdate();
            jobsCache.remove(uuid);
        } catch (SQLException e) {
            logger.log(Level.WARNING, "Failed to reset per-job daily_earned for " + uuid, e);
        }
    }

    // ---- Daily Sell Volume ----

    public synchronized int getDailySellVolume(String dayKey, String material) {
        String sql = "SELECT items_sold FROM daily_sell_volume WHERE day_key = ? AND material = ?";
        try (PreparedStatement ps = getConnection().prepareStatement(sql)) {
            ps.setString(1, dayKey);
            ps.setString(2, material);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return rs.getInt(1);
                }
            }
        } catch (SQLException e) {
            logger.log(Level.WARNING, "Failed to read daily_sell_volume", e);
        }
        return 0;
    }

    public synchronized int addDailySellVolume(String dayKey, String material, int count) {
        String sql = """
            INSERT INTO daily_sell_volume(day_key, material, items_sold) VALUES(?, ?, ?)
            ON CONFLICT(day_key, material) DO UPDATE SET items_sold = items_sold + excluded.items_sold
            """;
        try (PreparedStatement ps = getConnection().prepareStatement(sql)) {
            ps.setString(1, dayKey);
            ps.setString(2, material);
            ps.setInt(3, count);
            ps.executeUpdate();
        } catch (SQLException e) {
            logger.log(Level.WARNING, "Failed to update daily_sell_volume", e);
        }
        return getDailySellVolume(dayKey, material);
    }

    // ---- Shop Dynamic Prices (Persistent 24h Recovery) ----

    public synchronized Optional<DynamicPriceState> getDynamicPriceState(String material) {
        String sql = "SELECT material, multiplier, pending_items, updated_at FROM shop_dynamic_prices WHERE material = ?";
        try (PreparedStatement ps = getConnection().prepareStatement(sql)) {
            ps.setString(1, material);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(new DynamicPriceState(
                        rs.getString("material"),
                        rs.getDouble("multiplier"),
                        rs.getInt("pending_items"),
                        rs.getLong("updated_at")
                    ));
                }
            }
        } catch (SQLException e) {
            logger.log(Level.WARNING, "Failed to read shop_dynamic_prices for " + material, e);
        }
        return Optional.empty();
    }

    public synchronized List<DynamicPriceState> listDynamicPriceStates() {
        List<DynamicPriceState> out = new ArrayList<>();
        String sql = "SELECT material, multiplier, pending_items, updated_at FROM shop_dynamic_prices";
        try (PreparedStatement ps = getConnection().prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                out.add(new DynamicPriceState(
                    rs.getString("material"),
                    rs.getDouble("multiplier"),
                    rs.getInt("pending_items"),
                    rs.getLong("updated_at")
                ));
            }
        } catch (SQLException e) {
            logger.log(Level.WARNING, "Failed to list shop_dynamic_prices", e);
        }
        return out;
    }

    public synchronized void upsertDynamicPriceState(String material, double multiplier, int pendingItems, long updatedAt) {
        String sql = """
            INSERT INTO shop_dynamic_prices(material, multiplier, pending_items, updated_at) VALUES(?, ?, ?, ?)
            ON CONFLICT(material) DO UPDATE SET
                multiplier = excluded.multiplier,
                pending_items = excluded.pending_items,
                updated_at = excluded.updated_at
            """;
        try (PreparedStatement ps = getConnection().prepareStatement(sql)) {
            ps.setString(1, material);
            ps.setDouble(2, multiplier);
            ps.setInt(3, Math.max(0, pendingItems));
            ps.setLong(4, updatedAt);
            ps.executeUpdate();
        } catch (SQLException e) {
            logger.log(Level.WARNING, "Failed to upsert shop_dynamic_prices for " + material, e);
        }
    }

    // ---- Per-Player Shop Dynamic Prices ----

    public synchronized Optional<PlayerDynamicPriceState> getPlayerDynamicPriceState(UUID uuid, String material) {
        if (uuid == null || material == null || material.isBlank()) return Optional.empty();
        String sql = "SELECT uuid, material, multiplier, pending_items, updated_at FROM player_shop_dynamic_prices WHERE uuid = ? AND material = ?";
        try (PreparedStatement ps = getConnection().prepareStatement(sql)) {
            ps.setString(1, uuid.toString());
            ps.setString(2, material);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(new PlayerDynamicPriceState(
                        UUID.fromString(rs.getString("uuid")),
                        rs.getString("material"),
                        rs.getDouble("multiplier"),
                        rs.getInt("pending_items"),
                        rs.getLong("updated_at")
                    ));
                }
            }
        } catch (SQLException e) {
            logger.log(Level.WARNING, "Failed to read player_shop_dynamic_prices for " + uuid + "/" + material, e);
        }
        return Optional.empty();
    }

    public synchronized List<PlayerDynamicPriceState> listPlayerDynamicPriceStates() {
        List<PlayerDynamicPriceState> out = new ArrayList<>();
        String sql = "SELECT uuid, material, multiplier, pending_items, updated_at FROM player_shop_dynamic_prices";
        try (PreparedStatement ps = getConnection().prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                try {
                    out.add(new PlayerDynamicPriceState(
                        UUID.fromString(rs.getString("uuid")),
                        rs.getString("material"),
                        rs.getDouble("multiplier"),
                        rs.getInt("pending_items"),
                        rs.getLong("updated_at")
                    ));
                } catch (IllegalArgumentException ignored) {}
            }
        } catch (SQLException e) {
            logger.log(Level.WARNING, "Failed to list player_shop_dynamic_prices", e);
        }
        return out;
    }

    public synchronized void upsertPlayerDynamicPriceState(UUID uuid, String material, double multiplier, int pendingItems, long updatedAt) {
        if (uuid == null || material == null || material.isBlank()) return;
        String sql = """
            INSERT INTO player_shop_dynamic_prices(uuid, material, multiplier, pending_items, updated_at) VALUES(?, ?, ?, ?, ?)
            ON CONFLICT(uuid, material) DO UPDATE SET
                multiplier = excluded.multiplier,
                pending_items = excluded.pending_items,
                updated_at = excluded.updated_at
            """;
        try (PreparedStatement ps = getConnection().prepareStatement(sql)) {
            ps.setString(1, uuid.toString());
            ps.setString(2, material);
            ps.setDouble(3, multiplier);
            ps.setInt(4, Math.max(0, pendingItems));
            ps.setLong(5, updatedAt);
            ps.executeUpdate();
        } catch (SQLException e) {
            logger.log(Level.WARNING, "Failed to upsert player_shop_dynamic_prices for " + uuid + "/" + material, e);
        }
    }

    public synchronized void deletePlayerDynamicPriceState(UUID uuid, String material) {
        if (uuid == null || material == null || material.isBlank()) return;
        try (PreparedStatement ps = getConnection().prepareStatement(
                "DELETE FROM player_shop_dynamic_prices WHERE uuid = ? AND material = ?")) {
            ps.setString(1, uuid.toString());
            ps.setString(2, material);
            ps.executeUpdate();
        } catch (SQLException e) {
            logger.log(Level.WARNING, "Failed to delete player_shop_dynamic_prices for " + uuid + "/" + material, e);
        }
    }

    // ---- Blacksmith Daily Commissions ----

    public synchronized Set<Integer> getClaimedBlacksmithCommissionSlots(UUID uuid, String dayKey) {
        Set<Integer> out = new java.util.HashSet<>();
        if (uuid == null || dayKey == null || dayKey.isBlank()) return out;
        String sql = "SELECT slot_index FROM blacksmith_commission_claims WHERE day_key = ? AND uuid = ?";
        try (PreparedStatement ps = getConnection().prepareStatement(sql)) {
            ps.setString(1, dayKey);
            ps.setString(2, uuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(rs.getInt("slot_index"));
                }
            }
        } catch (SQLException e) {
            logger.log(Level.WARNING, "Failed to read blacksmith_commission_claims for " + uuid, e);
        }
        return out;
    }

    public synchronized boolean claimBlacksmithCommissionSlot(
        UUID uuid, String dayKey, int slotIndex, String commissionId, double rewardSoles, double durabilityRatio, long completedAt
    ) {
        if (uuid == null || dayKey == null || dayKey.isBlank()) return false;
        String sql = """
            INSERT OR IGNORE INTO blacksmith_commission_claims(
                day_key, uuid, slot_index, commission_id, reward_soles, durability_ratio, completed_at
            ) VALUES(?, ?, ?, ?, ?, ?, ?)
            """;
        try (PreparedStatement ps = getConnection().prepareStatement(sql)) {
            ps.setString(1, dayKey);
            ps.setString(2, uuid.toString());
            ps.setInt(3, slotIndex);
            ps.setString(4, commissionId != null ? commissionId : "");
            ps.setDouble(5, Math.max(0.0, rewardSoles));
            ps.setDouble(6, Math.max(0.0, Math.min(1.0, durabilityRatio)));
            ps.setLong(7, completedAt);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            logger.log(Level.WARNING, "Failed to insert blacksmith_commission_claims for " + uuid, e);
            return false;
        }
    }

    // ---- Claims ----

    public synchronized void saveClaim(ClaimRecord claim) {
        String sql = """
            INSERT OR REPLACE INTO claims(region_id, owner_uuid, world, block_id, x, y, z, radius, created_at)
            VALUES(?, ?, ?, ?, ?, ?, ?, ?, ?)
            """;
        try (PreparedStatement ps = getConnection().prepareStatement(sql)) {
            ps.setString(1, claim.regionId());
            ps.setString(2, claim.ownerUuid().toString());
            ps.setString(3, claim.world());
            ps.setString(4, claim.blockId());
            ps.setInt(5, claim.x());
            ps.setInt(6, claim.y());
            ps.setInt(7, claim.z());
            ps.setInt(8, claim.radius());
            ps.setLong(9, claim.createdAt());
            ps.executeUpdate();
        } catch (SQLException e) {
            logger.log(Level.WARNING, "Failed to save claim", e);
        }
    }

    public synchronized void deleteClaim(String regionId) {
        try (PreparedStatement ps = getConnection().prepareStatement("DELETE FROM claims WHERE region_id = ?")) {
            ps.setString(1, regionId);
            ps.executeUpdate();
        } catch (SQLException e) {
            logger.log(Level.WARNING, "Failed to delete claim " + regionId, e);
        }
    }

    public synchronized List<ClaimRecord> getClaimsByOwner(UUID owner) {
        List<ClaimRecord> list = new ArrayList<>();
        String sql = "SELECT * FROM claims WHERE owner_uuid = ?";
        try (PreparedStatement ps = getConnection().prepareStatement(sql)) {
            ps.setString(1, owner.toString());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(readClaim(rs));
                }
            }
        } catch (SQLException e) {
            logger.log(Level.WARNING, "Failed to list claims", e);
        }
        return list;
    }

    public synchronized Optional<ClaimRecord> getClaimAtBlock(String world, int x, int y, int z) {
        String sql = "SELECT * FROM claims WHERE world = ? AND x = ? AND y = ? AND z = ?";
        try (PreparedStatement ps = getConnection().prepareStatement(sql)) {
            ps.setString(1, world);
            ps.setInt(2, x);
            ps.setInt(3, y);
            ps.setInt(4, z);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(readClaim(rs));
                }
            }
        } catch (SQLException e) {
            logger.log(Level.WARNING, "Failed to read claim at block", e);
        }
        return Optional.empty();
    }

    public synchronized List<ClaimRecord> getAllClaims() {
        List<ClaimRecord> list = new ArrayList<>();
        try (Statement st = getConnection().createStatement();
             ResultSet rs = st.executeQuery("SELECT * FROM claims")) {
            while (rs.next()) {
                list.add(readClaim(rs));
            }
        } catch (SQLException e) {
            logger.log(Level.WARNING, "Failed to list all claims", e);
        }
        return list;
    }

    private ClaimRecord readClaim(ResultSet rs) throws SQLException {
        return new ClaimRecord(
            rs.getString("region_id"),
            UUID.fromString(rs.getString("owner_uuid")),
            rs.getString("world"),
            rs.getString("block_id"),
            rs.getInt("x"),
            rs.getInt("y"),
            rs.getInt("z"),
            rs.getInt("radius"),
            rs.getLong("created_at")
        );
    }

    // ---- Graves ----

    public synchronized void saveGrave(GraveRecord grave) {
        String sql = """
            INSERT OR REPLACE INTO graves(grave_id, owner_uuid, owner_name, world, x, y, z, created_at, elapsed_ms, items_base64)
            VALUES(?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """;
        try (PreparedStatement ps = getConnection().prepareStatement(sql)) {
            ps.setString(1, grave.graveId());
            ps.setString(2, grave.ownerUuid().toString());
            ps.setString(3, grave.ownerName());
            ps.setString(4, grave.world());
            ps.setInt(5, grave.x());
            ps.setInt(6, grave.y());
            ps.setInt(7, grave.z());
            ps.setLong(8, grave.createdAt());
            ps.setLong(9, Math.max(0L, grave.elapsedMs()));
            ps.setString(10, grave.itemsBase64());
            ps.executeUpdate();
        } catch (SQLException e) {
            logger.log(Level.WARNING, "Failed to save grave", e);
        }
    }

    public synchronized void updateGraveElapsedMs(String graveId, long elapsedMs) {
        String sql = "UPDATE graves SET elapsed_ms = ? WHERE grave_id = ?";
        try (PreparedStatement ps = getConnection().prepareStatement(sql)) {
            ps.setLong(1, Math.max(0L, elapsedMs));
            ps.setString(2, graveId);
            ps.executeUpdate();
        } catch (SQLException e) {
            logger.log(Level.WARNING, "Failed to update grave elapsed_ms", e);
        }
    }

    public synchronized void deleteGrave(String graveId) {
        try (PreparedStatement ps = getConnection().prepareStatement("DELETE FROM graves WHERE grave_id = ?")) {
            ps.setString(1, graveId);
            ps.executeUpdate();
        } catch (SQLException e) {
            logger.log(Level.WARNING, "Failed to delete grave", e);
        }
    }

    public synchronized int purgeGravesInWorld(String worldName) {
        try (PreparedStatement ps = getConnection().prepareStatement("DELETE FROM graves WHERE world = ?")) {
            ps.setString(1, worldName);
            return ps.executeUpdate();
        } catch (SQLException e) {
            logger.log(Level.WARNING, "Failed to purge graves in " + worldName, e);
            return 0;
        }
    }

    public synchronized List<GraveRecord> getAllGraves() {
        List<GraveRecord> list = new ArrayList<>();
        try (Statement st = getConnection().createStatement();
             ResultSet rs = st.executeQuery("SELECT * FROM graves")) {
            while (rs.next()) {
                list.add(new GraveRecord(
                    rs.getString("grave_id"),
                    UUID.fromString(rs.getString("owner_uuid")),
                    rs.getString("owner_name"),
                    rs.getString("world"),
                    rs.getInt("x"),
                    rs.getInt("y"),
                    rs.getInt("z"),
                    rs.getLong("created_at"),
                    Math.max(0L, rs.getLong("elapsed_ms")),
                    rs.getString("items_base64")
                ));
            }
        } catch (SQLException e) {
            logger.log(Level.WARNING, "Failed to load graves", e);
        }
        return list;
    }

    // ---- Boss Cooldowns ----

    public synchronized long getBossLastSpawnMs(String bossId) {
        String sql = "SELECT last_spawn_ms FROM boss_cooldowns WHERE boss_id = ?";
        try (PreparedStatement ps = getConnection().prepareStatement(sql)) {
            ps.setString(1, bossId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return rs.getLong(1);
                }
            }
        } catch (SQLException e) {
            logger.log(Level.WARNING, "Failed to read boss cooldown " + bossId, e);
        }
        return 0L;
    }

    public synchronized void setBossLastSpawnMs(String bossId, long tsMs) {
        String sql = """
            INSERT INTO boss_cooldowns(boss_id, last_spawn_ms) VALUES(?, ?)
            ON CONFLICT(boss_id) DO UPDATE SET last_spawn_ms = excluded.last_spawn_ms
            """;
        try (PreparedStatement ps = getConnection().prepareStatement(sql)) {
            ps.setString(1, bossId);
            ps.setLong(2, tsMs);
            ps.executeUpdate();
        } catch (SQLException e) {
            logger.log(Level.WARNING, "Failed to save boss cooldown " + bossId, e);
        }
    }

    // ---- Pending Rewards (/recompensas) ----

    public synchronized void addPendingReward(UUID uuid, String source, String itemId, int amount) {
        addPendingReward(uuid, source, itemId, amount, "");
    }

    public synchronized void addPendingReward(UUID uuid, String source, String itemId, int amount, String itemBytesB64) {
        String sql = "INSERT INTO pending_rewards(uuid, source, item_id, amount, item_bytes_b64, created_at) VALUES(?, ?, ?, ?, ?, ?)";
        try (PreparedStatement ps = getConnection().prepareStatement(sql)) {
            ps.setString(1, uuid.toString());
            ps.setString(2, source);
            ps.setString(3, itemId);
            ps.setInt(4, amount);
            ps.setString(5, itemBytesB64 == null ? "" : itemBytesB64);
            ps.setLong(6, System.currentTimeMillis());
            ps.executeUpdate();
        } catch (SQLException e) {
            logger.log(Level.WARNING, "Failed to add pending reward", e);
        }
    }

    public synchronized List<RewardRecord> getPendingRewards(UUID uuid) {
        List<RewardRecord> list = new ArrayList<>();
        String sql = "SELECT * FROM pending_rewards WHERE uuid = ? ORDER BY id ASC";
        try (PreparedStatement ps = getConnection().prepareStatement(sql)) {
            ps.setString(1, uuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(new RewardRecord(
                        rs.getInt("id"),
                        uuid,
                        rs.getString("source"),
                        rs.getString("item_id"),
                        rs.getInt("amount"),
                        rs.getString("item_bytes_b64"),
                        rs.getLong("created_at")
                    ));
                }
            }
        } catch (SQLException e) {
            logger.log(Level.WARNING, "Failed to list pending rewards", e);
        }
        return list;
    }

    public synchronized boolean deletePendingReward(int id, UUID ownerUuid) {
        try (PreparedStatement ps = getConnection().prepareStatement("DELETE FROM pending_rewards WHERE id = ? AND uuid = ?")) {
            ps.setInt(1, id);
            ps.setString(2, ownerUuid.toString());
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            logger.log(Level.WARNING, "Failed to delete pending reward " + id, e);
            return false;
        }
    }

    public synchronized void deletePendingReward(int id) {
        try (PreparedStatement ps = getConnection().prepareStatement("DELETE FROM pending_rewards WHERE id = ?")) {
            ps.setInt(1, id);
            ps.executeUpdate();
        } catch (SQLException e) {
            logger.log(Level.WARNING, "Failed to delete pending reward " + id, e);
        }
    }

    // ---- Bounties & Offline Payouts ----

    public record BountyRecord(UUID targetUuid, String targetName, UUID issuerUuid, String acceptedByUuid,
                               double rewardSoles, long elapsedOnlineSec, boolean warned2h) {}

    public record OfflinePayoutRecord(int id, UUID uuid, double amount, String reason) {}

    public synchronized void saveBounty(UUID targetUuid, String targetName, UUID issuerUuid, UUID acceptedByUuid,
                                        double rewardSoles, long elapsedOnlineSec, boolean warned2h) {
        String sql = """
            INSERT INTO bounty_contracts(target_uuid, target_name, issuer_uuid, accepted_by_uuid, reward_soles, elapsed_online_sec, warned_2h)
            VALUES(?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT(target_uuid) DO UPDATE SET
                accepted_by_uuid = excluded.accepted_by_uuid,
                elapsed_online_sec = excluded.elapsed_online_sec,
                warned_2h = excluded.warned_2h
            """;
        try (PreparedStatement ps = getConnection().prepareStatement(sql)) {
            ps.setString(1, targetUuid.toString());
            ps.setString(2, targetName);
            ps.setString(3, issuerUuid.toString());
            ps.setString(4, acceptedByUuid == null ? "" : acceptedByUuid.toString());
            ps.setDouble(5, rewardSoles);
            ps.setLong(6, elapsedOnlineSec);
            ps.setInt(7, warned2h ? 1 : 0);
            ps.executeUpdate();
        } catch (SQLException e) {
            logger.log(Level.WARNING, "Failed to save bounty " + targetUuid, e);
        }
    }

    public synchronized List<BountyRecord> getAllBounties() {
        List<BountyRecord> list = new ArrayList<>();
        try (Statement st = getConnection().createStatement();
             ResultSet rs = st.executeQuery("SELECT * FROM bounty_contracts")) {
            while (rs.next()) {
                list.add(new BountyRecord(
                    UUID.fromString(rs.getString("target_uuid")),
                    rs.getString("target_name"),
                    UUID.fromString(rs.getString("issuer_uuid")),
                    rs.getString("accepted_by_uuid"),
                    rs.getDouble("reward_soles"),
                    rs.getLong("elapsed_online_sec"),
                    rs.getInt("warned_2h") == 1
                ));
            }
        } catch (SQLException e) {
            logger.log(Level.WARNING, "Failed to load bounty_contracts", e);
        }
        return list;
    }

    public synchronized void deleteBounty(UUID targetUuid) {
        try (PreparedStatement ps = getConnection().prepareStatement("DELETE FROM bounty_contracts WHERE target_uuid = ?")) {
            ps.setString(1, targetUuid.toString());
            ps.executeUpdate();
        } catch (SQLException e) {
            logger.log(Level.WARNING, "Failed to delete bounty " + targetUuid, e);
        }
    }

    public synchronized void addOfflinePayout(UUID uuid, double amount, String reason) {
        if (amount <= 0) return;
        String sql = "INSERT INTO offline_payouts(uuid, amount, reason, created_at) VALUES(?, ?, ?, ?)";
        try (PreparedStatement ps = getConnection().prepareStatement(sql)) {
            ps.setString(1, uuid.toString());
            ps.setDouble(2, amount);
            ps.setString(3, reason);
            ps.setLong(4, System.currentTimeMillis());
            ps.executeUpdate();
        } catch (SQLException e) {
            logger.log(Level.WARNING, "Failed to add offline payout", e);
        }
    }

    public synchronized List<OfflinePayoutRecord> claimOfflinePayouts(UUID uuid) {
        List<OfflinePayoutRecord> list = new ArrayList<>();
        String sel = "SELECT id, amount, reason FROM offline_payouts WHERE uuid = ? ORDER BY id ASC";
        try (PreparedStatement ps = getConnection().prepareStatement(sel)) {
            ps.setString(1, uuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(new OfflinePayoutRecord(rs.getInt("id"), uuid, rs.getDouble("amount"), rs.getString("reason")));
                }
            }
            if (!list.isEmpty()) {
                try (PreparedStatement del = getConnection().prepareStatement("DELETE FROM offline_payouts WHERE uuid = ?")) {
                    del.setString(1, uuid.toString());
                    del.executeUpdate();
                }
            }
        } catch (SQLException e) {
            logger.log(Level.WARNING, "Failed to claim offline payouts for " + uuid, e);
        }
        return list;
    }

    // ---- Phone Settings, Whasacarft, Crepy Bank, Habla Pe, Ubicatepe ----

    public synchronized String getPhoneWallpaper(UUID uuid) {
        try (PreparedStatement ps = getConnection().prepareStatement("SELECT phone_wallpaper FROM players WHERE uuid = ?")) {
            ps.setString(1, uuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    String w = rs.getString(1);
                    if (w != null && !w.isBlank()) return w;
                }
            }
        } catch (SQLException ignored) {}
        return "oscuro";
    }

    public synchronized String getPhoneLayout(UUID uuid) {
        try (PreparedStatement ps = getConnection().prepareStatement("SELECT phone_layout FROM players WHERE uuid = ?")) {
            ps.setString(1, uuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    String mode = rs.getString(1);
                    if ("wide".equalsIgnoreCase(mode) || "narrow".equalsIgnoreCase(mode)) {
                        return mode.toLowerCase();
                    }
                }
            }
        } catch (SQLException ignored) {}
        return "narrow";
    }

    public synchronized boolean isPhoneNotificationsEnabled(UUID uuid) {
        try (PreparedStatement ps = getConnection().prepareStatement("SELECT phone_notifications FROM players WHERE uuid = ?")) {
            ps.setString(1, uuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return rs.getInt(1) == 1;
            }
        } catch (SQLException ignored) {}
        return true;
    }

    public synchronized boolean isCucardasDiscovered(UUID uuid) {
        try (PreparedStatement ps = getConnection().prepareStatement("SELECT cucardas_discovered FROM players WHERE uuid = ?")) {
            ps.setString(1, uuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return rs.getInt(1) == 1;
            }
        } catch (SQLException ignored) {}
        return false;
    }

    public synchronized void savePhoneMessage(UUID senderUuid, String senderName, UUID recipUuid, String recipName, String body) {
        String sql = "INSERT INTO phone_messages(sender_uuid, sender_name, recipient_uuid, recipient_name, body, created_at, read_flag) VALUES(?,?,?,?,?,?,0)";
        try (PreparedStatement ps = getConnection().prepareStatement(sql)) {
            ps.setString(1, senderUuid.toString());
            ps.setString(2, senderName);
            ps.setString(3, recipUuid.toString());
            ps.setString(4, recipName);
            ps.setString(5, body);
            ps.setLong(6, System.currentTimeMillis());
            ps.executeUpdate();
        } catch (SQLException e) {
            logger.log(Level.WARNING, "Failed to save phone_message", e);
        }
    }

    public synchronized int countUnreadMessages(UUID recipientUuid) {
        try (PreparedStatement ps = getConnection().prepareStatement(
            "SELECT COUNT(*) FROM phone_messages WHERE recipient_uuid = ? AND read_flag = 0")) {
            ps.setString(1, recipientUuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return rs.getInt(1);
            }
        } catch (SQLException ignored) {}
        return 0;
    }

    public synchronized void markConversationRead(UUID readerUuid, UUID peerUuid) {
        try (PreparedStatement ps = getConnection().prepareStatement(
            "UPDATE phone_messages SET read_flag = 1 WHERE recipient_uuid = ? AND sender_uuid = ?")) {
            ps.setString(1, readerUuid.toString());
            ps.setString(2, peerUuid.toString());
            ps.executeUpdate();
        } catch (SQLException ignored) {}
    }

    public synchronized List<PhoneMessageRecord> getConversation(UUID a, UUID b, int limit) {
        List<PhoneMessageRecord> out = new ArrayList<>();
        String sql = """
            SELECT id, sender_uuid, sender_name, recipient_uuid, recipient_name, body, created_at, read_flag
            FROM phone_messages
            WHERE (sender_uuid = ? AND recipient_uuid = ?) OR (sender_uuid = ? AND recipient_uuid = ?)
            ORDER BY created_at DESC LIMIT ?
            """;
        try (PreparedStatement ps = getConnection().prepareStatement(sql)) {
            ps.setString(1, a.toString());
            ps.setString(2, b.toString());
            ps.setString(3, b.toString());
            ps.setString(4, a.toString());
            ps.setInt(5, limit);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(new PhoneMessageRecord(
                        rs.getInt("id"),
                        UUID.fromString(rs.getString("sender_uuid")),
                        rs.getString("sender_name"),
                        UUID.fromString(rs.getString("recipient_uuid")),
                        rs.getString("recipient_name"),
                        rs.getString("body"),
                        rs.getLong("created_at"),
                        rs.getInt("read_flag") == 1
                    ));
                }
            }
        } catch (SQLException e) {
            logger.log(Level.WARNING, "Failed to read phone conversation", e);
        }
        return out;
    }

    public synchronized List<PhoneMessageRecord> getRecentInbox(UUID userUuid, int limit) {
        List<PhoneMessageRecord> out = new ArrayList<>();
        String sql = """
            SELECT id, sender_uuid, sender_name, recipient_uuid, recipient_name, body, created_at, read_flag
            FROM phone_messages
            WHERE recipient_uuid = ? OR sender_uuid = ?
            ORDER BY created_at DESC LIMIT ?
            """;
        try (PreparedStatement ps = getConnection().prepareStatement(sql)) {
            ps.setString(1, userUuid.toString());
            ps.setString(2, userUuid.toString());
            ps.setInt(3, limit);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(new PhoneMessageRecord(
                        rs.getInt("id"),
                        UUID.fromString(rs.getString("sender_uuid")),
                        rs.getString("sender_name"),
                        UUID.fromString(rs.getString("recipient_uuid")),
                        rs.getString("recipient_name"),
                        rs.getString("body"),
                        rs.getLong("created_at"),
                        rs.getInt("read_flag") == 1
                    ));
                }
            }
        } catch (SQLException e) {
            logger.log(Level.WARNING, "Failed to read recent inbox", e);
        }
        return out;
    }

    public synchronized void saveBankTransfer(UUID senderUuid, String senderName, UUID recipUuid, String recipName, double amount, String note) {
        String sql = "INSERT INTO bank_transfers(sender_uuid, sender_name, recipient_uuid, recipient_name, amount, note, created_at) VALUES(?,?,?,?,?,?,?)";
        try (PreparedStatement ps = getConnection().prepareStatement(sql)) {
            ps.setString(1, senderUuid.toString());
            ps.setString(2, senderName);
            ps.setString(3, recipUuid.toString());
            ps.setString(4, recipName);
            ps.setDouble(5, amount);
            ps.setString(6, note);
            ps.setLong(7, System.currentTimeMillis());
            ps.executeUpdate();
        } catch (SQLException e) {
            logger.log(Level.WARNING, "Failed to save bank_transfer", e);
        }
    }

    public synchronized List<BankTransferRecord> getBankHistory(UUID userUuid, int limit) {
        List<BankTransferRecord> out = new ArrayList<>();
        String sql = """
            SELECT id, sender_uuid, sender_name, recipient_uuid, recipient_name, amount, note, created_at
            FROM bank_transfers
            WHERE sender_uuid = ? OR recipient_uuid = ?
            ORDER BY created_at DESC LIMIT ?
            """;
        try (PreparedStatement ps = getConnection().prepareStatement(sql)) {
            ps.setString(1, userUuid.toString());
            ps.setString(2, userUuid.toString());
            ps.setInt(3, limit);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(new BankTransferRecord(
                        rs.getInt("id"),
                        UUID.fromString(rs.getString("sender_uuid")),
                        rs.getString("sender_name"),
                        UUID.fromString(rs.getString("recipient_uuid")),
                        rs.getString("recipient_name"),
                        rs.getDouble("amount"),
                        rs.getString("note"),
                        rs.getLong("created_at")
                    ));
                }
            }
        } catch (SQLException e) {
            logger.log(Level.WARNING, "Failed to read bank history", e);
        }
        return out;
    }

    public synchronized void savePhonePost(UUID authorUuid, String authorName, String hashtag, String body, String coords, String itemLabel) {
        String sql = "INSERT INTO phone_posts(author_uuid, author_name, hashtag, body, coords, item_label, created_at) VALUES(?,?,?,?,?,?,?)";
        try (PreparedStatement ps = getConnection().prepareStatement(sql)) {
            ps.setString(1, authorUuid.toString());
            ps.setString(2, authorName);
            ps.setString(3, hashtag);
            ps.setString(4, body);
            ps.setString(5, coords == null ? "" : coords);
            ps.setString(6, itemLabel == null ? "" : itemLabel);
            ps.setLong(7, System.currentTimeMillis());
            ps.executeUpdate();
        } catch (SQLException e) {
            logger.log(Level.WARNING, "Failed to save phone_post", e);
        }
    }

    public synchronized List<PhonePostRecord> getPhonePosts(String hashtagFilter, int limit) {
        List<PhonePostRecord> out = new ArrayList<>();
        boolean filtered = hashtagFilter != null && !hashtagFilter.isBlank() && !"Todo".equalsIgnoreCase(hashtagFilter);
        String sql = filtered
            ? "SELECT * FROM phone_posts WHERE LOWER(hashtag) = LOWER(?) ORDER BY created_at DESC LIMIT ?"
            : "SELECT * FROM phone_posts ORDER BY created_at DESC LIMIT ?";
        try (PreparedStatement ps = getConnection().prepareStatement(sql)) {
            if (filtered) {
                ps.setString(1, hashtagFilter);
                ps.setInt(2, limit);
            } else {
                ps.setInt(1, limit);
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(new PhonePostRecord(
                        rs.getInt("id"),
                        UUID.fromString(rs.getString("author_uuid")),
                        rs.getString("author_name"),
                        rs.getString("hashtag"),
                        rs.getString("body"),
                        rs.getString("coords"),
                        rs.getString("item_label"),
                        rs.getLong("created_at")
                    ));
                }
            }
        } catch (SQLException e) {
            logger.log(Level.WARNING, "Failed to read phone_posts", e);
        }
        return out;
    }

    public synchronized void addWaypoint(UUID ownerUuid, String name, String category, String world, int x, int y, int z) {
        addWaypoint(ownerUuid, name, category, world, x, y, z, WaypointIconPalette.DEFAULT_ICON);
    }

    public synchronized void addWaypoint(UUID ownerUuid, String name, String category, String world, int x, int y, int z, String iconMaterial) {
        String sql = "INSERT INTO phone_waypoints(owner_uuid, name, category, world, x, y, z, icon_material, created_at) VALUES(?,?,?,?,?,?,?,?,?)";
        try (PreparedStatement ps = getConnection().prepareStatement(sql)) {
            ps.setString(1, ownerUuid.toString());
            ps.setString(2, name);
            ps.setString(3, category);
            ps.setString(4, world);
            ps.setInt(5, x);
            ps.setInt(6, y);
            ps.setInt(7, z);
            ps.setString(8, WaypointIconPalette.normalizeOrDefault(iconMaterial));
            ps.setLong(9, System.currentTimeMillis());
            ps.executeUpdate();
        } catch (SQLException e) {
            logger.log(Level.WARNING, "Failed to add waypoint", e);
        }
    }

    public synchronized boolean updateWaypointIcon(int id, UUID ownerUuid, String iconMaterial) {
        String sql = "UPDATE phone_waypoints SET icon_material = ? WHERE id = ? AND owner_uuid = ?";
        try (PreparedStatement ps = getConnection().prepareStatement(sql)) {
            ps.setString(1, WaypointIconPalette.normalizeOrDefault(iconMaterial));
            ps.setInt(2, id);
            ps.setString(3, ownerUuid.toString());
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            logger.log(Level.WARNING, "Failed to update waypoint icon " + id, e);
            return false;
        }
    }

    public synchronized void deleteWaypoint(int id, UUID ownerUuid) {
        try (PreparedStatement ps = getConnection().prepareStatement("DELETE FROM phone_waypoints WHERE id = ? AND owner_uuid = ?")) {
            ps.setInt(1, id);
            ps.setString(2, ownerUuid.toString());
            ps.executeUpdate();
        } catch (SQLException e) {
            logger.log(Level.WARNING, "Failed to delete waypoint " + id, e);
        }
    }

    public synchronized List<WaypointRecord> getWaypoints(UUID ownerUuid, String categoryFilter) {
        List<WaypointRecord> out = new ArrayList<>();
        boolean filtered = categoryFilter != null && !categoryFilter.isBlank() && !"Todo".equalsIgnoreCase(categoryFilter);
        String sql = filtered
            ? "SELECT * FROM phone_waypoints WHERE owner_uuid = ? AND LOWER(category) = LOWER(?) ORDER BY created_at DESC LIMIT 21"
            : "SELECT * FROM phone_waypoints WHERE owner_uuid = ? ORDER BY created_at DESC LIMIT 21";
        try (PreparedStatement ps = getConnection().prepareStatement(sql)) {
            ps.setString(1, ownerUuid.toString());
            if (filtered) ps.setString(2, categoryFilter);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(new WaypointRecord(
                        rs.getInt("id"),
                        UUID.fromString(rs.getString("owner_uuid")),
                        rs.getString("name"),
                        rs.getString("category"),
                        rs.getString("world"),
                        rs.getInt("x"),
                        rs.getInt("y"),
                        rs.getInt("z"),
                        rs.getLong("created_at"),
                        WaypointIconPalette.normalizeOrDefault(rs.getString("icon_material"))
                    ));
                }
            }
        } catch (SQLException e) {
            logger.log(Level.WARNING, "Failed to read waypoints", e);
        }
        return out;
    }

    // ---- DTOs ----

    public record PhoneMessageRecord(
        int id, UUID senderUuid, String senderName, UUID recipientUuid, String recipientName,
        String body, long createdAt, boolean read
    ) {}

    public record BankTransferRecord(
        int id, UUID senderUuid, String senderName, UUID recipientUuid, String recipientName,
        double amount, String note, long createdAt
    ) {}

    public record PhonePostRecord(
        int id, UUID authorUuid, String authorName, String hashtag, String body,
        String coords, String itemLabel, long createdAt
    ) {}

    public record WaypointRecord(
        int id, UUID ownerUuid, String name, String category, String world,
        int x, int y, int z, long createdAt, String iconMaterial
    ) {
        public String safeIconMaterial() {
            return WaypointIconPalette.normalizeOrDefault(iconMaterial);
        }
    }

    public record PlayerProfile(
        UUID uuid,
        String name,
        int rankLevel,
        String rankBranch,
        double cucardasExtraHp,
        boolean hudCardEnabled,
        String miningPassDay,
        boolean guideReceived,
        int cobaltTitaniumMined,
        int mukiKills,
        int tuncheKills,
        int amaruKills,
        int miniBossKills,
        double dailyJobsEarned,
        double dailySellEarned,
        String dailyResetDay
    ) {}

    public record JobData(String jobId, int level, double xp, int actionsDone, double dailyEarned, String dailyResetDay) {
        public JobData(String jobId, int level, double xp) {
            this(jobId, level, xp, 0, 0.0, "");
        }

        public JobData(String jobId, int level, double xp, int actionsDone) {
            this(jobId, level, xp, actionsDone, 0.0, "");
        }

        public double earnedForDay(String dayKey) {
            return (dayKey != null && dayKey.equals(dailyResetDay)) ? Math.max(0.0, dailyEarned) : 0.0;
        }
    }

    public record ClaimRecord(
        String regionId,
        UUID ownerUuid,
        String world,
        String blockId,
        int x,
        int y,
        int z,
        int radius,
        long createdAt
    ) {}

    public record GraveRecord(
        String graveId,
        UUID ownerUuid,
        String ownerName,
        String world,
        int x,
        int y,
        int z,
        long createdAt,
        long elapsedMs,
        String itemsBase64
    ) {}

    public record RewardRecord(
        int id,
        UUID uuid,
        String source,
        String itemId,
        int amount,
        String itemBytesB64,
        long createdAt
    ) {}

    public record LeaderboardEntry(String uuid, String name, double value) {}

    public record DynamicPriceState(String material, double multiplier, int pendingItems, long updatedAt) {}

    public record PlayerDynamicPriceState(UUID uuid, String material, double multiplier, int pendingItems, long updatedAt) {}

    public synchronized List<LeaderboardEntry> getTopSoles(int limit) {
        List<LeaderboardEntry> out = new ArrayList<>();
        try (PreparedStatement ps = getConnection().prepareStatement(
            "SELECT uuid, name, cached_soles FROM players ORDER BY cached_soles DESC LIMIT ?")) {
            ps.setInt(1, limit);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(new LeaderboardEntry(rs.getString(1), rs.getString(2), rs.getDouble(3)));
                }
            }
        } catch (SQLException ignored) {}
        return out;
    }

    public synchronized List<LeaderboardEntry> getTopBossKills(int limit) {
        List<LeaderboardEntry> out = new ArrayList<>();
        try (PreparedStatement ps = getConnection().prepareStatement(
            "SELECT uuid, name, (muki_kills + tunche_kills + amaru_kills + mini_boss_kills) AS total_kills "
                + "FROM players ORDER BY total_kills DESC, name ASC LIMIT ?")) {
            ps.setInt(1, limit);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(new LeaderboardEntry(rs.getString(1), rs.getString(2), rs.getDouble(3)));
                }
            }
        } catch (SQLException ignored) {}
        return out;
    }

    public synchronized List<LeaderboardEntry> getTopJobLevels(int limit) {
        List<LeaderboardEntry> out = new ArrayList<>();
        try (PreparedStatement ps = getConnection().prepareStatement(
            "SELECT p.uuid, p.name, COALESCE(SUM(j.level), 0) AS total_lvl "
                + "FROM players p LEFT JOIN player_jobs j ON p.uuid = j.uuid "
                + "GROUP BY p.uuid, p.name ORDER BY total_lvl DESC, p.name ASC LIMIT ?")) {
            ps.setInt(1, limit);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(new LeaderboardEntry(rs.getString(1), rs.getString(2), rs.getDouble(3)));
                }
            }
        } catch (SQLException ignored) {}
        return out;
    }

    public synchronized String getCosmeticHat(UUID uuid) {
        try (PreparedStatement ps = getConnection().prepareStatement("SELECT cosmetic_hat FROM players WHERE uuid = ?")) {
            ps.setString(1, uuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    String s = rs.getString(1);
                    return s != null ? s : "";
                }
            }
        } catch (SQLException ignored) {}
        return "";
    }

    public synchronized String getCosmeticAura(UUID uuid) {
        try (PreparedStatement ps = getConnection().prepareStatement("SELECT cosmetic_aura FROM players WHERE uuid = ?")) {
            ps.setString(1, uuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    String s = rs.getString(1);
                    return s != null ? s : "";
                }
            }
        } catch (SQLException ignored) {}
        return "";
    }

    // ==================== RULETA DIARIA / POZO ACUMULADO (BLOQUE 4B) ====================

    public record RouletteRoundRecord(
        String roundId,
        String status,
        String basePrizeKey,
        String basePrizeLabel,
        String winnerUuid,
        String winnerName,
        double totalPot,
        double payoutAmount,
        long createdAt,
        long resolvedAt
    ) {}

    public record RouletteEntryRecord(
        String roundId,
        UUID playerUuid,
        String playerName,
        double amount,
        long updatedAt
    ) {}

    public synchronized boolean createRouletteRoundIfAbsent(
        String roundId, String basePrizeKey, String basePrizeLabel, long createdAt
    ) {
        if (roundId == null || roundId.isBlank()) return false;
        String sql = "INSERT OR IGNORE INTO roulette_rounds("
            + "round_id, status, base_prize_key, base_prize_label, winner_uuid, winner_name, total_pot, payout_amount, created_at, resolved_at"
            + ") VALUES(?, 'OPEN', ?, ?, '', '', 0.0, 0.0, ?, 0)";
        try (PreparedStatement ps = getConnection().prepareStatement(sql)) {
            ps.setString(1, roundId);
            ps.setString(2, basePrizeKey != null ? basePrizeKey : "");
            ps.setString(3, basePrizeLabel != null ? basePrizeLabel : "");
            ps.setLong(4, createdAt);
            return ps.executeUpdate() == 1;
        } catch (SQLException e) {
            logger.warning("createRouletteRoundIfAbsent failed: " + e.getMessage());
            return false;
        }
    }

    public synchronized Optional<RouletteRoundRecord> getRouletteRound(String roundId) {
        if (roundId == null || roundId.isBlank()) return Optional.empty();
        String sql = "SELECT * FROM roulette_rounds WHERE round_id = ?";
        try (PreparedStatement ps = getConnection().prepareStatement(sql)) {
            ps.setString(1, roundId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(mapRouletteRound(rs));
                }
            }
        } catch (SQLException e) {
            logger.warning("getRouletteRound failed: " + e.getMessage());
        }
        return Optional.empty();
    }

    public synchronized List<RouletteRoundRecord> getUnresolvedRouletteRounds() {
        List<RouletteRoundRecord> out = new ArrayList<>();
        String sql = "SELECT * FROM roulette_rounds WHERE status IN ('OPEN', 'LOCKED') ORDER BY round_id ASC";
        try (PreparedStatement ps = getConnection().prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                out.add(mapRouletteRound(rs));
            }
        } catch (SQLException e) {
            logger.warning("getUnresolvedRouletteRounds failed: " + e.getMessage());
        }
        return out;
    }

    public synchronized Optional<RouletteRoundRecord> getLatestResolvedRouletteRound() {
        String sql = "SELECT * FROM roulette_rounds WHERE status IN ('DRAWN', 'REFUNDED') ORDER BY resolved_at DESC, round_id DESC LIMIT 1";
        try (PreparedStatement ps = getConnection().prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            if (rs.next()) {
                return Optional.of(mapRouletteRound(rs));
            }
        } catch (SQLException e) {
            logger.warning("getLatestResolvedRouletteRound failed: " + e.getMessage());
        }
        return Optional.empty();
    }

    public synchronized boolean lockRouletteRound(String roundId) {
        if (roundId == null || roundId.isBlank()) return false;
        String sql = "UPDATE roulette_rounds SET status = 'LOCKED' WHERE round_id = ? AND status = 'OPEN'";
        try (PreparedStatement ps = getConnection().prepareStatement(sql)) {
            ps.setString(1, roundId);
            return ps.executeUpdate() == 1;
        } catch (SQLException e) {
            logger.warning("lockRouletteRound failed: " + e.getMessage());
            return false;
        }
    }

    /**
     * Atomically adds a contribution for a player to an OPEN roulette round and recalculates total_pot.
     * Returns false (with rollback) if the round is not OPEN or any SQL error occurs.
     */
    public synchronized boolean addRouletteContribution(
        String roundId, UUID playerUuid, String playerName, double deltaAmount, long nowMs
    ) {
        if (roundId == null || roundId.isBlank() || playerUuid == null || !Double.isFinite(deltaAmount) || deltaAmount <= 0.0) {
            return false;
        }
        Connection conn;
        try {
            conn = getConnection();
        } catch (SQLException e) {
            logger.warning("addRouletteContribution connection failed: " + e.getMessage());
            return false;
        }
        boolean prevAutoCommit = true;
        try {
            prevAutoCommit = conn.getAutoCommit();
            conn.setAutoCommit(false);

            try (PreparedStatement check = conn.prepareStatement("SELECT status FROM roulette_rounds WHERE round_id = ?")) {
                check.setString(1, roundId);
                try (ResultSet rs = check.executeQuery()) {
                    if (!rs.next() || !"OPEN".equals(rs.getString("status"))) {
                        conn.rollback();
                        return false;
                    }
                }
            }

            try (PreparedStatement upsert = conn.prepareStatement("""
                INSERT INTO roulette_entries(round_id, player_uuid, player_name, amount, updated_at)
                VALUES(?, ?, ?, ?, ?)
                ON CONFLICT(round_id, player_uuid) DO UPDATE SET
                    player_name = excluded.player_name,
                    amount = roulette_entries.amount + excluded.amount,
                    updated_at = excluded.updated_at
                """)) {
                upsert.setString(1, roundId);
                upsert.setString(2, playerUuid.toString());
                upsert.setString(3, playerName != null ? playerName : playerUuid.toString());
                upsert.setDouble(4, deltaAmount);
                upsert.setLong(5, nowMs);
                upsert.executeUpdate();
            }

            try (PreparedStatement updatePot = conn.prepareStatement(
                "UPDATE roulette_rounds SET total_pot = (SELECT COALESCE(SUM(amount), 0.0) FROM roulette_entries WHERE round_id = ?) "
                    + "WHERE round_id = ? AND status = 'OPEN'")) {
                updatePot.setString(1, roundId);
                updatePot.setString(2, roundId);
                if (updatePot.executeUpdate() != 1) {
                    conn.rollback();
                    return false;
                }
            }

            conn.commit();
            return true;
        } catch (SQLException e) {
            try {
                conn.rollback();
            } catch (SQLException ignored) {}
            logger.warning("addRouletteContribution failed: " + e.getMessage());
            return false;
        } finally {
            try {
                conn.setAutoCommit(prevAutoCommit);
            } catch (SQLException ignored) {}
        }
    }

    public synchronized List<RouletteEntryRecord> getRouletteEntries(String roundId) {
        List<RouletteEntryRecord> out = new ArrayList<>();
        if (roundId == null || roundId.isBlank()) return out;
        String sql = "SELECT round_id, player_uuid, player_name, amount, updated_at "
            + "FROM roulette_entries WHERE round_id = ? ORDER BY amount DESC, player_name ASC";
        try (PreparedStatement ps = getConnection().prepareStatement(sql)) {
            ps.setString(1, roundId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(new RouletteEntryRecord(
                        rs.getString("round_id"),
                        UUID.fromString(rs.getString("player_uuid")),
                        rs.getString("player_name"),
                        rs.getDouble("amount"),
                        rs.getLong("updated_at")
                    ));
                }
            }
        } catch (SQLException e) {
            logger.warning("getRouletteEntries failed: " + e.getMessage());
        }
        return out;
    }

    /**
     * Atomic terminal state transition (OPEN/LOCKED -> DRAWN/REFUNDED).
     * Requires rowsAffected == 1 to guarantee idempotent single payout/refund across restarts or double triggers.
     */
    public synchronized boolean resolveRouletteRoundAtomically(
        String roundId,
        String finalStatus,
        String winnerUuid,
        String winnerName,
        double totalPot,
        double payoutAmount,
        long resolvedAt
    ) {
        if (roundId == null || roundId.isBlank()) return false;
        if (!"DRAWN".equals(finalStatus) && !"REFUNDED".equals(finalStatus)) return false;
        String sql = "UPDATE roulette_rounds "
            + "SET status = ?, winner_uuid = ?, winner_name = ?, total_pot = ?, payout_amount = ?, resolved_at = ? "
            + "WHERE round_id = ? AND status IN ('OPEN', 'LOCKED')";
        try (PreparedStatement ps = getConnection().prepareStatement(sql)) {
            ps.setString(1, finalStatus);
            ps.setString(2, winnerUuid != null ? winnerUuid : "");
            ps.setString(3, winnerName != null ? winnerName : "");
            ps.setDouble(4, Math.max(0.0, totalPot));
            ps.setDouble(5, Math.max(0.0, payoutAmount));
            ps.setLong(6, resolvedAt);
            ps.setString(7, roundId);
            return ps.executeUpdate() == 1;
        } catch (SQLException e) {
            logger.warning("resolveRouletteRoundAtomically failed: " + e.getMessage());
            return false;
        }
    }

    private static RouletteRoundRecord mapRouletteRound(ResultSet rs) throws SQLException {
        return new RouletteRoundRecord(
            rs.getString("round_id"),
            rs.getString("status"),
            rs.getString("base_prize_key"),
            rs.getString("base_prize_label"),
            rs.getString("winner_uuid"),
            rs.getString("winner_name"),
            rs.getDouble("total_pot"),
            rs.getDouble("payout_amount"),
            rs.getLong("created_at"),
            rs.getLong("resolved_at")
        );
    }

    // ==================== LA TINKA CHICHA ====================

    public record TinkaEntryRecord(UUID uuid, String name, double weeklyContrib, int extraTickets, long updatedAt) {}

    public synchronized TinkaEntryRecord getTinkaEntry(UUID uuid, String fallbackName) {
        String sql = "SELECT name, weekly_contrib, extra_tickets, updated_at FROM tinka_entries WHERE uuid = ?";
        try (PreparedStatement ps = getConnection().prepareStatement(sql)) {
            ps.setString(1, uuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return new TinkaEntryRecord(
                        uuid,
                        rs.getString(1),
                        rs.getDouble(2),
                        rs.getInt(3),
                        rs.getLong(4)
                    );
                }
            }
        } catch (SQLException e) {
            logger.log(Level.WARNING, "Failed to read tinka_entries for " + uuid, e);
        }
        return new TinkaEntryRecord(uuid, fallbackName == null ? "" : fallbackName, 0.0, 0, 0L);
    }

    public synchronized void addTinkaContribution(UUID uuid, String name, double amount) {
        if (uuid == null || amount <= 0.0 || !Double.isFinite(amount)) return;
        String safeName = (name == null || name.isBlank()) ? uuid.toString() : name;
        long now = System.currentTimeMillis();
        String sql = """
            INSERT INTO tinka_entries(uuid, name, weekly_contrib, extra_tickets, updated_at)
            VALUES(?, ?, ?, 0, ?)
            ON CONFLICT(uuid) DO UPDATE SET
                name = excluded.name,
                weekly_contrib = tinka_entries.weekly_contrib + excluded.weekly_contrib,
                updated_at = excluded.updated_at
            """;
        try (PreparedStatement ps = getConnection().prepareStatement(sql)) {
            ps.setString(1, uuid.toString());
            ps.setString(2, safeName);
            ps.setDouble(3, amount);
            ps.setLong(4, now);
            ps.executeUpdate();
        } catch (SQLException e) {
            logger.log(Level.WARNING, "Failed to add tinka contribution for " + uuid, e);
        }
    }

    public synchronized boolean incrementTinkaExtraTicket(UUID uuid, String name, int maxTickets) {
        if (uuid == null || maxTickets <= 0) return false;
        TinkaEntryRecord cur = getTinkaEntry(uuid, name);
        if (cur.extraTickets() >= maxTickets) return false;
        String safeName = (name == null || name.isBlank()) ? (cur.name().isBlank() ? uuid.toString() : cur.name()) : name;
        long now = System.currentTimeMillis();
        String sql = """
            INSERT INTO tinka_entries(uuid, name, weekly_contrib, extra_tickets, updated_at)
            VALUES(?, ?, 0.0, 1, ?)
            ON CONFLICT(uuid) DO UPDATE SET
                name = excluded.name,
                extra_tickets = tinka_entries.extra_tickets + 1,
                updated_at = excluded.updated_at
            WHERE tinka_entries.extra_tickets < ?
            """;
        try (PreparedStatement ps = getConnection().prepareStatement(sql)) {
            ps.setString(1, uuid.toString());
            ps.setString(2, safeName);
            ps.setLong(3, now);
            ps.setInt(4, maxTickets);
            return ps.executeUpdate() == 1;
        } catch (SQLException e) {
            logger.log(Level.WARNING, "Failed to increment tinka extra ticket for " + uuid, e);
            return false;
        }
    }

    public synchronized List<TinkaEntryRecord> listAllTinkaEntries() {
        List<TinkaEntryRecord> out = new ArrayList<>();
        String sql = "SELECT uuid, name, weekly_contrib, extra_tickets, updated_at FROM tinka_entries ORDER BY weekly_contrib DESC";
        try (PreparedStatement ps = getConnection().prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                try {
                    out.add(new TinkaEntryRecord(
                        UUID.fromString(rs.getString(1)),
                        rs.getString(2),
                        rs.getDouble(3),
                        rs.getInt(4),
                        rs.getLong(5)
                    ));
                } catch (IllegalArgumentException ignored) {}
            }
        } catch (SQLException e) {
            logger.log(Level.WARNING, "Failed to list tinka_entries", e);
        }
        return out;
    }

    public synchronized void clearTinkaEntries() {
        try (Statement st = getConnection().createStatement()) {
            st.executeUpdate("DELETE FROM tinka_entries");
        } catch (SQLException e) {
            logger.log(Level.WARNING, "Failed to clear tinka_entries", e);
        }
    }
}
