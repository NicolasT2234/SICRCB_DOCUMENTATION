package com.example.sicrcb

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.sicrcb.data.local.TokenManager
import com.example.sicrcb.data.remote.RetrofitClient
import com.example.sicrcb.data.remote.models.ActualizarPerfilRequest
import com.example.sicrcb.data.remote.models.MiApartamentoDto
import com.example.sicrcb.data.remote.models.PerfilUsuarioDto
import com.example.sicrcb.data.remote.models.UserData
import com.example.sicrcb.loginActivity.LoginActivity2
import com.example.sicrcb.ui.screens.*
import com.example.sicrcb.ui.theme.SICRCBTheme
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val moduloExtra = intent.getStringExtra("modulo_inicial")?.lowercase() ?: "multas"
        val rutaInicial = when (moduloExtra) {
            "reservas" -> "reservas"
            "pqrs" -> "pqrs"
            "noticias" -> "noticias"
            "usuarios" -> "usuarios"
            // btnReportes ("Mi Perfil y Reportes") abre el dashboard + reportes PDF
            "perfil", "reportes" -> "reportes"
            else -> "multas"
        }
        val abrirPerfilAlInicio = false

        setContent {
            SICRCBTheme {
                SicrcbAppContainer(
                    rutaInicial = rutaInicial,
                    abrirPerfilAlInicio = abrirPerfilAlInicio,
                    onVolverAlMenu = {
                        startActivity(Intent(this, MenuActivity::class.java))
                        finish()
                    },
                    onIrALogin = {
                        val intentLogin = Intent(this, LoginActivity2::class.java)
                        intentLogin.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                        startActivity(intentLogin)
                        finish()
                    }
                )
            }
        }
    }
}

