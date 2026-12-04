package com.example.meserearte

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import kotlin.random.Random

// Pruebas de las reglas de negocio de MesereArte (sin dispositivo ni Firebase).
// Ejecutar: ./gradlew testDebugUnitTest
class ReglasTest {

    private val hora = 3_600_000L

    // Fecha en la zona de la Ciudad de México
    private fun mx(anio: Int, mes: Int, dia: Int, h: Int, m: Int = 0): Long {
        val c = Calendar.getInstance(Reglas.ZONA_MEXICO)
        c.clear()
        c.set(anio, mes - 1, dia, h, m)
        return c.timeInMillis
    }

    // ---------- Código de sala ----------

    @Test
    fun codigoDeSala_tieneFormatoDeLaWeb() {
        repeat(200) {
            val codigo = Reglas.generarCodigoSala(Random(it))
            assertEquals(9, codigo.length)
            assertTrue(codigo.startsWith("MESA"))
            assertTrue("Código inválido: $codigo", Reglas.codigoConFormatoValido(codigo))
            // Sin caracteres que se confunden
            assertFalse(codigo.substring(4).any { c -> c in "01IO" })
        }
    }

    @Test
    fun codigoDeSala_seNormalizaAntesDeValidar() {
        assertEquals("MESA7K2QX", Reglas.normalizarCodigo("  mesa 7k2qx "))
        assertTrue(Reglas.codigoConFormatoValido(" mesa7k2qx"))
        assertFalse(Reglas.codigoConFormatoValido("MESA7K2Q"))     // corto
        assertFalse(Reglas.codigoConFormatoValido("MESA7K2Q0"))    // contiene 0
        assertFalse(Reglas.codigoConFormatoValido("SALA7K2QX"))    // prefijo
    }

    // ---------- Reglas 1, 2 y 3: capitán ----------

    @Test
    fun asignacion_conPersonalRequiereCapitan() {
        assertNotNull(Reglas.validarAsignacion(listOf("a", "b"), ""))
    }

    @Test
    fun asignacion_capitanDebePertenecerAlEquipo() {
        assertNotNull(Reglas.validarAsignacion(listOf("a", "b"), "z"))
        assertNull(Reglas.validarAsignacion(listOf("a", "b"), "b"))
    }

    @Test
    fun asignacion_sinPersonalNoAdmiteCapitan() {
        assertNull(Reglas.validarAsignacion(emptyList(), ""))
        assertNotNull(Reglas.validarAsignacion(emptyList(), "a"))
    }

    // ---------- Regla 4: traslapes ----------

    @Test
    fun traslape_intervalosQueSeCruzan() {
        assertTrue(Reglas.traslapan(0, 5 * hora, 4 * hora, 8 * hora))
        assertTrue(Reglas.traslapan(2 * hora, 3 * hora, 0, 10 * hora)) // contenido
    }

    @Test
    fun traslape_eventosConsecutivosNoChocan() {
        // Uno termina exactamente cuando empieza el otro
        assertFalse(Reglas.traslapan(0, 5 * hora, 5 * hora, 8 * hora))
        assertFalse(Reglas.traslapan(9 * hora, 12 * hora, 0, 5 * hora))
    }

    @Test
    fun traslape_seBuscaEnLaAgendaIgnorandoElMismoEvento() {
        val agenda = mapOf(
            "boda" to (mx(2026, 12, 12, 18) to mx(2026, 12, 13, 2)),
            "xv" to (mx(2026, 12, 13, 14) to mx(2026, 12, 13, 20))
        )
        // Regla 5: mismo día pero sin traslape -> permitido
        assertNull(Reglas.buscarTraslape(agenda, "nuevo", mx(2026, 12, 12, 8), mx(2026, 12, 12, 13)))
        // Se cruza con la boda (que termina de madrugada)
        assertEquals("boda", Reglas.buscarTraslape(agenda, "nuevo", mx(2026, 12, 13, 1), mx(2026, 12, 13, 5)))
        // Editar la propia boda no choca consigo misma
        assertNull(Reglas.buscarTraslape(agenda, "boda", mx(2026, 12, 12, 19), mx(2026, 12, 13, 1)))
    }

