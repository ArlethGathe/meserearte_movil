package com.example.meserearte

// Datos de ejemplo de los eventos (se conectarán a una base de datos después)
//
// estado:         estado del evento para el administrador (Gestión de eventos)
// disponibilidad: respuesta del mesero; solo tiene valor en los eventos
//                 que están asignados al mesero que usa la aplicación
data class Evento(
    val nombre: String,
    val inicio: Long,
    val lugar: String,
    val meseros: Int,
    var estado: EstadoEvento,
    var disponibilidad: EstadoEvento? = null
) {
    val fecha: String get() = Formato.fechaHora(inicio)
}

object DatosEventos {

    // Todos los eventos conocidos por la aplicación
    val lista = mutableListOf(
        Evento("Boda Hernández & Ruiz", Formato.crear(2026, 11, 8, 18, 0),
            "Hacienda Santa Elena", 8, EstadoEvento.CONFIRMADA,
            EstadoEvento.PENDIENTE),
        Evento("XV años Valentina", Formato.crear(2026, 11, 14, 19, 0),
            "Salón Terraza Real", 6, EstadoEvento.PENDIENTE),
        Evento("Graduación ESCOM", Formato.crear(2026, 11, 28, 10, 0),
            "Auditorio ESCOM, IPN Zacatenco", 10, EstadoEvento.CONFIRMADA,
            EstadoEvento.CONFIRMADA),
        Evento("Boda Ramírez", Formato.crear(2026, 11, 15, 17, 0),
            "Jardín Los Encinos", 8, EstadoEvento.PENDIENTE,
            EstadoEvento.PENDIENTE),
        Evento("Evento Corporativo ABC", Formato.crear(2026, 11, 22, 8, 0),
            "Hotel Fiesta Americana Reforma", 5, EstadoEvento.PENDIENTE,
            EstadoEvento.CONFIRMADA)
    )

    // Eventos que se muestran en Gestión de eventos (Vista 4)
    val gestion: List<Evento> get() = lista

    fun buscar(nombre: String): Evento? = lista.firstOrNull { it.nombre == nombre }

    // Devuelve la posición que tenía para poder restaurarlo con "Deshacer"
    fun eliminar(evento: Evento): Int {
        val posicion = lista.indexOf(evento)
        if (posicion >= 0) lista.removeAt(posicion)
        return posicion
    }

    fun restaurar(posicion: Int, evento: Evento) {
        lista.add(posicion.coerceIn(0, lista.size), evento)
    }

    // Eventos asignados al mesero, ordenados por fecha
    fun asignadosAlMesero(): List<Evento> =
        lista.filter { it.disponibilidad != null }.sortedBy { it.inicio }

    // Siguiente evento del mesero que no haya marcado como no disponible
    fun proximoDelMesero(): Evento? {
        val hoy = Formato.inicioDeHoy()
        return asignadosAlMesero().firstOrNull {
            it.disponibilidad != EstadoEvento.NO_DISPONIBLE && it.inicio >= hoy
        }
    }
}
