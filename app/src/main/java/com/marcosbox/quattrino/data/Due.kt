package com.marcosbox.quattrino.data

import java.time.LocalDate

/** Spese ricorrenti che scadono oggi o domani, anche se oggi il movimento è già stato creato. */
fun dueSoon(rules: List<Rule>, today: LocalDate): List<Upcoming> =
    rules.filter { !it.income }.flatMap { r ->
        occurrences(r.frequency, r.start, r.end, today.plusDays(1)).filter { it >= today }.map { Upcoming(r, it) }
    }.sortedWith(compareBy({ it.date }, { it.rule.id }))

/** Solo i giorni con una spesa in scadenza: è quanto si tiene in chiaro quando i dati sono cifrati. */
fun dueDays(rules: List<Rule>, today: LocalDate): Set<String> =
    rules.filter { !it.income }.flatMap { r -> occurrences(r.frequency, r.start, r.end, today.plusDays(400)).filter { it >= today } }
        .map { it.toString() }.toSet()
