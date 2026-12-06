import java.time.LocalDate;
import java.util.List;

public class Admin {
    // username -> password. Add or remove admins here.
    private static final java.util.Map<String, String> ADMINS = java.util.Map.of(
            "admin", "admin123",
            "pranav", "pranav123",
            "jasheel", "jasheel123"
    );
    private static final int MAX_LOGIN_ATTEMPTS = 3;

    private final Hotel hotel;

    private interface Action {
        void run() throws HotelException;
    }

    public Admin(Hotel hotel) {
        this.hotel = hotel;
    }

    // ================= Authentication =================

    public boolean authenticate(String user, String pass) {
        return ADMINS.containsKey(user) && ADMINS.get(user).equals(pass);
    }

    public boolean login() {
        System.out.println("\n--- ADMIN LOGIN ---");
        for (int attempt = 1; attempt <= MAX_LOGIN_ATTEMPTS; attempt++) {
            String user = InputHelper.readLine("Username: ").trim();
            String pass = InputHelper.readLine("Password: ").trim();
            if (authenticate(user, pass)) {
                System.out.println("Login successful. Welcome, administrator!");
                return true;
            }
            System.out.println("  [Error] Invalid credentials. Attempts left: " + (MAX_LOGIN_ATTEMPTS - attempt));
        }
        System.out.println("Too many failed attempts. Returning to main menu.");
        return false;
    }

    private void attempt(Action action) {
        try {
            action.run();
        } catch (HotelException e) {
            System.out.println("  [Error] " + e.getMessage());
        }
    }

    // ================= Main admin menu =================

    public void showMenu() {
        boolean running = true;
        while (running) {
            System.out.println("\n========== ADMIN MENU ==========");
            System.out.println("1. Hotel Overview");
            System.out.println("2. Room Management");
            System.out.println("3. Housekeeping Management");
            System.out.println("4. Booking Management");
            System.out.println("5. Check-in / Check-out");
            System.out.println("6. Logout");
            int choice = InputHelper.readInt("Enter choice: ", 1, 6);
            switch (choice) {
                case 1: viewOverview(); break;
                case 2: roomMenu(); break;
                case 3: housekeepingMenu(); break;
                case 4: bookingMenu(); break;
                case 5: checkInOutMenu(); break;
                case 6:
                    System.out.println("Logged out.");
                    running = false;
                    break;
                default: break;
            }
        }
    }

    // ================= A. Overview =================

    private void viewOverview() {
        System.out.println("\n===== HOTEL OVERVIEW: " + hotel.getName() + " =====");
        System.out.println("  Total rooms             : " + hotel.getTotalRooms());
        System.out.println("  Available rooms         : " + hotel.countByStatus(RoomStatus.AVAILABLE));
        System.out.println("  Occupied rooms          : " + hotel.countByStatus(RoomStatus.OCCUPIED));
        System.out.println("  Rooms under cleaning    : " + hotel.countByStatus(RoomStatus.UNDER_CLEANING));
        System.out.println("  Rooms under maintenance : " + hotel.countByStatus(RoomStatus.UNDER_MAINTENANCE));
        System.out.println("  Total active bookings   : " + hotel.countActiveBookings()
                + " (" + hotel.getBookingsByStatus(BookingStatus.CONFIRMED).size() + " confirmed, "
                + hotel.getBookingsByStatus(BookingStatus.CHECKED_IN).size() + " checked in)");
    }

    // ================= B. Room management =================

