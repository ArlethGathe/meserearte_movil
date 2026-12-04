package com.example.meserearte

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews

// Datos que la aplicación deja guardados para que los lea el widget
data class ProximoEvento(val id: String, val nombre: String, val inicio: Long, val lugar: String)

// SharedPreferences del widget: la app escribe y el widget solo lee
object ProximoEventoPrefs {
    private const val PREFERENCIAS = "widget_proximo_evento"

    fun guardar(context: Context, evento: Evento?) {
        val editor = context.getSharedPreferences(PREFERENCIAS, Context.MODE_PRIVATE).edit()
        if (evento == null) {
            editor.clear()
        } else {
            editor.putString("id", evento.id)
                .putString("nombre", evento.nombre)
                .putLong("inicio", evento.inicio)
                .putString("lugar", evento.lugar)
        }
        editor.apply()
        ProximoEventoWidget.actualizarTodos(context)
    }

    fun leer(context: Context): ProximoEvento? {
        val pref = context.getSharedPreferences(PREFERENCIAS, Context.MODE_PRIVATE)
        val nombre = pref.getString("nombre", null) ?: return null
        return ProximoEvento(
            pref.getString("id", "") ?: "",
            nombre,
            pref.getLong("inicio", 0L),
            pref.getString("lugar", "") ?: ""
        )
    }
}

// Calcula el próximo evento del mesero (con los datos ya leídos de Firestore),
// lo guarda y actualiza el widget al instante
fun Context.sincronizarWidget() {
    if (Sesion.usuario?.esAdmin == true) return
    ProximoEventoPrefs.guardar(this, DatosEventos.proximoDelMesero())
}

class ProximoEventoWidget : AppWidgetProvider() {

    // Se llama al agregar el widget y cada 30 minutos (updatePeriodMillis)
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        actualizar(context, manager, ids)
    }

    companion object {

        fun actualizarTodos(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(
                ComponentName(context, ProximoEventoWidget::class.java)
            )
            actualizar(context, manager, ids)
        }

        private fun actualizar(context: Context, manager: AppWidgetManager, ids: IntArray) {
            val proximo = ProximoEventoPrefs.leer(context)

            for (id in ids) {
                val vistas = RemoteViews(context.packageName, R.layout.widget_proximo_evento)

                if (proximo == null) {
                    vistas.setTextViewText(R.id.widgetNombre, "Sin eventos próximos")
                    vistas.setTextViewText(R.id.widgetFecha, "Abre MesereArte para actualizar")
                    vistas.setTextViewText(R.id.widgetLugar, "")
                    vistas.setViewVisibility(R.id.widgetDias, View.GONE)
                } else {
                    // Los días restantes se calculan cada vez que se dibuja
                    vistas.setTextViewText(R.id.widgetNombre, proximo.nombre)
                    vistas.setTextViewText(
                        R.id.widgetFecha,
                        "${Formato.fechaNumerica(proximo.inicio)} · ${Formato.hora(proximo.inicio)}"
                    )
                    vistas.setTextViewText(R.id.widgetLugar, proximo.lugar)
                    vistas.setTextViewText(
                        R.id.widgetDias,
                        Formato.textoDias(Formato.diasHasta(proximo.inicio))
                    )
                    vistas.setViewVisibility(R.id.widgetDias, View.VISIBLE)
                }

                // Al tocar el widget se abre Eventos asignados (PendingIntent)
                val abrir = Intent(context, EventosAsignadosActivity::class.java).apply {
                    if (proximo != null) putExtra(EXTRA_EVENTO_ID, proximo.id)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                }
                val pendiente = PendingIntent.getActivity(
                    context, id, abrir,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                vistas.setOnClickPendingIntent(R.id.widgetRoot, pendiente)

                manager.updateAppWidget(id, vistas)
            }
        }
    }
}
