package com.example.meserearte

import android.app.Activity
import android.content.Intent
import android.view.MenuItem
import android.view.View
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar

// ---------- Claves de los Intent (extras) ----------
const val EXTRA_CORREO = "correo_usuario"
const val EXTRA_EVENTO = "evento_nombre"
const val EXTRA_FECHA = "evento_fecha"
const val EXTRA_LUGAR = "evento_lugar"
const val EXTRA_EVENTO_ID = "evento_id"

// ---------- Estados de un evento ----------
enum class EstadoEvento(val texto: String, val fondo: Int, val colorTexto: Int) {
    PENDIENTE("Pendiente", R.drawable.bg_chip_pending, R.color.warn_text),
    PROGRAMADO("Programado", R.drawable.bg_chip_pending, R.color.warn_text),
    CONFIRMADA("Confirmada", R.drawable.bg_chip_confirmed, R.color.ok_text),
    NO_DISPONIBLE("No disponible", R.drawable.bg_chip_cancelled, R.color.bad_text),
    FINALIZADO("Finalizado", R.drawable.bg_chip_confirmed, R.color.ok_text),
    SIN_CAPITAN("Requiere capitán", R.drawable.bg_chip_cancelled, R.color.bad_text)
}

// Cambia el texto y los colores de una etiqueta de estado
fun TextView.aplicarEstado(estado: EstadoEvento) {
    text = estado.texto
    setBackgroundResource(estado.fondo)
    setTextColor(context.getColor(estado.colorTexto))
    tag = estado
}

// ---------- Snackbar con los colores de MesereArte ----------
fun Activity.mostrarSnackbar(
    mensaje: String,
    accion: String? = null,
    alAccionar: (() -> Unit)? = null
): Snackbar {
    val snackbar = Snackbar.make(
        findViewById(android.R.id.content),
        mensaje,
        Snackbar.LENGTH_LONG
    )
    snackbar.setBackgroundTint(getColor(R.color.brown_dark))
    snackbar.setTextColor(getColor(R.color.white))
    if (accion != null && alAccionar != null) {
        snackbar.setActionTextColor(getColor(R.color.tan))
        snackbar.setAction(accion) { alAccionar() }
    }
    snackbar.show()
    return snackbar
}

// Android 13 o superior: pide el permiso para mostrar los avisos que llegan
fun Activity.pedirPermisoNotificaciones() {
    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU &&
        androidx.core.content.ContextCompat.checkSelfPermission(
            this, android.Manifest.permission.POST_NOTIFICATIONS
        ) != android.content.pm.PackageManager.PERMISSION_GRANTED
    ) {
        androidx.core.app.ActivityCompat.requestPermissions(
            this, arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 7
        )
    }
}

fun Activity.avisarEnDesarrollo(seccion: String) {
    mostrarSnackbar("$seccion: vista en desarrollo")
}

// ---------- Cerrar sesión ----------

// Cierra la sesión de Firebase, detiene los avisos y regresa al acceso
fun Activity.cerrarSesion() {
    Notificaciones.detener()
    Repositorio.cerrarSesion()
    Almacen.borrarSesion(this)
    ProximoEventoPrefs.guardar(this, null)
    val intent = Intent(this, LoginActivity::class.java)
    intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
    startActivity(intent)
    finish()
}

// Alerta de confirmación antes de cerrar sesión
fun Activity.confirmarCerrarSesion() {
    MaterialAlertDialogBuilder(this)
        .setTitle("¿Cerrar sesión?")
        .setMessage("Regresarás a la pantalla de inicio de sesión.")
        .setNegativeButton("Cancelar", null)
        .setPositiveButton("Cerrar sesión") { _, _ -> cerrarSesion() }
        .show()
}

// ---------- Barra superior, pestañas y menú del ADMINISTRADOR ----------

private fun AppCompatActivity.correoActual(): String =
    Sesion.usuario?.correo ?: intent.getStringExtra(EXTRA_CORREO) ?: ""

// Resalta la pestaña de la pantalla actual
private fun marcarPestanaActiva(tab: TextView) {
    tab.setBackgroundResource(R.drawable.bg_tab_selected)
    tab.setTextColor(tab.context.getColor(R.color.burgundy))
    tab.setTypeface(tab.typeface, android.graphics.Typeface.BOLD)
}

