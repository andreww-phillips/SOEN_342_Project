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
                    schedules.get(rows.getString("professional_id")).addTimeSlot(new TimeSlot(
                            LocalDateTime.parse(rows.getString("start_time"), TIME_FORMAT),
                            LocalDateTime.parse(rows.getString("end_time"), TIME_FORMAT)));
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
            try {
                for (Schedule schedule : schedules) save(connection, schedule);
                connection.commit();
            } catch (SQLException | RuntimeException e) {
                connection.rollback();
                throw e;
            }
        }
    }

    private void save(Connection connection, Schedule schedule) throws SQLException {
        HealthcareProfessional professional = schedule.getProfessional();
        String id = professional.getProfessionalId();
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
        saveTimeSlots(connection, schedule);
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

    private void saveTimeSlots(Connection connection, Schedule schedule) throws SQLException {
        String id = schedule.getProfessional().getProfessionalId();
        Map<SlotPeriod, Deque<Long>> remainingSlots = new LinkedHashMap<>();
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT slot_id, start_time, end_time FROM time_slot WHERE professional_id = ? ORDER BY slot_id")) {
            statement.setString(1, id);
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    SlotPeriod period = new SlotPeriod(rows.getString("start_time"), rows.getString("end_time"));
                    remainingSlots.computeIfAbsent(period, key -> new ArrayDeque<>()).addLast(rows.getLong("slot_id"));
                }
            }
        }
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO time_slot (professional_id, start_time, end_time) VALUES (?, ?, ?)")) {
            for (TimeSlot slot : schedule.getTimeSlots()) {
                SlotPeriod period = new SlotPeriod(slot.getStart().format(TIME_FORMAT), slot.getEnd().format(TIME_FORMAT));
                Deque<Long> matchingIds = remainingSlots.get(period);
                if (matchingIds != null && !matchingIds.isEmpty()) {
                    matchingIds.removeFirst();
                    continue;
                }
                statement.setString(1, id);
                statement.setString(2, period.start());
                statement.setString(3, period.end());
                statement.addBatch();
            }
            statement.executeBatch();
        }
        try (PreparedStatement statement = connection.prepareStatement("DELETE FROM time_slot WHERE slot_id = ?")) {
            for (Deque<Long> unusedIds : remainingSlots.values()) {
                for (long slotId : unusedIds) {
                    statement.setLong(1, slotId);
                    statement.addBatch();
                }
            }
            statement.executeBatch();
        }
    }
}
