package com.example.sicrcb.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.example.sicrcb.data.local.TokenManager
import com.example.sicrcb.data.remote.ApiService
import com.example.sicrcb.data.remote.RetrofitClient
import com.example.sicrcb.data.remote.models.LoginRequest
import com.example.sicrcb.data.remote.models.SolicitarRecuperacionRequest
import com.example.sicrcb.data.remote.models.UserData
import com.example.sicrcb.data.remote.models.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import retrofit2.HttpException
import java.io.File
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.text.NumberFormat
import java.util.Locale
import java.util.concurrent.TimeUnit

// =========================================================================
// PALETA INSTITUCIONAL SICRCB CASA BLANCA P.H.
// =========================================================================
val TerracottaPrimary = Color(0xFF8C3200)
val TerracottaDark = Color(0xFF6E2600)
val TerracottaAccent = Color(0xFFF47820)
val CreamBackground = Color(0xFFFCF9F6)
val SoftSandSurface = Color(0xFFF5EBE1)
val SuccessGreen = Color(0xFF2E7D32)
val WarningAmber = Color(0xFFEF6C00)
val DangerRed = Color(0xFFC62828)

// =========================================================================
// UTILIDADES COMPARTIDAS (FORMATO MONEDA Y PARSEO DE ERRORES HTTP)
// =========================================================================

fun formatCurrencyCOP(amount: Double): String {
    return try {
        val formatter = NumberFormat.getCurrencyInstance(Locale.forLanguageTag("es-CO"))
        formatter.maximumFractionDigits = 0
        formatter.format(amount)
    } catch (e: Exception) {
        "$ ${amount.toLong()}"
    }
}

fun extraerMensajeError(e: Throwable): String {
    if (e is HttpException) {
        try {
            val errorBody = e.response()?.errorBody()?.string()
            if (!errorBody.isNullOrBlank()) {
                val json = JSONObject(errorBody)
                if (json.has("error")) return json.getString("error")
                if (json.has("message")) return json.getString("message")
                if (json.has("mensaje")) return json.getString("mensaje")
                if (json.has("errors")) {
                    val arr = json.getJSONArray("errors")
                    if (arr.length() > 0) {
                        val first = arr.getJSONObject(0)
                        if (first.has("msg")) return first.getString("msg")
                    }
                }
            }
        } catch (_: Exception) {
        }
        return "Error del servidor (Código ${e.code()})"
    }
    return e.localizedMessage ?: "Error de conexión con el servidor (verifica que el API Gateway esté activo en el puerto 5000)"
}

// =========================================================================
// COMPONENTES VISUALES REUTILIZABLES
// =========================================================================

@Composable
fun EstadoChip(estado: String?) {
    val seguro = estado?.takeIf { it.isNotBlank() } ?: "Pendiente"
    val normalized = seguro.trim().lowercase()
    val (bgColor, textColor) = when (normalized) {
        "pagada", "pagado", "resuelta", "confirmado", "activo", "activa", "aprobado" ->
            Color(0xFFE8F5E9) to SuccessGreen
        "en proceso", "reservado", "pendiente" ->
            Color(0xFFFFF3E0) to WarningAmber
        "anulada", "cancelado", "rechazado", "rechazada", "inactivo", "inactiva" ->
            Color(0xFFFFEBEE) to DangerRed
        else ->
            SoftSandSurface to TerracottaPrimary
    }

    Surface(
        color = bgColor,
        shape = RoundedCornerShape(50),
        modifier = Modifier.padding(vertical = 2.dp)
    ) {
        Text(
            text = seguro.replaceFirstChar { it.uppercase() },
            color = textColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun EncabezadoModulo(
    titulo: String,
    subtitulo: String,
    onRefresh: () -> Unit,
    actionButton: (@Composable () -> Unit)? = null
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp),
        colors = CardDefaults.cardColors(containerColor = SoftSandSurface),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            // FILA 1: Título y subtítulo con ancho garantizado + botón refrescar compacto
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                ) {
                    Text(
                        text = titulo,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = TerracottaPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = subtitulo,
                        fontSize = 12.sp,
                        color = Color(0xFF594234),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onRefresh,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Actualizar",
                        tint = TerracottaPrimary
                    )
                }
            }

            // FILA 2: Barra de botones de acción con scroll horizontal seguro (nunca aplasta el título ni los botones)
            if (actionButton != null) {
                Spacer(modifier = Modifier.height(8.dp))
                HorizontalDivider(
                    color = TerracottaPrimary.copy(alpha = 0.12f),
                    thickness = 1.dp
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    actionButton()
                }
            }
        }
    }
}

@Composable
fun MensajeFeedbackBanner(
    mensaje: String?,
    esError: Boolean,
    onDismiss: () -> Unit
) {
    if (!mensaje.isNullOrBlank()) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (esError) Color(0xFFFFEBEE) else Color(0xFFE8F5E9)
            ),
            shape = RoundedCornerShape(12.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (esError) Icons.Default.ErrorOutline else Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = if (esError) DangerRed else SuccessGreen
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = mensaje,
                    color = if (esError) DangerRed else SuccessGreen,
                    fontSize = 13.sp,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Cerrar",
                        tint = if (esError) DangerRed else SuccessGreen
                    )
                }
            }
        }
    }
}

@Composable
fun TarjetaResumenMetricas(
    metricas: List<Pair<String, String>>,
    modifier: Modifier = Modifier
) {
    if (metricas.isEmpty()) return
    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        shape = RoundedCornerShape(14.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            metricas.forEach { (etiqueta, valor) ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(etiqueta, fontSize = 11.sp, color = Color.Gray)
                    Text(
                        text = valor,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 15.sp,
                        color = TerracottaPrimary
                    )
                }
            }
        }
    }
}

