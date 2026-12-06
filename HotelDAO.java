import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Data access object: every SQL statement for the hotel lives in this class. */
public class HotelDAO {
    // ---- MySQL login. Override with the DB_URL / DB_USER / DB_PASSWORD environment variables,
    // ---- or edit the defaults below to match your local MySQL setup.
    private static final String URL = env("DB_URL",
            "jdbc:mysql://localhost:3306/hotel_db?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC");
    private static final String USER = env("DB_USER", "root");
    private static final String PASSWORD = env("DB_PASSWORD", "");

    private static String env(String name, String fallback) {
        String v = System.getenv(name);
        return (v == null || v.isEmpty()) ? fallback : v;
    }

    private static final String UPSERT_ROOM =
            "INSERT INTO rooms (room_number, category, is_ac, max_occupancy, price_per_night, status, is_active) "
          + "VALUES (?, ?, ?, ?, ?, ?, 1) "
          + "ON DUPLICATE KEY UPDATE category = VALUES(category), is_ac = VALUES(is_ac), "
          + "max_occupancy = VALUES(max_occupancy), price_per_night = VALUES(price_per_night), "
          + "status = VALUES(status), is_active = 1";

    private Connection connect() throws SQLException {
        return DriverManager.getConnection(URL, USER, PASSWORD);
    }

    // ================= Rooms =================

    public int countRooms() throws SQLException {
        try (Connection c = connect();
             Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM rooms")) {
            rs.next();
            return rs.getInt(1);
        }
    }

    private void bindRoom(PreparedStatement ps, Room r) throws SQLException {
        ps.setInt(1, r.getRoomNumber());
        ps.setString(2, r.getCategory().name());
        ps.setBoolean(3, r.isAc());
        ps.setInt(4, r.getMaxOccupancy());
        ps.setInt(5, r.getPricePerNight());
        ps.setString(6, r.getStatus().name());
    }

    /** Inserts several rooms in one transaction (used for the preloaded sample data). */
    public void insertRooms(List<Room> rooms) throws SQLException {
        try (Connection c = connect()) {
            c.setAutoCommit(false);
            try (PreparedStatement ps = c.prepareStatement(UPSERT_ROOM)) {
                for (Room r : rooms) {
                    bindRoom(ps, r);
                    ps.executeUpdate();
                }
                c.commit();
            } catch (SQLException e) {
                c.rollback();
                throw e;
            }
        }
    }

    /** Adds a room; a previously removed room with the same number is brought back. */
    public void insertRoom(Room room) throws SQLException {
        try (Connection c = connect(); PreparedStatement ps = c.prepareStatement(UPSERT_ROOM)) {
            bindRoom(ps, room);
            ps.executeUpdate();
        }
    }

