package com.example.meserearte

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class AvisoAdapter(
    private val alTocar: (Aviso) -> Unit
) : RecyclerView.Adapter<AvisoAdapter.AvisoViewHolder>() {

    private val elementos = mutableListOf<Aviso>()

    fun actualizar(nuevos: List<Aviso>) {
        elementos.clear()
        elementos.addAll(nuevos)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): AvisoViewHolder {
        val vista = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_aviso, parent, false)
        return AvisoViewHolder(vista)
    }

    override fun getItemCount(): Int = elementos.size

    override fun onBindViewHolder(holder: AvisoViewHolder, position: Int) {
        val aviso = elementos[position]
        holder.titulo.text = aviso.titulo
        holder.mensaje.text = aviso.mensaje
        holder.meta.text = listOf(aviso.evento, aviso.remitente, Formato.fechaHora(aviso.fecha))
            .filter { it.isNotEmpty() }.joinToString(" · ")
        holder.tipo.text = aviso.tipo
        holder.punto.visibility = if (aviso.leido) View.INVISIBLE else View.VISIBLE
        holder.titulo.alpha = if (aviso.leido) 0.65f else 1f
        holder.itemView.setOnClickListener { alTocar(aviso) }
    }

    class AvisoViewHolder(vista: View) : RecyclerView.ViewHolder(vista) {
        val punto: View = vista.findViewById(R.id.vAvisoPunto)
        val titulo: TextView = vista.findViewById(R.id.tvAvisoTitulo)
        val tipo: TextView = vista.findViewById(R.id.tvAvisoTipo)
        val mensaje: TextView = vista.findViewById(R.id.tvAvisoMensaje)
        val meta: TextView = vista.findViewById(R.id.tvAvisoMeta)
    }
}
