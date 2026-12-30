package java.time.temporal

import java.time.LocalDate

object ChronoUnit {
    object DAYS {
        /** Nombre de jours de [a] à [b]. */
        fun between(a: LocalDate, b: LocalDate): Long = b.toEpochDay() - a.toEpochDay()
    }
}
