package com.example.sicrcb

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.example.sicrcb.data.local.TokenManager
import com.example.sicrcb.data.remote.RetrofitClient
import com.example.sicrcb.loginActivity.LoginActivity2
import kotlinx.coroutines.launch

class MenuActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 1. Conecta el código con el XML activity_menu
        setContentView(R.layout.activity_menu)

        val btnAprendiz = findViewById<Button>(R.id.btnAprendiz)
        val btnAsistencia = findViewById<Button>(R.id.btnAsistencia)
        val btnHorarios = findViewById<Button>(R.id.btnHorarios)
        val btnProyectos = findViewById<Button>(R.id.btnProyectos)
        val btnReportes = findViewById<Button>(R.id.btnReportes)
        val btnCerrarSesion = findViewById<Button>(R.id.btnCerrarSesion)

        // 3. Agregamos la acción de clic a cada botón con Toast + Intent al módulo correspondiente
        btnAprendiz.setOnClickListener {
            Toast.makeText(this, "Abriendo módulo de Multas", Toast.LENGTH_SHORT).show()
            abrirModulo("multas")
        }

        btnAsistencia.setOnClickListener {
            Toast.makeText(this, "Abriendo módulo de Reservas", Toast.LENGTH_SHORT).show()
            abrirModulo("reservas")
        }

        btnHorarios.setOnClickListener {
            Toast.makeText(this, "Abriendo módulo de PQRS", Toast.LENGTH_SHORT).show()
            abrirModulo("pqrs")
        }

        btnProyectos.setOnClickListener {
            Toast.makeText(this, "Abriendo módulo de Noticias", Toast.LENGTH_SHORT).show()
            abrirModulo("noticias")
        }

        btnReportes.setOnClickListener {
            Toast.makeText(this, "Abriendo módulo de Mi Perfil y Reportes", Toast.LENGTH_SHORT).show()
            abrirModulo("perfil")
        }

        btnCerrarSesion?.setOnClickListener {
            lifecycleScope.launch {
                runCatching { RetrofitClient.create(applicationContext).logout() }
                TokenManager(applicationContext).clearToken()
                Toast.makeText(this@MenuActivity, "Sesión cerrada", Toast.LENGTH_SHORT).show()
                startActivity(Intent(this@MenuActivity, LoginActivity2::class.java))
                finish()
            }
        }
    }

    private fun abrirModulo(modulo: String) {
        val intent = Intent(this, MainActivity::class.java)
        intent.putExtra("modulo_inicial", modulo)
        startActivity(intent)
    }
}
