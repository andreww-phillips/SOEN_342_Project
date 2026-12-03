import java.io.IOException;
import java.nio.file.*;
import java.sql.SQLException;
import java.time.*;
import java.util.*;

public class Main {
    public static void main(String[] args) {
        Scanner kb = new Scanner(System.in);
        Database database = new Database(Paths.get(System.getProperty("ats.database", "appointments.db")));
        ScheduleRepository repository = new ScheduleRepository(database);
        UserRepository userRepository = new UserRepository(database);
        ConsultationRepository consultationRepository = new ConsultationRepository(database);
        ReferralRepository referralRepository = new ReferralRepository(database);
        ReferralController referralController = new ReferralController(referralRepository);
        CalendarExportController calendarExportController =
                new CalendarExportController(new CalendarGateway(), referralRepository);
        Map<String, Schedule> schedules;
        Map<String, User> users;
        try {
            database.initialize();
            schedules = repository.loadAll();
            users = userRepository.loadAll();
        } catch (SQLException e) {
            System.out.println("Database error: " + e.getMessage());
            kb.close();
            return;
        }
        User currentUser = null;
        boolean running = true;

        while (running) {
            if (currentUser == null) {
                System.out.println("\n 1. LogIn");
                System.out.println(" 2. SignUp");
                System.out.println(" 0. Exit");
                System.out.print("Choice: ");
                String option = kb.nextLine().trim();

                try {
                    switch (option) {
                        case "1":
                            System.out.print("Enter your User ID: ");
                            String userId = kb.nextLine().trim();
                            if (userId.isEmpty()) {
                                throw new IllegalArgumentException("User ID is required.");
                            }
                            users = userRepository.loadAll();
                            currentUser = users.get(userId);
                            if (currentUser == null) {
                                System.out.println("User ID not found. Please sign up first.");
                                break;
                            }
                            System.out.println("Welcome back, " + currentUser.getUserId() + "!");
                            break;
                        case "2":
                            System.out.print("Enter a new User ID: ");
                            String newUserId = kb.nextLine().trim();
                            if (newUserId.isEmpty()) {
                                throw new IllegalArgumentException("User ID is required.");
                            }
                            if (users.containsKey(newUserId)) {
                                System.out.println("User ID already exists. Please choose a different one.");
                                break;
                            }
                            User addedUser = new User(newUserId);
                            userRepository.save(addedUser);
                            currentUser = addedUser;
                            users.put(newUserId, currentUser);
                            System.out.println("User created successfully! Welcome, " + currentUser.getUserId() + "!");
                            break;
                        case "0":
                            running = false;
                            break;
                        default:
                            System.out.println("Choose 0, 1, or 2.");
                    }
                } catch (SQLException e) {
                    System.out.println("Database error: " + e.getMessage());
                } catch (IllegalArgumentException e) {
                    System.out.println("Invalid input: " + e.getMessage());
                }

                if (!running) {
                    break;
                }
                if (currentUser == null) {
                    continue;
                }
            }

            System.out.println("\n1. Add/select professional");
            System.out.println("2. Make availability");
            System.out.println("3. View all availabilities");
            System.out.println("4. Import from CSV");
            System.out.println("5. Export to CSV");
            System.out.println("6. Book appointment");
            System.out.println("7. LogOut");
            System.out.println("8. Appointment notes/finalization");
            System.out.println("9. Conduct consultation");
            System.out.println("10. Create referral");
            System.out.println("11. Export appointments to iCalendar (.ics)");
            System.out.println("0. Exit");
            System.out.print("Choice: ");
            String choice = kb.nextLine().trim();

            try {
                switch (choice) {
                    case "0":
                        running = false;
                        break;

                    case "1":
                        System.out.print("Professional ID: ");
                        String id = kb.nextLine().trim();
                        if (id.isEmpty()) throw new IllegalArgumentException("ID is required.");

                        if (schedules.containsKey(id)) {
                            System.out.println("Already available: " + schedules.get(id).getProfessional().getName());
                        } else {
                            System.out.print("Professional name: ");
                            String name = kb.nextLine().trim();
                            System.out.print("Profession/title: ");
                            String profession = kb.nextLine().trim();
                            if (name.isEmpty() || profession.isEmpty()) {
                                throw new IllegalArgumentException("Name and profession are required.");
                            }
                            Schedule added = new Schedule(new HealthcareProfessional(id, name, profession));
                            repository.save(added);
                            schedules.put(id, added);
                            System.out.println("Professional saved.");
                        }
                        break;

                    case "2":
                        if (schedules.isEmpty()) {
                            System.out.println("Add a professional first, or import them from a CSV (option 4).");
                            break;
                        }
                        for (Schedule s : schedules.values()) {
                            System.out.println(s.getProfessional().getProfessionalId() + ": " + s.getProfessional().getName());
                        }
                        System.out.print("Select professional ID: ");
                        Schedule schedule = schedules.get(kb.nextLine().trim());
                        if (schedule == null) throw new IllegalArgumentException("Professional not found.");

                        System.out.print("From date (yyyy-MM-dd): ");
                        LocalDate from = LocalDate.parse(kb.nextLine().trim());
                        System.out.print("To date (yyyy-MM-dd): ");
                        LocalDate to = LocalDate.parse(kb.nextLine().trim());
                        System.out.print("Repeat WEEKLY or MONTHLY: ");
                        String repeat = kb.nextLine().trim().toUpperCase(Locale.ROOT);

                        Set<DayOfWeek> weekdays = EnumSet.noneOf(DayOfWeek.class);
                        if (repeat.equals("WEEKLY")) {
                            System.out.print("Days (e.g. MONDAY,WEDNESDAY): ");
                            for (String d : kb.nextLine().split(",")) {
                                weekdays.add(Enum.valueOf(DayOfWeek.class, d.trim().toUpperCase(Locale.ROOT)));
                            }
                        }
                        System.out.print("Start time (HH:mm): ");
                        LocalTime start = LocalTime.parse(kb.nextLine().trim());
                        System.out.print("End time (HH:mm): ");
                        LocalTime end = LocalTime.parse(kb.nextLine().trim());
                        int count = schedule.makeAvailability(from, to, repeat, weekdays, start, end);
                        repository.save(schedule);
                        System.out.println("Created " + count + " time slots for " + schedule.getProfessional().getName());
                        break;

                    case "3":
                        for (Schedule s : schedules.values()) {
                            System.out.println(s.getProfessional().getName() + ":");
                            for (TimeSlot slot : s.getTimeSlots()) {
                                System.out.println("  " + slot.getStart() + " to " + slot.getEnd());
                            }
                        }
                        break;

                    case "4": {
                        System.out.print("CSV file to import: ");
                        Path source = Paths.get(kb.nextLine().replace("\"", "").trim());
                        CsvHandler.ImportResult result = CsvHandler.importFrom(source, schedules);
                        repository.saveAll(schedules.values());
                        System.out.println("Imported " + result.slotsImported + " time slots from " + result.rowsRead
                                + " rows; " + result.professionalsAdded + " new professionals.");
                        if (result.duplicatesSkipped > 0) {
                            System.out.println("Skipped " + result.duplicatesSkipped + " duplicate time slots.");
                        }
                        if (!result.errors.isEmpty()) {
                            System.out.println(result.errors.size() + " rows could not be imported:");
                            for (String error : result.errors) System.out.println("  " + error);
                        }
                        break;
                    }

                    case "5": {
                        System.out.print("CSV file to export to: ");
                        Path target = Paths.get(kb.nextLine().replace("\"", "").trim());
                        if (Files.exists(target)) {
                            System.out.print("File exists. Overwrite? (y/n): ");
                            if (!kb.nextLine().trim().equalsIgnoreCase("y")) {
                                System.out.println("Export cancelled.");
                                break;
                            }
                        }
                        System.out.println("Exported " + CsvHandler.exportTo(target, schedules) + " time slots.");
                        break;
                    }

                    case "6":
                        System.out.print("Professional ID: ");
                        String professionalId = kb.nextLine().trim();
                        Schedule selectedSchedule = schedules.get(professionalId);
                        if (selectedSchedule == null) {
                            System.out.println("Professional not found.");
                            break;
                        }

                        System.out.print("Appointment ID: ");
                        String appointmentId = kb.nextLine().trim();
                        System.out.print("Service Name: ");
                        String serviceName = kb.nextLine().trim();
                        System.out.print("Requested Start (yyyy-MM-ddTHH:mm): ");
                        LocalDateTime requestedStart = LocalDateTime.parse(kb.nextLine().trim());
                        System.out.print("Requested End (yyyy-MM-ddTHH:mm): ");
                        LocalDateTime requestedEnd = LocalDateTime.parse(kb.nextLine().trim());
                        System.out.print("Referral ID (leave blank if none): ");
                        String referralId = kb.nextLine().trim();

                        String userId = currentUser.getUserId();
                        referralController.checkReferralForBooking(schedules, referralId, userId, serviceName);
                        Appointment request = selectedSchedule.requestAppointment(
                                appointmentId, userId, serviceName, requestedStart, requestedEnd);
                        selectedSchedule.updateSchedule(appointmentId, requestedStart, requestedEnd);
                        selectedSchedule.bookAppointment(appointmentId, userId, request.getStatus(),
                                serviceName, requestedStart, requestedEnd);
                        Set<String> waitlistedAppointmentIds = repository.save(selectedSchedule);
                        referralController.linkToAppointment(appointmentId, referralId);
                        if (waitlistedAppointmentIds.contains(appointmentId)) {
                            schedules = repository.loadAll();
                            System.out.println("Required resources were unavailable. Appointment added to the waitlist.");
                        } else {
                            System.out.println("Appointment booked successfully.");
                        }
                        break;
                    case "7":
                        System.out.println("Logged out.");
                        currentUser = null;
                        break;
                    case "8": {
                        Schedule notesSchedule = schedules.get(currentUser.getUserId());
                        if (notesSchedule == null) {
                            throw new IllegalArgumentException("Only the assigned professional can access appointment notes.");
                        }
                        System.out.print("Appointment ID: ");
                        String notesAppointmentId = kb.nextLine().trim();
                        Appointment notesAppointment = null;
                        for (Appointment appointment : notesSchedule.getAppointments()) {
                            if (notesAppointmentId.equals(appointment.appointmentId)) {
                                notesAppointment = appointment;
                                break;
                            }
                        }
                        if (notesAppointment == null) {
                            throw new IllegalArgumentException("Appointment not found for this professional.");
                        }
                        String existingNotes = notesAppointment.getAdditionalNotes();
                        System.out.println("Appointment status: " + notesAppointment.getStatus());
                        System.out.println("Additional notes:");
                        System.out.println(existingNotes == null || existingNotes.isEmpty() ? "No additional notes." : existingNotes);
                        System.out.print("Update notes (y), finalize appointment (f), or return (n): ");
                        String notesAction = kb.nextLine().trim();
                        boolean finalizeAppointment = notesAction.equalsIgnoreCase("f");
                        if (!finalizeAppointment && !notesAction.equalsIgnoreCase("y")) break;
                        if (finalizeAppointment && !"confirmed".equals(notesAppointment.getStatus())) {
                            throw new IllegalArgumentException("Only confirmed appointments can be completed.");
                        }

                        String additionalNotes = readAdditionalNotes(kb);
                        if (additionalNotes == null) {
                            System.out.println("Notes not saved.");
                            running = false;
                            break;
                        }
                        if (finalizeAppointment) {
                            repository.completeAppointment(currentUser.getUserId(), notesAppointmentId, additionalNotes);
                            notesAppointment.complete(additionalNotes);
                            System.out.println("Appointment completed and notes saved.");
                        } else {
                            repository.saveAdditionalNotes(currentUser.getUserId(), notesAppointmentId, additionalNotes);
                            notesAppointment.setAdditionalNotes(additionalNotes);
                            System.out.println("Notes saved.");
                        }
                        break;
                    }
                    case "9":
                        running = conductConsultation(kb, consultationRepository, currentUser.getUserId());
                        schedules = repository.loadAll();
                        break;
                    case "10":
                        System.out.print("Patient ID: ");
                        String patientId = kb.nextLine().trim();
                        String referrerId = currentUser.getUserId();
                        String externalName = null;
                        if (!schedules.containsKey(referrerId)) {
                            System.out.print("Referring professional ID (leave blank for an external physician): ");
                            referrerId = kb.nextLine().trim();
                            if (referrerId.isEmpty()) {
                                System.out.print("External physician name: ");
                                externalName = kb.nextLine().trim();
                            }
                        }
                        System.out.println("Receiving professionals and their specialties:");
                        for (Schedule s : schedules.values()) {
                            HealthcareProfessional p = s.getProfessional();
                            System.out.println("  " + p.getProfessionalId() + ": " + p.getName() + " "
                                    + p.getSpecialties().stream().map(Specialty::getName).toList());
                        }
                        System.out.print("Requested specialty (leave blank if none): ");
                        String specialty = kb.nextLine().trim();
                        System.out.print("Requested professional ID (leave blank if none): ");
                        String requestedId = kb.nextLine().trim();
                        System.out.print("Clinical reason (confidential): ");
                        String reason = kb.nextLine().trim();
                        System.out.print("Priority " + Referral.PRIORITIES + ": ");
                        Referral referral = referralController.createReferral(schedules, users, patientId,
                                referrerId, externalName, specialty, requestedId, reason, kb.nextLine().trim());
                        System.out.println("Referral " + referral.getReferralId() + " created ("
                                + referral.getReferralType() + ").");
                        break;
                    case "11":
                        System.out.print("Export by 1) professional, 2) patient, 3) referral type: ");
                        CalendarExportController.Filter filter = switch (kb.nextLine().trim()) {
                            case "1" -> CalendarExportController.Filter.PROFESSIONAL;
                            case "2" -> CalendarExportController.Filter.PATIENT;
                            case "3" -> CalendarExportController.Filter.REFERRAL_TYPE;
                            default -> throw new IllegalArgumentException("Choose 1, 2, or 3.");
                        };
                        System.out.print("Professional ID / patient ID / referral type (e.g. Cardiology): ");
                        String value = kb.nextLine().trim();
                        System.out.print("Start date (yyyy-MM-dd, leave blank for today): ");
                        String date = kb.nextLine().trim();
                        System.out.print(".ics file to export to: ");
                        String fileName = kb.nextLine().replace("\"", "").trim();
                        if (!fileName.toLowerCase(Locale.ROOT).endsWith(".ics")) fileName += ".ics";
                        Path icsFile = Paths.get(fileName);
                        if (Files.exists(icsFile)) {
                            System.out.print("File exists. Overwrite? (y/n): ");
                            if (!kb.nextLine().trim().equalsIgnoreCase("y")) {
                                System.out.println("Export cancelled.");
                                break;
                            }
                        }
                        int exported = calendarExportController.exportAppointments(filter, value,
                                date.isEmpty() ? null : LocalDate.parse(date), schedules, icsFile);
                        System.out.println(exported == 0 ? "No booked appointments match; no file written."
                                : "Exported " + exported + " appointment(s) to " + fileName);
                        break;
                    default:
                        System.out.println("Choose a number from 0 to 11.");
                }
            } catch (SQLException e) {
                System.out.println("Database error: " + e.getMessage());
                try {
                    schedules = repository.loadAll();
                } catch (SQLException reloadError) {
                    System.out.println("Could not reload saved schedules: " + reloadError.getMessage());
                    running = false;
                }
            } catch (NoSuchFileException e) {
                System.out.println("File not found: " + e.getFile());
            } catch (IOException | InvalidPathException e) {
                System.out.println("File error: " + e.getMessage());
            } catch (DateTimeException e) {
                System.out.println("Invalid date or time. Please enter dates as yyyy-MM-dd and times as HH:mm.");
            } catch (IllegalArgumentException e) {
                System.out.println("Invalid input: " + e.getMessage());
            }
        }
        kb.close();
    }

