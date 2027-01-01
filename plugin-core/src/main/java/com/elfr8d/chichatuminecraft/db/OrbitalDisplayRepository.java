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
 * DAO SQLite para Expositores Giratorios Configurables ({@code orbital_displays}).
 */
public final class OrbitalDisplayRepository {

    public record OrbitalDisplayRecord(
        String world,
        int x,
        int y,
        int z,
        UUID ownerUuid,
        String ownerName,
        String slotsData,
        long updatedAtMs
    ) {}

    private final DatabaseManager db;
    private final Logger logger;

    public OrbitalDisplayRepository(DatabaseManager db, Logger logger) {
        this.db = db;
        this.logger = logger != null ? logger : Logger.getLogger("OrbitalDisplayRepository");
    }

    public synchronized boolean upsert(OrbitalDisplayRecord rec) {
        if (rec == null || rec.world() == null || rec.world().isBlank() || rec.ownerUuid() == null) {
            return false;
        }
        String sql = """
            INSERT INTO orbital_displays(world, x, y, z, owner_uuid, owner_name, slots_data, updated_at_ms)
            VALUES(?, ?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT(world, x, y, z) DO UPDATE SET
                owner_uuid = excluded.owner_uuid,
                owner_name = excluded.owner_name,
                slots_data = excluded.slots_data,
                updated_at_ms = excluded.updated_at_ms
            """;
        try (PreparedStatement ps = db.getConnection().prepareStatement(sql)) {
            ps.setString(1, rec.world());
            ps.setInt(2, rec.x());
            ps.setInt(3, rec.y());
            ps.setInt(4, rec.z());
            ps.setString(5, rec.ownerUuid().toString());
            ps.setString(6, rec.ownerName() != null ? rec.ownerName() : "");
            ps.setString(7, rec.slotsData() != null ? rec.slotsData() : "");
            ps.setLong(8, rec.updatedAtMs());
            ps.executeUpdate();
            return true;
        } catch (SQLException e) {
            logger.log(Level.WARNING, "[OrbitalDisplay] Error guardando expositor giratorio", e);
            return false;
        }
    }

    public synchronized Optional<OrbitalDisplayRecord> find(String world, int x, int y, int z) {
        if (world == null || world.isBlank()) {
            return Optional.empty();
        }
        String sql = "SELECT * FROM orbital_displays WHERE world = ? AND x = ? AND y = ? AND z = ?";
        try (PreparedStatement ps = db.getConnection().prepareStatement(sql)) {
            ps.setString(1, world);
            ps.setInt(2, x);
            ps.setInt(3, y);
            ps.setInt(4, z);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(mapRow(rs));
                }
            }
        } catch (SQLException e) {
            logger.log(Level.WARNING, "[OrbitalDisplay] Error consultando expositor giratorio", e);
        }
        return Optional.empty();
    }

    public synchronized boolean delete(String world, int x, int y, int z) {
        if (world == null || world.isBlank()) {
            return false;
        }
        String sql = "DELETE FROM orbital_displays WHERE world = ? AND x = ? AND y = ? AND z = ?";
        try (PreparedStatement ps = db.getConnection().prepareStatement(sql)) {
            ps.setString(1, world);
            ps.setInt(2, x);
            ps.setInt(3, y);
            ps.setInt(4, z);
            return ps.executeUpdate() == 1;
        } catch (SQLException e) {
            logger.log(Level.WARNING, "[OrbitalDisplay] Error eliminando expositor giratorio", e);
            return false;
        }
    }

    public synchronized List<OrbitalDisplayRecord> listAll() {
        List<OrbitalDisplayRecord> out = new ArrayList<>();
        String sql = "SELECT * FROM orbital_displays ORDER BY world, x, y, z";
        try (PreparedStatement ps = db.getConnection().prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                out.add(mapRow(rs));
            }
        } catch (SQLException e) {
            logger.log(Level.WARNING, "[OrbitalDisplay] Error listando expositores giratorios", e);
        }
        return out;
    }

    public synchronized int countByOwner(UUID ownerUuid) {
        if (ownerUuid == null) {
            return 0;
        }
        String sql = "SELECT COUNT(*) FROM orbital_displays WHERE owner_uuid = ?";
        try (PreparedStatement ps = db.getConnection().prepareStatement(sql)) {
            ps.setString(1, ownerUuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return rs.getInt(1);
                }
            }
        } catch (SQLException e) {
            logger.log(Level.WARNING, "[OrbitalDisplay] Error contando expositores por jugador", e);
        }
        return 0;
    }

    private static OrbitalDisplayRecord mapRow(ResultSet rs) throws SQLException {
        return new OrbitalDisplayRecord(
            rs.getString("world"),
            rs.getInt("x"),
            rs.getInt("y"),
            rs.getInt("z"),
            UUID.fromString(rs.getString("owner_uuid")),
            rs.getString("owner_name"),
            rs.getString("slots_data"),
            rs.getLong("updated_at_ms")
        );
    }
}
