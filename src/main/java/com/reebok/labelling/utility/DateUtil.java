package com.reebok.labelling.utility;

import java.text.DateFormat;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Date;

import org.apache.commons.lang3.StringUtils;

import com.reebok.labelling.enums.DateFormats;

import lombok.extern.slf4j.Slf4j;

@Slf4j
public class DateUtil {

    public static Date createUtilDateFromLocalDate() {
        // fetch current time and date from Java 8 LocalDate object
        LocalDate dateObj = LocalDate.now();
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern(DateFormats.yyyy_MM_dd.toString());
        String currentDate = dateObj.format(formatter);
        // formatting currentDate as yyyy-MM-dd
        Date date = null;
        try {
            date = new SimpleDateFormat(DateFormats.yyyy_MM_dd.toString()).parse(currentDate);
        } catch (ParseException e) {
            log.error("Unable to convert to date ");
        }
        return date;
    }

    public static String convertUtilDateToStringYYYMMDDHHMMSS(Date dateInput) {

        DateFormat dateFormat = new SimpleDateFormat(DateFormats.yyyyMMddHHmmss.toString());
        return dateFormat.format(dateInput);

    }

    public static String convertUtilDateToStringYYYMMDD(Date dateInput) {

        DateFormat dateFormat = new SimpleDateFormat(DateFormats.yyyyMMddHHmmss.toString());
        return StringUtils.substring(dateFormat.format(dateInput), 0, 8);

    }

    public static String convertUtilDateToStringHHMMSS(Date dateInput) {

        DateFormat dateFormat = new SimpleDateFormat(DateFormats.yyyyMMddHHmmss.toString());
        return StringUtils.substring(dateFormat.format(dateInput), 8, 14);

    }

    public static Date covertStringToDateyyyyMMdd(String dateStr) {
        Date date = null;
        try {
            date = new SimpleDateFormat(DateFormats.yyyy_MM_dd.toString()).parse(dateStr);
            return date;
        } catch (ParseException e) {
            log.error("Unable to Parse Date String : {} ", dateStr);
        }
        return null;
    }

    public static int getHourFromCurrentDate() {
        // fetch current time and date from Java 8 LocalDate object
        LocalTime time = LocalTime.now();
        return time.getHour();
    }

    public static Date createUtilDateWithTimeFromLocalDate() {
        // fetch current time and date from Java 8 LocalDate object
        LocalDateTime dateObj = LocalDateTime.now();
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern(DateFormats.yyyy_MM_dd_HH_mm_ss.toString());
        String currentDate = dateObj.format(formatter);
        // formatting currentDate as yyyy-MM-dd hh-mm-ss
        Date date = null;
        try {
            date = new SimpleDateFormat(DateFormats.yyyy_MM_dd_HH_mm_ss.toString()).parse(currentDate);
        } catch (ParseException e) {
            log.error("Unable to convert to date ");
        }
        return date;
    }

    public static String covertStringToDateyyyyMMddHHmmssSSS() {
        LocalDateTime dateObj = LocalDateTime.now();
        DateTimeFormatter dateFormat = DateTimeFormatter.ofPattern(DateFormats.yyyy_MM_ddT_HH_mm_ss_SSS.toString());
        return dateFormat.format(dateObj);
    }

    public static Date currentDateinyyyyMMddHHmmss() {
        // fetch current time and date from Java 8 LocalDate object
        LocalDateTime dateObj = LocalDateTime.now();
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern(DateFormats.yyyyMMddHHmmss.toString());
        String currentDate = dateObj.format(formatter);
        // formatting currentDate as yyyy-MM-dd hh-mm-ss
        Date date = null;
        try {
            date = new SimpleDateFormat(DateFormats.yyyyMMddHHmmss.toString()).parse(currentDate);
        } catch (ParseException e) {
            log.error("Unable to convert to date ");
        }
        return date;
    }

    public static String convertUtilDateToStringMM(Date dateInput) {
        DateFormat dateFormat = new SimpleDateFormat(DateFormats.yyyy_MM_dd.toString());
        return StringUtils.substring(dateFormat.format(dateInput), 5, 7);
    }

    public static String convertUtilDateToStringyy(Date dateInput) {
        DateFormat dateFormat = new SimpleDateFormat(DateFormats.yyyy_MM_dd.toString());
        return StringUtils.substring(dateFormat.format(dateInput), 2, 4);
    }

    public static Date covertAveryStringToDateyyyyMMdd(String dateStr) {
        Date date = null;
        try {
            date = new SimpleDateFormat(DateFormats.yyyyMMdd.toString()).parse(dateStr);
            return date;
        } catch (ParseException e) {
            log.error("Unable to Parse Date String : {} ", dateStr);
        }
        return null;
    }

}