    private static String readAdditionalNotes(Scanner kb) {
        System.out.println("Enter notes. Finish with a line containing only .; enter . immediately to clear notes.");
        List<String> lines = new ArrayList<>();
        while (kb.hasNextLine()) {
            String line = kb.nextLine();
            if (line.equals(".")) return String.join("\n", lines);
            lines.add(line);
        }
        return null;
    }

    private static boolean conductConsultation(Scanner kb, ConsultationRepository repository, String professionalId)
            throws SQLException {
        while (true) {
            System.out.println("\n1. View appointment and consultations");
            System.out.println("2. Start consultation");
            System.out.println("3. Record clinical details");
            System.out.println("4. Request follow-up");
            System.out.println("5. Complete consultation");
            System.out.println("0. Return");
            System.out.print("Choice: ");
            if (!kb.hasNextLine()) return false;
            String action = kb.nextLine().trim();
            if (action.equals("0")) return true;
            try {
                switch (action) {
                    case "1": {
                        System.out.print("Appointment ID: ");
                        String appointmentId = kb.nextLine().trim();
                        Appointment appointment = repository.getAppointment(appointmentId, professionalId);
                        System.out.println("Appointment: " + appointment.appointmentId + "; booking user: " + appointment.userId);
                        System.out.println("Service: " + appointment.serviceName + "; status: " + appointment.getStatus());
                        System.out.println(appointment.requestedStart + " to " + appointment.requestedEnd);
                        System.out.println("Additional notes: " + Objects.toString(appointment.getAdditionalNotes(), ""));
                        for (Consultation consultation : repository.findByAppointment(appointmentId, professionalId)) {
                            System.out.println("Consultation: " + consultation.getConsultationId() + "; status: " + consultation.getStatus());
                            System.out.println("Started: " + consultation.getStartedAt() + "; ended: " + consultation.getEndedAt());
                            ClinicalRecord record = consultation.getClinicalRecord();
                            System.out.println("Observations: " + Objects.toString(record.getObservations(), ""));
                            System.out.println("Diagnoses: " + Objects.toString(record.getDiagnoses(), ""));
                            System.out.println("Treatment recommendations: " + Objects.toString(record.getTreatmentRecommendations(), ""));
                            System.out.println("Follow-up requirements: " + Objects.toString(record.getFollowUpRequirements(), ""));
                            for (FollowUpRequest request : consultation.getFollowUpRequests()) {
                                System.out.println("Follow-up " + request.getFollowUpRef() + ": " + request.getDetails());
                            }
                        }
                        break;
                    }
                    case "2": {
                        System.out.print("Appointment ID: ");
                        Consultation consultation = repository.startConsultation(kb.nextLine().trim(), professionalId);
                        System.out.println("Consultation started: " + consultation.getConsultationId());
                        break;
                    }
                    case "3": {
                        System.out.print("Consultation ID: ");
                        String consultationId = kb.nextLine().trim();
                        Consultation consultation = repository.getConsultation(consultationId, professionalId);
                        if (!consultation.canEdit(professionalId)) throw new IllegalArgumentException("Consultation is not open.");
                        System.out.print("Observations: ");
                        String observations = kb.nextLine();
                        System.out.print("Diagnoses: ");
                        String diagnoses = kb.nextLine();
                        System.out.print("Treatment recommendations: ");
                        String recommendations = kb.nextLine();
                        System.out.print("Follow-up requirements: ");
                        String followUp = kb.nextLine();
                        repository.recordClinicalDetails(consultationId, professionalId, observations, diagnoses, recommendations, followUp);
                        System.out.println("Clinical information saved.");
                        break;
                    }
                    case "4": {
                        System.out.print("Consultation ID: ");
                        String consultationId = kb.nextLine().trim();
                        System.out.print("Follow-up details: ");
                        String reference = repository.requestFollowUp(consultationId, professionalId, kb.nextLine());
                        System.out.println("Follow-up request saved: " + reference);
                        break;
                    }
                    case "5": {
                        System.out.print("Consultation ID: ");
                        String consultationId = kb.nextLine().trim();
                        Consultation consultation = repository.getConsultation(consultationId, professionalId);
                        if (!consultation.canEdit(professionalId) || !consultation.hasSavedClinicalInformation()) {
                            throw new IllegalArgumentException("Only an open consultation with saved clinical information can be completed.");
                        }
                        String notes = readAdditionalNotes(kb);
                        if (notes == null) {
                            System.out.println("Consultation not completed.");
                            return false;
                        }
                        repository.completeConsultation(consultationId, professionalId, notes);
                        System.out.println("Consultation and appointment completed; notes saved.");
                        break;
                    }
                    default:
                        System.out.println("Choose 0, 1, 2, 3, 4, or 5.");
                }
            } catch (IllegalArgumentException e) {
                System.out.println("Invalid input: " + e.getMessage());
            } catch (NoSuchElementException e) {
                System.out.println("Consultation changes not saved.");
                return false;
            }
        }
    }
}
