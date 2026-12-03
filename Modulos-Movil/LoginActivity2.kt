package com.example.sicrcb.loginActivity

import android.content.Intent
import android.os.Bundle
import android.text.InputType
import android.text.method.PasswordTransformationMethod
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.viewModels
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.sicrcb.MenuActivity
import com.example.sicrcb.R
import com.example.sicrcb.data.remote.RetrofitClient
import com.example.sicrcb.data.remote.models.RestablecerPasswordRequest
import com.example.sicrcb.data.remote.models.SolicitarRecuperacionRequest
import com.example.sicrcb.ui.screens.extraerMensajeError
import com.example.sicrcb.viewmodel.AuthUiState
import com.example.sicrcb.viewmodel.AuthViewModel
import com.example.sicrcb.viewmodel.AuthViewModelFactory
import kotlinx.coroutines.launch

class LoginActivity2 : AppCompatActivity() {

    private val viewModel: AuthViewModel by viewModels {
        AuthViewModelFactory(applicationContext)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_login2)

        val etUsuario = findViewById<EditText>(R.id.etUsuario)
        val etClave = findViewById<EditText>(R.id.etClave)
        val btnLogin = findViewById<Button>(R.id.btnIngresar)
        val tvOlvidasteClave = findViewById<TextView>(R.id.tvOlvidasteClave)

        btnLogin.setOnClickListener {
            val usuario = etUsuario.text.toString().trim()
            val clave = etClave.text.toString()

            if (usuario.isBlank() || clave.isBlank()) {
                Toast.makeText(this, "Completa todos los campos", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            viewModel.login(usuario, clave)
        }

        tvOlvidasteClave.setOnClickListener {
            mostrarDialogoRecuperacionPaso1()
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    when (state) {
                        is AuthUiState.Loading -> {
                            btnLogin.isEnabled = false
                            btnLogin.text = "Ingresando..."
                        }
                        is AuthUiState.Success -> {
                            Toast.makeText(
                                this@LoginActivity2,
                                "¡Bienvenido!",
                                Toast.LENGTH_SHORT
                            ).show()
                            val intent = Intent(this@LoginActivity2, MenuActivity::class.java)
                            startActivity(intent)
                            finish()
                        }
                        is AuthUiState.Error -> {
                            btnLogin.isEnabled = true
                            btnLogin.text = "Ingresar"
                            Toast.makeText(
                                this@LoginActivity2,
                                state.message,
                                Toast.LENGTH_LONG
                            ).show()
                        }
                        is AuthUiState.Idle -> {
                            btnLogin.isEnabled = true
                            btnLogin.text = "Ingresar"
                        }
                    }
                }
            }
        }
    }

    /**
     * Paso 1: POST /api/auth/solicitar-recuperacion { email }.
     * El backend genera un JWT (proposito "recuperacion", 30 min) y envía el enlace
     * /restablecer-password?token=<JWT> al correo (y lo imprime en su consola).
     */
    private fun mostrarDialogoRecuperacionPaso1() {
        val apiService = RetrofitClient.create(applicationContext)
        val etEmail = EditText(this).apply {
            hint = "Correo electrónico registrado"
            inputType = InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
            setSingleLine()
        }
        val dialogo = AlertDialog.Builder(this)
            .setTitle("Recuperar contraseña")
            .setMessage("Paso 1 de 2: ingresa tu correo y te enviaremos un enlace con un token de recuperación (válido 30 minutos).")
            .setView(etEmail)
            .setPositiveButton("Enviar correo de recuperación", null)
            .setNegativeButton("Cancelar", null)
            .create()
        dialogo.show()
        dialogo.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val email = etEmail.text.toString().trim()
            if (email.isBlank()) {
                Toast.makeText(this, "Ingresa tu correo electrónico", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            dialogo.dismiss()
            lifecycleScope.launch {
                try {
                    val res = apiService.solicitarRecuperacion(SolicitarRecuperacionRequest(email))
                    Toast.makeText(
                        this@LoginActivity2,
                        "${res.textoMensaje} Revisa tu correo (o la consola del servidor) y completa el paso 2.",
                        Toast.LENGTH_LONG
                    ).show()
                    mostrarDialogoRecuperacionPaso2()
                } catch (e: Exception) {
                    Toast.makeText(
                        this@LoginActivity2,
                        extraerMensajeError(e),
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    /**
     * Paso 2: POST /api/auth/restablecer-password { token, nuevaPassword }.
     * Acepta el token suelto o el enlace completo (extrae el JWT con substringAfter("token=")).
     */
    private fun mostrarDialogoRecuperacionPaso2() {
        val apiService = RetrofitClient.create(applicationContext)
        val contenedor = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 24, 48, 0)
        }
        val etToken = EditText(this).apply {
            hint = "Pega el token o el enlace completo del correo"
            inputType = InputType.TYPE_CLASS_TEXT
            setSingleLine()
        }
        val etNueva = EditText(this).apply {
            hint = "Nueva contraseña (mínimo 6 caracteres)"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            transformationMethod = PasswordTransformationMethod.getInstance()
            setSingleLine()
        }
        val etConfirmar = EditText(this).apply {
            hint = "Confirmar nueva contraseña"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            transformationMethod = PasswordTransformationMethod.getInstance()
            setSingleLine()
        }
        contenedor.addView(etToken)
        contenedor.addView(etNueva)
        contenedor.addView(etConfirmar)

        AlertDialog.Builder(this)
            .setTitle("Restablecer contraseña")
            .setMessage("Paso 2 de 2: pega el token recibido por correo y define tu nueva contraseña.")
            .setView(contenedor)
            .setPositiveButton("Restablecer contraseña") { _, _ ->
                val tokenCrudo = etToken.text.toString().trim()
                val token = tokenCrudo.substringAfter("token=").substringBefore("&").trim()
                val nueva = etNueva.text.toString()
                val confirmar = etConfirmar.text.toString()

                if (token.isBlank()) {
                    Toast.makeText(this, "Pega el token recibido por correo", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                if (nueva.length < 6) {
                    Toast.makeText(this, "La contraseña debe tener mínimo 6 caracteres", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                if (nueva != confirmar) {
                    Toast.makeText(this, "Las contraseñas no coinciden", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                lifecycleScope.launch {
                    try {
                        val res = apiService.restablecerPassword(
                            RestablecerPasswordRequest(token = token, nuevaPassword = nueva)
                        )
                        Toast.makeText(
                            this@LoginActivity2,
                            "${res.textoMensaje} Ya puedes iniciar sesión con tu nueva contraseña.",
                            Toast.LENGTH_LONG
                        ).show()
                    } catch (e: Exception) {
                        Toast.makeText(
                            this@LoginActivity2,
                            extraerMensajeError(e),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }
}