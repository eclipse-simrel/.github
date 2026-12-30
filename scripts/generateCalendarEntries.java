/*******************************************************************************
 * Copyright (c) 2026 Vector Informatik GmbH and others.
 *
 * This program and the accompanying materials
 * are made available under the terms of the Eclipse Public License 2.0
 * which accompanies this distribution, and is available at
 * https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 *******************************************************************************/

import java.awt.Desktop;

final Locale LOCAL = Locale.ENGLISH;
final String CALENDAR_NAME = "Eclipse Planning Council / Eclipse Simrel Release Train Calendar";
final ZoneId CALENDAR_ZONE = ZoneId.of("America/New_York");
final LocalTime RELEASE_START_TIME = LocalTime.of(10, 0);
final LocalTime RELEASE_END_TIME = LocalTime.of(11, 0);
final Path OUTPUT_DIRECTORY = Path.of("scripts/generated");

// The end is exclusive, also for all-day entries
record CalendarEntry(String title, LocalDateTime start, LocalDateTime end, boolean isAllDay) {
}

void main(String[] args) throws IOException {
	String simRelName = SimRelDates.readSimRelName(args);
	List<String> options = Arrays.asList(args).subList(1, args.length);
	if (!Set.of("--preview").containsAll(options)) {
		throw new IllegalArgumentException("Only the option --preview is supported, but got: " + options);
	}
	List<CalendarEntry> entries = calculateEntries(simRelName, SimRelDates.read(simRelName));
	printEntries(entries);

	Files.createDirectories(OUTPUT_DIRECTORY);
	Path calendarFile = OUTPUT_DIRECTORY.resolve(simRelName + ".ics");
	Files.writeString(calendarFile, createICalendar(simRelName, entries));
	IO.println("\nCalendar file generated: " + calendarFile.toAbsolutePath());
	IO.println("Import it at https://calendar.google.com/calendar/r/settings/export");
	IO.println("and select the calendar '" + CALENDAR_NAME + "' instead of the preselected one.");

	if (options.contains("--preview")) {
		Path previewFile = OUTPUT_DIRECTORY.resolve(simRelName + ".html");
		Files.writeString(previewFile, createPreview(simRelName, entries));
		IO.println("\nPreview generated: " + previewFile.toAbsolutePath());
		openInBrowser(previewFile);
	}
}

List<CalendarEntry> calculateEntries(String simRelName, SimRelDates dates) {
	var milestones = new LinkedHashMap<String, LocalDate>();
	milestones.put("M1", dates.M1());
	milestones.put("M2", dates.M2());
	milestones.put("M3", dates.M3());
	milestones.put("RC1", dates.RC1());
	milestones.put("RC2", dates.RC2());

	var entries = new ArrayList<CalendarEntry>();
	milestones.forEach((milestone, date) -> {
		String title = simRelName + " " + milestone;
		entries.add(allDay(title + " Orbit", date.minusDays(10)));
		entries.add(allDay(title + "+0", date.minusDays(7)));
		// Skips the weekend, as milestones are always on a Friday
		entries.add(allDay(title + "+1", date.minusDays(4)));
		entries.add(allDay(title + "+2", date.minusDays(3)));
		entries.add(allDay(title + "+3", date.minusDays(2)));
		entries.add(allDay(title + " EPP", date.minusDays(1)));
		entries.add(release(title, date));
	});
	entries.add(allDay(simRelName + " Quiet Period", dates.quietPeriodStart(), dates.quietPeriodEnd()));
	entries.add(release(simRelName + " GA", dates.GA()));
	entries.sort(Comparator.comparing(CalendarEntry::start));
	return entries;
}

CalendarEntry allDay(String title, LocalDate day) {
	return allDay(title, day, day);
}

CalendarEntry allDay(String title, LocalDate firstDay, LocalDate lastDay) {
	return new CalendarEntry(title, firstDay.atStartOfDay(), lastDay.plusDays(1).atStartOfDay(), true);
}

CalendarEntry release(String title, LocalDate day) {
	return new CalendarEntry(title, day.atTime(RELEASE_START_TIME), day.atTime(RELEASE_END_TIME), false);
}

void printEntries(List<CalendarEntry> entries) {
	var dateFormat = DateTimeFormatter.ofPattern("EEE yyyy-MM-dd", LOCAL);
	for (CalendarEntry entry : entries) {
		String time = "all day";
		LocalDateTime lastDay = entry.end().minusDays(1);
		if (!entry.isAllDay()) {
			time = entry.start().toLocalTime() + " - " + entry.end().toLocalTime() + " " + CALENDAR_ZONE;
		} else if (lastDay.isAfter(entry.start())) {
			time = "all day, until " + dateFormat.format(lastDay);
		}
		IO.println(String.format("%-22s %s  %s", entry.title(), dateFormat.format(entry.start()), time));
	}
}

