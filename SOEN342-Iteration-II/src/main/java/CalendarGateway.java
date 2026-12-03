import net.fortuna.ical4j.data.CalendarOutputter;
import net.fortuna.ical4j.model.Calendar;
import net.fortuna.ical4j.model.component.VEvent;
import net.fortuna.ical4j.model.property.*;
import net.fortuna.ical4j.model.property.immutable.ImmutableCalScale;
import net.fortuna.ical4j.model.property.immutable.ImmutableStatus;
import net.fortuna.ical4j.model.property.immutable.ImmutableVersion;

import java.io.IOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

// Gateway that wraps the iCal4j library
public class CalendarGateway {

    public record Event(String uid, String summary, String description, String location,
            LocalDateTime start, LocalDateTime end) {}

    public void exportCalendar(String calendarName, List<Event> events, Path file) throws IOException {
        Calendar calendar = new Calendar();
        calendar.add(new ProdId("-//SOEN342//Appointment Tracking System//EN"));
        calendar.add(ImmutableVersion.VERSION_2_0);
        calendar.add(ImmutableCalScale.GREGORIAN);
        calendar.add(new XProperty("X-WR-CALNAME", calendarName));

        for (Event event : events) {
            VEvent vEvent = new VEvent(toInstant(event.start()), toInstant(event.end()), event.summary());
            vEvent.add(new Uid(event.uid()));
            vEvent.add(new Description(event.description()));
            if (!event.location().isBlank()) vEvent.add(new Location(event.location()));
            vEvent.add(ImmutableStatus.VEVENT_CONFIRMED);
            calendar.add(vEvent);
        }

        Path parent = file.toAbsolutePath().getParent();
        if (parent != null) Files.createDirectories(parent);
        try (Writer writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
            new CalendarOutputter(false).output(calendar, writer);
        }
    }

    private static Instant toInstant(LocalDateTime time) {
        return time.atZone(ZoneId.systemDefault()).toInstant();
    }
}