fun AppCompatActivity.configurarBarraAdmin(tabActual: Int) {
    val toolbar = findViewById<MaterialToolbar>(R.id.toolbarAdmin)
    setSupportActionBar(toolbar)

    val correo = correoActual()
    if (correo.isNotEmpty()) toolbar.subtitle = correo

    val pestanas = listOf(
        R.id.tabInicio to "Inicio",
        R.id.tabSalas to "Salas",
        R.id.tabUsuarios to "Usuarios",
        R.id.tabEventos to "Eventos",
        R.id.tabAsignaciones to "Asignaciones",
        R.id.tabReportes to "Reportes"
    )

    for ((id, nombre) in pestanas) {
        val tab = findViewById<TextView>(id)
        if (id == tabActual) marcarPestanaActiva(tab)

        tab.setOnClickListener {
            when (id) {
                R.id.tabInicio -> volverAlPanel()
                R.id.tabEventos -> abrirSeccionAdmin(EventosActivity::class.java)
                R.id.tabReportes -> abrirSeccionAdmin(ReportesActivity::class.java)
                R.id.tabUsuarios -> abrirSeccionAdmin(UsuariosActivity::class.java)
                R.id.tabSalas -> abrirSeccionAdmin(SalasActivity::class.java)
                R.id.tabAsignaciones -> abrirSeccionAdmin(AsignacionesActivity::class.java)
                else -> avisarEnDesarrollo(nombre)
            }
        }
    }
}

// Intent explícito hacia otra sección del administrador (lleva el correo)
fun AppCompatActivity.abrirSeccionAdmin(destino: Class<*>) {
    if (this.javaClass == destino) return
    val intent = Intent(this, destino)
    intent.putExtra(EXTRA_CORREO, correoActual())
    startActivity(intent)
    // El panel queda en la pila; las demás secciones se reemplazan entre sí
    if (this !is PanelAdminActivity) finish()
}

fun AppCompatActivity.volverAlPanel() {
    if (this !is PanelAdminActivity) finish()
}

fun AppCompatActivity.manejarMenuAdmin(item: MenuItem): Boolean {
    return when (item.itemId) {
        R.id.menu_admin_cerrar_sesion -> {
            confirmarCerrarSesion()
            true
        }
        R.id.menu_admin_eventos -> {
            abrirSeccionAdmin(EventosActivity::class.java)
            true
        }
        R.id.menu_admin_usuarios -> {
            abrirSeccionAdmin(UsuariosActivity::class.java)
            true
        }
        R.id.menu_admin_reportes -> {
            abrirSeccionAdmin(ReportesActivity::class.java)
            true
        }
        R.id.menu_admin_notificaciones -> {
            abrirSeccionAdmin(NotificacionesAdminActivity::class.java)
            true
        }
        R.id.menu_admin_salas -> {
            abrirSeccionAdmin(SalasActivity::class.java)
            true
        }
        R.id.menu_admin_asignaciones -> {
            abrirSeccionAdmin(AsignacionesActivity::class.java)
            true
        }
        else -> false
    }
}

// ---------- Barra superior, pestañas y menú del MESERO ----------

fun AppCompatActivity.configurarBarraMesero(tabActual: Int) {
    val toolbar = findViewById<MaterialToolbar>(R.id.toolbarMesero)
    setSupportActionBar(toolbar)

    val correo = correoActual()
    if (correo.isNotEmpty()) toolbar.subtitle = correo

    val pestanas = listOf(
        R.id.tabInicio,
        R.id.tabMisEventos,
        R.id.tabDisponibilidad,
        R.id.tabNotificaciones
    )

    for (id in pestanas) {
        val tab = findViewById<TextView>(id)
        if (id == tabActual) marcarPestanaActiva(tab)

        tab.setOnClickListener {
            when (id) {
                R.id.tabInicio -> irAInicioMesero()
                R.id.tabMisEventos -> abrirMisEventos()
                R.id.tabDisponibilidad ->
                    abrirSeccionMesero(DisponibilidadActivity::class.java)
                R.id.tabNotificaciones ->
                    abrirSeccionMesero(NotificacionesMeseroActivity::class.java)
            }
        }
    }
}

// Intent explícito hacia otra sección del mesero.
// Inicio queda en la pila; las demás secciones se reemplazan entre sí.
fun AppCompatActivity.abrirSeccionMesero(
    destino: Class<*>,
    configurar: Intent.() -> Unit = {}
) {
    if (this.javaClass == destino) return
    val nuevo = Intent(this, destino)
    nuevo.putExtra(EXTRA_CORREO, correoActual())
    nuevo.configurar()
    startActivity(nuevo)
    if (this !is InicioMeseroActivity) finish()
}

fun AppCompatActivity.irAInicioMesero() {
    if (this is InicioMeseroActivity) return
    // Si la pantalla se abrió desde un widget o una notificación no hay Inicio debajo
    if (isTaskRoot) {
        val intent = Intent(this, InicioMeseroActivity::class.java)
        intent.putExtra(EXTRA_CORREO, correoActual())
        startActivity(intent)
    }
    finish()
}

// Eventos asignados: abre el próximo evento del mesero (la pantalla permite
// cambiar a cualquiera de sus eventos)
fun AppCompatActivity.abrirMisEventos() {
    val evento = DatosEventos.proximoDelMesero()
        ?: DatosEventos.asignadosAlMesero().lastOrNull()
    abrirSeccionMesero(EventosAsignadosActivity::class.java) {
        if (evento != null) putExtra(EXTRA_EVENTO_ID, evento.id)
    }
}

