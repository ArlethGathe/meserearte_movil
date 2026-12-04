package com.example.meserearte

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import java.util.Date

// Evento almacenado en Firestore: salas/{salaId}/eventos/{id}
//
// personal:   uid de los meseros asignados
// nombres:    uid -> nombre visible (para no consultar cada perfil)
// respuestas: uid -> Pendiente | Confirmado | No disponible
// capitanUid: capitán designado SOLO para este evento ("" si no hay)
data class Evento(
    val id: String = "",
    val salaId: String = "",
    val nombre: String = "",
    val tipo: String = "",
    val inicio: Long = 0L,
    val fin: Long = 0L,
    val lugar: String = "",
    val uniforme: String = "",
    val invitados: Int = 0,
    val requeridos: Int = 0,
    val observaciones: String = "",
    val personal: List<String> = emptyList(),
    val nombres: Map<String, String> = emptyMap(),
    val respuestas: Map<String, String> = emptyMap(),
    val capitanUid: String = "",
    val requiereCapitan: Boolean = false
) {
    val fecha: String get() = Formato.fechaHora(inicio)
    val horario: String get() = "${Formato.fecha(inicio)} · ${Formato.hora(inicio)} – ${Formato.hora(fin)}"
    val meseros: Int get() = personal.size
    val capitanNombre: String get() = nombres[capitanUid] ?: ""

    // Estado para el administrador (Programado, Confirmado o Finalizado)
    val estado: EstadoEvento
        get() = when (Reglas.estadoEvento(fin, personal, capitanUid, respuestas, System.currentTimeMillis())) {
            "Finalizado" -> EstadoEvento.FINALIZADO
            "Confirmado" -> EstadoEvento.CONFIRMADA
            else -> EstadoEvento.PROGRAMADO
        }

    val finalizado: Boolean get() = fin < System.currentTimeMillis()

    // Respuesta de un mesero concreto
    fun disponibilidadDe(uid: String): EstadoEvento? {
        if (uid !in personal) return null
        return when (respuestas[uid]) {
            Reglas.RESP_CONFIRMADO -> EstadoEvento.CONFIRMADA
            Reglas.RESP_NO_DISPONIBLE -> EstadoEvento.NO_DISPONIBLE
            else -> EstadoEvento.PENDIENTE
        }
    }

    // Respuesta del usuario que tiene la sesión abierta
    val disponibilidad: EstadoEvento? get() = disponibilidadDe(Sesion.uid)

    fun aMapa(): Map<String, Any> = mapOf(
        "nombre" to nombre,
        "tipo" to tipo,
        "inicio" to Timestamp(Date(inicio)),
        "fin" to Timestamp(Date(fin)),
        "lugar" to lugar,
        "uniforme" to uniforme,
        "invitados" to invitados,
        "requeridos" to requeridos,
        "observaciones" to observaciones,
        "personal" to personal,
        "nombres" to nombres,
        "respuestas" to respuestas,
        "capitanUid" to capitanUid,
        "requiereCapitan" to requiereCapitan
    )

    companion object {
        @Suppress("UNCHECKED_CAST")
        fun desde(doc: DocumentSnapshot, salaId: String): Evento = Evento(
            id = doc.id,
            salaId = salaId,
            nombre = doc.getString("nombre") ?: "",
            tipo = doc.getString("tipo") ?: "",
            inicio = doc.getTimestamp("inicio")?.toDate()?.time ?: 0L,
            fin = doc.getTimestamp("fin")?.toDate()?.time ?: 0L,
            lugar = doc.getString("lugar") ?: "",
            uniforme = doc.getString("uniforme") ?: "",
            invitados = doc.getLong("invitados")?.toInt() ?: 0,
            requeridos = doc.getLong("requeridos")?.toInt() ?: 0,
            observaciones = doc.getString("observaciones") ?: "",
            personal = (doc.get("personal") as? List<String>) ?: emptyList(),
            nombres = (doc.get("nombres") as? Map<String, String>) ?: emptyMap(),
            respuestas = (doc.get("respuestas") as? Map<String, String>) ?: emptyMap(),
            capitanUid = doc.getString("capitanUid") ?: "",
            requiereCapitan = doc.getBoolean("requiereCapitan") ?: false
        )
    }
}

// Copia en memoria de los últimos eventos leídos de Firestore. La usan el widget,
// los menús y las pantallas que reciben solo el id del evento.
object DatosEventos {

    val lista = mutableListOf<Evento>()

    fun reemplazar(eventos: List<Evento>) {
        lista.clear()
        lista.addAll(eventos.sortedBy { it.inicio })
    }

    fun actualizar(evento: Evento) {
        val i = lista.indexOfFirst { it.id == evento.id }
        if (i >= 0) lista[i] = evento else lista.add(evento)
        lista.sortBy { it.inicio }
    }

    fun buscar(id: String?): Evento? = lista.firstOrNull { it.id == id }

    // Eventos asignados al mesero con sesión, ordenados por fecha
    fun asignadosAlMesero(): List<Evento> =
        lista.filter { Sesion.uid in it.personal }.sortedBy { it.inicio }

    // Siguiente evento del mesero que no haya marcado como no disponible
    fun proximoDelMesero(): Evento? {
        val ahora = System.currentTimeMillis()
        return asignadosAlMesero().firstOrNull {
            it.disponibilidad != EstadoEvento.NO_DISPONIBLE && it.fin >= ahora
        }
    }

    // Eventos en los que el mesero con sesión es capitán
    fun comoCapitan(): List<Evento> =
        lista.filter { it.capitanUid == Sesion.uid && Sesion.uid.isNotEmpty() }
            .sortedBy { it.inicio }
}
