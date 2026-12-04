package com.example.meserearte

import com.google.firebase.firestore.DocumentSnapshot

// ---------- Asistencias: salas/{s}/eventos/{e}/asistencias/{uid} ----------
// estado: 0 = Pendiente, 1 = Asistencia, 2 = Retardo, 3 = Inasistencia
class RegistroAsistencia(
    val uid: String,
    val nombre: String,
    var estado: Int,
    var hora: String
) {
    val estadoTexto: String get() = Reglas.ESTADOS_ASISTENCIA[estado]

    companion object {
        fun desde(doc: DocumentSnapshot) = RegistroAsistencia(
            uid = doc.id,
            nombre = doc.getString("nombre") ?: "",
            estado = Reglas.ESTADOS_ASISTENCIA.indexOf(doc.getString("estado") ?: "")
                .coerceAtLeast(0),
            hora = doc.getString("hora") ?: ""
        )
    }
}

object DatosAsistencias {
    val opciones = Reglas.ESTADOS_ASISTENCIA
}

// ---------- Incidencias: salas/{s}/incidencias/{id} ----------
data class Incidencia(
    val id: String,
    val eventoId: String,
    val evento: String,
    val meseroUid: String,
    val mesero: String,
    val descripcion: String,
    val gravedad: String,
    val fecha: Long,
    val reportadaPorUid: String,
    val reportadaPor: String
) {
    companion object {
        fun desde(doc: DocumentSnapshot) = Incidencia(
            id = doc.id,
            eventoId = doc.getString("eventoId") ?: "",
            evento = doc.getString("eventoNombre") ?: "",
            meseroUid = doc.getString("meseroUid") ?: "",
            mesero = doc.getString("meseroNombre") ?: "",
            descripcion = doc.getString("descripcion") ?: "",
            gravedad = doc.getString("gravedad") ?: "Leve",
            fecha = doc.getTimestamp("fecha")?.toDate()?.time ?: 0L,
            reportadaPorUid = doc.getString("reportadaPor") ?: "",
            reportadaPor = doc.getString("reportadaPorNombre") ?: ""
        )
    }
}

// Evaluación de 1 a 5 de un mesero en el reporte final
data class Evaluacion(
    val nombre: String,
    val desempeno: Int,
    val puntualidad: Int,
    val actitud: Int,
    val uniforme: Boolean
) {
    val promedio: Float get() = (desempeno + puntualidad + actitud) / 3f
}

// ---------- Reporte final del capitán: salas/{s}/reportes/{eventoId} ----------
data class Reporte(
    val eventoId: String,
    val eventoNombre: String,
    val inicio: Long,
    val lugar: String,
    val capitanUid: String,
    val capitanNombre: String,
    val estado: String,
    val total: Int,
    val asistencias: Int,
    val retardos: Int,
    val inasistencias: Int,
    val evaluaciones: Map<String, Evaluacion>,
    val comentarios: String,
    val enviado: Long
) {
    val enviadoFinal: Boolean get() = estado == Reglas.REPORTE_ENVIADO

    companion object {
        @Suppress("UNCHECKED_CAST")
        fun desde(doc: DocumentSnapshot): Reporte {
            val crudas = doc.get("evaluaciones") as? Map<String, Map<String, Any?>> ?: emptyMap()
            val evaluaciones = crudas.mapValues { (_, v) ->
                Evaluacion(
                    nombre = v["nombre"] as? String ?: "",
                    desempeno = (v["desempeno"] as? Number)?.toInt() ?: 0,
                    puntualidad = (v["puntualidad"] as? Number)?.toInt() ?: 0,
                    actitud = (v["actitud"] as? Number)?.toInt() ?: 0,
                    uniforme = v["uniforme"] as? Boolean ?: true
                )
            }
            return Reporte(
                eventoId = doc.id,
                eventoNombre = doc.getString("eventoNombre") ?: "",
                inicio = doc.getTimestamp("inicio")?.toDate()?.time ?: 0L,
                lugar = doc.getString("lugar") ?: "",
                capitanUid = doc.getString("capitanUid") ?: "",
                capitanNombre = doc.getString("capitanNombre") ?: "",
                estado = doc.getString("estado") ?: Reglas.REPORTE_BORRADOR,
                total = doc.getLong("total")?.toInt() ?: 0,
                asistencias = doc.getLong("asistencias")?.toInt() ?: 0,
                retardos = doc.getLong("retardos")?.toInt() ?: 0,
                inasistencias = doc.getLong("inasistencias")?.toInt() ?: 0,
                evaluaciones = evaluaciones,
                comentarios = doc.getString("comentarios") ?: "",
                enviado = doc.getTimestamp("enviado")?.toDate()?.time ?: 0L
            )
        }
    }
}

