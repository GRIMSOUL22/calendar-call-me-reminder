package com.calendarcallmereminder.app.data.model

enum class RepeatType(val label: String) {
    ONCE("Once"),
    DAILY("Daily"),
    WEEKLY("Weekly"),
    CUSTOM_DAYS("Custom days");

    companion object {
        fun fromName(raw: String?): RepeatType {
            return entries.firstOrNull { it.name == raw } ?: ONCE
        }
    }
}

enum class ReminderSourceType {
    HOME,
    CALENDAR;

    companion object {
        fun fromName(raw: String?): ReminderSourceType {
            return entries.firstOrNull { it.name == raw } ?: HOME
        }
    }
}

enum class ReminderStatus {
    ACTIVE,
    COMPLETED,
    MISSED,
    CANCELLED;

    companion object {
        fun fromName(raw: String?): ReminderStatus {
            return entries.firstOrNull { it.name == raw } ?: ACTIVE
        }
    }
}

enum class CalendarItemType(val label: String) {
    EVENT("Event"),
    HOLIDAY("Holiday");

    companion object {
        fun fromName(raw: String?): CalendarItemType {
            return entries.firstOrNull { it.name == raw } ?: EVENT
        }
    }
}

enum class MissedReason(val label: String) {
    NO_ANSWER("No answer"),
    DECLINED("Declined"),
    PHONE_OFF("Phone was off");

    companion object {
        fun fromName(raw: String?): MissedReason {
            return entries.firstOrNull { it.name == raw } ?: NO_ANSWER
        }
    }
}
