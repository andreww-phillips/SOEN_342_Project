import java.sql.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

public class ScheduleRepository {
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss.SSSSSSSSS");
    private final Database database;

    private record SlotPeriod(String start, String end) {}

    public ScheduleRepository(Database database) {
        this.database = database;
    }

    public Map<String, Schedule> loadAll() throws SQLException {
        Map<String, Schedule> schedules = new LinkedHashMap<>();
        Map<Long, TimeSlot> slots = new HashMap<>();
        try (Connection connection = database.connect()) {
            connection.setAutoCommit(false);
            try (PreparedStatement statement = connection.prepareStatement("""
                    SELECT p.professional_id, p.name, p.profession FROM healthcare_professional p
                    JOIN schedule s ON s.professional_id = p.professional_id ORDER BY p.rowid
                    """); ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    HealthcareProfessional professional = new HealthcareProfessional(rows.getString("professional_id"),
                            rows.getString("name"), rows.getString("profession"));
                    schedules.put(professional.getProfessionalId(), new Schedule(professional));
                }
            }
            try (PreparedStatement statement = connection.prepareStatement("""
                    SELECT ps.professional_id, s.specialty_id, s.name FROM professional_specialty ps
                    JOIN specialty s ON s.specialty_id = ps.specialty_id ORDER BY ps.rowid
                    """); ResultSet rows = statement.executeQuery()) {
                Map<String, Specialty> specialties = new HashMap<>();
                while (rows.next()) {
                    String id = rows.getString("specialty_id");
                    Specialty specialty = specialties.get(id);
                    if (specialty == null) {
                        specialty = new Specialty(id, rows.getString("name"));
                        specialties.put(id, specialty);
                    }
                    schedules.get(rows.getString("professional_id")).getProfessional().addSpecialty(specialty);
                }
            }
            try (PreparedStatement statement = connection.prepareStatement("SELECT * FROM time_slot ORDER BY slot_id");
                 ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    TimeSlot slot = new TimeSlot(
                            LocalDateTime.parse(rows.getString("start_time"), TIME_FORMAT),
                            LocalDateTime.parse(rows.getString("end_time"), TIME_FORMAT));
                    slot.setSlotId(rows.getLong("slot_id"));
                    slots.put(slot.getSlotId(), slot);
                    schedules.get(rows.getString("professional_id")).addTimeSlot(slot);
                }
            }
            try (PreparedStatement statement = connection.prepareStatement("SELECT * FROM appointment ORDER BY rowid");
                 ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    Appointment appointment = new Appointment(rows.getString("appointment_id"), rows.getString("user_id"),
                            rows.getString("status"), rows.getString("service_name"),
                            parseTime(rows.getString("requested_start")), parseTime(rows.getString("requested_end")));
                    appointment.bookedAt = parseTime(rows.getString("booked_at"));
                    appointment.arrivedAt = parseTime(rows.getString("arrived_at"));
                    if (rows.getObject("slot_id") != null) {
                        TimeSlot slot = slots.get(rows.getLong("slot_id"));
                        appointment.setTimeSlot(slot);
                        appointment.markScheduleUpdated();
                        slot.setIsAvailable(false);
                    }
                    schedules.get(rows.getString("professional_id")).getAppointments().add(appointment);
                }
            }
            connection.commit();
        }
        return schedules;
    }

    public void save(Schedule schedule) throws SQLException {
        saveAll(List.of(schedule));
    }

    public void saveAll(Collection<Schedule> schedules) throws SQLException {
        try (Connection connection = database.connect()) {
            connection.setAutoCommit(false);
            Map<TimeSlot, Long> savedSlotIds = new IdentityHashMap<>();
            try {
                for (Schedule schedule : schedules) save(connection, schedule, savedSlotIds);
                connection.commit();
                savedSlotIds.forEach((slot, slotId) -> slot.setSlotId(slotId));
            } catch (SQLException | RuntimeException e) {
                connection.rollback();
                throw e;
            }
        }
    }

    private void save(Connection connection, Schedule schedule, Map<TimeSlot, Long> savedSlotIds) throws SQLException {
        HealthcareProfessional professional = schedule.getProfessional();
        String id = professional.getProfessionalId();
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO app_user (user_id) VALUES (?) ON CONFLICT(user_id) DO NOTHING")) {
            statement.setString(1, id);
            statement.executeUpdate();
        }
        try (PreparedStatement statement = connection.prepareStatement("""
                INSERT INTO healthcare_professional (professional_id, name, profession) VALUES (?, ?, ?)
                ON CONFLICT(professional_id) DO UPDATE SET name = excluded.name, profession = excluded.profession
                """)) {
            statement.setString(1, id);
            statement.setString(2, professional.getName());
            statement.setString(3, professional.getProfession());
            statement.executeUpdate();
        }
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO schedule (professional_id) VALUES (?) ON CONFLICT(professional_id) DO NOTHING")) {
            statement.setString(1, id);
            statement.executeUpdate();
        }
        List<Long> removedSlotIds = saveTimeSlots(connection, schedule, savedSlotIds);
        saveAppointments(connection, schedule, savedSlotIds);
        try (PreparedStatement statement = connection.prepareStatement("DELETE FROM time_slot WHERE slot_id = ?")) {
            for (long slotId : removedSlotIds) {
                statement.setLong(1, slotId);
                statement.addBatch();
            }
            statement.executeBatch();
        }
        try (PreparedStatement statement = connection.prepareStatement(
                "DELETE FROM professional_specialty WHERE professional_id = ?")) {
            statement.setString(1, id);
            statement.executeUpdate();
        }
        try (PreparedStatement specialtyStatement = connection.prepareStatement("""
                INSERT INTO specialty (specialty_id, name) VALUES (?, ?)
                ON CONFLICT(specialty_id) DO UPDATE SET name = excluded.name
                """); PreparedStatement linkStatement = connection.prepareStatement("""
                INSERT INTO professional_specialty (professional_id, specialty_id) VALUES (?, ?)
                ON CONFLICT(professional_id, specialty_id) DO NOTHING
                """)) {
            for (Specialty specialty : professional.getSpecialties()) {
                specialtyStatement.setString(1, specialty.getSpecialtyId());
                specialtyStatement.setString(2, specialty.getName());
                specialtyStatement.executeUpdate();
                linkStatement.setString(1, id);
                linkStatement.setString(2, specialty.getSpecialtyId());
                linkStatement.executeUpdate();
            }
        }
    }

    private List<Long> saveTimeSlots(Connection connection, Schedule schedule, Map<TimeSlot, Long> savedSlotIds) throws SQLException {
        String id = schedule.getProfessional().getProfessionalId();
        Map<Long, SlotPeriod> storedSlots = new LinkedHashMap<>();
        Map<SlotPeriod, Deque<Long>> remainingSlots = new LinkedHashMap<>();
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT slot_id, start_time, end_time FROM time_slot WHERE professional_id = ? ORDER BY slot_id")) {
            statement.setString(1, id);
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    SlotPeriod period = new SlotPeriod(rows.getString("start_time"), rows.getString("end_time"));
                    storedSlots.put(rows.getLong("slot_id"), period);
                }
            }
        }
        for (TimeSlot slot : schedule.getTimeSlots()) {
            if (slot.getSlotId() != null) {
                SlotPeriod period = storedSlots.remove(slot.getSlotId());
                SlotPeriod expected = new SlotPeriod(formatTime(slot.getStart()), formatTime(slot.getEnd()));
                if (!expected.equals(period)) {
                    throw new SQLException("Saved time slot no longer exists or does not match this schedule.");
                }
                savedSlotIds.put(slot, slot.getSlotId());
            }
        }
        storedSlots.forEach((slotId, period) ->
                remainingSlots.computeIfAbsent(period, key -> new ArrayDeque<>()).addLast(slotId));
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO time_slot (professional_id, start_time, end_time) VALUES (?, ?, ?) RETURNING slot_id")) {
            for (TimeSlot slot : schedule.getTimeSlots()) {
                if (slot.getSlotId() != null) continue;
                SlotPeriod period = new SlotPeriod(slot.getStart().format(TIME_FORMAT), slot.getEnd().format(TIME_FORMAT));
                Deque<Long> matchingIds = remainingSlots.get(period);
                if (matchingIds != null && !matchingIds.isEmpty()) {
                    savedSlotIds.put(slot, matchingIds.removeFirst());
                    continue;
                }
                statement.setString(1, id);
                statement.setString(2, period.start());
                statement.setString(3, period.end());
                try (ResultSet rows = statement.executeQuery()) {
                    if (!rows.next()) throw new SQLException("Could not retrieve the saved time-slot ID.");
                    savedSlotIds.put(slot, rows.getLong("slot_id"));
                }
            }
        }
        List<Long> removedIds = new ArrayList<>();
        for (Deque<Long> unusedIds : remainingSlots.values()) removedIds.addAll(unusedIds);
        return removedIds;
    }

    private void saveAppointments(Connection connection, Schedule schedule, Map<TimeSlot, Long> savedSlotIds) throws SQLException {
        Set<String> appointmentIds = new HashSet<>();
        for (Appointment appointment : schedule.getAppointments()) {
            if (!appointmentIds.add(appointment.appointmentId)) throw new SQLException("Duplicate appointment ID.");
        }
        try (PreparedStatement statement = connection.prepareStatement("""
                INSERT INTO appointment (appointment_id, professional_id, user_id, status, service_name,
                    requested_start, requested_end, booked_at, arrived_at, slot_id)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT(appointment_id) DO UPDATE SET status = excluded.status, service_name = excluded.service_name,
                    requested_start = excluded.requested_start, requested_end = excluded.requested_end,
                    booked_at = excluded.booked_at, arrived_at = excluded.arrived_at, slot_id = excluded.slot_id
                WHERE appointment.professional_id = excluded.professional_id AND appointment.user_id = excluded.user_id
                """)) {
            for (Appointment appointment : schedule.getAppointments()) {
                TimeSlot slot = appointment.getTimeSlot();
                Long slotId = slot == null ? null : savedSlotIds.get(slot);
                if (appointment.isScheduleUpdated() != (slot != null) || (slot != null && (slotId == null
                        || slot.isAvailable || !slot.getStart().equals(appointment.requestedStart)
                        || !slot.getEnd().equals(appointment.requestedEnd)))) {
                    throw new SQLException("Appointment reservation must match a time slot in its schedule.");
                }
                statement.setString(1, appointment.appointmentId);
                statement.setString(2, schedule.getProfessional().getProfessionalId());
                statement.setString(3, appointment.userId);
                statement.setString(4, appointment.status);
                statement.setString(5, appointment.serviceName);
                statement.setString(6, formatTime(appointment.requestedStart));
                statement.setString(7, formatTime(appointment.requestedEnd));
                statement.setString(8, formatTime(appointment.bookedAt));
                statement.setString(9, formatTime(appointment.arrivedAt));
                if (slotId == null) statement.setNull(10, Types.INTEGER);
                else statement.setLong(10, slotId);
                if (statement.executeUpdate() != 1) throw new SQLException("Appointment ID belongs to another booking.");
            }
        }
    }

    private static LocalDateTime parseTime(String value) {
        return value == null ? null : LocalDateTime.parse(value, TIME_FORMAT);
    }

    private static String formatTime(LocalDateTime value) {
        return value == null ? null : value.format(TIME_FORMAT);
    }
}
