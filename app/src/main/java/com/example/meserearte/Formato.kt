package com.example.meserearte

import java.util.Calendar
import java.util.Locale

// Utilidades para fechas y horas (sin java.time, porque minSdk es 24)
object Formato {

    private val MESES = arrayOf(
        "ene", "feb", "mar", "abr", "may", "jun",
        "jul", "ago", "sep", "oct", "nov", "dic"
    )

    // Crea una fecha en milisegundos (mes de 1 a 12)
    fun crear(anio: Int, mes: Int, dia: Int, hora: Int, minuto: Int): Long {
        val c = Calendar.getInstance()
        c.clear()
        c.set(anio, mes - 1, dia, hora, minuto)
        return c.timeInMillis
    }

    private fun calendario(millis: Long): Calendar {
        val c = Calendar.getInstance()
        c.timeInMillis = millis
        return c
    }

    // 08 nov 2026
    fun fecha(millis: Long): String {
        val c = calendario(millis)
        return String.format(
            Locale.US, "%02d %s %d",
            c.get(Calendar.DAY_OF_MONTH), MESES[c.get(Calendar.MONTH)], c.get(Calendar.YEAR)
        )
    }

    // 18:00
    fun hora(millis: Long): String {
        val c = calendario(millis)
        return hora(c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE))
    }

    fun hora(hora: Int, minuto: Int): String =
        String.format(Locale.US, "%02d:%02d", hora, minuto)

    // 08 nov 2026 · 18:00
    fun fechaHora(millis: Long): String = "${fecha(millis)} · ${hora(millis)}"

    // 08/11/2026 (se usa en el widget)
    fun fechaNumerica(millis: Long): String {
        val c = calendario(millis)
        return String.format(
            Locale.US, "%02d/%02d/%d",
            c.get(Calendar.DAY_OF_MONTH), c.get(Calendar.MONTH) + 1, c.get(Calendar.YEAR)
        )
    }

    fun horaActual(): String = hora(System.currentTimeMillis())

    private fun medianoche(c: Calendar): Long {
        c.set(Calendar.HOUR_OF_DAY, 0)
        c.set(Calendar.MINUTE, 0)
        c.set(Calendar.SECOND, 0)
        c.set(Calendar.MILLISECOND, 0)
        return c.timeInMillis
    }

    // Milisegundos de las 00:00 de hoy
    fun inicioDeHoy(): Long = medianoche(Calendar.getInstance())

    // Días que faltan desde hoy hasta la fecha indicada (negativo si ya pasó)
    fun diasHasta(millis: Long): Int {
        val diferencia = medianoche(calendario(millis)) - inicioDeHoy()
        return Math.round(diferencia / 86_400_000.0).toInt()
    }

    fun textoDias(dias: Int): String = when {
        dias < 0 -> "ya pasó"
        dias == 0 -> "hoy"
        dias == 1 -> "mañana"
        else -> "en $dias días"
    }
}