    private void roomMenu() {
        boolean back = false;
        while (!back) {
            System.out.println("\n---------- ROOM MANAGEMENT ----------");
            System.out.println("1. View all rooms");
            System.out.println("2. Add new room");
            System.out.println("3. Remove room");
            System.out.println("4. Modify room details");
            System.out.println("5. Search room by number");
            System.out.println("6. Filter rooms by category");
            System.out.println("7. Filter rooms by AC / Non-AC");
            System.out.println("8. View rooms by status");
            System.out.println("9. Back");
            int choice = InputHelper.readInt("Enter choice: ", 1, 9);
            switch (choice) {
                case 1:
                    System.out.println("\nAll rooms (" + hotel.getTotalRooms() + "):");
                    Room.printTable(hotel.getAllRooms(), true);
                    break;
                case 2: addRoom(); break;
                case 3: removeRoom(); break;
                case 4: modifyRoom(); break;
                case 5: searchRoom(); break;
                case 6: {
                    final RoomCategory cat = InputHelper.readCategory();
                    Room.printTable(hotel.filterRooms(r -> r.getCategory() == cat), true);
                    break;
                }
                case 7: {
                    final boolean ac = InputHelper.readAc();
                    Room.printTable(hotel.filterRooms(r -> r.isAc() == ac), true);
                    break;
                }
                case 8: {
                    RoomStatus status = InputHelper.readStatus();
                    System.out.println("\nRooms with status \"" + status + "\":");
                    Room.printTable(hotel.getRoomsByStatus(status), true);
                    break;
                }
                case 9: back = true; break;
                default: break;
            }
        }
    }

    private void addRoom() {
        System.out.println("\n--- Add New Room ---");
        int number = InputHelper.readInt("Room number: ", 1, 99999);
        if (hotel.findRoom(number) != null) {
            System.out.println("  [Error] Room " + number + " already exists.");
            return;
        }
        RoomCategory category = InputHelper.readCategory();
        boolean ac = InputHelper.readAc();
        if (!category.supportsAc(ac)) {
            System.out.println("  [Error] " + category + " rooms are only offered as AC.");
            return;
        }
        int occupancy = InputHelper.readInt("Maximum occupancy (1-" + Hotel.MAX_OCCUPANCY_LIMIT + "): ",
                1, Hotel.MAX_OCCUPANCY_LIMIT);
        int suggested = category.getSuggestedPrice(ac);
        int price = InputHelper.readInt("Price per night in Rs. (0 = suggested Rs. " + suggested + "): ", 0, 1000000);
        if (price == 0) price = suggested;
        final int fPrice = price;
        attempt(() -> {
            hotel.addRoom(number, category, ac, occupancy, fPrice);
            System.out.println("Room " + number + " added successfully.");
        });
    }

    private void removeRoom() {
        System.out.println("\n--- Remove Room ---");
        int number = InputHelper.readInt("Room number to remove: ", 1, 99999);
        attempt(() -> {
            Room room = hotel.requireRoom(number);
            if (hotel.hasActiveBookings(room)) {
                throw new HotelException("Room " + number + " has active bookings and cannot be removed.");
            }
            if (InputHelper.readYesNo("Remove " + room + "? (y/n): ")) {
                hotel.removeRoom(number);
                System.out.println("Room " + number + " removed.");
            } else {
                System.out.println("Removal cancelled.");
            }
        });
    }

    private void modifyRoom() {
        System.out.println("\n--- Modify Room ---");
        int number = InputHelper.readInt("Room number to modify: ", 1, 99999);
        Room room = hotel.findRoom(number);
        if (room == null) {
            System.out.println("  [Error] Room " + number + " does not exist.");
            return;
        }
        RoomCategory category = room.getCategory();
        boolean ac = room.isAc();
        int occupancy = room.getMaxOccupancy();
        int price = room.getPricePerNight();
        boolean editing = true;
        while (editing) {
            System.out.println("\nCurrent (unsaved) values for room " + number + ": " + category + ", "
                    + (ac ? "AC" : "Non-AC") + ", max " + occupancy + " guests, Rs. " + price + "/night");
            System.out.println("1. Change category");
            System.out.println("2. Change AC / Non-AC");
            System.out.println("3. Change maximum occupancy");
            System.out.println("4. Change price per night");
            System.out.println("5. Save changes");
            System.out.println("6. Discard changes");
            int choice = InputHelper.readInt("Enter choice: ", 1, 6);
            switch (choice) {
                case 1: category = InputHelper.readCategory(); break;
                case 2: ac = InputHelper.readAc(); break;
                case 3: occupancy = InputHelper.readInt("New maximum occupancy: ", 1, Hotel.MAX_OCCUPANCY_LIMIT); break;
                case 4: price = InputHelper.readInt("New price per night (Rs.): ", 1, 1000000); break;
                case 5: {
                    final RoomCategory fc = category;
                    final boolean fa = ac;
                    final int fo = occupancy;
                    final int fp = price;
                    try {
                        hotel.updateRoom(number, fc, fa, fo, fp);
                        System.out.println("Room " + number + " updated.");
                        editing = false;
                    } catch (HotelException e) {
                        System.out.println("  [Error] " + e.getMessage() + " Adjust the values and try again.");
                    }
                    break;
                }
                case 6:
                    System.out.println("Changes discarded.");
                    editing = false;
                    break;
                default: break;
            }
        }
    }

