package com.elfr8d.chichatuminecraft.db;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * DAO de persistencia del Mercado P2P (/mercado) sobre la conexión de {@link DatabaseManager}.
 * Todas las transiciones de estado usan UPDATE condicional atómico ({@code WHERE status = 'ACTIVE'})
 * y verifican {@code rowsAffected == 1}, de modo que dos jugadores jamás compran/cancelan la misma
 * orden (anti-dupe garantizado a nivel de BD, incluso con concurrencia o reinicios).
 */
public final class MarketRepository {

    public static final String STATUS_ACTIVE = "ACTIVE";
    public static final String STATUS_SOLD = "SOLD";
    public static final String STATUS_CANCELLED = "CANCELLED";
    public static final String STATUS_EXPIRED = "EXPIRED";

    public static final String TYPE_SELL = "SELL";
    public static final String TYPE_BUY = "BUY";

    private final DatabaseManager db;
    private final Logger logger;

    public MarketRepository(DatabaseManager db, Logger logger) {
        this.db = db;
        this.logger = logger != null ? logger : Logger.getLogger("MarketRepository");
    }

    /** Resultado de una entrega parcial atómica. */
    public record DeliveryResult(boolean applied, boolean completed) {}

    /** Registro de una orden de mercado (order_type 'SELL' | 'BUY'). */
    public record MarketOrder(
        long id,
        String orderType,
        String status,
        UUID sellerUuid,
        String sellerName,
        UUID buyerUuid,
        String buyerName,
        String itemId,
        String category,
        String itemBytesB64,
        int qtyTotal,
        int qtyRemaining,
        double unitPrice,
        double taxRate,
        double escrowSoles,
        long createdAt,
        long expiresAt,
        UUID targetUuid,
        String targetName
    ) {
        public boolean isPrivate() {
            return targetUuid != null;
        }
    }

    /** Inserta una orden SELL pública activa. Devuelve el id generado o -1 si falla. */
    public synchronized long insertSellOrder(UUID sellerUuid, String sellerName, String itemId,
            String category, String itemBytesB64, int qty, double unitPrice, double taxRate, long expiresAt) {
        return insertSellOrder(sellerUuid, sellerName, itemId, category, itemBytesB64, qty, unitPrice, taxRate, expiresAt, null, null);
    }

