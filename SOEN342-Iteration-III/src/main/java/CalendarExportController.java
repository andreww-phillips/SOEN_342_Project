import java.io.IOException;
import java.nio.file.Path;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.*;

public class CalendarExportController {
    public enum Filter { PROFESSIONAL, PATIENT, REFERRAL_TYPE }

    private final CalendarGateway gateway;
    private final ReferralRepository referralRepository;

    public CalendarExportController(CalendarGateway gateway, ReferralRepository referralRepository) {
        this.gateway = gateway;
        this.referralRepository = referralRepository;
    }

    // Exports booked appointments to a .ics file filtered by professional, patient, or referral type
    public int exportAppointments(Filter filter, String value, LocalDate fromDate,
            Map<String, Schedule> schedules, Path file) throws IOException, SQLException {
        if (value == null || value.isBlank()) throw new IllegalArgumentException("A value to filter by is required.");
        value = value.trim();
        if (filter == Filter.PROFESSIONAL && !schedules.containsKey(value)) {
            throw new IllegalArgumentException("Professional not found.");
        }
        if (fromDate == null) fromDate = LocalDate.now(); // default to today

        Map<String, Referral> referrals = referralRepository.loadAll(schedules);
        Map<String, String> referralLinks = referralRepository.loadAppointmentLinks();

        List<CalendarGateway.Event> events = new ArrayList<>();
        for (Schedule schedule : schedules.values()) {
            HealthcareProfessional professional = schedule.getProfessional();
            for (Appointment a : schedule.getAppointments()) {
                if (!isBooked(a) || a.requestedStart.toLocalDate().isBefore(fromDate)) continue;
                Referral referral = referrals.get(referralLinks.get(a.appointmentId));
                boolean matches = switch (filter) {
                    case PROFESSIONAL -> professional.getProfessionalId().equals(value);
                    case PATIENT -> a.userId.equalsIgnoreCase(value);
                    case REFERRAL_TYPE -> referral != null && referral.getReferralType().equalsIgnoreCase(value);
                };
                if (matches) events.add(makeEvent(filter, professional, a, referral));
            }
        }
        if (events.isEmpty()) return 0; // no file is written when nothing matches
        events.sort(Comparator.comparing(CalendarGateway.Event::start));
        String calendarName = filter == Filter.PROFESSIONAL
                ? "Appointments - " + schedules.get(value).getProfessional().getName()
                : "Appointments - " + value;
        gateway.exportCalendar(calendarName, events, file);
        return events.size();
    }

    private static boolean isBooked(Appointment a) {
        String status = a.getStatus() == null ? "" : a.getStatus().toLowerCase(Locale.ROOT);
        return a.getTimeSlot() != null && (status.equals("confirmed") || status.equals("completed"));
    }

    // Converts an appointment to a CalendarGateway.Event
    private static CalendarGateway.Event makeEvent(Filter filter, HealthcareProfessional professional,
            Appointment a, Referral referral) {
        String professionalLabel = professional.getProfession() + " " + professional.getName();
        String summary = filter == Filter.PROFESSIONAL
                ? a.serviceName + " appointment"
                : a.serviceName + " with " + professionalLabel;

        List<String> description = new ArrayList<>();
        description.add("Appointment ID: " + a.appointmentId);
        description.add("Professional: " + professionalLabel);
        if (filter != Filter.PROFESSIONAL) description.add("Patient ID: " + a.userId);
        if (referral != null) description.add("Referral type: " + referral.getReferralType());

        List<String> rooms = new ArrayList<>();
        for (Resource resource : a.getAllocatedResources()) {
            if (!resource.getResourceType().endsWith("_role")) rooms.add(resource.getName());
        }
        return new CalendarGateway.Event(a.appointmentId + "@soen342-ats", summary,
                String.join("\n", description), String.join(", ", rooms), a.requestedStart, a.requestedEnd);
    }
}
