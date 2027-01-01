package com.elfr8d.chichatuminecraft.sorcery.db;

import com.elfr8d.chichatuminecraft.db.DatabaseManager;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * DAO SQLite para {@code sorcery_player_state} (SPEC_SORCERY §8.2).
 */
public final class SorceryRepository {

    private final DatabaseManager db;
    private final Logger logger;

    public SorceryRepository(DatabaseManager db, Logger logger) {
        this.db = db;
        this.logger = logger != null ? logger : Logger.getLogger("SorceryRepository");
    }

    public synchronized boolean isDebugEnabled(UUID uuid) {
        if (uuid == null) return false;
        String sql = "SELECT debug_enabled FROM sorcery_player_state WHERE uuid = ?";
        try (PreparedStatement ps = db.getConnection().prepareStatement(sql)) {
            ps.setString(1, uuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() && rs.getInt(1) != 0;
            }
        } catch (SQLException e) {
            logger.log(Level.WARNING, "Error leyendo debug_enabled de sorcery_player_state", e);
            return false;
        }
    }

    public synchronized void setDebugEnabled(UUID uuid, boolean enabled) {
        if (uuid == null) return;
        long now = System.currentTimeMillis();
        String sql = """
            INSERT INTO sorcery_player_state (uuid, debug_enabled, updated_at_ms)
            VALUES (?, ?, ?)
            ON CONFLICT(uuid) DO UPDATE SET
                debug_enabled = excluded.debug_enabled,
                updated_at_ms = excluded.updated_at_ms
            """;
        try (PreparedStatement ps = db.getConnection().prepareStatement(sql)) {
            ps.setString(1, uuid.toString());
            ps.setInt(2, enabled ? 1 : 0);
            ps.setLong(3, now);
            ps.executeUpdate();
        } catch (SQLException e) {
            logger.log(Level.WARNING, "Error actualizando debug_enabled en sorcery_player_state", e);
        }
    }

    public synchronized void recordCast(UUID uuid) {
        if (uuid == null) return;
        long now = System.currentTimeMillis();
        String sql = """
            INSERT INTO sorcery_player_state (uuid, total_casts, last_combat_ms, updated_at_ms)
            VALUES (?, 1, ?, ?)
            ON CONFLICT(uuid) DO UPDATE SET
                total_casts = total_casts + 1,
                last_combat_ms = excluded.last_combat_ms,
                updated_at_ms = excluded.updated_at_ms
            """;
        try (PreparedStatement ps = db.getConnection().prepareStatement(sql)) {
            ps.setString(1, uuid.toString());
            ps.setLong(2, now);
            ps.setLong(3, now);
            ps.executeUpdate();
        } catch (SQLException e) {
            logger.log(Level.WARNING, "Error registrando casteo en sorcery_player_state", e);
        }
    }

    public synchronized boolean canGrantProgramXpAndMark(UUID uuid, String programHash, long cooldownMs) {
        if (uuid == null || programHash == null || programHash.isBlank()) return false;
        long now = System.currentTimeMillis();
        String sel = "SELECT last_xp_hash, last_xp_hash_ms FROM sorcery_player_state WHERE uuid = ?";
        try (PreparedStatement ps = db.getConnection().prepareStatement(sel)) {
            ps.setString(1, uuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    String lastHash = rs.getString(1);
                    long lastMs = rs.getLong(2);
                    if (programHash.equals(lastHash) && (now - lastMs) < cooldownMs) {
                        return false;
                    }
                }
            }
        } catch (SQLException e) {
            logger.log(Level.WARNING, "Error verificando cooldown XP de hechizo", e);
            return false;
        }

