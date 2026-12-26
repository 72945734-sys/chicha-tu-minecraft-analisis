package com.elfr8d.chichatuminecraft.db;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * DAO de persistencia para Genética Botánica ({@code botany_crops} y {@code botany_player_state})
 * sobre la conexión de {@link DatabaseManager}.
 */
public final class BotanyRepository {

    public static final int MATURE_STAGE = 3;

    private final DatabaseManager db;
    private final Logger logger;

    public BotanyRepository(DatabaseManager db, Logger logger) {
        this.db = db;
        this.logger = logger != null ? logger : Logger.getLogger("BotanyRepository");
    }

    public record BotanyCropRecord(
        String world,
        int x,
        int y,
        int z,
        String breederUuid,
        String planterUuid,
        boolean corrupted,
        String genomeJson,
        int stage,
        long plantedAt,
        long nextStageAt
    ) {
        public boolean isMature() {
            return stage >= MATURE_STAGE;
        }

        public boolean isGenetic() {
            return breederUuid != null && !breederUuid.isBlank();
        }
    }

    public record BotanyPlayerStateRecord(
        UUID uuid,
        long activeUntil,
        long crashUntil,
        long toleranceUntil,
        String activePayload,
        String crashPayload
    ) {}

    // ==================== BOTANY_CROPS ====================

    public synchronized boolean upsertCrop(BotanyCropRecord crop) {
        if (crop == null || crop.world() == null || crop.world().isBlank() || crop.genomeJson() == null) {
            return false;
        }
        String sql = """
            INSERT INTO botany_crops(
                world, x, y, z, breeder_uuid, planter_uuid, corrupted,
                genome_json, stage, planted_at, next_stage_at
            ) VALUES(?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT(world, x, y, z) DO UPDATE SET
                breeder_uuid = excluded.breeder_uuid,
                planter_uuid = excluded.planter_uuid,
                corrupted = excluded.corrupted,
                genome_json = excluded.genome_json,
                stage = excluded.stage,
                planted_at = excluded.planted_at,
                next_stage_at = excluded.next_stage_at
            """;
        try (PreparedStatement ps = db.getConnection().prepareStatement(sql)) {
            ps.setString(1, crop.world());
            ps.setInt(2, crop.x());
            ps.setInt(3, crop.y());
            ps.setInt(4, crop.z());
            ps.setString(5, crop.breederUuid() == null ? "" : crop.breederUuid());
            ps.setString(6, crop.planterUuid() == null ? "" : crop.planterUuid());
            ps.setInt(7, crop.corrupted() ? 1 : 0);
            ps.setString(8, crop.genomeJson());
            ps.setInt(9, crop.stage());
            ps.setLong(10, crop.plantedAt());
            ps.setLong(11, crop.nextStageAt());
            ps.executeUpdate();
            return true;
        } catch (SQLException e) {
            logger.log(Level.WARNING, "[Botany] Error haciendo upsert de cultivo", e);
            return false;
        }
    }

