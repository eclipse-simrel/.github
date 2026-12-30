/*******************************************************************************
 * Copyright (c) 2025, 2025 Hannes Wellmann and others.
 *
 * This program and the accompanying materials
 * are made available under the terms of the Eclipse Public License 2.0
 * which accompanies this distribution, and is available at
 * https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 *
 * Contributors:
 *     Hannes Wellmann - initial API and implementation
 *******************************************************************************/

final Locale LOCAL = Locale.ENGLISH;
final DateTimeFormatter LONG = DateTimeFormatter.ofPattern("EEEE, MMMM d, yyyy", LOCAL);
final DateTimeFormatter SHORT = DateTimeFormatter.ofPattern("MM/dd", LOCAL);

void main(String[] args) throws IOException {
	String simRelName = SimRelDates.readSimRelName(args);
	Path templateFile = Path.of("wiki/SimRel/releaseDetails.template_md");
	Path overviewFile = templateFile.resolveSibling(simRelName + ".md");

	SimRelDates dates = SimRelDates.read(simRelName);

	String simRelMonthYear = DateTimeFormatter.ofPattern("MMMM yyyy", LOCAL).format(dates.GA());
	String previousSimRelName = DateTimeFormatter.ofPattern("yyyy-MM", LOCAL).format(dates.GA().minusMonths(3));
	if (!Files.isRegularFile(overviewFile.resolveSibling(previousSimRelName + ".md"))) {
		throw new IllegalStateException("Previous SimRel " + previousSimRelName + " not found.");
	}
	var calendarDate = DateTimeFormatter.ofPattern("yyyyMMdd", LOCAL);
	String calendarPeriodStart = calendarDate.format(dates.M1().minusWeeks(2));
	String calendarPeriodEnd = calendarDate.format(dates.GA().plusDays(1));

	String content = Files.readString(templateFile);
	content = content.replace("${SIMREL_NAME}", simRelName) //
			.replace("${PREVIOUS_SIMREL_NAME}", previousSimRelName) //
			.replace("${SIMREL_FULL_MONTH_YEAR}", simRelMonthYear)
			.replace("${QUIET_PERIOD_START_SHORT}", SHORT.format(dates.quietPeriodStart()))
			.replace("${QUIET_PERIOD_END_SHORT}", SHORT.format(dates.quietPeriodEnd()))
			.replace("${CALENDAR_PERIOD}", calendarPeriodStart + "%2F" + calendarPeriodEnd);
	content = resolveDateVariables(content, "M1", dates.M1());
	content = resolveDateVariables(content, "M2", dates.M2());
	content = resolveDateVariables(content, "M3", dates.M3());
	content = resolveDateVariables(content, "RC1", dates.RC1());
	content = resolveDateVariables(content, "RC2", dates.RC2());
	content = resolveDateVariables(content, "GA", dates.GA());

	Files.writeString(overviewFile, content);

	IO.println("Overview for " + simRelName + " generated successfully: " + overviewFile);
}

String resolveDateVariables(String str, String name, LocalDate date) {
	return str.replace("${" + name + "_DATE_LONG}", LONG.format(date))
			.replace("${" + name + "_START_SHORT}", SHORT.format(date.minusDays(7)))
			.replace("${" + name + "_END_SHORT}", SHORT.format(date));
}
