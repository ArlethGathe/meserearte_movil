package com.example.meserearte

import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

// Vista 12: bandeja con los avisos que envía el administrador
class NotificacionesMeseroActivity : AppCompatActivity() {

    private lateinit var adaptador: AvisoAdapter
    private lateinit var tvSinLeer: TextView
    private lateinit var tvVacio: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_notificaciones_mesero)
        findViewById<View>(R.id.notificacionesMeseroRoot).ajustarBarrasDelSistema()
        configurarBarraMesero(R.id.tabNotificaciones)

        tvSinLeer = findViewById(R.id.tvAvisosSinLeer)
        tvVacio = findViewById(R.id.tvAvisosVacio)

        // Al tocar un aviso se marca como leído y se abre el evento relacionado
        adaptador = AvisoAdapter { aviso ->
            Almacen.marcarLeido(this, aviso.id)
            val evento = DatosEventos.buscar(aviso.evento)
            abrirSeccionMesero(EventosAsignadosActivity::class.java) {
                putExtra(EXTRA_EVENTO, aviso.evento)
                if (evento != null) {
                    putExtra(EXTRA_FECHA, evento.fecha)
                    putExtra(EXTRA_LUGAR, evento.lugar)
                }
            }
            refrescar()
        }

        val lista = findViewById<RecyclerView>(R.id.rvAvisos)
        lista.layoutManager = LinearLayoutManager(this)
        lista.adapter = adaptador

        findViewById<Button>(R.id.btnMarcarLeidos).setOnClickListener {
            Almacen.marcarTodosLeidos(this)
            refrescar()
            mostrarSnackbar("Todas las notificaciones se marcaron como leídas")
        }
    }

    // Se actualiza al volver a la pantalla por si llegó un aviso nuevo
    override fun onResume() {
        super.onResume()
        refrescar()
    }

    private fun refrescar() {
        val avisos = Almacen.leerAvisos(this)
        adaptador.actualizar(avisos)

        val sinLeer = avisos.count { !it.leido }
        tvSinLeer.text = when (sinLeer) {
            0 -> "Estás al día"
            1 -> "1 aviso sin leer"
            else -> "$sinLeer avisos sin leer"
        }
        tvVacio.visibility = if (avisos.isEmpty()) View.VISIBLE else View.GONE
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_mesero, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean =
        manejarMenuMesero(item) || super.onOptionsItemSelected(item)
}
