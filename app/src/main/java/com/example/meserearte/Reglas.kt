package com.example.meserearte

import java.util.Calendar
import java.util.TimeZone
import kotlin.random.Random

// Reglas de negocio de MesereArte sin dependencias de Android ni de Firebase.
// Se usan desde las pantallas y desde el repositorio, y tienen pruebas unitarias.
object Reglas {

    const val ROL_ADMIN = "administrador"
    const val ROL_MESERO = "mesero"

    // Respuestas de disponibilidad de un mesero asignado
    const val RESP_PENDIENTE = "Pendiente"
    const val RESP_CONFIRMADO = "Confirmado"
    const val RESP_NO_DISPONIBLE = "No disponible"

    // Estados de asistencia (coinciden con las opciones del Spinner del capitán)
    val ESTADOS_ASISTENCIA = listOf("Pendiente", "Asistencia", "Retardo", "Inasistencia")

    // Estados del reporte final del capitán
    const val REPORTE_BORRADOR = "Borrador"
    const val REPORTE_ENVIADO = "Enviado"

    val TIPOS_EVENTO = listOf(
        "Boda", "XV años", "Graduación", "Corporativo", "Bautizo", "Cumpleaños", "Otro"
    )

    val ZONA_MEXICO: TimeZone = TimeZone.getTimeZone("America/Mexico_City")

    private const val CARACTERES_CODIGO = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

    // Mismo formato que la web (MESA + 5 caracteres sin 0, O, 1 ni I)
    fun generarCodigoSala(aleatorio: Random = Random.Default): String {
        val sb = StringBuilder("MESA")
        repeat(5) { sb.append(CARACTERES_CODIGO[aleatorio.nextInt(CARACTERES_CODIGO.length)]) }
        return sb.toString()
    }

    fun normalizarCodigo(codigo: String): String =
        codigo.trim().uppercase().replace(" ", "")

    fun codigoConFormatoValido(codigo: String): Boolean =
        Regex("^MESA[$CARACTERES_CODIGO]{5}$").matches(normalizarCodigo(codigo))

    // Dos intervalos [inicio, fin) se traslapan si cada uno empieza antes de que termine el otro
    fun traslapan(inicioA: Long, finA: Long, inicioB: Long, finB: Long): Boolean =
        inicioA < finB && inicioB < finA

    // Si la hora de fin es menor o igual a la de inicio, el evento termina al día siguiente
    fun calcularFin(inicio: Long, horaFin: Int, minutoFin: Int): Long {
        val c = Calendar.getInstance()
        c.timeInMillis = inicio
        c.set(Calendar.HOUR_OF_DAY, horaFin)
        c.set(Calendar.MINUTE, minutoFin)
        c.set(Calendar.SECOND, 0)
        c.set(Calendar.MILLISECOND, 0)
        if (c.timeInMillis <= inicio) c.add(Calendar.DAY_OF_MONTH, 1)
        return c.timeInMillis
    }

    // Reglas 1 y 2: con personal asignado debe existir un capitán que pertenezca al equipo
    fun validarAsignacion(personal: Collection<String>, capitanUid: String): String? = when {
        personal.isEmpty() && capitanUid.isNotEmpty() ->
            "No puede haber capitán sin personal asignado"
        personal.isNotEmpty() && capitanUid.isEmpty() ->
            "Selecciona un capitán para el equipo"
        personal.isNotEmpty() && capitanUid !in personal ->
            "El capitán debe pertenecer al equipo asignado"
        else -> null
    }

    // Regla 4: busca el primer evento de la agenda del mesero que se traslapa
    // con el intervalo indicado (se ignora el propio evento)
    fun buscarTraslape(
        agenda: Map<String, Pair<Long, Long>>,
        eventoId: String,
        inicio: Long,
        fin: Long
    ): String? = agenda.entries.firstOrNull { (id, intervalo) ->
        id != eventoId && traslapan(inicio, fin, intervalo.first, intervalo.second)
    }?.key

    // Mismo lugar el mismo día (regla de ubicación de la web)
    fun mismoLugarYDia(lugarA: String, inicioA: Long, lugarB: String, inicioB: Long): Boolean =
        normalizarLugar(lugarA) == normalizarLugar(lugarB) && mismoDiaMexico(inicioA, inicioB)

    fun normalizarLugar(lugar: String): String =
        lugar.trim().lowercase().replace(Regex("\\s+"), " ")

    fun mismoDiaMexico(a: Long, b: Long): Boolean {
        val ca = Calendar.getInstance(ZONA_MEXICO).apply { timeInMillis = a }
        val cb = Calendar.getInstance(ZONA_MEXICO).apply { timeInMillis = b }
        return ca.get(Calendar.YEAR) == cb.get(Calendar.YEAR) &&
                ca.get(Calendar.DAY_OF_YEAR) == cb.get(Calendar.DAY_OF_YEAR)
    }

    // La asistencia solo se registra el día del evento (hora de la Ciudad de México)
    // o, si termina en la madrugada, hasta la hora de fin.
    fun asistenciaHabilitada(inicio: Long, fin: Long, ahora: Long): Boolean =
        mismoDiaMexico(inicio, ahora) || (ahora in inicio..fin)

    // El reporte final se elabora desde el día del evento
    fun reporteHabilitado(inicio: Long, ahora: Long): Boolean =
        ahora >= inicioDelDiaMexico(inicio)

    fun inicioDelDiaMexico(millis: Long): Long {
        val c = Calendar.getInstance(ZONA_MEXICO)
        c.timeInMillis = millis
        c.set(Calendar.HOUR_OF_DAY, 0)
        c.set(Calendar.MINUTE, 0)
        c.set(Calendar.SECOND, 0)
        c.set(Calendar.MILLISECOND, 0)
        return c.timeInMillis
    }

    // Estado del evento para el administrador
    fun estadoEvento(
        fin: Long,
        personal: Collection<String>,
        capitanUid: String,
        respuestas: Map<String, String>,
        ahora: Long
    ): String = when {
        fin < ahora -> "Finalizado"
        personal.isNotEmpty() && capitanUid.isNotEmpty() &&
                personal.all { respuestas[it] == RESP_CONFIRMADO } -> "Confirmado"
        else -> "Programado"
    }

    // Para enviar el reporte cada mesero con asistencia (salvo el capitán) debe
    // tener evaluación de 1 a 5 en desempeño, puntualidad y actitud.
    fun faltanEvaluaciones(
        presentes: Collection<String>,
        capitanUid: String,
        evaluaciones: Map<String, Triple<Int, Int, Int>>
    ): List<String> = presentes.filter { uid ->
        if (uid == capitanUid) return@filter false
        val e = evaluaciones[uid] ?: return@filter true
        listOf(e.first, e.second, e.third).any { it !in 1..5 }
    }
}
