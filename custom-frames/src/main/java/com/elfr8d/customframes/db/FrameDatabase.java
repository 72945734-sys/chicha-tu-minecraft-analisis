package com.elfr8d.customframes.db;

import com.elfr8d.customframes.model.FrameRecord;

import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Embedded SQLite persistence for CustomFrames (plugins/CustomFrames/customframes.db).
 */
public final class FrameDatabase implements AutoCloseable {

    private final File dbFile;
    private Connection connection;

    public FrameDatabase(File dbFile) throws SQLException {
        this.dbFile = dbFile;
        File parent = dbFile.getParentFile();
        if (parent != null && !parent.exists()) {
            parent.mkdirs();
        }
        this.connection = DriverManager.getConnection("jdbc:sqlite:" + dbFile.getAbsolutePath());
        try (Statement st = connection.createStatement()) {
            st.execute("PRAGMA journal_mode=WAL;");
            st.execute("PRAGMA synchronous=NORMAL;");
            st.execute("""
                CREATE TABLE IF NOT EXISTS custom_frames (
                    id TEXT PRIMARY KEY,
                    owner_uuid TEXT NOT NULL,
                    owner_name TEXT NOT NULL,
                    name TEXT NOT NULL,
                    world_name TEXT NOT NULL,
                    origin_x INTEGER NOT NULL,
                    origin_y INTEGER NOT NULL,
                    origin_z INTEGER NOT NULL,
                    facing TEXT NOT NULL,
                    width INTEGER NOT NULL,
                    height INTEGER NOT NULL,
                    media_type TEXT NOT NULL,
                    source_url TEXT NOT NULL,
                    price_paid REAL NOT NULL DEFAULT 0.0,
                    frame_count INTEGER NOT NULL DEFAULT 1,
                    frame_delays_csv TEXT NOT NULL DEFAULT '100',
                    map_ids_csv TEXT NOT NULL,
                    entity_uuids_csv TEXT NOT NULL,
                    created_at INTEGER NOT NULL,
                    UNIQUE(owner_uuid, name)
                );
                """);
            st.execute("CREATE INDEX IF NOT EXISTS idx_cf_owner ON custom_frames(owner_uuid);");
        }
    }

    public synchronized void save(FrameRecord rec) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement("""
            INSERT OR REPLACE INTO custom_frames
            (id, owner_uuid, owner_name, name, world_name, origin_x, origin_y, origin_z, facing,
             width, height, media_type, source_url, price_paid, frame_count, frame_delays_csv,
             map_ids_csv, entity_uuids_csv, created_at)
            VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
            """)) {
            ps.setString(1, rec.id());
            ps.setString(2, rec.ownerUuid().toString());
            ps.setString(3, rec.ownerName());
            ps.setString(4, rec.name().toLowerCase());
            ps.setString(5, rec.worldName());
            ps.setInt(6, rec.originX());
            ps.setInt(7, rec.originY());
            ps.setInt(8, rec.originZ());
            ps.setString(9, rec.facing());
            ps.setInt(10, rec.width());
            ps.setInt(11, rec.height());
            ps.setString(12, rec.type().name());
            ps.setString(13, rec.sourceUrl());
            ps.setDouble(14, rec.pricePaid());
            ps.setInt(15, rec.frameCount());
            ps.setString(16, intsToCsv(rec.frameDelaysMs()));
            ps.setString(17, intsToCsv(rec.mapIds()));
            ps.setString(18, rec.entityUuids().stream().map(UUID::toString).collect(Collectors.joining(",")));
            ps.setLong(19, rec.createdAt());
            ps.executeUpdate();
        }
    }

    public synchronized boolean deleteById(String id) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement("DELETE FROM custom_frames WHERE id = ?")) {
            ps.setString(1, id);
            return ps.executeUpdate() > 0;
        }
    }

    public synchronized List<FrameRecord> loadAll() throws SQLException {
        List<FrameRecord> out = new ArrayList<>();
        try (Statement st = connection.createStatement();
             ResultSet rs = st.executeQuery("SELECT * FROM custom_frames ORDER BY created_at ASC")) {
            while (rs.next()) {
                out.add(readRow(rs));
            }
        }
        return out;
    }

    public synchronized List<FrameRecord> findByOwner(UUID ownerUuid) throws SQLException {
        List<FrameRecord> out = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement(
            "SELECT * FROM custom_frames WHERE owner_uuid = ? ORDER BY created_at ASC")) {
            ps.setString(1, ownerUuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(readRow(rs));
                }
            }
        }
        return out;
    }

    public synchronized Optional<FrameRecord> findByOwnerAndName(UUID ownerUuid, String name) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(
            "SELECT * FROM custom_frames WHERE owner_uuid = ? AND LOWER(name) = LOWER(?)")) {
            ps.setString(1, ownerUuid.toString());
            ps.setString(2, name);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(readRow(rs));
                }
            }
        }
        return Optional.empty();
    }

    private FrameRecord readRow(ResultSet rs) throws SQLException {
        String uuidsRaw = rs.getString("entity_uuids_csv");
        List<UUID> uuids = new ArrayList<>();
        if (uuidsRaw != null && !uuidsRaw.isBlank()) {
            for (String s : uuidsRaw.split(",")) {
                if (!s.isBlank()) {
                    uuids.add(UUID.fromString(s.trim()));
                }
            }
        }
        return new FrameRecord(
            rs.getString("id"),
            UUID.fromString(rs.getString("owner_uuid")),
            rs.getString("owner_name"),
            rs.getString("name"),
            rs.getString("world_name"),
            rs.getInt("origin_x"),
            rs.getInt("origin_y"),
            rs.getInt("origin_z"),
            rs.getString("facing"),
            rs.getInt("width"),
            rs.getInt("height"),
            FrameRecord.MediaType.valueOf(rs.getString("media_type")),
            rs.getString("source_url"),
            rs.getDouble("price_paid"),
            rs.getInt("frame_count"),
            csvToInts(rs.getString("frame_delays_csv")),
            csvToInts(rs.getString("map_ids_csv")),
            uuids,
            rs.getLong("created_at")
        );
    }

    private static String intsToCsv(int[] arr) {
        if (arr == null || arr.length == 0) return "";
        return Arrays.stream(arr).mapToObj(Integer::toString).collect(Collectors.joining(","));
    }

    private static int[] csvToInts(String csv) {
        if (csv == null || csv.isBlank()) return new int[0];
        String[] parts = csv.split(",");
        int[] out = new int[parts.length];
        for (int i = 0; i < parts.length; i++) {
            out[i] = Integer.parseInt(parts[i].trim());
        }
        return out;
    }

    @Override
    public synchronized void close() {
        if (connection != null) {
            try {
                connection.close();
            } catch (SQLException ignored) {
            }
            connection = null;
        }
    }
}