String createICalendar(String simRelName, List<CalendarEntry> entries) {
	var utcFormat = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'", LOCAL).withZone(ZoneOffset.UTC);
	var dayFormat = DateTimeFormatter.BASIC_ISO_DATE;
	String creationTime = utcFormat.format(Instant.now());

	var lines = new ArrayList<String>();
	lines.addAll(List.of("BEGIN:VCALENDAR", "VERSION:2.0", "PRODID:-//Eclipse SimRel//" + simRelName + "//EN"));
	for (CalendarEntry entry : entries) {
		lines.add("BEGIN:VEVENT");
		// Must be stable to let calendars recognize entries that are imported again
		lines.add("UID:" + entry.title().replace(' ', '-') + "@simrel.eclipse.org");
		lines.add("DTSTAMP:" + creationTime);
		if (entry.isAllDay()) {
			lines.add("DTSTART;VALUE=DATE:" + dayFormat.format(entry.start()));
			lines.add("DTEND;VALUE=DATE:" + dayFormat.format(entry.end()));
		} else {
			lines.add("DTSTART:" + utcFormat.format(entry.start().atZone(CALENDAR_ZONE)));
			lines.add("DTEND:" + utcFormat.format(entry.end().atZone(CALENDAR_ZONE)));
		}
		lines.add("SUMMARY:" + entry.title());
		lines.add("TRANSP:" + (entry.isAllDay() ? "TRANSPARENT" : "OPAQUE"));
		lines.add("END:VEVENT");
	}
	lines.add("END:VCALENDAR");
	return String.join("\r\n", lines) + "\r\n";
}

String createPreview(String simRelName, List<CalendarEntry> entries) {
	var html = new StringBuilder("""
			<!DOCTYPE html>
			<html lang="en">
			<head>
			<meta charset="UTF-8">
			<title>${TITLE}</title>
			<style>
			body { font-family: sans-serif; margin: 2em; color: #222; background: #fff; }
			table { border-collapse: collapse; table-layout: fixed; width: 100%; margin-bottom: 2em; }
			caption { font-size: 1.3em; font-weight: bold; text-align: left; padding: 0.4em 0; }
			th, td { border: 1px solid #ccc; padding: 4px; }
			td { height: 5em; vertical-align: top; }
			.entry { border: 1px solid #2c2255; border-radius: 4px; margin-top: 3px; padding: 1px 4px; font-size: 0.85em; }
			.all-day { background: #e4e0f3; }
			.timed { background: #2c2255; color: #fff; }
			</style>
			</head>
			<body>
			<h1>${TITLE}</h1>
			<p>Preview only: nothing has been added to any calendar yet. Times are in ${ZONE}.</p>
			""".replace("${TITLE}", "Calendar entries for " + simRelName).replace("${ZONE}", CALENDAR_ZONE.getId()));
	YearMonth lastMonth = YearMonth.from(entries.getLast().end());
	for (var month = YearMonth.from(entries.getFirst().start()); !month.isAfter(lastMonth); month = month.plusMonths(1)) {
		html.append(createMonthTable(month, entries));
	}
	return html.append("</body>\n</html>\n").toString();
}

String createMonthTable(YearMonth month, List<CalendarEntry> entries) {
	var html = new StringBuilder("<table>\n<caption>");
	html.append(DateTimeFormatter.ofPattern("MMMM yyyy", LOCAL).format(month)).append("</caption>\n<tr>");
	for (DayOfWeek day : DayOfWeek.values()) {
		html.append("<th>").append(day.getDisplayName(TextStyle.SHORT, LOCAL)).append("</th>");
	}
	html.append("</tr>\n");
	LocalDate monday = month.atDay(1).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
	for (; !monday.isAfter(month.atEndOfMonth()); monday = monday.plusWeeks(1)) {
		html.append("<tr>");
		for (int i = 0; i < 7; i++) {
			LocalDate day = monday.plusDays(i);
			html.append("<td>").append(YearMonth.from(day).equals(month) ? createDay(day, entries) : "").append("</td>");
		}
		html.append("</tr>\n");
	}
	return html.append("</table>\n").toString();
}

String createDay(LocalDate day, List<CalendarEntry> entries) {
	var html = new StringBuilder().append(day.getDayOfMonth());
	for (CalendarEntry entry : entries) {
		if (entry.start().isBefore(day.plusDays(1).atStartOfDay()) && entry.end().isAfter(day.atStartOfDay())) {
			String style = entry.isAllDay() ? "all-day" : "timed";
			String time = entry.isAllDay() ? "" : entry.start().toLocalTime() + " ";
			html.append("<div class=\"entry " + style + "\">" + time + entry.title() + "</div>");
		}
	}
	return html.toString();
}

void openInBrowser(Path file) {
	try {
		Desktop.getDesktop().browse(file.toUri());
	} catch (IOException | UnsupportedOperationException e) {
		IO.println("Could not open the preview in the browser, please open it manually.");
	}
}