        String up = """
            INSERT INTO sorcery_player_state (uuid, last_xp_hash, last_xp_hash_ms, updated_at_ms)
            VALUES (?, ?, ?, ?)
            ON CONFLICT(uuid) DO UPDATE SET
                last_xp_hash = excluded.last_xp_hash,
                last_xp_hash_ms = excluded.last_xp_hash_ms,
                updated_at_ms = excluded.updated_at_ms
            """;
        try (PreparedStatement ps = db.getConnection().prepareStatement(up)) {
            ps.setString(1, uuid.toString());
            ps.setString(2, programHash);
            ps.setLong(3, now);
            ps.setLong(4, now);
            ps.executeUpdate();
        } catch (SQLException e) {
            logger.log(Level.WARNING, "Error guardando hash XP de hechizo", e);
        }
        return true;
    }

    public synchronized Set<String> getClaimedCommissionIds(String dayKey, UUID uuid) {
        Set<String> out = new HashSet<>();
        if (dayKey == null || uuid == null) return out;
        String sql = "SELECT commission_id FROM sorcery_commission_claims WHERE day_key = ? AND uuid = ?";
        try (PreparedStatement ps = db.getConnection().prepareStatement(sql)) {
            ps.setString(1, dayKey);
            ps.setString(2, uuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(rs.getString(1));
                }
            }
        } catch (SQLException e) {
            logger.log(Level.WARNING, "Error leyendo encargos arcanos reclamados", e);
        }
        return out;
    }

    public synchronized boolean tryRecordCommissionClaim(String dayKey, UUID uuid, String commissionId, double soles, double xp) {
        if (dayKey == null || uuid == null || commissionId == null) return false;
        String sql = """
            INSERT OR IGNORE INTO sorcery_commission_claims
                (day_key, uuid, commission_id, reward_soles, reward_xp, claimed_at_ms)
            VALUES (?, ?, ?, ?, ?, ?)
            """;
        try (PreparedStatement ps = db.getConnection().prepareStatement(sql)) {
            ps.setString(1, dayKey);
            ps.setString(2, uuid.toString());
            ps.setString(3, commissionId);
            ps.setDouble(4, soles);
            ps.setDouble(5, xp);
            ps.setLong(6, System.currentTimeMillis());
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            logger.log(Level.WARNING, "Error registrando reclamo de encargo arcano", e);
            return false;
        }
    }

    public synchronized int getManaCrystalCount(UUID uuid) {
        if (uuid == null) return 0;
        String sql = "SELECT mana_crystals FROM sorcery_player_state WHERE uuid = ?";
        try (PreparedStatement ps = db.getConnection().prepareStatement(sql)) {
            ps.setString(1, uuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Math.max(0, rs.getInt(1)) : 0;
            }
        } catch (SQLException e) {
            logger.log(Level.WARNING, "Error leyendo mana_crystals de sorcery_player_state", e);
            return 0;
        }
    }

    /**
     * Incrementa atómicamente {@code mana_crystals} si es menor que {@code maxCrystals}.
     *
     * @return nuevo conteo (1..maxCrystals), o {@code -1} si ya alcanzó el límite o falló la escritura.
     */
    public synchronized int tryConsumeManaCrystal(UUID uuid, int maxCrystals) {
        if (uuid == null || maxCrystals <= 0) return -1;
        int cur = getManaCrystalCount(uuid);
        if (cur >= maxCrystals) return -1;
        int next = cur + 1;
        long now = System.currentTimeMillis();
        String sql = """
            INSERT INTO sorcery_player_state (uuid, mana_crystals, updated_at_ms)
            VALUES (?, ?, ?)
            ON CONFLICT(uuid) DO UPDATE SET
                mana_crystals = excluded.mana_crystals,
                updated_at_ms = excluded.updated_at_ms
            """;
        try (PreparedStatement ps = db.getConnection().prepareStatement(sql)) {
            ps.setString(1, uuid.toString());
            ps.setInt(2, next);
            ps.setLong(3, now);
            ps.executeUpdate();
            return next;
        } catch (SQLException e) {
            logger.log(Level.WARNING, "Error incrementando mana_crystals en sorcery_player_state", e);
            return -1;
        }
    }
}