    /**
     * Inserta una orden SELL activa (pública si {@code targetUuid == null}, privada para un jugador en caso contrario).
     * Rechaza auto-venta privada ({@code targetUuid.equals(sellerUuid)}). Devuelve el id generado o -1 si falla.
     */
    public synchronized long insertSellOrder(UUID sellerUuid, String sellerName, String itemId,
            String category, String itemBytesB64, int qty, double unitPrice, double taxRate, long expiresAt,
            UUID targetUuid, String targetName) {
        if (sellerUuid == null) return -1L;
        if (targetUuid != null && targetUuid.equals(sellerUuid)) return -1L;
        String sql = """
            INSERT INTO market_orders(order_type, status, seller_uuid, seller_name, item_id, category,
                item_bytes_b64, qty_total, qty_remaining, unit_price, tax_rate, escrow_soles, created_at, expires_at,
                target_uuid, target_name)
            VALUES('SELL', 'ACTIVE', ?, ?, ?, ?, ?, ?, ?, ?, ?, 0.0, ?, ?, ?, ?)
            """;
        long now = System.currentTimeMillis();
        try (PreparedStatement ps = db.getConnection().prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, sellerUuid.toString());
            ps.setString(2, sellerName);
            ps.setString(3, itemId);
            ps.setString(4, category == null ? "MISC" : category);
            ps.setString(5, itemBytesB64 == null ? "" : itemBytesB64);
            ps.setInt(6, qty);
            ps.setInt(7, qty);
            ps.setDouble(8, unitPrice);
            ps.setDouble(9, taxRate);
            ps.setLong(10, now);
            ps.setLong(11, expiresAt);
            if (targetUuid != null) {
                ps.setString(12, targetUuid.toString());
                ps.setString(13, targetName != null ? targetName : "");
            } else {
                ps.setNull(12, Types.VARCHAR);
                ps.setNull(13, Types.VARCHAR);
            }
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) return keys.getLong(1);
            }
            return -1L;
        } catch (SQLException e) {
            logger.log(Level.WARNING, "[Market] Error insertando orden SELL", e);
            return -1L;
        }
    }

    /** Inserta una orden BUY activa con el escrow total congelado. Devuelve el id o -1. */
    public synchronized long insertBuyOrder(UUID buyerUuid, String buyerName, String itemId,
            String category, int qty, double unitPrice, double taxRate, long expiresAt) {
        double total = unitPrice * qty;
        String sql = """
            INSERT INTO market_orders(order_type, status, seller_uuid, seller_name, buyer_uuid, buyer_name,
                item_id, category, item_bytes_b64, qty_total, qty_remaining, unit_price, tax_rate, escrow_soles, created_at, expires_at)
            VALUES('BUY', 'ACTIVE', '', '', ?, ?, ?, ?, '', ?, ?, ?, ?, ?, ?, ?)
            """;
        long now = System.currentTimeMillis();
        try (PreparedStatement ps = db.getConnection().prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, buyerUuid.toString());
            ps.setString(2, buyerName);
            ps.setString(3, itemId);
            ps.setString(4, category == null ? "MISC" : category);
            ps.setInt(5, qty);
            ps.setInt(6, qty);
            ps.setDouble(7, unitPrice);
            ps.setDouble(8, taxRate);
            ps.setDouble(9, total);
            ps.setLong(10, now);
            ps.setLong(11, expiresAt);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) return keys.getLong(1);
            }
            return -1L;
        } catch (SQLException e) {
            logger.log(Level.WARNING, "[Market] Error insertando orden BUY", e);
            return -1L;
        }
    }

    /**
     * Entrega parcial atómica para BUY: descuenta cantidad y escrow con UPDATE condicional
     * (WHERE status='ACTIVE' AND qty_remaining >= ? AND escrow_soles >= ?) y marca COMPLETED
     * cuando la cantidad restante llega a 0. Devuelve si se aplicó y si quedó completada.
     */
    public synchronized DeliveryResult applyPartialDeliveryAtomic(long orderId, int qtyToDeliver, double escrowToDeduct) {
        String sql = """
            UPDATE market_orders
            SET qty_remaining = qty_remaining - ?,
                escrow_soles = escrow_soles - ?,
                status = CASE WHEN (qty_remaining - ?) <= 0 THEN 'COMPLETED' ELSE status END
            WHERE id = ? AND order_type = 'BUY' AND status = 'ACTIVE'
              AND qty_remaining >= ? AND escrow_soles >= ?
            RETURNING qty_remaining
            """;
        try (PreparedStatement ps = db.getConnection().prepareStatement(sql)) {
            ps.setInt(1, qtyToDeliver);
            ps.setDouble(2, escrowToDeduct);
            ps.setInt(3, qtyToDeliver);
            ps.setLong(4, orderId);
            ps.setInt(5, qtyToDeliver);
            ps.setDouble(6, escrowToDeduct);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return new DeliveryResult(true, rs.getInt(1) <= 0);
                }
            }
            return new DeliveryResult(false, false);
        } catch (SQLException e) {
            logger.log(Level.WARNING, "[Market] Error aplicando entrega parcial " + orderId, e);
            return new DeliveryResult(false, false);
        }
    }

    /**
     * Cancelación/expiración atómica de una orden BUY: lee el escrow restante actual y lo pone a 0
     * con UPDATE condicional (WHERE status='ACTIVE'), devolviendo exactamente el monto a reembolsar
     * (-1 si no había orden activa o falló). Anti-doble-reembolso garantizado por la condición.
     */
    public synchronized double cancelOrExpireBuyOrderAtomic(long orderId, String newStatus) {
        double escrow;
        String readSql = "SELECT escrow_soles FROM market_orders WHERE id = ? AND order_type = 'BUY' AND status = 'ACTIVE'";
        try (PreparedStatement ps = db.getConnection().prepareStatement(readSql)) {
            ps.setLong(1, orderId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return -1;
                escrow = rs.getDouble(1);
            }
        } catch (SQLException e) {
            logger.log(Level.WARNING, "[Market] Error leyendo escrow de " + orderId, e);
            return -1;
        }
        String updateSql = "UPDATE market_orders SET status = ?, escrow_soles = 0 WHERE id = ? AND order_type = 'BUY' AND status = 'ACTIVE'";
        try (PreparedStatement ps = db.getConnection().prepareStatement(updateSql)) {
            ps.setString(1, newStatus);
            ps.setLong(2, orderId);
            if (ps.executeUpdate() == 1) return escrow;
        } catch (SQLException e) {
            logger.log(Level.WARNING, "[Market] Error cancelando orden BUY " + orderId, e);
        }
        return -1;
    }

    public synchronized List<MarketOrder> listActiveBuyOrders(int limit) {
        List<MarketOrder> out = new ArrayList<>();
        String sql = "SELECT * FROM market_orders WHERE order_type='BUY' AND status='ACTIVE' ORDER BY id DESC LIMIT ?";
        try (PreparedStatement ps = db.getConnection().prepareStatement(sql)) {
            ps.setInt(1, Math.max(1, Math.min(limit, 500)));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) out.add(mapOrder(rs));
            }
        } catch (SQLException e) {
            logger.log(Level.WARNING, "[Market] Error listando órdenes BUY", e);
        }
        return out;
    }

    public synchronized List<MarketOrder> listActiveBuyOrdersByBuyer(UUID buyerUuid) {
        List<MarketOrder> out = new ArrayList<>();
        String sql = "SELECT * FROM market_orders WHERE order_type='BUY' AND buyer_uuid=? AND status='ACTIVE' ORDER BY id DESC LIMIT 200";
        try (PreparedStatement ps = db.getConnection().prepareStatement(sql)) {
            ps.setString(1, buyerUuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) out.add(mapOrder(rs));
            }
        } catch (SQLException e) {
            logger.log(Level.WARNING, "[Market] Error listando encargos del comprador", e);
        }
        return out;
    }

    public synchronized Optional<MarketOrder> getOrder(long id) {
        String sql = "SELECT * FROM market_orders WHERE id = ?";
        try (PreparedStatement ps = db.getConnection().prepareStatement(sql)) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return Optional.of(mapOrder(rs));
            }
        } catch (SQLException e) {
            logger.log(Level.WARNING, "[Market] Error leyendo orden " + id, e);
        }
        return Optional.empty();
    }

    public synchronized int countActiveOrders(UUID sellerUuid) {
        String sql = "SELECT COUNT(*) FROM market_orders WHERE order_type = 'SELL' AND seller_uuid = ? AND status = 'ACTIVE'";
        try (PreparedStatement ps = db.getConnection().prepareStatement(sql)) {
            ps.setString(1, sellerUuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return rs.getInt(1);
            }
        } catch (SQLException e) {
            logger.log(Level.WARNING, "[Market] Error contando órdenes activas", e);
        }
        return 0;
    }

    public synchronized int countActiveBuyOrders(UUID buyerUuid) {
        String sql = "SELECT COUNT(*) FROM market_orders WHERE order_type='BUY' AND buyer_uuid = ? AND status = 'ACTIVE'";
        try (PreparedStatement ps = db.getConnection().prepareStatement(sql)) {
            ps.setString(1, buyerUuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return rs.getInt(1);
            }
        } catch (SQLException e) {
            logger.log(Level.WARNING, "[Market] Error contando encargos activos", e);
        }
        return 0;
    }

    /** Cuenta el total combinado de órdenes activas (SELL + BUY) de un jugador. */
    public synchronized int countTotalActiveOrders(UUID ownerUuid) {
        String sql = """
            SELECT COUNT(*) FROM market_orders
            WHERE status = 'ACTIVE'
              AND ((order_type = 'SELL' AND seller_uuid = ?)
                OR (order_type = 'BUY' AND buyer_uuid = ?))
            """;
        String id = ownerUuid.toString();
        try (PreparedStatement ps = db.getConnection().prepareStatement(sql)) {
            ps.setString(1, id);
            ps.setString(2, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return rs.getInt(1);
            }
        } catch (SQLException e) {
            logger.log(Level.WARNING, "[Market] Error contando total de órdenes activas", e);
        }
        return 0;
    }

    public synchronized List<MarketOrder> listActiveSellOrders(int limit) {
        List<MarketOrder> out = new ArrayList<>();
        String sql = "SELECT * FROM market_orders WHERE order_type='SELL' AND status='ACTIVE' ORDER BY id DESC LIMIT ?";
        try (PreparedStatement ps = db.getConnection().prepareStatement(sql)) {
            ps.setInt(1, Math.max(1, Math.min(limit, 500)));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) out.add(mapOrder(rs));
            }
        } catch (SQLException e) {
            logger.log(Level.WARNING, "[Market] Error listando órdenes SELL", e);
        }
        return out;
    }

    public synchronized List<MarketOrder> listActiveSellOrdersBySeller(UUID sellerUuid) {
        List<MarketOrder> out = new ArrayList<>();
        String sql = "SELECT * FROM market_orders WHERE order_type='SELL' AND seller_uuid=? AND status='ACTIVE' ORDER BY id DESC LIMIT 200";
        try (PreparedStatement ps = db.getConnection().prepareStatement(sql)) {
            ps.setString(1, sellerUuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) out.add(mapOrder(rs));
            }
        } catch (SQLException e) {
            logger.log(Level.WARNING, "[Market] Error listando ventas del vendedor", e);
        }
        return out;
    }

    public synchronized List<MarketOrder> findExpiredActiveOrders(long now) {
        List<MarketOrder> out = new ArrayList<>();
        String sql = "SELECT * FROM market_orders WHERE status='ACTIVE' AND expires_at <= ? ORDER BY id ASC";
        try (PreparedStatement ps = db.getConnection().prepareStatement(sql)) {
            ps.setLong(1, now);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) out.add(mapOrder(rs));
            }
        } catch (SQLException e) {
            logger.log(Level.WARNING, "[Market] Error buscando órdenes expiradas", e);
        }
        return out;
    }

    /**
     * Transición atómica ACTIVE -> SOLD.
     * Exige en el mismo WHERE atómico que el comprador no sea el vendedor y que la orden sea pública
     * o privada dirigida específicamente a {@code buyerUuid}. Devuelve true solo si esta llamada ganó la compra.
     */
    public synchronized boolean markSold(long id, UUID buyerUuid, String buyerName) {
        if (buyerUuid == null) return false;
        String buyerStr = buyerUuid.toString();
        String sql = """
            UPDATE market_orders
            SET status = 'SOLD', buyer_uuid = ?, buyer_name = ?
            WHERE id = ? AND order_type = 'SELL' AND status = 'ACTIVE'
              AND seller_uuid <> ?
              AND (target_uuid IS NULL OR target_uuid = ?)
            """;
        try (PreparedStatement ps = db.getConnection().prepareStatement(sql)) {
            ps.setString(1, buyerStr);
            ps.setString(2, buyerName == null ? "" : buyerName);
            ps.setLong(3, id);
            ps.setString(4, buyerStr);
            ps.setString(5, buyerStr);
            return ps.executeUpdate() == 1;
        } catch (SQLException e) {
            logger.log(Level.WARNING, "[Market] Error marcando SOLD " + id, e);
            return false;
        }
    }

    /**
     * Transición atómica ACTIVE -> CANCELLED verificando propiedad del vendedor en SQLite.
     * Exige {@code rowsAffected == 1} antes de devolver el ítem (anti-dupe frente a compra concurrente).
     */
    public synchronized boolean markCancelledBySeller(long id, UUID sellerUuid) {
        if (sellerUuid == null) return false;
        String sql = "UPDATE market_orders SET status = 'CANCELLED' WHERE id = ? AND order_type = 'SELL' AND seller_uuid = ? AND status = 'ACTIVE'";
        try (PreparedStatement ps = db.getConnection().prepareStatement(sql)) {
            ps.setLong(1, id);
            ps.setString(2, sellerUuid.toString());
            return ps.executeUpdate() == 1;
        } catch (SQLException e) {
            logger.log(Level.WARNING, "[Market] Error retirando orden SELL " + id, e);
            return false;
        }
    }

    /**
     * Edita atómicamente solo el precio unitario (y la tasa de impuesto derivada) de una orden SELL activa del vendedor.
     * Nunca modifica cantidad ni ítem. Devuelve true solo si {@code rowsAffected == 1}.
     */
    public synchronized boolean updateSellPriceAtomic(long id, UUID sellerUuid, double newUnitPrice, double newTaxRate) {
        if (sellerUuid == null || !Double.isFinite(newUnitPrice) || newUnitPrice <= 0.0
                || !Double.isFinite(newTaxRate) || newTaxRate < 0.0) {
            return false;
        }
        String sql = "UPDATE market_orders SET unit_price = ?, tax_rate = ? WHERE id = ? AND order_type = 'SELL' AND seller_uuid = ? AND status = 'ACTIVE'";
        try (PreparedStatement ps = db.getConnection().prepareStatement(sql)) {
            ps.setDouble(1, newUnitPrice);
            ps.setDouble(2, newTaxRate);
            ps.setLong(3, id);
            ps.setString(4, sellerUuid.toString());
            return ps.executeUpdate() == 1;
        } catch (SQLException e) {
            logger.log(Level.WARNING, "[Market] Error editando precio de orden SELL " + id, e);
            return false;
        }
    }

    /** Transición atómica ACTIVE -> CANCELLED. Devuelve true solo si esta llamada ganó la cancelación. */
    public synchronized boolean markCancelled(long id) {
        String sql = "UPDATE market_orders SET status='CANCELLED' WHERE id=? AND status='ACTIVE'";
        try (PreparedStatement ps = db.getConnection().prepareStatement(sql)) {
            ps.setLong(1, id);
            return ps.executeUpdate() == 1;
        } catch (SQLException e) {
            logger.log(Level.WARNING, "[Market] Error marcando CANCELLED " + id, e);
            return false;
        }
    }

    /** Transición atómica ACTIVE -> EXPIRED. Devuelve true solo si esta llamada ganó la expiración. */
    public synchronized boolean markExpired(long id) {
        String sql = "UPDATE market_orders SET status='EXPIRED' WHERE id=? AND status='ACTIVE'";
        try (PreparedStatement ps = db.getConnection().prepareStatement(sql)) {
            ps.setLong(1, id);
            return ps.executeUpdate() == 1;
        } catch (SQLException e) {
            logger.log(Level.WARNING, "[Market] Error marcando EXPIRED " + id, e);
            return false;
        }
    }

    private MarketOrder mapOrder(ResultSet rs) throws SQLException {
        String seller = rs.getString("seller_uuid");
        String buyer = rs.getString("buyer_uuid");
        String target = rs.getString("target_uuid");
        UUID targetUuid = (target == null || target.isEmpty()) ? null : UUID.fromString(target);
        String targetName = targetUuid == null ? null : rs.getString("target_name");
        return new MarketOrder(
            rs.getLong("id"),
            rs.getString("order_type"),
            rs.getString("status"),
            (seller == null || seller.isEmpty()) ? null : UUID.fromString(seller),
            rs.getString("seller_name"),
            (buyer == null || buyer.isEmpty()) ? null : UUID.fromString(buyer),
            rs.getString("buyer_name"),
            rs.getString("item_id"),
            rs.getString("category"),
            rs.getString("item_bytes_b64"),
            rs.getInt("qty_total"),
            rs.getInt("qty_remaining"),
            rs.getDouble("unit_price"),
            rs.getDouble("tax_rate"),
            rs.getDouble("escrow_soles"),
            rs.getLong("created_at"),
            rs.getLong("expires_at"),
            targetUuid,
            targetName
        );
    }
}