    private void searchRoom() {
        int number = InputHelper.readInt("Room number to search: ", 1, 99999);
        Room room = hotel.findRoom(number);
        if (room == null) {
            System.out.println("  Room " + number + " not found.");
            return;
        }
        List<Room> single = new java.util.ArrayList<>();
        single.add(room);
        Room.printTable(single, true);
        List<Booking> active = hotel.getActiveBookingsForRoom(room);
        if (!active.isEmpty()) {
            System.out.println("\nActive bookings for this room:");
            Booking.printTable(active);
        }
    }

    // ================= C. Housekeeping =================

    private void housekeepingMenu() {
        boolean back = false;
        while (!back) {
            System.out.println("\n---------- HOUSEKEEPING ----------");
            System.out.println("1. View rooms under cleaning");
            System.out.println("2. Mark occupied room as Under Cleaning (after checkout)");
            System.out.println("3. Mark cleaning completed (room becomes Available)");
            System.out.println("4. Mark room as Under Maintenance");
            System.out.println("5. Restore room from maintenance (becomes Available)");
            System.out.println("6. View rooms under maintenance");
            System.out.println("7. Back");
            int choice = InputHelper.readInt("Enter choice: ", 1, 7);
            switch (choice) {
                case 1:
                    Room.printTable(hotel.getRoomsByStatus(RoomStatus.UNDER_CLEANING), true);
                    break;
                case 2: {
                    int n = InputHelper.readInt("Room number: ", 1, 99999);
                    attempt(() -> {
                        hotel.markUnderCleaning(n);
                        System.out.println("Room " + n + " is now Under Cleaning.");
                    });
                    break;
                }
                case 3: {
                    Room.printTable(hotel.getRoomsByStatus(RoomStatus.UNDER_CLEANING), true);
                    int n = InputHelper.readInt("Room number whose cleaning is complete: ", 1, 99999);
                    attempt(() -> {
                        hotel.completeCleaning(n);
                        System.out.println("Cleaning completed. Room " + n + " is now Available.");
                    });
                    break;
                }
                case 4: {
                    int n = InputHelper.readInt("Room number to send for maintenance: ", 1, 99999);
                    attempt(() -> {
                        hotel.markUnderMaintenance(n);
                        System.out.println("Room " + n + " is now Under Maintenance.");
                    });
                    break;
                }
                case 5: {
                    Room.printTable(hotel.getRoomsByStatus(RoomStatus.UNDER_MAINTENANCE), true);
                    int n = InputHelper.readInt("Room number whose maintenance is complete: ", 1, 99999);
                    attempt(() -> {
                        hotel.completeMaintenance(n);
                        System.out.println("Maintenance completed. Room " + n + " is now Available.");
                    });
                    break;
                }
                case 6:
                    Room.printTable(hotel.getRoomsByStatus(RoomStatus.UNDER_MAINTENANCE), true);
                    break;
                case 7: back = true; break;
                default: break;
            }
        }
    }

    // ================= D. Booking management =================

