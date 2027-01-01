package com.elfr8d.chichatuminecraft.db;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * DAO SQLite para Shulkers Expandidas ({@code expanded_shulkers}), evitando almacenar
 * payloads pesados en NBT/PDC del ítem (cero riesgo de chunk-ban / packet overflow).
 */
public final class ExpandedShulkerRepository {

    public record ExpandedShulkerRecord(
        String shulkerUuid,
        int tier,
        String ownerUuid,
        String slotsData,
        int itemCount,
        long updatedAtMs
    ) {}

    public record PlacedShulkerRecord(
        String world,
        int x,
        int y,
        int z,
        String shulkerUuid,
        int tier,
        String ownerUuid,
        long placedAtMs
    ) {}

    private final DatabaseManager db;
    private final Logger logger;

    public ExpandedShulkerRepository(DatabaseManager db, Logger logger) {
        this.db = db;
        this.logger = logger != null ? logger : Logger.getLogger("ExpandedShulkerRepository");
    }

    public synchronized boolean upsert(ExpandedShulkerRecord rec) {
        if (rec == null || rec.shulkerUuid() == null || rec.shulkerUuid().isBlank()) {
            return false;
        }
        String sql = """
            INSERT INTO expanded_shulkers(shulker_uuid, tier, owner_uuid, slots_data, item_count, updated_at_ms)
            VALUES(?, ?, ?, ?, ?, ?)
            ON CONFLICT(shulker_uuid) DO UPDATE SET
                tier = excluded.tier,
                owner_uuid = excluded.owner_uuid,
                slots_data = excluded.slots_data,
                item_count = excluded.item_count,
                updated_at_ms = excluded.updated_at_ms
            """;
        try (PreparedStatement ps = db.getConnection().prepareStatement(sql)) {
            ps.setString(1, rec.shulkerUuid());
            ps.setInt(2, rec.tier());
            ps.setString(3, rec.ownerUuid() != null ? rec.ownerUuid() : "");
            ps.setString(4, rec.slotsData() != null ? rec.slotsData() : "");
            ps.setInt(5, Math.max(0, rec.itemCount()));
            ps.setLong(6, rec.updatedAtMs());
            ps.executeUpdate();
            return true;
        } catch (SQLException e) {
            logger.log(Level.WARNING, "[ExpandedShulker] Error guardando shulker expandida", e);
            return false;
        }
    }