    public synchronized Optional<BotanyCropRecord> findCrop(String world, int x, int y, int z) {
        if (world == null || world.isBlank()) {
            return Optional.empty();
        }
        String sql = "SELECT * FROM botany_crops WHERE world = ? AND x = ? AND y = ? AND z = ?";
        try (PreparedStatement ps = db.getConnection().prepareStatement(sql)) {
            ps.setString(1, world);
            ps.setInt(2, x);
            ps.setInt(3, y);
            ps.setInt(4, z);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(mapCrop(rs));
                }
            }
        } catch (SQLException e) {
            logger.log(Level.WARNING, "[Botany] Error consultando cultivo", e);
        }
        return Optional.empty();
    }

    public synchronized List<BotanyCropRecord> listDueCrops(long nowMillis) {
        List<BotanyCropRecord> out = new ArrayList<>();
        String sql = "SELECT * FROM botany_crops WHERE stage < ? AND next_stage_at <= ? ORDER BY next_stage_at ASC";
        try (PreparedStatement ps = db.getConnection().prepareStatement(sql)) {
            ps.setInt(1, MATURE_STAGE);
            ps.setLong(2, nowMillis);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(mapCrop(rs));
                }
            }
        } catch (SQLException e) {
            logger.log(Level.WARNING, "[Botany] Error listando cultivos pendientes de etapa", e);
        }
        return out;
    }

    public synchronized List<BotanyCropRecord> listMatureCrops() {
        List<BotanyCropRecord> out = new ArrayList<>();
        String sql = "SELECT * FROM botany_crops WHERE stage >= ? ORDER BY world, x, y, z";
        try (PreparedStatement ps = db.getConnection().prepareStatement(sql)) {
            ps.setInt(1, MATURE_STAGE);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(mapCrop(rs));
                }
            }
        } catch (SQLException e) {
            logger.log(Level.WARNING, "[Botany] Error listando cultivos maduros", e);
        }
        return out;
    }

    /**
     * Cuenta los cultivos genéticos activos plantados por el jugador (excluye semillas silvestres sin firma).
     */
    public synchronized int countActiveGeneticCrops(UUID planterUuid) {
        if (planterUuid == null) {
            return 0;
        }
        String sql = "SELECT COUNT(*) FROM botany_crops WHERE planter_uuid = ? AND breeder_uuid <> ''";
        try (PreparedStatement ps = db.getConnection().prepareStatement(sql)) {
            ps.setString(1, planterUuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return rs.getInt(1);
                }
            }
        } catch (SQLException e) {
            logger.log(Level.WARNING, "[Botany] Error contando cultivos genéticos activos", e);
        }
        return 0;
    }

    public synchronized boolean updateCropStage(String world, int x, int y, int z, int stage, long nextStageAt) {
        if (world == null || world.isBlank()) {
            return false;
        }
        String sql = "UPDATE botany_crops SET stage = ?, next_stage_at = ? WHERE world = ? AND x = ? AND y = ? AND z = ?";
        try (PreparedStatement ps = db.getConnection().prepareStatement(sql)) {
            ps.setInt(1, stage);
            ps.setLong(2, nextStageAt);
            ps.setString(3, world);
            ps.setInt(4, x);
            ps.setInt(5, y);
            ps.setInt(6, z);
            return ps.executeUpdate() == 1;
        } catch (SQLException e) {
            logger.log(Level.WARNING, "[Botany] Error actualizando etapa de cultivo", e);
            return false;
        }
    }

    public synchronized boolean deleteCrop(String world, int x, int y, int z) {
        if (world == null || world.isBlank()) {
            return false;
        }
        String sql = "DELETE FROM botany_crops WHERE world = ? AND x = ? AND y = ? AND z = ?";
        try (PreparedStatement ps = db.getConnection().prepareStatement(sql)) {
            ps.setString(1, world);
            ps.setInt(2, x);
            ps.setInt(3, y);
            ps.setInt(4, z);
            return ps.executeUpdate() == 1;
        } catch (SQLException e) {
            logger.log(Level.WARNING, "[Botany] Error eliminando cultivo", e);
            return false;
        }
    }

    // ==================== BOTANY_PLAYER_STATE ====================

    public synchronized boolean upsertPlayerState(BotanyPlayerStateRecord state) {
        if (state == null || state.uuid() == null) {
            return false;
        }
        String sql = """
            INSERT INTO botany_player_state(
                uuid, active_until, crash_until, tolerance_until, active_payload, crash_payload
            ) VALUES(?, ?, ?, ?, ?, ?)
            ON CONFLICT(uuid) DO UPDATE SET
                active_until = excluded.active_until,
                crash_until = excluded.crash_until,
                tolerance_until = excluded.tolerance_until,
                active_payload = excluded.active_payload,
                crash_payload = excluded.crash_payload
            """;
        try (PreparedStatement ps = db.getConnection().prepareStatement(sql)) {
            ps.setString(1, state.uuid().toString());
            ps.setLong(2, state.activeUntil());
            ps.setLong(3, state.crashUntil());
            ps.setLong(4, state.toleranceUntil());
            ps.setString(5, state.activePayload() == null ? "" : state.activePayload());
            ps.setString(6, state.crashPayload() == null ? "" : state.crashPayload());
            ps.executeUpdate();
            return true;
        } catch (SQLException e) {
            logger.log(Level.WARNING, "[Botany] Error guardando estado botánico de jugador", e);
            return false;
        }
    }

    public synchronized Optional<BotanyPlayerStateRecord> findPlayerState(UUID uuid) {
        if (uuid == null) {
            return Optional.empty();
        }
        String sql = "SELECT * FROM botany_player_state WHERE uuid = ?";
        try (PreparedStatement ps = db.getConnection().prepareStatement(sql)) {
            ps.setString(1, uuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(new BotanyPlayerStateRecord(
                        UUID.fromString(rs.getString("uuid")),
                        rs.getLong("active_until"),
                        rs.getLong("crash_until"),
                        rs.getLong("tolerance_until"),
                        rs.getString("active_payload"),
                        rs.getString("crash_payload")
                    ));
                }
            }
        } catch (SQLException e) {
            logger.log(Level.WARNING, "[Botany] Error leyendo estado botánico de jugador", e);
        }
        return Optional.empty();
    }

    public synchronized boolean deletePlayerState(UUID uuid) {
        if (uuid == null) {
            return false;
        }
        String sql = "DELETE FROM botany_player_state WHERE uuid = ?";
        try (PreparedStatement ps = db.getConnection().prepareStatement(sql)) {
            ps.setString(1, uuid.toString());
            return ps.executeUpdate() == 1;
        } catch (SQLException e) {
            logger.log(Level.WARNING, "[Botany] Error eliminando estado botánico de jugador", e);
            return false;
        }
    }

    private BotanyCropRecord mapCrop(ResultSet rs) throws SQLException {
        return new BotanyCropRecord(
            rs.getString("world"),
            rs.getInt("x"),
            rs.getInt("y"),
            rs.getInt("z"),
            rs.getString("breeder_uuid"),
            rs.getString("planter_uuid"),
            rs.getInt("corrupted") != 0,
            rs.getString("genome_json"),
            rs.getInt("stage"),
            rs.getLong("planted_at"),
            rs.getLong("next_stage_at")
        );
    }
}