    @Test
    fun horaDeFinMenorQueInicio_terminaAlDiaSiguiente() {
        val inicio = Formato.crear(2026, 12, 12, 20, 0)
        val fin = Reglas.calcularFin(inicio, 2, 0)
        assertEquals(6 * hora, fin - inicio)
        val mismoDia = Reglas.calcularFin(inicio, 23, 30)
        assertEquals(3 * hora + 30 * 60_000L, mismoDia - inicio)
    }

    // ---------- Regla de ubicación ----------

    @Test
    fun ubicacion_mismoLugarMismoDiaSeRechaza() {
        assertTrue(Reglas.mismoLugarYDia(
            "Hacienda  Santa Elena", mx(2026, 12, 12, 10),
            "hacienda santa elena ", mx(2026, 12, 12, 19)
        ))
        assertFalse(Reglas.mismoLugarYDia(
            "Hacienda Santa Elena", mx(2026, 12, 12, 10),
            "Jardín Los Encinos", mx(2026, 12, 12, 19)
        ))
        assertFalse(Reglas.mismoLugarYDia(
            "Hacienda Santa Elena", mx(2026, 12, 12, 10),
            "Hacienda Santa Elena", mx(2026, 12, 13, 10)
        ))
    }

    // ---------- Estado del evento ----------

    @Test
    fun estado_finalizadoConfirmadoProgramado() {
        val ahora = mx(2026, 12, 4, 12)
        val equipo = listOf("a", "b")
        assertEquals("Finalizado",
            Reglas.estadoEvento(ahora - 1, equipo, "a", emptyMap(), ahora))
        assertEquals("Confirmado", Reglas.estadoEvento(ahora + hora, equipo, "a",
            mapOf("a" to Reglas.RESP_CONFIRMADO, "b" to Reglas.RESP_CONFIRMADO), ahora))
        assertEquals("Programado", Reglas.estadoEvento(ahora + hora, equipo, "a",
            mapOf("a" to Reglas.RESP_CONFIRMADO, "b" to Reglas.RESP_PENDIENTE), ahora))
        // Sin capitán no puede estar confirmado (regla 6)
        assertEquals("Programado", Reglas.estadoEvento(ahora + hora, equipo, "",
            mapOf("a" to Reglas.RESP_CONFIRMADO, "b" to Reglas.RESP_CONFIRMADO), ahora))
        assertEquals("Programado", Reglas.estadoEvento(ahora + hora, emptyList(), "", emptyMap(), ahora))
    }

    // ---------- Asistencia y reporte solo el día del evento ----------

    @Test
    fun asistencia_soloElDiaDelEvento() {
        val inicio = mx(2026, 12, 12, 18)
        val fin = mx(2026, 12, 13, 2)
        assertFalse(Reglas.asistenciaHabilitada(inicio, fin, mx(2026, 12, 11, 23)))
        assertTrue(Reglas.asistenciaHabilitada(inicio, fin, mx(2026, 12, 12, 8)))
        // Madrugada del día siguiente, antes del fin
        assertTrue(Reglas.asistenciaHabilitada(inicio, fin, mx(2026, 12, 13, 1)))
        assertFalse(Reglas.asistenciaHabilitada(inicio, fin, mx(2026, 12, 13, 9)))
    }

    @Test
    fun reporte_desdeElDiaDelEvento() {
        val inicio = mx(2026, 12, 12, 18)
        assertFalse(Reglas.reporteHabilitado(inicio, mx(2026, 12, 11, 23, 59)))
        assertTrue(Reglas.reporteHabilitado(inicio, mx(2026, 12, 12, 0, 0)))
        assertTrue(Reglas.reporteHabilitado(inicio, mx(2026, 12, 20, 10)))
    }

    @Test
    fun reporte_exigeEvaluacionDeQuienesAsistieronExceptoElCapitan() {
        val presentes = listOf("cap", "a", "b")
        val faltan = Reglas.faltanEvaluaciones(presentes, "cap",
            mapOf("a" to Triple(5, 4, 5), "b" to Triple(3, 0, 4)))
        assertEquals(listOf("b"), faltan)   // b tiene una calificación fuera de 1..5
        assertTrue(Reglas.faltanEvaluaciones(presentes, "cap",
            mapOf("a" to Triple(5, 4, 5), "b" to Triple(3, 3, 4))).isEmpty())
    }
}