fun AppCompatActivity.manejarMenuMesero(item: MenuItem): Boolean {
    return when (item.itemId) {
        R.id.menu_mesero_cerrar_sesion -> {
            confirmarCerrarSesion()
            true
        }
        R.id.menu_mesero_inicio -> {
            irAInicioMesero()
            true
        }
        R.id.menu_mesero_mis_eventos -> {
            abrirMisEventos()
            true
        }
        R.id.menu_mesero_disponibilidad -> {
            abrirSeccionMesero(DisponibilidadActivity::class.java)
            true
        }
        R.id.menu_mesero_notificaciones -> {
            abrirSeccionMesero(NotificacionesMeseroActivity::class.java)
            true
        }
        R.id.menu_mesero_perfil -> {
            abrirSeccionMesero(PerfilActivity::class.java)
            true
        }
        R.id.menu_mesero_capitan -> {
            abrirSeccionMesero(EventoCapitanActivity::class.java)
            true
        }
        else -> false
    }
}

// ---------- Barra superior, pestañas y menú del CAPITÁN ----------

fun AppCompatActivity.configurarBarraCapitan(tabActual: Int) {
    val toolbar = findViewById<MaterialToolbar>(R.id.toolbarCapitan)
    setSupportActionBar(toolbar)

    val correo = correoActual()
    if (correo.isNotEmpty()) toolbar.subtitle = correo

    val pestanas = listOf(
        R.id.tabCapEvento,
        R.id.tabCapAsistencias,
        R.id.tabCapAvisos,
        R.id.tabCapReportes
    )

    for (id in pestanas) {
        val tab = findViewById<TextView>(id)
        if (id == tabActual) marcarPestanaActiva(tab)

        tab.setOnClickListener {
            when (id) {
                R.id.tabCapEvento -> irAlEventoCapitan()
                R.id.tabCapAsistencias ->
                    abrirSeccionCapitan(AsistenciasActivity::class.java)
                R.id.tabCapAvisos ->
                    abrirSeccionCapitan(NotificacionesEventoActivity::class.java)
                R.id.tabCapReportes ->
                    abrirSeccionCapitan(ReportesCapitanActivity::class.java)
            }
        }
    }
}

// Mi evento (Vista 14) queda en la pila; las demás secciones del capitán
// se reemplazan entre sí.
fun AppCompatActivity.abrirSeccionCapitan(destino: Class<*>) {
    if (this.javaClass == destino) return
    val nuevo = Intent(this, destino)
    nuevo.putExtra(EXTRA_CORREO, correoActual())
    startActivity(nuevo)
    if (this !is EventoCapitanActivity) finish()
}

fun AppCompatActivity.irAlEventoCapitan() {
    if (this is EventoCapitanActivity) return
    finish()
}

// Regresa al inicio del mesero y cierra las pantallas del capitán
fun AppCompatActivity.volverAModoMesero() {
    val intent = Intent(this, InicioMeseroActivity::class.java)
    intent.flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
    intent.putExtra(EXTRA_CORREO, correoActual())
    startActivity(intent)
    finish()
}

fun AppCompatActivity.manejarMenuCapitan(item: MenuItem): Boolean {
    return when (item.itemId) {
        R.id.menu_cap_evento -> {
            irAlEventoCapitan()
            true
        }
        R.id.menu_cap_asistencias -> {
            abrirSeccionCapitan(AsistenciasActivity::class.java)
            true
        }
        R.id.menu_cap_avisos -> {
            abrirSeccionCapitan(NotificacionesEventoActivity::class.java)
            true
        }
        R.id.menu_cap_reportes -> {
            abrirSeccionCapitan(ReportesCapitanActivity::class.java)
            true
        }
        R.id.menu_cap_modo_mesero -> {
            volverAModoMesero()
            true
        }
        R.id.menu_cap_cerrar_sesion -> {
            confirmarCerrarSesion()
            true
        }
        else -> false
    }
}

// ---------- Márgenes para las barras del sistema ----------

// Evita que el contenido quede debajo de las barras del sistema
// (Android 15 en adelante dibuja la app de borde a borde)
fun View.ajustarBarrasDelSistema() {
    val izquierda = paddingLeft
    val arriba = paddingTop
    val derecha = paddingRight
    val abajo = paddingBottom

    ViewCompat.setOnApplyWindowInsetsListener(this) { vista, insets ->
        val barras = insets.getInsets(
            WindowInsetsCompat.Type.systemBars() or
                    WindowInsetsCompat.Type.displayCutout()
        )
        vista.setPadding(
            izquierda + barras.left,
            arriba + barras.top,
            derecha + barras.right,
            abajo + barras.bottom
        )
        insets
    }
    ViewCompat.requestApplyInsets(this)
}
