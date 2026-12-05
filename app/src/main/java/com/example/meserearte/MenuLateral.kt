package com.example.meserearte

import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.drawerlayout.widget.DrawerLayout
import com.google.android.material.appbar.MaterialToolbar

// Opción del menú lateral. «id» coincide con R.id.tab* de values/ids.xml.
class OpcionMenu(val id: Int, val texto: String, val alElegir: () -> Unit)

// Menú lateral (Navigation Drawer) compartido por todas las pantallas.
// Envuelve el contenido de la Activity en un DrawerLayout, así no hay que
// modificar los layouts de cada pantalla: la barra superior solo muestra ☰.
fun AppCompatActivity.instalarMenuLateral(
    toolbar: MaterialToolbar,
    panel: String,
    opciones: List<OpcionMenu>,
    actual: Int
) {
    val raiz = findViewById<ViewGroup>(android.R.id.content)
    val contenido = raiz.getChildAt(0) ?: return
    if (contenido is DrawerLayout) return

    // 1. DrawerLayout con el contenido original como vista principal
    val cajon = DrawerLayout(this)
    raiz.removeView(contenido)
    cajon.addView(
        contenido,
        DrawerLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
    )

    // 2. Panel lateral
    val menu = layoutInflater.inflate(R.layout.menu_lateral, cajon, false)
    val ancho = (300 * resources.displayMetrics.density).toInt()
    cajon.addView(
        menu,
        DrawerLayout.LayoutParams(ancho, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.START)
    )
    raiz.addView(cajon)
    menu.ajustarBarrasDelSistema()

    menu.findViewById<TextView>(R.id.tvMenuPanel).text = panel
    menu.findViewById<TextView>(R.id.tvMenuUsuario).text =
        Sesion.usuario?.let { "${it.nombreCompleto} · ${it.correo}" } ?: ""
    menu.findViewById<View>(R.id.btnCerrarMenu).setOnClickListener {
        cajon.closeDrawer(Gravity.START)
    }

    // 3. Opciones; la pantalla actual queda resaltada
    val lista = menu.findViewById<LinearLayout>(R.id.llMenuOpciones)
    for (opcion in opciones) {
        lista.addView(crearOpcion(opcion.texto, opcion.id == actual) {
            cajon.closeDrawer(Gravity.START)
            if (opcion.id != actual) opcion.alElegir()
        })
    }
    // Separación y cierre de sesión al final, como en la versión web
    lista.addView(View(this), LinearLayout.LayoutParams(1, dp(28)))
    lista.addView(crearOpcion("Cerrar sesión", false) {
        cajon.closeDrawer(Gravity.START)
        confirmarCerrarSesion()
    })

    // 4. El ícono ☰ abre el menú y «Atrás» lo cierra si está abierto
    toolbar.setNavigationIcon(R.drawable.ic_menu)
    toolbar.navigationContentDescription = "Abrir menú"
    toolbar.setNavigationOnClickListener { cajon.openDrawer(Gravity.START) }

    val cerrarConAtras = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() = cajon.closeDrawer(Gravity.START)
    }
    onBackPressedDispatcher.addCallback(this, cerrarConAtras)
    cajon.addDrawerListener(object : DrawerLayout.SimpleDrawerListener() {
        override fun onDrawerOpened(drawerView: View) { cerrarConAtras.isEnabled = true }
        override fun onDrawerClosed(drawerView: View) { cerrarConAtras.isEnabled = false }
    })
}

private fun AppCompatActivity.dp(valor: Int): Int =
    (valor * resources.displayMetrics.density).toInt()

private fun AppCompatActivity.crearOpcion(texto: String, activa: Boolean, alTocar: () -> Unit): TextView {
    val opcion = TextView(this)
    opcion.text = texto
    opcion.setTextColor(getColor(R.color.white))
    opcion.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
    opcion.setPadding(dp(21), dp(15), dp(21), dp(15))
    opcion.isClickable = true
    opcion.isFocusable = true
    if (activa) opcion.setBackgroundResource(R.drawable.bg_menu_opcion_activa)
    opcion.setOnClickListener { alTocar() }
    val params = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
    )
    params.bottomMargin = dp(4)
    opcion.layoutParams = params
    return opcion
}
