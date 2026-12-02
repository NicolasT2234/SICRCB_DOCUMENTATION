package com.example.sicrcb.ui.screens

import androidx.compose.animation.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.sicrcb.data.local.TokenManager
import com.example.sicrcb.data.remote.ApiService
import com.example.sicrcb.data.remote.models.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PqrsScreen(
    apiService: ApiService,
    esAdmin: Boolean
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val tokenManager = remember { TokenManager(context) }
    var listaPqrs by remember { mutableStateOf<List<PqrsDto>>(emptyList()) }
    var miApartamento by remember { mutableStateOf<MiApartamentoDto?>(null) }
    var apartamentosAdmin by remember { mutableStateOf<List<ApartamentoDto>>(emptyList()) }
    var aptoSeleccionadoAdmin by remember { mutableStateOf<ApartamentoDto?>(null) }
    var menuAptoExpandido by remember { mutableStateOf(false) }

    var cargando by remember { mutableStateOf(true) }
    var mensaje by remember { mutableStateOf<String?>(null) }
    var esError by remember { mutableStateOf(false) }
    var mostrarFormulario by remember { mutableStateOf(false) }
    var filtroEstado by remember { mutableStateOf("Todas") }

    var tipoPqrs by remember { mutableStateOf("Petición") }
    var descripcionPqrs by remember { mutableStateOf("") }
    var menuTipoExpandido by remember { mutableStateOf(false) }
    var pendienteEliminar by remember { mutableStateOf<PqrsDto?>(null) }

    var filtroTipo by remember { mutableStateOf("Todos") }
    var busquedaPqrs by remember { mutableStateOf("") }
    var descargandoPdf by remember { mutableStateOf(false) }
    var pqrEditando by remember { mutableStateOf<PqrsDto?>(null) }
    var editDescripcion by remember { mutableStateOf("") }
    var editTipo by remember { mutableStateOf("Petición") }

    fun cargarPqrs() {
        cargando = true
        scope.launch {
            try {
                if (!esAdmin) {
                    runCatching { apiService.obtenerMiApartamentoPqrs() }.onSuccess {
                        miApartamento = it.apartamento
                    }
                } else {
                    runCatching { apiService.listarApartamentos() }.onSuccess { listaAptos ->
                        apartamentosAdmin = listaAptos
                        if (aptoSeleccionadoAdmin == null) {
                            aptoSeleccionadoAdmin = listaAptos.firstOrNull()
                        }
                    }
                }

                val crudas = if (esAdmin) {
                    apiService.listarTodasPqrs()
                } else {
                    apiService.listarMisPqrs()
                }
                listaPqrs = consolidarPqrsDuplicadas(crudas)
            } catch (e: Exception) {
                esError = true
                mensaje = extraerMensajeError(e)
            } finally {
                cargando = false
            }
        }
    }

    LaunchedEffect(esAdmin) {
        cargarPqrs()
    }

    fun descargarPdfReporte(endpointRelativo: String, nombreArchivo: String) {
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

    fun cambiarEstadoPqr(pqr: PqrsDto, nuevoEstado: String) {
        scope.launch {
            try {
                val res = apiService.actualizarPqrs(
                    pqr.idSeguro,
                    ActualizarPqrsRequest(estado = nuevoEstado)
                )
                esError = false
                mensaje = res.textoMensaje
                cargarPqrs()
            } catch (e: Exception) {
                esError = true
                mensaje = extraerMensajeError(e)
            }
        }
    }

    val listaFiltrada = remember(listaPqrs, filtroEstado, filtroTipo, busquedaPqrs) {
        listaPqrs
            .filter { filtroEstado == "Todas" || it.estadoSeguro.equals(filtroEstado, ignoreCase = true) }
            .filter { filtroTipo == "Todos" || it.tipoSeguro.equals(filtroTipo, ignoreCase = true) }
            .filter {
                busquedaPqrs.isBlank() ||
                    it.descripcionSegura.contains(busquedaPqrs, ignoreCase = true) ||
                    it.ubicacionTexto.contains(busquedaPqrs, ignoreCase = true) ||
                    it.autorTexto.contains(busquedaPqrs, ignoreCase = true) ||
                    it.tipoSeguro.contains(busquedaPqrs, ignoreCase = true)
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
            titulo = if (esAdmin) "Gestión de PQRS (Admin)" else "Mis PQRS",
            subtitulo = if (esAdmin) {
                "Control de Peticiones, Quejas, Reclamos y Sugerencias (${listaFiltrada.size})"
            } else {
                "Solicitudes radicadas ante la administración (${listaFiltrada.size})"
            },
            onRefresh = { cargarPqrs() },
            actionButton = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (esAdmin) {
                        // Informe Administrativo de Gestión de PQRS (PDF) — /api/reportes/admin/pqrs-pdf
                        FilledTonalButton(
                            onClick = { descargarPdfReporte("reportes/admin/pqrs-pdf", "informe_pqrs.pdf") },
                            enabled = !descargandoPdf,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = SoftSandSurface,
                                contentColor = TerracottaPrimary
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Default.PictureAsPdf,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Informe PDF", fontSize = 13.sp)
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    FilledTonalButton(
                        onClick = { mostrarFormulario = !mostrarFormulario },
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = TerracottaPrimary,
                            contentColor = Color.White
                        )
                    ) {
                        Icon(
                            imageVector = if (mostrarFormulario) Icons.Default.Close else Icons.Default.AddComment,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (mostrarFormulario) "Cerrar" else "Radicar")
                    }
                }
            }
        )

        val metricasPqrs = remember(listaPqrs) {
            listOf(
                "Total" to listaPqrs.size.toString(),
                "Pendientes" to listaPqrs.count { it.estadoSeguro.equals("Pendiente", ignoreCase = true) }.toString(),
                "En proceso" to listaPqrs.count { it.estadoSeguro.equals("En proceso", ignoreCase = true) }.toString(),
                "Resueltas" to listaPqrs.count { it.estadoSeguro.equals("Resuelta", ignoreCase = true) }.toString()
            )
        }
        TarjetaResumenMetricas(metricas = metricasPqrs)

        OutlinedTextField(
            value = busquedaPqrs,
            onValueChange = { busquedaPqrs = it },
            label = { Text("Buscar por texto, tipo, autor o apartamento") },
            leadingIcon = {
                Icon(Icons.Default.Search, contentDescription = null, tint = TerracottaPrimary)
            },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp)
        )

        // Filtro adicional por Tipo de PQR (Todos / Petición / Queja / Reclamo / Sugerencia)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf("Todos", "Petición", "Queja", "Reclamo", "Sugerencia").forEach { tipoFiltro ->
                FilterChip(
                    selected = filtroTipo.equals(tipoFiltro, ignoreCase = true),
                    onClick = { filtroTipo = tipoFiltro },
                    label = { Text(tipoFiltro, fontSize = 12.sp, maxLines = 1, softWrap = false) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = TerracottaAccent,
                        selectedLabelColor = Color.White
                    )
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val estadosFiltro = if (esAdmin) {
                listOf("Todas", "Pendiente", "En proceso", "Resuelta", "Rechazada")
            } else {
                listOf("Todas", "Pendiente", "En proceso", "Resuelta")
            }
            estadosFiltro.forEach { estadoFiltro ->
                val seleccionado = filtroEstado.equals(estadoFiltro, ignoreCase = true)
                FilterChip(
                    selected = seleccionado,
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

        AnimatedVisibility(
            visible = mostrarFormulario,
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
                        text = "Radicar Nueva Solicitud PQR",
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        color = TerracottaPrimary
                    )

                    if (!esAdmin) {
                        miApartamento?.let { apto ->
                            Text(
                                text = "Inmueble asociado: Bloque ${apto.bloque ?: "-"} • Int ${apto.interior ?: "-"} • Apto ${apto.numeroApartamento ?: "-"}",
                                fontSize = 13.sp,
                                color = Color(0xFF594234)
                            )
                        }
                    } else if (apartamentosAdmin.isNotEmpty()) {
                        ExposedDropdownMenuBox(
                            expanded = menuAptoExpandido,
                            onExpandedChange = { menuAptoExpandido = !menuAptoExpandido }
                        ) {
                            OutlinedTextField(
                                value = aptoSeleccionadoAdmin?.etiquetaCompleta ?: "Selecciona apartamento",
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Apartamento asociado") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = menuAptoExpandido) },
                                modifier = Modifier
                                    .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                    .fillMaxWidth()
                            )
                            ExposedDropdownMenu(
                                expanded = menuAptoExpandido,
                                onDismissRequest = { menuAptoExpandido = false }
                            ) {
                                apartamentosAdmin.forEach { apto ->
                                    DropdownMenuItem(
                                        text = { Text(apto.etiquetaCompleta) },
                                        onClick = {
                                            aptoSeleccionadoAdmin = apto
                                            menuAptoExpandido = false
                                        }
                                    )
                                }
                            }
                        }
                    }

                    ExposedDropdownMenuBox(
                        expanded = menuTipoExpandido,
                        onExpandedChange = { menuTipoExpandido = !menuTipoExpandido }
                    ) {
                        OutlinedTextField(
                            value = tipoPqrs,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Tipo de Solicitud") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = menuTipoExpandido) },
                            modifier = Modifier
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                .fillMaxWidth()
                        )
                        ExposedDropdownMenu(
                            expanded = menuTipoExpandido,
                            onDismissRequest = { menuTipoExpandido = false }
                        ) {
                            listOf("Petición", "Queja", "Reclamo", "Sugerencia").forEach { opcion ->
                                DropdownMenuItem(
                                    text = { Text(opcion) },
                                    onClick = {
                                        tipoPqrs = opcion
                                        menuTipoExpandido = false
                                    }
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = descripcionPqrs,
                        onValueChange = { descripcionPqrs = it },
                        label = { Text("Describe la solicitud detalladamente") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Button(
                        onClick = {
                            if (descripcionPqrs.isBlank()) {
                                esError = true
                                mensaje = "Por favor escribe la descripción de la PQR."
                                return@Button
                            }
                            scope.launch {
                                try {
                                    val idAptoEnviar = if (esAdmin) {
                                        aptoSeleccionadoAdmin?.idSeguro
                                    } else {
                                        miApartamento?.idApartamento
                                    }
                                    val res = apiService.crearPqrs(
                                        CrearPqrsRequest(
                                            descripcion = descripcionPqrs.trim(),
                                            tipo = tipoPqrs,
                                            idApartamento = idAptoEnviar
                                        )
                                    )
                                    esError = false
                                    mensaje = res.textoMensaje
                                    descripcionPqrs = ""
                                    mostrarFormulario = false
                                    cargarPqrs()
                                } catch (e: Exception) {
                                    esError = true
                                    mensaje = extraerMensajeError(e)
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = TerracottaPrimary),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Enviar PQR")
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
                            imageVector = Icons.Default.Forum,
                            contentDescription = null,
                            tint = TerracottaPrimary,
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Sin solicitudes PQRS para mostrar", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text("No existen peticiones o quejas en este estado.", fontSize = 13.sp, color = Color.Gray)
                    }
                }
            }
        } else {
            itemsIndexed(
                items = listaFiltrada,
                key = { index, pqr -> "pqr_${pqr.idSeguro}_$index" }
            ) { _, pqr ->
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
                                    text = "Radicado #${pqr.idSeguro} • ${pqr.tipoSeguro}",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = TerracottaPrimary
                                )
                                EstadoChip(estado = pqr.estadoSeguro)
                            }

                            Text(
                                text = pqr.descripcionSegura,
                                fontSize = 15.sp,
                                color = Color(0xFF2C1203)
                            )

                            HorizontalDivider(
                                modifier = Modifier.padding(vertical = 4.dp),
                                color = SoftSandSurface
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = pqr.ubicacionTexto,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFF594234)
                                )
                                Text(
                                    text = pqr.fechaSegura,
                                    fontSize = 12.sp,
                                    color = Color.Gray
                                )
                            }

                            if (esAdmin && pqr.autorTexto.isNotBlank()) {
                                Text(
                                    text = "Remitente: ${pqr.autorTexto}",
                                    fontSize = 12.sp,
                                    color = Color.Gray
                                )
                            }

                            if (esAdmin) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 4.dp),
                                    horizontalArrangement = Arrangement.End,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    val estadoActual = pqr.estadoSeguro
                                    if (!estadoActual.equals("Pendiente", ignoreCase = true)) {
                                        TextButton(
                                            onClick = {
                                                cambiarEstadoPqr(pqr, "Pendiente")
                                            }
                                        ) {
                                            Text("Pendiente", color = Color(0xFF594234), fontSize = 12.sp)
                                        }
                                    }

                                    if (!estadoActual.equals("En proceso", ignoreCase = true)) {
                                        TextButton(
                                            onClick = {
                                                cambiarEstadoPqr(pqr, "En proceso")
                                            }
                                        ) {
                                            Text("En Proceso", color = WarningAmber, fontSize = 12.sp)
                                        }
                                    }

                                    if (!estadoActual.equals("Resuelta", ignoreCase = true)) {
                                        TextButton(
                                            onClick = {
                                                cambiarEstadoPqr(pqr, "Resuelta")
                                            }
                                        ) {
                                            Text("Resolver", color = SuccessGreen, fontSize = 12.sp)
                                        }
                                    }

                                    if (!estadoActual.equals("Rechazada", ignoreCase = true)) {
                                        TextButton(
                                            onClick = { cambiarEstadoPqr(pqr, "Rechazada") }
                                        ) {
                                            Text("Rechazar", color = DangerRed, fontSize = 12.sp)
                                        }
                                    }

                                    IconButton(
                                        onClick = { pendienteEliminar = pqr }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.DeleteOutline,
                                            contentDescription = "Eliminar PQR",
                                            tint = DangerRed
                                        )
                                    }
                                }
                            }

                            // Botones por tarjeta: Editar (residente, solo si está Pendiente) + Radicado (PDF)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 2.dp),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (!esAdmin && pqr.estadoSeguro.equals("Pendiente", ignoreCase = true)) {
                                    TextButton(
                                        onClick = {
                                            pqrEditando = pqr
                                            editDescripcion = pqr.descripcionSegura
                                            editTipo = pqr.tipoSeguro
                                        }
                                    ) {
                                        Icon(
                                            Icons.Default.Edit,
                                            contentDescription = null,
                                            tint = TerracottaPrimary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Editar", color = TerracottaPrimary, fontSize = 12.sp)
                                    }
                                }
                                // Constancia Oficial de Radicación (PDF) en cada tarjeta de PQR
                                TextButton(
                                    onClick = {
                                        descargarPdfReporte(
                                            "reportes/residente/comprobante-pqr-pdf/${pqr.idSeguro}",
                                            "radicado_pqr_${pqr.idSeguro}.pdf"
                                        )
                                    },
                                    enabled = !descargandoPdf
                                ) {
                                    Icon(
                                        Icons.Default.PictureAsPdf,
                                        contentDescription = null,
                                        tint = TerracottaPrimary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Radicado (PDF)", color = TerracottaPrimary, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }
    }

        pendienteEliminar?.let { pqrPendiente ->
            DialogoConfirmacion(
                titulo = "Eliminar PQRS",
                mensaje = "¿Seguro que deseas eliminar el radicado #${pqrPendiente.idSeguro} ({${pqrPendiente.tipoSeguro}})? Esta acción no se puede deshacer.",
                onConfirmar = {
                    pendienteEliminar = null
                    scope.launch {
                        try {
                            val res = apiService.eliminarPqrs(pqrPendiente.idSeguro)
                            esError = false
                            mensaje = res.textoMensaje
                            cargarPqrs()
                        } catch (e: Exception) {
                            esError = true
                            mensaje = extraerMensajeError(e)
                        }
                    }
                },
                onDescartar = { pendienteEliminar = null }
            )
        }

        pqrEditando?.let { pqr ->
            AlertDialog(
                onDismissRequest = { pqrEditando = null },
                title = {
                    Text(
                        "Editar mi PQR #${pqr.idSeguro} (${pqr.tipoSeguro})",
                        fontWeight = FontWeight.Bold,
                        color = TerracottaPrimary
                    )
                },
                text = {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Tipo de solicitud", fontSize = 12.sp, color = Color.Gray)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf("Petición", "Queja", "Reclamo", "Sugerencia").forEach { opcion ->
                                FilterChip(
                                    selected = editTipo == opcion,
                                    onClick = { editTipo = opcion },
                                    label = { Text(opcion, fontSize = 11.sp, maxLines = 1, softWrap = false) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = TerracottaPrimary,
                                        selectedLabelColor = Color.White
                                    )
                                )
                            }
                        }
                        OutlinedTextField(
                            value = editDescripcion,
                            onValueChange = { editDescripcion = it },
                            label = { Text("Descripción de la solicitud") },
                            minLines = 3,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            if (editDescripcion.isBlank()) {
                                esError = true
                                mensaje = "La descripción de la PQR no puede estar vacía."
                                return@Button
                            }
                            val pqrSel = pqr
                            scope.launch {
                                try {
                                    val res = apiService.actualizarPqrs(
                                        pqrSel.idSeguro,
                                        ActualizarPqrsRequest(
                                            descripcion = editDescripcion.trim(),
                                            tipo = editTipo
                                        )
                                    )
                                    esError = false
                                    mensaje = res.textoMensaje
                                    pqrEditando = null
                                    cargarPqrs()
                                } catch (e: Exception) {
                                    esError = true
                                    mensaje = extraerMensajeError(e)
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = TerracottaPrimary)
                    ) {
                        Text("Guardar Cambios")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { pqrEditando = null }) {
                        Text("Cancelar")
                    }
                }
            )
        }
}