// ---------- Historial (tarjetas de las Vistas 6 y 17) ----------
data class HistorialEvento(
    val eventoId: String,
    val nombre: String,
    val inicio: Long,
    val lugar: String,
    val capitan: String,
    val meseros: Int,
    val asistencias: Int,
    val retardos: Int,
    val inasistencias: Int,
    val conReporte: Boolean
) {
    val fecha: String get() = Formato.fecha(inicio)

    // Porcentaje de meseros que llegaron a tiempo
    val porcentaje: Int
        get() = if (meseros == 0) 0 else Math.round(asistencias * 100f / meseros)

    companion object {
        fun desde(r: Reporte) = HistorialEvento(
            r.eventoId, r.eventoNombre, r.inicio, r.lugar, r.capitanNombre,
            r.total, r.asistencias, r.retardos, r.inasistencias, true
        )

        // Evento finalizado cuyo capitán aún no envía el reporte
        fun desde(e: Evento) = HistorialEvento(
            e.id, e.nombre, e.inicio, e.lugar, e.capitanNombre.ifEmpty { "Sin capitán" },
            e.personal.count { e.respuestas[it] == Reglas.RESP_CONFIRMADO }, 0, 0, 0, false
        )
    }
}

object DatosReportes {

    val gravedades = listOf("Leve", "Moderada", "Grave")

    // Combina reportes enviados y eventos finalizados sin reporte
    fun historial(eventos: List<Evento>, reportes: List<Reporte>): List<HistorialEvento> {
        val porEvento = reportes.filter { it.enviadoFinal }.associateBy { it.eventoId }
        val desdeEventos = eventos.filter { it.finalizado }.map { e ->
            porEvento[e.id]?.let { HistorialEvento.desde(it) } ?: HistorialEvento.desde(e)
        }
        // Reportes cuyo evento ya no está en la lista (por ejemplo, eliminado)
        val ids = desdeEventos.map { it.eventoId }.toSet()
        val huerfanos = porEvento.values.filter { it.eventoId !in ids }.map { HistorialEvento.desde(it) }
        return (desdeEventos + huerfanos).sortedByDescending { it.inicio }
    }

    fun incidenciasDe(eventoId: String, incidencias: List<Incidencia>): Int =
        incidencias.count { it.eventoId == eventoId }

    // Porcentaje de llegadas puntuales de una lista de eventos con reporte
    fun asistenciaPromedio(lista: List<HistorialEvento>): Int {
        val conReporte = lista.filter { it.conReporte }
        val total = conReporte.sumOf { it.meseros }
        if (total == 0) return 0
        return Math.round(conReporte.sumOf { it.asistencias } * 100f / total)
    }

    fun resumenTexto(
        titulo: String,
        lista: List<HistorialEvento>,
        incidencias: List<Incidencia>
    ): String {
        val sb = StringBuilder(titulo)
        for (e in lista) {
            sb.append("\n\n• ${e.nombre} (${e.fecha})")
            if (e.conReporte) {
                sb.append("\n  Asistencia puntual: ${e.porcentaje}%")
                sb.append(" · Retardos: ${e.retardos}")
                sb.append(" · Inasistencias: ${e.inasistencias}")
            } else {
                sb.append("\n  Reporte del capitán pendiente")
            }
            sb.append(" · Incidencias: ${incidenciasDe(e.eventoId, incidencias)}")
        }
        sb.append("\n\nEventos: ${lista.size} · Asistencia puntual promedio: ")
        sb.append("${asistenciaPromedio(lista)}%")
        return sb.toString()
    }
}