    /** active = true: rooms in the hotel; active = false: removed rooms kept for booking history. */
    public List<Room> loadRooms(boolean active) throws SQLException {
        String sql = "SELECT room_number, category, is_ac, max_occupancy, price_per_night, status "
                   + "FROM rooms WHERE is_active = ? ORDER BY room_number";
        List<Room> result = new ArrayList<>();
        try (Connection c = connect(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setBoolean(1, active);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Room r = new Room(rs.getInt("room_number"),
                            RoomCategory.valueOf(rs.getString("category")),
                            rs.getBoolean("is_ac"),
                            rs.getInt("max_occupancy"),
                            rs.getInt("price_per_night"));
                    r.setStatus(RoomStatus.valueOf(rs.getString("status")));
                    result.add(r);
                }
            }
        }
        return result;
    }

    public void updateRoomDetails(int number, RoomCategory category, boolean ac, int occupancy, int price)
            throws SQLException {
        String sql = "UPDATE rooms SET category = ?, is_ac = ?, max_occupancy = ?, price_per_night = ? "
                   + "WHERE room_number = ?";
        try (Connection c = connect(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, category.name());
            ps.setBoolean(2, ac);
            ps.setInt(3, occupancy);
            ps.setInt(4, price);
            ps.setInt(5, number);
            ps.executeUpdate();
        }
    }

    public void updateRoomStatus(int number, RoomStatus status) throws SQLException {
        try (Connection c = connect();
             PreparedStatement ps = c.prepareStatement("UPDATE rooms SET status = ? WHERE room_number = ?")) {
            ps.setString(1, status.name());
            ps.setInt(2, number);
            ps.executeUpdate();
        }
    }

    /** Rooms are never deleted, so old bookings keep their room; they are just hidden. */
    public void deactivateRoom(int number) throws SQLException {
        try (Connection c = connect();
             PreparedStatement ps = c.prepareStatement("UPDATE rooms SET is_active = 0 WHERE room_number = ?")) {
            ps.setInt(1, number);
            ps.executeUpdate();
        }
    }

    // ================= Bookings =================

    public void insertBooking(Booking b) throws SQLException {
        String sql = "INSERT INTO bookings (booking_id, customer_name, customer_phone, room_number, guests, "
                   + "check_in, check_out, price_per_night, status) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (Connection c = connect(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, b.getBookingId());
            ps.setString(2, b.getCustomer().getName());
            ps.setString(3, b.getCustomer().getPhone());
            ps.setInt(4, b.getRoom().getRoomNumber());
            ps.setInt(5, b.getGuests());
            ps.setDate(6, java.sql.Date.valueOf(b.getCheckIn()));
            ps.setDate(7, java.sql.Date.valueOf(b.getCheckOut()));
            ps.setInt(8, b.getPricePerNight());
            ps.setString(9, b.getStatus().name());
            ps.executeUpdate();
        }
    }

    public void updateBookingStatus(String bookingId, BookingStatus status) throws SQLException {
        try (Connection c = connect();
             PreparedStatement ps = c.prepareStatement("UPDATE bookings SET status = ? WHERE booking_id = ?")) {
            ps.setString(1, status.name());
            ps.setString(2, bookingId);
            ps.executeUpdate();
        }
    }

    /** Booking becomes Checked In and the room Occupied, together or not at all. */
    public void checkIn(String bookingId, int roomNumber) throws SQLException {
        changeStay(bookingId, BookingStatus.CHECKED_IN, roomNumber, RoomStatus.OCCUPIED);
    }

    /** Booking becomes Completed and the room Under Cleaning, together or not at all. */
    public void checkOut(String bookingId, int roomNumber) throws SQLException {
        changeStay(bookingId, BookingStatus.COMPLETED, roomNumber, RoomStatus.UNDER_CLEANING);
    }

    private void changeStay(String bookingId, BookingStatus bookingStatus, int roomNumber, RoomStatus roomStatus)
            throws SQLException {
        try (Connection c = connect()) {
            c.setAutoCommit(false);
            try (PreparedStatement pb = c.prepareStatement("UPDATE bookings SET status = ? WHERE booking_id = ?");
                 PreparedStatement pr = c.prepareStatement("UPDATE rooms SET status = ? WHERE room_number = ?")) {
                pb.setString(1, bookingStatus.name());
                pb.setString(2, bookingId);
                pb.executeUpdate();
                pr.setString(1, roomStatus.name());
                pr.setInt(2, roomNumber);
                pr.executeUpdate();
                c.commit();
            } catch (SQLException e) {
                c.rollback();
                throw e;
            }
        }
    }

    /** Highest numeric part of any stored Booking ID (0 if there are none). */
    public int maxBookingNumber() throws SQLException {
        try (Connection c = connect();
             Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT MAX(CAST(SUBSTRING(booking_id, 3) AS UNSIGNED)) FROM bookings")) {
            rs.next();
            return rs.getInt(1);
        }
    }

    public List<Booking> loadBookings(Map<Integer, Room> roomsByNumber) throws SQLException {
        String sql = "SELECT booking_id, customer_name, customer_phone, room_number, guests, check_in, "
                   + "check_out, price_per_night, status FROM bookings ORDER BY LENGTH(booking_id), booking_id";
        List<Booking> result = new ArrayList<>();
        try (Connection c = connect();
             Statement st = c.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) {
                Room room = roomsByNumber.get(rs.getInt("room_number"));
                if (room == null) {
                    throw new SQLException("Booking " + rs.getString("booking_id") + " refers to a missing room.");
                }
                LocalDate in = rs.getDate("check_in").toLocalDate();
                LocalDate out = rs.getDate("check_out").toLocalDate();
                result.add(new Booking(rs.getString("booking_id"),
                        new Customer(rs.getString("customer_name"), rs.getString("customer_phone")),
                        room, rs.getInt("guests"), in, out, rs.getInt("price_per_night"),
                        BookingStatus.valueOf(rs.getString("status"))));
            }
        }
        return result;
    }
}
