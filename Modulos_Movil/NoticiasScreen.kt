package com.example.sicrcb.ui.screens

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.sicrcb.data.remote.ApiService
import com.example.sicrcb.data.remote.models.NoticiaDto
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun NoticiasScreen(
    apiService: ApiService,
    esAdmin: Boolean
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var noticias by remember { mutableStateOf<List<NoticiaDto>>(emptyList()) }
    var cargando by remember { mutableStateOf(true) }
    var mensaje by remember { mutableStateOf<String?>(null) }
    var esError by remember { mutableStateOf(false) }
    var mostrarFormulario by remember { mutableStateOf(false) }
    var descripcionNoticia by remember { mutableStateOf("") }
    var pendienteEliminar by remember { mutableStateOf<NoticiaDto?>(null) }
    var noticiaEditando by remember { mutableStateOf<NoticiaDto?>(null) }

    var searchTerm by remember { mutableStateOf("") }

    // Imagen seleccionada desde la galería (para crear o editar un comunicado)
    var imagenUri by remember { mutableStateOf<Uri?>(null) }
    var imagenBytes by remember { mutableStateOf<ByteArray?>(null) }
    var imagenNombre by remember { mutableStateOf<String?>(null) }
    var imagenMime by remember { mutableStateOf<String?>(null) }
    var imagenZoom by remember { mutableStateOf<String?>(null) }

    val selectorImagen = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            imagenUri = uri
            imagenMime = context.contentResolver.getType(uri) ?: "image/jpeg"
            imagenNombre = context.contentResolver.query(
                uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            } ?: "imagen_${System.currentTimeMillis()}.jpg"
            imagenBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        }
    }

    fun limpiarImagen() {
        imagenUri = null
        imagenBytes = null
        imagenNombre = null
        imagenMime = null
    }

    fun abrirEdicion(noticia: NoticiaDto) {
        noticiaEditando = noticia
        descripcionNoticia = noticia.descripcion ?: noticia.contenido ?: ""
        limpiarImagen()
        mostrarFormulario = true
    }

    fun cerrarFormulario() {
        mostrarFormulario = false
        noticiaEditando = null
        descripcionNoticia = ""
        limpiarImagen()
    }

    /** Construye la parte multipart "archivo" que espera multer en el backend */
    fun construirParteArchivo(): MultipartBody.Part? {
        val bytes = imagenBytes ?: return null
        val mediaType = (imagenMime ?: "image/jpeg").toMediaTypeOrNull()
        val body = bytes.toRequestBody(mediaType)
        return MultipartBody.Part.createFormData("archivo", imagenNombre ?: "imagen.jpg", body)
    }

    fun cargarNoticias() {
        cargando = true
        scope.launch {
            try {
                val respuesta = if (esAdmin) {
                    runCatching { apiService.listarTodasNoticias() }
                        .getOrElse { apiService.listarNoticiasDestacadas() }
                } else {
                    apiService.listarNoticiasDestacadas()
                }
                noticias = respuesta.distinctBy { it.idSeguro }
            } catch (e: Exception) {
                esError = true
                mensaje = extraerMensajeError(e)
            } finally {
                cargando = false
            }
        }
    }

    LaunchedEffect(esAdmin) {
        cargarNoticias()
    }

    // Filtro del buscador: coincide con el contenido, título o fecha del comunicado
    val noticiasFiltradas = remember(noticias, searchTerm) {
        val q = searchTerm.trim().lowercase()
        if (q.isEmpty()) noticias
        else noticias.filter {
            it.textoPrincipal.lowercase().contains(q) ||
                (it.titulo ?: "").lowercase().contains(q) ||
                it.fechaSegura.lowercase().contains(q)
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
            titulo = "Noticias y Comunicados",
            subtitulo = "Cartelera informativa Casa Blanca P.H.",
            onRefresh = { cargarNoticias() },
            actionButton = if (esAdmin) {
                {
                    FilledTonalButton(
                        onClick = {
                            if (mostrarFormulario) cerrarFormulario() else {
                                noticiaEditando = null
                                mostrarFormulario = true
                            }
                        },
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = TerracottaPrimary,
                            contentColor = Color.White
                        )
                    ) {
                        Icon(
                            imageVector = if (mostrarFormulario) Icons.Default.Close else Icons.Default.Campaign,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (mostrarFormulario) "Cerrar" else "Publicar")
                    }
                }
            } else null
        )

        TarjetaResumenMetricas(
            metricas = remember(noticias) {
                listOf(
                    "Comunicados" to noticias.size.toString(),
                    "Con imagen" to noticias.count { it.urlImagenCompleta != null }.toString(),
                    "Este mes" to noticias.count { it.fechaSegura >= "2026-11-01" }.toString()
                )
            }
        )

        // Buscador de comunicados por texto
        OutlinedTextField(
            value = searchTerm,
            onValueChange = { searchTerm = it },
            label = { Text("Buscar comunicados") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Buscar") },
            trailingIcon = {
                if (searchTerm.isNotEmpty()) {
                    IconButton(onClick = { searchTerm = "" }) {
                        Icon(Icons.Default.Close, contentDescription = "Limpiar búsqueda", tint = Color.Gray)
                    }
                }
            },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp)
        )

        MensajeFeedbackBanner(
            mensaje = mensaje,
            esError = esError,
            onDismiss = { mensaje = null }
        )

        AnimatedVisibility(
            visible = esAdmin && mostrarFormulario,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 14.dp),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = if (noticiaEditando != null) {
                            "Editar Comunicado #${noticiaEditando!!.idSeguro}"
                        } else {
                            "Publicar Comunicado Oficial"
                        },
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        color = TerracottaPrimary
                    )

                    OutlinedTextField(
                        value = descripcionNoticia,
                        onValueChange = { descripcionNoticia = it },
                        label = { Text("Contenido del comunicado o noticia") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )

                    // Selector de imagen desde la galería
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(onClick = { selectorImagen.launch("image/*") }) {
                            Icon(Icons.Default.Image, contentDescription = null, tint = TerracottaPrimary)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (imagenUri != null) "Cambiar imagen" else "Adjuntar imagen",
                                color = TerracottaPrimary,
                                fontSize = 13.sp
                            )
                        }
                        if (imagenUri != null) {
                            Spacer(modifier = Modifier.width(8.dp))
                            IconButton(onClick = { limpiarImagen() }) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Quitar imagen seleccionada",
                                    tint = DangerRed
                                )
                            }
                        }
                    }

                    // Vista previa de la imagen seleccionada (o la actual al editar)
                    val preview = imagenUri?.toString() ?: noticiaEditando?.urlImagenCompleta
                    if (preview != null) {
                        AsyncImage(
                            model = preview,
                            contentDescription = "Vista previa de la imagen del comunicado",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                    }

                    Button(
                        onClick = {
                            if (descripcionNoticia.isBlank()) {
                                esError = true
                                mensaje = "El contenido del comunicado no puede estar vacío."
                                return@Button
                            }
                            scope.launch {
                                val editando = noticiaEditando
                                try {
                                    val textMediaType = "text/plain".toMediaTypeOrNull()
                                    val descBody = descripcionNoticia.trim().toRequestBody(textMediaType)
                                    val fechaIso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.getDefault())
                                        .format(Date())
                                        .toRequestBody(textMediaType)
                                    val archivoPart = construirParteArchivo()

                                    val res = if (editando != null) {
                                        apiService.actualizarNoticia(
                                            id = editando.idSeguro,
                                            descripcion = descBody,
                                            fechaPublicacion = fechaIso,
                                            archivo = archivoPart
                                        )
                                    } else {
                                        apiService.crearNoticia(
                                            descripcion = descBody,
                                            fechaPublicacion = fechaIso,
                                            archivo = archivoPart
                                        )
                                    }
                                    esError = false
                                    mensaje = res.textoMensaje
                                    cerrarFormulario()
                                    cargarNoticias()
                                } catch (e: Exception) {
                                    esError = true
                                    mensaje = extraerMensajeError(e)
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = TerracottaPrimary),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = if (noticiaEditando != null) Icons.Default.Save else Icons.Default.Publish,
                            contentDescription = null
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (noticiaEditando != null) "Guardar Cambios" else "Publicar Ahora")
                    }
                }
            }
        }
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
        } else if (noticiasFiltradas.isEmpty()) {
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
                            imageVector = Icons.Default.Newspaper,
                            contentDescription = null,
                            tint = TerracottaPrimary,
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            if (searchTerm.isBlank()) "No hay comunicados publicados" else "Sin resultados para “$searchTerm”",
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        )
                        Text(
                            if (searchTerm.isBlank()) "Las noticias de la administración aparecerán en esta sección."
                            else "Prueba con otra palabra del contenido, título o fecha.",
                            fontSize = 13.sp,
                            color = Color.Gray
                        )
                    }
                }
            }
        } else {
            itemsIndexed(
                items = noticiasFiltradas,
                key = { index, noticia -> "noticia_${noticia.idSeguro}_$index" }
            ) { _, noticia ->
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
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.Campaign,
                                        contentDescription = null,
                                        tint = TerracottaAccent,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Comunicado #${noticia.idSeguro}",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        color = TerracottaPrimary
                                    )
                                }
                                Text(
                                    text = noticia.fechaSegura,
                                    fontSize = 12.sp,
                                    color = Color.Gray
                                )
                            }

                            // Imagen del comunicado (subida por el admin) con zoom al tocar
                            noticia.urlImagenCompleta?.let { urlImagen ->
                                AsyncImage(
                                    model = urlImagen,
                                    contentDescription = "Imagen del comunicado #${noticia.idSeguro}",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(180.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { imagenZoom = urlImagen }
                                )
                            }

                            Text(
                                text = noticia.textoPrincipal,
                                fontSize = 15.sp,
                                color = Color(0xFF2C1203)
                            )

                            if (esAdmin) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IconButton(onClick = { abrirEdicion(noticia) }) {
                                        Icon(
                                            imageVector = Icons.Default.Edit,
                                            contentDescription = "Editar comunicado",
                                            tint = TerracottaPrimary
                                        )
                                    }
                                    IconButton(
                                        onClick = { pendienteEliminar = noticia }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.DeleteOutline,
                                            contentDescription = "Eliminar comunicado",
                                            tint = DangerRed
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
    }

        pendienteEliminar?.let { noticiaPendiente ->
            DialogoConfirmacion(
                titulo = "Eliminar comunicado",
                mensaje = "¿Seguro que deseas eliminar el comunicado #${noticiaPendiente.idSeguro}? Esta acción no se puede deshacer.",
                onConfirmar = {
                    pendienteEliminar = null
                    scope.launch {
                        try {
                            val res = apiService.eliminarNoticia(noticiaPendiente.idSeguro)
                            esError = false
                            mensaje = res.textoMensaje
                            cargarNoticias()
                        } catch (e: Exception) {
                            esError = true
                            mensaje = extraerMensajeError(e)
                        }
                    }
                },
                onDescartar = { pendienteEliminar = null }
            )
        }

        // Diálogo de zoom a pantalla completa para la imagen del comunicado
        imagenZoom?.let { url ->
            AlertDialog(
                onDismissRequest = { imagenZoom = null },
                confirmButton = {
                    TextButton(onClick = { imagenZoom = null }) {
                        Text("Cerrar", color = TerracottaPrimary)
                    }
                },
                text = {
                    AsyncImage(
                        model = url,
                        contentDescription = "Imagen ampliada del comunicado",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            )
        }
}
