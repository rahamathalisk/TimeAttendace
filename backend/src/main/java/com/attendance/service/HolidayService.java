package com.attendance.service;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class HolidayService {
    private static final ZoneId KUWAIT = ZoneId.of("Asia/Kuwait");
    private final JdbcTemplate jdbc;

    public record Holiday(LocalDate date, String name, String notes) {}

    public HolidayService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<Holiday> list() {
        return jdbc.query("SELECT holiday_date, holiday_name, notes FROM ta_holiday ORDER BY holiday_date DESC",
                (row, index) -> new Holiday(row.getObject(1, LocalDate.class), row.getString(2), row.getString(3)));
    }

    public List<LocalDate> dates() {
        return jdbc.query("SELECT holiday_date FROM ta_holiday ORDER BY holiday_date",
                (row, index) -> row.getObject(1, LocalDate.class));
    }

    public Map<LocalDate, String> namesBetween(LocalDate from, LocalDate to) {
        return jdbc.query("SELECT holiday_date, holiday_name FROM ta_holiday WHERE holiday_date BETWEEN ? AND ?",
                (row, index) -> Map.entry(row.getObject(1, LocalDate.class), row.getString(2)), from, to)
                .stream().collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
    }

    public long chargeableDays(LocalDate from, LocalDate through) {
        if (through.isBefore(from)) return 0;
        long days = ChronoUnit.DAYS.between(from, through) + 1;
        int offsetToFriday = Math.floorMod(DayOfWeek.FRIDAY.getValue() - from.getDayOfWeek().getValue(), 7);
        long fridays = (days + 6 - offsetToFriday) / 7;
        long otherHolidays = namesBetween(from, through).keySet().stream()
                .filter(day -> day.getDayOfWeek() != DayOfWeek.FRIDAY).count();
        return days - fridays - otherHolidays;
    }

    static LocalDate calendarDate(Date value) {
        return value instanceof java.sql.Date date ? date.toLocalDate() : value.toInstant().atZone(KUWAIT).toLocalDate();
    }

    public Holiday save(LocalDate original, Holiday holiday) {
        if (holiday.date() == null || holiday.date().getYear() < 1000 || holiday.date().getYear() > 9999) {
            throw new IllegalArgumentException("Enter a valid holiday date.");
        }
        String name = holiday.name() == null ? "" : holiday.name().strip();
        String notes = holiday.notes() == null ? "" : holiday.notes().strip();
        if (name.isEmpty() || name.length() > 120 || notes.length() > 500) {
            throw new IllegalArgumentException("Enter a holiday name up to 120 characters and notes up to 500 characters.");
        }
        try {
            if (original == null) {
                jdbc.update("INSERT INTO ta_holiday (holiday_date, holiday_name, notes) VALUES (?, ?, ?)",
                        holiday.date(), name, notes);
            } else if (jdbc.update("UPDATE ta_holiday SET holiday_date = ?, holiday_name = ?, notes = ? WHERE holiday_date = ?",
                    holiday.date(), name, notes, original) == 0) {
                throw new IllegalArgumentException("This holiday no longer exists. Reload the list.");
            }
        } catch (DuplicateKeyException ex) {
            throw new IllegalArgumentException("A holiday is already registered on this date.");
        }
        return new Holiday(holiday.date(), name, notes);
    }

    public void remove(LocalDate date) {
        jdbc.update("DELETE FROM ta_holiday WHERE holiday_date = ?", date);
    }
}