@Composable
fun DialogoConfirmacion(
    titulo: String,
    mensaje: String,
    textoConfirmar: String = "Eliminar",
    onConfirmar: () -> Unit,
    onDescartar: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDescartar,
        title = { Text(titulo, fontWeight = FontWeight.Bold, color = TerracottaPrimary) },
        text = { Text(mensaje, fontSize = 14.sp, color = Color(0xFF2C1203)) },
        confirmButton = {
            Button(
                onClick = onConfirmar,
                colors = ButtonDefaults.buttonColors(containerColor = DangerRed),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text(textoConfirmar, color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDescartar) {
                Text("Cancelar", color = TerracottaPrimary)
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoginScreen(
    apiService: ApiService,
    tokenManager: TokenManager,
    onLoginSuccess: (UserData) -> Unit
) {
    val scope = rememberCoroutineScope()
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var mostrarPassword by remember { mutableStateOf(false) }
    var cargando by remember { mutableStateOf(false) }
    var mensajeError by remember { mutableStateOf<String?>(null) }
    var mensajeExito by remember { mutableStateOf<String?>(null) }
    var mostrarDialogoRecuperacion by remember { mutableStateOf(false) }
    var pasoRecuperacion by remember { mutableStateOf(1) }
    var emailRecuperacion by remember { mutableStateOf("") }
    var tokenRecuperacion by remember { mutableStateOf("") }
    var nuevaClaveRecuperacion by remember { mutableStateOf("") }
    var confirmarClaveRecuperacion by remember { mutableStateOf("") }
    var cargandoRecuperacion by remember { mutableStateOf(false) }
    var errorDialogoRecuperacion by remember { mutableStateOf<String?>(null) }
    var mostrarDialogoServidor by remember { mutableStateOf(false) }
    var urlServidor by remember { mutableStateOf(tokenManager.getCurrentServerUrl()) }

    fun guardarUrlServidor(rawUrl: String) {
        scope.launch {
            try {
                val normalizada = tokenManager.saveServerUrl(rawUrl)
                urlServidor = normalizada
                mostrarDialogoServidor = false
                mensajeError = null
                mensajeExito = "URL del servidor actualizada: $normalizada"
            } catch (e: Exception) {
                mensajeExito = null
                mensajeError = extraerMensajeError(e)
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CreamBackground)
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(88.dp)
                    .clip(CircleShape)
                    .background(TerracottaPrimary),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Apartment,
                    contentDescription = "Logo SICRCB",
                    tint = Color.White,
                    modifier = Modifier.size(46.dp)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "SICRCB CASA BLANCA",
                fontSize = 26.sp,
                fontWeight = FontWeight.ExtraBold,
                color = TerracottaPrimary
            )

            Text(
                text = "Conjunto Residencial Casa Blanca P.H.",
                fontSize = 14.sp,
                color = Color(0xFF594234),
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(24.dp))

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "Iniciar Sesión",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = TerracottaDark
                    )

                    MensajeFeedbackBanner(
                        mensaje = mensajeError ?: mensajeExito,
                        esError = mensajeError != null,
                        onDismiss = {
                            mensajeError = null
                            mensajeExito = null
                        }
                    )

                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        label = { Text("Usuario o correo electrónico") },
                        leadingIcon = {
                            Icon(Icons.Default.Email, contentDescription = null, tint = TerracottaPrimary)
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Contraseña") },
                        leadingIcon = {
                            Icon(Icons.Default.Lock, contentDescription = null, tint = TerracottaPrimary)
                        },
                        trailingIcon = {
                            IconButton(onClick = { mostrarPassword = !mostrarPassword }) {
                                Icon(
                                    imageVector = if (mostrarPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = "Mostrar u ocultar contraseña"
                                )
                            }
                        },
                        visualTransformation = if (mostrarPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Button(
                        onClick = {
                            if (email.isBlank() || password.isBlank()) {
                                mensajeError = "Por favor ingresa tu correo y contraseña."
                                return@Button
                            }
                            cargando = true
                            mensajeError = null
                            mensajeExito = null
                            scope.launch {
                                try {
                                    val respuesta = apiService.login(
                                        LoginRequest(
                                            email = email.trim(),
                                            contraseña = password.trim()
                                        )
                                    )
                                    val usuario = respuesta.user
                                    if (usuario != null) {
                                        respuesta.token?.let { tokenManager.saveToken(it) }
                                        tokenManager.saveUserSession(
                                            userId = usuario.idSeguro,
                                            nombreCompleto = usuario.nombreCompleto,
                                            email = usuario.emailSeguro,
                                            rol = usuario.rolSeguro
                                        )
                                        onLoginSuccess(usuario)
                                    } else {
                                        mensajeError = respuesta.error ?: "Credenciales inválidas"
                                    }
                                } catch (e: Exception) {
                                    mensajeError = extraerMensajeError(e)
                                } finally {
                                    cargando = false
                                }
                            }
                        },
                        enabled = !cargando,
                        colors = ButtonDefaults.buttonColors(containerColor = TerracottaPrimary),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                    ) {
                        if (cargando) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text("Ingresando...", fontWeight = FontWeight.Bold)
                        } else {
                            Icon(Icons.AutoMirrored.Filled.Login, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Ingresar", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    TextButton(
                        onClick = {
                            emailRecuperacion = email
                            pasoRecuperacion = 1
                            tokenRecuperacion = ""
                            nuevaClaveRecuperacion = ""
                            confirmarClaveRecuperacion = ""
                            errorDialogoRecuperacion = null
                            mostrarDialogoRecuperacion = true
                        },
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    ) {
                        Text(
                            text = "¿Olvidaste tu contraseña?",
                            color = TerracottaPrimary,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    TextButton(
                        onClick = {
                            urlServidor = tokenManager.getCurrentServerUrl()
                            mostrarDialogoServidor = true
                        },
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    ) {
                        Text(
                            text = "Configurar URL del Servidor (Ngrok / Local)",
                            color = TerracottaPrimary,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }
    }

    if (mostrarDialogoServidor) {
        AlertDialog(
            onDismissRequest = { mostrarDialogoServidor = false },
            title = { Text("URL del servidor", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Ingresa la URL pública del túnel o la dirección del API local.")
                    OutlinedTextField(
                        value = urlServidor,
                        onValueChange = { urlServidor = it },
                        label = { Text("URL base") },
                        placeholder = { Text(RetrofitClient.BASE_URL) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { guardarUrlServidor(urlServidor) },
                    colors = ButtonDefaults.buttonColors(containerColor = TerracottaPrimary)
                ) {
                    Text("Guardar")
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { guardarUrlServidor(RetrofitClient.BASE_URL) }) {
                        Text("Usar emulador")
                    }
                    TextButton(onClick = { mostrarDialogoServidor = false }) {
                        Text("Cancelar")
                    }
                }
            }
        )
    }

    if (mostrarDialogoRecuperacion) {
        AlertDialog(
            onDismissRequest = { mostrarDialogoRecuperacion = false },
            title = {
                Text(
                    text = if (pasoRecuperacion == 1) {
                        "Recuperar Contraseña (Paso 1 de 2)"
                    } else {
                        "Restablecer Contraseña (Paso 2 de 2)"
                    },
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (pasoRecuperacion == 1) {
                        Text("Ingresa tu correo registrado. Te enviaremos un enlace con un token válido por 30 minutos (también se imprime en la consola del servidor).")
                        OutlinedTextField(
                            value = emailRecuperacion,
                            onValueChange = { emailRecuperacion = it },
                            label = { Text("Correo electrónico") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        Text("Pega el token recibido (o el enlace completo del correo) y define tu nueva contraseña:")
                        OutlinedTextField(
                            value = tokenRecuperacion,
                            onValueChange = { tokenRecuperacion = it },
                            label = { Text("Token o enlace completo") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = nuevaClaveRecuperacion,
                            onValueChange = { nuevaClaveRecuperacion = it },
                            label = { Text("Nueva contraseña (mín. 6 caracteres)") },
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = confirmarClaveRecuperacion,
                            onValueChange = { confirmarClaveRecuperacion = it },
                            label = { Text("Confirmar contraseña") },
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (!errorDialogoRecuperacion.isNullOrBlank()) {
                        Text(
                            text = errorDialogoRecuperacion!!,
                            color = DangerRed,
                            fontSize = 12.sp
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            errorDialogoRecuperacion = null
                            if (pasoRecuperacion == 1) {
                                if (emailRecuperacion.isBlank()) {
                                    errorDialogoRecuperacion = "Ingresa tu correo electrónico."
                                    return@launch
                                }
                                cargandoRecuperacion = true
                                try {
                                    val res = apiService.solicitarRecuperacion(
                                        SolicitarRecuperacionRequest(emailRecuperacion.trim())
                                    )
                                    mensajeExito = "${res.textoMensaje} Completa el paso 2 con el token recibido."
                                    mensajeError = null
                                    pasoRecuperacion = 2
                                } catch (e: Exception) {
                                    errorDialogoRecuperacion = extraerMensajeError(e)
                                } finally {
                                    cargandoRecuperacion = false
                                }
                            } else {
                                val tokenCrudo = tokenRecuperacion.trim()
                                val token = tokenCrudo.substringAfter("token=").substringBefore("&").trim()
                                if (token.isBlank()) {
                                    errorDialogoRecuperacion = "Pega el token recibido por correo."
                                    return@launch
                                }
                                if (nuevaClaveRecuperacion.length < 6) {
                                    errorDialogoRecuperacion = "La nueva contraseña debe tener mínimo 6 caracteres."
                                    return@launch
                                }
                                if (nuevaClaveRecuperacion != confirmarClaveRecuperacion) {
                                    errorDialogoRecuperacion = "Las contraseñas no coinciden."
                                    return@launch
                                }
                                cargandoRecuperacion = true
                                try {
                                    val res = apiService.restablecerPassword(
                                        RestablecerPasswordRequest(
                                            token = token,
                                            nuevaPassword = nuevaClaveRecuperacion
                                        )
                                    )
                                    mensajeExito = "${res.textoMensaje} Ya puedes iniciar sesión con tu nueva contraseña."
                                    mensajeError = null
                                    mostrarDialogoRecuperacion = false
                                } catch (e: Exception) {
                                    errorDialogoRecuperacion = extraerMensajeError(e)
                                } finally {
                                    cargandoRecuperacion = false
                                }
                            }
                        }
                    },
                    enabled = !cargandoRecuperacion,
                    colors = ButtonDefaults.buttonColors(containerColor = TerracottaPrimary)
                ) {
                    Text(if (pasoRecuperacion == 1) "Enviar correo de recuperación" else "Restablecer contraseña")
                }
            },
            dismissButton = {
                TextButton(onClick = { mostrarDialogoRecuperacion = false }) {
                    Text("Cancelar")
                }
            }
        )
    }
}

fun esErrorDeRed(e: Throwable): Boolean {
    return e is IOException ||
        e is SocketTimeoutException ||
        e is UnknownHostException ||
        (e is HttpException && e.code() >= 500)
}

/** Misma regla del backend (express-validator): solo letras y espacios */
val REGEX_SOLO_LETRAS = Regex("^[a-zA-ZáéíóúÁÉÍÓÚñÑüÜ\\s]+$")

/** numeroDocumento solo admite dígitos (^\d+$ en el backend) */
val REGEX_SOLO_NUMEROS = Regex("^\\d+$")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UsuariosAdminScreen(apiService: ApiService) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val tokenManager = remember { TokenManager(context) }
    var usuarios by remember { mutableStateOf<List<UsuarioAdminDto>>(emptyList()) }
    var cargando by remember { mutableStateOf(true) }
    var mensaje by remember { mutableStateOf<String?>(null) }
    var esError by remember { mutableStateOf(false) }
    var busqueda by remember { mutableStateOf("") }
    var filtroEstado by remember { mutableStateOf("Todos") }

    var mostrarDialogoRegistro by remember { mutableStateOf(false) }
    var usuarioEditando by remember { mutableStateOf<UsuarioAdminDto?>(null) }
    var mostrarDialogoApartamento by remember { mutableStateOf(false) }
    var credencialesNuevas by remember { mutableStateOf<CredencialesProvisionalesDto?>(null) }
    var advertenciaEstado by remember { mutableStateOf<String?>(null) }

    var descargandoCenso by remember { mutableStateOf(false) }
    var mostrarDialogoEditarApto by remember { mutableStateOf(false) }
    var apartamentosEdicion by remember { mutableStateOf<List<ApartamentoDto>>(emptyList()) }
    var aptoEditando by remember { mutableStateOf<ApartamentoDto?>(null) }
    var menuAptoEditando by remember { mutableStateOf(false) }
    var editAptoNumero by remember { mutableStateOf("") }
    var editAptoEstado by remember { mutableStateOf("Activo") }
    var editAptoInterior by remember { mutableStateOf("") }
    var editAptoError by remember { mutableStateOf<String?>(null) }
    var guardandoApto by remember { mutableStateOf(false) }

    // Campos del formulario registrar / editar residente
    var formPrimerNombre by remember { mutableStateOf("") }
    var formSegundoNombre by remember { mutableStateOf("") }
    var formPrimerApellido by remember { mutableStateOf("") }
    var formSegundoApellido by remember { mutableStateOf("") }
    var formDocumento by remember { mutableStateOf("") }
    var formEmail by remember { mutableStateOf("") }
    var formRol by remember { mutableStateOf("Propietario") }
    var menuRolExpandido by remember { mutableStateOf(false) }
    var tiposDocumento by remember { mutableStateOf<List<TipoDocumentoDto>>(emptyList()) }
    var apartamentosCatalogo by remember { mutableStateOf<List<ApartamentoCatalogoDto>>(emptyList()) }
    var tipoDocSeleccionado by remember { mutableStateOf<TipoDocumentoDto?>(null) }
    var menuTipoDocExpandido by remember { mutableStateOf(false) }
    var aptosSeleccionados by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var cargandoCatalogos by remember { mutableStateOf(false) }
    var formError by remember { mutableStateOf<String?>(null) }
    var guardando by remember { mutableStateOf(false) }

    fun cargarUsuarios(search: String) {
        cargando = true
        scope.launch {
            try {
                val res = apiService.listarUsuariosAdmin(search.trim().ifBlank { null })
                usuarios = res.usuarios ?: emptyList()
            } catch (e: Exception) {
                esError = true
                mensaje = extraerMensajeError(e)
            } finally {
                cargando = false
            }
        }
    }

    // Búsqueda en tiempo real con debounce (GET /api/admin/usuarios?search=...)
    LaunchedEffect(busqueda) {
        delay(400)
        cargarUsuarios(busqueda)
    }

    fun abrirFormulario(usuario: UsuarioAdminDto?) {
        usuarioEditando = usuario
        formPrimerNombre = usuario?.primerNombre ?: ""
        formSegundoNombre = usuario?.segundoNombre ?: ""
        formPrimerApellido = usuario?.primerApellido ?: ""
        formSegundoApellido = usuario?.segundoApellido ?: ""
        formDocumento = usuario?.numeroDocumento ?: ""
        formEmail = usuario?.emailSeguro ?: ""
        formRol = usuario?.rolSeguro ?: "Propietario"
        aptosSeleccionados = usuario?.apartamentosSeguros?.map { it.idSeguro }?.toSet() ?: emptySet()
        formError = null
        tiposDocumento = emptyList()
        apartamentosCatalogo = emptyList()
        tipoDocSeleccionado = null
        mostrarDialogoRegistro = true
        cargandoCatalogos = true
        scope.launch {
            try {
                // GET /api/admin/usuarios/catalogos?idUsuario=... (al editar excluye los suyos ocupados)
                val cat = apiService.obtenerCatalogosAdmin(usuario?.idSeguro)
                tiposDocumento = cat.tiposDocumentoSeguros
                apartamentosCatalogo = cat.apartamentosSeguros +
                    (usuario?.apartamentosSeguros.orEmpty().map {
                        ApartamentoCatalogoDto(id = it.idSeguro, numeroApto = it.numero, interior = it.interior, bloque = it.bloque)
                    }.filter { ap -> cat.apartamentosSeguros.none { c -> c.idSeguro == ap.idSeguro } })
                tipoDocSeleccionado = tiposDocumento.firstOrNull()
            } catch (e: Exception) {
                formError = extraerMensajeError(e)
            } finally {
                cargandoCatalogos = false
            }
        }
    }

    fun guardarUsuario() {
        formError = null
        val pn = formPrimerNombre.trim()
        val sn = formSegundoNombre.trim()
        val pa = formPrimerApellido.trim()
        val sa = formSegundoApellido.trim()
        val doc = formDocumento.trim()
        val correo = formEmail.trim()
        if (pn.isBlank() || pa.isBlank()) {
            formError = "El primer nombre y el primer apellido son obligatorios."
            return
        }
        if (!REGEX_SOLO_LETRAS.matches(pn) || (sn.isNotBlank() && !REGEX_SOLO_LETRAS.matches(sn)) ||
            !REGEX_SOLO_LETRAS.matches(pa) || (sa.isNotBlank() && !REGEX_SOLO_LETRAS.matches(sa))
        ) {
            formError = "Nombres y apellidos solo admiten letras y espacios (sin números ni símbolos)."
            return
        }
        if (!REGEX_SOLO_NUMEROS.matches(doc)) {
            formError = "El número de documento solo admite dígitos numéricos."
            return
        }
        if (!correo.contains("@")) {
            formError = "Ingresa un correo electrónico válido."
            return
        }
        val tipoDoc = tipoDocSeleccionado
        if (tipoDoc == null) {
            formError = "Selecciona el tipo de documento."
            return
        }
        if (aptosSeleccionados.isEmpty()) {
            formError = "Asigna al menos un apartamento."
            return
        }
        val editando = usuarioEditando
        guardando = true
        scope.launch {
            try {
                if (editando != null) {
                    val res = apiService.actualizarUsuarioAdmin(
                        editando.idSeguro,
                        ActualizarUsuarioAdminRequest(
                            primerNombre = pn, segundoNombre = sn.ifBlank { null },
                            primerApellido = pa, segundoApellido = sa.ifBlank { null },
                            idTipoDocumento = tipoDoc.idSeguro, numeroDocumento = doc,
                            email = correo, idApartamentos = aptosSeleccionados.toList(), rol = formRol
                        )
                    )
                    esError = false
                    mensaje = res.textoMensaje
                    mostrarDialogoRegistro = false
                } else {
                    val res = apiService.crearUsuarioAdmin(
                        CrearUsuarioAdminRequest(
                            primerNombre = pn, segundoNombre = sn.ifBlank { null },
                            primerApellido = pa, segundoApellido = sa.ifBlank { null },
                            idTipoDocumento = tipoDoc.idSeguro, numeroDocumento = doc,
                            email = correo, idApartamentos = aptosSeleccionados.toList(), rol = formRol
                        )
                    )
                    esError = false
                    mensaje = res.textoMensaje
                    mostrarDialogoRegistro = false
                    // El backend devuelve credenciales.provisionales: mostrar diálogo destacado
                    res.credenciales?.let { credencialesNuevas = it }
                }
                cargarUsuarios(busqueda)
            } catch (e: Exception) {
                formError = extraerMensajeError(e)
            } finally {
                guardando = false
            }
        }
    }

    fun cambiarEstadoUsuario(usuario: UsuarioAdminDto) {
        val nuevoEstado = if (usuario.estadoSeguro.equals("Activo", ignoreCase = true)) "Inactivo" else "Activo"
        scope.launch {
            try {
                val res = apiService.cambiarEstadoUsuario(
                    usuario.idSeguro,
                    CambiarEstadoUsuarioRequest(nuevoEstado)
                )
                esError = false
                mensaje = res.textoMensaje
                if (!res.advertenciaSegura.isNullOrBlank()) {
                    advertenciaEstado = buildString {
                        append(res.advertenciaSegura)
                        if (res.ocupadosTexto.isNotEmpty()) {
                            append("\n\nApartamentos no restaurados: ${res.ocupadosTexto.joinToString(", ")}")
                        }
                    }
                }
                cargarUsuarios(busqueda)
            } catch (e: Exception) {
                esError = true
                mensaje = extraerMensajeError(e)
            }
        }
    }

    fun descargarCensoInmuebles() {
        scope.launch {
            descargandoCenso = true
            val error = descargarYAbrirPdf(
                context,
                tokenManager,
                "reportes/admin/censo-apartamentos-pdf",
                "censo_inmuebles.pdf"
            )
            descargandoCenso = false
            if (error != null) {
                esError = true
                mensaje = error
            } else {
                esError = false
                mensaje = "Censo de inmuebles descargado y abierto (censo_inmuebles.pdf)."
            }
        }
    }

    fun abrirEdicionApartamento() {
        aptoEditando = null
        editAptoNumero = ""
        editAptoEstado = "Activo"
        editAptoInterior = ""
        editAptoError = null
        apartamentosEdicion = emptyList()
        mostrarDialogoEditarApto = true
        scope.launch {
            try {
                apartamentosEdicion = apiService.listarApartamentos()
            } catch (e: Exception) {
                editAptoError = extraerMensajeError(e)
            }
        }
    }

    fun seleccionarAptoEdicion(apto: ApartamentoDto) {
        aptoEditando = apto
        editAptoNumero = (apto.numero ?: 0).toString()
        editAptoEstado = apto.estado?.takeIf { !it.isNullOrBlank() } ?: "Activo"
        editAptoInterior = apto.interior?.takeIf { !it.isNullOrBlank() } ?: ""
        menuAptoEditando = false
    }

    fun guardarEdicionApartamento() {
        val apto = aptoEditando
        if (apto == null) {
            editAptoError = "Selecciona primero el apartamento a editar."
            return
        }
        val numero = editAptoNumero.trim()
        if (numero.isBlank()) {
            editAptoError = "Ingresa el número del apartamento."
            return
        }
        val idInterior = editAptoInterior.trim().toIntOrNull()
        if (idInterior == null) {
            editAptoError = "El ID del interior debe ser un número (usa el catálogo al registrar)."
            return
        }
        guardandoApto = true
        scope.launch {
            try {
                val res = apiService.actualizarApartamento(
                    apto.idSeguro,
                    ActualizarApartamentoRequest(
                        numero = numero,
                        estado = editAptoEstado,
                        idInterior = idInterior
                    )
                )
                esError = false
                mensaje = res.textoMensaje
                guardandoApto = false
                mostrarDialogoEditarApto = false
                cargarUsuarios(busqueda)
            } catch (e: Exception) {
                editAptoError = extraerMensajeError(e)
                guardandoApto = false
            }
        }
    }

    val listaFiltrada = remember(usuarios, filtroEstado) {
        usuarios.filter {
            filtroEstado == "Todos" || it.estadoSeguro.equals(filtroEstado, ignoreCase = true)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Column(modifier = Modifier.fillMaxWidth()) {
        EncabezadoModulo(
            titulo = "Registros del Administrador",
            subtitulo = "Residentes, apartamentos asignados y altas",
            onRefresh = { cargarUsuarios(busqueda) },
            actionButton = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FilledTonalButton(
                        onClick = { mostrarDialogoApartamento = true },
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = SoftSandSurface,
                            contentColor = TerracottaPrimary
                        )
                    ) {
                        Icon(Icons.Default.AddHome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Apto", fontSize = 13.sp)
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    FilledTonalButton(
                        onClick = { abrirEdicionApartamento() },
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = SoftSandSurface,
                            contentColor = TerracottaPrimary
                        )
                    ) {
                        Icon(Icons.Default.EditCalendar, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Editar apto", fontSize = 13.sp)
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    FilledTonalButton(
                        onClick = { descargarCensoInmuebles() },
                        enabled = !descargandoCenso,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = SoftSandSurface,
                            contentColor = TerracottaPrimary
                        )
                    ) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Censo PDF", fontSize = 13.sp)
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    FilledTonalButton(
                        onClick = { abrirFormulario(null) },
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = TerracottaPrimary,
                            contentColor = Color.White
                        )
                    ) {
                        Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Residente", fontSize = 13.sp)
                    }
                }
            }
        )

        TarjetaResumenMetricas(
            metricas = remember(usuarios) {
                listOf(
                    "Residentes" to usuarios.size.toString(),
                    "Activos" to usuarios.count { it.estadoSeguro.equals("Activo", ignoreCase = true) }.toString(),
                    "Inactivos" to usuarios.count { it.estadoSeguro.equals("Inactivo", ignoreCase = true) }.toString()
                )
            }
        )

        OutlinedTextField(
            value = busqueda,
            onValueChange = { busqueda = it },
            label = { Text("Buscar por nombre, correo o documento") },
            leadingIcon = {
                Icon(Icons.Default.Search, contentDescription = null, tint = TerracottaPrimary)
            },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp)
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf("Todos", "Activo", "Inactivo").forEach { estadoFiltro ->
                FilterChip(
                    selected = filtroEstado.equals(estadoFiltro, ignoreCase = true),
                    onClick = { filtroEstado = estadoFiltro },
                    label = { Text(estadoFiltro, fontSize = 12.sp, maxLines = 1, softWrap = false) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = TerracottaPrimary,
                        selectedLabelColor = Color.White
                    )
                )
            }
        }

        MensajeFeedbackBanner(
            mensaje = mensaje,
            esError = esError,
            onDismiss = { mensaje = null }
        )

            }
        }

        if (cargando) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = TerracottaPrimary)
                }
            }
        } else if (listaFiltrada.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Default.PeopleOutline,
                            contentDescription = null,
                            tint = TerracottaPrimary,
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("No hay residentes registrados", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text("Usa el botón Residente para dar de alta el primer usuario.", fontSize = 13.sp, color = Color.Gray)
                    }
                }
            }
        } else {
            itemsIndexed(
                items = listaFiltrada,
                key = { index, usuario -> "usuario_admin_${usuario.idSeguro}_$index" }
            ) { _, usuario ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = usuario.nombreCompletoTexto,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp,
                                    color = Color(0xFF2C1203),
                                    modifier = Modifier.weight(1f)
                                )
                                EstadoChip(estado = usuario.estadoSeguro)
                            }

                            Text(
                                text = usuario.emailSeguro,
                                fontSize = 13.sp,
                                color = Color.Gray
                            )
                            Text(
                                text = "Rol: ${usuario.rolSeguro} • ${usuario.documentoTexto}",
                                fontSize = 12.sp,
                                color = Color.Gray
                            )

                            if (usuario.apartamentosSeguros.isNotEmpty()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    usuario.apartamentosSeguros.take(3).forEach { apto ->
                                        Surface(
                                            color = SoftSandSurface,
                                            shape = RoundedCornerShape(50)
                                        ) {
                                            Text(
                                                text = apto.etiqueta,
                                                fontSize = 11.sp,
                                                color = TerracottaPrimary,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                    if (usuario.apartamentosSeguros.size > 3) {
                                        Surface(
                                            color = SoftSandSurface,
                                            shape = RoundedCornerShape(50)
                                        ) {
                                            Text(
                                                text = "+${usuario.apartamentosSeguros.size - 3} más",
                                                fontSize = 11.sp,
                                                color = TerracottaPrimary,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                }
                            } else {
                                Text(
                                    text = "Sin apartamento asignado",
                                    fontSize = 12.sp,
                                    color = DangerRed
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(onClick = { abrirFormulario(usuario) }) {
                                    Icon(
                                        Icons.Default.Edit,
                                        contentDescription = null,
                                        tint = TerracottaPrimary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Editar", color = TerracottaPrimary, fontSize = 13.sp)
                                }
                                TextButton(onClick = { cambiarEstadoUsuario(usuario) }) {
                                    val activo = usuario.estadoSeguro.equals("Activo", ignoreCase = true)
                                    Icon(
                                        imageVector = if (activo) Icons.Default.PersonOff else Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        tint = if (activo) DangerRed else SuccessGreen,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = if (activo) "Desactivar" else "Activar",
                                        color = if (activo) DangerRed else SuccessGreen,
                                        fontSize = 13.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
    }

        // ---- Diálogo registrar / editar residente ----
        if (mostrarDialogoRegistro) {
            AlertDialog(
                onDismissRequest = { if (!guardando) mostrarDialogoRegistro = false },
                title = {
                    Text(
                        text = if (usuarioEditando != null) "Editar Residente" else "Registrar Residente",
                        fontWeight = FontWeight.Bold,
                        color = TerracottaPrimary
                    )
                },
                text = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (cargandoCatalogos) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = TerracottaPrimary,
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Cargando catálogos...", fontSize = 12.sp, color = Color.Gray)
                            }
                        }

                        OutlinedTextField(
                            value = formPrimerNombre,
                            onValueChange = { formPrimerNombre = it },
                            label = { Text("Primer nombre *") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = formSegundoNombre,
                            onValueChange = { formSegundoNombre = it },
                            label = { Text("Segundo nombre") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = formPrimerApellido,
                            onValueChange = { formPrimerApellido = it },
                            label = { Text("Primer apellido *") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = formSegundoApellido,
                            onValueChange = { formSegundoApellido = it },
                            label = { Text("Segundo apellido") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = formDocumento,
                            onValueChange = { formDocumento = it },
                            label = { Text("Número de documento *") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = formEmail,
                            onValueChange = { formEmail = it },
                            label = { Text("Correo electrónico *") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        ExposedDropdownMenuBox(
                            expanded = menuRolExpandido,
                            onExpandedChange = { menuRolExpandido = !menuRolExpandido }
                        ) {
                            OutlinedTextField(
                                value = formRol,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Rol") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = menuRolExpandido) },
                                modifier = Modifier
                                    .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                    .fillMaxWidth()
                            )
                            ExposedDropdownMenu(
                                expanded = menuRolExpandido,
                                onDismissRequest = { menuRolExpandido = false }
                            ) {
                                listOf("Propietario", "Residente", "Administrador").forEach { rolOpcion ->
                                    DropdownMenuItem(
                                        text = { Text(rolOpcion) },
                                        onClick = {
                                            formRol = rolOpcion
                                            menuRolExpandido = false
                                        }
                                    )
                                }
                            }
                        }

                        ExposedDropdownMenuBox(
                            expanded = menuTipoDocExpandido,
                            onExpandedChange = { menuTipoDocExpandido = !menuTipoDocExpandido }
                        ) {
                            OutlinedTextField(
                                value = tipoDocSeleccionado?.etiqueta ?: "Selecciona tipo de documento",
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Tipo de documento *") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = menuTipoDocExpandido) },
                                modifier = Modifier
                                    .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                    .fillMaxWidth()
                            )
                            ExposedDropdownMenu(
                                expanded = menuTipoDocExpandido,
                                onDismissRequest = { menuTipoDocExpandido = false }
                            ) {
                                tiposDocumento.forEach { tipoDoc ->
                                    DropdownMenuItem(
                                        text = { Text(tipoDoc.etiqueta) },
                                        onClick = {
                                            tipoDocSeleccionado = tipoDoc
                                            menuTipoDocExpandido = false
                                        }
                                    )
                                }
                            }
                        }

                        Text(
                            text = "Apartamentos asignados *",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TerracottaPrimary
                        )
                        apartamentosCatalogo.forEach { apto ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Checkbox(
                                    checked = aptosSeleccionados.contains(apto.idSeguro),
                                    onCheckedChange = { checked ->
                                        aptosSeleccionados = if (checked) {
                                            aptosSeleccionados + apto.idSeguro
                                        } else {
                                            aptosSeleccionados - apto.idSeguro
                                        }
                                    }
                                )
                                Text(apto.etiqueta, fontSize = 13.sp)
                            }
                        }
                        if (apartamentosCatalogo.isEmpty() && !cargandoCatalogos) {
                            Text("No hay apartamentos disponibles.", fontSize = 12.sp, color = DangerRed)
                        }

                        if (!formError.isNullOrBlank()) {
                            Text(formError!!, color = DangerRed, fontSize = 12.sp)
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = { guardarUsuario() },
                        enabled = !guardando,
                        colors = ButtonDefaults.buttonColors(containerColor = TerracottaPrimary)
                    ) {
                        Text(if (usuarioEditando != null) "Guardar Cambios" else "Registrar")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { if (!guardando) mostrarDialogoRegistro = false }) {
                        Text("Cancelar")
                    }
                }
            )
        }

        // ---- Diálogo registrar nuevo apartamento (POST /api/apartamentos) ----
        if (mostrarDialogoApartamento) {
            var numeroApto by remember { mutableStateOf("") }
            var estadoApto by remember { mutableStateOf("Activo") }
            var idInteriorTexto by remember { mutableStateOf("1") }
            var errorApto by remember { mutableStateOf<String?>(null) }

            AlertDialog(
                onDismissRequest = { mostrarDialogoApartamento = false },
                title = {
                    Text(
                        "Registrar Nuevo Apartamento",
                        fontWeight = FontWeight.Bold,
                        color = TerracottaPrimary
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = numeroApto,
                            onValueChange = { numeroApto = it },
                            label = { Text("Número del apartamento") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("Activo", "Inactivo").forEach { est ->
                                FilterChip(
                                    selected = estadoApto == est,
                                    onClick = { estadoApto = est },
                                    label = { Text(est, fontSize = 12.sp) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = TerracottaPrimary,
                                        selectedLabelColor = Color.White
                                    )
                                )
                            }
                        }
                        OutlinedTextField(
                            value = idInteriorTexto,
                            onValueChange = { idInteriorTexto = it },
                            label = { Text("ID del interior (bloque)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (!errorApto.isNullOrBlank()) {
                            Text(errorApto!!, color = DangerRed, fontSize = 12.sp)
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val idInterior = idInteriorTexto.trim().toIntOrNull()
                            if (numeroApto.isBlank()) {
                                errorApto = "Ingresa el número del apartamento."
                                return@Button
                            }
                            if (idInterior == null) {
                                errorApto = "El ID del interior debe ser un número."
                                return@Button
                            }
                            scope.launch {
                                try {
                                    val res = apiService.crearApartamento(
                                        CrearApartamentoRequest(
                                            numero = numeroApto.trim(),
                                            estado = estadoApto,
                                            idInterior = idInterior
                                        )
                                    )
                                    esError = false
                                    mensaje = res.textoMensaje
                                    mostrarDialogoApartamento = false
                                } catch (e: Exception) {
                                    errorApto = extraerMensajeError(e)
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = TerracottaPrimary)
                    ) {
                        Text("Registrar")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { mostrarDialogoApartamento = false }) {
                        Text("Cancelar")
                    }
                }
            )
        }

        // ---- Diálogo destacado con las credenciales provisionales del nuevo residente ----
        credencialesNuevas?.let { cred ->
            AlertDialog(
                onDismissRequest = { credencialesNuevas = null },
                title = {
                    Text(
                        "Residente registrado",
                        fontWeight = FontWeight.Bold,
                        color = TerracottaPrimary
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            "Entrega estas credenciales provisionales al nuevo residente:",
                            fontSize = 13.sp
                        )
                        Text(
                            text = "Correo: ${cred.emailSeguro}",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp
                        )
                        Text(
                            text = "Contraseña provisional: ${cred.claveSegura}",
                            fontWeight = FontWeight.Bold,
                            color = DangerRed,
                            fontSize = 14.sp
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(
                                ClipData.newPlainText(
                                    "Credenciales SICRCB",
                                    "Correo: ${cred.emailSeguro}\nContraseña: ${cred.claveSegura}"
                                )
                            )
                            credencialesNuevas = null
                            esError = false
                            mensaje = "Credenciales copiadas al portapapeles."
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = TerracottaPrimary)
                    ) {
                        Text("Copiar al portapapeles")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { credencialesNuevas = null }) {
                        Text("Cerrar")
                    }
                }
            )
        }

        // ---- Advertencia del backend al activar/inactivar (apartamentos ocupados por otro activo) ----
        advertenciaEstado?.let { adv ->
            AlertDialog(
                onDismissRequest = { advertenciaEstado = null },
                title = {
                    Text("Advertencia del servidor", fontWeight = FontWeight.Bold, color = WarningAmber)
                },
                text = { Text(adv, fontSize = 14.sp) },
                confirmButton = {
                    TextButton(onClick = { advertenciaEstado = null }) {
                        Text("Entendido", color = TerracottaPrimary)
                    }
                }
            )
        }

        // ---- Diálogo editar apartamento existente (PUT /api/apartamentos/{id}) ----
        if (mostrarDialogoEditarApto) {
            AlertDialog(
                onDismissRequest = { if (!guardandoApto) mostrarDialogoEditarApto = false },
                title = {
                    Text(
                        "Editar Apartamento",
                        fontWeight = FontWeight.Bold,
                        color = TerracottaPrimary
                    )
                },
                text = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ExposedDropdownMenuBox(
                            expanded = menuAptoEditando,
                            onExpandedChange = { menuAptoEditando = !menuAptoEditando }
                        ) {
                            OutlinedTextField(
                                value = aptoEditando?.etiquetaCompleta ?: "Selecciona el apartamento",
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Apartamento a editar") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = menuAptoEditando) },
                                modifier = Modifier
                                    .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                    .fillMaxWidth()
                            )
                            ExposedDropdownMenu(
                                expanded = menuAptoEditando,
                                onDismissRequest = { menuAptoEditando = false }
                            ) {
                                apartamentosEdicion.forEach { apto ->
                                    DropdownMenuItem(
                                        text = { Text(apto.etiquetaCompleta) },
                                        onClick = { seleccionarAptoEdicion(apto) }
                                    )
                                }
                            }
                        }
                        if (apartamentosEdicion.isEmpty()) {
                            Text("Cargando apartamentos...", fontSize = 12.sp, color = Color.Gray)
                        }
                        OutlinedTextField(
                            value = editAptoNumero,
                            onValueChange = { editAptoNumero = it },
                            label = { Text("Número del apartamento") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("Activo", "Inactivo").forEach { est ->
                                FilterChip(
                                    selected = editAptoEstado == est,
                                    onClick = { editAptoEstado = est },
                                    label = { Text(est, fontSize = 12.sp) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = TerracottaPrimary,
                                        selectedLabelColor = Color.White
                                    )
                                )
                            }
                        }
                        OutlinedTextField(
                            value = editAptoInterior,
                            onValueChange = { editAptoInterior = it },
                            label = { Text("ID del interior (bloque)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (!editAptoError.isNullOrBlank()) {
                            Text(editAptoError!!, color = DangerRed, fontSize = 12.sp)
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = { guardarEdicionApartamento() },
                        enabled = !guardandoApto,
                        colors = ButtonDefaults.buttonColors(containerColor = TerracottaPrimary)
                    ) {
                        Text("Guardar Cambios")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { if (!guardandoApto) mostrarDialogoEditarApto = false }) {
                        Text("Cancelar")
                    }
                }
            )
        }
}

/**
 * Descarga un reporte PDF del API Gateway enviando la cookie de sesión
 * (`Cookie: sicrcb_token=<token>`), lo guarda en el cacheDir de la app y lo
 * abre con la app de PDF instalada.
 *
 * @param endpointRelativo ruta relativa al base `/api/`, p. ej.
 *   `"reportes/admin/multas-pdf"` (también acepta `"/api/reportes/..."`).
 * @param nombreArchivo nombre del archivo destino (se fuerza extensión .pdf).
 * @return `null` si el PDF se descargó y abrió correctamente; si no, el mensaje de error.
 */
suspend fun descargarYAbrirPdf(
    context: Context,
    tokenManager: TokenManager,
    endpointRelativo: String,
    nombreArchivo: String
): String? {
    return try {
        val token = tokenManager.getCurrentToken()
        if (token.isNullOrBlank()) return "No hay sesión activa. Vuelve a iniciar sesión."

        var path = endpointRelativo.trim().trimStart('/')
        if (path.lowercase().startsWith("api/")) path = path.substring(4)
        val url = RetrofitClient.normalizarBaseUrl(tokenManager.getCurrentServerUrl()) + path

        val client = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(90, TimeUnit.SECONDS)
            .build()
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/pdf, application/json")
            .header("Cookie", "sicrcb_token=$token")
            .header("Authorization", "Bearer $token")
            .header("ngrok-skip-browser-warning", "true")
            .header("Bypass-Tunnel-Reminder", "true")
            .get()
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                val cuerpo = runCatching { response.body?.string() }.getOrNull()
                val msgJson = runCatching {
                    val json = JSONObject(cuerpo ?: "")
                    when {
                        json.has("error") -> json.getString("error")
                        json.has("message") -> json.getString("message")
                        json.has("mensaje") -> json.getString("mensaje")
                        else -> null
                    }
                }.getOrNull()
                return "No se pudo descargar el reporte (HTTP ${response.code})${msgJson?.let { ": $it" } ?: ""}"
            }
            val bytes = response.body?.bytes()
            if (bytes == null || bytes.isEmpty()) return "El servidor devolvió un archivo vacío."
            val contentType = response.header("Content-Type") ?: ""
            if (contentType.contains("json", ignoreCase = true) || bytes.size < 4 ||
                String(bytes, 0, 4) != "%PDF"
            ) {
                val msgJson = runCatching {
                    val json = JSONObject(String(bytes))
                    when {
                        json.has("error") -> json.getString("error")
                        json.has("message") -> json.getString("message")
                        else -> null
                    }
                }.getOrNull()
                return msgJson ?: "El servidor no devolvió un PDF válido (HTTP ${response.code})."
            }

            val nombre = if (nombreArchivo.endsWith(".pdf", ignoreCase = true)) {
                nombreArchivo
            } else {
                "$nombreArchivo.pdf"
            }
            val archivo = File(context.cacheDir, nombre)
            archivo.writeBytes(bytes)

            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                archivo
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/pdf")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            return try {
                context.startActivity(intent)
                null
            } catch (_: Exception) {
                "El PDF se descargó en el dispositivo, pero no hay ninguna app instalada para abrir PDF."
            }
        }
    } catch (e: Exception) {
        if (esErrorDeRed(e)) "Sin conexión con el servidor para descargar el reporte."
        else e.localizedMessage ?: "Error inesperado al descargar el PDF."
    }
}

/** Botón reutilizable para descargar uno de los reportes oficiales en PDF */
@Composable
fun BotonReportePdf(
    titulo: String,
    descripcion: String,
    habilitado: Boolean = true,
    contenedorTerracota: Boolean = false,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        enabled = habilitado,
        colors = ButtonDefaults.buttonColors(
            containerColor = if (contenedorTerracota) TerracottaPrimary else SoftSandSurface,
            contentColor = if (contenedorTerracota) Color.White else TerracottaPrimary
        ),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(20.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(titulo, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text(descripcion, fontSize = 11.sp, color = if (contenedorTerracota) Color(0xFFFFD0A0) else Color(0xFF594234))
        }
        Icon(Icons.Default.Download, contentDescription = "Descargar PDF", modifier = Modifier.size(18.dp))
    }
}

@Composable
fun TarjetaPorteria() {
    val context = LocalContext.current
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        shape = RoundedCornerShape(14.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Security,
                    contentDescription = null,
                    tint = TerracottaPrimary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Contacto Rápido y Emergencias Portería 24/7",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = TerracottaPrimary
                )
            }
            Text("Teléfonos: (601) 000 0001  •  +57 320 8524187", fontSize = 13.sp, color = Color(0xFF2C1203))
            Text("Correo: administracion@conjunto.com", fontSize = 13.sp, color = Color(0xFF2C1203))
            Text("Dirección: Calle 52 Sur #79B-15", fontSize = 13.sp, color = Color(0xFF2C1203))
            Text(
                "Horario: Lunes a Sábado: 8:00 a.m. – 12:00 m. y 2:00 p.m. – 4:00 p.m.",
                fontSize = 12.sp,
                color = Color.Gray
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:6010000001")))
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Default.Phone, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("(601) 000 0001", fontSize = 12.sp)
                }
                FilledTonalButton(
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:+573208524187")))
                        }
                    },
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = SoftSandSurface,
                        contentColor = TerracottaPrimary
                    ),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Default.Smartphone, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("+57 320 8524187", fontSize = 12.sp)
                }
                IconButton(
                    onClick = {
                        runCatching {
                            val intentMail = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:administracion@conjunto.com"))
                            context.startActivity(Intent.createChooser(intentMail, "Enviar correo a portería"))
                        }
                    }
                ) {
                    Icon(
                        imageVector = Icons.Default.Email,
                        contentDescription = "Escribir correo a portería",
                        tint = TerracottaPrimary
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PerfilYReportesScreen(
    apiService: ApiService,
    tokenManager: TokenManager,
    esAdmin: Boolean,
    onIrAUsuarios: () -> Unit = {}
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    var cargando by remember { mutableStateOf(true) }
    var mensaje by remember { mutableStateOf<String?>(null) }
    var esError by remember { mutableStateOf(false) }
    var datosAdmin by remember { mutableStateOf<DashboardAdminResponse?>(null) }
    var datosResidente by remember { mutableStateOf<DashboardResidenteResponse?>(null) }
    var descargandoPdf by remember { mutableStateOf(false) }

    fun cargarDashboard() {
        cargando = true
        scope.launch {
            try {
                if (esAdmin) {
                    datosAdmin = apiService.obtenerEstadisticasAdmin()
                    datosResidente = null
                } else {
                    datosResidente = apiService.obtenerDashboardResidente()
                    datosAdmin = null
                }
            } catch (e: Exception) {
                esError = true
                mensaje = extraerMensajeError(e)
            } finally {
                cargando = false
            }
        }
    }

    LaunchedEffect(esAdmin) {
        cargarDashboard()
    }

    fun descargarReporte(endpointRelativo: String, nombreArchivo: String) {
        scope.launch {
            descargandoPdf = true
            val error = descargarYAbrirPdf(context, tokenManager, endpointRelativo, nombreArchivo)
            descargandoPdf = false
            if (error != null) {
                esError = true
                mensaje = error
            } else {
                esError = false
                mensaje = "Reporte descargado y abierto: $nombreArchivo"
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        EncabezadoModulo(
            titulo = "Mi Perfil y Reportes",
            subtitulo = if (esAdmin) {
                "Panel administrativo en tiempo real + reportes oficiales PDF"
            } else {
                "Dashboard del residente + certificados oficiales PDF"
            },
            onRefresh = { cargarDashboard() }
        )

        MensajeFeedbackBanner(
            mensaje = mensaje,
            esError = esError,
            onDismiss = { mensaje = null }
        )


        if (cargando) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 40.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = TerracottaPrimary)
            }
        } else if (esAdmin) {
            val datos = datosAdmin
            if (datos != null) {
                val m = datos.metricasSeguras
                TarjetaResumenMetricas(
                    metricas = listOf(
                        "Alquileres activos" to m.alquileresActivosSeguro.toString(),
                        "Multas pendientes" to m.multasPendientesSeguro.toString(),
                        "PQRS pendientes" to m.pqrsPendientesSeguro.toString(),
                        "Propietarios" to m.totalPropietariosSeguro.toString()
                    )
                )

                // Estado del servidor (apiOk / dbOk / dbLatencyMs)
                val sis = datos.sistemaSeguro
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.CloudDone,
                                contentDescription = null,
                                tint = if (sis.apiOkSeguro) SuccessGreen else DangerRed,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                if (sis.apiOkSeguro) "API Conectada (200 OK)" else "API Desconectada",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (sis.apiOkSeguro) SuccessGreen else DangerRed
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.Storage,
                                contentDescription = null,
                                tint = if (sis.dbOkSeguro) SuccessGreen else DangerRed,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                if (sis.dbOkSeguro) "BD Operativa (${sis.latenciaSegura}ms)" else "BD Caída",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (sis.dbOkSeguro) SuccessGreen else DangerRed
                            )
                        }
                    }
                }

                // Actividad reciente del sistema
                Text(
                    text = "Actividad reciente",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = TerracottaPrimary,
                    modifier = Modifier.padding(bottom = 6.dp)
                )
                if (datos.actividadSegura.isEmpty()) {
                    Text(
                        "Sin actividad reciente registrada en el sistema.",
                        fontSize = 13.sp,
                        color = Color.Gray,
                        modifier = Modifier.padding(bottom = 12.dp)
                    )
                } else {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 200.dp)
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            itemsIndexed(
                                items = datos.actividadSegura,
                                key = { index, act -> "actividad_${act.idSeguro}_$index" }
                            ) { _, act ->
                                Column {
                                    Text(
                                        text = act.tituloSeguro,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color(0xFF2C1203)
                                    )
                                    if (act.detalleSeguro.isNotBlank()) {
                                        Text(act.detalleSeguro, fontSize = 12.sp, color = Color.Gray)
                                    }
                                    Text(act.fechaSegura, fontSize = 11.sp, color = TerracottaAccent)
                                }
                            }
                        }
                    }
                }

                Text(
                    text = "Reportes oficiales (PDF)",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = TerracottaPrimary,
                    modifier = Modifier.padding(bottom = 6.dp)
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    BotonReportePdf(
                        titulo = "Informe Ejecutivo Mensual (PDF)",
                        descripcion = "Resumen consolidado de 2 páginas — /reportes/admin/resumen-ejecutivo-pdf",
                        habilitado = !descargandoPdf,
                        contenedorTerracota = true
                    ) { descargarReporte("reportes/admin/resumen-ejecutivo-pdf", "informe_ejecutivo_mensual.pdf") }
                    BotonReportePdf(
                        titulo = "Reporte de Cartera, Multas y Recaudo (PDF)",
                        descripcion = "/reportes/admin/multas-pdf",
                        habilitado = !descargandoPdf
                    ) { descargarReporte("reportes/admin/multas-pdf", "reporte_cartera_multas.pdf") }
                    BotonReportePdf(
                        titulo = "Reporte Administrativo de Alquileres (PDF)",
                        descripcion = "/reportes/admin/alquileres-pdf",
                        habilitado = !descargandoPdf
                    ) { descargarReporte("reportes/admin/alquileres-pdf", "reporte_alquileres.pdf") }
                    BotonReportePdf(
                        titulo = "Informe Administrativo de PQRS (PDF)",
                        descripcion = "/reportes/admin/pqrs-pdf",
                        habilitado = !descargandoPdf
                    ) { descargarReporte("reportes/admin/pqrs-pdf", "informe_pqrs.pdf") }
                    BotonReportePdf(
                        titulo = "Directorio y Censo de Inmuebles (PDF)",
                        descripcion = "/reportes/admin/censo-apartamentos-pdf",
                        habilitado = !descargandoPdf
                    ) { descargarReporte("reportes/admin/censo-apartamentos-pdf", "censo_inmuebles.pdf") }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = onIrAUsuarios,
                    colors = ButtonDefaults.buttonColors(containerColor = TerracottaDark),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.People, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Gestión y Registro de Residentes / Apartamentos")
                }
            }
        } else {
            val datos = datosResidente
            if (datos != null) {
                val prop = datos.propietarioSeguro
                val m = datos.metricasSeguras

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp),
                    colors = CardDefaults.cardColors(containerColor = SoftSandSurface),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = prop.nombreSeguro,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 17.sp,
                            color = TerracottaPrimary
                        )
                        Text(
                            text = prop.apartamentoSeguro,
                            fontSize = 13.sp,
                            color = Color(0xFF4A3728)
                        )
                        if (prop.alDiaSeguro) {
                            Surface(
                                color = Color(0xFFE8F5E9),
                                shape = RoundedCornerShape(50),
                                modifier = Modifier.padding(top = 4.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Icon(
                                        Icons.Default.VerifiedUser,
                                        contentDescription = null,
                                        tint = SuccessGreen,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        "Al día con las obligaciones de convivencia",
                                        color = SuccessGreen,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }

                TarjetaResumenMetricas(
                    metricas = listOf(
                        "Multas pendientes" to m.multasPendientesSeguro.toString(),
                        "Reservas activas" to m.reservasActivasSeguro.toString(),
                        "PQRS activas" to m.pqrsActivasSeguro.toString(),
                        "Noticias" to m.noticiasActivasSeguro.toString()
                    )
                )

                Button(
                    onClick = { descargarReporte("reportes/residente/paz-y-salvo-pdf", "paz_y_salvo.pdf") },
                    enabled = !descargandoPdf,
                    colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp)
                ) {
                    Icon(Icons.Default.PictureAsPdf, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Certificado de Paz y Salvo (PDF)")
                }

                if (datos.notificacionesSeguras.isNotEmpty()) {
                    Text(
                        text = "Notificaciones",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = TerracottaPrimary,
                        modifier = Modifier.padding(bottom = 6.dp)
                    )
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 180.dp)
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            itemsIndexed(
                                items = datos.notificacionesSeguras,
                                key = { index, n -> "notif_${n.idSeguro}_$index" }
                            ) { _, n ->
                                Column {
                                    Text(
                                        n.tituloSegura,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (n.urgenciaSegura == "urgente") DangerRed else Color(0xFF2C1203)
                                    )
                                    if (n.mensajeSeguro.isNotBlank()) {
                                        Text(n.mensajeSeguro, fontSize = 12.sp, color = Color.Gray)
                                    }
                                    Text(n.fechaSegura, fontSize = 11.sp, color = TerracottaAccent)
                                }
                            }
                        }
                    }
                }

                if (datos.reservasSeguras.isNotEmpty()) {
                    Text(
                        text = "Próximas reservas",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = TerracottaPrimary,
                        modifier = Modifier.padding(bottom = 6.dp)
                    )
                    datos.reservasSeguras.forEachIndexed { index, reserva ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "Reserva #${reserva.idSeguro} • ${reserva.tipoAlquilerSeguro.uppercase()}",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = TerracottaPrimary
                                    )
                                    EstadoChip(estado = reserva.estadoSeguro)
                                }
                                Text(reserva.descripcionSegura, fontSize = 13.sp, color = Color(0xFF2C1203))
                                Text(
                                    "Inicio: ${reserva.horaInicioSegura.replace("T", " ").take(16)}  |  Fin: ${reserva.horaFinSegura.replace("T", " ").take(16)}",
                                    fontSize = 12.sp,
                                    color = Color.Gray
                                )
                                TextButton(
                                    onClick = {
                                        descargarReporte(
                                            "reportes/residente/comprobante-reserva-pdf/${reserva.idSeguro}",
                                            "comprobante_reserva_${reserva.idSeguro}.pdf"
                                        )
                                    },
                                    enabled = !descargandoPdf
                                ) {
                                    Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Comprobante y Acta de Reserva (PDF)", color = TerracottaPrimary, fontSize = 12.sp)
                                }
                            }
                        }
                        if (index < datos.reservasSeguras.size - 1) {
                            // separador visual entre tarjetas handled por padding
                        }
                    }
                }

                if (datos.noticiasSeguras.isNotEmpty()) {
                    Text(
                        text = "Últimas 3 noticias",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = TerracottaPrimary,
                        modifier = Modifier.padding(bottom = 6.dp)
                    )
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 200.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        itemsIndexed(
                            items = datos.noticiasSeguras,
                            key = { index, noticia -> "dash_noticia_${noticia.idSeguro}_$index" }
                        ) { _, noticia ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = Color.White),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        noticia.textoPrincipal.take(80),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color(0xFF2C1203)
                                    )
                                    Text(noticia.fechaSegura, fontSize = 11.sp, color = TerracottaAccent)
                                }
                            }
                        }
                    }
                }
            }
        }

        TarjetaPorteria()

        if (descargandoPdf) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    color = TerracottaPrimary,
                    strokeWidth = 2.dp
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Descargando reporte PDF...", fontSize = 12.sp, color = Color.Gray)
            }
        }
    }
}