    private void bookingMenu() {
        boolean back = false;
        while (!back) {
            System.out.println("\n---------- BOOKING MANAGEMENT ----------");
            System.out.println("1. View current bookings (confirmed / checked in)");
            System.out.println("2. View completed bookings");
            System.out.println("3. View cancelled bookings");
            System.out.println("4. Search booking by ID (with customer details)");
            System.out.println("5. Cancel a booking");
            System.out.println("6. View total revenue (completed bookings)");
            System.out.println("7. Back");
            int choice = InputHelper.readInt("Enter choice: ", 1, 7);
            switch (choice) {
                case 1:
                    Booking.printTable(hotel.getBookingsByStatus(BookingStatus.CONFIRMED, BookingStatus.CHECKED_IN));
                    break;
                case 2:
                    Booking.printTable(hotel.getBookingsByStatus(BookingStatus.COMPLETED));
                    break;
                case 3:
                    Booking.printTable(hotel.getBookingsByStatus(BookingStatus.CANCELLED));
                    break;
                case 4: {
                    String id = InputHelper.readLine("Booking ID: ");
                    attempt(() -> hotel.requireBooking(id).printDetails());
                    break;
                }
                case 5: {
                    Booking.printTable(hotel.getBookingsByStatus(BookingStatus.CONFIRMED));
                    String id = InputHelper.readLine("Booking ID to cancel (blank to go back): ");
                    if (id.trim().isEmpty()) break;
                    attempt(() -> {
                        Booking b = hotel.requireBooking(id);
                        if (InputHelper.readYesNo("Cancel booking " + b.getBookingId() + " for "
                                + b.getCustomer().getName() + "? (y/n): ")) {
                            hotel.cancelBooking(id);
                            System.out.println("Booking " + b.getBookingId() + " cancelled.");
                        } else {
                            System.out.println("Cancellation aborted.");
                        }
                    });
                    break;
                }
                case 6:
                    System.out.println("Total revenue from completed bookings: Rs. " + hotel.getTotalRevenue());
                    break;
                case 7: back = true; break;
                default: break;
            }
        }
    }

    // ================= E. Check-in / Check-out =================

    private void checkInOutMenu() {
        boolean back = false;
        while (!back) {
            System.out.println("\n---------- CHECK-IN / CHECK-OUT ----------");
            System.out.println("1. Check in a customer");
            System.out.println("2. Check out a customer");
            System.out.println("3. Back");
            int choice = InputHelper.readInt("Enter choice: ", 1, 3);
            switch (choice) {
                case 1: checkIn(); break;
                case 2: checkOut(); break;
                case 3: back = true; break;
                default: break;
            }
        }
    }

    private void checkIn() {
        System.out.println("\nConfirmed reservations:");
        Booking.printTable(hotel.getBookingsByStatus(BookingStatus.CONFIRMED));
        String id = InputHelper.readLine("Booking ID to check in (blank to go back): ");
        if (id.trim().isEmpty()) return;
        attempt(() -> {
            Booking b = hotel.requireBooking(id);
            if (b.getStatus() == BookingStatus.CONFIRMED && LocalDate.now().isBefore(b.getCheckIn())) {
                if (!InputHelper.readYesNo("Reservation starts on " + b.getCheckIn()
                        + " (today is " + LocalDate.now() + "). Check in early? (y/n): ")) {
                    System.out.println("Check-in aborted.");
                    return;
                }
            }
            hotel.checkIn(id);
            System.out.println("Checked in " + b.getCustomer().getName() + ". Room "
                    + b.getRoom().getRoomNumber() + " is now Occupied.");
        });
    }

    private void checkOut() {
        System.out.println("\nCurrently checked-in guests:");
        Booking.printTable(hotel.getBookingsByStatus(BookingStatus.CHECKED_IN));
        String id = InputHelper.readLine("Booking ID to check out (blank to go back): ");
        if (id.trim().isEmpty()) return;
        attempt(() -> {
            Booking b = hotel.checkOut(id);
            System.out.println("Checked out " + b.getCustomer().getName() + ". Room "
                    + b.getRoom().getRoomNumber() + " is now Under Cleaning.");
            System.out.println("Amount billed: Rs. " + b.getTotalAmount());
        });
    }
}
