package com.example.meserearte

import android.app.Activity
import android.content.Intent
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

// ---------- Barra superior y menú lateral del ADMINISTRADOR ----------

private fun AppCompatActivity.correoActual(): String =
    Sesion.usuario?.correo ?: intent.getStringExtra(EXTRA_CORREO) ?: ""

// tabActual: opción resaltada en el menú (R.id.tab* de values/ids.xml)
fun AppCompatActivity.configurarBarraAdmin(tabActual: Int) {
    val toolbar = findViewById<MaterialToolbar>(R.id.toolbarAdmin)
    setSupportActionBar(toolbar)
    val correo = correoActual()
    if (correo.isNotEmpty()) toolbar.subtitle = correo

    instalarMenuLateral(toolbar, "Panel del administrador", listOf(
        OpcionMenu(R.id.tabInicio, "Inicio") { volverAlPanel() },
        OpcionMenu(R.id.tabSalas, "Salas") { abrirSeccionAdmin(SalasActivity::class.java) },
        OpcionMenu(R.id.tabUsuarios, "Usuarios") { abrirSeccionAdmin(UsuariosActivity::class.java) },
        OpcionMenu(R.id.tabEventos, "Eventos") { abrirSeccionAdmin(EventosActivity::class.java) },
        OpcionMenu(R.id.tabAsignaciones, "Asignaciones") { abrirSeccionAdmin(AsignacionesActivity::class.java) },
        OpcionMenu(R.id.tabReportes, "Reportes") { abrirSeccionAdmin(ReportesActivity::class.java) },
        OpcionMenu(R.id.tabNotificacionesAdmin, "Notificaciones") {
            abrirSeccionAdmin(NotificacionesAdminActivity::class.java)
        }
    ), tabActual)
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
    if (this is PanelAdminActivity) return
    // Si la pantalla se abrió desde una notificación no hay panel debajo
    if (isTaskRoot) {
        val intent = Intent(this, PanelAdminActivity::class.java)
        intent.putExtra(EXTRA_CORREO, correoActual())
        startActivity(intent)
    }
    finish()
}

// ---------- Barra superior y menú lateral del MESERO ----------

fun AppCompatActivity.configurarBarraMesero(tabActual: Int) {
    val toolbar = findViewById<MaterialToolbar>(R.id.toolbarMesero)
    setSupportActionBar(toolbar)
    val correo = correoActual()
    if (correo.isNotEmpty()) toolbar.subtitle = correo

    instalarMenuLateral(toolbar, "Panel del mesero", listOf(
        OpcionMenu(R.id.tabInicio, "Inicio") { irAInicioMesero() },
        OpcionMenu(R.id.tabMisEventos, "Mis eventos") { abrirMisEventos() },
        OpcionMenu(R.id.tabDisponibilidad, "Disponibilidad") {
            abrirSeccionMesero(DisponibilidadActivity::class.java)
        },
        OpcionMenu(R.id.tabNotificaciones, "Notificaciones") {
            abrirSeccionMesero(NotificacionesMeseroActivity::class.java)
        },
        OpcionMenu(R.id.tabCapitan, "Funciones de capitán") {
            abrirSeccionMesero(EventoCapitanActivity::class.java)
        },
        OpcionMenu(R.id.tabPerfil, "Mi perfil") { abrirSeccionMesero(PerfilActivity::class.java) }
    ), tabActual)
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

// ---------- Barra superior y menú lateral del CAPITÁN ----------

fun AppCompatActivity.configurarBarraCapitan(tabActual: Int) {
    val toolbar = findViewById<MaterialToolbar>(R.id.toolbarCapitan)
    setSupportActionBar(toolbar)
    val correo = correoActual()
    if (correo.isNotEmpty()) toolbar.subtitle = correo

    instalarMenuLateral(toolbar, "Panel del capitán", listOf(
        OpcionMenu(R.id.tabCapEvento, "Mi evento") { irAlEventoCapitan() },
        OpcionMenu(R.id.tabCapAsistencias, "Asistencias") {
            abrirSeccionCapitan(AsistenciasActivity::class.java)
        },
        OpcionMenu(R.id.tabCapAvisos, "Avisos al equipo") {
            abrirSeccionCapitan(NotificacionesEventoActivity::class.java)
        },
        OpcionMenu(R.id.tabCapReportes, "Reportes") {
            abrirSeccionCapitan(ReportesCapitanActivity::class.java)
        },
        OpcionMenu(0, "Volver al panel del mesero") { volverAModoMesero() }
    ), tabActual)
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
