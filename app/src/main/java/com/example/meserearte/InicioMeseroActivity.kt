package com.example.meserearte

import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.Button
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class InicioMeseroActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_inicio_mesero)
        findViewById<View>(R.id.inicioMeseroRoot).ajustarBarrasDelSistema()
        configurarBarraMesero(R.id.tabInicio)
        pedirPermisoNotificaciones()

        findViewById<Button>(R.id.btnInicioDisponibilidad).setOnClickListener {
            abrirSeccionMesero(DisponibilidadActivity::class.java)
        }
        findViewById<Button>(R.id.btnInicioEventos).setOnClickListener {
            abrirMisEventos()
        }
    }

    // Se actualiza cada vez que el mesero regresa de confirmar su disponibilidad
    override fun onResume() {
        super.onResume()
        requerirSesion(Reglas.ROL_MESERO) { usuario ->
            findViewById<TextView>(R.id.tvInicioSaludo).text =
                "Hola, ${usuario.nombre}. Este es tu resumen"
            Repositorio.misEventos { r ->
                r.onSuccess { mostrarResumen() }
                    .onFailure { mostrarSnackbar(it.mensaje()) }
            }
        }
    }

    private fun mostrarResumen() {
        // Guarda el próximo evento y actualiza el widget de pantalla de inicio
        sincronizarWidget()

        val asignados = DatosEventos.asignadosAlMesero().filter { !it.finalizado }
        val pendientes = asignados.count { it.disponibilidad == EstadoEvento.PENDIENTE }
        val respondidas = asignados.size - pendientes
        val proximo = DatosEventos.proximoDelMesero()

        findViewById<TextView>(R.id.tvIndAsignados).text = asignados.size.toString()
        findViewById<TextView>(R.id.tvIndPendientes).text = pendientes.toString()

        val tvProximo = findViewById<TextView>(R.id.tvInicioProximo)
        val tvFecha = findViewById<TextView>(R.id.tvInicioFecha)
        val tvLugar = findViewById<TextView>(R.id.tvInicioLugar)
        val tvEstado = findViewById<TextView>(R.id.tvInicioEstado)

        if (proximo == null) {
            findViewById<TextView>(R.id.tvIndDias).text = "—"
            tvProximo.text = "Sin eventos próximos"
            tvFecha.text = ""
            tvLugar.text = ""
            tvEstado.visibility = View.GONE
        } else {
            findViewById<TextView>(R.id.tvIndDias).text =
                Formato.diasHasta(proximo.inicio).coerceAtLeast(0).toString()
            tvProximo.text = proximo.nombre
            tvFecha.text = proximo.fecha
            tvLugar.text = proximo.lugar
            tvEstado.visibility = View.VISIBLE
            tvEstado.aplicarEstado(proximo.disponibilidad ?: EstadoEvento.PENDIENTE)
            if (proximo.capitanUid == Sesion.uid) tvProximo.text = "${proximo.nombre} · Capitán"
        }

        findViewById<ProgressBar>(R.id.progresoConfirmaciones).apply {
            max = asignados.size.coerceAtLeast(1)
            progress = respondidas
        }
        findViewById<TextView>(R.id.tvConfirmaciones).text =
            "$respondidas de ${asignados.size} confirmaciones registradas"
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_mesero, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean =
        manejarMenuMesero(item) || super.onOptionsItemSelected(item)
}
