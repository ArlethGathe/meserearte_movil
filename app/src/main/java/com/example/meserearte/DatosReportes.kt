package com.example.meserearte

// Capitán que usa la app en el modo de demostración
const val CAPITAN_DEMO = "María López"

// ---------- Asistencias (compartidas por la vista del capitán) ----------
// estado: 0 = Sin registrar, 1 = Asistencia, 2 = Retardo, 3 = Inasistencia
class RegistroAsistencia(val nombre: String, var estado: Int, var hora: String)

object DatosAsistencias {
    val opciones = listOf("Pendiente", "Asistencia", "Retardo", "Inasistencia")

    val lista = mutableListOf(
        RegistroAsistencia("María López", 1, "17:40"),
        RegistroAsistencia("Juan Pérez", 1, "17:48"),
        RegistroAsistencia("Ana Torres", 0, ""),
        RegistroAsistencia("Luis Gómez", 2, "18:10")
    )
}

// ---------- Historial y reportes ----------

data class HistorialEvento(
    val nombre: String,
    val inicio: Long,
    val lugar: String,
    val capitan: String,
    val meseros: Int,
    val asistencias: Int,
    val retardos: Int,
    val inasistencias: Int
) {
    val fecha: String get() = Formato.fecha(inicio)

    // Porcentaje de meseros que llegaron a tiempo
    val porcentaje: Int
        get() = if (meseros == 0) 0 else Math.round(asistencias * 100f / meseros)
}

data class Incidencia(
    val id: Int,
    val evento: String,
    val mesero: String,
    val descripcion: String,
    val gravedad: String,
    val fecha: Long,
    val reportadaPor: String
)

data class UniformeEvento(
    val evento: String,
    val requerido: String,
    val completos: Int,
    val total: Int
)

data class ResumenMesero(
    val nombre: String,
    val asistencias: Int,
    val retardos: Int,
    val inasistencias: Int
)

object DatosReportes {

    val gravedades = listOf("Leve", "Moderada", "Grave")

    val historial = listOf(
        HistorialEvento("Boda Torres & Vega", Formato.crear(2026, 9, 12, 18, 0),
            "Jardín Los Encinos", "María López", 8, 7, 1, 0),
        HistorialEvento("XV años Camila", Formato.crear(2026, 9, 26, 19, 0),
            "Salón Terraza Real", "Juan Pérez", 6, 5, 0, 1),
        HistorialEvento("Graduación CECyT 9", Formato.crear(2026, 10, 10, 10, 0),
            "Auditorio Zacatenco", "María López", 10, 9, 1, 0),
        HistorialEvento("Cena corporativa XYZ", Formato.crear(2026, 10, 17, 20, 0),
            "Hotel Fiesta Americana Reforma", "Ana Torres", 5, 4, 1, 0)
    )

    val incidencias = mutableListOf(
        Incidencia(1, "Boda Torres & Vega", "Juan Pérez",
            "Copa rota durante el brindis", "Leve",
            Formato.crear(2026, 9, 12, 21, 30), "María López"),
        Incidencia(2, "Cena corporativa XYZ", "Luis Gómez",
            "Derrame de bebida sobre un invitado", "Moderada",
            Formato.crear(2026, 10, 17, 22, 15), "Ana Torres")
    )

    val uniformes = listOf(
        UniformeEvento("Boda Torres & Vega",
            "Camisa blanca, pantalón negro y moño", 7, 8),
        UniformeEvento("XV años Camila",
            "Camisa blanca y pantalón negro", 6, 6),
        UniformeEvento("Graduación CECyT 9",
            "Camisa blanca, pantalón negro y mandil", 8, 10),
        UniformeEvento("Cena corporativa XYZ",
            "Traje negro y corbata", 4, 5)
    )

    val resumenMeseros = listOf(
        ResumenMesero("María López", 4, 0, 0),
        ResumenMesero("Juan Pérez", 3, 1, 0),
        ResumenMesero("Ana Torres", 3, 0, 1),
        ResumenMesero("Luis Gómez", 2, 2, 0)
    )

    private var siguienteId = 3

    fun agregarIncidencia(
        evento: String, mesero: String, descripcion: String,
        gravedad: String, reportadaPor: String
    ) {
        incidencias.add(
            Incidencia(
                siguienteId++, evento, mesero, descripcion, gravedad,
                System.currentTimeMillis(), reportadaPor
            )
        )
    }

    fun incidenciasDe(evento: String): Int = incidencias.count { it.evento == evento }

    // Eventos del historial y eventos actuales, sin repetir
    fun nombresEventos(): List<String> =
        (historial.map { it.nombre } + DatosEventos.lista.map { it.nombre }).distinct()

    // Porcentaje de llegadas puntuales de una lista de eventos
    fun asistenciaPromedio(lista: List<HistorialEvento>): Int {
        val total = lista.sumOf { it.meseros }
        if (total == 0) return 0
        return Math.round(lista.sumOf { it.asistencias } * 100f / total)
    }

    fun resumenTexto(titulo: String, lista: List<HistorialEvento>): String {
        val sb = StringBuilder(titulo)
        for (e in lista) {
            sb.append("\n\n• ${e.nombre} (${e.fecha})")
            sb.append("\n  Asistencia puntual: ${e.porcentaje}%")
            sb.append(" · Retardos: ${e.retardos}")
            sb.append(" · Inasistencias: ${e.inasistencias}")
            sb.append(" · Incidencias: ${incidenciasDe(e.nombre)}")
        }
        sb.append("\n\nEventos: ${lista.size} · Asistencia puntual promedio: ")
        sb.append("${asistenciaPromedio(lista)}%")
        return sb.toString()
    }
}