private data class BottomNavItem(
    val route: String,
    val label: String,
    val icon: ImageVector
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SicrcbAppContainer(
    rutaInicial: String = "multas",
    abrirPerfilAlInicio: Boolean = false,
    onVolverAlMenu: () -> Unit = {},
    onIrALogin: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val tokenManager = remember { TokenManager(context) }
    val apiService = remember { RetrofitClient.create(context) }
    val navController = rememberNavController()

    var currentUser by remember { mutableStateOf<UserData?>(null) }
    var verificandoSesion by remember { mutableStateOf(true) }
    var mostrarPerfilDialog by remember { mutableStateOf(abrirPerfilAlInicio) }

    // Restaurar sesión previa desde DataStore si existe token válido
    LaunchedEffect(Unit) {
        try {
            val savedToken = tokenManager.getToken()
            val savedRole = tokenManager.userRole.first()
            val savedName = tokenManager.userName.first()
            val savedEmail = tokenManager.userEmail.first()
            val savedId = tokenManager.userId.first()?.toIntOrNull() ?: 0

            if (!savedToken.isNullOrBlank() && !savedRole.isNullOrBlank()) {
                val partes = (savedName ?: "").split(" ", limit = 2)
                currentUser = UserData(
                    id = savedId,
                    email = savedEmail ?: "",
                    rol = savedRole,
                    nombre = partes.getOrNull(0) ?: "Usuario",
                    apellido = partes.getOrNull(1) ?: ""
                )
            }
        } catch (_: Exception) {
        } finally {
            verificandoSesion = false
        }
    }

    if (verificandoSesion) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(CreamBackground),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(color = TerracottaPrimary)
        }
        return
    }

    if (currentUser == null) {
        LoginScreen(
            apiService = apiService,
            tokenManager = tokenManager,
            onLoginSuccess = { loggedUser ->
                currentUser = loggedUser
            }
        )
    } else {
        val usuarioActivo = currentUser!!
        val esAdmin = usuarioActivo.esAdministrador

        val navItems = remember(esAdmin) {
            buildList {
                add(BottomNavItem("multas", "Multas", Icons.Default.Gavel))
                add(BottomNavItem("reservas", "Reservas", Icons.Default.EventAvailable))
                add(BottomNavItem("pqrs", "PQRS", Icons.Default.Forum))
                add(BottomNavItem("noticias", "Noticias", Icons.Default.Newspaper))
                if (esAdmin) {
                    add(BottomNavItem("usuarios", "Usuarios", Icons.Default.People))
                }
                // Mi Perfil y Reportes (dashboard en tiempo real + PDF oficiales)
                add(BottomNavItem("reportes", "Perfil", Icons.Default.Dashboard))
            }
        }

        val navBackStackEntry by navController.currentBackStackEntryAsState()
        val currentRoute = navBackStackEntry?.destination?.route ?: rutaInicial

        Scaffold(
            containerColor = CreamBackground,
            topBar = {
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = onVolverAlMenu) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Volver al Menú",
                                tint = Color.White
                            )
                        }
                    },
                    title = {
                        Column {
                            Text(
                                text = "SICRCB • Casa Blanca P.H.",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 17.sp,
                                color = Color.White
                            )
                            Text(
                                text = "${usuarioActivo.nombreCompleto} (${usuarioActivo.rolSeguro})",
                                fontSize = 12.sp,
                                color = Color(0xFFFFD0A0)
                            )
                        }
                    },
                    actions = {
                        IconButton(onClick = { mostrarPerfilDialog = true }) {
                            Icon(
                                imageVector = Icons.Default.AccountCircle,
                                contentDescription = "Mi Perfil",
                                tint = Color.White
                            )
                        }
                        IconButton(
                            onClick = {
                                scope.launch {
                                    runCatching { apiService.logout() }
                                    tokenManager.clearToken()
                                    currentUser = null
                                    onIrALogin()
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Logout,
                                contentDescription = "Cerrar sesión",
                                tint = Color.White
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = TerracottaPrimary
                    )
                )
            },
            bottomBar = {
                NavigationBar(
                    containerColor = Color.White,
                    tonalElevation = 8.dp
                ) {
                    navItems.forEach { item ->
                        val selected = currentRoute == item.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                if (currentRoute != item.route) {
                                    navController.navigate(item.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = item.icon,
                                    contentDescription = item.label,
                                    modifier = Modifier.size(20.dp)
                                )
                            },
                            label = {
                                Text(
                                    text = item.label,
                                    fontSize = 10.sp,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            alwaysShowLabel = true,
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = TerracottaPrimary,
                                selectedTextColor = TerracottaPrimary,
                                indicatorColor = SoftSandSurface
                            )
                        )
                    }
                }
            }
        ) { innerPadding ->
            NavHost(
                navController = navController,
                startDestination = rutaInicial,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                composable("multas") {
                    MultasScreen(apiService = apiService, esAdmin = esAdmin)
                }
                composable("reservas") {
                    ReservasScreen(apiService = apiService, esAdmin = esAdmin)
                }
                composable("pqrs") {
                    PqrsScreen(apiService = apiService, esAdmin = esAdmin)
                }
                composable("noticias") {
                    NoticiasScreen(apiService = apiService, esAdmin = esAdmin)
                }
                composable("usuarios") {
                    UsuariosAdminScreen(apiService = apiService)
                }
                composable("reportes") {
                    PerfilYReportesScreen(
                        apiService = apiService,
                        tokenManager = tokenManager,
                        esAdmin = esAdmin,
                        onIrAUsuarios = { navController.navigate("usuarios") }
                    )
                }
            }
        }

        if (mostrarPerfilDialog) {
            // Mi Perfil sincronizado con la base de datos (en paralelo):
            // GET /api/usuarios/me  +  GET /api/pqrs/mi-apartamento (ficha de residencia)
            var perfilDb by remember { mutableStateOf<PerfilUsuarioDto?>(null) }
            var miApartamento by remember { mutableStateOf<MiApartamentoDto?>(null) }
            var cargandoPerfil by remember { mutableStateOf(false) }
            var nombres by remember { mutableStateOf(usuarioActivo.nombreSeguro) }
            var apellidos by remember { mutableStateOf(usuarioActivo.apellidoSeguro) }
            var nuevaClave by remember { mutableStateOf("") }
            var confirmarClave by remember { mutableStateOf("") }
            var mensajePerfil by remember { mutableStateOf<String?>(null) }
            var esErrorPerfil by remember { mutableStateOf(false) }

            val filtroSoloLetras = remember { Regex("[^a-zA-ZáéíóúÁÉÍÓÚñÑüÜ\\s]") }

            LaunchedEffect(Unit) {
                cargandoPerfil = true
                try {
                    coroutineScope {
                        val perfilAsync = async { apiService.obtenerMiPerfil() }
                        val aptoAsync = async { apiService.obtenerMiApartamentoPqrs().apartamento }
                        perfilDb = perfilAsync.await()
                        miApartamento = aptoAsync.await()
                        perfilDb?.let {
                            nombres = it.nombresSeguro.ifBlank { usuarioActivo.nombreSeguro }
                            apellidos = it.apellidosSeguro.ifBlank { usuarioActivo.apellidoSeguro }
                        }
                    }
                } catch (e: Exception) {
                    esErrorPerfil = true
                    mensajePerfil = extraerMensajeError(e)
                } finally {
                    cargandoPerfil = false
                }
            }

            AlertDialog(
                onDismissRequest = { mostrarPerfilDialog = false },
                title = {
                    Text(
                        text = "Mi Perfil (${perfilDb?.rolSeguro ?: usuarioActivo.rolSeguro})",
                        fontWeight = FontWeight.Bold,
                        color = TerracottaPrimary
                    )
                },
                text = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (cargandoPerfil) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = TerracottaPrimary,
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Sincronizando con la base de datos...", fontSize = 12.sp, color = Color.Gray)
                            }
                        }

                        // Tarjetas informativas de solo lectura (GET /api/usuarios/me)
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = SoftSandSurface),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                FilaInfoPerfil(etiqueta = "Rol", valor = perfilDb?.rolSeguro ?: usuarioActivo.rolSeguro)
                                FilaInfoPerfil(etiqueta = "Correo electrónico", valor = perfilDb?.emailSeguro ?: usuarioActivo.emailSeguro)
                                FilaInfoPerfil(etiqueta = "Tipo de documento", valor = perfilDb?.tipoDocumentoSeguro ?: "CC")
                                FilaInfoPerfil(etiqueta = "N° de documento", valor = perfilDb?.numeroDocumentoSeguro ?: "Sin registrar")
                            }
                        }

                        // Ficha de Residencia (GET /api/pqrs/mi-apartamento o GET /api/apartamentos)
                        miApartamento?.let { apto ->
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = Color.White),
                                shape = RoundedCornerShape(12.dp),
                                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "Ficha de Residencia",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        color = TerracottaPrimary
                                    )
                                    FilaInfoPerfil(etiqueta = "Torre / Bloque", valor = apto.bloque?.takeIf { it.isNotBlank() } ?: "-")
                                    FilaInfoPerfil(etiqueta = "Interior", valor = apto.interior?.takeIf { it.isNotBlank() } ?: "-")
                                    FilaInfoPerfil(etiqueta = "N° de Apartamento", valor = (apto.numeroApartamento ?: 0).toString())
                                }
                            }
                        }

                        TarjetaPorteria()

                        OutlinedTextField(
                            value = nombres,
                            onValueChange = { nombres = it.replace(filtroSoloLetras, "") },
                            label = { Text("Nombres") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = apellidos,
                            onValueChange = { apellidos = it.replace(filtroSoloLetras, "") },
                            label = { Text("Apellidos") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = nuevaClave,
                            onValueChange = { nuevaClave = it },
                            label = { Text("Nueva contraseña (opcional, mín. 6)") },
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = confirmarClave,
                            onValueChange = { confirmarClave = it },
                            label = { Text("Confirmar nueva contraseña") },
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (!mensajePerfil.isNullOrBlank()) {
                            Text(
                                text = mensajePerfil!!,
                                fontSize = 12.sp,
                                color = if (esErrorPerfil) DangerRed else SuccessGreen
                            )
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            // Misma validación del backend: nombres/apellidos solo letras y espacios
                            val regexLetras = Regex("^[a-zA-ZáéíóúÁÉÍÓÚñÑüÜ\\s]+$")
                            if (nombres.isNotBlank() && !regexLetras.matches(nombres.trim())) {
                                esErrorPerfil = true
                                mensajePerfil = "Los nombres solo admiten letras y espacios."
                                return@Button
                            }
                            if (apellidos.isNotBlank() && !regexLetras.matches(apellidos.trim())) {
                                esErrorPerfil = true
                                mensajePerfil = "Los apellidos solo admiten letras y espacios."
                                return@Button
                            }
                            if (nuevaClave.isNotBlank()) {
                                if (nuevaClave.length < 6) {
                                    esErrorPerfil = true
                                    mensajePerfil = "La nueva contraseña debe tener mínimo 6 caracteres."
                                    return@Button
                                }
                                if (nuevaClave != confirmarClave) {
                                    esErrorPerfil = true
                                    mensajePerfil = "Las contraseñas no coinciden."
                                    return@Button
                                }
                            }
                            scope.launch {
                                try {
                                    val actualizado = apiService.actualizarMiPerfil(
                                        ActualizarPerfilRequest(
                                            nombres = nombres.trim().ifBlank { null },
                                            apellidos = apellidos.trim().ifBlank { null },
                                            contraseña = nuevaClave.ifBlank { null }
                                        )
                                    )
                                    val nuevoUser = usuarioActivo.copy(
                                        nombre = actualizado.nombresSeguro.ifBlank { nombres.trim() },
                                        apellido = actualizado.apellidosSeguro.ifBlank { apellidos.trim() }
                                    )
                                    currentUser = nuevoUser
                                    perfilDb = actualizado
                                    tokenManager.saveUserSession(
                                        userId = nuevoUser.idSeguro,
                                        nombreCompleto = nuevoUser.nombreCompleto,
                                        email = nuevoUser.emailSeguro,
                                        rol = nuevoUser.rolSeguro
                                    )
                                    mostrarPerfilDialog = false
                                } catch (e: Exception) {
                                    esErrorPerfil = true
                                    mensajePerfil = extraerMensajeError(e)
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = TerracottaPrimary),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Guardar Cambios")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { mostrarPerfilDialog = false }) {
                        Text("Cerrar")
                    }
                }
            )
        }
    }
}

@Composable
private fun FilaInfoPerfil(etiqueta: String, valor: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = etiqueta, fontSize = 13.sp, color = Color(0xFF594234))
        Text(
            text = valor,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color(0xFF2C1203)
        )
    }
}