    public synchronized Optional<ExpandedShulkerRecord> find(String shulkerUuid) {
        if (shulkerUuid == null || shulkerUuid.isBlank()) {
            return Optional.empty();
        }
        String sql = "SELECT * FROM expanded_shulkers WHERE shulker_uuid = ?";
        try (PreparedStatement ps = db.getConnection().prepareStatement(sql)) {
            ps.setString(1, shulkerUuid);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(new ExpandedShulkerRecord(
                        rs.getString("shulker_uuid"),
                        rs.getInt("tier"),
                        rs.getString("owner_uuid"),
                        rs.getString("slots_data"),
                        rs.getInt("item_count"),
                        rs.getLong("updated_at_ms")
                    ));
                }
            }
        } catch (SQLException e) {
            logger.log(Level.WARNING, "[ExpandedShulker] Error leyendo shulker expandida", e);
        }
        return Optional.empty();
    }

    public synchronized boolean upgradeTier(String shulkerUuid, int newTier, long nowMs) {
        if (shulkerUuid == null || shulkerUuid.isBlank()) {
            return false;
        }
        String sql = "UPDATE expanded_shulkers SET tier = ?, updated_at_ms = ? WHERE shulker_uuid = ?";
        try (PreparedStatement ps = db.getConnection().prepareStatement(sql)) {
            ps.setInt(1, newTier);
            ps.setLong(2, nowMs);
            ps.setString(3, shulkerUuid);
            return ps.executeUpdate() == 1;
        } catch (SQLException e) {
            logger.log(Level.WARNING, "[ExpandedShulker] Error mejorando tier de shulker expandida", e);
            return false;
        }
    }

    public synchronized boolean savePlaced(PlacedShulkerRecord rec) {
        if (rec == null || rec.world() == null || rec.world().isBlank()
            || rec.shulkerUuid() == null || rec.shulkerUuid().isBlank()) {
            return false;
        }
        String sql = """
            INSERT INTO placed_expanded_shulkers(world, x, y, z, shulker_uuid, tier, owner_uuid, placed_at_ms)
            VALUES(?, ?, ?, ?, ?, ?, ?, ?)
            """;
        try (PreparedStatement ps = db.getConnection().prepareStatement(sql)) {
            ps.setString(1, rec.world());
            ps.setInt(2, rec.x());
            ps.setInt(3, rec.y());
            ps.setInt(4, rec.z());
            ps.setString(5, rec.shulkerUuid());
            ps.setInt(6, rec.tier());
            ps.setString(7, rec.ownerUuid() != null ? rec.ownerUuid() : "");
            ps.setLong(8, rec.placedAtMs());
            ps.executeUpdate();
            return true;
        } catch (SQLException e) {
            logger.log(Level.WARNING, "[ExpandedShulker] Error registrando shulker colocada (posible UUID duplicado)", e);
            return false;
        }
    }

    public synchronized Optional<PlacedShulkerRecord> findPlacedAt(String world, int x, int y, int z) {
        if (world == null || world.isBlank()) {
            return Optional.empty();
        }
        String sql = "SELECT * FROM placed_expanded_shulkers WHERE world = ? AND x = ? AND y = ? AND z = ?";
        try (PreparedStatement ps = db.getConnection().prepareStatement(sql)) {
            ps.setString(1, world);
            ps.setInt(2, x);
            ps.setInt(3, y);
            ps.setInt(4, z);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(mapPlacedRow(rs));
                }
            }
        } catch (SQLException e) {
            logger.log(Level.WARNING, "[ExpandedShulker] Error buscando shulker colocada por posición", e);
        }
        return Optional.empty();
    }

    public synchronized Optional<PlacedShulkerRecord> findPlacedByUuid(String shulkerUuid) {
        if (shulkerUuid == null || shulkerUuid.isBlank()) {
            return Optional.empty();
        }
        String sql = "SELECT * FROM placed_expanded_shulkers WHERE shulker_uuid = ?";
        try (PreparedStatement ps = db.getConnection().prepareStatement(sql)) {
            ps.setString(1, shulkerUuid);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(mapPlacedRow(rs));
                }
            }
        } catch (SQLException e) {
            logger.log(Level.WARNING, "[ExpandedShulker] Error buscando shulker colocada por UUID", e);
        }
        return Optional.empty();
    }

    public synchronized List<PlacedShulkerRecord> loadAllPlaced() {
        List<PlacedShulkerRecord> out = new ArrayList<>();
        String sql = "SELECT * FROM placed_expanded_shulkers";
        try (PreparedStatement ps = db.getConnection().prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                out.add(mapPlacedRow(rs));
            }
        } catch (SQLException e) {
            logger.log(Level.WARNING, "[ExpandedShulker] Error cargando shulkers colocadas", e);
        }
        return out;
    }

    public synchronized boolean deletePlacedAt(String world, int x, int y, int z) {
        if (world == null || world.isBlank()) {
            return false;
        }
        String sql = "DELETE FROM placed_expanded_shulkers WHERE world = ? AND x = ? AND y = ? AND z = ?";
        try (PreparedStatement ps = db.getConnection().prepareStatement(sql)) {
            ps.setString(1, world);
            ps.setInt(2, x);
            ps.setInt(3, y);
            ps.setInt(4, z);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            logger.log(Level.WARNING, "[ExpandedShulker] Error eliminando shulker colocada por posición", e);
            return false;
        }
    }

    public synchronized boolean deletePlacedByUuid(String shulkerUuid) {
        if (shulkerUuid == null || shulkerUuid.isBlank()) {
            return false;
        }
        String sql = "DELETE FROM placed_expanded_shulkers WHERE shulker_uuid = ?";
        try (PreparedStatement ps = db.getConnection().prepareStatement(sql)) {
            ps.setString(1, shulkerUuid);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            logger.log(Level.WARNING, "[ExpandedShulker] Error eliminando shulker colocada por UUID", e);
            return false;
        }
    }

    private static PlacedShulkerRecord mapPlacedRow(ResultSet rs) throws SQLException {
        return new PlacedShulkerRecord(
            rs.getString("world"),
            rs.getInt("x"),
            rs.getInt("y"),
            rs.getInt("z"),
            rs.getString("shulker_uuid"),
            rs.getInt("tier"),
            rs.getString("owner_uuid"),
            rs.getLong("placed_at_ms")
        );
    }
}
